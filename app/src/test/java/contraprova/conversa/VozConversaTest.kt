package contraprova.conversa

import android.speech.SpeechRecognizer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class VozConversaTest {
    @Test fun mesclarTextoDitadoTrataRascunhoVazioExistenteEDitadoEmBranco() {
        assertEquals("Bom dia", mesclarTextoDitado("", "  Bom dia  "))
        assertEquals("Olá, tudo bem?", mesclarTextoDitado("Olá,", "tudo bem?"))
        assertEquals("Olá, tudo bem?", mesclarTextoDitado("Olá,   ", "  tudo bem? "))
        assertEquals("Rascunho intacto", mesclarTextoDitado("Rascunho intacto", "   "))
    }

    @Test fun textoConsentimentoDitadoDiferenciaProcessamentoLocalERemoto() {
        val local = textoConsentimentoDitado(reconhecimentoLocalDisponivel = true)
        val remoto = textoConsentimentoDitado(reconhecimentoLocalDisponivel = false)
        assertTrue(local.contains("local"))
        assertTrue(local.contains("pt-BR"))
        assertTrue(remoto.contains("servidores"))
        assertTrue(remoto.contains("pt-BR"))
    }

    @Test fun mensagemErroReconhecimentoTraduzCodigosDoAndroidParaMensagensClaras() {
        assertTrue(
            mensagemErroReconhecimento(SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS)
                .contains("Permissão"),
        )
        assertTrue(
            mensagemErroReconhecimento(SpeechRecognizer.ERROR_NETWORK)
                .contains("conexão"),
        )
        assertTrue(
            mensagemErroReconhecimento(SpeechRecognizer.ERROR_NO_MATCH)
                .contains("entender"),
        )
        assertTrue(
            mensagemErroReconhecimento(SpeechRecognizer.ERROR_AUDIO)
                .contains("microfone"),
        )
        assertTrue(
            mensagemErroReconhecimento(SpeechRecognizer.ERROR_RECOGNIZER_BUSY)
                .contains("ocupado"),
        )
        assertTrue(
            mensagemErroReconhecimento(999)
                .contains("Continue digitando"),
        )
    }
}
