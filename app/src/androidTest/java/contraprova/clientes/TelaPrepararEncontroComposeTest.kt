package contraprova.clientes

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.width
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotSelected
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasParent
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.height
import androidx.compose.ui.unit.width
import contraprova.conversa.ELENCO_CLIENTES
import contraprova.conversa.SITUACOES_ENCONTRO
import contraprova.conversa.parEncontroPermitido
import contraprova.dados.ModoTema
import contraprova.ui.ContraprovaTema
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

class TelaPrepararEncontroComposeTest {
    @get:Rule val compose = createComposeRule()

    private val ehRadioButton = SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.RadioButton)
    private val emGrupoSelecionavel = hasParent(SemanticsMatcher.keyIsDefined(SemanticsProperties.SelectableGroup))

    @Test
    fun cartoesSituacaoExpoemRadioGrupoSelecionavelEEstadoSelecionado() {
        val cliente = ELENCO_CLIENTES.first()
        val permitidas = SITUACOES_ENCONTRO.filter { parEncontroPermitido(cliente.id, it.id) }
        assertTrue("Cliente deve ter ao menos duas situações permitidas", permitidas.size >= 2)
        val primeira = permitidas[0]
        val segunda = permitidas[1]

        compose.setContent {
            ContraprovaTema(ModoTema.CLARO) {
                TelaPrepararEncontro(
                    cliente = cliente,
                    onVoltar = {},
                    onComecar = { _, _, _ -> },
                )
            }
        }

        val cartaoPrimeira =
            compose
                .onNode(ehRadioButton and emGrupoSelecionavel and hasText(primeira.nome, substring = true))
                .performScrollTo()
                .assertIsDisplayed()
                .assertIsSelected()
        val cartaoSegunda =
            compose
                .onNode(ehRadioButton and emGrupoSelecionavel and hasText(segunda.nome, substring = true))
                .performScrollTo()
                .assertIsDisplayed()
                .assertIsNotSelected()

        cartaoSegunda.performClick().assertIsSelected()
        cartaoPrimeira.performScrollTo().assertIsNotSelected()
    }

    @Test
    fun chipsNivelExpoemRotuloDescritivoGrupoSelecionavelLiveRegionE48dpEmTelaEstreita() {
        val cliente = ELENCO_CLIENTES.first()

        compose.setContent {
            ContraprovaTema(ModoTema.CLARO) {
                Box(Modifier.width(320.dp).fillMaxHeight().testTag("conteiner-estreito")) {
                    TelaPrepararEncontro(
                        cliente = cliente,
                        onVoltar = {},
                        onComecar = { _, _, _ -> },
                    )
                }
            }
        }

        val conteinerBounds = compose.onNodeWithTag("conteiner-estreito").getUnclippedBoundsInRoot()
        (1..5).forEach { nivel ->
            val chip =
                compose
                    .onNode(hasContentDescription("Nível $nivel de 5") and emGrupoSelecionavel)
                    .performScrollTo()
                    .assertIsDisplayed()
            val bounds = chip.getUnclippedBoundsInRoot()
            assertTrue("Chip de nível $nivel deve ter altura mínima de 48 dp", bounds.height >= 48.dp)
            assertTrue("Chip de nível $nivel deve ter largura mínima de 48 dp", bounds.width >= 48.dp)
            assertTrue(
                "Chip de nível $nivel deve quebrar sem ultrapassar o contêiner estreito",
                bounds.right <= conteinerBounds.right + 1.dp,
            )
        }

        compose
            .onNodeWithText(resumoNivel(2))
            .performScrollTo()
            .assertIsDisplayed()
            .assert(SemanticsMatcher.expectValue(SemanticsProperties.LiveRegion, LiveRegionMode.Polite))

        compose
            .onNode(hasContentDescription("Nível 5 de 5") and emGrupoSelecionavel)
            .performScrollTo()
            .performClick()
            .assertIsSelected()

        compose
            .onNodeWithText(resumoNivel(5))
            .performScrollTo()
            .assertIsDisplayed()
            .assert(SemanticsMatcher.expectValue(SemanticsProperties.LiveRegion, LiveRegionMode.Polite))
    }
}
