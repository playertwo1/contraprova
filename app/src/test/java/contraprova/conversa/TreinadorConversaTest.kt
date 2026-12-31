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
import contraprova.ia.ErroIa
import contraprova.ia.Papel
import contraprova.ia.ProvedorIa
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test

class TreinadorConversaTest {
    @Test fun dicaLocalNuncaVazaFatoOcultoOuGatilhoNaoRevelado() {
        val caso = casoComFatosOcultos()
        val sessao = sessaoBase(fatosRevelados = emptyList())
        val dica = TreinadorConversaLocal().gerar(caso, sessao)

        assertTrue(dica.foco.isNotBlank())
        assertTrue(dica.sugestoes.size in 2..3)
        val tudo = (listOf(dica.foco) + dica.sugestoes).joinToString(" ").lowercase()
        assertFalse(tudo.contains("processo trabalhista"))
        assertFalse(tudo.contains("passivo oculto"))
        assertFalse(tudo.contains("socio minoritario"))
        assertFalse(tudo.contains("venda casada"))
    }

    @Test fun dicaLocalFiltraPerguntasJaEnviadasComNormalizacao() {
        val caso = casoComFatosOcultos()
        val treinador = TreinadorConversaLocal()
        val inicial = treinador.gerar(caso, sessaoBase())
        val primeiraSugestao = inicial.sugestoes.first()
        // Simula a mesma pergunta enviada com diferença de caixa, acentuação e pontuação.
        val perguntaNormalizadaDiferente = primeiraSugestao.uppercase().replace("?", "!!")
        val sessaoComPergunta =
            sessaoBase(
                mensagens = listOf(Mensagem("m1", Autor.GERENTE, perguntaNormalizadaDiferente, 10)),
            )

        val proxima = treinador.gerar(caso, sessaoComPergunta)
        assertTrue(proxima.sugestoes.size in 2..3)
        assertFalse(
            proxima.sugestoes.any {
                normalizarTextoDica(it) ==
                    normalizarTextoDica(primeiraSugestao)
            },
        )
    }

    @Test fun rotuloNoMeioDaFrasePerdeMaiusculaMasSiglaFica() {
        assertEquals("capital de giro", emMeioDeFrase("Capital de giro"))
        assertEquals("DRE assinada", emMeioDeFrase("DRE assinada"))
        assertEquals("", emMeioDeFrase(""))
    }

    @Test fun treinadorIaEnviaApenasContextoVisivelSemFatosOcultosNemGatilhos() =
        runTest {
            val caso = casoComFatosOcultos()
            val sessao = sessaoBase(fatosRevelados = listOf("f1"))
            var promptCapturado = ""
            val provedor =
                object : ProvedorIa {
                    override suspend fun gerarJson(
                        papel: Papel,
                        prompt: String,
                        schema: String,
                        timeoutSegundos: Long,
                    ): String {
                        assertEquals(Papel.CONTRAPROVA, papel)
                        promptCapturado = prompt
                        return """{"justificativa":"Entender o ciclo de recebimento ajuda a calibrar a carência.","sugestaoFala":"Como está o prazo médio de recebimento nos meses mais fracos?"}"""
                    }
                }

            val resposta = TreinadorConversaIa(provedor).sugerir(caso, sessao)
            assertEquals(
                "Entender o ciclo de recebimento ajuda a calibrar a carência.",
                resposta.justificativa,
            )
            assertEquals(
                "Como está o prazo médio de recebimento nos meses mais fracos?",
                resposta.sugestaoFala,
            )

            // Fato já revelado pode aparecer (somente descrição), mas fato oculto não revelado e gatilhos nunca entram no prompt.
            assertTrue(promptCapturado.contains("Atraso pontual de um cliente regional"))
            assertFalse(promptCapturado.contains("atraso carteira regional"))
            assertFalse(promptCapturado.contains("Processo trabalhista em fase final"))
            assertFalse(promptCapturado.contains("passivo oculto trabalhista"))
            assertFalse(promptCapturado.contains("promessa de aprovacao imediata"))
        }

    @Test fun treinadorIaRejeitaRespostaQueVazaDescricaoDeFatoNaoRevelado() =
        runTest {
            val caso = casoComFatosOcultos()
            val sessao = sessaoBase(fatosRevelados = emptyList())
            val provedor =
                object : ProvedorIa {
                    override suspend fun gerarJson(
                        papel: Papel,
                        prompt: String,
                        schema: String,
                        timeoutSegundos: Long,
                    ): String = """{"justificativa":"Investigue o risco oculto.","sugestaoFala":"Existe algum processo trabalhista em fase final na empresa?"}"""
                }

            try {
                TreinadorConversaIa(provedor).sugerir(caso, sessao)
                fail("Esperava ErroIa ao detectar vazamento de fato não revelado")
            } catch (_: ErroIa) {
                // Comportamento esperado
            }
        }

