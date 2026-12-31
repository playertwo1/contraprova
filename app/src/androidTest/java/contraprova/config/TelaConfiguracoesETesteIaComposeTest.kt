package contraprova.config

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertIsNotSelected
import androidx.compose.ui.test.assertIsOff
import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isHeading
import androidx.compose.ui.test.isSelectable
import androidx.compose.ui.test.junit4.StateRestorationTester
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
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
import contraprova.ia.ErroIa
import contraprova.ia.Papel
import contraprova.ia.ProvedorIa
import contraprova.ia.TipoErroIa
import contraprova.registro.ConteudoRegistroUso
import contraprova.ui.ContraprovaTema
import contraprova.ui.LocalAbrirConta
import kotlinx.coroutines.CompletableDeferred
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

        val voltar = compose.onNodeWithContentDescription("Voltar").assertIsDisplayed()
        val limitesVoltar = voltar.getUnclippedBoundsInRoot()
        assertTrue(
            "Botão voltar deve manter alvo de toque mínimo de 48dp",
            (limitesVoltar.bottom - limitesVoltar.top) >= 48.dp,
        )
        compose.onNode(isHeading() and hasText("Testar a IA")).assertIsDisplayed()
        compose.onNode(hasClickAction() and hasText("Testar a IA")).assertIsDisplayed()
        compose.onNodeWithText("Ajustes").assertDoesNotExist()
    }

    @Test
    fun respostaForaDoFormatoNaoContaComoSucesso() {
        val provedor =
            object : ProvedorIa {
                override suspend fun gerarJson(
                    papel: Papel,
                    prompt: String,
                    schema: String,
                    timeoutSegundos: Long,
                ): String = """{"setor":"Comércio"}"""
            }
        compose.setContent {
            ContraprovaTema(ModoTema.CLARO) { TelaTesteIa(provedor, RepoConfigFalso(), onVoltar = {}) }
        }

        compose.onNode(hasClickAction() and hasText("Testar a IA")).performClick()

        compose.onNodeWithText("A IA respondeu, mas fora do formato pedido.", substring = true).assertIsDisplayed()
        compose.onNodeWithText("Está respondendo.").assertDoesNotExist()
        compose.onNode(SemanticsMatcher.expectValue(SemanticsProperties.PaneTitle, "Não foi possível concluir")).assertExists()
    }

    @Test
    fun anotacaoSoSomeDoCampoDepoisDeGuardada() {
        var guardar: (() -> Unit)? = null
        compose.setContent {
            ContraprovaTema(ModoTema.CLARO) {
                ConteudoRegistroUso(
                    aoAnotar = { _, aoGuardar -> guardar = aoGuardar },
                    aoEnviar = {},
                    aoApagar = {},
                    enviando = false,
                    aviso = null,
                )
            }
        }
        compose.onNode(hasSetTextAction()).performTextInput("o botão ficou escondido")
        compose.onNodeWithText("Guardar anotação").performScrollTo().performClick()

        compose.onNodeWithText("o botão ficou escondido").assertExists()
        compose.runOnIdle { guardar!!() }
        compose.onNodeWithText("o botão ficou escondido").assertDoesNotExist()
    }

    @Test
    fun conteinerPrincipalOcultaBarraInferiorEmAjustes() {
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
        compose.onNode(hasText("Ajustes") and !isHeading()).assertDoesNotExist()
        compose.onNodeWithText("Início").assertDoesNotExist()
        compose.onNodeWithText("Casos").assertDoesNotExist()
        compose.onNodeWithText("Clientes").assertDoesNotExist()
        compose.onNodeWithText("Progresso").assertDoesNotExist()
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

        val grupoTema = SemanticsMatcher.keyIsDefined(SemanticsProperties.SelectableGroup)
        compose.onNodeWithText("✓ Sistema").assertDoesNotExist()

        val noSistema =
            compose
                .onNode(hasText("Do sistema") and isSelectable() and hasAnyAncestor(grupoTema))
                .assertIsDisplayed()
                .assertIsSelected()
        val noClaro =
            compose
                .onNode(hasText("Claro") and isSelectable() and hasAnyAncestor(grupoTema))
                .assertIsDisplayed()
                .assertIsNotSelected()
        val noEscuro =
            compose
                .onNode(hasText("Escuro") and isSelectable() and hasAnyAncestor(grupoTema))
                .assertIsDisplayed()
                .assertIsNotSelected()

        val sistema = noSistema.getUnclippedBoundsInRoot()
        val claro = noClaro.getUnclippedBoundsInRoot()
        val escuro = noEscuro.getUnclippedBoundsInRoot()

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

        compose.onNodeWithText("Backup").performScrollTo().performClick()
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

            compose.onNodeWithText("Guardar o ritmo das falas").performScrollTo().assertIsDisplayed()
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

            compose.onNodeWithText("Guardar o ritmo das falas").performScrollTo().assertIsOff()
            compose.onNodeWithText("Guardar o ritmo das falas").performClick()

            compose.onNodeWithText("Guardar o ritmo das falas").assertIsOn()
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
            compose.onNodeWithText("Guardar o ritmo das falas").assertDoesNotExist()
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
        compose.onNodeWithText("Tema").performScrollTo().assertIsDisplayed()
        assertEquals(2, tentativas)
    }

    @Test
    fun ajustesAbreOLaboratorioDeIaNaSecaoDiagnosticoQuandoExibirLaboratorioAtivo() {
        var abriu = 0
        compose.setContent {
            ContraprovaTema(ModoTema.CLARO) {
                TelaConfiguracoesInterna(
                    repo = RepoConfigFalso(),
                    onVoltar = {},
                    abrirLaboratorio = { abriu++ },
                    exibirLaboratorio = true,
                )
            }
        }

        val botaoBackup =
            compose
                .onNode(
                    hasText("Backup") and
                        SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.Button),
                ).performScrollTo()
                .assertIsDisplayed()

        val botaoLaboratorio =
            compose
                .onNode(
                    hasText("Laboratório") and
                        SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.Button),
                ).performScrollTo()
                .assertIsDisplayed()
        val limitesBackup = botaoBackup.getUnclippedBoundsInRoot()
        val limitesLaboratorio = botaoLaboratorio.getUnclippedBoundsInRoot()
        assertTrue(
            "Laboratório deve aparecer abaixo de Backup",
            limitesLaboratorio.top > limitesBackup.top,
        )
        assertTrue(
            "Linha Laboratório deve ter altura mínima de 48dp",
            (limitesLaboratorio.bottom - limitesLaboratorio.top) >= 48.dp,
        )
        botaoLaboratorio.performClick()
        assertEquals(1, abriu)
    }

    @Test
    fun ajustesAgrupaContaETestarIaEOcultaLaboratorioQuandoExibirLaboratorioDesativado() {
        var abriuConta = 0
        var testouIa = 0
        compose.setContent {
            ContraprovaTema(ModoTema.CLARO) {
                TelaConfiguracoesInterna(
                    repo = RepoConfigFalso(),
                    onVoltar = {},
                    abrirConta = { abriuConta++ },
                    testarIa = { testouIa++ },
                    exibirLaboratorio = false,
                )
            }
        }

        val botaoConta =
            compose
                .onNode(
                    hasText("Conta de IA") and
                        SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.Button),
                ).assertIsDisplayed()
        val limitesConta = botaoConta.getUnclippedBoundsInRoot()
        assertTrue(
            "Linha Conta de IA deve ter altura mínima de 48dp",
            (limitesConta.bottom - limitesConta.top) >= 48.dp,
        )
        botaoConta.performClick()

        val botaoTestarIa =
            compose
                .onNode(
                    hasText("Testar a IA") and
                        SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.Button),
                ).assertIsDisplayed()
        val limitesTestarIa = botaoTestarIa.getUnclippedBoundsInRoot()
        assertTrue(
            "Linha Testar a IA deve ter altura mínima de 48dp",
            (limitesTestarIa.bottom - limitesTestarIa.top) >= 48.dp,
        )
        botaoTestarIa.performClick()

        assertEquals(1, abriuConta)
        assertEquals(1, testouIa)
        compose.onNodeWithText("Laboratório").assertDoesNotExist()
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

        compose.onNodeWithText("Modelos por papel").performClick()
        compose.onNodeWithText("Quem inventa os casos").performScrollTo().performClick()

        compose.onNode(isSelectable() and hasText("gpt-6.3-astra")).performScrollTo().assertIsDisplayed()
        compose.onNode(isSelectable() and hasText("Baixo")).performScrollTo().assertIsDisplayed()
        compose.onNode(isSelectable() and hasText("Médio")).performScrollTo().assertIsDisplayed()
        compose.onNode(isSelectable() and hasText("Alto")).performScrollTo().assertIsDisplayed()
        compose.onNode(isSelectable() and hasText("Muito alto")).performScrollTo().assertIsDisplayed()

        compose.onNode(isSelectable() and hasText("Google AI Studio (Gemini)")).performScrollTo().performClick()
        compose.onNode(isSelectable() and hasText("gemini-3.8-flash")).performScrollTo().assertIsDisplayed()
        compose.onNodeWithText("Muito alto").assertDoesNotExist()

        compose.onNode(isSelectable() and hasText("Alto")).performScrollTo().performClick()
        compose.onNodeWithText("Salvar").performClick()
        compose.waitForIdle()

        val salvo = runBlocking { repo.carregar() }
        assertEquals(TipoProvedorIa.GEMINI, salvo.provedores[Papel.GERADOR])
        assertEquals("gemini-3.8-flash", salvo.modelos[Papel.GERADOR])
        assertEquals(EsforcoRaciocinio.ALTO, salvo.esforcos[Papel.GERADOR])
        compose.onNodeWithText("Google AI Studio (Gemini)").performScrollTo().assertIsDisplayed()
        compose.onNodeWithText("gemini-3.8-flash").performScrollTo().assertIsDisplayed()
        compose.onNodeWithText("Esforço alto").performScrollTo().assertIsDisplayed()
    }

    @Test
    fun linhasDeModelosExpoemRoleButtonAlturaMinimaEDicaVisual() {
        compose.setContent {
            ContraprovaTema(ModoTema.CLARO) {
                TelaConfiguracoesInterna(
                    repo = RepoConfigFalso(),
                    onVoltar = {},
                )
            }
        }

        compose.onNodeWithText("Modelos por papel").performClick()
        val botaoModelo =
            compose
                .onNode(
                    hasText("Quem inventa os casos") and
                        SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.Button),
                ).performScrollTo()
                .assertIsDisplayed()

        val limites = botaoModelo.getUnclippedBoundsInRoot()
        assertTrue(
            "Linha de modelo deve ter altura mínima de 48dp",
            (limites.bottom - limites.top) >= 48.dp,
        )
    }

    @Test
    fun dialogoModeloExpoeSelectableGroupEAlvosMinimosDe48dp() {
        compose.setContent {
            ContraprovaTema(ModoTema.CLARO) {
                TelaConfiguracoesInterna(
                    repo = RepoConfigFalso(),
                    onVoltar = {},
                )
            }
        }

        compose.onNodeWithText("Modelos por papel").performClick()
        compose.onNodeWithText("Quem inventa os casos").performScrollTo().performClick()

        val grupo = SemanticsMatcher.keyIsDefined(SemanticsProperties.SelectableGroup)
        val radioRole = SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.RadioButton)

        listOf("OpenAI", "Google AI Studio (Gemini)", "Outro ID", "Alto").forEach { rotulo ->
            val no =
                compose
                    .onNode(hasText(rotulo) and radioRole and hasAnyAncestor(grupo))
                    .performScrollTo()
                    .assertIsDisplayed()
            val limites = no.getUnclippedBoundsInRoot()
            assertTrue(
                "Opção '$rotulo' deve ter altura mínima de 48dp",
                (limites.bottom - limites.top) >= 48.dp,
            )
        }
    }

    @Test
    fun dialogoExportarExpoeSelectableGroupEAlvosMinimosDe48dp() {
        compose.setContent {
            ContraprovaTema(ModoTema.CLARO) {
                DialogoExportar(
                    ocupado = false,
                    onConfirmar = {},
                    onCancelar = {},
                )
            }
        }

        val grupo = SemanticsMatcher.keyIsDefined(SemanticsProperties.SelectableGroup)
        val radioRole = SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.RadioButton)

        listOf("Sem senha", "Com senha (recomendado)").forEach { rotulo ->
            val no =
                compose
                    .onNode(hasText(rotulo) and radioRole and hasAnyAncestor(grupo))
                    .assertIsDisplayed()
            val limites = no.getUnclippedBoundsInRoot()
            assertTrue(
                "Opção '$rotulo' deve ter altura mínima de 48dp",
                (limites.bottom - limites.top) >= 48.dp,
            )
        }
    }

    @Test
    fun feedbackDeBackupUsaPainelDeErroESucessoComLiveRegionPoliteEDispensar() {
        val vm = ConfiguracoesViewModel()
        compose.setContent {
            ContraprovaTema(ModoTema.CLARO) {
                TelaConfiguracoesInterna(
                    repo = RepoConfigFalso(),
                    onVoltar = {},
                    viewModel = vm,
                )
            }
        }

        compose.onNodeWithText("Backup").performScrollTo().performClick()

        val regiaoPolite =
            SemanticsMatcher.expectValue(SemanticsProperties.LiveRegion, LiveRegionMode.Polite)

        compose.runOnIdle {
            vm.registrarErroBackup("Não foi possível exportar o backup.")
        }
        compose.onNode(regiaoPolite).performScrollTo().assertIsDisplayed()
        compose.onNode(hasContentDescription("Aviso de erro")).performScrollTo().assertIsDisplayed()
        compose.onNodeWithText("Não foi possível exportar o backup.").performScrollTo().assertIsDisplayed()
        compose.onNodeWithText("Dispensar").performScrollTo().performClick()
        compose.onNodeWithText("Não foi possível exportar o backup.").assertDoesNotExist()

        compose.runOnIdle {
            vm.registrarSucessoBackup("Backup exportado com senha.", titulo = "Backup exportado")
        }
        compose.onNode(regiaoPolite).performScrollTo().assertIsDisplayed()
        compose.onNodeWithText("Backup exportado").performScrollTo().assertIsDisplayed()
        compose.onNodeWithText("Backup exportado com senha.").performScrollTo().assertIsDisplayed()
        compose.onNode(hasContentDescription("Aviso de erro")).assertDoesNotExist()
        compose.onNodeWithText("Dispensar").performScrollTo().performClick()
        compose.onNodeWithText("Backup exportado com senha.").assertDoesNotExist()
    }

    @Test
    fun recriacaoETrocaDeTemaPreservamDialogoModeloEEntradaDigitada() {
        val vm = ConfiguracoesViewModel()
        val restauracao = StateRestorationTester(compose)
        var modo by mutableStateOf(ModoTema.CLARO)

        restauracao.setContent {
            ContraprovaTema(modo) {
                TelaConfiguracoesInterna(
                    repo = RepoConfigFalso(),
                    onVoltar = {},
                    viewModel = vm,
                )
            }
        }

        compose.onNodeWithText("Modelos por papel").performClick()
        compose.onNodeWithText("Quem inventa os casos").performScrollTo().performClick()
        compose.onNodeWithText("Outro ID").performScrollTo().performClick()
        compose.onNodeWithText("ID do modelo").performScrollTo().performTextInput("modelo-custom-9")

        compose.runOnIdle { modo = ModoTema.ESCURO }
        compose.onNodeWithText("modelo-custom-9").assertIsDisplayed()

        restauracao.emulateSavedInstanceStateRestore()
        compose.onNodeWithText("modelo-custom-9").assertIsDisplayed()
    }

    @Test
    fun recriacaoPreservaDialogoExportarComSenhaDigitada() {
        val vm = ConfiguracoesViewModel()
        val restauracao = StateRestorationTester(compose)

        restauracao.setContent {
            ContraprovaTema(ModoTema.CLARO) {
                TelaConfiguracoesInterna(
                    repo = RepoConfigFalso(),
                    onVoltar = {},
                    viewModel = vm,
                )
            }
        }

        compose.onNodeWithText("Backup").performScrollTo().performClick()
        compose.onNodeWithText("Exportar backup").performScrollTo().performClick()
        compose.onNodeWithText("Com senha (recomendado)").performClick()
        compose.onNodeWithText("Senha (mín. 8 caracteres)").performTextInput("segredo123")
        compose.onNodeWithText("Repita a senha").performTextInput("segredo123")
        compose.onNodeWithText("Exportar").assertIsEnabled()

        restauracao.emulateSavedInstanceStateRestore()
        compose.onNodeWithText("Com senha (recomendado)").assertIsSelected()
        compose.onNodeWithText("Exportar").assertIsEnabled()
    }

    @Test
    fun recriacaoPreservaDialogoSenhaImportacaoEDialogoPreviaViaViewModel() {
        val vm = ConfiguracoesViewModel()
        val restauracao = StateRestorationTester(compose)
        val plano =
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

        restauracao.setContent {
            ContraprovaTema(ModoTema.CLARO) {
                TelaConfiguracoesInterna(
                    repo = RepoConfigFalso(),
                    onVoltar = {},
                    viewModel = vm,
                )
            }
        }

        compose.runOnIdle { vm.definirTextoCifrado("backup-cifrado-ficticio") }
        compose.onNodeWithText("Backup protegido por senha").assertIsDisplayed()
        compose.onNode(hasSetTextAction()).performTextInput("senha-secreta")
        compose.onNodeWithText("Abrir").assertIsEnabled()

        restauracao.emulateSavedInstanceStateRestore()
        compose.onNodeWithText("Backup protegido por senha").assertIsDisplayed()
        compose.onNodeWithText("Abrir").assertIsEnabled()

        compose.runOnIdle {
            vm.limparTextoCifrado()
            vm.definirPrevia(plano)
        }
        compose.onNodeWithText("Prévia da importação").assertIsDisplayed()

        restauracao.emulateSavedInstanceStateRestore()
        compose.onNodeWithText("Prévia da importação").assertIsDisplayed()
        compose.onNodeWithText("Nenhum conflito.").assertIsDisplayed()
    }

    @Test
    fun lembretesDesligadosRecolhemControlesEMostramResumoSalvo() {
        val repo =
            RepoConfigFalso(
                ConfigApp(
                    lembretesAtivos = false,
                    lembreteHora = 20,
                    lembreteMinuto = 0,
                    lembreteMinimoRevisoes = 3,
                    lembreteMetaSemanal = true,
                ),
            )
        compose.setContent {
            ContraprovaTema(ModoTema.CLARO) {
                TelaConfiguracoesInterna(
                    repo = repo,
                    onVoltar = {},
                    consultarStatusNotificacao = { contraprova.lembretes.StatusNotificacaoSistema.AUTORIZADA },
                )
            }
        }

        compose
            .onNodeWithText("Agendamento salvo: 20:00 · 3 revisões · Meta semanal")
            .performScrollTo()
            .assertIsDisplayed()
        compose.onNodeWithText("Horário preferido").assertDoesNotExist()
        compose.onNodeWithText("Avisar a partir de").assertDoesNotExist()
        compose.onNodeWithText("Lembrete da meta semanal").assertDoesNotExist()
        compose.onNodeWithText("Abrir configurações").assertDoesNotExist()
    }

    @Test
    fun lembretesBloqueadosNoAndroidExibemBannerDeRecuperacaoERecolhemControles() {
        val repo =
            RepoConfigFalso(
                ConfigApp(
                    lembretesAtivos = true,
                    lembreteHora = 19,
                    lembreteMinuto = 30,
                    lembreteMinimoRevisoes = 1,
                    lembreteMetaSemanal = false,
                ),
            )
        var statusAberto: contraprova.lembretes.StatusNotificacaoSistema? = null

        compose.setContent {
            ContraprovaTema(ModoTema.CLARO) {
                TelaConfiguracoesInterna(
                    repo = repo,
                    onVoltar = {},
                    consultarStatusNotificacao = { contraprova.lembretes.StatusNotificacaoSistema.BLOQUEADA_APP },
                    aoAbrirConfiguracoesNotificacao = { _, status -> statusAberto = status },
                )
            }
        }

        compose.onNodeWithText("Notificações bloqueadas no Android").performScrollTo().assertIsDisplayed()
        val botao = compose.onNodeWithText("Abrir configurações").performScrollTo().assertIsDisplayed()
        val limites = botao.getUnclippedBoundsInRoot()
        assertTrue(
            "Botão 'Abrir configurações' deve ter altura mínima de 48dp",
            (limites.bottom - limites.top) >= 48.dp,
        )
        botao.performClick()
        assertEquals(contraprova.lembretes.StatusNotificacaoSistema.BLOQUEADA_APP, statusAberto)

        compose
            .onNodeWithText("Agendamento salvo: 19:30 · 1 revisão")
            .performScrollTo()
            .assertIsDisplayed()
        compose.onNodeWithText("Horário preferido").assertDoesNotExist()
        compose.onNodeWithText("Avisar a partir de").assertDoesNotExist()
        compose.onNodeWithText("Lembrete da meta semanal").assertDoesNotExist()
    }

    @Test
    fun canalDeLembretesSilenciadoExibeBannerEspecifico() {
        val repo =
            RepoConfigFalso(
                ConfigApp(
                    lembretesAtivos = true,
                    lembreteHora = 20,
                    lembreteMinuto = 0,
                    lembreteMinimoRevisoes = 3,
                    lembreteMetaSemanal = true,
                ),
            )

        compose.setContent {
            ContraprovaTema(ModoTema.CLARO) {
                TelaConfiguracoesInterna(
                    repo = repo,
                    onVoltar = {},
                    consultarStatusNotificacao = { contraprova.lembretes.StatusNotificacaoSistema.CANAL_SILENCIADO },
                )
            }
        }

        compose.onNodeWithText("Canal de lembretes silenciado").performScrollTo().assertIsDisplayed()
        compose.onNodeWithText("Abrir configurações").performScrollTo().assertIsDisplayed()
        compose.onNodeWithText("Horário preferido").assertDoesNotExist()
    }

    @Test
    fun lembretesAtivosAutorizadosExpandemControles() {
        val repoAtivo =
            RepoConfigFalso(
                ConfigApp(
                    lembretesAtivos = true,
                    lembreteHora = 20,
                    lembreteMinuto = 0,
                    lembreteMinimoRevisoes = 3,
                    lembreteMetaSemanal = true,
                ),
            )
        compose.setContent {
            ContraprovaTema(ModoTema.CLARO) {
                TelaConfiguracoesInterna(
                    repo = repoAtivo,
                    onVoltar = {},
                    consultarStatusNotificacao = { contraprova.lembretes.StatusNotificacaoSistema.AUTORIZADA },
                )
            }
        }

        compose.onNodeWithText("Horário preferido").performScrollTo().assertIsDisplayed()
        compose.onNodeWithText("Avisar a partir de").performScrollTo().assertIsDisplayed()
        compose.onNodeWithText("Lembrete da meta semanal").performScrollTo().assertIsDisplayed()
        compose.onNodeWithText("Abrir configurações").assertDoesNotExist()
    }

    @Test
    fun telaConfiguracoesMostraAvisoDeCredencialDesconectadaETrocaTodosEmUmToque() {
        val repo = RepoConfigFalso()
        compose.setContent {
            ContraprovaTema(ModoTema.CLARO) {
                TelaConfiguracoesInterna(
                    repo = repo,
                    onVoltar = {},
                    openAiConectada = false,
                    geminiConectada = true,
                )
            }
        }

        compose.onNodeWithText("Modelos por papel").performClick()
        assertEquals(
            Papel.entries.size,
            compose.onAllNodesWithText("Sem credencial conectada").fetchSemanticsNodes().size,
        )

        compose.onNodeWithText("Usar Google AI Studio em todos").performScrollTo().performClick()
        compose.waitForIdle()

        val salva = runBlocking { repo.carregar() }
        Papel.entries.forEach { papel ->
            assertEquals(TipoProvedorIa.GEMINI, salva.provedores[papel])
            assertEquals("gemini-3.8-flash", salva.modelos[papel])
        }
        assertEquals(0, compose.onAllNodesWithText("Sem credencial conectada").fetchSemanticsNodes().size)
    }

    @Test
    fun telaTesteIaMostraModeloUsadoEBotoesDeRecuperacaoQuandoFalhaPorAutenticacao() {
        var abriuConta = 0
        var abriuAjustes = 0
        val provedorComErro =
            object : ProvedorIa {
                override suspend fun gerarJson(
                    papel: Papel,
                    prompt: String,
                    schema: String,
                    timeoutSegundos: Long,
                ): String = throw ErroIa("Configure uma chave de API OpenAI", TipoErroIa.AUTENTICACAO)
            }

        compose.setContent {
            ContraprovaTema(ModoTema.CLARO) {
                CompositionLocalProvider(LocalAbrirConta provides { abriuConta++ }) {
                    TelaTesteIa(
                        provedorIa = provedorComErro,
                        repositorioConfig = RepoConfigFalso(),
                        onVoltar = {},
                        onSecundaria = { abriuAjustes++ },
                    )
                }
            }
        }

        compose.onNode(hasClickAction() and hasText("Testar a IA")).performClick()
        compose.waitForIdle()

        compose
            .onNodeWithText("gpt-6.3-astra")
            .performScrollTo()
            .assertIsDisplayed()
        compose
            .onNodeWithText("OpenAI")
            .performScrollTo()
            .assertIsDisplayed()
        compose
            .onNodeWithText("Médio")
            .performScrollTo()
            .assertIsDisplayed()
        compose
            .onNodeWithText("Abrir Conta")
            .performScrollTo()
            .assertIsDisplayed()
            .performClick()
        compose
            .onNodeWithText("Ajustes")
            .performScrollTo()
            .assertIsDisplayed()
            .performClick()
        assertEquals(1, abriuConta)
        assertEquals(1, abriuAjustes)
    }

    @Test
    fun retomadaAntesDoCarregamentoNaoSincronizaComConfigPadraoESincronizaAoCarregar() {
        val carregamento = CompletableDeferred<ConfigApp>()
        val repo =
            object : RepositorioConfig {
                private var atual = ConfigApp()

                override suspend fun carregar(): ConfigApp {
                    val carregada = carregamento.await()
                    atual = carregada
                    return carregada
                }

                override suspend fun salvar(c: ConfigApp) {
                    atual = c
                }
            }
        val sincronizacoes = mutableListOf<ConfigApp>()

        compose.setContent {
            ContraprovaTema(ModoTema.CLARO) {
                TelaConfiguracoesInterna(
                    repo = repo,
                    onVoltar = {},
                    consultarStatusNotificacao = { contraprova.lembretes.StatusNotificacaoSistema.AUTORIZADA },
                    aoSincronizarLembretes = { _, config -> sincronizacoes += config },
                )
            }
        }

        compose.waitForIdle()
        assertTrue(
            "ON_RESUME não deve sincronizar lembretes antes do carregamento concluir",
            sincronizacoes.isEmpty(),
        )

        val salvaNoBanco =
            ConfigApp(
                lembretesAtivos = true,
                lembreteHora = 21,
                lembreteMinuto = 15,
                lembreteMinimoRevisoes = 3,
                lembreteMetaSemanal = false,
            )
        carregamento.complete(salvaNoBanco)
        compose.waitUntil(5_000) { sincronizacoes.isNotEmpty() }

        assertEquals(listOf(salvaNoBanco), sincronizacoes)
    }

    @Test
    fun retornoDasConfiguracoesAntesDoCarregamentoAtivaLembretesAoCarregar() {
        val restauracao = StateRestorationTester(compose)
        val carregamentoPosRecriacao = CompletableDeferred<ConfigApp>()
        var bloqueandoCarregamento = false
        var statusAtual = contraprova.lembretes.StatusNotificacaoSistema.BLOQUEADA_APP
        val sincronizacoes = mutableListOf<ConfigApp>()
        var salvo =
            ConfigApp(
                lembretesAtivos = false,
                lembreteHora = 20,
                lembreteMinuto = 30,
                lembreteMinimoRevisoes = 3,
                lembreteMetaSemanal = true,
            )
        val repo =
            object : RepositorioConfig {
                override suspend fun carregar(): ConfigApp =
                    if (bloqueandoCarregamento) {
                        carregamentoPosRecriacao.await()
                    } else {
                        salvo
                    }

                override suspend fun salvar(c: ConfigApp) {
                    salvo = c
                }
            }

        var vmAtual by mutableStateOf(ConfiguracoesViewModel())

        restauracao.setContent {
            ContraprovaTema(ModoTema.CLARO) {
                TelaConfiguracoesInterna(
                    repo = repo,
                    onVoltar = {},
                    viewModel = vmAtual,
                    consultarStatusNotificacao = { statusAtual },
                    aoAbrirConfiguracoesNotificacao = { _, _ -> },
                    aoSincronizarLembretes = { _, config -> sincronizacoes += config },
                )
            }
        }

        compose.onNodeWithText("Abrir configurações").performScrollTo().performClick()
        sincronizacoes.clear()
        statusAtual = contraprova.lembretes.StatusNotificacaoSistema.AUTORIZADA
        bloqueandoCarregamento = true
        vmAtual = ConfiguracoesViewModel()

        restauracao.emulateSavedInstanceStateRestore()
        compose.waitForIdle()

        assertTrue(
            "ON_RESUME após recriação não deve sincronizar antes de configCarregada",
            sincronizacoes.isEmpty(),
        )
        assertFalse(salvo.lembretesAtivos)

        carregamentoPosRecriacao.complete(salvo)
        compose.waitUntil(5_000) { sincronizacoes.isNotEmpty() }

        assertTrue(salvo.lembretesAtivos)
        assertEquals(20, salvo.lembreteHora)
        assertEquals(30, salvo.lembreteMinuto)
        assertEquals(3, salvo.lembreteMinimoRevisoes)
        assertEquals(true, salvo.lembreteMetaSemanal)
        assertEquals(true, sincronizacoes.last().lembretesAtivos)
    }

    @Test
    fun ativarLembretesESalvarVelocidadeLeituraPreservaPreferenciasDeLembrete() {
        val repo =
            RepoConfigFalso(
                ConfigApp(
                    lembretesAtivos = false,
                    lembreteHora = 21,
                    lembreteMinuto = 30,
                    lembreteMinimoRevisoes = 3,
                    lembreteMetaSemanal = false,
                ),
            )
        val sincronizacoes = mutableListOf<ConfigApp>()

        compose.setContent {
            ContraprovaTema(ModoTema.CLARO) {
                TelaConfiguracoesInterna(
                    repo = repo,
                    onVoltar = {},
                    consultarStatusNotificacao = { contraprova.lembretes.StatusNotificacaoSistema.AUTORIZADA },
                    aoSincronizarLembretes = { _, config -> sincronizacoes += config },
                )
            }
        }

        compose.onNodeWithText("Lembrete diário").performScrollTo().performClick()
        compose.waitUntil(5_000) { runBlocking { repo.carregar().lembretesAtivos } }

        runBlocking {
            repo.atualizar { it.copy(velocidadeLeitura = 1.5f) }
        }

        val finalConfig = runBlocking { repo.carregar() }
        assertTrue(finalConfig.lembretesAtivos)
        assertEquals(21, finalConfig.lembreteHora)
        assertEquals(30, finalConfig.lembreteMinuto)
        assertEquals(3, finalConfig.lembreteMinimoRevisoes)
        assertEquals(false, finalConfig.lembreteMetaSemanal)
        assertEquals(1.5f, finalConfig.velocidadeLeitura, 0.0001f)
    }
}
