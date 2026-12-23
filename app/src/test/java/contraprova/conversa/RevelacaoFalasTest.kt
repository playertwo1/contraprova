package contraprova.conversa

import contraprova.analise.InvestigadorIa
import contraprova.analise.Pergunta
import contraprova.analise.SessaoAnalise
import contraprova.caso.*
import contraprova.ia.ErroIa
import contraprova.ia.Papel
import contraprova.ia.ProvedorIa
import contraprova.ia.TipoErroIa
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Test

/** B09: fala que declara mais de um fato oculto, ou cujo texto diverge dos ids, é rejeitada e regenerada com limite. */
class RevelacaoFalasTest {
    /** Devolve as respostas em ordem; repete a última quando a fila acaba. */
    private class Sequencia(
        private vararg val respostas: String,
        private val falha: ErroIa? = null,
    ) : ProvedorIa {
        val prompts = mutableListOf<String>()

        override suspend fun gerarJson(
            papel: Papel,
            prompt: String,
            schema: String,
            timeoutSegundos: Long,
        ): String {
            prompts += prompt
            falha?.let { throw it }
            return respostas[(prompts.size - 1).coerceAtMost(respostas.lastIndex)]
        }
    }

    private fun cliente(
        resposta: String,
        fatos: String,
    ) = """{"resposta":"$resposta","fatosRevelados":[$fatos],"humor":"neutro","encerrar":""}"""

    private fun investigador(
        resposta: String,
        fatos: String,
    ) = """{"resposta":"$resposta","fatosLiberados":[$fatos]}"""

    // --- cliente virtual ---

    @Test fun revelacaoMultiplaERejeitadaERegeneradaComCorrecaoNoPrompt() =
        runBlocking {
            val p =
                Sequencia(
                    cliente("Contamos tudo de uma vez.", "\"f1\",\"f2\""),
                    cliente("Os dividendos foram reinvestidos.", "\"f1\""),
                )
            val turno = ClienteVirtualIa(p).responder(caso(), sessao(), "Para onde foi o lucro?")
            assertEquals(listOf("f1"), turno.fatosRevelados)
            assertEquals(2, p.prompts.size)
            assertFalse(p.prompts[0].contains("REJEITADA"))
            assertTrue(p.prompts[1].contains("A TENTATIVA ANTERIOR FOI REJEITADA"))
            assertTrue(p.prompts[1].contains("mais de um fato oculto"))
        }

    @Test fun revelacaoMultiplaPersistenteFalhaAposOLimiteDeTentativas() =
        runBlocking {
            val p = Sequencia(cliente("Tudo de uma vez.", "\"f1\",\"f2\""))
            try {
                ClienteVirtualIa(p).responder(caso(), sessao(), "Pergunta")
                fail("esperava ErroIa")
            } catch (
                _: ErroIa,
            ) {
            }
            assertEquals(TENTATIVAS_REVELACAO, p.prompts.size)
        }

    @Test fun divergenciaTextoXIdsComFatoContadoSemDeclararERejeitada() =
        runBlocking {
            // O texto conta o fato f2 mas só f1 foi declarado.
            val p =
                Sequencia(
                    cliente(
                        "Reinvestimos os dividendos e também a empresa vendeu o galpão da matriz.",
                        "\"f1\"",
                    ),
                    cliente("Reinvestimos os dividendos.", "\"f1\""),
                )
            val turno = ClienteVirtualIa(p).responder(caso(), sessao(), "Para onde foi o lucro?")
            assertEquals(listOf("f1"), turno.fatosRevelados)
            assertEquals(2, p.prompts.size)
            assertTrue(p.prompts[1].contains("conta fato oculto que não foi declarado (f2)"))
        }

    @Test fun textoQueContaFatoSemNenhumIdDeclaradoTambemERejeitado() =
        runBlocking {
            val p =
                Sequencia(
                    cliente("A empresa vendeu o galpão da matriz.", ""),
                    cliente("Prefiro não detalhar isso agora.", ""),
                )
            val turno = ClienteVirtualIa(p).responder(caso(), sessao(), "Como está o caixa?")
            assertTrue(turno.fatosRevelados.isEmpty())
            assertEquals(2, p.prompts.size)
        }

    @Test fun fatoJaReveladoPodeSerRetomadoNoTextoSemRejeicao() =
        runBlocking {
            val p = Sequencia(cliente("Como eu disse, a empresa vendeu o galpão da matriz.", ""))
            val turno =
                ClienteVirtualIa(
                    p,
                ).responder(caso(), sessao().copy(fatosRevelados = listOf("f2")), "E sobre o galpão?")
            assertTrue(turno.fatosRevelados.isEmpty())
            assertEquals(1, p.prompts.size)
        }

    @Test fun gatilhoIndiretoRevelaUmFatoSemRejeicaoENoPromptHaInstrucao() =
        runBlocking {
            // Gerente fala de "sobra de caixa do ano passado", sem repetir as palavras do gatilho "destinação do lucro".
            val p = Sequencia(cliente("Preferimos manter o dinheiro dentro do negócio.", "\"f1\""))
            val turno =
                ClienteVirtualIa(
                    p,
                ).responder(caso(), sessao(), "O que fizeram com a sobra de caixa do ano passado?")
            assertEquals(listOf("f1"), turno.fatosRevelados)
            assertEquals(1, p.prompts.size)
            assertTrue(p.prompts[0].contains("indireta"))
            assertTrue(p.prompts[0].contains("destinação do lucro"))
        }

