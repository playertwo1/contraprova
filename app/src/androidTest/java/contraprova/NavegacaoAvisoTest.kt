package contraprova

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isDialog
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import contraprova.caso.ArquivoCasos
import contraprova.caso.Balanco
import contraprova.caso.Caso
import contraprova.caso.Dre
import contraprova.caso.Empresa
import contraprova.caso.FluxoCaixa
import contraprova.caso.Nivel
import contraprova.caso.Pedido
import contraprova.caso.TelaDossie
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test

class NavegacaoAvisoTest {
    @get:Rule val compose = createComposeRule()

    @Test fun dispensarConversaEIniciarAnaliseUsaSomenteAcaoNova() {
        val iniciadas = mutableListOf<AcaoAvisoPendente>()
        lateinit var definirAcao: (AcaoAvisoPendente?) -> Unit
        compose.setContent {
            var acao by remember {
                mutableStateOf<AcaoAvisoPendente?>(
                    AcaoAvisoPendente(ModoInicioAviso.CONVERSA, "caso-conversa"),
                )
            }
            definirAcao = { acao = it }
            DialogoAvisoCota(
                texto = "Cota fictícia",
                acao = acao,
                aoDispensar = { acao = null },
                aoConfirmar = {
                    iniciadas += it
                    acao = null
                },
            )
        }

        compose.onNodeWithText("Voltar").performClick()
        compose.onNodeWithText("Aviso de cota").assertDoesNotExist()
        assertEquals(emptyList<AcaoAvisoPendente>(), iniciadas)

        compose.runOnIdle {
            definirAcao(AcaoAvisoPendente(ModoInicioAviso.ANALISE, "caso-analise"))
        }
        compose.onNodeWithText("Começar mesmo assim").performClick()
        compose.waitForIdle()

        assertEquals(listOf(AcaoAvisoPendente(ModoInicioAviso.ANALISE, "caso-analise")), iniciadas)
        compose.onNodeWithText("Aviso de cota").assertDoesNotExist()
    }

    @Test fun botoesDoDossieDesabilitamQuandoAcoesBloqueadasERehabilitamAoDesbloquear() {
        var toquesAnalise = 0
        var toquesConversa = 0
        lateinit var definirBloqueio: (Boolean) -> Unit

        compose.setContent {
            var bloqueadas by remember { mutableStateOf(true) }
            definirBloqueio = { bloqueadas = it }
            TelaDossie(
                casoInicial = casoFicticio(),
                arquivo = CasosVazios,
                onVoltar = {},
                onComecarAnalise = { toquesAnalise++ },
                onConversar = { toquesConversa++ },
                acoesBloqueadas = bloqueadas,
            )
        }

        compose.onNodeWithText("Começar análise").assertIsNotEnabled()
        compose.onNodeWithText("Conversar com o cliente").assertIsNotEnabled()
        compose.onNodeWithText("Começar análise").performClick()
        compose.onNodeWithText("Conversar com o cliente").performClick()
        assertEquals(0, toquesAnalise)
        assertEquals(0, toquesConversa)

        compose.runOnIdle { definirBloqueio(false) }
        compose.onNodeWithText("Começar análise").assertIsEnabled()
        compose.onNodeWithText("Conversar com o cliente").assertIsEnabled()
        compose.onNodeWithText("Começar análise").performClick()
        compose.onNodeWithText("Conversar com o cliente").performClick()
        assertEquals(1, toquesAnalise)
        assertEquals(1, toquesConversa)
    }

