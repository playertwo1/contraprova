package contraprova.conta

import android.net.Uri
import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isHeading
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.unit.dp
import contraprova.dados.ConfigApp
import contraprova.dados.EsforcoRaciocinio
import contraprova.dados.MODELOS_SUGERIDOS_GEMINI
import contraprova.dados.ModoTema
import contraprova.dados.RepositorioConfig
import contraprova.dados.TipoProvedorIa
import contraprova.ia.Conta
import contraprova.ia.ContaGemini
import contraprova.ia.CredencialIa
import contraprova.ia.EstadoConta
import contraprova.ia.Papel
import contraprova.ui.ContraprovaTema
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

class TelaContaComposeTest {
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()

    @Test
    fun tituloContaExpoeSemanticaDeCabecalho() {
        compose.setContent {
            ContraprovaTema(ModoTema.CLARO) {
                TelaConta(conta = ContaFicticia(), onConcluido = {})
            }
        }

        compose.onNode(hasText("Quem faz o outro lado?") and isHeading()).assertIsDisplayed()
    }

    @Test
    fun cancelarLoginPeloBotaoCancelaCorrotinaERehabilitaAcoes() {
        val gate = CompletableDeferred<Unit>()
        var cancelado = false
        val conta =
            ContaFicticia(
                aoEntrar = {
                    try {
                        gate.await()
                    } catch (e: CancellationException) {
                        cancelado = true
                        throw e
                    }
                },
            )

        compose.setContent {
            ContraprovaTema(ModoTema.CLARO) {
                TelaConta(conta = conta, onConcluido = {}, onVoltar = null)
            }
        }

        compose.onNodeWithText("Entrar com ChatGPT").performClick()
        compose.onNodeWithText("Aguardando login com ChatGPT…").assertIsDisplayed()
        compose.onNodeWithText("Cancelar login").performScrollTo().assertIsDisplayed()
        compose.onNodeWithText("Entrar com ChatGPT").assertIsNotEnabled()
        compose.onNodeWithText("Chave da OpenAI").assertIsNotEnabled()

        compose.onNodeWithText("Cancelar login").performClick()
        compose.waitForIdle()

        assertTrue(cancelado)
        compose.onNodeWithText("Cancelar login").assertDoesNotExist()
        compose.onNodeWithText("Entrar com ChatGPT").assertIsEnabled()
        compose.onNodeWithText("Chave da OpenAI").assertIsEnabled()
    }

    @Test
    fun voltarDoSistemaDuranteLoginDesconectadoCancelaLoginSemSair() {
        val gate = CompletableDeferred<Unit>()
        var cancelado = false
        val conta =
            ContaFicticia(
                aoEntrar = {
                    try {
                        gate.await()
                    } catch (e: CancellationException) {
                        cancelado = true
                        throw e
                    }
                },
            )

        compose.setContent {
            ContraprovaTema(ModoTema.CLARO) {
                TelaConta(conta = conta, onConcluido = {}, onVoltar = null)
            }
        }

        compose.onNodeWithText("Entrar com ChatGPT").performClick()
        compose.onNodeWithText("Cancelar login").performScrollTo().assertIsDisplayed()

        compose.runOnUiThread {
            compose.activity.onBackPressedDispatcher.onBackPressed()
        }
        compose.waitForIdle()

        assertTrue(cancelado)
        compose.onNodeWithText("Cancelar login").assertDoesNotExist()
        compose.onNodeWithText("Entrar com ChatGPT").assertIsEnabled()
        compose.onNodeWithText("Chave da OpenAI").assertIsEnabled()
    }