    @Test fun perguntaGenericaNaoRevelaFatoNemGastaTentativas() =
        runBlocking {
            val p = Sequencia(cliente("Temos os riscos de qualquer negócio.", ""))
            val turno = ClienteVirtualIa(p).responder(caso(), sessao(), "Tem algum risco?")
            assertTrue(turno.fatosRevelados.isEmpty())
            assertEquals(1, p.prompts.size)
            assertTrue(p.prompts[0].contains("pergunta genérica"))
        }

    @Test fun falhaDoProvedorNaoGastaTentativasNemViraErroDeRevelacao() =
        runBlocking {
            val original = ErroIa("cota", TipoErroIa.COTA)
            val p = Sequencia(cliente("x", ""), falha = original)
            try {
                ClienteVirtualIa(p).responder(caso(), sessao(), "Pergunta")
                fail("esperava ErroIa")
            } catch (
                e: ErroIa,
            ) {
                assertSame(original, e)
            }
            assertEquals(1, p.prompts.size)
        }

    // --- investigação (mesmo padrão) ---

    @Test fun investigadorRejeitaLiberacaoMultiplaERegenera() =
        runBlocking {
            val p =
                Sequencia(
                    investigador("Tudo de uma vez.", "\"f1\",\"f2\""),
                    investigador("Foi reinvestido.", "\"f1\""),
                )
            val pergunta =
                InvestigadorIa(p, {
                    1
                }, { "id" }).perguntar(caso(), sessaoAnalise(), "Para onde foi o lucro?")
            assertEquals(listOf("f1"), pergunta.fatosLiberados)
            assertEquals(2, p.prompts.size)
            assertTrue(p.prompts[1].contains("A TENTATIVA ANTERIOR FOI REJEITADA"))
        }

    @Test fun investigadorRejeitaDivergenciaTextoXIdsEFalhaAposOLimite() =
        runBlocking {
            val p = Sequencia(investigador("A empresa vendeu o galpão da matriz.", ""))
            try {
                InvestigadorIa(p, {
                    1
                }, { "id" }).perguntar(caso(), sessaoAnalise(), "Tem algum risco?")
                fail("esperava ErroIa")
            } catch (
                _: ErroIa,
            ) {
            }
            assertEquals(TENTATIVAS_REVELACAO, p.prompts.size)
        }

    @Test fun investigadorAceitaPerguntaGenericaSemLiberarNada() =
        runBlocking {
            val p = Sequencia(investigador("Não há nada específico a destacar.", ""))
            val pergunta =
                InvestigadorIa(p, {
                    1
                }, { "id" }).perguntar(caso(), sessaoAnalise(), "Tem algum risco?")
            assertTrue(pergunta.fatosLiberados.isEmpty())
            assertEquals(1, p.prompts.size)
        }

    @Test fun investigadorNaoConsideraFatoJaLiberadoComoNovo() =
        runBlocking {
            val p = Sequencia(investigador("Como disse, vendemos o galpão da matriz.", "\"f2\""))
            val anterior =
                Pergunta("p0", "E o galpão?", "Vendemos o galpão da matriz.", listOf("f2"), 1)
            val pergunta =
                InvestigadorIa(p, {
                    1
                }, { "id" }).perguntar(caso(), sessaoAnalise().copy(perguntas = listOf(anterior)), "Repita")
            assertTrue(pergunta.fatosLiberados.isEmpty())
            assertEquals(1, p.prompts.size)
        }

    private fun sessao() =
        SessaoConversa(
            "s",
            "c",
            persona =
                PersonaCliente(
                    "Ana",
                    40,
                    "Sócia",
                    "prudente",
                    "direta",
                    listOf(
                        "caixa",
                    ),
                    emptyList(),
                    listOf("garantias"),
                    "promessa",
                ),
            criadaEm = 1,
            atualizadaEm = 1,
        )

    private fun sessaoAnalise() = SessaoAnalise("s", "c", criadaEm = 1, atualizadaEm = 1)

    private fun caso() =
        Caso(
            "c",
            Empresa(
                "Fictícia",
                "Fictícia LTDA",
                "serviços",
                "Cidade/BR",
                2000,
                5,
                "Negócio fictício",
            ),
            Nivel.INICIANTE,
            false,
            Pedido(
                "capital",
                1000,
                12,
                "caixa",
                0,
            ),
            Dre("2025", 10000, 0, 10000, 5000, 2000, 3000, 0, 0, 3000),
            Balanco("2025", 1, 1, 2, 1, 0, 1, 2, 30, 20, 0),
            FluxoCaixa(
                "2025",
                3000,
                0,
                0,
            ),
            emptyList(),
            emptyList(),
            emptyList(),
            listOf(
                FatoOculto("f1", "Reinvestiu os dividendos", "destinação do lucro", "alto"),
                FatoOculto(
                    "f2",
                    "A empresa vendeu o galpão da matriz",
                    "patrimônio imobiliário",
                    "alto",
                ),
            ),
            1,
        )
}
