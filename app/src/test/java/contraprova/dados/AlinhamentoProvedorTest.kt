package contraprova.dados

import contraprova.ia.Papel
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class AlinhamentoProvedorTest {
    @Test
    fun conectarGeminiComOpenAiDesconectadaAlinhaTodosOsPapeisParaGemini() {
        val inicial = ConfigApp()
        val alinhada =
            alinharPapeisAoConectar(
                atual = inicial,
                provedorConectado = TipoProvedorIa.GEMINI,
                outroProvedorConectado = false,
            )

        Papel.entries.forEach { papel ->
            assertEquals(TipoProvedorIa.GEMINI, alinhada.provedores[papel])
            assertEquals(MODELOS_SUGERIDOS_GEMINI.first(), alinhada.modelos[papel])
            assertEquals(EsforcoRaciocinio.MEDIO, alinhada.esforcos[papel])
            assertTrue(alinhada.esforcos.getValue(papel) in esforcosDisponiveis(TipoProvedorIa.GEMINI))
        }
        assertEquals(alinhada, decodificarConfig(codificarConfig(alinhada)))
    }

    @Test
    fun conectarOpenAiComGeminiDesconectadaETodosEmGeminiAlinhaTodosParaOpenAi() {
        val todosGemini = ConfigApp().aplicarProvedorEmTodos(TipoProvedorIa.GEMINI, EsforcoRaciocinio.ALTO)
        val alinhada =
            alinharPapeisAoConectar(
                atual = todosGemini,
                provedorConectado = TipoProvedorIa.OPENAI,
                outroProvedorConectado = false,
            )

        Papel.entries.forEach { papel ->
            assertEquals(TipoProvedorIa.OPENAI, alinhada.provedores[papel])
            assertEquals(MODELOS_SUGERIDOS_OPENAI.first(), alinhada.modelos[papel])
            assertEquals(EsforcoRaciocinio.MEDIO, alinhada.esforcos[papel])
        }
    }

    @Test
    fun conectarSegundoProvedorPreservaPapeisExistentes() {
        val inicial = ConfigApp(modelos = MODELOS_PADRAO + (Papel.AVALIADOR to "gpt-6-luna"))
        val resultado =
            alinharPapeisAoConectar(
                atual = inicial,
                provedorConectado = TipoProvedorIa.GEMINI,
                outroProvedorConectado = true,
            )

        assertEquals(inicial, resultado)
    }

    @Test
    fun conectarMesmoProvedorJaAlinhadoPreservaModelosPersonalizados() {
        val customGemini =
            ConfigApp(
                provedores = Papel.entries.associateWith { TipoProvedorIa.GEMINI },
                modelos = Papel.entries.associateWith { "gemini-3.1-pro" },
                esforcos = Papel.entries.associateWith { EsforcoRaciocinio.ALTO },
            )
        val resultado =
            alinharPapeisAoConectar(
                atual = customGemini,
                provedorConectado = TipoProvedorIa.GEMINI,
                outroProvedorConectado = false,
            )

        assertEquals(customGemini, resultado)
    }

    @Test
    fun aplicarProvedorEmTodosLimitaEsforcoMuitoAltoAoTrocarParaGemini() {
        val openAiComMuitoAlto =
            ConfigApp(
                esforcos =
                    mapOf(
                        Papel.GERADOR to EsforcoRaciocinio.BAIXO,
                        Papel.PERSONA to EsforcoRaciocinio.MEDIO,
                        Papel.CONTRAPROVA to EsforcoRaciocinio.ALTO,
                        Papel.AVALIADOR to EsforcoRaciocinio.MUITO_ALTO,
                    ),
            )

        val gemini = openAiComMuitoAlto.aplicarProvedorEmTodos(TipoProvedorIa.GEMINI)

        Papel.entries.forEach { papel ->
            assertEquals(TipoProvedorIa.GEMINI, gemini.provedores[papel])
            assertEquals(MODELOS_SUGERIDOS_GEMINI.first(), gemini.modelos[papel])
            assertTrue(gemini.esforcos.getValue(papel) in esforcosDisponiveis(TipoProvedorIa.GEMINI))
        }
        assertEquals(EsforcoRaciocinio.BAIXO, gemini.esforcos[Papel.GERADOR])
        assertEquals(EsforcoRaciocinio.MEDIO, gemini.esforcos[Papel.PERSONA])
        assertEquals(EsforcoRaciocinio.ALTO, gemini.esforcos[Papel.CONTRAPROVA])
        assertEquals(EsforcoRaciocinio.ALTO, gemini.esforcos[Papel.AVALIADOR])
    }

    @Test
    fun aplicarProvedorEmTodosParaOpenAiAtualizaTodosOsPapeis() {
        val gemini = ConfigApp().aplicarProvedorEmTodos(TipoProvedorIa.GEMINI, EsforcoRaciocinio.ALTO)
        val openAi = gemini.aplicarProvedorEmTodos(TipoProvedorIa.OPENAI)

        Papel.entries.forEach { papel ->
            assertEquals(TipoProvedorIa.OPENAI, openAi.provedores[papel])
            assertEquals(MODELOS_SUGERIDOS_OPENAI.first(), openAi.modelos[papel])
            assertEquals(EsforcoRaciocinio.ALTO, openAi.esforcos[papel])
        }
    }
}
