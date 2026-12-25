package contraprova.config

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertIsOff
import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isHeading
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.test.platform.app.InstrumentationRegistry
import contraprova.ConteinerPrincipalApp
import contraprova.Rota
import contraprova.conversa.consentimentoDitadoRegistrado
import contraprova.conversa.definirRitmoAutorizado
import contraprova.conversa.registrarConsentimentoDitado
import contraprova.conversa.retirarConsentimentoDitado
import contraprova.conversa.ritmoAutorizado
import contraprova.dados.ConfigApp
import contraprova.dados.DadosBackup
import contraprova.dados.EsforcoRaciocinio
import contraprova.dados.ModoTema
import contraprova.dados.PlanoImportacao
import contraprova.dados.RepositorioConfig
import contraprova.dados.TipoProvedorIa
import contraprova.diagnostico.TelaTesteIa
import contraprova.ia.Papel
import contraprova.ia.ProvedorIa
import contraprova.ui.ContraprovaTema
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

class TelaConfiguracoesETesteIaComposeTest {
    @get:Rule val compose = createComposeRule()
    private val contexto = InstrumentationRegistry.getInstrumentation().targetContext

    private class RepoConfigFalso(
        inicial: ConfigApp = ConfigApp(),
    ) : RepositorioConfig {
        private var atual = inicial

        override suspend fun carregar(): ConfigApp = atual

        override suspend fun salvar(c: ConfigApp) {
            atual = c
        }
    }

    private class ProvedorIaFalso : ProvedorIa {
        override suspend fun gerarJson(
            papel: Papel,
            prompt: String,
            schema: String,
            timeoutSegundos: Long,
        ): String = """{"empresa":"Aurora","setor":"Comércio"}"""
    }

    @Test
    fun telaTesteIaExpoeTituloComoCabecalhoSemantica() {
        compose.setContent {
            ContraprovaTema(ModoTema.CLARO) {
                ConteinerPrincipalApp(rotaAtual = Rota.TESTE_IA, aoSelecionarRota = {}) {
                    TelaTesteIa(
                        provedorIa = ProvedorIaFalso(),
                        repositorioConfig = RepoConfigFalso(),
                        onVoltar = {},
                    )
                }
            }
        }

        compose.onNodeWithText("Voltar").assertIsDisplayed()
        val limitesVoltar = compose.onNodeWithText("Voltar").getUnclippedBoundsInRoot()
        assertTrue(
            "BotaoVoltarPadrao deve manter alvo de toque mínimo de 48dp",
            (limitesVoltar.bottom - limitesVoltar.top) >= 48.dp,
        )
        compose.onNode(isHeading()).assertIsDisplayed()
        compose.onNodeWithText("Teste de IA").assertIsDisplayed()
        compose.onNodeWithText("Ajustes").assertDoesNotExist()
    }

    @Test
    fun conteinerPrincipalExibeBarraInferiorEmAjustes() {
        compose.setContent {
            ContraprovaTema(ModoTema.CLARO) {
                ConteinerPrincipalApp(rotaAtual = Rota.AJUSTES, aoSelecionarRota = {}) {
                    TelaConfiguracoesInterna(
                        repo = RepoConfigFalso(),
                        onVoltar = {},
                    )
                }
            }
        }

        compose.onNode(hasText("Ajustes") and isHeading()).assertIsDisplayed()
        compose.onNode(hasText("Ajustes") and !isHeading()).assertIsDisplayed()
        compose.onNodeWithText("Voltar", substring = true).assertDoesNotExist()
        compose.onNodeWithText("Início").assertIsDisplayed()
        compose.onNodeWithText("Casos").assertIsDisplayed()
        compose.onNodeWithText("Progresso").assertIsDisplayed()
    }

