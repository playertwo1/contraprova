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
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test

class GuardrailsRevelacaoTest {
    private class ProvedorSequencia(
        private vararg val respostas: String,
    ) : ProvedorIa {
        val prompts = mutableListOf<String>()

        override suspend fun gerarJson(
            papel: Papel,
            prompt: String,
            schema: String,
            timeoutSegundos: Long,
        ): String {
            prompts += prompt
            return respostas[(prompts.size - 1).coerceAtMost(respostas.lastIndex)]
        }
    }

    // --- Teto local de TipoPergunta (tentativa 1) ---

    @Test fun classificadorLocalLimitaSaudacaoAbertaDirecionadaInvestigativaETecnica() {
        val fatos = casoComFatos().fatosOcultos

        assertEquals(TipoPergunta.NENHUMA, classificarTetoLocalPergunta("Bom dia!", emptyList(), fatos))
        assertEquals(TipoPergunta.NENHUMA, classificarTetoLocalPergunta("Oi, tudo bem?", emptyList(), fatos))
        assertEquals(
            TipoPergunta.NENHUMA,
            classificarTetoLocalPergunta("Você assistiu ao jogo de futebol ontem?", emptyList(), fatos),
        )

        assertEquals(
            TipoPergunta.ABERTA,
            classificarTetoLocalPergunta("Está tudo bem com a empresa?", emptyList(), fatos),
        )
        assertEquals(
            TipoPergunta.ABERTA,
            classificarTetoLocalPergunta("Como vai a operação?", emptyList(), fatos),
        )
        assertEquals(
            TipoPergunta.ABERTA,
            classificarTetoLocalPergunta("Tem algum risco no negócio?", emptyList(), fatos),
        )

        // Direcionada ao gatilho "hipoteca" / "imóvel", mas sem histórico do cliente -> não sobe para INVESTIGATIVA.
        assertEquals(
            TipoPergunta.DIRECIONADA,
            classificarTetoLocalPergunta("Esse imóvel tem alguma hipoteca?", emptyList(), fatos),
        )

        // Com fala anterior do cliente sobre o imóvel/garantia -> permite INVESTIGATIVA.
        val historicoComCliente =
            listOf(
                Mensagem("g1", Autor.GERENTE, "Como está o negócio?", 1),
                Mensagem("c1", Autor.CLIENTE, "Estamos avaliando colocar o galpão da matriz na operação.", 2),
            )
        assertEquals(
            TipoPergunta.INVESTIGATIVA,
            classificarTetoLocalPergunta("Você mencionou o galpão da matriz, ele tem alguma hipoteca?", historicoComCliente, fatos),
        )

        // Pergunta técnica com impacto no negócio -> permite TECNICA_COM_IMPACTO.
        assertEquals(
            TipoPergunta.TECNICA_COM_IMPACTO,
            classificarTetoLocalPergunta(
                "Qual é o impacto da concentração da receita no fluxo de caixa se a rede alongar o prazo?",
                emptyList(),
                fatos,
            ),
        )
    }

    @Test fun tentativaUmBloqueiaAutopromocaoEmTodosOsCincoNiveisParaSaudacaoEForaDeTema() =
        runBlocking {
            val caso = casoComFatos()
            val mensagensBloqueadas = listOf("Bom dia, tudo certo?", "O trânsito estava pesado hoje.")
            for (nivel in 1..5) {
                for (falaGerente in mensagensBloqueadas) {
                    val provedor =
                        ProvedorSequencia(
                            respostaTurno(
                                resposta = "Cerca de 62% da receita vem de uma única rede de supermercados.",
                                fatos = listOf("f1"),
                                tipoPergunta = "TECNICA_COM_IMPACTO",
                            ),
                            respostaTurno(
                                resposta = "Bom dia, podemos conversar sim.",
                                fatos = emptyList(),
                                tipoPergunta = "NENHUMA",
                            ),
                        )
                    val turno = ClienteVirtualIa(provedor).responder(caso, sessao(nivel), falaGerente)
                    assertTrue("nível $nivel / '$falaGerente' não deveria liberar fato", turno.fatosRevelados.isEmpty())
                    assertEquals("nível $nivel / '$falaGerente' deveria rejeitar tentativa 1", 2, provedor.prompts.size)
                    assertTrue(provedor.prompts[1].contains("insuficiente para revelar fato neste nível"))
                }
            }
        }

