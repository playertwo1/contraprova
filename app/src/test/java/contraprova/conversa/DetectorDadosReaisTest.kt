package contraprova.conversa

import contraprova.caso.Balanco
import contraprova.caso.Caso
import contraprova.caso.Dre
import contraprova.caso.Empresa
import contraprova.caso.FatoOculto
import contraprova.caso.FluxoCaixa
import contraprova.caso.Nivel
import contraprova.caso.Pedido
import contraprova.ia.ErroIa
import contraprova.ia.Papel
import contraprova.ia.ProvedorIa
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class DetectorDadosReaisTest {
    private val dispatcher = StandardTestDispatcher()

    @Before fun configurarMain() {
        Dispatchers.setMain(dispatcher)
    }

    @After fun restaurarMain() {
        Dispatchers.resetMain()
    }

    @Test fun detectaCpfCnpjContaPixEBancosReais() {
        assertEquals(listOf(CategoriaDadoReal.CPF), detectarDadosBancariosReais("O CPF do sócio é 123.456.789-01."))
        assertEquals(listOf(CategoriaDadoReal.CPF), detectarDadosBancariosReais("Pode consultar 52998224725 na base."))
        assertEquals(listOf(CategoriaDadoReal.CPF), detectarDadosBancariosReais("CPF 12345678901 para conferência."))

        assertEquals(listOf(CategoriaDadoReal.CNPJ), detectarDadosBancariosReais("CNPJ 12.345.678/0001-95 da matriz."))
        assertEquals(listOf(CategoriaDadoReal.CNPJ), detectarDadosBancariosReais("Empresa registrada sob 12345678000195."))

        assertEquals(
            listOf(CategoriaDadoReal.CONTA_BANCARIA),
            detectarDadosBancariosReais("Transfira para agência 1234 conta 56789-0."),
        )
        assertEquals(
            listOf(CategoriaDadoReal.CONTA_BANCARIA),
            detectarDadosBancariosReais("Dados bancários: ag. 0001 c/c 987654-3."),
        )
        assertEquals(
            listOf(CategoriaDadoReal.CONTA_BANCARIA),
            detectarDadosBancariosReais("Conta corrente 123456-7."),
        )

        assertEquals(
            listOf(CategoriaDadoReal.CHAVE_PIX),
            detectarDadosBancariosReais("Manda o comprovante no financeiro@empresa.com.br."),
        )
        assertEquals(
            listOf(CategoriaDadoReal.CHAVE_PIX),
            detectarDadosBancariosReais("Meu Pix é (11) 98765-4321."),
        )
        assertEquals(
            listOf(CategoriaDadoReal.CHAVE_PIX),
            detectarDadosBancariosReais("Chave Pix 11987654321."),
        )
        assertEquals(
            listOf(CategoriaDadoReal.CHAVE_PIX),
            detectarDadosBancariosReais("Chave aleatória 123e4567-e89b-12d3-a456-426614174000."),
        )

        listOf(
            "Hoje eu movimento tudo no Itaú.",
            "Tenho uma linha aberta no Bradesco.",
            "O Santander ofereceu prazo menor.",
            "Recebo os boletos pelo Banco do Brasil.",
            "A conta fica na Caixa Econômica Federal.",
            "Uso o Nubank para receber Pix.",
            "Tenho conta no Inter.",
            "Conversei com o BTG Pactual ontem.",
            "Fechei capital de giro no Sicredi.",
            "Tenho limite no Sicoob e no C6 Bank.",
            "A empresa opera com o Banco Safra.",
            "Consegui uma proposta melhor no Safra.",
        ).forEach { frase ->
            assertTrue(
                "Esperava detectar banco real em: $frase",
                CategoriaDadoReal.BANCO_REAL in detectarDadosBancariosReais(frase),
            )
        }
    }

    @Test fun allowlistDeBancosFicticiosECifrasDeCreditoNaoGeramFalsoPositivo() {
        // Todos os bancos fictícios e textos do elenco devem passar sem bloqueio.
        ELENCO_CLIENTES.forEach { cliente ->
            assertTrue(
                "Falso positivo no banco fictício ${cliente.bancoAtual}",
                detectarDadosBancariosReais("Hoje a empresa opera com o ${cliente.bancoAtual}.").isEmpty(),
            )
            assertNull(
                "Falso positivo na persona do elenco ${cliente.id}",
                problemaDadosReaisPersona(cliente.persona),
            )
            cliente.aberturas.forEach { abertura ->
                assertTrue(
                    "Falso positivo na abertura de ${cliente.id}: $abertura",
                    detectarDadosBancariosReais(abertura).isEmpty(),
                )
            }
        }

        // Números típicos de crédito PJ, prazos, taxas e termos de negócio não devem disparar falso positivo.
        listOf(
            "Podemos estruturar R$ 150.000,00 em 36 meses com taxa de 1,85% ao mês e 90 dias de carência.",
            "Seu faturamento anual de R$ 1.250.000,00 comporta uma parcela de R$ 5.420,50.",
            "Qual é o prazo médio de recebimento: 30, 45 ou 60 dias?",
            "Como está o fluxo de caixa da empresa depois de pagar fornecedores?",
            "Na época de safra o movimento sobe 40% e depois volta ao contrato original.",
            "Queda de preço do café ou de produtividade da safra.",
            "Na safra o faturamento dobra.",
            "Não precisa ir à agência toda semana; conseguimos resolver por aqui.",
            "A conta de energia subiu para R$ 4.500 no mês passado.",
            "Prefiro continuar resolvendo tudo no Pix da minha conta PJ sem tarifa fixa.",
        ).forEach { frase ->
            assertTrue(
                "Falso positivo em: $frase -> ${detectarDadosBancariosReais(frase)}",
                detectarDadosBancariosReais(frase).isEmpty(),
            )
        }
    }

    @Test fun viewModelBloqueiaEnvioComDadosReaisPreservaRascunhoELiberaAposCorrecao() =
        runTest(dispatcher) {
            val cliente = ClienteContador()
            val arquivo = ArquivoContador()
            val inicial = sessao()
            val modelo = ConversaViewModel(caso(), inicial, cliente, arquivo)

            val amostrasBloqueadas =
                listOf(
                    "Segue o CPF 123.456.789-01 do cliente." to CategoriaDadoReal.CPF,
                    "CPF sem máscara 52998224725 para cadastro." to CategoriaDadoReal.CPF,
                    "CNPJ 12.345.678/0001-95 da empresa." to CategoriaDadoReal.CNPJ,
                    "CNPJ 12345678000195 sem pontos." to CategoriaDadoReal.CNPJ,
                    "Agência 1234 conta 56789-0 para depósito." to CategoriaDadoReal.CONTA_BANCARIA,
                    "Vamos trazer a conta do Bradesco para cá." to CategoriaDadoReal.BANCO_REAL,
                )

            amostrasBloqueadas.forEach { (texto, categoriaEsperada) ->
                modelo.editar(texto)
                modelo.enviar()
                advanceUntilIdle()

                assertEquals(0, cliente.chamadas)
                assertTrue(arquivo.salvas.isEmpty())
                assertEquals(inicial, modelo.estado.value.sessao)
                assertEquals(texto, modelo.estado.value.texto)
                assertFalse(modelo.estado.value.carregando)
                val aviso = modelo.estado.value.avisoDadosReais
                assertNotNull("Esperava aviso para: $texto", aviso)
                assertTrue(categoriaEsperada in aviso!!.categorias)
                assertTrue(aviso.mensagem.contains(categoriaEsperada.rotulo))
            }

            // Editar o rascunho removendo os dados reais limpa o aviso automaticamente e permite o envio.
            modelo.editar("Vamos trazer a conta do Banco do Bairro para cá.")
            assertNull(modelo.estado.value.avisoDadosReais)

            modelo.enviar()
            advanceUntilIdle()
            assertEquals(1, cliente.chamadas)
            assertEquals(1, arquivo.salvas.size)
            assertEquals("", modelo.estado.value.texto)
            assertNull(modelo.estado.value.avisoDadosReais)
        }

    @Test fun viewModelBloqueiaReenvioDeEdicaoComDadosReaisEPreservaModoEdicao() =
        runTest(dispatcher) {
            val inicial =
                sessao().copy(
                    mensagens =
                        listOf(
                            Mensagem("g1", Autor.GERENTE, "Como está o fluxo de caixa?", 1),
                            Mensagem("c1", Autor.CLIENTE, "Está apertado este mês.", 2, humor = "cauteloso"),
                        ),
                    humor = "cauteloso",
                )
            val cliente = ClienteContador()
            val arquivo = ArquivoContador()
            val modelo = ConversaViewModel(caso(), inicial, cliente, arquivo)

            modelo.iniciarEdicao("g1")
            modelo.editar("Você movimenta tudo no Itaú hoje?")
            modelo.enviar()
            advanceUntilIdle()

            assertEquals(0, cliente.chamadas)
            assertTrue(arquivo.salvas.isEmpty())
            assertEquals(inicial, modelo.estado.value.sessao)
            assertEquals("g1", modelo.estado.value.editandoMensagemId)
            assertEquals("Você movimenta tudo no Itaú hoje?", modelo.estado.value.texto)
            assertNotNull(modelo.estado.value.avisoDadosReais)
            assertTrue(
                CategoriaDadoReal.BANCO_REAL in
                    modelo.estado.value.avisoDadosReais!!
                        .categorias,
            )

            modelo.editar("Você movimenta tudo no Banco Horizonte hoje?")
            assertNull(modelo.estado.value.avisoDadosReais)
            modelo.enviar()
            advanceUntilIdle()

            assertEquals(1, cliente.chamadas)
            assertEquals(1, arquivo.salvas.size)
            assertNull(modelo.estado.value.editandoMensagemId)
        }

    @Test fun validacaoFalaClienteEClienteVirtualIaRejeitamDadosReaisESolicitamRegeneracao() =
        runBlocking {
            val persona = personaTeste()
            assertNotNull(
                problemaQualidadeFalaCliente("Meu CPF é 123.456.789-01.", "cauteloso", emptyList(), persona),
            )
            assertNotNull(
                problemaQualidadeFalaCliente("Nosso CNPJ é 12.345.678/0001-95.", "cauteloso", emptyList(), persona),
            )
            assertNotNull(
                problemaQualidadeFalaCliente("Manda na agência 0001 conta 12345-6.", "cauteloso", emptyList(), persona),
            )
            assertNotNull(
                problemaQualidadeFalaCliente("Hoje eu trabalho com o Itaú e o Bradesco.", "cauteloso", emptyList(), persona),
            )
            assertNull(
                problemaQualidadeFalaCliente("Hoje eu trabalho com o Banco do Bairro.", "cauteloso", emptyList(), persona),
            )

            val provedor =
                ProvedorSequencia(
                    """{"resposta":"Hoje tenho conta no Santander e pago caro.","fatosRevelados":[],"humor":"cauteloso","encerrar":"","confianca":2,"preocupacaoAberta":"taxa","motivoConfianca":""}""",
                    """{"resposta":"Hoje tenho conta no Banco do Bairro e quero comparar o custo total.","fatosRevelados":[],"humor":"cauteloso","encerrar":"","confianca":2,"preocupacaoAberta":"taxa","motivoConfianca":""}""",
                )
            val turno = ClienteVirtualIa(provedor).responder(caso(), sessao(), "Como você compara as condições hoje?")
            assertEquals(2, provedor.prompts.size)
            assertTrue(provedor.prompts[1].contains("A TENTATIVA ANTERIOR FOI REJEITADA"))
            assertTrue(provedor.prompts[1].contains("nome de banco real"))
            assertEquals("Hoje tenho conta no Banco do Bairro e quero comparar o custo total.", turno.resposta)
        }

    @Test fun geradorPersonaIaRejeitaDadosReaisERegeneraOuFalhaAoEsgotarTentativas() =
        runBlocking {
            val personaComBancoReal =
                """{"nome":"Lucas","idade":41,"cargo":"Sócio","temperamento":"Cético","estiloFala":"Direto.","prioridades":["Reduzir taxa do Itaú"],"irritaCom":["Pressa"],"objecoes":["Custo alto","Garantia"],"naoAceita":"Pacote casado","historia":"Trabalha há dez anos com o Bradesco.","crencas":["Banco cobra caro"],"sabe":["Fluxo diário"],"naoSabe":["EBITDA"],"pessoasEmVolta":["Sócia"],"quandoConfia":"Ouve com calma","quandoDesconfia":"Responde curto","aberturaTipica":"Vamos direto ao ponto.","exemplosFala":[{"gerente":"Qual seu banco?","cliente":"Uso o Santander."}]}"""
            val personaFicticia =
                """{"nome":"Lucas","idade":41,"cargo":"Sócio","temperamento":"Cético","estiloFala":"Direto.","prioridades":["Reduzir custo mensal"],"irritaCom":["Pressa"],"objecoes":["Custo alto","Garantia"],"naoAceita":"Pacote casado","historia":"Trabalha há dez anos com o Banco do Bairro.","crencas":["Banco cobra caro"],"sabe":["Fluxo diário"],"naoSabe":["EBITDA"],"pessoasEmVolta":["Sócia"],"quandoConfia":"Ouve com calma","quandoDesconfia":"Responde curto","aberturaTipica":"Vamos direto ao ponto.","exemplosFala":[{"gerente":"Qual seu banco?","cliente":"Uso o Banco do Bairro."}]}"""

            val provedorRecupera = ProvedorSequencia(personaComBancoReal, personaFicticia)
            val gerada = GeradorPersonaIa(provedorRecupera).gerar(caso())
            assertEquals(2, provedorRecupera.prompts.size)
            assertTrue(provedorRecupera.prompts[0].contains("Use SOMENTE conteúdo fictício"))
            assertTrue(provedorRecupera.prompts[1].contains("A TENTATIVA ANTERIOR FOI REJEITADA"))
            assertEquals("Lucas", gerada.nome)
            assertNull(problemaDadosReaisPersona(gerada))

            val provedorSempreComCpf =
                ProvedorSequencia(
                    """{"nome":"Lucas","idade":41,"cargo":"Sócio","temperamento":"Cético","estiloFala":"Direto.","prioridades":["Caixa"],"irritaCom":["Pressa"],"objecoes":["CPF 123.456.789-01","Garantia"],"naoAceita":"Pacote casado","historia":"Negócio familiar.","crencas":["Cautela"],"sabe":["Fluxo"],"naoSabe":["EBITDA"],"pessoasEmVolta":["Sócia"],"quandoConfia":"Ouve","quandoDesconfia":"Fecha","aberturaTipica":"Bom dia.","exemplosFala":[]}""",
                )
            try {
                GeradorPersonaIa(provedorSempreComCpf).gerar(caso())
                fail("Esperava ErroIa ao esgotar tentativas com dados reais")
            } catch (erro: ErroIa) {
                assertTrue(erro.message.orEmpty().contains("fictícios"))
            }
            assertEquals(3, provedorSempreComCpf.prompts.size)
        }

    private class ProvedorSequencia(
        private vararg val saidas: String,
    ) : ProvedorIa {
        val prompts = mutableListOf<String>()

        override suspend fun gerarJson(
            papel: Papel,
            prompt: String,
            schema: String,
            timeoutSegundos: Long,
        ): String {
            prompts += prompt
            return saidas[(prompts.size - 1).coerceAtMost(saidas.lastIndex)]
        }
    }

    private class ClienteContador : ClienteVirtual {
        override val limiteFalas = 12
        var chamadas = 0

        override suspend fun responder(
            caso: Caso,
            sessao: SessaoConversa,
            texto: String,
        ): TurnoCliente {
            chamadas++
            return TurnoCliente("Entendi, podemos comparar.", emptyList(), "cauteloso")
        }
    }

    private class ArquivoContador : ArquivoConversas {
        val salvas = mutableListOf<SessaoConversa>()

        override suspend fun salvar(sessao: SessaoConversa) {
            salvas += sessao
        }

        override suspend fun buscar(id: String): SessaoConversa? = salvas.lastOrNull { it.id == id }

        override suspend fun listar(): List<SessaoConversa> = salvas.toList()

        override suspend fun doCaso(casoId: String): SessaoConversa? = salvas.lastOrNull { it.casoId == casoId }
    }

    private fun personaTeste() =
        PersonaCliente(
            nome = "Carlos",
            idade = 50,
            cargo = "Sócio",
            temperamento = "Cético",
            estiloFala = "Direto.",
            prioridades = listOf("Caixa"),
            irritaCom = listOf("Pressa"),
            objecoes = listOf("Taxa"),
            naoAceita = "Promessa vaga",
        )

    private fun sessao() =
        SessaoConversa(
            id = "s1",
            casoId = "c1",
            persona = personaTeste(),
            criadaEm = 1,
            atualizadaEm = 1,
        )

    private fun caso() =
        Caso(
            id = "c1",
            empresa = Empresa("Padaria Sol", "Padaria Sol LTDA", "alimentos", "Cidade/BR", 2010, 10, "Negócio fictício"),
            nivel = Nivel.INICIANTE,
            incomum = false,
            pedido = Pedido("capital de giro", 50_000, 24, "estoque", 3),
            dre = Dre("2025", 500_000, 0, 500_000, 250_000, 120_000, 130_000, 0, 0, 130_000),
            balanco = Balanco("2025", 100_000, 200_000, 300_000, 80_000, 70_000, 150_000, 300_000, 30, 25, 15),
            fluxo = FluxoCaixa("2025", 80_000, 20_000, 35_000),
            dividas = emptyList(),
            garantias = emptyList(),
            documentosFaltantes = emptyList(),
            fatosOcultos = listOf(FatoOculto("f1", "Reinvestiu lucros", "destinação do lucro", "alto")),
            criadoEm = 1,
        )
}
