package contraprova.caso

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import contraprova.dados.ModoTema
import contraprova.ia.ErroIa
import contraprova.ia.TipoErroIa
import contraprova.ui.ContraprovaTema
import kotlinx.coroutines.CompletableDeferred
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

class TelaNovoCasoComposeTest {
    @get:Rule val compose = createComposeRule()

    @Test fun frasePermiteTrocarOpcoesEmFolhaInferiorECancelaGeracao() {
        val portao = CompletableDeferred<Caso>()
        var cancelado = false
        var nivelRecebido: Nivel? = null
        var parametrosRecebidos: ParametrosGeracaoCaso? = null
        val gerador =
            object : GeradorCaso {
                override suspend fun gerar(nivel: Nivel): Caso = gerar(nivel, ParametrosGeracaoCaso())

                override suspend fun gerar(
                    nivel: Nivel,
                    parametros: ParametrosGeracaoCaso,
                ): Caso {
                    nivelRecebido = nivel
                    parametrosRecebidos = parametros
                    return try {
                        portao.await()
                    } finally {
                        if (!portao.isCompleted) cancelado = true
                    }
                }
            }

        compose.setContent {
            ContraprovaTema(ModoTema.CLARO) {
                TelaNovoCaso(
                    gerador = gerador,
                    arquivo = ArquivoVazio,
                    onCasoGerado = {},
                    onVoltar = {},
                )
            }
        }

        compose.onNodeWithContentDescription("Nível: iniciante, tocar para trocar").performClick()
        compose.onNodeWithText("Intermediário").performClick()
        compose.onNodeWithContentDescription("Nível: intermediário, tocar para trocar").assertIsDisplayed()

        compose.onNodeWithContentDescription("Situação de crédito: qualquer, tocar para trocar").performClick()
        compose.onNodeWithText("Limítrofe").performClick()
        compose.onNodeWithContentDescription("Situação de crédito: limítrofe, tocar para trocar").assertIsDisplayed()

        compose.onNodeWithText("Aceitar setores incomuns").performClick()
        compose.onNodeWithText("Gerar caso").performClick()

        compose.waitUntil(5_000) {
            compose.onAllNodesWithText("Cancelar").fetchSemanticsNodes().isNotEmpty()
        }
        compose.onNodeWithText("Escrevendo a empresa e os números").assertIsDisplayed()
        compose.onNodeWithText("Cancelar").performClick()

        compose.waitUntil(5_000) {
            compose.onAllNodesWithText("Gerar caso").fetchSemanticsNodes().isNotEmpty()
        }
        assertTrue(cancelado)
        assertEquals(Nivel.INTERMEDIARIO, nivelRecebido)
        assertEquals(SituacaoCredito.LIMITROFE, parametrosRecebidos?.situacaoCredito)
        assertEquals(false, parametrosRecebidos?.incluirSetoresIncomuns)
    }

    @Test fun casoGeradoExibeDoisBlocosTocaveisAnalisarEConversar() {
        var analisou = 0
        var conversou = 0
        compose.setContent {
            ContraprovaTema(ModoTema.CLARO) {
                TelaCasoGerado(
                    caso = casoExemplo(),
                    onAnalisar = { analisou++ },
                    onVoltar = {},
                    onConversar = { conversou++ },
                )
            }
        }

        compose.onNodeWithText("Analisar").performClick()
        compose.onNodeWithText("Conversar").performClick()
        assertEquals(1, analisou)
        assertEquals(1, conversou)
    }

    @Test fun casoQueNaoFechouOfereceUmCasoPronto() {
        var abriu = 0
        compose.setContent {
            ContraprovaTema(ModoTema.CLARO) {
                TelaNovoCaso(
                    gerador = geradorQueFalha(TipoErroIa.CASO_INVALIDO),
                    arquivo = ArquivoVazio,
                    onCasoGerado = {},
                    onVoltar = {},
                    onCasosProntos = { abriu++ },
                )
            }
        }

        compose.onNodeWithText("Gerar caso").performClick()
        compose.waitUntil(5_000) {
            compose.onAllNodesWithText("Escolher um caso pronto").fetchSemanticsNodes().isNotEmpty()
        }
        compose.onNodeWithText("Gerar outro").assertExists()
        compose.onNodeWithText("Escolher um caso pronto").performScrollTo().performClick()
        assertEquals(1, abriu)
    }

    @Test fun outrasFalhasNaoOferecemCasoPronto() {
        compose.setContent {
            ContraprovaTema(ModoTema.CLARO) {
                TelaNovoCaso(
                    gerador = geradorQueFalha(TipoErroIa.COTA),
                    arquivo = ArquivoVazio,
                    onCasoGerado = {},
                    onVoltar = {},
                    onCasosProntos = {},
                )
            }
        }

        compose.onNodeWithText("Gerar caso").performClick()
        compose.waitUntil(5_000) {
            compose.onAllNodesWithText("Tentar de novo").fetchSemanticsNodes().isNotEmpty()
        }
        compose.onNodeWithText("Escolher um caso pronto").assertDoesNotExist()
    }

    private fun geradorQueFalha(tipo: TipoErroIa) =
        object : GeradorCaso {
            override suspend fun gerar(nivel: Nivel): Caso = throw ErroIa("Falha simulada", tipo)
        }

    private fun casoExemplo() =
        Caso(
            id = "c-novo-1",
            empresa = Empresa("Caixa Certa Embalagens", "Caixa Certa Ltda.", "embalagens", "Ituverava/SP", 2011, 22, "História."),
            nivel = Nivel.INTERMEDIARIO,
            incomum = false,
            pedido = Pedido("Capital de giro", 200_000, 24, "Compra de papel", 3),
            dre = Dre("2025", 4_100_000, 567_200, 3_532_800, 2_200_000, 838_208, 494_592, 60_000, -57_408, 377_184),
            balanco = Balanco("31/12/2025", 920_000, 680_000, 1_600_000, 480_000, 420_000, 700_000, 1_600_000, 38, 52, 45),
            fluxo = FluxoCaixa("2025", 420_774, 156_000, 259_737),
            dividas = emptyList(),
            garantias = emptyList(),
            documentosFaltantes = emptyList(),
            fatosOcultos = emptyList(),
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