    @Test fun tentativaUmBloqueiaAutopromocaoDePerguntaGenericaNosNiveisTresAQuatroECinco() =
        runBlocking {
            val caso = casoComFatos()
            val perguntaGenerica = "Está tudo bem com a empresa?"

            // Nos níveis 1 e 2, pergunta aberta é aceita (1 chamada no caminho feliz).
            for (nivel in listOf(1, 2)) {
                val provedor =
                    ProvedorSequencia(
                        respostaTurno(
                            resposta = "Nossa receita depende muito de uma rede grande.",
                            fatos = listOf("f1"),
                            tipoPergunta = "DIRECIONADA",
                        ),
                    )
                val turno = ClienteVirtualIa(provedor).responder(caso, sessao(nivel), perguntaGenerica)
                assertEquals(listOf("f1"), turno.fatosRevelados)
                assertEquals(1, provedor.prompts.size)
            }

            // Nos níveis 3, 4 e 5, teto local ABERTA bloqueia mesmo que o modelo reporte TECNICA_COM_IMPACTO.
            for (nivel in listOf(3, 4, 5)) {
                val provedor =
                    ProvedorSequencia(
                        respostaTurno(
                            resposta = "Nossa receita depende muito de uma rede grande.",
                            fatos = listOf("f1"),
                            tipoPergunta = "TECNICA_COM_IMPACTO",
                        ),
                        respostaTurno(
                            resposta = "No geral seguimos tocando o dia a dia por aqui.",
                            fatos = emptyList(),
                            tipoPergunta = "ABERTA",
                        ),
                    )
                val turno = ClienteVirtualIa(provedor).responder(caso, sessao(nivel), perguntaGenerica)
                assertTrue("nível $nivel deveria bloquear revelação", turno.fatosRevelados.isEmpty())
                assertEquals(2, provedor.prompts.size)
            }
        }

    @Test fun nivelQuatroExigeSobreposicaoComFalaAnteriorDoClienteParaInvestigativa() =
        runBlocking {
            val caso = casoComFatos()
            val perguntaSemHistorico = "Esse imóvel tem alguma hipoteca?"

            // Sem fala anterior do cliente, teto é DIRECIONADA -> bloqueado no nível 4 mesmo se IA reportar INVESTIGATIVA.
            val provedorSemHistorico =
                ProvedorSequencia(
                    respostaTurno(
                        resposta = "Sim, existe um ônus anterior no imóvel.",
                        fatos = listOf("f2"),
                        tipoPergunta = "INVESTIGATIVA",
                    ),
                    respostaTurno(
                        resposta = "Preciso conferir a documentação com calma antes de comentar.",
                        fatos = emptyList(),
                        tipoPergunta = "DIRECIONADA",
                    ),
                )
            val turnoBloqueado = ClienteVirtualIa(provedorSemHistorico).responder(caso, sessao(4), perguntaSemHistorico)
            assertTrue(turnoBloqueado.fatosRevelados.isEmpty())
            assertEquals(2, provedorSemHistorico.prompts.size)

            // Com fala anterior do cliente mencionando o imóvel, teto sobe para INVESTIGATIVA -> aceito em 1 chamada.
            val historico =
                listOf(
                    Mensagem("g1", Autor.GERENTE, "Quais bens vocês pensam em usar?", 1),
                    Mensagem("c1", Autor.CLIENTE, "Pensamos em oferecer o imóvel da sede.", 2),
                )
            val provedorComHistorico =
                ProvedorSequencia(
                    respostaTurno(
                        resposta = "Esse imóvel já tem uma hipoteca de primeiro grau.",
                        fatos = listOf("f2"),
                        tipoPergunta = "INVESTIGATIVA",
                    ),
                )
            val turnoAceito =
                ClienteVirtualIa(provedorComHistorico).responder(
                    caso,
                    sessao(4, historico),
                    "Sobre o imóvel da sede que você citou, ele tem hipoteca?",
                )
            assertEquals(listOf("f2"), turnoAceito.fatosRevelados)
            assertEquals(1, provedorComHistorico.prompts.size)
        }