    @Test fun treinadorIaRejeitaRespostaQueVazaGatilhoDeFatoNaoRevelado() =
        runTest {
            val caso = casoComFatosOcultos()
            val sessao = sessaoBase(fatosRevelados = emptyList())
            val provedor =
                object : ProvedorIa {
                    override suspend fun gerarJson(
                        papel: Papel,
                        prompt: String,
                        schema: String,
                        timeoutSegundos: Long,
                    ): String = """{"justificativa":"Vale checar o passivo oculto trabalhista antes de fechar.","sugestaoFala":"Como está o caixa mensal?"}"""
                }

            try {
                TreinadorConversaIa(provedor).sugerir(caso, sessao)
                fail("Esperava ErroIa ao detectar vazamento de gatilho não revelado")
            } catch (_: ErroIa) {
                // Comportamento esperado
            }
        }

    @Test fun formatacaoDeDicasETentativaAssistida() {
        assertNull(textoTentativaAssistida(0))
        assertEquals("Tentativa assistida · 1 dica usada", textoTentativaAssistida(1))
        assertEquals("Tentativa assistida · 3 dicas usadas", textoTentativaAssistida(3))
    }

    @Test fun versaoDoPromptDoTreinadorIaAtualizadaParaV4() {
        assertEquals("treinador-conversa-v4", TreinadorConversaIa.VERSAO_PROMPT)
    }

    @Test fun paraTreinadorRemoveEstadoMentalHumorConfiancaRitmoEEntrega() {
        val sessao =
            sessaoBase(
                fatosRevelados = listOf("f1"),
                mensagens =
                    listOf(
                        Mensagem(
                            id = "g1",
                            autor = Autor.GERENTE,
                            texto = "Como está o fluxo de caixa?",
                            enviadaEm = 10,
                            ritmo = RitmoFala(duracaoMs = 4_500, palavras = 6, pausas = 1),
                        ),
                        Mensagem(
                            id = "c1",
                            autor = Autor.CLIENTE,
                            texto = "Está apertado nos meses de baixa.",
                            enviadaEm = 20,
                            fatosRevelados = listOf("f1"),
                            humor = "desconfiado",
                            confiancaApos = 1,
                            preocupacaoApos = "medo de parcela alta",
                        ),
                    ),
            ).copy(
                humor = "desconfiado",
                estadoMental = EstadoMentalCliente(confianca = 1, emocao = "desconfiado", preocupacaoAberta = "medo de parcela alta"),
                mudancasConfianca =
                    listOf(
                        MudancaConfianca(
                            mensagemGerenteId = "g1",
                            mensagemClienteId = "c1",
                            de = 2,
                            para = 1,
                            motivo = "pressionou cedo",
                        ),
                    ),
                resumoEntrega = ResumoEntrega(palavrasGerente = 6, palavrasCliente = 6, percentualGerente = 50, percentualCliente = 50),
            )

        val sanitizada = sessao.paraTreinador()

        assertEquals("", sanitizada.humor)
        assertNull(sanitizada.estadoMental)
        assertTrue(sanitizada.mudancasConfianca.isEmpty())
        assertNull(sanitizada.resumoEntrega)
        assertEquals(2, sanitizada.mensagens.size)
        sanitizada.mensagens.forEach { msg ->
            assertNull(msg.ritmo)
            assertNull(msg.humor)
            assertNull(msg.confiancaApos)
            assertNull(msg.preocupacaoApos)
        }
        assertEquals("Está apertado nos meses de baixa.", sanitizada.mensagens[1].texto)
        assertEquals(listOf("f1"), sanitizada.mensagens[1].fatosRevelados)
    }

