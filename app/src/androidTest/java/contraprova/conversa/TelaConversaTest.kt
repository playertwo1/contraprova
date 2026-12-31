package contraprova.conversa

import android.content.res.Configuration
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.hasScrollToIndexAction
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.StateRestorationTester
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.toSize
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.LifecycleRegistry
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.test.platform.app.InstrumentationRegistry
import contraprova.caso.*
import contraprova.ia.ErroIa
import contraprova.ia.TipoErroIa
import contraprova.ui.LocalAnimacoes
import kotlinx.coroutines.CompletableDeferred
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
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
        compose.onNodeWithContentDescription("Enviar fala").performClick()
        compose.onNodeWithText("O caixa está estável.").assertIsDisplayed()
        compose.runOnIdle { assertEquals(2, arquivo.sessao?.mensagens?.size) }
    }

    @Test fun noLimiteDeFalasAAvaliacaoSoApareceDepoisDaRespostaPendente() {
        val resposta = CompletableDeferred<TurnoCliente>()
        val arquivo = ArquivoEmMemoria()
        compose.setContent {
            TelaConversa(
                caso(),
                sessao(),
                ClienteSuspenso(
                    limiteFalas = 1,
                    resposta = resposta,
                ),
                arquivo,
                {
                },
                {},
                {},
            )
        }
        compose.onNodeWithText("Sua fala").performTextInput("Como está o caixa?")
        compose.onNodeWithContentDescription("Enviar fala").performClick()

        compose.onNodeWithText("O cliente está respondendo…").assertIsDisplayed()
        compose.onNodeWithText("Ver avaliação").assertDoesNotExist()
        compose.onNodeWithText("Encerrar e avaliar").assertDoesNotExist()
        compose.runOnIdle { assertNull(arquivo.sessao) }

        resposta.complete(TurnoCliente("O caixa está estável.", emptyList(), "neutro"))
        compose.waitUntil(5_000) {
            compose.onAllNodesWithText("Ver avaliação").fetchSemanticsNodes().isNotEmpty()
        }
        compose.onNodeWithText("Ver avaliação").assertIsDisplayed()
        compose.runOnIdle { assertEquals(2, arquivo.sessao?.mensagens?.size) }
    }

    @Test fun cancelarDevolveOTextoEsemGravarNada() {
        val arquivo = ArquivoEmMemoria()
        compose.setContent {
            TelaConversa(
                caso(),
                sessao(),
                ClienteSuspenso(
                    limiteFalas = 12,
                    resposta = CompletableDeferred(),
                ),
                arquivo,
                {
                },
                {},
                {},
            )
        }
        compose.onNodeWithText("Sua fala").performTextInput("Como está o caixa?")
        compose.onNodeWithContentDescription("Enviar fala").performClick()
        compose.onNodeWithText("Cancelar").performClick()

        compose.waitUntil(5_000) {
            compose.onAllNodesWithText("Como está o caixa?").fetchSemanticsNodes().isNotEmpty()
        }
        compose.onNodeWithText("Sua fala").assertIsDisplayed()
        compose.onNodeWithText("Encerrar e avaliar").assertDoesNotExist()
        compose.runOnIdle { assertNull(arquivo.sessao) }
    }

    @Test fun conversaVaziaExibeCartaoDeAberturaSemVazarFatoOculto() {
        val casoComOculto =
            caso(
                fatosOcultos =
                    listOf(
                        FatoOculto("f1", "Segredo ainda não revelado", "gatilho", "alto"),
                    ),
            )
        compose.setContent {
            TelaConversa(casoComOculto, sessao(), ClienteSimulado(), ArquivoEmMemoria(), {}, {}, {})
        }
        compose.onNodeWithText("Abertura da reunião").assertIsDisplayed()
        compose.onNodeWithText("Fictícia").assertIsDisplayed()
        compose.onNodeWithText("caixa").assertIsDisplayed()
        compose.onNodeWithText("Segredo ainda não revelado").assertDoesNotExist()
    }

    @Test fun contextoAbreFolhaComDossieEPersonaEPreservaRascunho() {
        val casoComOculto =
            caso(
                fatosOcultos =
                    listOf(
                        FatoOculto("f1", "Segredo ainda não revelado", "gatilho", "alto"),
                    ),
            )
        compose.setContent {
            TelaConversa(casoComOculto, sessao(), ClienteSimulado(), ArquivoEmMemoria(), {}, {}, {})
        }
        compose.onNodeWithText("Sua fala").performTextInput("Rascunho importante")
        compose.onNodeWithContentDescription("Mais opções").performClick()
        compose.onNodeWithText("Contexto").performClick()

        compose.onNodeWithText("Dossiê").assertIsDisplayed()
        compose.onNodeWithText("Persona").assertIsDisplayed()
        compose.onNodeWithText("Pedido").assertIsDisplayed()
        compose.onNodeWithText("Segredo ainda não revelado").assertDoesNotExist()

        compose.onNodeWithText("Persona").performClick()
        compose.onNodeWithText("40 anos · Sócia").assertIsDisplayed()
        compose.onNodeWithText("promessa").assertDoesNotExist()
    }

    @Test fun fatoReveladoApareceNaFaixaEExibeDescricaoAoTocar() {
        val fato = FatoOculto("f1", "Atraso de duas faturas da Rede Regional", "atraso", "alto")
        val sessaoComFato = sessao().copy(fatosRevelados = listOf("f1"))
        compose.setContent {
            TelaConversa(
                caso(
                    fatosOcultos = listOf(fato),
                ),
                sessaoComFato,
                ClienteSimulado(),
                ArquivoEmMemoria(),
                {
                },
                {},
                {},
            )
        }
        compose.onNodeWithText("1 fato: Atraso de duas faturas da Rede Regional").assertIsDisplayed().performClick()
        compose.onNodeWithText("• Atraso de duas faturas da Rede Regional").assertIsDisplayed()
        compose.onNodeWithContentDescription("Fechar fatos").performClick()
        compose.onNodeWithText("• Atraso de duas faturas da Rede Regional").assertDoesNotExist()
    }

    @Test fun voltarNoCabecalhoDuranteCarregamentoCancelaSemSairDaTela() {
        var saiu = false
        compose.setContent {
            TelaConversa(
                caso(),
                sessao(),
                ClienteSuspenso(limiteFalas = 12, resposta = CompletableDeferred()),
                ArquivoEmMemoria(),
                {},
                {},
                { saiu = true },
            )
        }
        compose.onNodeWithText("Sua fala").performTextInput("Pergunta em andamento")
        compose.onNodeWithContentDescription("Enviar fala").performClick()
        compose.onNodeWithText("O cliente está respondendo…").assertIsDisplayed()

        compose.onNodeWithContentDescription("Voltar").performClick()
        compose.waitUntil(5_000) {
            compose.onAllNodesWithText("Pergunta em andamento").fetchSemanticsNodes().isNotEmpty()
        }
        compose.runOnIdle { assertFalse(saiu) }
    }

    @Test fun dicaAbreFolhaOfflineEPreencheSuaFalaSemEnviar() {
        val arquivo = ArquivoEmMemoria()
        val casoComOculto =
            caso(
                fatosOcultos =
                    listOf(
                        FatoOculto("f1", "Segredo trabalhista oculto", "gatilho trabalhista", "alto"),
                    ),
            )
        compose.setContent {
            TelaConversa(casoComOculto, sessao(), ClienteSimulado(), arquivo, {}, {}, {})
        }
        compose.onNodeWithContentDescription("Dica").performClick()
        compose.onNodeWithText("Dica do treinador").assertIsDisplayed()
        compose.onNodeWithText("Usar e editar").assertIsDisplayed()
        compose.onNodeWithText("Fechar").assertIsDisplayed()
        compose.onNodeWithText("Esta conversa passa a contar como assistida").assertIsDisplayed()
        compose.onNodeWithText("Sugestão da IA").assertIsDisplayed()
        compose.onNodeWithText("Segredo trabalhista oculto").assertDoesNotExist()
    }

    @Test fun sugestaoOfflineEscolhidaSobreviveARecriacao() {
        val restauracao = StateRestorationTester(compose)
        val segunda = TreinadorConversaLocal().gerar(caso(), sessao()).sugestoes[1]
        restauracao.setContent {
            TelaConversa(caso(), sessao(), ClienteSimulado(), ArquivoEmMemoria(), {}, {}, {})
        }
        compose.onNodeWithContentDescription("Dica").performClick()
        compose.onNodeWithText(segunda, substring = true).performScrollTo().performClick()

        restauracao.emulateSavedInstanceStateRestore()

        compose.onNodeWithText("Usar e editar").performScrollTo().performClick()
        compose.onNode(hasSetTextAction() and hasText(segunda)).assertExists()
    }

    @Test fun maosLivresComTelaDeitadaMostraAFalaAntesDeEnviar() {
        val reconhecedor = ReconhecedorFalso()
        val arquivo = ArquivoEmMemoria()
        compose.setContent {
            val deitada =
                Configuration(LocalConfiguration.current).apply {
                    screenWidthDp = 800
                    screenHeightDp = 411
                }
            CompositionLocalProvider(LocalConfiguration provides deitada) {
                TelaConversa(
                    caso = caso(),
                    inicial = sessao(),
                    cliente = ClienteSimulado(),
                    arquivo = arquivo,
                    onSessao = {},
                    onAvaliar = {},
                    onVoltar = {},
                    reconhecedorVoz = reconhecedor,
                    leitorVoz = LeitorFalso(),
                    consentimentoVozInicial = true,
                    permissaoAudioInicial = true,
                    duracaoContagemEnvioMs = 2_000L,
                )
            }
        }
        compose.onNodeWithContentDescription("Modo mãos livres").performClick()
        compose.runOnIdle {
            reconhecedor.emitirFinal("Desconto de dez por cento")
            reconhecedor.encerrar()
        }

        compose.onNodeWithText("Desconto de dez por cento").assertIsDisplayed()
        compose.onNodeWithText("Cancelar").assertIsDisplayed()
        compose.onNodeWithText("Editar").performClick()

        compose.onNode(hasSetTextAction() and hasText("Desconto de dez por cento")).assertExists()
        compose.runOnIdle { assertNull(arquivo.sessao) }
    }

    @Test fun cabecalhoEmTelaEstreitaPreservaIdentidadeEBotoesDe48dp() {
        compose.setContent {
            Box(Modifier.width(320.dp)) {
                TelaConversa(
                    caso = caso(),
                    inicial = sessao(),
                    cliente = ClienteSimulado(),
                    arquivo = ArquivoEmMemoria(),
                    onSessao = {},
                    onAvaliar = {},
                    onVoltar = {},
                    reconhecedorVoz = ReconhecedorFalso(),
                    leitorVoz = LeitorFalso(),
                )
            }
        }
        compose.onNodeWithText("Ana").assertIsDisplayed()
        compose.onNodeWithContentDescription("Dica").assertIsDisplayed().assertHeightIsAtLeast(48.dp)
        compose.onNodeWithContentDescription("Modo mãos livres").assertIsDisplayed().assertHeightIsAtLeast(48.dp)
        compose.onNodeWithContentDescription("Mais opções").assertIsDisplayed().assertHeightIsAtLeast(48.dp)
    }

    @Test fun folhaDicaIaExibeRotuloEditavelEAcaoDeRecuperacaoEmErroDeCota() {
        var abriuAjustes = false
        val treinadorFalha =
            object : TreinadorConversa {
                override suspend fun sugerir(
                    caso: Caso,
                    sessao: SessaoConversa,
                ): DicaIaConversa = throw ErroIa("Cota excedida", TipoErroIa.COTA)
            }
        compose.setContent {
            TelaConversa(
                caso = caso(),
                inicial = sessao(),
                cliente = ClienteSimulado(),
                arquivo = ArquivoEmMemoria(),
                onSessao = {},
                onAvaliar = {},
                onVoltar = {},
                onSecundaria = { abriuAjustes = true },
                treinadorIa = treinadorFalha,
                reconhecedorVoz = ReconhecedorFalso(),
                leitorVoz = LeitorFalso(),
            )
        }
        compose.onNodeWithContentDescription("Dica").performClick()
        compose.onNodeWithText("Sugestão da IA").performClick()
        compose.waitUntil(5_000) {
            compose.onAllNodesWithText("Ajustes").fetchSemanticsNodes().isNotEmpty()
        }
        compose.onNodeWithText("Sugestões rápidas (offline)").assertIsDisplayed()
        compose.onNodeWithText("Ajustes").performClick()
        compose.runOnIdle { assertTrue(abriuAjustes) }
    }

    @Test fun ditadoSolicitaConsentimentoPreencheRascunhoECancelarRestauraTextoAnterior() {
        val reconhecedor = ReconhecedorFalso()
        val leitor = LeitorFalso()
        compose.setContent {
            TelaConversa(
                caso = caso(),
                inicial = sessao(),
                cliente = ClienteSimulado(),
                arquivo = ArquivoEmMemoria(),
                onSessao = {},
                onAvaliar = {},
                onVoltar = {},
                reconhecedorVoz = reconhecedor,
                leitorVoz = leitor,
                consentimentoVozInicial = false,
                permissaoAudioInicial = true,
            )
        }
        compose.onNodeWithText("Sua fala").performTextInput("Rascunho prévio")
        compose.onNodeWithContentDescription("Ditar fala").performClick()
        compose.onNodeWithText("Usar ditado por voz").assertIsDisplayed()
        compose.onNodeWithText("Continuar").performClick()

        compose.onNodeWithText("Gravando · pt-BR").assertIsDisplayed()
        compose.runOnIdle { reconhecedor.emitirParcial("complemento falado") }
        compose.onNodeWithText("Rascunho prévio complemento falado").assertIsDisplayed()

        compose.onNodeWithText("Cancelar").performClick()
        compose.onNodeWithText("Rascunho prévio").assertIsDisplayed()
        compose.onNodeWithText("Gravando · pt-BR").assertDoesNotExist()
    }

    @Test fun ditadoSemAutorizacaoRegistradaPedeConsentimentoAntesDeGravar() {
        val contexto = InstrumentationRegistry.getInstrumentation().targetContext
        retirarConsentimentoDitado(contexto)
        try {
            compose.setContent {
                TelaConversa(
                    caso = caso(),
                    inicial = sessao(),
                    cliente = ClienteSimulado(),
                    arquivo = ArquivoEmMemoria(),
                    onSessao = {},
                    onAvaliar = {},
                    onVoltar = {},
                    reconhecedorVoz = ReconhecedorFalso(),
                    leitorVoz = LeitorFalso(),
                    permissaoAudioInicial = true,
                )
            }
            compose.onNodeWithContentDescription("Ditar fala").performClick()

            compose.onNodeWithText("Usar ditado por voz").assertIsDisplayed()
            compose.onNodeWithText("Gravando · pt-BR").assertDoesNotExist()
        } finally {
            retirarConsentimentoDitado(contexto)
        }
    }

    @Test fun resultadoTardioDoDitadoNaoRecolocaFalaJaEnviadaNoCampo() {
        val reconhecedor = ReconhecedorFalso()
        compose.setContent {
            TelaConversa(
                caso = caso(),
                inicial = sessao(),
                cliente = ClienteSimulado(),
                arquivo = ArquivoEmMemoria(),
                onSessao = {},
                onAvaliar = {},
                onVoltar = {},
                reconhecedorVoz = reconhecedor,
                leitorVoz = LeitorFalso(),
                consentimentoVozInicial = true,
                permissaoAudioInicial = true,
            )
        }
        compose.onNodeWithContentDescription("Ditar fala").performClick()
        compose.runOnIdle { reconhecedor.emitirParcial("Como está o caixa?") }
        compose.onNodeWithText("Parar").performClick()
        compose.onNodeWithContentDescription("Enviar fala").performClick()
        compose.onNodeWithText("O caixa está estável.").assertIsDisplayed()
        compose.runOnIdle { reconhecedor.emitirFinal("Como está o caixa?") }

        // Só a bolha enviada: o campo continua vazio.
        compose.onAllNodesWithText("Como está o caixa?").assertCountEquals(1)
    }

    @Test fun digitarDuranteDitadoEncerraAGravacaoEResultadoTardioNaoApagaOTexto() {
        val reconhecedor = ReconhecedorFalso()
        compose.setContent {
            TelaConversa(
                caso = caso(),
                inicial = sessao(),
                cliente = ClienteSimulado(),
                arquivo = ArquivoEmMemoria(),
                onSessao = {},
                onAvaliar = {},
                onVoltar = {},
                reconhecedorVoz = reconhecedor,
                leitorVoz = LeitorFalso(),
                consentimentoVozInicial = true,
                permissaoAudioInicial = true,
            )
        }
        compose.onNodeWithContentDescription("Ditar fala").performClick()
        compose.runOnIdle { reconhecedor.emitirParcial("Bom") }
        compose.onNodeWithText("Gravando · pt-BR").assertIsDisplayed()
        // Guarda o callback antes de digitar: depois da interrupção ele é chamado como um resultado tardio.
        val finalTardio = reconhecedor.ultimoAoFinal()

        compose.onNode(hasSetTextAction()).performTextInput(" certo")
        compose.onNodeWithText("Gravando · pt-BR").assertDoesNotExist()

        compose.runOnIdle { finalTardio?.invoke("Bom dia") }
        compose.onNodeWithText("Gravando · pt-BR").assertDoesNotExist()
        val campo =
            compose
                .onNode(hasSetTextAction())
                .fetchSemanticsNode()
                .config[SemanticsProperties.EditableText]
                .text
        assertTrue("campo: '$campo'", campo.contains("Bom") && campo.contains("certo") && !campo.contains("dia"))
    }

    @Test fun cancelarEnquantoAFaixaDeGravacaoSomeNaoApagaOQueFoiDigitado() {
        val reconhecedor = ReconhecedorFalso()
        compose.setContent {
            TelaConversa(
                caso = caso(),
                inicial = sessao(),
                cliente = ClienteSimulado(),
                arquivo = ArquivoEmMemoria(),
                onSessao = {},
                onAvaliar = {},
                onVoltar = {},
                reconhecedorVoz = reconhecedor,
                leitorVoz = LeitorFalso(),
                consentimentoVozInicial = true,
                permissaoAudioInicial = true,
            )
        }
        compose.onNodeWithContentDescription("Ditar fala").performClick()
        compose.runOnIdle { reconhecedor.emitirParcial("Bom") }
        val cancelar =
            compose
                .onNodeWithText("Cancelar")
                .fetchSemanticsNode()
                .config[SemanticsActions.OnClick]
                .action

        compose.onNode(hasSetTextAction()).performTextInput(" certo")
        compose.runOnIdle { cancelar?.invoke() }

        val campo =
            compose
                .onNode(hasSetTextAction())
                .fetchSemanticsNode()
                .config[SemanticsProperties.EditableText]
                .text
        assertTrue("campo: '$campo'", campo.contains("Bom") && campo.contains("certo"))
    }

    @Test fun retornoAtrasadoDeUmDitadoNaoEncerraNemAlteraOSeguinte() {
        val reconhecedor = ReconhecedorFalso()
        compose.setContent {
            TelaConversa(
                caso = caso(),
                inicial = sessao(),
                cliente = ClienteSimulado(),
                arquivo = ArquivoEmMemoria(),
                onSessao = {},
                onAvaliar = {},
                onVoltar = {},
                reconhecedorVoz = reconhecedor,
                leitorVoz = LeitorFalso(),
                consentimentoVozInicial = true,
                permissaoAudioInicial = true,
            )
        }
        compose.onNodeWithContentDescription("Ditar fala").performClick()
        val finalAntigo = reconhecedor.ultimoAoFinal()
        val erroAntigo = reconhecedor.ultimoAoErro()
        compose.onNodeWithContentDescription("Parar ditado").performClick()
        compose.onNodeWithContentDescription("Ditar fala").performClick()

        compose.runOnIdle {
            finalAntigo?.invoke("texto antigo")
            erroAntigo?.invoke("erro antigo")
        }

        compose.onNodeWithText("Gravando · pt-BR").assertIsDisplayed()
        compose.onNodeWithText("erro antigo").assertDoesNotExist()
        compose.onNodeWithText("texto antigo").assertDoesNotExist()
    }

    @Test fun ditadoEAudioSaemEmSegundoPlanoEAoVoltarNaoRetomamAGravacao() {
        val reconhecedor = ReconhecedorFalso()
        val leitor = LeitorFalso()
        val dono = DonoCicloFalso()
        compose.setContent {
            CompositionLocalProvider(LocalLifecycleOwner provides dono) {
                TelaConversa(
                    caso = caso(),
                    inicial = sessao(),
                    cliente = ClienteSimulado(),
                    arquivo = ArquivoEmMemoria(),
                    onSessao = {},
                    onAvaliar = {},
                    onVoltar = {},
                    reconhecedorVoz = reconhecedor,
                    leitorVoz = leitor,
                    consentimentoVozInicial = true,
                    permissaoAudioInicial = true,
                )
            }
        }
        compose.onNodeWithContentDescription("Ditar fala").performClick()
        compose.runOnIdle { reconhecedor.emitirParcial("Bom dia") }
        compose.onNodeWithText("Gravando · pt-BR").assertIsDisplayed()

        var paradasAntes = 0
        compose.runOnIdle {
            paradasAntes = leitor.paradas
            dono.registro.currentState = Lifecycle.State.CREATED
        }
        compose.runOnIdle { dono.registro.currentState = Lifecycle.State.RESUMED }

        compose.onNodeWithText("Gravando · pt-BR").assertDoesNotExist()
        compose.onNodeWithText("Bom dia").assertIsDisplayed()
        compose.runOnIdle { assertTrue(leitor.paradas > paradasAntes) }
    }

    @Test fun leituraEmVozAltaNaBolhaDoClienteAlternaOuvirEPararAudio() {
        val leitor = LeitorFalso()
        val sessaoComResposta =
            sessao().copy(
                mensagens =
                    listOf(
                        Mensagem("g1", Autor.GERENTE, "Como está o caixa?", 1),
                        Mensagem("c1", Autor.CLIENTE, "Nosso caixa está equilibrado.", 2),
                    ),
            )
        compose.setContent {
            TelaConversa(
                caso = caso(),
                inicial = sessaoComResposta,
                cliente = ClienteSimulado(),
                arquivo = ArquivoEmMemoria(),
                onSessao = {},
                onAvaliar = {},
                onVoltar = {},
                reconhecedorVoz = ReconhecedorFalso(),
                leitorVoz = leitor,
            )
        }
        compose.onNodeWithText("Ouvir").assertIsDisplayed().performClick()
        compose.onNodeWithText("Parar áudio").assertIsDisplayed()
        compose.runOnIdle { assertEquals("c1", leitor.ultimoId) }

        compose.onNodeWithText("Parar áudio").performClick()
        compose.onNodeWithText("Ouvir").assertIsDisplayed()
        compose.runOnIdle { assertTrue(leitor.paradas >= 1) }
    }

    @Test fun telaDeitadaDeixaMensagensComEspacoEBotoesDe48dp() {
        // O emulador fica em pé: a densidade menor faz 800 dp caberem na largura real da tela.
        val densidade =
            InstrumentationRegistry
                .getInstrumentation()
                .targetContext.resources.displayMetrics.widthPixels / 800f
        compose.setContent {
            val deitada =
                Configuration(LocalConfiguration.current).apply {
                    screenWidthDp = 800
                    screenHeightDp = 411
                }
            CompositionLocalProvider(LocalConfiguration provides deitada, LocalDensity provides Density(densidade)) {
                // Os 363 dp já são a altura sem as barras do sistema; consumi-las aqui evita descontá-las duas vezes.
                Box(
                    Modifier
                        .size(width = 800.dp, height = 363.dp)
                        .consumeWindowInsets(WindowInsets.safeDrawing)
                        .testTag("area"),
                ) {
                    TelaConversa(
                        caso = caso(),
                        inicial = sessao().copy(mensagens = listOf(Mensagem("g1", Autor.GERENTE, "Como está o caixa?", 1))),
                        cliente = ClienteSimulado(),
                        arquivo = ArquivoEmMemoria(),
                        onSessao = {},
                        onAvaliar = {},
                        onVoltar = {},
                        reconhecedorVoz = ReconhecedorFalso(),
                        leitorVoz = LeitorFalso(),
                    )
                }
            }
        }
        val area = compose.onNodeWithTag("area").fetchSemanticsNode()
        assertEquals("largura da área em dp", 800f, area.size.width / densidade, 2f)
        val limites = Rect(area.positionInRoot, area.size.toSize()).inflate(1f)
        val falhas = mutableListOf<String>()

        val lista = compose.onNode(hasScrollToIndexAction()).fetchSemanticsNode()
        val alturaLista = lista.size.height / densidade
        if (alturaLista < 130f) falhas += "lista de mensagens com $alturaLista dp (mínimo 130)"

        listOf(
            "Dica" to compose.onNodeWithContentDescription("Dica"),
            "Modo mãos livres" to compose.onNodeWithContentDescription("Modo mãos livres"),
            "Mais opções" to compose.onNodeWithContentDescription("Mais opções"),
            "Enviar fala" to compose.onNodeWithContentDescription("Enviar fala"),
            "Encerrar e avaliar" to compose.onNodeWithText("Encerrar e avaliar"),
        ).forEach { (texto, matcher) ->
            val no = matcher.fetchSemanticsNode()
            val b = Rect(no.positionInRoot, no.size.toSize())
            if (b.top < limites.top || b.bottom > limites.bottom || b.left < limites.left || b.right > limites.right) falhas += "'$texto' fora da área: $b"
            // O Material desenha o botão com 40 dp e completa 48 dp de toque; abaixo de 40 dp ele foi espremido.
            val altura = no.size.height / densidade
            if (altura < 39f) falhas += "'$texto' espremido em $altura dp"
        }
        assertTrue(falhas.joinToString("\n"), falhas.isEmpty())
    }

    @Test fun celularDeitadoComTecladoMantemCampoEEnviarNaTelaMesmoComErro() {
        val densidade =
            InstrumentationRegistry
                .getInstrumentation()
                .targetContext.resources.displayMetrics.widthPixels / 800f
        // 363 dp é a área sem teclado; com ele aberto sobram uns 120 dp.
        var altura by mutableStateOf(363.dp)
        val clienteComFalha =
            object : ClienteVirtual {
                override val limiteFalas = 12

                override suspend fun responder(
                    caso: Caso,
                    sessao: SessaoConversa,
                    texto: String,
                ): TurnoCliente = throw ErroIa("Sem conexão", TipoErroIa.SEM_INTERNET)
            }
        compose.setContent {
            val deitada =
                Configuration(LocalConfiguration.current).apply {
                    screenWidthDp = 800
                    screenHeightDp = 411
                }
            CompositionLocalProvider(LocalConfiguration provides deitada, LocalDensity provides Density(densidade)) {
                Box(
                    Modifier
                        .size(width = 800.dp, height = altura)
                        .consumeWindowInsets(WindowInsets.safeDrawing)
                        .testTag("area"),
                ) {
                    TelaConversa(
                        caso = caso(),
                        inicial = sessao().copy(mensagens = listOf(Mensagem("g1", Autor.GERENTE, "Como está o caixa?", 1))),
                        cliente = clienteComFalha,
                        arquivo = ArquivoEmMemoria(),
                        onSessao = {},
                        onAvaliar = {},
                        onVoltar = {},
                        reconhecedorVoz = ReconhecedorFalso(),
                        leitorVoz = LeitorFalso(),
                    )
                }
            }
        }

        fun conferir(momento: String) {
            compose.waitForIdle()
            val area = compose.onNodeWithTag("area").fetchSemanticsNode()
            val limites = Rect(area.positionInRoot, area.size.toSize()).inflate(1f)
            val nos =
                mapOf(
                    "campo" to compose.onNode(hasSetTextAction()),
                    "Enviar" to compose.onNodeWithContentDescription("Enviar fala"),
                    "Ditar fala" to compose.onNodeWithContentDescription("Ditar fala"),
                )
            nos.forEach { (nome, no) ->
                val b = no.fetchSemanticsNode().let { Rect(it.positionInRoot, it.size.toSize()) }
                assertTrue("$momento: '$nome' fora da área $limites: $b", b.top >= limites.top && b.bottom <= limites.bottom)
                assertTrue("$momento: '$nome' espremido", b.height / densidade >= 39f)
            }
        }

        compose.onNode(hasSetTextAction()).performTextInput("Quanto vence este mês?")
        compose.runOnIdle { altura = 120.dp }
        conferir("teclado aberto")
        compose.onNode(hasSetTextAction()).assertIsFocused()

        compose.onNodeWithContentDescription("Enviar fala").performClick()
        compose.onNodeWithText("Quanto vence este mês?").assertExists()
        conferir("com erro")
        compose.onNodeWithText("Encerrar e avaliar").performScrollTo().assertIsDisplayed()

        compose.runOnIdle { altura = 363.dp }
        conferir("com erro, teclado fechado")
        compose.onNodeWithContentDescription("Mais opções").assertIsDisplayed()
    }

    @Test fun ditadoSemAutorizacaoDoRitmoNaoGuardaRitmoNaFala() {
        val contexto = InstrumentationRegistry.getInstrumentation().targetContext
        definirRitmoAutorizado(contexto, false)
        try {
            val arquivo = ArquivoEmMemoria()
            ditarEEnviar(arquivo)
            assertNull(
                arquivo.sessao
                    ?.mensagens
                    ?.first { it.autor == Autor.GERENTE }
                    ?.ritmo,
            )
        } finally {
            definirRitmoAutorizado(contexto, false)
        }
    }

    @Test fun ditadoAutorizadoGuardaORitmoNaFalaEnviada() {
        val contexto = InstrumentationRegistry.getInstrumentation().targetContext
        definirRitmoAutorizado(contexto, true)
        try {
            val arquivo = ArquivoEmMemoria()
            ditarEEnviar(arquivo)
            // "Parar" veio antes do resultado final, que ainda completa as palavras.
            assertEquals(
                3,
                arquivo.sessao
                    ?.mensagens
                    ?.first { it.autor == Autor.GERENTE }
                    ?.ritmo
                    ?.palavras,
            )
        } finally {
            definirRitmoAutorizado(contexto, false)
        }
    }

    // Dita "Bom dia Lia", para, envia e espera a resposta do cliente simulado.
    private fun ditarEEnviar(arquivo: ArquivoEmMemoria) {
        val reconhecedor = ReconhecedorFalso()
        compose.setContent {
            TelaConversa(
                caso = caso(),
                inicial = sessao(),
                cliente = ClienteSimulado(),
                arquivo = arquivo,
                onSessao = {},
                onAvaliar = {},
                onVoltar = {},
                reconhecedorVoz = reconhecedor,
                leitorVoz = LeitorFalso(),
                consentimentoVozInicial = true,
                permissaoAudioInicial = true,
            )
        }
        compose.onNodeWithContentDescription("Ditar fala").performClick()
        compose.runOnIdle { reconhecedor.emitirParcial("Bom dia") }
        val finalDepoisDeParar = reconhecedor.ultimoAoFinal()
        reconhecedor.encerrarAoParar = false
        compose.onNodeWithContentDescription("Parar ditado").performClick()
        compose.runOnIdle { finalDepoisDeParar?.invoke("Bom dia Lia") }
        compose.onNodeWithContentDescription("Enviar fala").performClick()
        compose.onNodeWithText("O caixa está estável.").assertIsDisplayed()
    }

    @Test fun voltarDuranteDitadoInterrompeGravacaoPreservaTextoESegundoVoltarSai() {
        val reconhecedor = ReconhecedorFalso()
        var saiu = false
        compose.setContent {
            TelaConversa(
                caso = caso(),
                inicial = sessao(),
                cliente = ClienteSimulado(),
                arquivo = ArquivoEmMemoria(),
                onSessao = {},
                onAvaliar = {},
                onVoltar = { saiu = true },
                reconhecedorVoz = reconhecedor,
                leitorVoz = LeitorFalso(),
                consentimentoVozInicial = true,
                permissaoAudioInicial = true,
            )
        }
        compose.onNodeWithContentDescription("Ditar fala").performClick()
        compose.runOnIdle { reconhecedor.emitirParcial("Texto ditado") }
        compose.onNodeWithText("Gravando · pt-BR").assertIsDisplayed()

        compose.onNodeWithContentDescription("Voltar").performClick()
        compose.onNodeWithText("Gravando · pt-BR").assertDoesNotExist()
        compose.onNodeWithText("Texto ditado").assertIsDisplayed()
        compose.runOnIdle { assertFalse(saiu) }

        compose.onNodeWithContentDescription("Voltar").performClick()
        compose.runOnIdle { assertTrue(saiu) }
    }

    @Test fun encerrarEAvaliarAbreConfirmacaoEAvisaQuandoHaRascunhoNaoEnviado() {
        var avaliou = false
        val sessaoComFala =
            sessao().copy(
                mensagens =
                    listOf(
                        Mensagem("g1", Autor.GERENTE, "Como está o caixa?", 1),
                        Mensagem("c1", Autor.CLIENTE, "Nosso caixa está equilibrado.", 2),
                    ),
            )
        compose.setContent {
            TelaConversa(
                caso = caso(),
                inicial = sessaoComFala,
                cliente = ClienteSimulado(),
                arquivo = ArquivoEmMemoria(),
                onSessao = {},
                onAvaliar = { avaliou = true },
                onVoltar = {},
                reconhecedorVoz = ReconhecedorFalso(),
                leitorVoz = LeitorFalso(),
            )
        }
        compose.onNodeWithText("Sua fala").performTextInput("Rascunho pendente")
        compose.onNodeWithText("Encerrar e avaliar").performClick()

        compose.onNodeWithText("Encerrar e avaliar agora?").assertIsDisplayed()
        compose.onNodeWithText("descartado", substring = true).assertIsDisplayed()
        compose.runOnIdle { assertFalse(avaliou) }

        compose.onNodeWithText("Continuar conversa").performClick()
        compose.onNodeWithText("Encerrar e avaliar agora?").assertDoesNotExist()
        compose.runOnIdle { assertFalse(avaliou) }

        compose.onNodeWithText("Encerrar e avaliar").performClick()
        compose.onAllNodesWithText("Encerrar e avaliar")[1].performClick()
        compose.runOnIdle { assertTrue(avaliou) }
    }

    @Test fun verAvaliacaoQuandoConversaJaEstaFechadaChamaAvaliacaoDireto() {
        var avaliou = false
        val sessaoFechada =
            sessao().copy(
                mensagens =
                    listOf(
                        Mensagem("g1", Autor.GERENTE, "Como está o caixa?", 1),
                        Mensagem("c1", Autor.CLIENTE, "Encerramos por hoje.", 2),
                    ),
                encerramento = "Objetivo alcançado",
            )
        compose.setContent {
            TelaConversa(
                caso = caso(),
                inicial = sessaoFechada,
                cliente = ClienteSimulado(),
                arquivo = ArquivoEmMemoria(),
                onSessao = {},
                onAvaliar = { avaliou = true },
                onVoltar = {},
                reconhecedorVoz = ReconhecedorFalso(),
                leitorVoz = LeitorFalso(),
            )
        }
        compose.onNodeWithText("Ver avaliação").performClick()
        compose.onNodeWithText("Encerrar e avaliar agora?").assertDoesNotExist()
        compose.runOnIdle { assertTrue(avaliou) }
    }

    @Test fun semanticaDeBolhasLeituraAutomaticaELiveRegionsAtendeTalkBack() {
        val reconhecedor = ReconhecedorFalso()
        val sessaoComMensagens =
            sessao().copy(
                mensagens =
                    listOf(
                        Mensagem("g1", Autor.GERENTE, "Como está o caixa?", 1),
                        Mensagem("c1", Autor.CLIENTE, "Nosso caixa está equilibrado.", 2),
                    ),
            )
        compose.setContent {
            TelaConversa(
                caso = caso(),
                inicial = sessaoComMensagens,
                cliente = ClienteSimulado(),
                arquivo = ArquivoEmMemoria(),
                onSessao = {},
                onAvaliar = {},
                onVoltar = {},
                reconhecedorVoz = reconhecedor,
                leitorVoz = LeitorFalso(),
                consentimentoVozInicial = true,
                permissaoAudioInicial = true,
            )
        }
        compose.onNodeWithContentDescription("Gerente: Como está o caixa?").assertIsDisplayed()
        compose.onNodeWithContentDescription("Cliente: Nosso caixa está equilibrado.").assertIsDisplayed()
        compose.onNodeWithText("Como está o caixa?").assertIsDisplayed()

        val noDica = compose.onNodeWithContentDescription("Dica").fetchSemanticsNode()
        assertNull(noDica.config.getOrNull(SemanticsProperties.StateDescription))

        compose.onNodeWithContentDescription("Mais opções").performClick()
        val noLeitura = compose.onNodeWithText("Leitura automática").fetchSemanticsNode()
        assertEquals(Role.Switch, noLeitura.config.getOrNull(SemanticsProperties.Role))
        assertEquals("Desativada", noLeitura.config.getOrNull(SemanticsProperties.StateDescription))

        val noContexto = compose.onNodeWithText("Contexto").fetchSemanticsNode()
        assertNull(noContexto.config.getOrNull(SemanticsProperties.StateDescription))

        compose.onNodeWithText("Leitura automática").performClick()
        val noLeituraAtiva = compose.onNodeWithText("Leitura automática").fetchSemanticsNode()
        assertEquals("Ativada", noLeituraAtiva.config.getOrNull(SemanticsProperties.StateDescription))
        compose.runOnUiThread { }
        compose.onNodeWithText("Contexto").assertIsDisplayed()
        compose.onNodeWithText("Contexto").performClick()
        compose.onNodeWithContentDescription("Ditar fala").performClick()
        val bannerGravando = compose.onNodeWithText("Gravando · pt-BR").fetchSemanticsNode()
        assertEquals(LiveRegionMode.Polite, bannerGravando.parent?.config?.getOrNull(SemanticsProperties.LiveRegion))

        compose.runOnIdle { reconhecedor.emitirErro("Falha no microfone") }
        val bannerAviso = compose.onNodeWithText("Falha no microfone").fetchSemanticsNode()
        assertEquals(LiveRegionMode.Assertive, bannerAviso.parent?.config?.getOrNull(SemanticsProperties.LiveRegion))
    }

    @Test fun digitarSemDitadoAtivoNaoChamaCancelarDoReconhecedor() {
        val reconhecedor = ReconhecedorFalso()
        compose.setContent {
            TelaConversa(
                caso = caso(),
                inicial = sessao(),
                cliente = ClienteSimulado(),
                arquivo = ArquivoEmMemoria(),
                onSessao = {},
                onAvaliar = {},
                onVoltar = {},
                reconhecedorVoz = reconhecedor,
                leitorVoz = LeitorFalso(),
                consentimentoVozInicial = true,
                permissaoAudioInicial = true,
            )
        }
        compose.onNodeWithContentDescription("Ditar fala").performClick()
        compose.onNodeWithText("Parar").performClick()
        val cancelamentosAntes = reconhecedor.cancelamentos

        repeat(20) { indice ->
            compose.onNode(hasSetTextAction()).performTextInput(('a' + (indice % 26)).toString())
        }
        compose.runOnIdle {
            assertEquals(cancelamentosAntes, reconhecedor.cancelamentos)
        }
    }

    @Test fun editarUltimaFalaExibeBannerParaLeituraEReenviaSemDialogoDeDescarte() {
        val leitor = LeitorFalso()
        val arquivo = ArquivoEmMemoria()
        val inicial =
            sessao().copy(
                mensagens =
                    listOf(
                        Mensagem("g1", Autor.GERENTE, "Fala com typo", 1),
                        Mensagem("c1", Autor.CLIENTE, "Resposta antiga.", 2),
                    ),
            )
        compose.setContent {
            TelaConversa(
                caso = caso(),
                inicial = inicial,
                cliente = ClienteSimulado(),
                arquivo = arquivo,
                onSessao = {},
                onAvaliar = {},
                onVoltar = {},
                reconhecedorVoz = ReconhecedorFalso(),
                leitorVoz = leitor,
            )
        }
        compose.onNodeWithText("Ouvir").performClick()
        val paradasAntes = leitor.paradas

        compose
            .onNodeWithContentDescription("Editar fala 1")
            .assertIsDisplayed()
            .assertHeightIsAtLeast(48.dp)
            .performClick()

        compose.runOnIdle { assertTrue(leitor.paradas > paradasAntes) }
        compose.onNodeWithText("Editando fala 1", substring = true).assertIsDisplayed()
        compose.onNodeWithText("Cancelar edição").assertIsDisplayed().assertHeightIsAtLeast(48.dp)
        compose.onNodeWithContentDescription("Reenviar fala").assertIsDisplayed()

        compose.onNode(hasSetTextAction()).performTextInput(" corrigido")
        compose.onNodeWithContentDescription("Reenviar fala").performClick()

        compose.onNodeWithText("Reenviar fala 1?").assertDoesNotExist()
        compose.onNodeWithText("O caixa está estável.").assertIsDisplayed()
        compose.runOnIdle {
            val salva = arquivo.sessao
            val primeiraFala = salva?.mensagens?.firstOrNull()
            assertEquals(2, salva?.mensagens?.size)
            assertTrue(primeiraFala?.texto?.contains("corrigido") == true)
        }
    }

    @Test fun editarFalaAnteriorExibeConfirmacaoTruncaTurnosSeguintesERecalculaFatos() {
        val fato1 = FatoOculto("f1", "Fato mantido do turno 1", "g1", "alto")
        val fato2 = FatoOculto("f2", "Fato descartado do turno 2", "g2", "alto")
        val arquivo = ArquivoEmMemoria()
        val inicial =
            sessao().copy(
                mensagens =
                    listOf(
                        Mensagem("g1", Autor.GERENTE, "Primeira pergunta", 1),
                        Mensagem("c1", Autor.CLIENTE, "Primeira resposta", 2, fatosRevelados = listOf("f1"), humor = "cauteloso"),
                        Mensagem("g2", Autor.GERENTE, "Segunda pergunta", 3),
                        Mensagem("c2", Autor.CLIENTE, "Segunda resposta", 4, fatosRevelados = listOf("f2"), humor = "irritado"),
                    ),
                fatosRevelados = listOf("f1", "f2"),
                humor = "irritado",
            )
        compose.setContent {
            TelaConversa(
                caso = caso(fatosOcultos = listOf(fato1, fato2)),
                inicial = inicial,
                cliente = ClienteSimulado(),
                arquivo = arquivo,
                onSessao = {},
                onAvaliar = {},
                onVoltar = {},
                reconhecedorVoz = ReconhecedorFalso(),
                leitorVoz = LeitorFalso(),
            )
        }
        compose.onNodeWithText("2 fatos: Fato mantido do turno 1, Fato descartado do turno 2").assertIsDisplayed()
        compose.onNodeWithContentDescription("Editar fala 1").performClick()

        compose.onNodeWithText("Editando fala 1 · 1 turno seguinte será descartado").assertIsDisplayed()
        compose.onNodeWithContentDescription("Reenviar fala").performClick()

        compose.onNodeWithText("Reenviar fala 1?").assertIsDisplayed()
        compose.onNodeWithText("Reenviar").performClick()

        compose.onNodeWithText("O caixa está estável.").assertIsDisplayed()
        compose.onNodeWithText("Segunda pergunta").assertDoesNotExist()
        compose.runOnIdle {
            assertEquals(2, arquivo.sessao?.mensagens?.size)
            assertEquals(emptyList<String>(), arquivo.sessao?.fatosRevelados)
        }
    }

    @Test fun cancelarEdicaoRestauraRascunhoAnterior() {
        val inicial =
            sessao().copy(
                mensagens =
                    listOf(
                        Mensagem("g1", Autor.GERENTE, "Fala enviada", 1),
                        Mensagem("c1", Autor.CLIENTE, "Resposta.", 2),
                    ),
            )
        compose.setContent {
            TelaConversa(
                caso = caso(),
                inicial = inicial,
                cliente = ClienteSimulado(),
                arquivo = ArquivoEmMemoria(),
                onSessao = {},
                onAvaliar = {},
                onVoltar = {},
                reconhecedorVoz = ReconhecedorFalso(),
                leitorVoz = LeitorFalso(),
            )
        }
        compose.onNodeWithText("Sua fala").performTextInput("Rascunho anterior")
        compose.onNodeWithContentDescription("Editar fala 1").performClick()
        compose.onNodeWithText("Cancelar edição").performClick()

        compose.onNodeWithText("Rascunho anterior").assertIsDisplayed()
        compose.onNodeWithContentDescription("Enviar fala").assertIsDisplayed()
    }

    @Test fun editarFalaEmSessaoEncerradaReabreCompositorEReenvia() {
        val arquivo = ArquivoEmMemoria()
        val encerrada =
            sessao().copy(
                mensagens =
                    listOf(
                        Mensagem("g1", Autor.GERENTE, "Fala que encerrou", 1),
                        Mensagem("c1", Autor.CLIENTE, "Encerramos por hoje.", 2),
                    ),
                encerramento = "Objetivo alcançado",
            )
        compose.setContent {
            TelaConversa(
                caso = caso(),
                inicial = encerrada,
                cliente = ClienteSimulado(),
                arquivo = arquivo,
                onSessao = {},
                onAvaliar = {},
                onVoltar = {},
                reconhecedorVoz = ReconhecedorFalso(),
                leitorVoz = LeitorFalso(),
            )
        }
        compose.onNodeWithText("Sua fala").assertDoesNotExist()
        compose.onNodeWithContentDescription("Editar fala 1").performClick()

        compose.onNodeWithText("Sua fala").assertIsDisplayed()
        compose.onNodeWithContentDescription("Reenviar fala").performClick()

        compose.onNodeWithText("O caixa está estável.").assertIsDisplayed()
        compose.onNodeWithContentDescription("Enviar fala").assertIsDisplayed()
        compose.runOnIdle { assertNull(arquivo.sessao?.encerramento) }
    }

    @Test fun entrarEmEdicaoOcultaDicaERemoveEditarDaBolhaEditadaEFocaCompositor() {
        val inicial =
            sessao().copy(
                mensagens =
                    listOf(
                        Mensagem("g1", Autor.GERENTE, "Primeira fala", 1),
                        Mensagem("c1", Autor.CLIENTE, "Primeira resposta.", 2),
                        Mensagem("g2", Autor.GERENTE, "Segunda fala", 3),
                        Mensagem("c2", Autor.CLIENTE, "Segunda resposta.", 4),
                    ),
            )
        compose.setContent {
            TelaConversa(
                caso = caso(),
                inicial = inicial,
                cliente = ClienteSimulado(),
                arquivo = ArquivoEmMemoria(),
                onSessao = {},
                onAvaliar = {},
                onVoltar = {},
                reconhecedorVoz = ReconhecedorFalso(),
                leitorVoz = LeitorFalso(),
            )
        }
        compose.onNodeWithContentDescription("Dica").assertIsDisplayed()
        compose.onNodeWithText("Encerrar e avaliar").assertIsDisplayed()
        compose.onNodeWithContentDescription("Editar fala 1").performClick()

        compose.onNodeWithContentDescription("Dica").assertDoesNotExist()
        compose.onNodeWithText("Encerrar e avaliar").assertDoesNotExist()
        compose.onNodeWithContentDescription("Mais opções").assertIsDisplayed()
        compose.onNodeWithText("Editando").assertIsDisplayed()
        compose.onNodeWithContentDescription("Editar fala 1").assertDoesNotExist()
        compose.onNodeWithContentDescription("Editar fala 2").assertIsDisplayed()
        compose.onNode(hasSetTextAction()).assertIsFocused()

        compose.onNodeWithText("Cancelar edição").performClick()

        compose.onNodeWithContentDescription("Dica").assertIsDisplayed()
        compose.onNodeWithText("Encerrar e avaliar").assertIsDisplayed()
        compose.onNodeWithContentDescription("Editar fala 1").assertIsDisplayed()
    }

    @Test fun edicaoEmSessaoFechadaOcultaVerAvaliacaoAteCancelar() {
        val encerrada =
            sessao().copy(
                mensagens =
                    listOf(
                        Mensagem("g1", Autor.GERENTE, "Fala que encerrou", 1),
                        Mensagem("c1", Autor.CLIENTE, "Encerramos por hoje.", 2),
                    ),
                encerramento = "Objetivo alcançado",
            )
        compose.setContent {
            TelaConversa(
                caso = caso(),
                inicial = encerrada,
                cliente = ClienteSimulado(),
                arquivo = ArquivoEmMemoria(),
                onSessao = {},
                onAvaliar = {},
                onVoltar = {},
                reconhecedorVoz = ReconhecedorFalso(),
                leitorVoz = LeitorFalso(),
            )
        }
        compose.onNodeWithText("Ver avaliação").assertIsDisplayed()
        compose.onNodeWithContentDescription("Editar fala 1").performClick()

        compose.onNodeWithText("Ver avaliação").assertDoesNotExist()
        compose.onNodeWithContentDescription("Reenviar fala").assertIsDisplayed()
        compose.onNode(hasSetTextAction()).assertIsFocused()

        compose.onNodeWithText("Cancelar edição").performClick()

        compose.onNodeWithText("Ver avaliação").assertIsDisplayed()
        compose.onNodeWithContentDescription("Reenviar fala").assertDoesNotExist()
    }

    private class ReconhecedorFalso(
        override val disponivel: Boolean = true,
        override val reconhecimentoLocalDisponivel: Boolean = true,
    ) : ReconhecedorVoz {
        private var aoParcial: ((String) -> Unit)? = null
        private var aoFinal: ((String) -> Unit)? = null
        private var aoErro: ((String) -> Unit)? = null
        private var aoEncerrar: (() -> Unit)? = null
        var cancelamentos = 0

        override fun iniciar(
            aoParcial: (String) -> Unit,
            aoFinal: (String) -> Unit,
            aoErro: (String) -> Unit,
            aoEncerrar: () -> Unit,
        ) {
            inicios++
            this.aoParcial = aoParcial
            this.aoFinal = aoFinal
            this.aoErro = aoErro
            this.aoEncerrar = aoEncerrar
        }

        var inicios = 0

        fun emitirParcial(texto: String) {
            aoParcial?.invoke(texto)
        }

        fun emitirFinal(texto: String) {
            aoFinal?.invoke(texto)
        }

        fun emitirErro(erro: String) {
            aoErro?.invoke(erro)
        }

        fun encerrar() {
            aoEncerrar?.invoke()
        }

        fun ultimoAoFinal(): ((String) -> Unit)? = aoFinal

        fun ultimoAoErro(): ((String) -> Unit)? = aoErro

        /** No Android, o encerramento só chega depois do resultado final. */
        var encerrarAoParar = true

        override fun parar() {
            if (encerrarAoParar) aoEncerrar?.invoke()
        }

        // Como no Android, depois de cancelar nenhum resultado chega.
        override fun cancelar() {
            cancelamentos++
            aoEncerrar?.invoke()
            aoParcial = null
            aoFinal = null
            aoEncerrar = null
        }

        override fun liberar() = Unit
    }

    private class DonoCicloFalso : LifecycleOwner {
        // createUnsafe: o dono é criado na thread de teste; os estados são trocados na main thread.
        val registro: LifecycleRegistry =
            LifecycleRegistry.createUnsafe(this).apply {
                currentState = Lifecycle.State.RESUMED
            }
        override val lifecycle: Lifecycle get() = registro
    }

    private class LeitorFalso(
        override val disponivel: Boolean = true,
    ) : LeitorVoz {
        var ultimoId: String? = null
        var ultimaVelocidade: Float? = null
        var paradas = 0
        private var aoTerminarAtual: (() -> Unit)? = null
        private var aoErroAtual: ((String) -> Unit)? = null

        override fun falar(
            mensagemId: String,
            texto: String,
            aoTerminar: () -> Unit,
            aoErro: (String) -> Unit,
            velocidade: Float,
        ) {
            ultimoId = mensagemId
            ultimaVelocidade = velocidade
            aoTerminarAtual = aoTerminar
            aoErroAtual = aoErro
        }

        fun concluirFala() {
            val callback = aoTerminarAtual
            aoTerminarAtual = null
            aoErroAtual = null
            callback?.invoke()
        }

        fun falharFala(erro: String) {
            val erroCb = aoErroAtual
            val fimCb = aoTerminarAtual
            aoTerminarAtual = null
            aoErroAtual = null
            erroCb?.invoke(erro)
            fimCb?.invoke()
        }

        override fun parar() {
            paradas++
            aoTerminarAtual = null
            aoErroAtual = null
        }

        override fun liberar() = Unit
    }

    private class ClienteSimulado : ClienteVirtual {
        override val limiteFalas = 12

        override suspend fun responder(
            caso: Caso,
            sessao: SessaoConversa,
            texto: String,
        ) = TurnoCliente("O caixa está estável.", emptyList(), "neutro")
    }

    private class ClienteSuspenso(
        override val limiteFalas: Int,
        private val resposta: CompletableDeferred<TurnoCliente>,
    ) : ClienteVirtual {
        override suspend fun responder(
            caso: Caso,
            sessao: SessaoConversa,
            texto: String,
        ): TurnoCliente = resposta.await()
    }

    private class ArquivoEmMemoria : ArquivoConversas {
        var sessao: SessaoConversa? = null

        override suspend fun salvar(sessao: SessaoConversa) {
            this.sessao = sessao
        }

        override suspend fun buscar(id: String) = sessao?.takeIf { it.id == id }

        override suspend fun listar() = listOfNotNull(sessao)

        override suspend fun doCaso(casoId: String) = sessao?.takeIf { it.casoId == casoId }
    }

    @Test fun modoMaosLivresEncadeiaOuvindoContagemPensandoFalandoEReaberturaDoMicrofone() {
        val reconhecedor = ReconhecedorFalso()
        val leitor = LeitorFalso()
        val resposta = CompletableDeferred<TurnoCliente>()
        val arquivo = ArquivoEmMemoria()
        compose.setContent {
            TelaConversa(
                caso = caso(),
                inicial = sessao(),
                cliente = ClienteSuspenso(limiteFalas = 12, resposta = resposta),
                arquivo = arquivo,
                onSessao = {},
                onAvaliar = {},
                onVoltar = {},
                reconhecedorVoz = reconhecedor,
                leitorVoz = leitor,
                consentimentoVozInicial = false,
                permissaoAudioInicial = true,
                duracaoContagemEnvioMs = 100L,
                atrasoReaberturaMicrofoneMs = 50L,
            )
        }
        compose.onNodeWithContentDescription("Modo mãos livres").performClick()
        compose.onNodeWithText("Usar ditado por voz").assertIsDisplayed()
        compose.onNodeWithText("Continuar").performClick()

        compose.onNodeWithText("Sua vez, pode falar").assertIsDisplayed()
        compose.onNodeWithText("Sua fala").assertDoesNotExist()
        compose.runOnIdle {
            assertEquals(1, reconhecedor.inicios)
            reconhecedor.emitirFinal("Podemos parcelar em duas vezes.")
            reconhecedor.encerrar()
        }

        compose.waitUntil(5_000) {
            compose.onAllNodesWithText("Ana está pensando").fetchSemanticsNodes().isNotEmpty()
        }
        compose.onNodeWithText("Ana está pensando").assertIsDisplayed()

        resposta.complete(TurnoCliente("Duas parcelas ajuda.", emptyList(), "neutro"))
        compose.waitUntil(5_000) {
            compose.onAllNodesWithText("Ana está falando").fetchSemanticsNodes().isNotEmpty()
        }
        compose.onNodeWithText("Interromper e falar").assertIsDisplayed()

        compose.runOnIdle { leitor.concluirFala() }
        compose.waitUntil(5_000) {
            compose.onAllNodesWithText("Sua vez, pode falar").fetchSemanticsNodes().isNotEmpty()
        }
        compose.runOnIdle { assertEquals(2, reconhecedor.inicios) }
    }

    @Test fun editarDuranteContagemDoModoMaosLivresCancelaEnvioEAbreTecladoComTexto() {
        val reconhecedor = ReconhecedorFalso()
        val arquivo = ArquivoEmMemoria()
        compose.setContent {
            TelaConversa(
                caso = caso(),
                inicial = sessao(),
                cliente = ClienteSimulado(),
                arquivo = arquivo,
                onSessao = {},
                onAvaliar = {},
                onVoltar = {},
                reconhecedorVoz = reconhecedor,
                leitorVoz = LeitorFalso(),
                consentimentoVozInicial = true,
                permissaoAudioInicial = true,
                duracaoContagemEnvioMs = 2_000L,
            )
        }
        compose.onNodeWithContentDescription("Modo mãos livres").performClick()
        compose.runOnIdle {
            reconhecedor.emitirFinal("Desconto de dez por cento")
            reconhecedor.encerrar()
        }
        compose.onNodeWithText("Enviando em 2s").assertIsDisplayed()
        compose.onNodeWithText("Editar").performClick()

        compose.onNodeWithText("Sua fala").assertIsDisplayed()
        compose.onNodeWithText("Desconto de dez por cento").assertIsDisplayed()
        compose.runOnIdle { assertNull(arquivo.sessao) }
    }

    @Test fun interromperEFalarParaLeituraEAbreMicrofoneImediatamente() {
        val reconhecedor = ReconhecedorFalso()
        val leitor = LeitorFalso()
        val arquivo = ArquivoEmMemoria()
        compose.setContent {
            TelaConversa(
                caso = caso(),
                inicial = sessao(),
                cliente = ClienteSimulado(),
                arquivo = arquivo,
                onSessao = {},
                onAvaliar = {},
                onVoltar = {},
                reconhecedorVoz = reconhecedor,
                leitorVoz = leitor,
                consentimentoVozInicial = true,
                permissaoAudioInicial = true,
                duracaoContagemEnvioMs = 50L,
            )
        }
        compose.onNodeWithContentDescription("Modo mãos livres").performClick()
        compose.runOnIdle {
            reconhecedor.emitirFinal("Como está o caixa?")
            reconhecedor.encerrar()
        }
        compose.waitUntil(5_000) {
            compose.onAllNodesWithText("Ana está falando").fetchSemanticsNodes().isNotEmpty()
        }
        val paradasAntes = leitor.paradas
        val iniciosAntes = reconhecedor.inicios
        compose.onNodeWithText("Interromper e falar").performClick()

        compose.onNodeWithText("Sua vez, pode falar").assertIsDisplayed()
        compose.runOnIdle {
            assertTrue(leitor.paradas > paradasAntes)
            assertEquals(iniciosAntes + 1, reconhecedor.inicios)
        }
    }

    @Test fun onStopPausaModoMaosLivresSemPerderRascunho() {
        val reconhecedor = ReconhecedorFalso()
        val dono = DonoCicloFalso()
        compose.setContent {
            CompositionLocalProvider(LocalLifecycleOwner provides dono) {
                TelaConversa(
                    caso = caso(),
                    inicial = sessao(),
                    cliente = ClienteSimulado(),
                    arquivo = ArquivoEmMemoria(),
                    onSessao = {},
                    onAvaliar = {},
                    onVoltar = {},
                    reconhecedorVoz = reconhecedor,
                    leitorVoz = LeitorFalso(),
                    consentimentoVozInicial = true,
                    permissaoAudioInicial = true,
                )
            }
        }
        compose.onNodeWithContentDescription("Modo mãos livres").performClick()
        compose.runOnIdle { reconhecedor.emitirParcial("Proposta com prazo de 30 dias") }
        compose.onNodeWithText("Sua vez, pode falar").assertIsDisplayed()

        compose.runOnIdle { dono.registro.currentState = Lifecycle.State.CREATED }
        compose.runOnIdle { dono.registro.currentState = Lifecycle.State.RESUMED }

        compose.onNodeWithText("Pausado").assertIsDisplayed()
        compose.onNodeWithText("Proposta com prazo de 30 dias").assertIsDisplayed()
        compose.onNodeWithText("Retomar").assertIsDisplayed()
    }

    @Test fun maosLivresSemAnimacoesExpoeEstadoPorTextoEBotoesNoTalkBack() {
        val reconhecedor = ReconhecedorFalso()
        val leitor = LeitorFalso()
        compose.setContent {
            CompositionLocalProvider(LocalAnimacoes provides false) {
                TelaConversa(
                    caso = caso(),
                    inicial = sessao(),
                    cliente = ClienteSimulado(),
                    arquivo = ArquivoEmMemoria(),
                    onSessao = {},
                    onAvaliar = {},
                    onVoltar = {},
                    reconhecedorVoz = reconhecedor,
                    leitorVoz = leitor,
                    consentimentoVozInicial = true,
                    permissaoAudioInicial = true,
                    duracaoContagemEnvioMs = 50L,
                )
            }
        }
        compose.onNodeWithContentDescription("Modo mãos livres").performClick()
        compose.runOnIdle {
            reconhecedor.emitirFinal("Como está o caixa?")
            reconhecedor.encerrar()
        }
        compose.waitUntil(5_000) {
            compose.onAllNodesWithText("Ana está falando").fetchSemanticsNodes().isNotEmpty()
        }
        val estadoNode = compose.onNodeWithText("Ana está falando").fetchSemanticsNode()
        assertEquals(LiveRegionMode.Polite, estadoNode.config.getOrNull(SemanticsProperties.LiveRegion))
        compose.onNodeWithContentDescription("Sair do modo mãos livres").assertIsDisplayed().assertHeightIsAtLeast(48.dp)
        compose.onNodeWithText("Interromper e falar").assertIsDisplayed().assertHeightIsAtLeast(48.dp)
        compose.onNodeWithText("Pausar").assertIsDisplayed().assertHeightIsAtLeast(48.dp)
        compose.onNodeWithText("Teclado").assertIsDisplayed().assertHeightIsAtLeast(48.dp)
    }

    @Test fun atingirLimiteDeFalasNoModoMaosLivresEncerraLoopEMostraVerAvaliacao() {
        val reconhecedor = ReconhecedorFalso()
        val resposta = CompletableDeferred<TurnoCliente>()
        compose.setContent {
            TelaConversa(
                caso = caso(),
                inicial = sessao(),
                cliente = ClienteSuspenso(limiteFalas = 1, resposta = resposta),
                arquivo = ArquivoEmMemoria(),
                onSessao = {},
                onAvaliar = {},
                onVoltar = {},
                reconhecedorVoz = reconhecedor,
                leitorVoz = LeitorFalso(),
                consentimentoVozInicial = true,
                permissaoAudioInicial = true,
                duracaoContagemEnvioMs = 50L,
            )
        }
        compose.onNodeWithContentDescription("Modo mãos livres").performClick()
        compose.runOnIdle {
            reconhecedor.emitirFinal("Última proposta")
            reconhecedor.encerrar()
        }
        compose.waitUntil(5_000) {
            compose.onAllNodesWithText("Ana está pensando").fetchSemanticsNodes().isNotEmpty()
        }
        resposta.complete(TurnoCliente("Fechado.", emptyList(), "neutro"))
        compose.waitUntil(5_000) {
            compose.onAllNodesWithText("Ver avaliação").fetchSemanticsNodes().isNotEmpty()
        }
        compose.onNodeWithText("Ver avaliação").assertIsDisplayed()
        compose.onNodeWithText("Sua vez, pode falar").assertDoesNotExist()
    }

    private fun sessao() =
        SessaoConversa(
            "sessao",
            "caso",
            PersonaCliente("Ana", 40, "Sócia", "prudente", "direta", emptyList(), emptyList(), emptyList(), "promessa"),
            criadaEm = 1,
            atualizadaEm = 1,
        )

    private fun caso(fatosOcultos: List<FatoOculto> = emptyList()) =
        Caso(
            "caso",
            Empresa(
                "Fictícia",
                "Fictícia LTDA",
                "serviços",
                "Cidade/BR",
                2000,
                5,
                "Empresa fictícia",
            ),
            Nivel.INICIANTE,
            false,
            Pedido(
                "capital",
                1000,
                12,
                "caixa",
                0,
            ),
            Dre("2025", 10000, 0, 10000, 5000, 2000, 3000, 0, 0, 3000),
            Balanco("2025", 1, 1, 2, 1, 0, 1, 2, 30, 20, 0),
            FluxoCaixa(
                "2025",
                3000,
                0,
                0,
            ),
            emptyList(),
            emptyList(),
            emptyList(),
            fatosOcultos,
            1,
        )
}