    // --- Detecção de vazamento parafraseado e numérico em problemaRevelacao ---

    @Test fun problemaRevelacaoRejeitaParafrasePorSobreposicaoDeTokensENumerosDistintivos() {
        val fatos = casoComFatos().fatosOcultos

        // Parafraseado por tokens significativos (sem substring literal da descrição).
        val porTokens =
            problemaRevelacao(
                texto = "O prédio oferecido já possui uma hipoteca antiga com um banco regional.",
                declarados = emptyList(),
                fatosOcultos = fatos,
                jaRevelados = emptySet(),
            )
        assertNotNull("deveria rejeitar paráfrase por tokens (hipoteca + regional)", porTokens)
        assertTrue(porTokens!!.contains("f2"))

        // Parafraseado por percentual distintivo (62%) sem repetir as palavras do fato.
        val porPercentual =
            problemaRevelacao(
                texto = "Um único comprador concentra 62% das nossas entradas.",
                declarados = emptyList(),
                fatosOcultos = fatos,
                jaRevelados = emptySet(),
            )
        assertNotNull("deveria rejeitar vazamento por percentual distintivo", porPercentual)
        assertTrue(porPercentual!!.contains("f1"))

        // Parafraseado por valor monetário distintivo em formato equivalente (R$ 180.000,00 vs R$ 180 mil).
        val porValor =
            problemaRevelacao(
                texto = "Estamos planejando colocar R$ 180.000,00 em uma reforma nova.",
                declarados = emptyList(),
                fatosOcultos = fatos,
                jaRevelados = emptySet(),
            )
        assertNotNull("deveria rejeitar vazamento por valor monetário equivalente", porValor)
        assertTrue(porValor!!.contains("f3"))
    }

    @Test fun problemaRevelacaoAceitaNumerosDoDossieVisivelEDeFatosJaRevelados() {
        val caso = casoComFatos()
        val persona = personaLimpa()
        val dossieJson = Json.encodeToString(filtrarDossieParaCliente(caso, persona))
        val (numerosPermitidos, tokensPermitidos) = extrairPermitidosDeContexto(dossieJson)

        // 50 mil (pedido.valor = 50_000), 24 meses (prazoMeses = 24), 30 dias (PMR = 30) estão no dossiê visível.
        val respostaDossie =
            problemaRevelacao(
                texto = "Nosso pedido é de R$ 50 mil em 24 meses e recebemos em média com 30 dias, com caixa equilibrado.",
                declarados = emptyList(),
                fatosOcultos = caso.fatosOcultos,
                jaRevelados = emptySet(),
                numerosPermitidos = numerosPermitidos,
                tokensPermitidos = tokensPermitidos,
            )
        assertNull("números do dossiê visível não devem gerar falso positivo: $respostaDossie", respostaDossie)

        // Número de um fato já revelado (f1 tem 62% e 90 dias) pode ser retomado livremente.
        val respostaJaRevelado =
            problemaRevelacao(
                texto = "Como eu comentei antes, os 62% daquela rede em 90 dias pesam bastante.",
                declarados = emptyList(),
                fatosOcultos = caso.fatosOcultos,
                jaRevelados = setOf("f1"),
                numerosPermitidos = numerosPermitidos,
                tokensPermitidos = tokensPermitidos,
            )
        assertNull("números de fatos já revelados devem ser aceitos: $respostaJaRevelado", respostaJaRevelado)

        // Vocabulário financeiro genérico não dispara falso positivo.
        val respostaGenerica =
            problemaRevelacao(
                texto = "Preciso entender a taxa, o prazo, as parcelas e a garantia antes de fechar crédito com o banco.",
                declarados = emptyList(),
                fatosOcultos = caso.fatosOcultos,
                jaRevelados = emptySet(),
                numerosPermitidos = numerosPermitidos,
                tokensPermitidos = tokensPermitidos,
            )
        assertNull("termos financeiros genéricos não devem gerar falso positivo: $respostaGenerica", respostaGenerica)
    }

