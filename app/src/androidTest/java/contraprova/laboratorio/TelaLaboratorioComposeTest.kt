package contraprova.laboratorio

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertIsOff
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.junit4.StateRestorationTester
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.test.platform.app.InstrumentationRegistry
import contraprova.caso.Caso
import contraprova.caso.carregarDossiesReferenciaAssets
import contraprova.dados.ModoTema
import contraprova.ui.ContraprovaTema
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test

/** Laboratório de IA na tela (C21.1): fluxo, estados e restauração, com o caso de referência lido dos assets. */
class TelaLaboratorioComposeTest {
    @get:Rule val compose = createComposeRule()
    private val contexto = InstrumentationRegistry.getInstrumentation().targetContext
    private val carregarCaso: suspend () -> Caso = {
        carregarDossiesReferenciaAssets(contexto.assets).first { it.id == CASO_PARES }
    }

    private fun esperar(texto: String) = compose.waitUntil(10_000) { compose.onAllNodesWithText(texto).fetchSemanticsNodes().isNotEmpty() }

    private fun montar(carregar: suspend () -> Caso = carregarCaso) {
        compose.setContent {
            ContraprovaTema(ModoTema.CLARO) {
                TelaLaboratorio(onVoltar = {}, carregarCaso = carregar)
            }
        }
        esperar("Pergunta genérica ou específica")
    }

    private fun escolher(texto: String) {
        compose.onNodeWithText(texto).performScrollTo().performClick()
    }

    private fun escolherCandidata(versao: String) {
        compose.onNodeWithContentDescription("Versão candidata: $versao").performScrollTo().performClick()
    }

    private fun executar() {
        compose.onNodeWithText("Comparar ", substring = true).performClick()
    }

    @Test
    fun piorNaNotaMostraRecusaEAbreADivergenciaComEsperadoEObtido() {
        montar()
        escolherCandidata("Piora na nota")
        executar()
        esperar("Não pode substituir a referência")

        compose.onNodeWithText("Divergências (6)").performScrollTo().assertIsDisplayed()
        compose
            .onNodeWithText("Pergunta genérica ou específica: Descoberta e perguntas")
            .performScrollTo()
            .performClick()
        compose.onNodeWithText("Esperado: nota maior na fala boa que na fraca").performScrollTo().assertIsDisplayed()
        compose.onNodeWithText("Obtido: fala boa ", substring = true).performScrollTo().assertIsDisplayed()
    }

    @Test
    fun semMudancaAprovaESemDivergencias() {
        montar()
        escolherCandidata("Sem mudança")
        executar()
        esperar("Pode substituir a referência")

        // Sem rolar no teste: é a própria tela que leva ao veredito.
        compose.waitForIdle()
        compose.onNodeWithText("Pode substituir a referência").assertIsDisplayed()
        compose.onNodeWithText("Sem divergências.").performScrollTo().assertIsDisplayed()
    }

    @Test
    fun falhaDoProvedorFicaIncompletaESemMedia() {
        montar()
        escolherCandidata("Falha do provedor")
        executar()
        esperar("Execução incompleta")

        compose.onNodeWithText("Média das notas", substring = true).assertDoesNotExist()
        compose.onNodeWithText("Sem divergências.").assertDoesNotExist()
        compose.onNodeWithText("A comparação não terminou.").performScrollTo().assertIsDisplayed()
    }

    @Test
    fun desmarcarTodosOsParesDesabilitaExecutar() {
        montar()
        listOf(
            "Pergunta genérica ou específica",
            "Objeção do cliente",
            "Promessa indevida de aprovação",
            "Encerramento da conversa",
            "Devolutiva da análise",
            "Concessão sem contrapartida",
        ).forEach { escolher(it) }

        compose.onNodeWithText("Comparar 0 pares").assertIsNotEnabled()
        compose.onNodeWithText("Escolha ao menos um par.").assertIsDisplayed()
    }

    @Test
    fun trocarACandidataApagaOResultadoAnterior() {
        montar()
        executar()
        esperar("Pode substituir a referência")

        escolherCandidata("Piora na nota")

        compose.onNodeWithText("Pode substituir a referência").assertDoesNotExist()
        compose.onNodeWithText("Divergências", substring = true).assertDoesNotExist()
    }