    @Test
    fun sairPorVoltarDoSistemaCancelaLoginEDeixaTelaOciosaAoReabrir() {
        val gate = CompletableDeferred<Unit>()
        var cancelado = false
        var voltas = 0
        var exibirTela by mutableStateOf(true)
        val conta =
            ContaFicticia(
                aoEntrar = {
                    try {
                        gate.await()
                    } catch (e: CancellationException) {
                        cancelado = true
                        throw e
                    }
                },
            )

        compose.setContent {
            ContraprovaTema(ModoTema.CLARO) {
                if (exibirTela) {
                    TelaConta(
                        conta = conta,
                        onConcluido = {},
                        onVoltar = {
                            voltas++
                            exibirTela = false
                        },
                    )
                }
            }
        }

        compose.onNodeWithText("Entrar com ChatGPT").performClick()
        compose.onNodeWithText("Cancelar login").performScrollTo().assertIsDisplayed()

        compose.runOnUiThread {
            compose.activity.onBackPressedDispatcher.onBackPressed()
        }
        compose.waitForIdle()

        assertTrue(cancelado)
        assertEquals(1, voltas)

        // Reabre TelaConta no mesmo Activity: ViewModel deve estar ocioso.
        compose.runOnUiThread { exibirTela = true }
        compose.waitForIdle()

        compose.onNodeWithText("Cancelar login").assertDoesNotExist()
        compose.onNodeWithText("Entrar com ChatGPT").assertIsEnabled()
    }

    @Test
    fun sairPeloBotaoVoltarCancelaLoginEDeixaTelaOciosaAoReabrir() {
        val gate = CompletableDeferred<Unit>()
        var cancelado = false
        var voltas = 0
        var exibirTela by mutableStateOf(true)
        val conta =
            ContaFicticia(
                aoEntrar = {
                    try {
                        gate.await()
                    } catch (e: CancellationException) {
                        cancelado = true
                        throw e
                    }
                },
            )

        compose.setContent {
            ContraprovaTema(ModoTema.CLARO) {
                if (exibirTela) {
                    TelaConta(
                        conta = conta,
                        onConcluido = {},
                        onVoltar = {
                            voltas++
                            exibirTela = false
                        },
                    )
                }
            }
        }

        compose.onNodeWithText("Entrar com ChatGPT").performClick()
        compose.onNodeWithText("Cancelar login").performScrollTo().assertIsDisplayed()

        compose.onNodeWithContentDescription("Voltar").performClick()
        compose.waitForIdle()

        assertTrue(cancelado)
        assertEquals(1, voltas)

        compose.runOnUiThread { exibirTela = true }
        compose.waitForIdle()

        compose.onNodeWithText("Cancelar login").assertDoesNotExist()
        compose.onNodeWithText("Entrar com ChatGPT").assertIsEnabled()
    }

    @Test
    fun formularioChaveDeApiPermiteRolagemEmTelaCompacta() {
        var chaveSalva: String? = null
        val conta = ContaFicticia(aoDefinirChave = { chaveSalva = it })

        compose.setContent {
            ContraprovaTema(ModoTema.CLARO) {
                // Os insets (barras e teclado) são os da janela real, não desta caixa compacta simulada.
                Box(
                    Modifier
                        .size(
                            width = 320.dp,
                            height = 240.dp,
                        ).consumeWindowInsets(WindowInsets.safeDrawing),
                ) {
                    TelaConta(conta = conta, onConcluido = {}, onVoltar = {})
                }
            }
        }

        compose.onNodeWithText("Chave da OpenAI").performScrollTo().performClick()
        compose
            .onNodeWithText(
                "Chave de API",
            ).performScrollTo()
            .assertIsDisplayed()
            .performTextInput("chave-ficticia-teste")
        compose
            .onNodeWithText(
                "Salvar chave de API",
            ).performScrollTo()
            .assertIsDisplayed()
            .performClick()
        compose.waitForIdle()

        assertEquals("chave-ficticia-teste", chaveSalva)
        compose.onNodeWithContentDescription("Voltar").assertIsDisplayed()
    }

