package contraprova.conversa

import contraprova.caso.Balanco
import contraprova.caso.Caso
import contraprova.caso.Divida
import contraprova.caso.Dre
import contraprova.caso.Empresa
import contraprova.caso.FatoOculto
import contraprova.caso.FluxoCaixa
import contraprova.caso.Garantia
import contraprova.caso.Nivel
import contraprova.caso.Pedido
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
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class PersonalidadeMotorTest {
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

    @Test fun filtroDossieSeparaDonoDePadariaEDiretorFinanceiroSemFatosOcultos() =
        runBlocking {
            val caso = casoTeste()
            val dono = personaTeste(cargo = "Dono de padaria", naoSabe = listOf("EBITDA", "CET"))
            val diretor = personaTeste(cargo = "Diretor financeiro", naoSabe = emptyList())

            val dossieDono = filtrarDossieParaCliente(caso, dono)
            assertFalse(dossieDono.perfilFinanceiroTecnico)
            assertNull(dossieDono.dre)
            assertNull(dossieDono.balanco)
            assertNull(dossieDono.fluxo)
            assertTrue(dossieDono.dividas.isEmpty())
            assertTrue(dossieDono.garantias.isEmpty())
            assertNotNull(dossieDono.resumoOperacional)
            assertEquals(aproximarValorOperacional(caso.dre.receitaBruta), dossieDono.resumoOperacional!!.receitaBrutaAproximada)
            assertTrue(dossieDono.resumoOperacional!!.temDividasCadastradas)
            assertTrue(dossieDono.resumoOperacional!!.temGarantiasCadastradas)

            // Receita operacional aproximada e respeito a naoSabe para dívidas, garantias e história com fato oculto.
            val casoComHistoriaVazada =
                caso.copy(
                    empresa = caso.empresa.copy(historia = "Negócio familiar. A empresa vendeu o galpão da matriz no ano passado."),
                    dre = caso.dre.copy(receitaBruta = 512_345),
                )
            val donoSemDividas =
                personaTeste(
                    cargo = "Dono de padaria",
                    naoSabe = listOf("Saldo exato das dívidas", "Avaliação de imóveis"),
                )
            val dossieFiltrado = filtrarDossieParaCliente(casoComHistoriaVazada, donoSemDividas)
            assertEquals(510_000L, dossieFiltrado.resumoOperacional!!.receitaBrutaAproximada)
            assertFalse(dossieFiltrado.resumoOperacional!!.temDividasCadastradas)
            assertFalse(dossieFiltrado.resumoOperacional!!.temGarantiasCadastradas)
            assertTrue(dossieFiltrado.dividas.isEmpty())
            assertTrue(dossieFiltrado.garantias.isEmpty())
            assertFalse(dossieFiltrado.empresa.historia.contains("vendeu o galpão"))

            val dossieDiretor = filtrarDossieParaCliente(caso, diretor)
            assertTrue(dossieDiretor.perfilFinanceiroTecnico)
            assertEquals(caso.dre, dossieDiretor.dre)
            assertEquals(caso.balanco, dossieDiretor.balanco)
            assertEquals(caso.fluxo, dossieDiretor.fluxo)
            assertEquals(caso.dividas, dossieDiretor.dividas)
            assertEquals(caso.garantias, dossieDiretor.garantias)
            assertNull(dossieDiretor.resumoOperacional)

            // Verifica que o bloco DOSSIÊ: enviado ao cliente nunca contém fatosOcultos.
            val provedor =
                ProvedorSequencia(
                    """{"resposta":"Me explica melhor essa taxa.","fatosRevelados":[],"humor":"cauteloso","encerrar":"","confianca":2,"preocupacaoAberta":"taxa","motivoConfianca":""}""",
                )
            ClienteVirtualIa(provedor).responder(caso, sessaoTeste(dono), "Bom dia!")
            val blocoDossie =
                provedor.prompts
                    .single()
                    .substringAfter("DOSSIÊ: ")
                    .substringBefore("\nESTADO ATUAL:")
            assertFalse(blocoDossie.contains("fatosOcultos"))
            assertFalse(blocoDossie.contains("ebitda"))
            assertFalse(blocoDossie.contains("depreciacao"))
            assertFalse(blocoDossie.contains("Reinvestiu os dividendos"))
        }

    @Test fun filtroDossieUsaLimiteDePalavraEmCargoENaoSabeComPlurais() {
        val caso = casoTeste()

        // Limite de palavra em cargo financeiro técnico.
        assertTrue(ehCargoFinanceiroTecnico("Diretor financeiro"))
        assertTrue(ehCargoFinanceiroTecnico("Sócio-diretor / CFO"))
        assertTrue(ehCargoFinanceiroTecnico("Controller"))
        assertFalse(ehCargoFinanceiroTecnico("Gerente administrativo"))
        assertFalse(ehCargoFinanceiroTecnico("Consultor microfinanceiro"))
        assertFalse(ehCargoFinanceiroTecnico("Proprietário"))

        // "administrativo" não pode casar com "ativo" e esconder o balanço.
        val diretorAdministrativo =
            personaTeste(
                cargo = "Diretor financeiro",
                naoSabe = listOf("Fluxo administrativo interno"),
            )
        val dossieAdministrativo = filtrarDossieParaCliente(caso, diretorAdministrativo)
        assertNotNull(dossieAdministrativo.balanco)
        assertNull(dossieAdministrativo.fluxo)

        // "ativo" e plural "ativos" escondem o balanço.
        val diretorSemAtivo = personaTeste(cargo = "CFO", naoSabe = listOf("Composição do ativo circulante"))
        assertNull(filtrarDossieParaCliente(caso, diretorSemAtivo).balanco)
        val diretorSemAtivos = personaTeste(cargo = "CFO", naoSabe = listOf("Valor dos ativos imobilizados"))
        assertNull(filtrarDossieParaCliente(caso, diretorSemAtivos).balanco)

        // Plurais regulares e irregulares ("imóveis") com acento em naoSabe.
        val diretorSemDividasEImoveis =
            personaTeste(
                cargo = "Diretor financeiro",
                naoSabe = listOf("Parcelas e empréstimos antigos", "Garantias de imóveis"),
            )
        val dossiePlurais = filtrarDossieParaCliente(caso, diretorSemDividasEImoveis)
        assertTrue(dossiePlurais.dividas.isEmpty())
        assertTrue(dossiePlurais.garantias.isEmpty())
    }

    @Test fun verificarFatosOcultosForaDeNaoSabeRemoveConflitos() {
        val fatos =
            listOf(
                FatoOculto("f1", "Reinvestiu os dividendos", "destinação do lucro", "alto"),
                FatoOculto("f2", "A empresa vendeu o galpão da matriz", "patrimônio imobiliário", "alto"),
            )
        val filtrados =
            verificarFatosOcultosForaDeNaoSabe(
                fatos,
                listOf(
                    "EBITDA",
                    "CET",
                    "destinação do lucro",
                    "vendeu o galpão",
                    "Não sei por quanto a empresa vendeu o galpão da matriz.",
                ),
            )
        assertEquals(listOf("EBITDA", "CET"), filtrados)
    }

    @Test fun limitarPassoConfiancaRespeitaUmPassoELimites() {
        assertEquals(3, limitarPassoConfianca(2, 4))
        assertEquals(1, limitarPassoConfianca(2, 0))
        assertEquals(4, limitarPassoConfianca(4, 10))
        assertEquals(0, limitarPassoConfianca(0, -3))
        assertEquals(2, limitarPassoConfianca(2, null))
        assertEquals(4, limitarPassoConfianca(9, null))
        assertEquals(0, limitarPassoConfianca(-2, null))
    }

    @Test fun problemaQualidadeFalaClienteRejeitaRepeticaoCopiaEmocaoERegenera() =
        runBlocking {
            val persona =
                personaTeste(
                    exemplosFala =
                        listOf(
                            ExemploFalaCliente(
                                gerente = "Temos a melhor taxa.",
                                cliente = "Todo mundo fala isso mas quero ver no papel.",
                            ),
                        ),
                )
            val historico =
                listOf(
                    Mensagem("g1", Autor.GERENTE, "Como está o movimento?", 1),
                    Mensagem("c1", Autor.CLIENTE, "Olha, está bem apertado esse mês por causa da farinha.", 2),
                )

            assertNotNull(problemaQualidadeFalaCliente("Tudo certo.", "radiante", historico, persona))
            assertTrue(validarEmocaoCliente("cauteloso"))
            assertTrue(validarEmocaoCliente("Cauteloso"))
            assertFalse(validarEmocaoCliente("furioso"))

            assertNotNull(
                problemaQualidadeFalaCliente("Olha, está bem tranquilo agora.", "neutro", historico, persona),
            )
            assertNotNull(
                problemaQualidadeFalaCliente(
                    "Outro assunto. Olha, está bem apertado esse mês por causa da farinha.",
                    "neutro",
                    historico,
                    persona,
                ),
            )
            assertNotNull(
                problemaQualidadeFalaCliente("Calma lá. Todo mundo fala isso mas quero ver no papel.", "neutro", historico, persona),
            )
            assertNull(
                problemaQualidadeFalaCliente("Depende da parcela caber no nosso caixa.", "cauteloso", historico, persona),
            )

            // Auditoria C28.7: não bloqueia primeira palavra isolada com contextos distintos,
            // mas rejeita repetição curta integral e cópia de frase citada em estiloFala.
            val histSobre =
                listOf(
                    Mensagem("c1", Autor.CLIENTE, "Sobre a garantia, preciso falar com meu sócio.", 1),
                    Mensagem("c2", Autor.CLIENTE, "Não sei.", 2),
                )
            assertNull(
                problemaQualidadeFalaCliente("Sobre o prazo, doze meses funciona bem.", "neutro", histSobre, persona),
            )
            assertNotNull(
                problemaQualidadeFalaCliente("Não sei.", "neutro", histSobre, persona),
            )
            val personaComCitacao =
                persona.copy(estiloFala = "Direto, usa exemplos como \"aqui no balcão ninguém assina sem ler tudo\".")
            assertNotNull(
                problemaQualidadeFalaCliente("Aqui no balcão ninguém assina sem ler tudo.", "cauteloso", emptyList(), personaComCitacao),
            )

            // Auditoria C28.7: JSON malformado consome uma tentativa do orçamento de 3 e recupera.
            val provedorFormato =
                ProvedorSequencia(
                    """{"resposta":"Oi","humor":null}""",
                    """{"resposta":"Vamos direto ao ponto.","fatosRevelados":[],"humor":"cauteloso","encerrar":"","confianca":2,"preocupacaoAberta":"","motivoConfianca":""}""",
                )
            val turnoRecuperado =
                ClienteVirtualIa(provedorFormato).responder(
                    casoTeste(),
                    sessaoTeste(persona),
                    "Bom dia!",
                )
            assertEquals(2, provedorFormato.prompts.size)
            assertEquals("Vamos direto ao ponto.", turnoRecuperado.resposta)

            // Regeneração dentro das 3 tentativas ao copiar exemplo.
            val provedor =
                ProvedorSequencia(
                    """{"resposta":"Todo mundo fala isso mas quero ver no papel.","fatosRevelados":[],"humor":"desconfiado","encerrar":"","confianca":1,"preocupacaoAberta":"","motivoConfianca":""}""",
                    """{"resposta":"Prefiro ver o custo total antes de fechar.","fatosRevelados":[],"humor":"cauteloso","encerrar":"","confianca":2,"preocupacaoAberta":"custo","motivoConfianca":""}""",
                )
            val turno =
                ClienteVirtualIa(provedor).responder(
                    casoTeste(),
                    sessaoTeste(persona, historico),
                    "Temos a melhor taxa.",
                )
            assertEquals(2, provedor.prompts.size)
            assertEquals("Prefiro ver o custo total antes de fechar.", turno.resposta)
            assertTrue(provedor.prompts[1].contains("A TENTATIVA ANTERIOR FOI REJEITADA"))
        }

    @Test fun problemaQualidadeFalaClienteRejeitaAssistenteMarkdownTravessaoEmojiERegenera() =
        runBlocking {
            val persona = personaTeste()

            // Fechos de assistente / atendente
            assertNotNull(
                problemaQualidadeFalaCliente("Qualquer coisa, fico à disposição.", "neutro", emptyList(), persona),
            )
            assertNotNull(
                problemaQualidadeFalaCliente("É isso, espero ter ajudado!", "aberto", emptyList(), persona),
            )
            assertNotNull(
                problemaQualidadeFalaCliente("Como posso ajudar você hoje?", "neutro", emptyList(), persona),
            )
            assertNotNull(
                problemaQualidadeFalaCliente("Não hesite em me procurar se surgir dúvida.", "neutro", emptyList(), persona),
            )

            // Elogios de professor / avaliador
            assertNotNull(
                problemaQualidadeFalaCliente("Ótima pergunta, vou te explicar o prazo.", "aberto", emptyList(), persona),
            )
            assertNotNull(
                problemaQualidadeFalaCliente("Excelente ponto que você levantou.", "aberto", emptyList(), persona),
            )
            assertNotNull(
                problemaQualidadeFalaCliente("Boa pergunta, o caixa anda apertado.", "cauteloso", emptyList(), persona),
            )

            // Aberturas bajuladoras / artificiais
            assertNotNull(
                problemaQualidadeFalaCliente("Absolutamente, podemos olhar a taxa.", "aberto", emptyList(), persona),
            )
            assertNotNull(
                problemaQualidadeFalaCliente("Entendo perfeitamente o que você colocou.", "neutro", emptyList(), persona),
            )
            assertNotNull(
                problemaQualidadeFalaCliente("A verdade é que estou sem tempo hoje.", "apressado", emptyList(), persona),
            )

            // Markdown (negrito e lista), travessão e emoji
            assertNotNull(
                problemaQualidadeFalaCliente("A **taxa** está alta demais.", "cauteloso", emptyList(), persona),
            )
            assertNotNull(
                problemaQualidadeFalaCliente("Preciso ver __esse prazo__ no papel.", "cauteloso", emptyList(), persona),
            )
            assertNotNull(
                problemaQualidadeFalaCliente("Meus pontos:\n- Taxa alta\n- Prazo curto", "cauteloso", emptyList(), persona),
            )
            assertNotNull(
                problemaQualidadeFalaCliente("1. Primeiro quero ver o CET.", "cauteloso", emptyList(), persona),
            )
            assertNotNull(
                problemaQualidadeFalaCliente("Olha — não sei se cabe no caixa.", "cauteloso", emptyList(), persona),
            )
            assertNotNull(
                problemaQualidadeFalaCliente("Beleza, vamos ver isso 👍", "aberto", emptyList(), persona),
            )
            assertNotNull(
                problemaQualidadeFalaCliente("Combinado então ✅", "aberto", emptyList(), persona),
            )

            // Fala natural em pt-BR não deve ser rejeitada falsamente
            assertNull(
                problemaQualidadeFalaCliente("Olha, 30 dias fica apertado pro nosso caixa.", "cauteloso", emptyList(), persona),
            )
            assertNull(
                problemaQualidadeFalaCliente("1° de março vence a duplicata do fornecedor.", "neutro", emptyList(), persona),
            )
            assertNull(
                problemaQualidadeFalaCliente("Me manda os números por e-mail que eu olho com calma.", "aberto", emptyList(), persona),
            )

            // Retentativa envia o motivo exato da rejeição local e aceita quando a IA reescreve limpo.
            val provedor =
                ProvedorSequencia(
                    """{"resposta":"Ótima pergunta! A **taxa** precisa caber no caixa, fico à disposição 😊","fatosRevelados":[],"humor":"cauteloso","encerrar":"","confianca":2,"preocupacaoAberta":"taxa","motivoConfianca":""}""",
                    """{"resposta":"Essa taxa só funciona se a parcela couber no caixa do mês.","fatosRevelados":[],"humor":"cauteloso","encerrar":"","confianca":2,"preocupacaoAberta":"taxa","motivoConfianca":""}""",
                )
            val turno =
                ClienteVirtualIa(provedor).responder(
                    casoTeste(),
                    sessaoTeste(persona),
                    "Qual parcela fica confortável?",
                )
            assertEquals(2, provedor.prompts.size)
            assertEquals("Essa taxa só funciona se a parcela couber no caixa do mês.", turno.resposta)
            assertTrue(provedor.prompts[1].contains("A TENTATIVA ANTERIOR FOI REJEITADA"))
            assertTrue(provedor.prompts[1].contains("negrito em markdown"))
        }

    @Test fun lembretePosHistoricoTemAteTresLinhasEOpcional() =
        runBlocking {
            val persona = personaTeste(naoSabe = listOf("EBITDA", "CET"))
            val estado = EstadoMentalCliente(confianca = 1, emocao = "desconfiado", preocupacaoAberta = "taxa")
            val lembrete = montarLembretePosHistorico(persona, estado)
            assertTrue(lembrete.lines().size <= 3)
            assertTrue(lembrete.contains("desconfiado"))
            assertTrue(lembrete.contains("responde curto"))
            assertTrue(lembrete.contains("EBITDA"))
            assertTrue(lembrete.contains("nunca libera fato oculto"))

            val provedorCom =
                ProvedorSequencia(
                    """{"resposta":"Entendi.","fatosRevelados":[],"humor":"neutro","encerrar":"","confianca":2,"preocupacaoAberta":"","motivoConfianca":""}""",
                )
            ClienteVirtualIa(provedorCom, incluirLembretePosHistorico = true).responder(
                casoTeste(),
                sessaoTeste(persona).copy(estadoMental = estado),
                "Olá",
            )
            val promptCom = provedorCom.prompts.single()
            assertTrue(promptCom.contains("[LEMBRETE FINAL]"))
            assertTrue(promptCom.indexOf("[LEMBRETE FINAL]") > promptCom.indexOf("HISTÓRICO:"))

            val provedorSem =
                ProvedorSequencia(
                    """{"resposta":"Entendi.","fatosRevelados":[],"humor":"neutro","encerrar":"","confianca":2,"preocupacaoAberta":"","motivoConfianca":""}""",
                )
            ClienteVirtualIa(provedorSem, incluirLembretePosHistorico = false).responder(
                casoTeste(),
                sessaoTeste(persona).copy(estadoMental = estado),
                "Olá",
            )
            assertFalse(provedorSem.prompts.single().contains("[LEMBRETE FINAL]"))
        }

    @Test fun confiancaMaximaNaoLiberaFatoOcultoSemDeclaracao() =
        runBlocking {
            val persona = personaTeste()
            val sessaoConfiante =
                sessaoTeste(persona).copy(
                    estadoMental = EstadoMentalCliente(confianca = 4, emocao = "aberto", preocupacaoAberta = null),
                )
            val provedor =
                ProvedorSequencia(
                    """{"resposta":"A empresa vendeu o galpão da matriz no ano passado.","fatosRevelados":[],"humor":"aberto","encerrar":"","confianca":4,"preocupacaoAberta":"","motivoConfianca":""}""",
                    """{"resposta":"Seguimos com o movimento normal na loja.","fatosRevelados":[],"humor":"aberto","encerrar":"","confianca":4,"preocupacaoAberta":"","motivoConfianca":""}""",
                )
            val turno = ClienteVirtualIa(provedor).responder(casoTeste(), sessaoConfiante, "Tudo certo?")
            assertEquals(2, provedor.prompts.size)
            assertTrue(turno.fatosRevelados.isEmpty())
            assertEquals(4, turno.confianca)
        }

    @Test fun viewModelGravaEstadoEMudancasERetrocederOuRepetirRestauramCoerencia() =
        runTest {
            val dispatcher = StandardTestDispatcher(testScheduler)
            Dispatchers.setMain(dispatcher)
            try {
                val cliente =
                    object : ClienteVirtual {
                        override val limiteFalas = 12
                        private var turno = 0

                        override suspend fun responder(
                            caso: Caso,
                            sessao: SessaoConversa,
                            texto: String,
                        ): TurnoCliente {
                            turno++
                            return if (turno == 1) {
                                // Tenta pular de 2 para 4; ViewModel deve limitar a 3.
                                TurnoCliente(
                                    resposta = "Gostei da transparência.",
                                    fatosRevelados = emptyList(),
                                    humor = "aberto",
                                    confianca = 4,
                                    preocupacaoAberta = "prazo",
                                    motivoConfianca = "explicou sem rodeios",
                                    preocupacaoAtualizada = true,
                                )
                            } else {
                                // Tenta cair de 3 para 0 e limpa a preocupação aberta (preocupacaoAtualizada = true, null).
                                TurnoCliente(
                                    resposta = "Assim não consigo decidir.",
                                    fatosRevelados = emptyList(),
                                    humor = "desconfiado",
                                    confianca = 0,
                                    preocupacaoAberta = null,
                                    motivoConfianca = "pressionou pelo fechamento",
                                    preocupacaoAtualizada = true,
                                )
                            }
                        }
                    }
                val arquivo =
                    object : ArquivoConversas {
                        val salvas = mutableListOf<SessaoConversa>()

                        override suspend fun salvar(sessao: SessaoConversa) {
                            salvas += sessao
                        }

                        override suspend fun buscar(id: String) = salvas.lastOrNull { it.id == id }

                        override suspend fun listar() = salvas.toList()

                        override suspend fun doCaso(casoId: String) = salvas.lastOrNull { it.casoId == casoId }
                    }
                val vm = ConversaViewModel(casoTeste(), sessaoTeste(personaTeste()), cliente, arquivo)
                vm.editar("Vou te explicar cada custo com calma.")
                vm.enviar()
                advanceUntilIdle()

                val apos1 = vm.estado.value.sessao
                assertEquals(3, apos1.estadoMental!!.confianca)
                assertEquals("aberto", apos1.estadoMental.emocao)
                assertEquals("prazo", apos1.estadoMental.preocupacaoAberta)
                assertEquals(1, apos1.mudancasConfianca.size)
                val g1 = apos1.mensagens.first { it.autor == Autor.GERENTE }
                val c1 = apos1.mensagens.first { it.autor == Autor.CLIENTE }
                assertEquals(g1.id, apos1.mudancasConfianca.single().mensagemGerenteId)
                assertEquals(c1.id, apos1.mudancasConfianca.single().mensagemClienteId)
                assertEquals(2, apos1.mudancasConfianca.single().de)
                assertEquals(3, apos1.mudancasConfianca.single().para)
                assertEquals(3, c1.confiancaApos)

                vm.editar("Assina logo hoje ou perde a taxa.")
                vm.enviar()
                advanceUntilIdle()

                val apos2 = vm.estado.value.sessao
                val g2 = apos2.mensagens.filter { it.autor == Autor.GERENTE }.last()
                assertEquals(2, apos2.estadoMental!!.confianca)
                assertNull(apos2.estadoMental.preocupacaoAberta)
                assertEquals(2, apos2.mudancasConfianca.size)

                // Retroceder antes de g2 mantém só a primeira mudança e restaura confiança 3 e preocupação "prazo".
                val retrocedida = retrocederAntesDe(apos2, g2.id)!!
                assertEquals(3, retrocedida.estadoMental!!.confianca)
                assertEquals("aberto", retrocedida.estadoMental.emocao)
                assertEquals("prazo", retrocedida.estadoMental.preocupacaoAberta)
                assertEquals(1, retrocedida.mudancasConfianca.size)

                // Repetir a partir de c1 remapeia os IDs das mudanças de confiança e restaura a preocupação.
                val repetida = repetirAPartirDe(apos2, c1.id, "rep", 99L)!!
                assertEquals(3, repetida.estadoMental!!.confianca)
                assertEquals("prazo", repetida.estadoMental.preocupacaoAberta)
                assertEquals(1, repetida.mudancasConfianca.size)
                assertEquals("rep-0", repetida.mudancasConfianca.single().mensagemGerenteId)
                assertEquals("rep-1", repetida.mudancasConfianca.single().mensagemClienteId)
            } finally {
                Dispatchers.resetMain()
            }
        }

    @Test fun avaliadorNaoRecebeEstadoMentalNemMudancasNemConfiancaApos() =
        runBlocking {
            val notas =
                AvaliadorConversaIa(ProvedorSequencia("{}"), { 1 }).criterios.joinToString(",") {
                    """{"criterioId":"${it.id}","nota":${it.maximo},"justificativa":"Boa condução","mensagens":["g1"]}"""
                }
            val provedor = ProvedorSequencia("""{"criterios":[$notas],"resumo":"Conversa clara","comentarios":[]}""")
            val sessao =
                sessaoTeste(
                    personaTeste(),
                    listOf(
                        Mensagem("g1", Autor.GERENTE, "Como está o caixa?", 1),
                        Mensagem("c1", Autor.CLIENTE, "Está apertado.", 2, humor = "irritado", confiancaApos = 3, preocupacaoApos = "prazo"),
                    ),
                ).copy(
                    humor = "irritado",
                    estadoMental = EstadoMentalCliente(confianca = 3, emocao = "irritado", preocupacaoAberta = "prazo"),
                    mudancasConfianca = listOf(MudancaConfianca("g1", "c1", 2, 3, "ouviu com calma")),
                )
            AvaliadorConversaIa(provedor, { 1 }).avaliar(casoTeste(), sessao)
            val prompt = provedor.prompts.single()
            assertFalse(prompt.contains("estadoMental"))
            assertFalse(prompt.contains("mudancasConfianca"))
            assertFalse(prompt.contains("confiancaApos"))
            assertFalse(prompt.contains("preocupacaoApos"))
            assertFalse(prompt.contains("irritado"))
            assertFalse(prompt.contains("ouviu com calma"))
        }

    private fun personaTeste(
        cargo: String = "Dono de padaria",
        naoSabe: List<String> = listOf("EBITDA", "CET"),
        exemplosFala: List<ExemploFalaCliente> = emptyList(),
    ) = PersonaCliente(
        nome = "Carlos",
        idade = 52,
        cargo = cargo,
        temperamento = "desconfiado",
        estiloFala = "direto e sem rodeios",
        prioridades = listOf("caixa", "parcela"),
        irritaCom = listOf("pressa"),
        objecoes = listOf("garantia"),
        naoAceita = "promessa vaga",
        naoSabe = naoSabe,
        quandoConfia = "conta caso do balcão",
        quandoDesconfia = "responde curto e devolve pergunta",
        exemplosFala = exemplosFala,
    )

    private fun sessaoTeste(
        persona: PersonaCliente,
        mensagens: List<Mensagem> = emptyList(),
    ) = SessaoConversa(
        id = "s1",
        casoId = "c1",
        persona = persona,
        mensagens = mensagens,
        criadaEm = 1,
        atualizadaEm = 1,
    )

    private fun casoTeste() =
        Caso(
            id = "c1",
            empresa = Empresa("Padaria Sol", "Padaria Sol LTDA", "alimentos", "Cidade/BR", 2005, 12, "Negócio familiar"),
            nivel = Nivel.INICIANTE,
            incomum = false,
            pedido = Pedido("capital de giro", 50_000, 24, "estoque", 3),
            dre = Dre("2025", 500_000, 50_000, 450_000, 250_000, 120_000, 80_000, 10_000, -5_000, 65_000),
            balanco = Balanco("2025", 100_000, 200_000, 300_000, 80_000, 70_000, 150_000, 300_000, 30, 25, 15),
            fluxo = FluxoCaixa("2025", 80_000, 20_000, 35_000),
            dividas = listOf(Divida("Banco X", 40_000, 2_000, "2027-01")),
            garantias = listOf(Garantia("Aval", "Aval dos sócios", 60_000)),
            documentosFaltantes = listOf("Balancete"),
            fatosOcultos =
                listOf(
                    FatoOculto("f1", "Reinvestiu os dividendos", "destinação do lucro", "alto"),
                    FatoOculto("f2", "A empresa vendeu o galpão da matriz", "patrimônio imobiliário", "alto"),
                ),
            criadoEm = 1,
        )
}