    @Test
    fun telaConfiguracoesQuebraOpcoesDeTemaEmMultiplasLinhasComFonte200Porcento() {
        compose.setContent {
            val baseDensity = LocalDensity.current
            CompositionLocalProvider(
                LocalDensity provides Density(density = baseDensity.density, fontScale = 2f),
            ) {
                ContraprovaTema(ModoTema.CLARO) {
                    Box(Modifier.width(240.dp)) {
                        TelaConfiguracoesInterna(
                            repo = RepoConfigFalso(),
                            onVoltar = {},
                        )
                    }
                }
            }
        }

        val sistema =
            compose
                .onNodeWithText(
                    "✓ Sistema",
                ).assertIsDisplayed()
                .getUnclippedBoundsInRoot()
        val claro = compose.onNodeWithText("Claro").assertIsDisplayed().getUnclippedBoundsInRoot()
        val escuro = compose.onNodeWithText("Escuro").assertIsDisplayed().getUnclippedBoundsInRoot()

        assertTrue(
            "Com fonte 200% e largura estreita, as opções de tema devem quebrar de linha no FlowRow",
            escuro.top > sistema.top || claro.top > sistema.top,
        )
    }

    @Test
    fun telaConfiguracoesDesabilitaAcoesDeBackupEMostraProgressoEnquantoOcupado() {
        val controle = ControleBackupEmAndamento()

        compose.setContent {
            ContraprovaTema(ModoTema.CLARO) {
                TelaConfiguracoesInterna(
                    repo = RepoConfigFalso(),
                    onVoltar = {},
                    controleBackup = controle,
                )
            }
        }

        compose.onNodeWithText("Exportar backup").assertIsEnabled()
        compose.onNodeWithText("Importar backup").assertIsEnabled()

        compose.runOnIdle { controle.iniciar("Exportando backup…") }

        compose.onNodeWithText("Exportar backup").assertIsNotEnabled()
        compose.onNodeWithText("Importar backup").assertIsNotEnabled()
        compose.onNodeWithText("Exportando backup…").assertIsDisplayed()

        compose.runOnIdle { controle.finalizar() }

        compose.onNodeWithText("Exportar backup").assertIsEnabled()
        compose.onNodeWithText("Importar backup").assertIsEnabled()
        compose.onNodeWithText("Exportando backup…").assertDoesNotExist()
    }

    @Test
    fun telaConfiguracoesRetiraAutorizacaoDoDitadoEMostraConfirmacao() {
        retirarConsentimentoDitado(contexto)
        registrarConsentimentoDitado(contexto)
        try {
            compose.setContent {
                ContraprovaTema(ModoTema.CLARO) {
                    TelaConfiguracoesInterna(
                        repo = RepoConfigFalso(),
                        onVoltar = {},
                    )
                }
            }

            compose.onNodeWithText("Ditado por voz").performScrollTo().assertIsDisplayed()
            compose.onNodeWithText("Retirar autorização").performScrollTo().performClick()

            compose.onNodeWithText("Autorização retirada.").performScrollTo().assertIsDisplayed()
            assertFalse(consentimentoDitadoRegistrado(contexto))
        } finally {
            retirarConsentimentoDitado(contexto)
        }
    }

    @Test
    fun telaConfiguracoesGuardaORitmoDoDitadoSoQuandoOInterruptorLiga() {
        retirarConsentimentoDitado(contexto)
        registrarConsentimentoDitado(contexto)
        definirRitmoAutorizado(contexto, false)
        try {
            compose.setContent {
                ContraprovaTema(ModoTema.CLARO) {
                    TelaConfiguracoesInterna(
                        repo = RepoConfigFalso(),
                        onVoltar = {},
                    )
                }
            }

            compose.onNodeWithText("Guardar o ritmo das falas ditadas").performScrollTo().assertIsOff()
            compose.onNodeWithText("Guardar o ritmo das falas ditadas").performClick()

            compose.onNodeWithText("Guardar o ritmo das falas ditadas").assertIsOn()
            assertTrue(ritmoAutorizado(contexto))
        } finally {
            retirarConsentimentoDitado(contexto)
            definirRitmoAutorizado(contexto, false)
        }
    }

    @Test
    fun telaConfiguracoesOcultaDitadoSemAutorizacaoRegistrada() {
        retirarConsentimentoDitado(contexto)
        try {
            compose.setContent {
                ContraprovaTema(ModoTema.CLARO) {
                    TelaConfiguracoesInterna(
                        repo = RepoConfigFalso(),
                        onVoltar = {},
                    )
                }
            }

            compose.onNodeWithText("Modelos por papel").performScrollTo().assertIsDisplayed()
            compose.onNodeWithText("Ditado por voz").assertDoesNotExist()
        } finally {
            retirarConsentimentoDitado(contexto)
        }
    }

