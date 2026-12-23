package contraprova.ia

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ErroChamadaOpenAiTest {
    @Test fun dnsEConexaoRecusadaSaoSemInternet() {
        assertEquals(
            TipoErroIa.SEM_INTERNET,
            erroChamadaOpenAi(java.net.UnknownHostException()).tipo,
        )
        assertEquals(TipoErroIa.SEM_INTERNET, erroChamadaOpenAi(java.net.ConnectException()).tipo)
    }

    @Test fun outrasFalhasNaoViramSemInternetEMostramACausa() {
        val erro = erroChamadaOpenAi(javax.net.ssl.SSLHandshakeException("x"))
        assertEquals(TipoErroIa.OUTRO, erro.tipo)
        assertTrue(erro.message!!.contains("SSLHandshakeException"))
    }
}
