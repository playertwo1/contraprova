package contraprova

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test

class NavegacaoAvisoTest {
    @get:Rule val compose = createComposeRule()

    @Test fun dispensarConversaEIniciarAnaliseUsaSomenteAcaoNova() {
        val iniciadas = mutableListOf<AcaoAvisoPendente>()
        lateinit var definirAcao: (AcaoAvisoPendente?) -> Unit
        compose.setContent {
            var acao by remember { mutableStateOf<AcaoAvisoPendente?>(AcaoAvisoPendente(ModoInicioAviso.CONVERSA, "caso-conversa")) }
            definirAcao = { acao = it }
            DialogoAvisoCota(
                texto = "Cota fictícia",
                acao = acao,
                aoDispensar = { acao = null },
                aoConfirmar = { iniciadas += it; acao = null },
            )
        }

        compose.onNodeWithText("Voltar").performClick()
        compose.onNodeWithText("Aviso de cota").assertDoesNotExist()
        assertEquals(emptyList<AcaoAvisoPendente>(), iniciadas)

        compose.runOnIdle { definirAcao(AcaoAvisoPendente(ModoInicioAviso.ANALISE, "caso-analise")) }
        compose.onNodeWithText("Começar mesmo assim").performClick()
        compose.waitForIdle()

        assertEquals(listOf(AcaoAvisoPendente(ModoInicioAviso.ANALISE, "caso-analise")), iniciadas)
        compose.onNodeWithText("Aviso de cota").assertDoesNotExist()
    }
}
