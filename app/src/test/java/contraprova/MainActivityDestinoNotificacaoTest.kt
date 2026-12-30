package contraprova

import android.content.Intent
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class MainActivityDestinoNotificacaoTest {
    @Test
    fun rotasLocaisNovasNaoEntramPeloExtraDeNotificacao() {
        listOf(Rota.CLIENTES, Rota.PRIMEIRA_DECISAO).forEach { rota ->
            val resultado = resolverDestinoInicialNotificacao(false, null, rota.name, 0)
            assertNull(resultado.destino)
            assertTrue(resultado.limparExtraIntent)
        }
    }

    @Test
    fun notificacaoValidaTemPrioridadeSobreAPrimeiraDecisao() {
        val resultado = resolverDestinoNovoIntent(null, Rota.REVISOES.name, 0)
        assertEquals(Rota.REVISOES, resultado.destino)
        assertFalse(deveMostrarPrimeiraDecisao(Rota.INICIO, resultado.destino, false, false, false))
    }

    @Test
    fun aberturaInicialPorNotificacaoResolveDestinoEMarcaLimpezaDoExtra() {
        val resultado =
            resolverDestinoInicialNotificacao(
                temEstadoSalvo = false,
                destinoEstadoSalvo = null,
                destinoIntent = Rota.REVISOES.name,
                flagsIntent = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP,
            )
        assertEquals(Rota.REVISOES, resultado.destino)
        assertTrue(resultado.limparExtraIntent)
    }

    @Test
    fun aberturaNormalSemExtraNaoDefineDestinoNemLimpaExtra() {
        val resultado =
            resolverDestinoInicialNotificacao(
                temEstadoSalvo = false,
                destinoEstadoSalvo = null,
                destinoIntent = null,
                flagsIntent = 0,
            )
        assertNull(resultado.destino)
        assertFalse(resultado.limparExtraIntent)
    }

    @Test
    fun recriacaoComEstadoSalvoAposConsumoIgnoraExtraAntigoDoIntent() {
        val resultado =
            resolverDestinoInicialNotificacao(
                temEstadoSalvo = true,
                destinoEstadoSalvo = null,
                destinoIntent = Rota.REVISOES.name,
                flagsIntent = 0,
            )
        assertNull(resultado.destino)
        assertTrue(resultado.limparExtraIntent)
    }

    @Test
    fun recriacaoPrecoceComEstadoSalvoPreservaDestinoPendente() {
        val resultado =
            resolverDestinoInicialNotificacao(
                temEstadoSalvo = true,
                destinoEstadoSalvo = Rota.INICIO.name,
                destinoIntent = null,
                flagsIntent = 0,
            )
        assertEquals(Rota.INICIO, resultado.destino)
        assertFalse(resultado.limparExtraIntent)
    }

    @Test
    fun reaberturaPeloHistoricoIgnoraELimpaExtraDeNotificacao() {
        val resultado =
            resolverDestinoInicialNotificacao(
                temEstadoSalvo = false,
                destinoEstadoSalvo = null,
                destinoIntent = Rota.REVISOES.name,
                flagsIntent = Intent.FLAG_ACTIVITY_LAUNCHED_FROM_HISTORY,
            )
        assertNull(resultado.destino)
        assertTrue(resultado.limparExtraIntent)
    }

    @Test
    fun novoIntentDeNotificacaoAtualizaDestinoEMarcaLimpezaDoExtra() {
        val resultado =
            resolverDestinoNovoIntent(
                destinoAtual = null,
                destinoIntent = Rota.REVISOES.name,
                flagsIntent = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP,
            )
        assertEquals(Rota.REVISOES, resultado.destino)
        assertTrue(resultado.limparExtraIntent)
    }

    @Test
    fun novoIntentSemExtraPreservaDestinoPendenteAtual() {
        val resultado =
            resolverDestinoNovoIntent(
                destinoAtual = Rota.INICIO,
                destinoIntent = null,
                flagsIntent = 0,
            )
        assertEquals(Rota.INICIO, resultado.destino)
        assertFalse(resultado.limparExtraIntent)
    }

    @Test
    fun novoIntentDoHistoricoIgnoraExtraAntigoEMantemDestinoAtual() {
        val resultado =
            resolverDestinoNovoIntent(
                destinoAtual = null,
                destinoIntent = Rota.REVISOES.name,
                flagsIntent = Intent.FLAG_ACTIVITY_LAUNCHED_FROM_HISTORY,
            )
        assertNull(resultado.destino)
        assertTrue(resultado.limparExtraIntent)
    }
}