    @Test fun treinadorIaNuncaEnviaEstadoMentalHumorIrritaComNaoAceitaOuObjecoes() =
        runTest {
            val caso = casoComFatosOcultos()
            val sessao =
                sessaoBase(
                    fatosRevelados = listOf("f1"),
                    mensagens =
                        listOf(
                            Mensagem(
                                id = "g1",
                                autor = Autor.GERENTE,
                                texto = "Bom dia, Carla.",
                                enviadaEm = 10,
                                ritmo = RitmoFala(duracaoMs = 3_500, palavras = 3, pausas = 0),
                            ),
                            Mensagem(
                                id = "c1",
                                autor = Autor.CLIENTE,
                                texto = "Bom dia, quero entender melhor.",
                                enviadaEm = 20,
                                humor = "desconfiado",
                                confiancaApos = 1,
                                preocupacaoApos = "receio oculto de juros",
                            ),
                        ),
                ).copy(
                    humor = "desconfiado",
                    estadoMental = EstadoMentalCliente(confianca = 1, emocao = "desconfiado", preocupacaoAberta = "receio oculto de juros"),
                    mudancasConfianca = listOf(MudancaConfianca("g1", "c1", 2, 1, "tom frio")),
                )
            var promptCapturado = ""
            val provedor =
                object : ProvedorIa {
                    override suspend fun gerarJson(
                        papel: Papel,
                        prompt: String,
                        schema: String,
                        timeoutSegundos: Long,
                    ): String {
                        promptCapturado = prompt
                        return """{"justificativa":"Aprofundar o caixa.","sugestaoFala":"Como ficam os recebimentos nos meses mais fracos?"}"""
                    }
                }

            TreinadorConversaIa(provedor).sugerir(caso, sessao)

            assertFalse(promptCapturado.contains("confiancaApos"))
            assertFalse(promptCapturado.contains("preocupacaoApos"))
            assertFalse(promptCapturado.contains("humorAtual"))
            assertFalse(promptCapturado.contains("\"humor\""))
            assertFalse(promptCapturado.contains("irritaCom"))
            assertFalse(promptCapturado.contains("jargão sem explicação"))
            assertFalse(promptCapturado.contains("naoAceita"))
            assertFalse(promptCapturado.contains("promessa de aprovacao imediata"))
            assertFalse(promptCapturado.contains("objecoes"))
            assertFalse(promptCapturado.contains("parcela pesada nos meses de baixa"))
            assertFalse(promptCapturado.contains("receio oculto de juros"))
            assertFalse(promptCapturado.contains("mudancasConfianca"))
            assertFalse(promptCapturado.contains("estadoMental"))
        }

    @Test fun dicaLocalEmEncontrosUsaRubricaESemReferenciasDeCredito() {
        val treinador = TreinadorConversaLocal()
        val cliente = requireNotNull(clienteElenco("carlos_padaria"))

        // 1. Cobrança (RUBRICA_COBRANCA)
        val cobranca = requireNotNull(situacaoEncontro("cobranca_atraso"))
        val sessaoCobranca = sessaoEncontro(cliente, cobranca)
        val dicaCobranca = treinador.gerar(casoSinteticoParaEncontro(cliente, cobranca), sessaoCobranca)
        assertTrue(dicaCobranca.foco.lowercase().contains("atraso"))
        assertTrue(dicaCobranca.sugestoes.size in 2..3)
        assertSemTermosDeOriginacaoDeCredito(dicaCobranca)

        // 2. Prospecção (RUBRICA_PROSPECCAO)
        val prospeccao = requireNotNull(situacaoEncontro("relacionamento_inicial"))
        val sessaoProspeccao = sessaoEncontro(cliente, prospeccao)
        val dicaProspeccao = treinador.gerar(casoSinteticoParaEncontro(cliente, prospeccao), sessaoProspeccao)
        assertTrue(dicaProspeccao.foco.lowercase().contains("gancho") || dicaProspeccao.foco.lowercase().contains("reunião"))
        assertTrue(dicaProspeccao.sugestoes.size in 2..3)
        assertSemTermosDeOriginacaoDeCredito(dicaProspeccao)

        // 3. Pós-venda (RUBRICA_CONSULTIVA)
        val posVenda = requireNotNull(situacaoEncontro("pos_venda"))
        val sessaoPosVenda = sessaoEncontro(cliente, posVenda)
        val dicaPosVenda = treinador.gerar(casoSinteticoParaEncontro(cliente, posVenda), sessaoPosVenda)
        assertTrue(dicaPosVenda.foco.lowercase().contains("ouvindo") || dicaPosVenda.foco.lowercase().contains("problema"))
        assertTrue(dicaPosVenda.sugestoes.size in 2..3)
        assertSemTermosDeOriginacaoDeCredito(dicaPosVenda)

        // 4. Todas as 9 situações de encontro (inclusive fallback de extras quando o gerente já repetiu sugestões)
        SITUACOES_ENCONTRO.forEach { situacao ->
            val casoSintetico = casoSinteticoParaEncontro(cliente, situacao)
            val inicial = treinador.gerar(casoSintetico, sessaoEncontro(cliente, situacao))
            assertTrue("Sugestões insuficientes em ${situacao.id}", inicial.sugestoes.size in 2..3)
            assertSemTermosDeOriginacaoDeCredito(inicial)

            val mensagensRepetidas =
                inicial.sugestoes.mapIndexed { idx, texto ->
                    Mensagem("g$idx", Autor.GERENTE, texto, (idx + 1).toLong())
                }
            val comExtras =
                treinador.gerar(
                    casoSintetico,
                    sessaoEncontro(cliente, situacao, mensagens = mensagensRepetidas, fatosRevelados = listOf("f1")),
                )
            assertTrue("Fallback de sugestões insuficiente em ${situacao.id}", comExtras.sugestoes.size in 2..3)
            assertSemTermosDeOriginacaoDeCredito(comExtras)
        }
    }