    @Test
    fun chaveDoGoogleAiStudioSalvaERemoveQuandoContaGeminiEPassada() {
        val gemini = ContaGeminiFicticia()
        var concluidos = 0

        compose.setContent {
            ContraprovaTema(ModoTema.CLARO) {
                TelaConta(
                    conta = ContaFicticia(),
                    onConcluido = { concluidos++ },
                    onVoltar = {},
                    contaGemini = gemini,
                )
            }
        }

        compose.onNodeWithText("Chave do Gemini").performScrollTo().assertIsDisplayed()
        compose.onNodeWithText("Google AI Studio").performScrollTo().performClick()
        compose
            .onNodeWithText(
                "Chave de API do Google AI Studio",
            ).performScrollTo()
            .assertIsDisplayed()
            .performTextInput("chave-gemini-ficticia")
        compose.onNodeWithText("Salvar chave do Google AI Studio").performScrollTo().performClick()
        compose.waitForIdle()

        assertEquals("chave-gemini-ficticia", gemini.chave)
        compose.onNodeWithText("Conectado com chave do Google AI Studio").performScrollTo().assertIsDisplayed()
        compose.onNodeWithText("Chave de API do Google AI Studio").assertDoesNotExist()

        compose.onNodeWithText("Remover chave do Google AI Studio").performScrollTo().performClick()
        compose.waitForIdle()

        assertEquals(null, gemini.chave)
        compose.onNodeWithText("Google AI Studio").performScrollTo().assertIsDisplayed()
        compose.onNodeWithText("Conectado com chave do Google AI Studio").assertDoesNotExist()
        assertEquals(2, concluidos)
    }

    @Test
    fun salvarChaveGeminiSemOpenAiAlinhaTodosOsPapeisAntesDeConcluir() {
        val gemini = ContaGeminiFicticia()
        val repo = RepoConfigFalso()
        var configNoConcluido: ConfigApp? = null

        compose.setContent {
            ContraprovaTema(ModoTema.CLARO) {
                TelaConta(
                    conta = ContaFicticia(estadoAtual = EstadoConta.DESCONECTADA),
                    onConcluido = { configNoConcluido = repo.atual },
                    onVoltar = {},
                    contaGemini = gemini,
                    repositorioConfig = repo,
                )
            }
        }

        compose.onNodeWithText("Google AI Studio").performScrollTo().performClick()
        compose
            .onNodeWithText("Chave de API do Google AI Studio")
            .performScrollTo()
            .performTextInput("chave-gemini-ficticia")
        compose.onNodeWithText("Salvar chave do Google AI Studio").performScrollTo().performClick()
        compose.waitForIdle()

        val salva = requireNotNull(configNoConcluido)
        Papel.entries.forEach { papel ->
            assertEquals(TipoProvedorIa.GEMINI, salva.provedores[papel])
            assertEquals(MODELOS_SUGERIDOS_GEMINI.first(), salva.modelos[papel])
            assertEquals(EsforcoRaciocinio.MEDIO, salva.esforcos[papel])
        }
    }

    @Test
    fun conectarSegundoProvedorMantemPapeisEMostraBannerDeTrocaEmUmToque() {
        val gemini = ContaGeminiFicticia()
        val repo = RepoConfigFalso()
        var concluidos = 0

        compose.setContent {
            ContraprovaTema(ModoTema.CLARO) {
                TelaConta(
                    conta = ContaFicticia(estadoAtual = EstadoConta.CHAVE_API),
                    onConcluido = { concluidos++ },
                    onVoltar = {},
                    contaGemini = gemini,
                    repositorioConfig = repo,
                )
            }
        }

        compose.onNodeWithText("Google AI Studio").performScrollTo().performClick()
        compose
            .onNodeWithText("Chave de API do Google AI Studio")
            .performScrollTo()
            .performTextInput("chave-gemini-ficticia")
        compose.onNodeWithText("Salvar chave do Google AI Studio").performScrollTo().performClick()
        compose.waitForIdle()

        assertEquals(0, concluidos)
        Papel.entries.forEach { papel ->
            assertEquals(TipoProvedorIa.OPENAI, repo.atual.provedores[papel])
        }
        compose
            .onNodeWithText("Usar Google AI Studio em todos")
            .performScrollTo()
            .assertIsDisplayed()
            .performClick()
        compose.waitForIdle()

        Papel.entries.forEach { papel ->
            assertEquals(TipoProvedorIa.GEMINI, repo.atual.provedores[papel])
            assertEquals(MODELOS_SUGERIDOS_GEMINI.first(), repo.atual.modelos[papel])
        }
    }

