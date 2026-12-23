package contraprova

import org.junit.Assert.assertEquals
import org.junit.Test

class NormalizacaoTextoTest {
    @Test fun normalizarSemAcentosRemoveDiacriticosEConverteParaMinusculas() {
        assertEquals("acao, credito e operacao pj!", normalizarSemAcentos("Ação, CRÉDITO e Operação PJ!"))
        assertEquals("nao", normalizarSemAcentos("NÃO"))
        assertEquals("  espacos   preservados  ", normalizarSemAcentos("  Espaços   Preservados  "))
        assertEquals("", normalizarSemAcentos(""))
    }

    @Test fun normalizarAlfanumericoSubstituiPontuacaoEEspacosETrim() {
        assertEquals(
            "qual e o prazo medio de recebimento 58 dias",
            normalizarAlfanumerico("  Qual é o prazo médio de recebimento (58 dias)?!  "),
        )
        assertEquals("r 180 000 00", normalizarAlfanumerico("R$ 180.000,00"))
        assertEquals("", normalizarAlfanumerico(""))
        assertEquals("", normalizarAlfanumerico("   --- !!!   "))
    }

    @Test fun normalizarEspacosColapsaEspacosEPreservaPontuacao() {
        assertEquals(
            "fluxo de caixa: r$ 18.000,00 (mensal)!",
            normalizarEspacos("  Fluxo   de\tcaixa:\nR$ 18.000,00  (mensal)!  "),
        )
        assertEquals("citacao, com; pontuacao.", normalizarEspacos("Citação,   com;\tpontuação."))
        assertEquals("", normalizarEspacos(""))
        assertEquals("", normalizarEspacos("   \n\t  "))
    }
}