    @Test
    fun dialogosDeBackupDesabilitamConfirmacaoEnquantoOcupado() {
        var confirmacoesSenha = 0
        compose.setContent {
            ContraprovaTema(ModoTema.CLARO) {
                DialogoSenhaImportacao(
                    erro = null,
                    ocupado = true,
                    statusOcupado = "Abrindo backup…",
                    onConfirmar = { confirmacoesSenha++ },
                    onCancelar = {},
                )
            }
        }

        compose.onNodeWithText("Abrindo backup…").assertIsDisplayed()
        compose.onNodeWithText("Abrir").assertIsNotEnabled()
        compose.onNodeWithText("Cancelar").assertIsNotEnabled()
        compose.onNodeWithText("Abrir").performClick()
        assertEquals(0, confirmacoesSenha)
    }

    @Test
    fun dialogoPreviaDesabilitaImportarEnquantoOcupado() {
        var confirmacoesPrevia = 0
        val planoVazio =
            PlanoImportacao(
                pacote =
                    DadosBackup(
                        casos = emptyList(),
                        analises = emptyList(),
                        conversas = emptyList(),
                        mapas = emptyList(),
                        revisoes = emptyList(),
                        diario = emptyList(),
                        ciclos = emptyList(),
                        trechos = emptyList(),
                        configuracao = ConfigApp(),
                    ),
                resumos = emptyList(),
                conflitos = emptyList(),
            )
        compose.setContent {
            ContraprovaTema(ModoTema.CLARO) {
                DialogoPrevia(
                    plano = planoVazio,
                    ocupado = true,
                    onConfirmar = { confirmacoesPrevia++ },
                    onCancelar = {},
                )
            }
        }

        compose.onNodeWithText("Importar").assertIsNotEnabled()
        compose.onNodeWithText("Cancelar").assertIsNotEnabled()
        compose.onNodeWithText("Importar").performClick()
        assertEquals(0, confirmacoesPrevia)
    }

    @Test
    fun dialogoSenhaHabilitaAbrirQuandoLivreESenhaPreenchida() {
        var senhaRecebida: String? = null
        compose.setContent {
            ContraprovaTema(ModoTema.CLARO) {
                DialogoSenhaImportacao(
                    erro = null,
                    ocupado = false,
                    onConfirmar = { senhaRecebida = it },
                    onCancelar = {},
                )
            }
        }

        compose.onNodeWithText("Abrir").assertIsNotEnabled()
        compose.onNode(hasSetTextAction()).performTextInput("segredo123")
        compose.onNodeWithText("Abrir").assertIsEnabled().performClick()
        assertEquals("segredo123", senhaRecebida)
    }

    @Test
    fun dialogoExportarDesabilitaConfirmacaoEnquantoOcupado() {
        var confirmacoes = 0
        compose.setContent {
            ContraprovaTema(ModoTema.CLARO) {
                DialogoExportar(
                    ocupado = true,
                    onConfirmar = { confirmacoes++ },
                    onCancelar = {},
                )
            }
        }

        compose.onNodeWithText("Exportar").assertIsNotEnabled()
        compose.onNodeWithText("Cancelar").assertIsNotEnabled()
        compose.onNodeWithText("Exportar").performClick()
        assertEquals(0, confirmacoes)
    }

    @Test
    fun telaConfiguracoesExibeErroDeCarregamentoERecarregaAoTentarNovamente() {
        var tentativas = 0
        val repo =
            object : RepositorioConfig {
                override suspend fun carregar(): ConfigApp {
                    tentativas++
                    if (tentativas == 1) throw IllegalStateException("disco ocupado")
                    return ConfigApp()
                }

                override suspend fun salvar(c: ConfigApp) = Unit
            }

        compose.setContent {
            ContraprovaTema(ModoTema.CLARO) {
                TelaConfiguracoesInterna(
                    repo = repo,
                    onVoltar = {},
                )
            }
        }

        compose.onNodeWithText("Não foi possível carregar as configurações.").performScrollTo().assertIsDisplayed()
        compose.onNodeWithText("disco ocupado").assertDoesNotExist()
        compose.onNodeWithText("Tentar de novo").performScrollTo().performClick()
        compose.onNodeWithText("Aparência").performScrollTo().assertIsDisplayed()
        assertEquals(2, tentativas)
    }