    @Test
    fun loginChatGptAvisaConclusaoMesmoComGravacaoLentaDaConfig() {
        val gravacao = CompletableDeferred<Unit>()
        var concluidos = 0

        compose.setContent {
            ContraprovaTema(ModoTema.CLARO) {
                TelaConta(
                    conta = ContaFicticia(),
                    onConcluido = { concluidos++ },
                    onVoltar = {},
                    contaGemini = ContaGeminiFicticia(),
                    repositorioConfig = RepoConfigFalso(aoCarregar = { gravacao.await() }),
                )
            }
        }

        compose.onNodeWithText("Entrar com ChatGPT").performClick()
        compose.waitForIdle()
        assertEquals(0, concluidos)

        gravacao.complete(Unit)
        compose.waitForIdle()
        assertEquals(1, concluidos)
    }

    @Test
    fun recriacaoDeComposicaoPreservaFormularioChaveEVisibilidade() {
        var exibirTela by mutableStateOf(true)
        val conta = ContaFicticia()

        compose.setContent {
            ContraprovaTema(ModoTema.CLARO) {
                if (exibirTela) {
                    TelaConta(
                        conta = conta,
                        onConcluido = {},
                        onVoltar = {},
                    )
                }
            }
        }

        compose.onNodeWithText("Chave da OpenAI").performScrollTo().performClick()
        compose
            .onNodeWithText("Chave de API")
            .performScrollTo()
            .performTextInput("sk-chave-visivel")
        compose
            .onNodeWithContentDescription("Mostrar Chave de API")
            .performScrollTo()
            .performClick()
        compose.waitForIdle()

        compose.onNodeWithContentDescription("Ocultar Chave de API").assertIsDisplayed()
        compose.onNodeWithText("sk-chave-visivel").assertIsDisplayed()

        // Simula recriação da tela preservando o ViewModelStore da Activity.
        compose.runOnUiThread { exibirTela = false }
        compose.waitForIdle()
        compose.runOnUiThread { exibirTela = true }
        compose.waitForIdle()

        compose.onNodeWithText("Ocultar chave de API").performScrollTo().assertIsDisplayed()
        compose.onNodeWithContentDescription("Ocultar Chave de API").performScrollTo().assertIsDisplayed()
        compose.onNodeWithText("sk-chave-visivel").performScrollTo().assertIsDisplayed()
    }

