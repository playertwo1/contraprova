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
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isHeading
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.unit.dp
import contraprova.dados.ModoTema
import contraprova.ia.Conta
import contraprova.ia.CredencialIa
import contraprova.ia.EstadoConta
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

        compose.onNode(hasText("Conta") and isHeading()).assertIsDisplayed()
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
        compose.onNodeWithText("Cancelar login").assertIsDisplayed()
        compose.onNodeWithText("Entrar com ChatGPT").assertIsNotEnabled()
        compose.onNodeWithText("Usar chave de API").assertIsNotEnabled()

        compose.onNodeWithText("Cancelar login").performClick()
        compose.waitForIdle()

        assertTrue(cancelado)
        compose.onNodeWithText("Cancelar login").assertDoesNotExist()
        compose.onNodeWithText("Entrar com ChatGPT").assertIsEnabled()
        compose.onNodeWithText("Usar chave de API").assertIsEnabled()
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
        compose.onNodeWithText("Cancelar login").assertIsDisplayed()

        compose.runOnUiThread {
            compose.activity.onBackPressedDispatcher.onBackPressed()
        }
        compose.waitForIdle()

        assertTrue(cancelado)
        compose.onNodeWithText("Cancelar login").assertDoesNotExist()
        compose.onNodeWithText("Entrar com ChatGPT").assertIsEnabled()
        compose.onNodeWithText("Usar chave de API").assertIsEnabled()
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
        compose.onNodeWithText("Cancelar login").assertIsDisplayed()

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
        compose.onNodeWithText("Cancelar login").assertIsDisplayed()

        compose.onNodeWithText("← Voltar").performScrollTo().performClick()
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

        compose.onNodeWithText("Usar chave de API").performScrollTo().performClick()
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
        compose.onNodeWithText("← Voltar").performScrollTo().assertIsDisplayed()
    }

    private class ContaFicticia(
        private val estadoAtual: EstadoConta = EstadoConta.DESCONECTADA,
        private val aoEntrar: suspend () -> Unit = {},
        private val aoDefinirChave: suspend (String) -> Unit = {},
    ) : Conta {
        override fun estado(): EstadoConta = estadoAtual

        override suspend fun definirChaveApi(chave: String) = aoDefinirChave(chave)

        override suspend fun entrarComChatGpt(
            aguardarRetorno: suspend () -> Unit,
            abrirNavegador: (Uri) -> Unit,
        ) = aoEntrar()

        override suspend fun sair(): Boolean = true

        override suspend fun credencialParaUso(): CredencialIa = CredencialIa("token-ficticio", true)
    }
}
