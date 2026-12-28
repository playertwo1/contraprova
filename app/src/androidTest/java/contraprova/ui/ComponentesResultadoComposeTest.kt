package contraprova.ui

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.dp
import contraprova.dados.ModoTema
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Rule
import org.junit.Test

class ComponentesResultadoComposeTest {
    @get:Rule val compose = createComposeRule()

    @Test
    fun pontuacaoTotalECabecalhoCriterioExpoemSemanticaAcessivel() {
        compose.setContent {
            ContraprovaTema(ModoTema.CLARO) {
                Column {
                    PontuacaoTotalResultado(total = 82)
                    CabecalhoCriterioResultado(
                        rotulo = "Clareza",
                        pontos = 18,
                        maximo = 20,
                    )
                }
            }
        }

        compose.onNodeWithText("82/100").assertIsDisplayed()
        compose.onNodeWithContentDescription("Pontuação total: 82 de 100").assertIsDisplayed()
        compose.onNodeWithText("Clareza").assertIsDisplayed()
        compose.onNodeWithText("18/20").assertIsDisplayed()
        compose.onNodeWithContentDescription("Clareza: 18 de 20 pontos").assertIsDisplayed()
    }

    @Test
    fun blocoLacunaExibeOsTresRotulosPadraoEConteudos() {
        compose.setContent {
            ContraprovaTema(ModoTema.CLARO) {
                BlocoLacunaResultado(
                    incerto = "Faltou confirmar a sazonalidade das vendas.",
                    porqueImporta = "Impacta a capacidade de pagamento nos meses fracos.",
                    perguntaAlternativa = "Como varia o faturamento entre janeiro e dezembro?",
                )
            }
        }

        compose.onNodeWithText("O que ficou incerto").assertIsDisplayed()
        compose.onNodeWithText("Faltou confirmar a sazonalidade das vendas.").assertIsDisplayed()
        compose.onNodeWithText("Por que importa").assertIsDisplayed()
        compose.onNodeWithText("Impacta a capacidade de pagamento nos meses fracos.").assertIsDisplayed()
        compose.onNodeWithText("Pergunta alternativa").assertIsDisplayed()
        compose.onNodeWithText("Como varia o faturamento entre janeiro e dezembro?").assertIsDisplayed()
    }

    @Test
    fun cartaoItemCitadoAtualizaFocoEDescartaAncorasAoMudarItens() {
        var estadoCapturado: EstadoAncorasResultado? = null
        var exibirItemCitado by mutableStateOf(true)

        compose.setContent {
            ContraprovaTema(ModoTema.CLARO) {
                val estadoAncoras = rememberEstadoAncorasResultado("sessao-ficticia")
                estadoCapturado = estadoAncoras
                Column(Modifier.verticalScroll(rememberScrollState())) {
                    CartaoAncoradoResultado(
                        id = "criterio:clareza",
                        estadoAncoras = estadoAncoras,
                    ) {
                        Text("Cartão do critério")
                    }
                    if (exibirItemCitado) {
                        CartaoItemCitadoResultado(
                            id = "mensagem:g1",
                            rotulo = "Gerente",
                            texto = "Qual o prazo médio de recebimento?",
                            criteriosVinculados =
                                listOf(
                                    VinculoCriterioResultado(
                                        idAncora = "criterio:clareza",
                                        rotuloCriterio = "Clareza",
                                    ),
                                ),
                            estadoAncoras = estadoAncoras,
                        )
                    }
                }
            }
        }

        assertNull(estadoCapturado?.foco)
        assertEquals(2, estadoCapturado?.quantidadeAncoras)

        compose.onNodeWithText("Ver critério Clareza").performClick()
        compose.waitForIdle()
        assertEquals("criterio:clareza", estadoCapturado?.foco)

        compose.runOnIdle { exibirItemCitado = false }
        compose.waitForIdle()
        assertEquals(1, estadoCapturado?.quantidadeAncoras)
    }

    @Test
    fun botaoExportarRelatorioTemAlturaMinimaEAcionaClique() {
        var cliques = 0
        compose.setContent {
            ContraprovaTema(ModoTema.CLARO) {
                BotaoExportarRelatorio(onClick = { cliques++ })
            }
        }

        compose
            .onNodeWithText("Exportar relatório")
            .assertIsDisplayed()
            .assertHeightIsAtLeast(48.dp)
            .performClick()

        assertEquals(1, cliques)
    }
}