    @Test
    fun operacaoEmAndamentoSobreviveRecriacaoExibeProgressoMantemAltura64dpEAnunciaAviso() {
        val gateSair = CompletableDeferred<Boolean>()
        var exibirTela by mutableStateOf(true)
        var concluidos = 0
        val conta =
            ContaFicticia(
                estadoAtual = EstadoConta.CHATGPT,
                aoSair = { gateSair.await() },
            )
        val gemini = ContaGeminiFicticia()

        compose.setContent {
            ContraprovaTema(ModoTema.CLARO) {
                if (exibirTela) {
                    TelaConta(
                        conta = conta,
                        onConcluido = { concluidos++ },
                        onVoltar = {},
                        contaGemini = gemini,
                    )
                }
            }
        }

        compose.onNodeWithText("Sair").performScrollTo().performClick()
        compose.waitForIdle()

        compose
            .onNodeWithText("Saindo da conta OpenAI…")
            .performScrollTo()
            .assertIsDisplayed()
            .assert(SemanticsMatcher.expectValue(SemanticsProperties.LiveRegion, LiveRegionMode.Polite))
        compose
            .onNodeWithText("Google AI Studio")
            .performScrollTo()
            .assertIsNotEnabled()
            .assertHeightIsAtLeast(64.dp)

        // Simula rotação/recriação enquanto a revogação remota está em andamento.
        compose.runOnUiThread { exibirTela = false }
        compose.waitForIdle()
        compose.runOnUiThread { exibirTela = true }
        compose.waitForIdle()

        compose.onNodeWithText("Saindo da conta OpenAI…").performScrollTo().assertIsDisplayed()

        gateSair.complete(false)
        compose.waitForIdle()

        assertEquals(1, concluidos)
        compose
            .onNodeWithText(ContaViewModel.AVISO_REVOGACAO_NAO_CONFIRMADA)
            .performScrollTo()
            .assertIsDisplayed()
            .assert(SemanticsMatcher.expectValue(SemanticsProperties.LiveRegion, LiveRegionMode.Polite))
    }

    @Test
    fun erroAoSalvarChaveExibeSupportingTextComLiveRegionPolite() {
        val conta =
            ContaFicticia(
                aoDefinirChave = { throw IllegalStateException("erro cifragem") },
            )

        compose.setContent {
            ContraprovaTema(ModoTema.CLARO) {
                TelaConta(
                    conta = conta,
                    onConcluido = {},
                    onVoltar = {},
                )
            }
        }

        compose.onNodeWithText("Chave da OpenAI").performScrollTo().performClick()
        compose
            .onNodeWithText("Chave de API")
            .performScrollTo()
            .performTextInput("chave-erro")
        compose.onNodeWithText("Salvar chave de API").performScrollTo().performClick()
        compose.waitForIdle()

        compose
            .onNodeWithText(ContaViewModel.ERRO_GENERICO_CONTA)
            .performScrollTo()
            .assertIsDisplayed()
            .assert(SemanticsMatcher.expectValue(SemanticsProperties.LiveRegion, LiveRegionMode.Polite))
    }

    private class RepoConfigFalso(
        var atual: ConfigApp = ConfigApp(),
        private val aoCarregar: suspend () -> Unit = {},
    ) : RepositorioConfig {
        override suspend fun carregar(): ConfigApp {
            aoCarregar()
            return atual
        }

        override suspend fun salvar(c: ConfigApp) {
            atual = c
        }
    }

    private class ContaGeminiFicticia : ContaGemini {
        var chave: String? = null

        override fun conectada(): Boolean = chave != null

        override suspend fun definirChaveApi(chave: String) {
            this.chave = chave
        }

        override suspend fun removerChave() {
            chave = null
        }

        override suspend fun chaveParaUso(): String = chave ?: throw IllegalStateException("sem chave")
    }

    private class ContaFicticia(
        private var estadoAtual: EstadoConta = EstadoConta.DESCONECTADA,
        private val aoEntrar: suspend () -> Unit = {},
        private val aoDefinirChave: suspend (String) -> Unit = {},
        private val aoSair: suspend () -> Boolean = { true },
    ) : Conta {
        override fun estado(): EstadoConta = estadoAtual

        override suspend fun definirChaveApi(chave: String) = aoDefinirChave(chave)

        override suspend fun entrarComChatGpt(
            aguardarRetorno: suspend () -> Unit,
            abrirNavegador: (Uri) -> Unit,
        ) = aoEntrar()

        override suspend fun sair(): Boolean {
            val revogada = aoSair()
            estadoAtual = EstadoConta.DESCONECTADA
            return revogada
        }

        override suspend fun credencialParaUso(): CredencialIa = CredencialIa("token-ficticio", true)
    }
}