    @Test
    fun escolhaEResultadoSobrevivemARecriacao() {
        val restauracao = StateRestorationTester(compose)
        restauracao.setContent {
            ContraprovaTema(ModoTema.CLARO) {
                TelaLaboratorio(onVoltar = {}, carregarCaso = carregarCaso)
            }
        }
        esperar("Pergunta genérica ou específica")
        escolher("Concessão sem contrapartida")
        escolherCandidata("Piora na nota")
        executar()
        esperar("Divergências (5)")

        restauracao.emulateSavedInstanceStateRestore()

        esperar("Divergências (5)")
        compose.onNodeWithContentDescription("Versão candidata: Piora na nota").performScrollTo().assertIsSelected()
        compose.onNodeWithText("Concessão sem contrapartida").performScrollTo().assertIsOff()
        compose.onNodeWithText("Não pode substituir a referência").performScrollTo().assertIsDisplayed()
    }

    @Test
    fun versoesIguaisDesabilitamComparar() {
        montar()
        compose.onNodeWithContentDescription("Versão de referência: Sem mudança").performScrollTo().performClick()

        compose.onNodeWithText("Comparar 6 pares").assertIsNotEnabled()
        compose.onNodeWithText("Escolha versões diferentes.").assertIsDisplayed()

        escolherCandidata("Aprovada")

        compose.onNodeWithText("Comparar 6 pares").assertIsEnabled()
        compose.onNodeWithText("Escolha versões diferentes.").assertDoesNotExist()
    }

    @Test
    fun observacaoOcultaIaNosParesSemObservacaoETravaAposRevelar() {
        val restauracao = StateRestorationTester(compose)
        restauracao.setContent {
            ContraprovaTema(ModoTema.CLARO) {
                TelaLaboratorio(onVoltar = {}, carregarCaso = carregarCaso)
            }
        }
        esperar("Pergunta genérica ou específica")
        val escolhaObservada = compose.onNodeWithContentDescription("Objeção do cliente: Fala 2")
        val escolhaNaoObservada = compose.onNodeWithContentDescription("Pergunta genérica ou específica: Fala 1")
        escolhaObservada.performScrollTo().performClick()
        compose.onNodeWithText("Você e a IA").assertDoesNotExist()

        restauracao.emulateSavedInstanceStateRestore()

        esperar("Pergunta genérica ou específica")
        escolhaObservada.performScrollTo().assertIsSelected()
        executar()
        esperar("Você e a IA")

        compose.onNodeWithText("Concordância em 1 de 1.").performScrollTo().assertIsDisplayed()
        compose.onNodeWithText("Você: Fala 2 · IA: Fala 2 · Concordam").performScrollTo().assertIsDisplayed()
        // Pares sem observação não revelam qual fala a IA escolheu.
        compose.onNodeWithText("Você: Sem observação · IA: Fala", substring = true).assertDoesNotExist()
        compose.onAllNodesWithText("Você: Sem observação · IA: Oculta · Sem observação")[0].performScrollTo().assertIsDisplayed()
        escolhaObservada.performScrollTo().assertIsSelected().assertIsNotEnabled()

        compose.onNodeWithContentDescription("Versão de referência: Sem mudança").performScrollTo().performClick()

        compose.onNodeWithText("Você e a IA").assertDoesNotExist()
        // O par já revelado continua travado mesmo após trocar a versão; o não revelado continua livre.
        escolhaObservada.performScrollTo().assertIsSelected().assertIsNotEnabled()
        escolhaNaoObservada.performScrollTo().assertIsEnabled()

        restauracao.emulateSavedInstanceStateRestore()
        esperar("Pergunta genérica ou específica")
        escolhaObservada.performScrollTo().assertIsSelected().assertIsNotEnabled()
    }

    @Test
    fun falhaAoCarregarMostraErroSemVazarAExcecaoETentarDeNovoFunciona() {
        var tentativas = 0
        val carregar: suspend () -> Caso = {
            tentativas++
            if (tentativas == 1) throw IllegalStateException("caminho interno do asset")
            carregarCaso()
        }
        compose.setContent {
            ContraprovaTema(ModoTema.CLARO) {
                TelaLaboratorio(onVoltar = {}, carregarCaso = carregar)
            }
        }

        esperar("Não foi possível carregar o caso do laboratório.")
        compose.onNodeWithText("caminho interno do asset").assertDoesNotExist()

        compose.onNodeWithText("Tentar de novo").performScrollTo().performClick()
        esperar("Pergunta genérica ou específica")
        assertEquals(2, tentativas)
    }
}
