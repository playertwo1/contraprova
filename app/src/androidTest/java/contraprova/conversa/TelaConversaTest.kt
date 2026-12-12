package contraprova.conversa

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import contraprova.caso.*
import kotlinx.coroutines.CompletableDeferred
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Rule
import org.junit.Test

class TelaConversaTest {
    @get:Rule val compose = createComposeRule()

    @Test fun enviaFalaEExibeRespostaDoClienteVirtualSimulado() {
        val arquivo = ArquivoEmMemoria()
        compose.setContent {
            TelaConversa(caso(), sessao(), ClienteSimulado(), arquivo, {}, {}, {})
        }
        compose.onNodeWithText("Sua fala").performTextInput("Como está o caixa?")
        compose.onNodeWithText("Enviar").performClick()
        compose.onNodeWithText("O caixa está estável.").assertIsDisplayed()
        compose.runOnIdle { assertEquals(2, arquivo.sessao?.mensagens?.size) }
    }

    @Test fun noLimiteDeFalasAAvaliacaoSoApareceDepoisDaRespostaPendente() {
        val resposta = CompletableDeferred<TurnoCliente>()
        val arquivo = ArquivoEmMemoria()
        compose.setContent {
            TelaConversa(caso(), sessao(), ClienteSuspenso(limiteFalas = 1, resposta = resposta), arquivo, {}, {}, {})
        }
        compose.onNodeWithText("Sua fala").performTextInput("Como está o caixa?")
        compose.onNodeWithText("Enviar").performClick()

        compose.onNodeWithText("O cliente está respondendo…").assertIsDisplayed()
        compose.onNodeWithText("Ver avaliação").assertDoesNotExist()
        compose.onNodeWithText("Encerrar e avaliar").assertDoesNotExist()
        compose.runOnIdle { assertNull(arquivo.sessao) }

        resposta.complete(TurnoCliente("O caixa está estável.", emptyList(), "neutro"))
        compose.waitUntil(5_000) { compose.onAllNodesWithText("Ver avaliação").fetchSemanticsNodes().isNotEmpty() }
        compose.onNodeWithText("Ver avaliação").assertIsDisplayed()
        compose.runOnIdle { assertEquals(2, arquivo.sessao?.mensagens?.size) }
    }

    @Test fun cancelarDevolveOTextoEsemGravarNada() {
        val arquivo = ArquivoEmMemoria()
        compose.setContent {
            TelaConversa(caso(), sessao(), ClienteSuspenso(limiteFalas = 12, resposta = CompletableDeferred()), arquivo, {}, {}, {})
        }
        compose.onNodeWithText("Sua fala").performTextInput("Como está o caixa?")
        compose.onNodeWithText("Enviar").performClick()
        compose.onNodeWithText("Cancelar").performClick()

        compose.waitUntil(5_000) { compose.onAllNodesWithText("Como está o caixa?").fetchSemanticsNodes().isNotEmpty() }
        compose.onNodeWithText("Sua fala").assertIsDisplayed()
        compose.onNodeWithText("Encerrar e avaliar").assertDoesNotExist()
        compose.runOnIdle { assertNull(arquivo.sessao) }
    }

    private class ClienteSimulado : ClienteVirtual {
        override val limiteFalas = 12
        override suspend fun responder(caso: Caso, sessao: SessaoConversa, texto: String) = TurnoCliente("O caixa está estável.", emptyList(), "neutro")
    }
    private class ClienteSuspenso(override val limiteFalas: Int, private val resposta: CompletableDeferred<TurnoCliente>) : ClienteVirtual {
        override suspend fun responder(caso: Caso, sessao: SessaoConversa, texto: String): TurnoCliente = resposta.await()
    }
    private class ArquivoEmMemoria : ArquivoConversas {
        var sessao: SessaoConversa? = null
        override suspend fun salvar(sessao: SessaoConversa) { this.sessao = sessao }
        override suspend fun buscar(id: String) = sessao?.takeIf { it.id == id }
        override suspend fun listar() = listOfNotNull(sessao)
        override suspend fun doCaso(casoId: String) = sessao?.takeIf { it.casoId == casoId }
    }
    private fun sessao() = SessaoConversa("sessao", "caso", PersonaCliente("Ana", 40, "Sócia", "prudente", "direta", emptyList(), emptyList(), emptyList(), "promessa"), criadaEm = 1, atualizadaEm = 1)
    private fun caso() = Caso("caso", Empresa("Fictícia", "Fictícia LTDA", "serviços", "Cidade/BR", 2000, 5, "Empresa fictícia"), Nivel.INICIANTE, false,
        Pedido("capital", 1000, 12, "caixa", 0), Dre("2025", 10000, 0, 10000, 5000, 2000, 3000, 0, 0, 3000),
        Balanco("2025", 1, 1, 2, 1, 0, 1, 2, 30, 20, 0), FluxoCaixa("2025", 3000, 0, 0), emptyList(), emptyList(), emptyList(), emptyList(), 1)
}
