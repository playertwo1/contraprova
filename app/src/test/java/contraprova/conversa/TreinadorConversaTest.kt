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
