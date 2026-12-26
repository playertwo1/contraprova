package contraprova.ia

import org.junit.Assert.assertEquals
import org.junit.Test
import java.net.ConnectException
import java.net.NoRouteToHostException
import java.net.UnknownHostException
import java.nio.channels.UnresolvedAddressException
import javax.net.ssl.SSLHandshakeException

class ErroChamadaGeminiTest {
    @Test
    fun falhasDeAlcanceSaoClassificadasComoSemInternetComHostDoGoogle() {
        val falhas =
            listOf(
                UnknownHostException() to "UnknownHostException",
                ConnectException() to "ConnectException",
                NoRouteToHostException() to "NoRouteToHostException",
                UnresolvedAddressException() to "UnresolvedAddressException",
            )
        for ((excecao, nomeClasse) in falhas) {
            val erro = erroChamadaGemini(excecao)
            assertEquals(TipoErroIa.SEM_INTERNET, erro.tipo)
            assertEquals(
                "Não foi possível alcançar generativelanguage.googleapis.com ($nomeClasse).",
                erro.message,
            )
        }
    }

    @Test
    fun outrasFalhasNaoViramSemInternetEMostramACausaComArtigoMasculino() {
        val erro = erroChamadaGemini(SSLHandshakeException("x"))
        assertEquals(TipoErroIa.OUTRO, erro.tipo)
        assertEquals("Falha ao chamar o Google AI Studio (SSLHandshakeException).", erro.message)
    }
}
