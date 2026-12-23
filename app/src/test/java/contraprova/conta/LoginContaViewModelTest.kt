package contraprova.conta

import android.net.Uri
import android.net.UriTeste
import contraprova.ia.Conta
import contraprova.ia.CredencialIa
import contraprova.ia.ErroIa
import contraprova.ia.EstadoConta
import contraprova.ia.TipoErroIa
import kotlinx.coroutines.CancellationException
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

    @Before fun configurarMain() {
        Dispatchers.setMain(dispatcher)
    }

    @After fun restaurarMain() {
        Dispatchers.resetMain()
    }

    @Test fun sucessoMarcaConcluidoEConsomeApenasUmaVez() =
        runTest(dispatcher) {
            val modelo = LoginContaViewModel(ContaControlada())

            modelo.entrar()
            advanceUntilIdle()

            assertTrue(modelo.estado.concluido)
            assertFalse(modelo.estado.ocupado)
            assertNull(modelo.estado.erro)

            assertTrue(modelo.consumirConcluido())
            assertFalse(modelo.estado.concluido)

            assertFalse(modelo.consumirConcluido())
            assertFalse(modelo.estado.concluido)
        }

    @Test fun consumirSemConclusaoRetornaFalse() =
        runTest(dispatcher) {
            val modelo = LoginContaViewModel(ContaControlada())

            assertFalse(modelo.estado.concluido)
            assertFalse(modelo.consumirConcluido())
            assertFalse(modelo.estado.concluido)
        }

    @Test fun erroIaNaoMarcaConcluidoERegistraMensagem() =
        runTest(dispatcher) {
            val modelo =
                LoginContaViewModel(
                    ContaControlada(erro = ErroIa("Sessão expirada.", TipoErroIa.AUTENTICACAO)),
                )

            modelo.entrar()
            advanceUntilIdle()

            assertFalse(modelo.estado.concluido)
            assertFalse(modelo.estado.ocupado)
            assertEquals("Sessão expirada.", modelo.estado.erro)
            assertFalse(modelo.consumirConcluido())
        }

    @Test fun excecaoGenericaNaoMarcaConcluido() =
        runTest(dispatcher) {
            val modelo = LoginContaViewModel(ContaControlada(erro = IllegalStateException("boom")))

            modelo.entrar()
            advanceUntilIdle()

            assertFalse(modelo.estado.concluido)
            assertFalse(modelo.estado.ocupado)
            assertEquals("Não foi possível concluir a operação.", modelo.estado.erro)
            assertFalse(modelo.consumirConcluido())
        }

    @Test fun segundoEntrarEnquantoOcupadoEIgnorado() =
        runTest(dispatcher) {
            val gate = CompletableDeferred<Unit>()
            val conta = ContaSuspensa(gate)
            val modelo = LoginContaViewModel(conta)

            modelo.entrar()
            modelo.entrar()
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

    @Test fun novoLoginAposConsumirMarcaConcluidoNovamente() =
        runTest(dispatcher) {
            val conta = ContaControlada()
            val modelo = LoginContaViewModel(conta)

            modelo.entrar()
            advanceUntilIdle()
            assertTrue(modelo.consumirConcluido())
            assertFalse(modelo.estado.concluido)

            modelo.entrar()
            advanceUntilIdle()
            assertEquals(2, conta.chamadas)
            assertTrue(modelo.estado.concluido)
            assertTrue(modelo.consumirConcluido())
            assertFalse(modelo.consumirConcluido())
        }

    @Test fun cancelamentoPreservaEstadoENaoExpoeCredenciais() =
        runTest(dispatcher) {
            val conta =
                ContaControlada(
                    erro = ErroIa("Login com ChatGPT cancelado ou recusado", TipoErroIa.AUTENTICACAO),
                )
            val modelo = LoginContaViewModel(conta)

            modelo.entrar()
            advanceUntilIdle()

            assertEquals(EstadoConta.DESCONECTADA, conta.estado())
            assertFalse(modelo.estado.concluido)
            assertFalse(modelo.estado.ocupado)
            assertEquals("Login com ChatGPT cancelado ou recusado", modelo.estado.erro)
            assertFalse(
                modelo.estado.erro
                    .orEmpty()
                    .contains("token"),
            )
            assertFalse(
                modelo.estado.erro
                    .orEmpty()
                    .contains("sk-"),
            )
            assertFalse(modelo.consumirConcluido())
        }

    @Test fun cancellationExceptionLimpaOcupadoEPermiteNovaTentativa() =
        runTest(dispatcher) {
            val conta =
                ContaComSequencia(
                    { _, abrirNavegador ->
                        abrirNavegador(UriTeste("https://auth.openai.com/authorize"))
                        throw CancellationException("cancelado")
                    },
                    { _, _ -> },
                )
            val modelo = LoginContaViewModel(conta)

            modelo.entrar()
            advanceUntilIdle()

            assertEquals(1, conta.chamadas)
            assertFalse(modelo.estado.ocupado)
            assertFalse(modelo.estado.concluido)
            assertNull(modelo.estado.erro)
            assertNull(modelo.estado.uriNavegadorPendente)

            modelo.entrar()
            advanceUntilIdle()

            assertEquals(2, conta.chamadas)
            assertFalse(modelo.estado.ocupado)
            assertTrue(modelo.estado.concluido)
            assertNull(modelo.estado.erro)
        }

    @Test fun aguardarRetornoSuspendeForaDePrimeiroPlanoERetomaAposRecriacao() =
        runTest(
            dispatcher,
        ) {
            val callbackRecebido = CompletableDeferred<Unit>()
            var aguardandoRetorno = false
            var retornoLiberado = false
            val conta =
                ContaComSequencia({ aguardarRetorno, _ ->
                    callbackRecebido.await()
                    aguardandoRetorno = true
                    aguardarRetorno()
                    retornoLiberado = true
                })
            val modelo = LoginContaViewModel(conta)
            modelo.atualizarPrimeiroPlano(true)

            modelo.entrar()
            advanceUntilIdle()

            // Simula troca para o navegador e destruição da Activity antiga.
            modelo.atualizarPrimeiroPlano(false)
            callbackRecebido.complete(Unit)
            advanceUntilIdle()

            assertTrue(aguardandoRetorno)
            assertFalse(retornoLiberado)
            assertTrue(modelo.estado.ocupado)
            assertFalse(modelo.estado.concluido)

            // Simula a Activity recriada atingindo ON_RESUME.
            modelo.atualizarPrimeiroPlano(true)
            advanceUntilIdle()

            assertTrue(retornoLiberado)
            assertFalse(modelo.estado.ocupado)
            assertTrue(modelo.estado.concluido)
            assertNull(modelo.estado.erro)
        }

    @Test fun uriNavegadorPendenteEConsumidaApenasUmaVez() =
        runTest(dispatcher) {
            val gate = CompletableDeferred<Unit>()
            val uriEsperada = UriTeste("https://auth.openai.com/api/accounts/authorize?state=abc")
            val conta =
                ContaComSequencia({ _, abrirNavegador ->
                    abrirNavegador(uriEsperada)
                    gate.await()
                })
            val modelo = LoginContaViewModel(conta)

            assertNull(modelo.consumirUriNavegador())

            modelo.entrar()
            advanceUntilIdle()

            assertEquals(uriEsperada, modelo.estado.uriNavegadorPendente)
            assertEquals(uriEsperada, modelo.consumirUriNavegador())
            assertNull(modelo.estado.uriNavegadorPendente)
            assertNull(modelo.consumirUriNavegador())

            gate.complete(Unit)
            advanceUntilIdle()

            assertTrue(modelo.estado.concluido)
            assertNull(modelo.estado.uriNavegadorPendente)
        }

    @Test fun falhaAoAbrirNavegadorCancelaLoginLimpaOcupadoEExpoeErro() =
        runTest(dispatcher) {
            val gate = CompletableDeferred<Unit>()
            var loginCancelado = false
            val uriEsperada =
                UriTeste("https://auth.openai.com/api/accounts/authorize?state=sem-navegador")
            val conta =
                ContaComSequencia(
                    { _, abrirNavegador ->
                        abrirNavegador(uriEsperada)
                        try {
                            gate.await()
                        } catch (e: CancellationException) {
                            loginCancelado = true
                            throw e
                        }
                    },
                    { _, _ -> },
                )
            val modelo = LoginContaViewModel(conta)

            modelo.entrar()
            advanceUntilIdle()

            assertTrue(modelo.estado.ocupado)
            assertEquals(uriEsperada, modelo.consumirUriNavegador())

            modelo.registrarFalhaAoAbrirNavegador()
            advanceUntilIdle()

            assertTrue(loginCancelado)
            assertFalse(modelo.estado.ocupado)
            assertFalse(modelo.estado.concluido)
            assertNull(modelo.estado.uriNavegadorPendente)
            assertEquals("Nenhum navegador disponível para concluir o login.", modelo.estado.erro)

            modelo.entrar()
            advanceUntilIdle()

            assertEquals(2, conta.chamadas)
            assertFalse(modelo.estado.ocupado)
            assertTrue(modelo.estado.concluido)
            assertNull(modelo.estado.erro)
        }

    @Test fun cancelarLoginCancelaTrabalhoAtivoLimpaEstadoEPermiteNovaTentativa() =
        runTest(
            dispatcher,
        ) {
            val gate = CompletableDeferred<Unit>()
            var loginCancelado = false
            val uriEsperada =
                UriTeste("https://auth.openai.com/api/accounts/authorize?state=cancelavel")
            val conta =
                ContaComSequencia(
                    { _, abrirNavegador ->
                        abrirNavegador(uriEsperada)
                        try {
                            gate.await()
                        } catch (e: CancellationException) {
                            loginCancelado = true
                            throw e
                        }
                    },
                    { _, _ -> },
                )
            val modelo = LoginContaViewModel(conta)

            modelo.entrar()
            advanceUntilIdle()

            assertTrue(modelo.estado.ocupado)
            assertEquals(uriEsperada, modelo.estado.uriNavegadorPendente)

            modelo.cancelarLogin()
            advanceUntilIdle()

            assertTrue(loginCancelado)
            assertFalse(modelo.estado.ocupado)
            assertFalse(modelo.estado.concluido)
            assertNull(modelo.estado.erro)
            assertNull(modelo.estado.uriNavegadorPendente)

            modelo.entrar()
            advanceUntilIdle()

            assertEquals(2, conta.chamadas)
            assertFalse(modelo.estado.ocupado)
            assertTrue(modelo.estado.concluido)
            assertNull(modelo.estado.erro)
        }

    @Test fun cancelarLoginLimpaErroAnteriorEEhSeguroQuandoOcioso() =
        runTest(dispatcher) {
            val modelo =
                LoginContaViewModel(
                    ContaControlada(erro = ErroIa("Falha temporária.", TipoErroIa.AUTENTICACAO)),
                )

            modelo.entrar()
            advanceUntilIdle()
            assertEquals("Falha temporária.", modelo.estado.erro)

            modelo.cancelarLogin()
            assertFalse(modelo.estado.ocupado)
            assertFalse(modelo.estado.concluido)
            assertNull(modelo.estado.erro)
            assertNull(modelo.estado.uriNavegadorPendente)

            // Segunda chamada já ocioso mantém estado limpo sem erro.
            modelo.cancelarLogin()
            assertFalse(modelo.estado.ocupado)
            assertNull(modelo.estado.erro)
        }

    @Test fun cancelarLoginIgnoraCallbacksAtrasadosDaTentativaCancelada() =
        runTest(dispatcher) {
            val gate = CompletableDeferred<Unit>()
            val uriAtrasada = UriTeste("https://auth.openai.com/api/accounts/authorize?state=atrasada")
            val conta =
                ContaComSequencia({ _, abrirNavegador ->
                    try {
                        gate.await()
                    } finally {
                        abrirNavegador(uriAtrasada)
                    }
                })
            val modelo = LoginContaViewModel(conta)

            modelo.entrar()
            advanceUntilIdle()
            assertTrue(modelo.estado.ocupado)

            modelo.cancelarLogin()
            advanceUntilIdle()

            assertFalse(modelo.estado.ocupado)
            assertFalse(modelo.estado.concluido)
            assertNull(modelo.estado.erro)
            assertNull(modelo.estado.uriNavegadorPendente)
        }

    private class ContaControlada(
        private val erro: Exception? = null,
    ) : Conta {
        var chamadas = 0

        override fun estado(): EstadoConta = EstadoConta.DESCONECTADA

        override suspend fun definirChaveApi(chave: String) = Unit

        override suspend fun entrarComChatGpt(
            aguardarRetorno: suspend () -> Unit,
            abrirNavegador: (Uri) -> Unit,
        ) {
            chamadas += 1
            erro?.let { throw it }
        }

        override suspend fun sair(): Boolean = true

        override suspend fun credencialParaUso(): CredencialIa = CredencialIa("token", true)
    }

    private class ContaSuspensa(
        private val gate: CompletableDeferred<Unit>,
    ) : Conta {
        var chamadas = 0

        override fun estado(): EstadoConta = EstadoConta.DESCONECTADA

        override suspend fun definirChaveApi(chave: String) = Unit

        override suspend fun entrarComChatGpt(
            aguardarRetorno: suspend () -> Unit,
            abrirNavegador: (Uri) -> Unit,
        ) {
            chamadas += 1
            gate.await()
        }

        override suspend fun sair(): Boolean = true

        override suspend fun credencialParaUso(): CredencialIa = CredencialIa("token", true)
    }

    private class ContaComSequencia(
        private vararg val blocos: suspend (
            aguardarRetorno: suspend () -> Unit,
            abrirNavegador: (Uri) -> Unit,
        ) -> Unit,
    ) : Conta {
        var chamadas = 0

        override fun estado(): EstadoConta = EstadoConta.DESCONECTADA

        override suspend fun definirChaveApi(chave: String) = Unit

        override suspend fun entrarComChatGpt(
            aguardarRetorno: suspend () -> Unit,
            abrirNavegador: (Uri) -> Unit,
        ) {
            val indice = chamadas
            chamadas += 1
            blocos[indice](aguardarRetorno, abrirNavegador)
        }

        override suspend fun sair(): Boolean = true

        override suspend fun credencialParaUso(): CredencialIa = CredencialIa("token", true)
    }
}
