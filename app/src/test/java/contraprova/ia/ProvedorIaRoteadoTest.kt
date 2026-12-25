package contraprova.ia

import contraprova.dados.TipoProvedorIa
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Test

class ProvedorIaRoteadoTest {
    private class ProvedorRegistrado(
        private val nome: String,
    ) : ProvedorIa {
        val papeis = mutableListOf<Papel>()

        override suspend fun gerarJson(
            papel: Papel,
            prompt: String,
            schema: String,
            timeoutSegundos: Long,
        ): String {
            papeis += papel
            return nome
        }
    }

    @Test
    fun roteiaPapelPorPapelConformeConfiguracao() =
        runBlocking {
            val openAi = ProvedorRegistrado("openai")
            val gemini = ProvedorRegistrado("gemini")
            val provedores =
                mutableMapOf(
                    Papel.PERSONA to TipoProvedorIa.GEMINI,
                    Papel.AVALIADOR to TipoProvedorIa.OPENAI,
                )
            val roteado =
                ProvedorIaRoteado(
                    provedorDe = { papel -> provedores.getValue(papel) },
                    openAi = openAi,
                    gemini = gemini,
                )

            assertEquals("gemini", roteado.gerarJson(Papel.PERSONA, "p", "{}", 5))
            assertEquals("openai", roteado.gerarJson(Papel.AVALIADOR, "p", "{}", 5))
            assertEquals(listOf(Papel.PERSONA), gemini.papeis)
            assertEquals(listOf(Papel.AVALIADOR), openAi.papeis)
        }

    @Test
    fun releConfiguracaoASCadaChamada() =
        runBlocking {
            val openAi = ProvedorRegistrado("openai")
            val gemini = ProvedorRegistrado("gemini")
            val provedores = mutableMapOf(Papel.GERADOR to TipoProvedorIa.OPENAI)
            val roteado =
                ProvedorIaRoteado(
                    provedorDe = { papel -> provedores.getValue(papel) },
                    openAi = openAi,
                    gemini = gemini,
                )

            assertEquals("openai", roteado.gerarJson(Papel.GERADOR, "p", "{}", 5))
            provedores[Papel.GERADOR] = TipoProvedorIa.GEMINI
            assertEquals("gemini", roteado.gerarJson(Papel.GERADOR, "p", "{}", 5))
            assertEquals(listOf(Papel.GERADOR), openAi.papeis)
            assertEquals(listOf(Papel.GERADOR), gemini.papeis)
        }
}
