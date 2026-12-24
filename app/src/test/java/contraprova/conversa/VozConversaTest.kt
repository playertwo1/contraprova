package contraprova.conversa

import android.speech.SpeechRecognizer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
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

    @Test fun reconhecedorVozAndroidAdiaChecagemDeDisponibilidadeECacheiaResultado() {
        var chamadasLocal = 0
        var chamadasRemoto = 0
        val reconhecedor =
            ReconhecedorVozAndroid(
                checarLocal = {
                    chamadasLocal++
                    false
                },
                checarRemoto = {
                    chamadasRemoto++
                    true
                },
            )
        assertEquals(0, chamadasLocal)
        assertEquals(0, chamadasRemoto)

        // Cancelar e liberar sem iniciar nunca devem disparar checagem ou IPC.
        reconhecedor.cancelar()
        reconhecedor.liberar()
        assertEquals(0, chamadasLocal)
        assertEquals(0, chamadasRemoto)

        val primeira = reconhecedor.verificarDisponibilidade()
        val segunda = reconhecedor.verificarDisponibilidade()
        assertEquals(true to false, primeira)
        assertEquals(primeira, segunda)
        assertTrue(reconhecedor.disponivel)
        assertFalse(reconhecedor.reconhecimentoLocalDisponivel)
        assertEquals(1, chamadasLocal)
        assertEquals(1, chamadasRemoto)
    }

    @Test fun leitorVozAndroidAdiaFocoETtsAtePrimeiraFala() {
        var focosCriados = 0
        var ttsCriados = 0
        val leitor =
            LeitorVozAndroid(
                criarFoco = {
                    focosCriados++
                    error("foco não deveria ser criado sem TTS")
                },
                criarTts = { _ ->
                    ttsCriados++
                    null
                },
            )
        assertTrue(leitor.disponivel)
        assertEquals(0, focosCriados)
        assertEquals(0, ttsCriados)

        leitor.parar()
        assertEquals(0, focosCriados)
        assertEquals(0, ttsCriados)

        var erroRecebido: String? = null
        var terminou = false
        leitor.falar("m1", "Olá", aoTerminar = { terminou = true }, aoErro = { erroRecebido = it })
        assertEquals(1, ttsCriados)
        assertEquals(0, focosCriados)
        assertTrue(terminou)
        assertTrue(erroRecebido != null)
        assertFalse(leitor.disponivel)
    }

    @Test fun leitorVozAndroidLiberadoSemFalarNaoCriaTtsNemFoco() {
        var focosCriados = 0
        var ttsCriados = 0
        val leitor =
            LeitorVozAndroid(
                criarFoco = {
                    focosCriados++
                    error("foco não deveria ser criado")
                },
                criarTts = { _ ->
                    ttsCriados++
                    null
                },
            )
        leitor.liberar()
        assertFalse(leitor.disponivel)
        assertEquals(0, focosCriados)
        assertEquals(0, ttsCriados)
    }
}