    @Test
    fun ajustesAbreOLaboratorioDeIaPeloBotaoLogoAposTestarIa() {
        var abriu = 0
        compose.setContent {
            ContraprovaTema(ModoTema.CLARO) {
                TelaConfiguracoesInterna(
                    repo = RepoConfigFalso(),
                    onVoltar = {},
                    abrirLaboratorio = { abriu++ },
                )
            }
        }

        compose.onNodeWithText("Laboratório de IA").performScrollTo().performClick()
        assertEquals(1, abriu)
    }

    @Test
    fun telaConfiguracoesExibeErroLocalQuandoSalvarTemaFalha() {
        val repo =
            object : RepositorioConfig {
                override suspend fun carregar(): ConfigApp = ConfigApp()

                override suspend fun salvar(c: ConfigApp): Unit = throw IllegalStateException("falha ao salvar tema")
            }

        compose.setContent {
            ContraprovaTema(ModoTema.CLARO) {
                TelaConfiguracoesInterna(
                    repo = repo,
                    onVoltar = {},
                )
            }
        }

        compose.onNodeWithText("Escuro").performClick()
        compose.onNodeWithText("Não foi possível salvar as configurações.").assertIsDisplayed()
        compose.onNodeWithText("falha ao salvar tema").assertDoesNotExist()
    }

    @Test
    fun dialogoExportarValidaSenhaInlineAntesDeConfirmar() {
        var confirmacoes = 0
        compose.setContent {
            ContraprovaTema(ModoTema.CLARO) {
                DialogoExportar(
                    ocupado = false,
                    onConfirmar = { confirmacoes++ },
                    onCancelar = {},
                )
            }
        }

        compose.onNodeWithText("Com senha (recomendado)").performClick()
        compose.onNodeWithText("Senha (mín. 8 caracteres)").performTextInput("curta")
        compose.onNodeWithText("Use pelo menos 8 caracteres.").assertIsDisplayed()
        compose.onNodeWithText("Exportar").assertIsNotEnabled()
        assertEquals(0, confirmacoes)
    }

    @Test
    fun modelosPorPapelMostraGptEEsforcosESalvaTrocaParaGemini() {
        val repo = RepoConfigFalso()
        compose.setContent {
            ContraprovaTema(ModoTema.CLARO) {
                TelaConfiguracoesInterna(
                    repo = repo,
                    onVoltar = {},
                )
            }
        }

        compose.onNodeWithText("Modelos por papel").performScrollTo().assertIsDisplayed()
        compose.onNodeWithText("Gerador de casos").performScrollTo().performClick()

        compose.onNodeWithText("gpt-6.3-astra").performScrollTo().assertIsDisplayed()
        compose.onNodeWithText("Baixo").performScrollTo().assertIsDisplayed()
        compose.onNodeWithText("Médio").performScrollTo().assertIsDisplayed()
        compose.onNodeWithText("Alto").performScrollTo().assertIsDisplayed()
        compose.onNodeWithText("Muito alto").performScrollTo().assertIsDisplayed()

        compose.onNodeWithText("Google AI Studio (Gemini)").performScrollTo().performClick()
        compose.onNodeWithText("gemini-3.8-flash").performScrollTo().assertIsDisplayed()
        compose.onNodeWithText("Muito alto").assertDoesNotExist()

        compose.onNodeWithText("Alto").performScrollTo().performClick()
        compose.onNodeWithText("Salvar").performClick()
        compose.waitForIdle()

        val salvo = runBlocking { repo.carregar() }
        assertEquals(TipoProvedorIa.GEMINI, salvo.provedores[Papel.GERADOR])
        assertEquals("gemini-3.8-flash", salvo.modelos[Papel.GERADOR])
        assertEquals(EsforcoRaciocinio.ALTO, salvo.esforcos[Papel.GERADOR])
        compose
            .onNodeWithText(
                "Google AI Studio (Gemini) · gemini-3.8-flash · Esforço: Alto",
            ).performScrollTo()
            .assertIsDisplayed()
    }
}
