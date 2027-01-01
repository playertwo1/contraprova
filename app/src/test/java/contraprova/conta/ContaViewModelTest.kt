package contraprova.conta

import android.net.Uri
import android.net.UriTeste
import contraprova.dados.ConfigApp
import contraprova.dados.EsforcoRaciocinio
import contraprova.dados.MODELOS_SUGERIDOS_GEMINI
import contraprova.dados.RepositorioConfig
import contraprova.dados.TipoProvedorIa
import contraprova.ia.Conta
import contraprova.ia.ContaGemini
import contraprova.ia.CredencialIa
import contraprova.ia.ErroIa
import contraprova.ia.EstadoConta
import contraprova.ia.Papel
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
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class ContaViewModelTest {
    private val dispatcher = StandardTestDispatcher()

    @Before fun configurarMain() {
        Dispatchers.setMain(dispatcher)
    }

    @After fun restaurarMain() {
        Dispatchers.resetMain()
    }

    @Test fun sucessoMarcaConcluidoEConsomeApenasUmaVez() =
        runTest(dispatcher) {
            val modelo = ContaViewModel(ContaControlada())

            modelo.entrar()
            advanceUntilIdle()

            assertTrue(modelo.estado.conclusaoPendente)
            assertFalse(modelo.estado.ocupado)
            assertNull(modelo.estado.erroLogin)

            assertTrue(modelo.consumirConclusao())
            assertFalse(modelo.estado.conclusaoPendente)

            assertFalse(modelo.consumirConclusao())
            assertFalse(modelo.estado.conclusaoPendente)
        }

    @Test fun consumirSemConclusaoRetornaFalse() =
        runTest(dispatcher) {
            val modelo = ContaViewModel(ContaControlada())

            assertFalse(modelo.estado.conclusaoPendente)
            assertFalse(modelo.consumirConclusao())
            assertFalse(modelo.estado.conclusaoPendente)
        }

    @Test fun erroIaNaoMarcaConcluidoERegistraMensagem() =
        runTest(dispatcher) {
            val modelo =
                ContaViewModel(
                    ContaControlada(erro = ErroIa("Sessão expirada.", TipoErroIa.AUTENTICACAO)),
                )

            modelo.entrar()
            advanceUntilIdle()

            assertFalse(modelo.estado.conclusaoPendente)
            assertFalse(modelo.estado.ocupado)
            assertEquals("Sessão expirada.", modelo.estado.erroLogin)
            assertFalse(modelo.consumirConclusao())
        }

    @Test fun excecaoGenericaNaoMarcaConcluido() =
        runTest(dispatcher) {
            val modelo = ContaViewModel(ContaControlada(erro = IllegalStateException("boom")))

            modelo.entrar()
            advanceUntilIdle()

            assertFalse(modelo.estado.conclusaoPendente)
            assertFalse(modelo.estado.ocupado)
            assertEquals("Não foi possível concluir a operação.", modelo.estado.erroLogin)
            assertFalse(modelo.consumirConclusao())
        }

    @Test fun segundoEntrarEnquantoOcupadoEIgnorado() =
        runTest(dispatcher) {
            val gate = CompletableDeferred<Unit>()
            val conta = ContaSuspensa(gate)
            val modelo = ContaViewModel(conta)

            modelo.entrar()
            modelo.entrar()
            advanceUntilIdle()

            assertEquals(1, conta.chamadas)
            assertTrue(modelo.estado.loginOcupado)
            assertTrue(modelo.estado.ocupado)
            assertFalse(modelo.estado.conclusaoPendente)
            assertFalse(modelo.consumirConclusao())

            gate.complete(Unit)
            advanceUntilIdle()

            assertFalse(modelo.estado.ocupado)
            assertTrue(modelo.estado.conclusaoPendente)
            assertTrue(modelo.consumirConclusao())
            assertFalse(modelo.consumirConclusao())
        }

    @Test fun novoLoginAposConsumirMarcaConcluidoNovamente() =
        runTest(dispatcher) {
            val conta = ContaControlada()
            val modelo = ContaViewModel(conta)

            modelo.entrar()
            advanceUntilIdle()
            assertTrue(modelo.consumirConclusao())
            assertFalse(modelo.estado.conclusaoPendente)

            modelo.entrar()
            advanceUntilIdle()
            assertEquals(2, conta.chamadas)
            assertTrue(modelo.estado.conclusaoPendente)
            assertTrue(modelo.consumirConclusao())
            assertFalse(modelo.consumirConclusao())
        }

    @Test fun cancelamentoPreservaEstadoENaoExpoeCredenciais() =
        runTest(dispatcher) {
            val conta =
                ContaControlada(
                    erro = ErroIa("Login com ChatGPT cancelado ou recusado", TipoErroIa.AUTENTICACAO),
                )
            val modelo = ContaViewModel(conta)

            modelo.entrar()
            advanceUntilIdle()

            assertEquals(EstadoConta.DESCONECTADA, conta.estado())
            assertFalse(modelo.estado.conclusaoPendente)
            assertFalse(modelo.estado.ocupado)
            assertEquals("Login com ChatGPT cancelado ou recusado", modelo.estado.erroLogin)
            assertFalse(
                modelo.estado.erroLogin
                    .orEmpty()
                    .contains("token"),
            )
            assertFalse(
                modelo.estado.erroLogin
                    .orEmpty()
                    .contains("sk-"),
            )
            assertFalse(modelo.consumirConclusao())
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
            val modelo = ContaViewModel(conta)

            modelo.entrar()
            advanceUntilIdle()

            assertEquals(1, conta.chamadas)
            assertFalse(modelo.estado.ocupado)
            assertFalse(modelo.estado.conclusaoPendente)
            assertNull(modelo.estado.erroLogin)
            assertNull(modelo.estado.uriNavegadorPendente)

            modelo.entrar()
            advanceUntilIdle()

            assertEquals(2, conta.chamadas)
            assertFalse(modelo.estado.ocupado)
            assertTrue(modelo.estado.conclusaoPendente)
            assertNull(modelo.estado.erroLogin)
        }

    @Test fun aguardarRetornoSuspendeForaDePrimeiroPlanoERetomaAposRecriacao() =
        runTest(dispatcher) {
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
            val modelo = ContaViewModel(conta)
            modelo.atualizarPrimeiroPlano(true)

            modelo.entrar()
            advanceUntilIdle()

            // Simula troca para o navegador e destruição da Activity antiga.
            modelo.atualizarPrimeiroPlano(false)
            callbackRecebido.complete(Unit)
            advanceUntilIdle()

            assertTrue(aguardandoRetorno)
            assertFalse(retornoLiberado)
            assertTrue(modelo.estado.loginOcupado)
            assertFalse(modelo.estado.conclusaoPendente)

            // Simula a Activity recriada atingindo ON_RESUME.
            modelo.atualizarPrimeiroPlano(true)
            advanceUntilIdle()

            assertTrue(retornoLiberado)
            assertFalse(modelo.estado.ocupado)
            assertTrue(modelo.estado.conclusaoPendente)
            assertNull(modelo.estado.erroLogin)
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
            val modelo = ContaViewModel(conta)

            assertNull(modelo.consumirUriNavegador())

            modelo.entrar()
            advanceUntilIdle()

            assertEquals(uriEsperada, modelo.estado.uriNavegadorPendente)
            assertEquals(uriEsperada, modelo.consumirUriNavegador())
            assertNull(modelo.estado.uriNavegadorPendente)
            assertNull(modelo.consumirUriNavegador())

            gate.complete(Unit)
            advanceUntilIdle()

            assertTrue(modelo.estado.conclusaoPendente)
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
            val modelo = ContaViewModel(conta)

            modelo.entrar()
            advanceUntilIdle()

            assertTrue(modelo.estado.loginOcupado)
            assertEquals(uriEsperada, modelo.consumirUriNavegador())

            modelo.registrarFalhaAoAbrirNavegador()
            advanceUntilIdle()

            assertTrue(loginCancelado)
            assertFalse(modelo.estado.ocupado)
            assertFalse(modelo.estado.conclusaoPendente)
            assertNull(modelo.estado.uriNavegadorPendente)
            assertEquals("Nenhum navegador disponível para concluir o login.", modelo.estado.erroLogin)

            modelo.entrar()
            advanceUntilIdle()

            assertEquals(2, conta.chamadas)
            assertFalse(modelo.estado.ocupado)
            assertTrue(modelo.estado.conclusaoPendente)
            assertNull(modelo.estado.erroLogin)
        }

    @Test fun cancelarLoginCancelaTrabalhoAtivoLimpaEstadoEPermiteNovaTentativa() =
        runTest(dispatcher) {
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
            val modelo = ContaViewModel(conta)

            modelo.entrar()
            advanceUntilIdle()

            assertTrue(modelo.estado.loginOcupado)
            assertEquals(uriEsperada, modelo.estado.uriNavegadorPendente)

            modelo.cancelarLogin()
            advanceUntilIdle()

            assertTrue(loginCancelado)
            assertFalse(modelo.estado.ocupado)
            assertFalse(modelo.estado.conclusaoPendente)
            assertNull(modelo.estado.erroLogin)
            assertNull(modelo.estado.uriNavegadorPendente)

            modelo.entrar()
            advanceUntilIdle()

            assertEquals(2, conta.chamadas)
            assertFalse(modelo.estado.ocupado)
            assertTrue(modelo.estado.conclusaoPendente)
            assertNull(modelo.estado.erroLogin)
        }

    @Test fun cancelarLoginLimpaErroAnteriorEEhSeguroQuandoOcioso() =
        runTest(dispatcher) {
            val modelo =
                ContaViewModel(
                    ContaControlada(erro = ErroIa("Falha temporária.", TipoErroIa.AUTENTICACAO)),
                )

            modelo.entrar()
            advanceUntilIdle()
            assertEquals("Falha temporária.", modelo.estado.erroLogin)

            modelo.cancelarLogin()
            assertFalse(modelo.estado.ocupado)
            assertFalse(modelo.estado.conclusaoPendente)
            assertNull(modelo.estado.erroLogin)
            assertNull(modelo.estado.uriNavegadorPendente)

            // Segunda chamada já ocioso mantém estado limpo sem erro.
            modelo.cancelarLogin()
            assertFalse(modelo.estado.ocupado)
            assertNull(modelo.estado.erroLogin)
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
            val modelo = ContaViewModel(conta)

            modelo.entrar()
            advanceUntilIdle()
            assertTrue(modelo.estado.loginOcupado)

            modelo.cancelarLogin()
            advanceUntilIdle()

            assertFalse(modelo.estado.ocupado)
            assertFalse(modelo.estado.conclusaoPendente)
            assertNull(modelo.estado.erroLogin)
            assertNull(modelo.estado.uriNavegadorPendente)
        }

    @Test fun rascunhosFormulariosEVisibilidadePermanecemNoEstadoDoViewModel() =
        runTest(dispatcher) {
            val modelo = ContaViewModel(ContaControlada(), ContaGeminiControlada())

            modelo.alternarFormularioOpenAi()
            modelo.editarChaveOpenAi("sk-rascunho-ficticio")
            modelo.alternarVisibilidadeChaveOpenAi()

            modelo.alternarFormularioGemini()
            modelo.editarChaveGemini("AIza-rascunho-ficticio")
            modelo.alternarVisibilidadeChaveGemini()

            assertTrue(modelo.estado.mostrarFormularioOpenAi)
            assertEquals("sk-rascunho-ficticio", modelo.estado.chaveOpenAi)
            assertTrue(modelo.estado.chaveOpenAiVisivel)

            assertTrue(modelo.estado.mostrarFormularioGemini)
            assertEquals("AIza-rascunho-ficticio", modelo.estado.chaveGemini)
            assertTrue(modelo.estado.chaveGeminiVisivel)
        }

    @Test fun salvarChaveOpenAiAtualizaEstadoLimpaRascunhoEEmiteConclusao() =
        runTest(dispatcher) {
            val gate = CompletableDeferred<Unit>()
            val conta = ContaControlada(aoDefinirChave = { gate.await() })
            val modelo = ContaViewModel(conta)

            modelo.alternarFormularioOpenAi()
            modelo.editarChaveOpenAi("chave-openai-ficticia")
            modelo.alternarVisibilidadeChaveOpenAi()
            modelo.salvarChaveOpenAi()
            advanceUntilIdle()

            assertEquals(OperacaoConta.SALVANDO_CHAVE_OPENAI, modelo.estado.operacaoEmAndamento)
            assertTrue(modelo.estado.ocupado)

            gate.complete(Unit)
            advanceUntilIdle()

            assertFalse(modelo.estado.ocupado)
            assertNull(modelo.estado.operacaoEmAndamento)
            assertEquals("chave-openai-ficticia", conta.chaveSalva)
            assertEquals("", modelo.estado.chaveOpenAi)
            assertFalse(modelo.estado.mostrarFormularioOpenAi)
            assertFalse(modelo.estado.chaveOpenAiVisivel)
            assertEquals(EstadoConta.CHAVE_API, modelo.estado.estadoOpenAi)
            assertTrue(modelo.consumirConclusao())
            assertFalse(modelo.consumirConclusao())
        }

    @Test fun falhaAoSalvarChaveOpenAiExpoeErroDeCampoELimpaAoEditar() =
        runTest(dispatcher) {
            val conta =
                ContaControlada(
                    aoDefinirChave = { throw IllegalStateException("falha ao cifrar") },
                )
            val modelo = ContaViewModel(conta)

            modelo.alternarFormularioOpenAi()
            modelo.editarChaveOpenAi("chave-invalida")
            modelo.salvarChaveOpenAi()
            advanceUntilIdle()

            assertFalse(modelo.estado.ocupado)
            assertEquals(ContaViewModel.ERRO_GENERICO_CONTA, modelo.estado.erroChaveOpenAi)
            assertEquals("chave-invalida", modelo.estado.chaveOpenAi)
            assertFalse(modelo.estado.conclusaoPendente)

            modelo.editarChaveOpenAi("chave-corrigida")
            assertNull(modelo.estado.erroChaveOpenAi)
        }

    @Test fun sairOpenAiComRevogacaoFalhaRegistraAvisoEConclui() =
        runTest(dispatcher) {
            val gate = CompletableDeferred<Unit>()
            val conta =
                ContaControlada(
                    estadoInicial = EstadoConta.CHATGPT,
                    aoSair = {
                        gate.await()
                        false
                    },
                )
            val modelo = ContaViewModel(conta)

            modelo.sairOpenAi()
            advanceUntilIdle()

            assertEquals(OperacaoConta.SAINDO_OPENAI, modelo.estado.operacaoEmAndamento)
            assertTrue(modelo.estado.ocupado)

            gate.complete(Unit)
            advanceUntilIdle()

            assertFalse(modelo.estado.ocupado)
            assertEquals(EstadoConta.DESCONECTADA, modelo.estado.estadoOpenAi)
            assertEquals(ContaViewModel.AVISO_REVOGACAO_NAO_CONFIRMADA, modelo.estado.aviso)
            assertTrue(modelo.consumirConclusao())
        }

    @Test fun salvarChaveGeminiSemOpenAiAlinhaConfigEEmiteEfeitosConsumiveis() =
        runTest(dispatcher) {
            val gemini = ContaGeminiControlada()
            val repo = RepoConfigFalso()
            val modelo = ContaViewModel(ContaControlada(), gemini, repo)

            modelo.alternarFormularioGemini()
            modelo.editarChaveGemini("chave-gemini-ficticia")
            modelo.salvarChaveGemini()
            advanceUntilIdle()

            assertTrue(modelo.estado.conectadaGemini)
            assertEquals("chave-gemini-ficticia", gemini.chave)
            assertEquals("", modelo.estado.chaveGemini)
            assertFalse(modelo.estado.mostrarFormularioGemini)

            val config = modelo.consumirConfigAlterada()
            assertNotNull(config)
            Papel.entries.forEach { papel ->
                assertEquals(TipoProvedorIa.GEMINI, config!!.provedores[papel])
                assertEquals(MODELOS_SUGERIDOS_GEMINI.first(), config.modelos[papel])
                assertEquals(EsforcoRaciocinio.MEDIO, config.esforcos[papel])
            }
            assertNull(modelo.consumirConfigAlterada())
            assertTrue(modelo.consumirConclusao())
            assertFalse(modelo.consumirConclusao())
        }

    @Test fun conectarSegundoProvedorExibeBannerEAplicarEmTodosAtualizaConfigEAviso() =
        runTest(dispatcher) {
            val gateAplicar = CompletableDeferred<Unit>()
            val gemini = ContaGeminiControlada()
            val repo = RepoConfigFalso(aoSalvar = { gateAplicar.await() })
            val modelo =
                ContaViewModel(
                    conta = ContaControlada(estadoInicial = EstadoConta.CHAVE_API),
                    contaGemini = gemini,
                    repositorioConfig = repo,
                )

            modelo.alternarFormularioGemini()
            modelo.editarChaveGemini("chave-gemini-ficticia")
            modelo.salvarChaveGemini()
            advanceUntilIdle()

            assertEquals(TipoProvedorIa.GEMINI, modelo.estado.bannerSegundoProvedor)
            assertFalse(modelo.estado.conclusaoPendente)
            assertNull(modelo.estado.configAlteradaPendente)

            modelo.aplicarProvedorEmTodos(TipoProvedorIa.GEMINI)
            advanceUntilIdle()

            assertEquals(OperacaoConta.APLICANDO_PROVEDOR, modelo.estado.operacaoEmAndamento)
            assertTrue(modelo.estado.ocupado)

            gateAplicar.complete(Unit)
            advanceUntilIdle()

            assertFalse(modelo.estado.ocupado)
            assertNull(modelo.estado.bannerSegundoProvedor)
            assertEquals("Todos os papéis agora usam ${TipoProvedorIa.GEMINI.rotulo}.", modelo.estado.aviso)
            val config = modelo.consumirConfigAlterada()
            assertNotNull(config)
            Papel.entries.forEach { papel ->
                assertEquals(TipoProvedorIa.GEMINI, config!!.provedores[papel])
            }
            assertNull(modelo.consumirConfigAlterada())
        }

    @Test fun removerChaveGeminiLimpaConexaoBannerEEmiteConclusao() =
        runTest(dispatcher) {
            val gate = CompletableDeferred<Unit>()
            val gemini =
                ContaGeminiControlada(
                    chaveInicial = "chave-gemini-salva",
                    aoRemover = { gate.await() },
                )
            val modelo = ContaViewModel(ContaControlada(), gemini)

            modelo.removerChaveGemini()
            advanceUntilIdle()

            assertEquals(OperacaoConta.REMOVENDO_CHAVE_GEMINI, modelo.estado.operacaoEmAndamento)
            assertTrue(modelo.estado.ocupado)

            gate.complete(Unit)
            advanceUntilIdle()

            assertFalse(modelo.estado.ocupado)
            assertFalse(modelo.estado.conectadaGemini)
            assertNull(gemini.chave)
            assertTrue(modelo.consumirConclusao())
        }

    @Test fun erroIaAoSalvarChaveGeminiExpoeMensagemEspecifica() =
        runTest(dispatcher) {
            val gemini =
                ContaGeminiControlada(
                    aoDefinirChave = {
                        throw ErroIa("Informe uma chave de API do Google AI Studio", TipoErroIa.AUTENTICACAO)
                    },
                )
            val modelo = ContaViewModel(ContaControlada(), gemini)

            modelo.alternarFormularioGemini()
            modelo.editarChaveGemini("invalida")
            modelo.salvarChaveGemini()
            advanceUntilIdle()

            assertEquals("Informe uma chave de API do Google AI Studio", modelo.estado.erroChaveGemini)
            assertFalse(modelo.estado.ocupado)
        }

    private class RepoConfigFalso(
        var atual: ConfigApp = ConfigApp(),
        private val aoCarregar: suspend () -> Unit = {},
        private val aoSalvar: suspend () -> Unit = {},
    ) : RepositorioConfig {
        override suspend fun carregar(): ConfigApp {
            aoCarregar()
            return atual
        }

        override suspend fun salvar(c: ConfigApp) {
            aoSalvar()
            atual = c
        }
    }

    private class ContaGeminiControlada(
        chaveInicial: String? = null,
        private val aoDefinirChave: suspend (String) -> Unit = {},
        private val aoRemover: suspend () -> Unit = {},
    ) : ContaGemini {
        var chave: String? = chaveInicial

        override fun conectada(): Boolean = chave != null

        override suspend fun definirChaveApi(chave: String) {
            aoDefinirChave(chave)
            this.chave = chave
        }

        override suspend fun removerChave() {
            aoRemover()
            chave = null
        }

        override suspend fun chaveParaUso(): String = chave ?: throw IllegalStateException("sem chave")
    }

    private class ContaControlada(
        estadoInicial: EstadoConta = EstadoConta.DESCONECTADA,
        private val erro: Exception? = null,
        private val aoDefinirChave: suspend (String) -> Unit = {},
        private val aoSair: suspend () -> Boolean = { true },
    ) : Conta {
        var chamadas = 0
        var chaveSalva: String? = null
        private var estadoAtual = estadoInicial

        override fun estado(): EstadoConta = estadoAtual

        override suspend fun definirChaveApi(chave: String) {
            aoDefinirChave(chave)
            chaveSalva = chave
            estadoAtual = EstadoConta.CHAVE_API
        }

        override suspend fun entrarComChatGpt(
            aguardarRetorno: suspend () -> Unit,
            abrirNavegador: (Uri) -> Unit,
        ) {
            chamadas += 1
            erro?.let { throw it }
        }

        override suspend fun sair(): Boolean {
            val revogada = aoSair()
            estadoAtual = EstadoConta.DESCONECTADA
            chaveSalva = null
            return revogada
        }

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
