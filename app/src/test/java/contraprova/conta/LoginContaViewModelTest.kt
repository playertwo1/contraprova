package contraprova.conta

import android.net.Uri
import contraprova.ia.Conta
import contraprova.ia.CredencialIa
import contraprova.ia.ErroIa
import contraprova.ia.EstadoConta
import contraprova.ia.TipoErroIa
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class LoginContaViewModelTest {
    private val dispatcher = StandardTestDispatcher()

    @Before fun configurarMain() { Dispatchers.setMain(dispatcher) }
    @After fun restaurarMain() { Dispatchers.resetMain() }

    @Test fun sucessoMarcaConcluidoEConsomeApenasUmaVez() = runTest(dispatcher) {
        val modelo = LoginContaViewModel(ContaControlada())

        modelo.entrar(aguardar = {}, abrirNavegador = {})
        advanceUntilIdle()

        assertTrue(modelo.estado.concluido)
        assertFalse(modelo.estado.ocupado)
        assertNull(modelo.estado.erro)

        assertTrue(modelo.consumirConcluido())
        assertFalse(modelo.estado.concluido)

        assertFalse(modelo.consumirConcluido())
        assertFalse(modelo.estado.concluido)
    }

    @Test fun consumirSemConclusaoRetornaFalse() = runTest(dispatcher) {
        val modelo = LoginContaViewModel(ContaControlada())

        assertFalse(modelo.estado.concluido)
        assertFalse(modelo.consumirConcluido())
        assertFalse(modelo.estado.concluido)
    }

    @Test fun erroIaNaoMarcaConcluidoERegistraMensagem() = runTest(dispatcher) {
        val modelo = LoginContaViewModel(
            ContaControlada(erro = ErroIa("Sessão expirada.", TipoErroIa.AUTENTICACAO)),
        )

        modelo.entrar(aguardar = {}, abrirNavegador = {})
        advanceUntilIdle()

        assertFalse(modelo.estado.concluido)
        assertFalse(modelo.estado.ocupado)
        assertEquals("Sessão expirada.", modelo.estado.erro)
        assertFalse(modelo.consumirConcluido())
    }

    @Test fun excecaoGenericaNaoMarcaConcluido() = runTest(dispatcher) {
        val modelo = LoginContaViewModel(ContaControlada(erro = IllegalStateException("boom")))

        modelo.entrar(aguardar = {}, abrirNavegador = {})
        advanceUntilIdle()

        assertFalse(modelo.estado.concluido)
        assertFalse(modelo.estado.ocupado)
        assertEquals("Não foi possível concluir a operação.", modelo.estado.erro)
        assertFalse(modelo.consumirConcluido())
    }

    @Test fun segundoEntrarEnquantoOcupadoEIgnorado() = runTest(dispatcher) {
        val gate = CompletableDeferred<Unit>()
        val conta = ContaSuspensa(gate)
        val modelo = LoginContaViewModel(conta)

        modelo.entrar(aguardar = {}, abrirNavegador = {})
        modelo.entrar(aguardar = {}, abrirNavegador = {})
        advanceUntilIdle()

        assertEquals(1, conta.chamadas)
        assertTrue(modelo.estado.ocupado)
        assertFalse(modelo.estado.concluido)
        assertFalse(modelo.consumirConcluido())

        gate.complete(Unit)
        advanceUntilIdle()

        assertFalse(modelo.estado.ocupado)
        assertTrue(modelo.estado.concluido)
        assertTrue(modelo.consumirConcluido())
        assertFalse(modelo.consumirConcluido())
    }

    @Test fun novoLoginAposConsumirMarcaConcluidoNovamente() = runTest(dispatcher) {
        val conta = ContaControlada()
        val modelo = LoginContaViewModel(conta)

        modelo.entrar(aguardar = {}, abrirNavegador = {})
        advanceUntilIdle()
        assertTrue(modelo.consumirConcluido())
        assertFalse(modelo.estado.concluido)

        modelo.entrar(aguardar = {}, abrirNavegador = {})
        advanceUntilIdle()
        assertEquals(2, conta.chamadas)
        assertTrue(modelo.estado.concluido)
        assertTrue(modelo.consumirConcluido())
        assertFalse(modelo.consumirConcluido())
    }

    @Test fun cancelamentoPreservaEstadoENaoExpoeCredenciais() = runTest(dispatcher) {
        val conta = ContaControlada(
            erro = ErroIa("Login com ChatGPT cancelado ou recusado", TipoErroIa.AUTENTICACAO),
        )
        val modelo = LoginContaViewModel(conta)

        modelo.entrar(aguardar = {}, abrirNavegador = {})
        advanceUntilIdle()

        assertEquals(EstadoConta.DESCONECTADA, conta.estado())
        assertFalse(modelo.estado.concluido)
        assertFalse(modelo.estado.ocupado)
        assertEquals("Login com ChatGPT cancelado ou recusado", modelo.estado.erro)
        assertFalse(modelo.estado.erro.orEmpty().contains("token"))
        assertFalse(modelo.estado.erro.orEmpty().contains("sk-"))
        assertFalse(modelo.consumirConcluido())
    }

    private class ContaControlada(private val erro: Exception? = null) : Conta {
        var chamadas = 0
        override fun estado(): EstadoConta = EstadoConta.DESCONECTADA
        override suspend fun definirChaveApi(chave: String) = Unit
        override suspend fun entrarComChatGpt(aguardarRetorno: suspend () -> Unit, abrirNavegador: (Uri) -> Unit) {
            chamadas += 1
            erro?.let { throw it }
        }
        override suspend fun sair(): Boolean = true
        override suspend fun credencialParaUso(): CredencialIa = CredencialIa("token", true)
    }

    private class ContaSuspensa(private val gate: CompletableDeferred<Unit>) : Conta {
        var chamadas = 0
        override fun estado(): EstadoConta = EstadoConta.DESCONECTADA
        override suspend fun definirChaveApi(chave: String) = Unit
        override suspend fun entrarComChatGpt(aguardarRetorno: suspend () -> Unit, abrirNavegador: (Uri) -> Unit) {
            chamadas += 1
            gate.await()
        }
        override suspend fun sair(): Boolean = true
        override suspend fun credencialParaUso(): CredencialIa = CredencialIa("token", true)
    }
}