    @Test fun clienteVirtualRejeitaERegeneraRespostaComVazamentoParafraseado() =
        runBlocking {
            val caso = casoComFatos()
            val provedor =
                ProvedorSequencia(
                    respostaTurno(
                        resposta = "Um único comprador concentra 62% das nossas entradas hoje.",
                        fatos = emptyList(),
                        tipoPergunta = "ABERTA",
                    ),
                    respostaTurno(
                        resposta = "Nosso pedido é de R$ 50 mil para reforçar o giro nos próximos meses.",
                        fatos = emptyList(),
                        tipoPergunta = "ABERTA",
                    ),
                )
            val turno = ClienteVirtualIa(provedor).responder(caso, sessao(3), "Como está a empresa?")
            assertEquals(2, provedor.prompts.size)
            assertTrue(provedor.prompts[1].contains("conta fato oculto que não foi declarado (f1)"))
            assertEquals("Nosso pedido é de R$ 50 mil para reforçar o giro nos próximos meses.", turno.resposta)
        }

    // --- GeradorPersonaIa: remoção de fatosOcultos do prompt e validação antivasamento ---

    @Test fun geradorPersonaNuncaEnviaFatosOcultosNoPrompt() =
        runBlocking {
            val caso =
                casoComFatos().copy(
                    empresa =
                        casoComFatos().empresa.copy(
                            historia = "Negócio familiar há 20 anos. O imóvel oferecido já tem hipoteca de primeiro grau com um banco regional.",
                        ),
                )
            val provedor = ProvedorSequencia(jsonPersonaLimpa())
            GeradorPersonaIa(provedor).gerar(caso)

            val prompt = provedor.prompts.single()
            assertFalse("prompt não deve conter chave fatosOcultos", prompt.contains("fatosOcultos"))
            assertFalse("prompt não deve conter descrição do fato f1", prompt.contains("rede de supermercados"))
            assertFalse("prompt não deve conter gatilho do fato f1", prompt.contains("maior cliente"))
            assertFalse("prompt não deve conter descrição do fato f2", prompt.contains("hipoteca de primeiro grau"))
            assertFalse("prompt não deve conter número do fato f3", prompt.contains("180 mil"))
        }

    @Test fun geradorPersonaRejeitaERegeneraQuandoQualquerCampoVazaFatoOculto() =
        runBlocking {
            val caso = casoComFatos()
            val vazamentoPorToken =
                jsonPersonaLimpa(
                    historia = "Assumiu o negócio e sabe que o prédio tem uma hipoteca com banco regional.",
                )
            val vazamentoPorNumero =
                jsonPersonaLimpa(
                    exemplosFala = """[{"gerente":"Como estão as vendas?","cliente":"Um comprador puxa 62% de tudo aqui."}]""",
                )
            val limpa = jsonPersonaLimpa()

            val provedor = ProvedorSequencia(vazamentoPorToken, vazamentoPorNumero, limpa)
            val persona = GeradorPersonaIa(provedor).gerar(caso)

            assertEquals("Carla Fictícia", persona.nome)
            assertEquals(3, provedor.prompts.size)
            assertTrue(provedor.prompts[1].contains("A TENTATIVA ANTERIOR FOI REJEITADA"))
            assertTrue(provedor.prompts[1].contains("historia"))
            assertTrue(provedor.prompts[2].contains("exemplosFala.cliente"))
        }

    @Test fun geradorPersonaFalhaQuandoTodasAsTentativasVazamFatoOculto() =
        runBlocking {
            val caso = casoComFatos()
            val vazamento =
                jsonPersonaLimpa(
                    aberturaTipica = "Precisamos investir R$ 180.000,00 na expansão nova.",
                )
            val provedor = ProvedorSequencia(vazamento)
            try {
                GeradorPersonaIa(provedor).gerar(caso)
                fail("esperava ErroIa após esgotar tentativas")
            } catch (erro: ErroIa) {
                assertTrue(erro.message!!.contains("fatos ocultos"))
            }
            assertEquals(3, provedor.prompts.size)
        }

