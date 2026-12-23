package contraprova.analise

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ConfiancaTest {
    @Test fun variacaoEDepoisMenosAntesEOpcional() {
        assertEquals(-15, variacaoConfianca(80, 65))
        assertEquals(20, variacaoConfianca(50, 70))
        assertEquals(0, variacaoConfianca(40, 40))
        assertNull(variacaoConfianca(null, 70))
        assertNull(variacaoConfianca(70, null))
    }

    @Test fun textoMostraMudancaEAvisaQueNaoEProbabilidade() {
        assertEquals(
            "Confiança antes da contraprova: 80% · depois: 65% · caiu 15 pontos.",
            textoMudancaConfianca(80, 65),
        )
        assertEquals(
            "Confiança antes da contraprova: 50% · depois: 51% · subiu 1 ponto.",
            textoMudancaConfianca(50, 51),
        )
        assertEquals(
            "Confiança antes da contraprova: 60% · depois: 60% · não mudou.",
            textoMudancaConfianca(60, 60),
        )
        assertEquals(
            "Confiança antes da contraprova: não registrada · depois: 70%.",
            textoMudancaConfianca(null, 70),
        )
        assertTrue(AVISO_CONFIANCA.contains("Indicador exploratório"))
        assertTrue(AVISO_CONFIANCA.contains("Não é a probabilidade"))
    }

    @Test fun sessaoAntigaSemConfiancaContinuaLegivel() {
        val antiga =
            kotlinx.serialization.json.Json.decodeFromString<SessaoAnalise>(
                """{"id":"s","casoId":"c","criadaEm":1,"atualizadaEm":2}""",
            )
        assertNull(antiga.confiancaAntes)
        assertNull(antiga.confiancaDepois)
    }
}
