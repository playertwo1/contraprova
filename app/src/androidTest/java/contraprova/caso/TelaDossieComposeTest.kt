package contraprova.caso

import androidx.activity.OnBackPressedDispatcher
import androidx.activity.compose.LocalOnBackPressedDispatcherOwner
import androidx.compose.runtime.mutableStateSetOf
import androidx.compose.runtime.remember
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.StateRestorationTester
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import contraprova.dados.ModoTema
import contraprova.ui.ContraprovaTema
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

class TelaDossieComposeTest {
    @get:Rule val compose = createComposeRule()

    @Test fun dossieAbreDemonstrativoComEstadoPreservadoEVoltarFechaPrimeiro() {
        val restauracao = StateRestorationTester(compose)
        var voltou = 0
        var despachante: OnBackPressedDispatcher? = null

        restauracao.setContent {
            despachante = LocalOnBackPressedDispatcherOwner.current?.onBackPressedDispatcher
            ContraprovaTema(ModoTema.CLARO) {
                TelaDossie(
                    casoInicial = casoExemplo(),
                    arquivo = ArquivoVazio,
                    onVoltar = { voltou++ },
                    onComecarAnalise = {},
                    textoAcaoAnalise = "Continuar análise",
                    onConversar = {},
                )
            }
        }

        compose.onNodeWithText("Caixa gerado no ano").assertIsDisplayed()
        compose.onNodeWithText("Parcelas com o pedido").assertIsDisplayed()
        compose.onNodeWithText("Conversar").assertIsDisplayed()
        compose.onNodeWithText("Continuar análise").assertIsDisplayed()

        compose.onNodeWithText("Balanço e prazos").performScrollTo().performClick()
        compose.onNodeWithText("Quanto tempo o dinheiro fica preso").assertIsDisplayed()

        restauracao.emulateSavedInstanceStateRestore()
        compose.waitForIdle()
        compose.onNodeWithText("Quanto tempo o dinheiro fica preso").assertIsDisplayed()

        compose.runOnIdle { despachante?.onBackPressed() }
        compose.waitUntil(5_000) {
            compose.onAllNodesWithText("Resultado de 12 meses").fetchSemanticsNodes().isNotEmpty()
        }
        assertEquals(0, voltou)

        compose.runOnIdle { despachante?.onBackPressed() }
        assertEquals(1, voltou)
    }

    @Test fun marcacaoDeNumeroAlternaAoTocarQuandoFornecida() {
        val marcados = mutableListOf<String>()
        compose.setContent {
            val estado = remember { mutableStateSetOf<String>() }
            val marcacao =
                remember {
                    object : MarcacaoNumeros {
                        override fun marcado(id: String): Boolean = id in estado

                        override fun alternar(id: String) {
                            if (!estado.add(id)) estado.remove(id)
                            marcados.clear()
                            marcados.addAll(estado)
                        }
                    }
                }
            ContraprovaTema(ModoTema.CLARO) {
                TelaDossie(
                    casoInicial = casoExemplo(),
                    arquivo = ArquivoVazio,
                    onVoltar = {},
                    marcacao = marcacao,
                )
            }
        }

        compose.onNodeWithText("Balanço e prazos").performScrollTo().performClick()
        compose.onNodeWithContentDescription("Marcar 45 dias, estoque parado").performClick()
        assertTrue("balanco.prazoMedioEstoqueDias" in marcados)
    }

    private fun casoExemplo() =
        Caso(
            id = "c-dos-1",
            empresa = Empresa("Caixa Certa Embalagens", "Caixa Certa Ltda.", "embalagens", "Ituverava/SP", 2011, 22, "História."),
            nivel = Nivel.INTERMEDIARIO,
            incomum = false,
            pedido = Pedido("Capital de giro", 200_000, 24, "Compra de papel", 3),
            dre = Dre("2025", 4_100_000, 567_200, 3_532_800, 2_200_000, 838_208, 494_592, 60_000, -57_408, 377_184),
            balanco = Balanco("31/12/2025", 920_000, 680_000, 1_600_000, 480_000, 420_000, 700_000, 1_600_000, 38, 52, 45),
            fluxo = FluxoCaixa("2025", 420_774, 156_000, 259_737),
            dividas = listOf(Divida("Banco Alfa", 320_000, 8_500, "12/2027")),
            garantias = listOf(Garantia("Recebíveis", "Duplicatas", 250_000)),
            documentosFaltantes = listOf("Duplicatas por vencimento"),
            fatosOcultos = listOf(FatoOculto("f1", "Fato", "Gatilho", "Impacto")),
            criadoEm = 1L,
        )

    private object ArquivoVazio : ArquivoCasos {
        override suspend fun salvar(caso: Caso) = Unit

        override suspend fun buscar(id: String): Caso? = null

        override suspend fun listar(): List<Caso> = emptyList()

        override suspend fun marcarFraco(
            id: String,
            motivo: String,
            agora: Long,
        ) = Unit
    }
}