    @Test fun treinadorIaEmEncontroEnviaContextoMissaoRubricaEOmiteTabelasFinanceiras() =
        runTest {
            val cliente = requireNotNull(clienteElenco("carlos_padaria"))
            val situacao = requireNotNull(situacaoEncontro("cobranca_atraso"))
            val casoSintetico = casoSinteticoParaEncontro(cliente, situacao)
            val sessao =
                sessaoEncontro(
                    cliente = cliente,
                    situacao = situacao,
                    fatosRevelados = listOf("f1"),
                    mensagens =
                        listOf(
                            Mensagem(
                                id = "c1",
                                autor = Autor.CLIENTE,
                                texto = "Tive atraso de um comprador grande.",
                                enviadaEm = 10,
                                fatosRevelados = listOf("f1"),
                                humor = "irritado",
                                confiancaApos = 1,
                                preocupacaoApos = "medo de negativação",
                            ),
                        ),
                ).copy(
                    humor = "irritado",
                    estadoMental = EstadoMentalCliente(confianca = 1, emocao = "irritado", preocupacaoAberta = "medo de negativação"),
                )
            var promptCapturado = ""
            val provedor =
                object : ProvedorIa {
                    override suspend fun gerarJson(
                        papel: Papel,
                        prompt: String,
                        schema: String,
                        timeoutSegundos: Long,
                    ): String {
                        promptCapturado = prompt
                        return """{"justificativa":"Entender capacidade real evita novo atraso.","sugestaoFala":"Quanto cabe no seu caixa por mês para regularizar com tranquilidade?"}"""
                    }
                }

            TreinadorConversaIa(provedor).sugerir(casoSintetico, sessao)

            assertTrue(promptCapturado.contains(situacao.contexto))
            assertTrue(promptCapturado.contains(situacao.missao))
            assertTrue(promptCapturado.contains(RUBRICA_COBRANCA.nome))
            assertTrue(promptCapturado.contains(situacao.fatosOcultos.first().descricao))

            assertFalse(promptCapturado.contains("\"dre\""))
            assertFalse(promptCapturado.contains("\"balanco\""))
            assertFalse(promptCapturado.contains("\"fluxo\""))
            assertFalse(promptCapturado.contains("\"dividas\""))
            assertFalse(promptCapturado.contains("\"garantias\""))
            assertFalse(promptCapturado.contains("\"pedido\""))
            assertFalse(promptCapturado.contains("confiancaApos"))
            assertFalse(promptCapturado.contains("preocupacaoApos"))
            assertFalse(promptCapturado.contains("\"humor\""))
            assertFalse(promptCapturado.contains("irritaCom"))
            assertFalse(promptCapturado.contains("naoAceita"))
            situacao.objecoes.forEach { obj ->
                assertFalse("Objeção interna vazou no prompt: ${obj.frase}", promptCapturado.contains(obj.frase))
            }
            // Fato não revelado (f2) não entra no prompt
            assertFalse(promptCapturado.contains(situacao.fatosOcultos[1].descricao))
        }

    @Test fun treinadorIaEmEncontroRejeitaVazamentoDeFatoDaSituacaoMesmoComCasoNaoSintetico() =
        runTest {
            val cliente = requireNotNull(clienteElenco("carlos_padaria"))
            val situacao = requireNotNull(situacaoEncontro("cobranca_atraso"))
            // Passa um caso de crédito diferente para garantir que a validação usa situacao.fatosOcultos.
            val casoDiferente = casoComFatosOcultos()
            val sessao = sessaoEncontro(cliente, situacao, fatosRevelados = emptyList())
            val fatoNaoRevelado = situacao.fatosOcultos.first()
            val provedor =
                object : ProvedorIa {
                    override suspend fun gerarJson(
                        papel: Papel,
                        prompt: String,
                        schema: String,
                        timeoutSegundos: Long,
                    ): String = """{"justificativa":"Investigue o cliente grande.","sugestaoFala":"${fatoNaoRevelado.descricao}"}"""
                }

            try {
                TreinadorConversaIa(provedor).sugerir(casoDiferente, sessao)
                fail("Esperava ErroIa ao detectar vazamento de fato oculto da situação de encontro")
            } catch (_: ErroIa) {
                // Comportamento esperado
            }
        }