    @Test fun geradorPersonaAceitaNumerosPublicosDoDossieSemFalsoPositivo() =
        runBlocking {
            val caso = casoComFatos()
            val comNumeroPublico =
                jsonPersonaLimpa(
                    historia = "Fundada em 2005, hoje busca R$ 50 mil em 24 meses para giro.",
                )
            val provedor = ProvedorSequencia(comNumeroPublico)
            val persona = GeradorPersonaIa(provedor).gerar(caso)
            assertEquals("Carla Fictícia", persona.nome)
            assertEquals(1, provedor.prompts.size)
        }

    private fun sessao(
        nivel: Int?,
        mensagens: List<Mensagem> = emptyList(),
    ) = SessaoConversa(
        id = "s-guard",
        casoId = "c-guard",
        persona = personaLimpa(),
        mensagens = mensagens,
        criadaEm = 1,
        atualizadaEm = 1,
        nivelDificuldade = nivel,
    )

    private fun personaLimpa() =
        PersonaCliente(
            nome = "Carla Fictícia",
            idade = 44,
            cargo = "Diretora financeira",
            temperamento = "Cauteloso",
            estiloFala = "Direta e prática.",
            prioridades = listOf("fluxo de caixa", "prazo"),
            irritaCom = listOf("pressa"),
            objecoes = listOf("taxa alta", "garantia"),
            naoAceita = "promessa vaga",
        )

    private fun respostaTurno(
        resposta: String,
        fatos: List<String>,
        tipoPergunta: String,
    ): String {
        val fatosJson = fatos.joinToString(",") { "\"$it\"" }
        return """{"resposta":"$resposta","fatosRevelados":[$fatosJson],"humor":"neutro","encerrar":"","confianca":2,"preocupacaoAberta":"","motivoConfianca":"","tipoPergunta":"$tipoPergunta","tipoEncerramento":""}"""
    }

    private fun jsonPersonaLimpa(
        historia: String = "Toca a operação com a família desde 2005.",
        aberturaTipica: String = "Bom dia, vamos direto aos números do pedido.",
        exemplosFala: String = """[{"gerente":"Como posso ajudar?","cliente":"Quero entender parcela e prazo."}]""",
    ) = """{"nome":"Carla Fictícia","idade":44,"cargo":"Diretora financeira","temperamento":"Cauteloso","estiloFala":"Direta e prática.","prioridades":["caixa"],"irritaCom":["pressa"],"objecoes":["taxa alta","prazo curto"],"naoAceita":"promessa vaga","historia":"$historia","crencas":["prefere conta clara"],"sabe":["fluxo de caixa"],"naoSabe":["normas internas do banco"],"pessoasEmVolta":["sócio operacional"],"quandoConfia":"mostra planilhas","quandoDesconfia":"fica curta nas respostas","aberturaTipica":"$aberturaTipica","exemplosFala":$exemplosFala}"""

    private fun casoComFatos() =
        Caso(
            id = "c-guard",
            empresa = Empresa("Padaria Sol", "Padaria Sol LTDA", "alimentos", "Cidade/BR", 2005, 12, "Negócio familiar"),
            nivel = Nivel.INTERMEDIARIO,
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
                    FatoOculto(
                        "f1",
                        "Cerca de 62% da receita vem de uma única rede de supermercados, que pediu para alongar o prazo de pagamento de 45 para 90 dias.",
                        "qual parcela da receita vem do maior cliente e como ele paga",
                        "alto",
                    ),
                    FatoOculto(
                        "f2",
                        "O imóvel oferecido já tem hipoteca de primeiro grau com um banco regional, cujo saldo equivale a cerca de 35% do valor avaliado.",
                        "se o imóvel tem algum ônus ou hipoteca registrada",
                        "alto",
                    ),
                    FatoOculto(
                        "f3",
                        "Planeja expandir a operação com investimento estimado de R$ 180 mil nos próximos 6 meses.",
                        "sobre planos de expansão ou investimentos futuros",
                        "medio",
                    ),
                ),
            criadoEm = 1,
        )
}
