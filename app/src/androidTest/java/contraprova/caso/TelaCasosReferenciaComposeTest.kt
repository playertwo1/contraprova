package contraprova.caso

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.width
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.dp
import contraprova.dados.ModoTema
import contraprova.ui.ContraprovaTema
import kotlinx.coroutines.CompletableDeferred
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

class TelaCasosReferenciaComposeTest {
    @get:Rule val compose = createComposeRule()

    @Test fun exibeCarregamentoEnquantoAssetCarregaEDepoisGradeDe3Colunas() {
        val portao = CompletableDeferred<List<Caso>>()
        val casos =
            listOf(
                casoExemplo("ref-01", "Padaria Aurora"),
                casoExemplo("ref-02", "Retífica Torque"),
                casoExemplo("ref-03", "Oficina Sul"),
            )
        var aberto: Caso? = null
        compose.setContent {
            ContraprovaTema(ModoTema.CLARO) {
                Box(Modifier.width(360.dp)) {
                    TelaCasosReferencia(
                        onAbrir = { aberto = it },
                        onVoltar = {},
                        carregar = { portao.await() },
                    )
                }
            }
        }

        compose.onNodeWithText("Carregando casos de referência…").assertIsDisplayed()
        portao.complete(casos)
        compose.waitUntil(5_000) {
            compose.onAllNodesWithText("Padaria Aurora").fetchSemanticsNodes().isNotEmpty()
        }

        val b1 = compose.onNodeWithText("Padaria Aurora").getUnclippedBoundsInRoot()
        val b2 = compose.onNodeWithText("Retífica Torque").getUnclippedBoundsInRoot()
        val b3 = compose.onNodeWithText("Oficina Sul").getUnclippedBoundsInRoot()
        assertTrue(b2.left > b1.right)
        assertTrue(b3.left > b2.right)

        compose.onNodeWithText("Padaria Aurora").performClick()
        assertEquals("ref-01", aberto?.id)
    }

    @Test fun exibeErroERecarregaAoTentarNovamente() {
        var chamadas = 0
        compose.setContent {
            ContraprovaTema(ModoTema.CLARO) {
                TelaCasosReferencia(
                    onAbrir = {},
                    onVoltar = {},
                    carregar = {
                        chamadas++
                        if (chamadas == 1) {
                            throw IllegalStateException("falha de leitura")
                        }
                        listOf(casoExemplo("ref-01", "Padaria Aurora"))
                    },
                )
            }
        }

        compose.onNodeWithText("Tentar de novo").assertIsDisplayed().performClick()
        compose.waitUntil(5_000) {
            compose.onAllNodesWithText("Padaria Aurora").fetchSemanticsNodes().isNotEmpty()
        }
        compose.onNodeWithText("Padaria Aurora").assertIsDisplayed()
        assertEquals(2, chamadas)
    }

    private fun casoExemplo(
        id: String,
        nome: String,
    ) = Caso(
        id = id,
        empresa = Empresa(nome, "$nome Ltda.", "alimentação", "Belo Horizonte/MG", 2015, 14, "Empresa fictícia."),
        nivel = Nivel.INICIANTE,
        incomum = false,
        pedido = Pedido("Capital de giro", 120_000, 24, "Reposição de estoque", 0),
        dre = Dre("2025", 1_000_000, 100_000, 900_000, 400_000, 300_000, 200_000, 20_000, -30_000, 150_000),
        balanco = Balanco("31/12/2025", 300_000, 500_000, 800_000, 200_000, 250_000, 350_000, 800_000, 25, 30, 40),
        fluxo = FluxoCaixa("2025", 180_000, 24_000, 96_000),
        dividas = emptyList(),
        garantias = emptyList(),
        documentosFaltantes = emptyList(),
        fatosOcultos = emptyList(),
        criadoEm = 1L,
    )
}