    @Test fun dispensarDialogoAvisoCotaRehabilitaBotoesDoDossie() {
        var toquesAnalise = 0
        var toquesConversa = 0

        compose.setContent {
            var mostrarAviso by remember { mutableStateOf(false) }
            var acaoAvisoPendente by remember { mutableStateOf<AcaoAvisoPendente?>(null) }

            TelaDossie(
                casoInicial = casoFicticio(),
                arquivo = CasosVazios,
                onVoltar = {},
                onComecarAnalise = {
                    toquesAnalise++
                    mostrarAviso = true
                    acaoAvisoPendente = AcaoAvisoPendente(ModoInicioAviso.ANALISE, "caso-ficticio")
                },
                onConversar = {
                    toquesConversa++
                    mostrarAviso = true
                    acaoAvisoPendente = AcaoAvisoPendente(ModoInicioAviso.CONVERSA, "caso-ficticio")
                },
                acoesBloqueadas = mostrarAviso,
            )

            if (mostrarAviso && acaoAvisoPendente != null) {
                DialogoAvisoCota(
                    texto = "Cota fictícia",
                    acao = acaoAvisoPendente,
                    aoDispensar = {
                        mostrarAviso = false
                        acaoAvisoPendente = null
                    },
                    aoConfirmar = {
                        mostrarAviso = false
                        acaoAvisoPendente = null
                    },
                )
            }
        }

        compose.onNodeWithText("Começar análise").performClick()
        compose.onNodeWithText("Aviso de cota").assertExists()
        compose.onNodeWithText("Começar análise").assertIsNotEnabled()
        compose.onNodeWithText("Conversar com o cliente").assertIsNotEnabled()

        compose.onNode(hasText("Voltar") and hasAnyAncestor(isDialog())).performClick()
        compose.onNodeWithText("Aviso de cota").assertDoesNotExist()
        compose.onNodeWithText("Começar análise").assertIsEnabled()
        compose.onNodeWithText("Conversar com o cliente").assertIsEnabled()

        compose.onNodeWithText("Começar análise").performClick()
        assertEquals(2, toquesAnalise)
        compose.onNode(hasText("Voltar") and hasAnyAncestor(isDialog())).performClick()
        compose.onNodeWithText("Conversar com o cliente").performClick()
        assertEquals(1, toquesConversa)
    }

    @Test fun toquesRapidosNoDossieNaoDisparamCallbacksDuplicados() {
        var toquesAnalise = 0
        var toquesConversa = 0
        lateinit var liberarGuard: () -> Unit

        compose.setContent {
            var iniciandoAcaoDossie by remember { mutableStateOf(false) }
            liberarGuard = { iniciandoAcaoDossie = false }

            TelaDossie(
                casoInicial = casoFicticio(),
                arquivo = CasosVazios,
                onVoltar = {},
                onComecarAnalise = {
                    if (!iniciandoAcaoDossie) {
                        iniciandoAcaoDossie = true
                        toquesAnalise++
                    }
                },
                onConversar = {
                    if (!iniciandoAcaoDossie) {
                        iniciandoAcaoDossie = true
                        toquesConversa++
                    }
                },
                acoesBloqueadas = iniciandoAcaoDossie,
            )
        }

        compose.onNodeWithText("Começar análise").performClick()
        compose.onNodeWithText("Começar análise").performClick()
        compose.onNodeWithText("Conversar com o cliente").performClick()
        assertEquals(1, toquesAnalise)
        assertEquals(0, toquesConversa)
        compose.onNodeWithText("Começar análise").assertIsNotEnabled()
        compose.onNodeWithText("Conversar com o cliente").assertIsNotEnabled()

        compose.runOnIdle { liberarGuard() }
        compose.onNodeWithText("Conversar com o cliente").performClick()
        compose.onNodeWithText("Conversar com o cliente").performClick()
        assertEquals(1, toquesAnalise)
        assertEquals(1, toquesConversa)
    }

    private object CasosVazios : ArquivoCasos {
        override suspend fun salvar(caso: Caso) = Unit

        override suspend fun buscar(id: String): Caso? = null

        override suspend fun listar(): List<Caso> = emptyList()

        override suspend fun marcarFraco(
            id: String,
            motivo: String,
            agora: Long,
        ) = Unit
    }

    private fun casoFicticio() =
        Caso(
            id = "caso-ficticio",
            empresa =
                Empresa(
                    "Armazém Aurora",
                    "Aurora Comércio Ltda.",
                    "Comércio",
                    "SP",
                    2010,
                    5,
                    "Caso totalmente fictício",
                ),
            nivel = Nivel.INICIANTE,
            incomum = false,
            pedido = Pedido("Giro", 1000, 12, "Estoque", 0),
            dre = Dre("2026", 0, 0, 0, 0, 0, 0, 0, 0, 0),
            balanco = Balanco("2026", 0, 0, 0, 0, 0, 0, 0, 0, 0, 0),
            fluxo = FluxoCaixa("2026", 0, 0, 0),
            dividas = emptyList(),
            garantias = emptyList(),
            documentosFaltantes = emptyList(),
            fatosOcultos = emptyList(),
            criadoEm = 1,
        )
}