    private fun assertSemTermosDeOriginacaoDeCredito(dica: DicaLocalConversa) {
        val tudo = normalizarTextoDica((listOf(dica.foco) + dica.sugestoes).joinToString(" "))
        assertFalse("Mencionou garantia: $tudo", tudo.contains("garantia"))
        assertFalse("Mencionou avalista: $tudo", tudo.contains("avalista"))
        assertFalse("Mencionou parcela: $tudo", tudo.contains("parcela"))
        assertFalse("Mencionou documento: $tudo", tudo.contains("documento"))
        assertFalse("Mencionou balancete: $tudo", tudo.contains("balancete"))
        assertFalse("Mencionou emprestimo: $tudo", tudo.contains("emprestimo"))
    }

    private fun sessaoEncontro(
        cliente: ClienteElenco,
        situacao: SituacaoEncontro,
        fatosRevelados: List<String> = emptyList(),
        mensagens: List<Mensagem> = emptyList(),
    ) = SessaoConversa(
        id = "encontro-${cliente.id}-${situacao.id}",
        casoId = "encontro:${cliente.id}:${situacao.id}",
        persona = cliente.persona,
        mensagens = mensagens,
        fatosRevelados = fatosRevelados,
        humor = "neutro",
        criadaEm = 1,
        atualizadaEm = 1,
        origem = OrigemConversa.ENCONTRO,
        clienteId = cliente.id,
        situacaoId = situacao.id,
        nivelEncontro = 2,
        nivelDificuldade = 2,
    )

    private fun casoComFatosOcultos() =
        Caso(
            id = "caso-1",
            empresa =
                Empresa(
                    "Oficina Ipê",
                    "Oficina Ipê LTDA",
                    "serviços automotivos",
                    "Campinas/SP",
                    2016,
                    14,
                    "Oficina de médio porte",
                ),
            nivel = Nivel.INTERMEDIARIO,
            incomum = false,
            pedido = Pedido("Capital de giro", 180_000, 24, "Reforço de caixa sazonal", 3),
            dre = Dre("2025", 1_200_000, 120_000, 1_080_000, 520_000, 340_000, 220_000, 20_000, -40_000, 160_000),
            balanco = Balanco("2025", 320_000, 480_000, 800_000, 210_000, 190_000, 400_000, 800_000, 58, 28, 15),
            fluxo = FluxoCaixa("2025", 18_000, 8_000, 19_500),
            dividas = listOf(Divida("Banco Alfa", 120_000, 8_000, "2027-06")),
            garantias = listOf(Garantia("Recebíveis", "Agenda de cartões", 150_000)),
            documentosFaltantes = listOf("Balancete atualizado"),
            fatosOcultos =
                listOf(
                    FatoOculto(
                        "f1",
                        "Atraso pontual de um cliente regional",
                        "atraso carteira regional",
                        "medio",
                    ),
                    FatoOculto(
                        "f2",
                        "Processo trabalhista em fase final",
                        "passivo oculto trabalhista",
                        "alto",
                    ),
                ),
            criadoEm = 1,
        )

    private fun sessaoBase(
        fatosRevelados: List<String> = emptyList(),
        mensagens: List<Mensagem> = emptyList(),
    ) = SessaoConversa(
        id = "sessao-1",
        casoId = "caso-1",
        persona =
            PersonaCliente(
                nome = "Carla Mendes",
                idade = 42,
                cargo = "Sócia-administradora",
                temperamento = "cautelosa",
                estiloFala = "objetiva",
                prioridades = listOf("carência compatível com sazonalidade"),
                irritaCom = listOf("jargão sem explicação"),
                objecoes = listOf("parcela pesada nos meses de baixa"),
                naoAceita = "promessa de aprovacao imediata",
            ),
        mensagens = mensagens,
        fatosRevelados = fatosRevelados,
        humor = "cautelosa",
        criadaEm = 1,
        atualizadaEm = 1,
    )
}
