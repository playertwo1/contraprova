package contraprova.analise

import androidx.activity.ComponentActivity
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsOff
import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.assertIsToggleable
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasStateDescription
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isDialog
import androidx.compose.ui.test.isHeading
import androidx.compose.ui.test.junit4.StateRestorationTester
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.unit.dp
import androidx.test.espresso.Espresso
import contraprova.caso.*
import contraprova.ia.ErroIa
import contraprova.ia.TipoErroIa
import kotlinx.coroutines.CompletableDeferred
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Rule
import org.junit.Test
import java.util.concurrent.atomic.AtomicInteger
import java.util.concurrent.atomic.AtomicReference

class TelaAnaliseComposeTest {
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()

    @Test fun sessaoConcluidaSemAvaliacaoSeRecuperaEAbreMapaComUltimaVersaoSalva() {
        val salva =
            SessaoAnalise(
                "sessao-ficticia",
                "caso-ficticio",
                etapa = Etapa.CONCLUIDA,
                criadaEm = 1,
                atualizadaEm = 10,
            )
        val arquivo = ArquivoMemoria(salva)
        val recebidaNoMapa = AtomicReference<SessaoAnalise?>()
        val avaliadorFalso =
            object : Avaliador {
                override suspend fun avaliar(
                    caso: Caso,
                    sessao: SessaoAnalise,
                ) = Avaliacao(
                    emptyList(),
                    76,
                    listOf("Observação simulada"),
                    listOf("Inferência simulada"),
                    listOf("Dado desconhecido"),
                    listOf("Desfecho alternativo"),
                    20,
                )
            }

        compose.setContent {
            TelaAnalise(
                caso = casoFicticio(),
                inicial = salva,
                investigador =
                    object : Investigador {
                        override suspend fun perguntar(
                            caso: Caso,
                            sessao: SessaoAnalise,
                            texto: String,
                        ) = error("Não esperado neste fluxo")

                        override fun sugestoes(
                            caso: Caso,
                            sessao: SessaoAnalise,
                        ) = emptyList<String>()
                    },
                arquivo = arquivo,
                arquivoCasos = CasosVazios,
                contraditor =
                    object : Contraditor {
                        override suspend fun gerar(
                            caso: Caso,
                            sessao: SessaoAnalise,
                        ): Contraprova = error("Não esperado neste fluxo")
                    },
                avaliador = avaliadorFalso,
                onDossie = {},
                onInicio = {},
                onMapaPontosCegos = { recebidaNoMapa.set(it) },
            )
        }

        compose.waitUntil(10_000) { arquivo.sessao?.avaliacao?.total == 76 }
        compose.onNodeWithContentDescription("Pontuação total: 76 de 100").assertIsDisplayed()
        compose.onNodeWithText("Pontos cegos").performClick()
        compose.waitUntil(10_000) { recebidaNoMapa.get() != null }

        val enviada = recebidaNoMapa.get()
        assertNotNull(enviada)
        assertEquals(76, enviada?.avaliacao?.total)
        assertEquals(Etapa.CONCLUIDA, enviada?.etapa)
        assertEquals(enviada, arquivo.sessao)
    }

    @Test fun falhaDaAvaliacaoNaoHabilitaConcluirEReabrirTentaDeNovo() {
        val salva =
            SessaoAnalise(
                "sessao-ficticia",
                "caso-ficticio",
                etapa = Etapa.RESULTADO,
                criadaEm = 1,
                atualizadaEm = 10,
            )
        val arquivo = ArquivoMemoria(salva)
        val chamadas = AtomicInteger()
        val voltasAoDossie = AtomicInteger()
        val aberta = mutableStateOf(true)
        val avaliadorComFalhaNaPrimeira =
            object : Avaliador {
                override suspend fun avaliar(
                    caso: Caso,
                    sessao: SessaoAnalise,
                ): Avaliacao {
                    if (chamadas.incrementAndGet() ==
                        1
                    ) {
                        throw ErroIa("Falha simulada da avaliação.", TipoErroIa.OUTRO)
                    }
                    return Avaliacao(
                        emptyList(),
                        76,
                        listOf("Observação simulada"),
                        listOf("Inferência simulada"),
                        listOf("Dado desconhecido"),
                        listOf("Desfecho alternativo"),
                        20,
                    )
                }
            }

        compose.setContent {
            if (aberta.value) {
                TelaAnalise(
                    caso = casoFicticio(),
                    inicial = salva,
                    investigador = investigadorNaoEsperado(),
                    arquivo = arquivo,
                    arquivoCasos = CasosVazios,
                    contraditor = contraditorNaoEsperado(),
                    avaliador = avaliadorComFalhaNaPrimeira,
                    onDossie = {
                        voltasAoDossie.incrementAndGet()
                        aberta.value = false
                    },
                    onInicio = {},
                )
            }
        }

        compose.waitUntil(10_000) { chamadas.get() == 1 }
        compose.waitUntil(10_000) {
            compose
                .onAllNodesWithText(
                    "Falha simulada da avaliação.",
                    substring = true,
                ).fetchSemanticsNodes()
                .isNotEmpty()
        }
        compose.onNodeWithText("Concluir").assertDoesNotExist()
        compose.onNodeWithText("Pontos cegos").assertDoesNotExist()
        assertEquals(null, arquivo.sessao?.avaliacao)

        compose.onNodeWithContentDescription("Voltar").performClick()
        assertEquals(1, voltasAoDossie.get())

        compose.runOnIdle { aberta.value = true }
        compose.waitUntil(10_000) { chamadas.get() == 2 }
        compose.waitUntil(10_000) { arquivo.sessao?.avaliacao?.total == 76 }
        compose.onNodeWithContentDescription("Pontuação total: 76 de 100").assertIsDisplayed()
        compose.onNodeWithText("Concluir").performScrollTo().assertIsEnabled()
    }

    @Test fun cancelarEdicaoPreservaNotaOriginalEEditarESalvarSubstituiMesmoId() {
        val original = Nota("nota-ficticia-1", TipoNota.HIPOTESE, "Texto original", emptyList(), 1)
        val salva =
            SessaoAnalise(
                "sessao-ficticia",
                "caso-ficticio",
                etapa = Etapa.HIPOTESES,
                notas = listOf(original),
                criadaEm = 1,
                atualizadaEm = 10,
            )
        val arquivo = ArquivoMemoria(salva)

        compose.setContent {
            TelaAnalise(
                caso = casoFicticio(),
                inicial = salva,
                investigador = investigadorNaoEsperado(),
                arquivo = arquivo,
                arquivoCasos = CasosVazios,
                contraditor = contraditorNaoEsperado(),
                avaliador = avaliadorNaoEsperado(),
                onDossie = {},
                onInicio = {},
            )
        }
        compose.waitUntil(10_000) {
            compose
                .onAllNodesWithText(
                    "Hipóteses e contradições",
                ).fetchSemanticsNodes()
                .isNotEmpty()
        }

        // Cancelar: o texto original permanece e nada é gravado.
        compose.onNodeWithText("Editar").performClick()
        compose.onNodeWithText("Salvar alteração").assertIsDisplayed()
        compose
            .onNode(
                hasSetTextAction() and hasText("Texto original"),
            ).performTextReplacement("Texto descartado")
        recolherTeclado()
        compose.onNodeWithText("Cancelar edição").performClick()

        compose.onNodeWithText("Adicionar anotação").assertIsDisplayed()
        compose.onNodeWithText("Texto original").assertIsDisplayed()
        compose.onNodeWithText("Texto descartado").assertDoesNotExist()
        assertEquals(salva, arquivo.sessao)

        // Editar e salvar: substitui a nota mantendo o mesmo ID.
        compose.onNodeWithText("Editar").performClick()
        compose
            .onNode(
                hasSetTextAction() and hasText("Texto original"),
            ).performTextReplacement("Texto alterado")
        recolherTeclado()
        compose.onNodeWithText("Salvar alteração").performClick()
        compose.waitUntil(10_000) {
            arquivo.sessao
                ?.notas
                ?.firstOrNull()
                ?.texto == "Texto alterado"
        }

        val notas = arquivo.sessao?.notas.orEmpty()
        assertEquals(1, notas.size)
        assertEquals("nota-ficticia-1", notas.single().id)
        assertEquals(TipoNota.HIPOTESE, notas.single().tipo)
        compose.onNodeWithText("Adicionar anotação").assertIsDisplayed()
        compose.onNodeWithText("Texto alterado").assertIsDisplayed()
        compose.onNodeWithText("Perguntas relacionadas").assertDoesNotExist()
    }

    @Test fun dossieNoCabecalhoAbreFolhaEPreservaRascunhoNaEtapaHipoteses() {
        val salva =
            SessaoAnalise(
                "sessao-folha",
                "caso-ficticio",
                etapa = Etapa.HIPOTESES,
                criadaEm = 1,
                atualizadaEm = 10,
            )
        val arquivo = ArquivoMemoria(salva)

        compose.setContent {
            TelaAnalise(
                caso = casoFicticio(),
                inicial = salva,
                investigador = investigadorNaoEsperado(),
                arquivo = arquivo,
                arquivoCasos = CasosVazios,
                contraditor = contraditorNaoEsperado(),
                avaliador = avaliadorNaoEsperado(),
                onDossie = {},
                onInicio = {},
            )
        }

        compose.waitUntil(10_000) {
            compose.onAllNodesWithText("Hipóteses e contradições").fetchSemanticsNodes().isNotEmpty()
        }
        compose
            .onNode(
                hasContentDescription("Progresso da análise: 40 por cento"),
            ).assertIsDisplayed()
        compose
            .onNode(
                hasSetTextAction() and hasText("Anotação"),
            ).performTextInput("Rascunho preservado")
        compose.onNodeWithContentDescription("Abrir dossiê").performClick()

        compose.onNodeWithText("Dossiê do caso").assertIsDisplayed()
        compose.onNodeWithText("Abrir dossiê completo").performScrollTo().assertIsDisplayed()
        compose.onNodeWithText("Rascunho preservado").assertExists()
    }

    @Test fun cabecalhoSoDizSalvoDepoisDeAdicionarAAnotacao() {
        val salva =
            SessaoAnalise("sessao-nota", "caso-ficticio", etapa = Etapa.HIPOTESES, criadaEm = 1, atualizadaEm = 10)
        compose.setContent {
            TelaAnalise(
                caso = casoFicticio(),
                inicial = salva,
                investigador = investigadorNaoEsperado(),
                arquivo = ArquivoMemoria(salva),
                arquivoCasos = CasosVazios,
                contraditor = contraditorNaoEsperado(),
                avaliador = avaliadorNaoEsperado(),
                onDossie = {},
                onInicio = {},
            )
        }
        compose.waitUntil(10_000) { compose.onAllNodes(hasStateDescription("Salvo")).fetchSemanticsNodes().isNotEmpty() }

        compose.onNode(hasSetTextAction() and hasText("Anotação")).performTextInput("Estoque parado")
        compose.onNode(hasText("Anotação ainda não salva", substring = true)).assertIsDisplayed()
        compose.onNode(hasStateDescription("Salvo")).assertDoesNotExist()

        compose.onNodeWithText("Adicionar anotação").performScrollTo().performClick()
        compose.waitUntil(5_000) { compose.onAllNodes(hasStateDescription("Salvo")).fetchSemanticsNodes().isNotEmpty() }
    }

    @Test fun voltarDuranteInvestigacaoAtivaCancelaSemSairParaDossie() {
        val salva =
            SessaoAnalise(
                "sessao-cancela",
                "caso-ficticio",
                etapa = Etapa.INVESTIGACAO,
                criadaEm = 1,
                atualizadaEm = 10,
            )
        val arquivo = ArquivoMemoria(salva)
        val voltasDossie = AtomicInteger()
        val suspenso = CompletableDeferred<Pergunta>()
        val investigadorSuspenso =
            object : Investigador {
                override suspend fun perguntar(
                    caso: Caso,
                    sessao: SessaoAnalise,
                    texto: String,
                ): Pergunta = suspenso.await()

                override fun sugestoes(
                    caso: Caso,
                    sessao: SessaoAnalise,
                ) = emptyList<String>()
            }

        compose.setContent {
            TelaAnalise(
                caso = casoFicticio(),
                inicial = salva,
                investigador = investigadorSuspenso,
                arquivo = arquivo,
                arquivoCasos = CasosVazios,
                contraditor = contraditorNaoEsperado(),
                avaliador = avaliadorNaoEsperado(),
                onDossie = {
                    voltasDossie.incrementAndGet()
                },
                onInicio = {},
            )
        }

        compose.waitUntil(10_000) {
            compose.onAllNodesWithText("Investigar").fetchSemanticsNodes().isNotEmpty()
        }
        compose
            .onNode(
                hasSetTextAction() and hasText("Pergunte sobre o caso"),
            ).performTextInput("Como está o fluxo?")
        compose.onNodeWithContentDescription("Enviar pergunta").performClick()
        compose.waitUntil(5_000) {
            compose.onAllNodesWithText("Investigando…").fetchSemanticsNodes().isNotEmpty()
        }

        compose.onNodeWithContentDescription("Voltar").performClick()
        compose.waitUntil(5_000) {
            compose.onAllNodesWithText("Investigando…").fetchSemanticsNodes().isEmpty()
        }
        compose.onNodeWithContentDescription("Enviar pergunta").assertIsEnabled()
        assertEquals(0, voltasDossie.get())
    }

    @Test fun seguirParaDecisaoComNotaEmRascunhoPedeConfirmacaoESalvaQuandoEscolhido() {
        val salva =
            SessaoAnalise(
                "sessao-rascunho-nota",
                "caso-ficticio",
                etapa = Etapa.HIPOTESES,
                criadaEm = 1,
                atualizadaEm = 10,
            )
        val arquivo = ArquivoMemoria(salva)

        compose.setContent {
            TelaAnalise(
                caso = casoFicticio(),
                inicial = salva,
                investigador = investigadorNaoEsperado(),
                arquivo = arquivo,
                arquivoCasos = CasosVazios,
                contraditor = contraditorNaoEsperado(),
                avaliador = avaliadorNaoEsperado(),
                onDossie = {},
                onInicio = {},
            )
        }

        compose.waitUntil(10_000) {
            compose.onAllNodesWithText("Hipóteses e contradições").fetchSemanticsNodes().isNotEmpty()
        }
        compose.onNode(hasSetTextAction() and hasText("Anotação")).performTextInput("Margem comprimida")
        recolherTeclado()
        compose.onNodeWithText("Ir para a decisão").performClick()

        compose.onNode(hasText("Anotação ainda não salva") and hasAnyAncestor(isDialog())).assertIsDisplayed()
        compose.onNodeWithText("Continuar editando").performClick()
        compose.onNodeWithText("Hipóteses e contradições").assertIsDisplayed()

        recolherTeclado()
        compose.onNodeWithText("Ir para a decisão").performClick()
        compose.onNodeWithText("Salvar e continuar").performClick()

        compose.waitUntil(10_000) {
            compose.onAllNodesWithText("Decisão").fetchSemanticsNodes().isNotEmpty()
        }
        assertEquals(
            "Margem comprimida",
            arquivo.sessao
                ?.notas
                ?.singleOrNull()
                ?.texto,
        )
    }

    @Test fun concluirDecisaoComCondicaoEmRascunhoPedeConfirmacaoEDescartaQuandoEscolhido() {
        val salva =
            SessaoAnalise(
                "sessao-rascunho-condicao",
                "caso-ficticio",
                etapa = Etapa.DECISAO,
                decisao =
                    Decisao(
                        opcao = OpcaoDecisao.APROVAR_COM_CONDICOES,
                        justificativa = "Fluxo de caixa exige reforço de garantias",
                        condicoes = listOf("Aval dos sócios"),
                        confianca = 60,
                    ),
                criadaEm = 1,
                atualizadaEm = 10,
            )
        val arquivo = ArquivoMemoria(salva)

        compose.setContent {
            TelaAnalise(
                caso = casoFicticio(),
                inicial = salva,
                investigador = investigadorNaoEsperado(),
                arquivo = arquivo,
                arquivoCasos = CasosVazios,
                contraditor =
                    object : Contraditor {
                        override suspend fun gerar(
                            caso: Caso,
                            sessao: SessaoAnalise,
                        ) = Contraprova("Objeção", listOf("P1"), "Fato novo", 20L)
                    },
                avaliador = avaliadorNaoEsperado(),
                onDossie = {},
                onInicio = {},
            )
        }

        compose.waitUntil(10_000) {
            compose.onAllNodesWithText("Decisão").fetchSemanticsNodes().isNotEmpty()
        }
        compose.onNode(hasSetTextAction() and hasText("Condição")).performScrollTo().performTextInput("Trava bancária")
        recolherTeclado()
        compose.onNode(hasText("Condição ainda não salva", substring = true)).assertIsDisplayed()
        compose.onNodeWithText("Concluir decisão").performClick()

        compose.onNodeWithText("Descartar e continuar").performClick()
        compose.waitUntil(10_000) { arquivo.sessao?.etapa == Etapa.CONTRAPROVA }
        assertEquals(listOf("Aval dos sócios"), arquivo.sessao?.decisao?.condicoes)
    }

    @Test fun concluirDecisaoPedeConfirmacaoEContinuarEditandoMantemADecisaoAberta() {
        val salva =
            SessaoAnalise(
                "sessao-confirmar-decisao",
                "caso-ficticio",
                etapa = Etapa.DECISAO,
                decisao =
                    Decisao(
                        opcao = OpcaoDecisao.NEGAR,
                        justificativa = "Fluxo de caixa não cobre a parcela pedida",
                        confianca = 70,
                    ),
                criadaEm = 1,
                atualizadaEm = 10,
            )
        val arquivo = ArquivoMemoria(salva)
        val contraprovas = AtomicInteger()
        val restauracao = StateRestorationTester(compose)

        restauracao.setContent {
            TelaAnalise(
                caso = casoFicticio(),
                inicial = salva,
                investigador = investigadorNaoEsperado(),
                arquivo = arquivo,
                arquivoCasos = CasosVazios,
                contraditor =
                    object : Contraditor {
                        override suspend fun gerar(
                            caso: Caso,
                            sessao: SessaoAnalise,
                        ): Contraprova {
                            contraprovas.incrementAndGet()
                            return Contraprova("Objeção", listOf("P1"), "Fato novo", 20L)
                        }
                    },
                avaliador = avaliadorNaoEsperado(),
                onDossie = {},
                onInicio = {},
            )
        }

        compose.waitUntil(10_000) {
            compose.onAllNodesWithText("Concluir decisão").fetchSemanticsNodes().isNotEmpty()
        }
        compose.onNodeWithText("Concluir decisão").performClick()
        compose.onNodeWithText("Fechar a decisão?").assertIsDisplayed()
        compose.onNodeWithText("Negar. Confiança de 70%.").assertIsDisplayed()

        // Girar a tela não fecha a decisão nem perde a pergunta.
        restauracao.emulateSavedInstanceStateRestore()
        compose.onNodeWithText("Fechar a decisão?").assertIsDisplayed()

        compose.onNodeWithText("Continuar editando").performClick()
        compose.onNodeWithText("Fechar a decisão?").assertDoesNotExist()
        compose.onNodeWithText("Concluir decisão").assertIsDisplayed()
        assertEquals(Etapa.DECISAO, arquivo.sessao?.etapa)
        assertEquals(0, contraprovas.get())

        compose.onNodeWithText("Concluir decisão").performClick()
        compose.onNodeWithText("Fechar decisão").performClick()
        compose.waitUntil(10_000) { arquivo.sessao?.etapa == Etapa.CONTRAPROVA && contraprovas.get() == 1 }
        assertEquals(70, arquivo.sessao?.confiancaAntes)
    }

    @Test fun erroNaContraprovaNaoDisparaNovaChamadaAposRecriacao() {
        val restauracao = StateRestorationTester(compose)
        val chamadas = AtomicInteger()
        val sessao =
            SessaoAnalise(
                "sessao-contraprova-recriacao",
                "caso-ficticio",
                etapa = Etapa.CONTRAPROVA,
                criadaEm = 1,
                atualizadaEm = 10,
            )
        val contraditor =
            object : Contraditor {
                override suspend fun gerar(
                    caso: Caso,
                    sessao: SessaoAnalise,
                ): Contraprova {
                    chamadas.incrementAndGet()
                    throw ErroIa("Falha temporária na contraprova", TipoErroIa.SEM_INTERNET)
                }
            }

        val modelo = AnaliseViewModel(ArquivoMemoria(sessao), sessao)

        restauracao.setContent {
            TelaContraprova(
                caso = casoFicticio(),
                sessao = sessao,
                contraditor = contraditor,
                onSessao = {},
                onResposta = {},
                onInicio = {},
                modelo = modelo,
            )
        }

        compose.waitUntil(10_000) {
            compose
                .onAllNodesWithText("Falha temporária na contraprova", substring = true)
                .fetchSemanticsNodes()
                .isNotEmpty()
        }
        assertEquals(1, chamadas.get())

        restauracao.emulateSavedInstanceStateRestore()
        compose.waitForIdle()
        assertEquals(1, chamadas.get())
    }

    @Test fun investigacaoComPerguntaNaoEnviadaAtualizaCabecalhoEProtegeSaidaEAvanco() {
        val salva =
            SessaoAnalise(
                "sessao-pergunta-rascunho",
                "caso-ficticio",
                etapa = Etapa.INVESTIGACAO,
                criadaEm = 1,
                atualizadaEm = 10,
            )
        val arquivo = ArquivoMemoria(salva)
        val voltasDossie = AtomicInteger()

        compose.setContent {
            TelaAnalise(
                caso = casoFicticio(),
                inicial = salva,
                investigador = investigadorNaoEsperado(),
                arquivo = arquivo,
                arquivoCasos = CasosVazios,
                contraditor = contraditorNaoEsperado(),
                avaliador = avaliadorNaoEsperado(),
                onDossie = { voltasDossie.incrementAndGet() },
                onInicio = {},
            )
        }

        compose.waitUntil(10_000) {
            compose.onAllNodesWithText("Investigar").fetchSemanticsNodes().isNotEmpty()
        }
        compose.onNode(hasStateDescription("Salvo")).assertIsDisplayed()

        // Sem pergunta digitada, voltar vai direto ao dossiê sem diálogo.
        compose.onNodeWithContentDescription("Voltar").performClick()
        assertEquals(1, voltasDossie.get())

        // Ao digitar uma pergunta, o cabeçalho indica rascunho não enviado.
        compose
            .onNode(hasSetTextAction() and hasText("Pergunte sobre o caso"))
            .performTextInput("Qual o prazo médio de recebimento?")
        compose.onNode(hasText("Pergunta ainda não enviada", substring = true)).assertIsDisplayed()
        compose.onNode(hasStateDescription("Salvo")).assertDoesNotExist()

        // Voltar com pergunta aberta pede confirmação; continuar editando permanece na etapa.
        compose.onNodeWithContentDescription("Voltar").performClick()
        compose.onNode(hasText("Pergunta ainda não enviada") and hasAnyAncestor(isDialog())).assertIsDisplayed()
        compose.onNodeWithText("Continuar editando").performClick()
        assertEquals(1, voltasDossie.get())
        compose.onNodeWithText("Investigar").assertIsDisplayed()

        // Seguir para hipóteses com pergunta não enviada pede confirmação; descartar limpa e avança.
        compose.onNodeWithText("Já tenho o que preciso, seguir").performClick()
        compose.onNode(hasText("Pergunta ainda não enviada") and hasAnyAncestor(isDialog())).assertIsDisplayed()
        compose.onNodeWithText("Descartar e continuar").performClick()

        compose.waitUntil(10_000) {
            compose.onAllNodesWithText("Hipóteses e contradições").fetchSemanticsNodes().isNotEmpty()
        }
        assertEquals(Etapa.HIPOTESES, arquivo.sessao?.etapa)
    }

    @Test fun investigacaoVoltarEDescartarLimpaPerguntaEVaiParaDossie() {
        val salva =
            SessaoAnalise(
                "sessao-pergunta-descartar-voltar",
                "caso-ficticio",
                etapa = Etapa.INVESTIGACAO,
                criadaEm = 1,
                atualizadaEm = 10,
            )
        val voltasDossie = AtomicInteger()

        compose.setContent {
            TelaAnalise(
                caso = casoFicticio(),
                inicial = salva,
                investigador = investigadorNaoEsperado(),
                arquivo = ArquivoMemoria(salva),
                arquivoCasos = CasosVazios,
                contraditor = contraditorNaoEsperado(),
                avaliador = avaliadorNaoEsperado(),
                onDossie = { voltasDossie.incrementAndGet() },
                onInicio = {},
            )
        }

        compose.waitUntil(10_000) {
            compose.onAllNodesWithText("Investigar").fetchSemanticsNodes().isNotEmpty()
        }
        compose
            .onNode(hasSetTextAction() and hasText("Pergunte sobre o caso"))
            .performTextInput("Os sócios oferecem aval?")
        compose.onNodeWithContentDescription("Voltar").performClick()
        compose.onNodeWithText("Descartar e sair").performClick()

        assertEquals(1, voltasDossie.get())
        compose.onNode(hasStateDescription("Salvo")).assertIsDisplayed()
    }

    @Test fun contraprovaLimpaSaiDiretoEMasComRascunhoPedeConfirmacaoEAtualizaCabecalho() {
        val sessao =
            SessaoAnalise(
                id = "sessao-contraprova-guarda",
                casoId = "caso-ficticio",
                etapa = Etapa.CONTRAPROVA,
                decisao =
                    Decisao(
                        opcao = OpcaoDecisao.APROVAR,
                        justificativa = "Justificativa fictícia com mais de trinta caracteres.",
                        confianca = 65,
                    ),
                contraprova =
                    Contraprova(
                        teseOposta = "A concentração de receita eleva o risco de fluxo de caixa.",
                        argumentos = listOf("Dois contratos representam 42% da receita."),
                        fatoNovo = "Renegociação prevista no próximo trimestre.",
                        geradaEm = 20L,
                    ),
                criadaEm = 1,
                atualizadaEm = 10,
            )
        val saidas = AtomicInteger()
        val modelo = AnaliseViewModel(ArquivoMemoria(sessao), sessao)

        compose.setContent {
            TelaContraprova(
                caso = casoFicticio(),
                sessao = sessao,
                contraditor = contraditorNaoEsperado(),
                onSessao = {},
                onResposta = {},
                onInicio = { saidas.incrementAndGet() },
                modelo = modelo,
            )
        }

        compose.onNode(hasContentDescription("Progresso da análise: 80 por cento")).assertIsDisplayed()
        compose.onNode(hasStateDescription("Salvo")).assertIsDisplayed()

        // Sem edições, voltar chama onInicio diretamente sem diálogo.
        compose.onNodeWithContentDescription("Voltar").performClick()
        assertEquals(1, saidas.get())
        compose.onNodeWithText("Sair sem enviar a resposta?").assertDoesNotExist()

        // Entra na tela de resposta, digita rascunho e volta para a contraprova.
        compose.onNodeWithText("Responder").performClick()
        compose
            .onNode(hasSetTextAction() and hasText("Seu argumento (mínimo 30 caracteres)"))
            .performScrollTo()
            .performTextInput("Os contratos principais possuem cláusula de reajuste.")
        compose.onNode(hasStateDescription("Rascunho não enviado")).assertIsDisplayed()
        compose.onNodeWithContentDescription("Voltar").performClick()
        compose.onNodeWithText("Responder").assertIsDisplayed()

        // Voltar da contraprova com rascunho abre o diálogo de confirmação; "Continuar editando" mantém na tela.
        compose.onNodeWithContentDescription("Voltar").performClick()
        compose.onNode(hasText("Sair sem enviar a resposta?") and hasAnyAncestor(isDialog())).assertIsDisplayed()
        compose.onNodeWithText("Continuar editando").performClick()
        assertEquals(1, saidas.get())
        compose.onNodeWithText("Sair sem enviar a resposta?").assertDoesNotExist()

        // Confirmar "Descartar e sair" aciona onInicio.
        compose.onNodeWithContentDescription("Voltar").performClick()
        compose.onNodeWithText("Descartar e sair").performClick()
        assertEquals(2, saidas.get())
    }

    @Test fun investigacaoAtivaEErroSobrevivemRecriacaoSemDuplicarChamada() {
        val restauracao = StateRestorationTester(compose)
        val salva =
            SessaoAnalise(
                "sessao-investigacao-recriacao",
                "caso-ficticio",
                etapa = Etapa.INVESTIGACAO,
                criadaEm = 1,
                atualizadaEm = 10,
            )
        val arquivo = ArquivoMemoria(salva)
        val chamadas = AtomicInteger()
        val bloqueio = CompletableDeferred<Pergunta>()
        val investigador =
            object : Investigador {
                override suspend fun perguntar(
                    caso: Caso,
                    sessao: SessaoAnalise,
                    texto: String,
                ): Pergunta {
                    val chamada = chamadas.incrementAndGet()
                    if (chamada == 1) return bloqueio.await()
                    throw ErroIa("Falha temporária na investigação", TipoErroIa.SEM_INTERNET)
                }

                override fun sugestoes(
                    caso: Caso,
                    sessao: SessaoAnalise,
                ) = emptyList<String>()
            }

        restauracao.setContent {
            TelaAnalise(
                caso = casoFicticio(),
                inicial = salva,
                investigador = investigador,
                arquivo = arquivo,
                arquivoCasos = CasosVazios,
                contraditor = contraditorNaoEsperado(),
                avaliador = avaliadorNaoEsperado(),
                onDossie = {},
                onInicio = {},
            )
        }

        compose.waitUntil(10_000) {
            compose.onAllNodesWithText("Investigar").fetchSemanticsNodes().isNotEmpty()
        }
        compose
            .onNode(hasSetTextAction() and hasText("Pergunte sobre o caso"))
            .performTextInput("Como está o fluxo de caixa?")
        compose.onNodeWithContentDescription("Enviar pergunta").performClick()
        compose.waitUntil(5_000) {
            compose.onAllNodesWithText("Investigando…").fetchSemanticsNodes().isNotEmpty()
        }
        assertEquals(1, chamadas.get())

        // Recriação durante chamada ativa mantém execução no ViewModel sem duplicar.
        restauracao.emulateSavedInstanceStateRestore()
        compose.waitUntil(10_000) {
            compose.onAllNodesWithText("Investigando…").fetchSemanticsNodes().isNotEmpty()
        }
        assertEquals(1, chamadas.get())

        bloqueio.complete(
            Pergunta(
                id = "p-rotacao",
                texto = "Como está o fluxo de caixa?",
                resposta = "O caixa ficou positivo após ajuste de estoque.",
                fatosLiberados = emptyList(),
                feitaEm = 30L,
            ),
        )
        compose.waitUntil(10_000) {
            compose
                .onAllNodesWithText("O caixa ficou positivo após ajuste de estoque.")
                .fetchSemanticsNodes()
                .isNotEmpty()
        }
        assertEquals(1, chamadas.get())
        compose.onNode(hasStateDescription("Salvo")).assertIsDisplayed()

        // Erro da investigação também sobrevive à recriação sem disparar nova chamada.
        compose
            .onNode(hasSetTextAction() and hasText("Pergunte sobre o caso"))
            .performTextInput("Há atraso com fornecedores?")
        compose.onNodeWithContentDescription("Enviar pergunta").performClick()
        compose.waitUntil(10_000) {
            compose
                .onAllNodesWithText("Falha temporária na investigação", substring = true)
                .fetchSemanticsNodes()
                .isNotEmpty()
        }
        assertEquals(2, chamadas.get())

        restauracao.emulateSavedInstanceStateRestore()
        compose.waitUntil(10_000) {
            compose
                .onAllNodesWithText("Falha temporária na investigação", substring = true)
                .fetchSemanticsNodes()
                .isNotEmpty()
        }
        assertEquals(2, chamadas.get())
        compose.onNodeWithText("Há atraso com fornecedores?").assertExists()
    }

    @Test fun perguntaEscritaDuranteAEsperaContinuaNoCampo() {
        val salva = SessaoAnalise("sessao-proxima-pergunta", "caso-ficticio", criadaEm = 1, atualizadaEm = 10)
        val resposta = CompletableDeferred<Pergunta>()
        val investigador =
            object : Investigador {
                override suspend fun perguntar(
                    caso: Caso,
                    sessao: SessaoAnalise,
                    texto: String,
                ) = resposta.await()

                override fun sugestoes(
                    caso: Caso,
                    sessao: SessaoAnalise,
                ) = emptyList<String>()
            }
        compose.setContent {
            TelaAnalise(
                caso = casoFicticio(),
                inicial = salva,
                investigador = investigador,
                arquivo = ArquivoMemoria(salva),
                arquivoCasos = CasosVazios,
                contraditor = contraditorNaoEsperado(),
                avaliador = avaliadorNaoEsperado(),
                onDossie = {},
                onInicio = {},
            )
        }
        compose.waitUntil(10_000) { compose.onAllNodesWithText("Investigar").fetchSemanticsNodes().isNotEmpty() }
        val campo = compose.onNode(hasSetTextAction() and hasText("Pergunte sobre o caso"))
        campo.performTextInput("Como está o caixa?")
        compose.onNodeWithContentDescription("Enviar pergunta").performClick()
        compose.waitUntil(5_000) { compose.onAllNodesWithText("Investigando…").fetchSemanticsNodes().isNotEmpty() }
        campo.performTextReplacement("E o estoque?")

        resposta.complete(Pergunta("p1", "Como está o caixa?", "O caixa ficou positivo.", emptyList(), 30L))
        compose.waitUntil(10_000) { compose.onAllNodesWithText("O caixa ficou positivo.").fetchSemanticsNodes().isNotEmpty() }

        compose.onNode(hasSetTextAction() and hasText("E o estoque?")).assertExists()
    }

    @Test fun concluirGuardaAConfiancaMovidaSemRegistrar() {
        val avaliacao = Avaliacao(emptyList(), 82, listOf("Margem estável"), emptyList(), emptyList(), emptyList(), avaliadaEm = 5L)
        val salva =
            SessaoAnalise(
                id = "sessao-confianca-movida",
                casoId = "caso-ficticio",
                etapa = Etapa.RESULTADO,
                decisao = Decisao(OpcaoDecisao.APROVAR, "Margem operacional consistente.", confianca = 50),
                confiancaAntes = 50,
                avaliacao = avaliacao,
                criadaEm = 1,
                atualizadaEm = 10,
            )
        val arquivo = ArquivoMemoria(salva)
        val saidas = AtomicInteger()
        compose.setContent {
            TelaAnalise(
                caso = casoFicticio(),
                inicial = salva,
                investigador = investigadorNaoEsperado(),
                arquivo = arquivo,
                arquivoCasos = CasosVazios,
                contraditor = contraditorNaoEsperado(),
                avaliador = avaliadorNaoEsperado(),
                onDossie = {},
                onInicio = { saidas.incrementAndGet() },
            )
        }
        val controle = hasContentDescription("Confiança depois da contraprova: 50 por cento")
        compose.waitUntil(10_000) { compose.onAllNodes(controle).fetchSemanticsNodes().isNotEmpty() }
        compose.onNode(controle).performSemanticsAction(SemanticsActions.SetProgress) { it(80f) }
        compose.onNodeWithText("Concluir").performScrollTo().performClick()
        compose.waitUntil(10_000) { saidas.get() == 1 }

        assertEquals(80, arquivo.sessao?.confiancaDepois)
        assertEquals(Etapa.CONCLUIDA, arquivo.sessao?.etapa)
    }

    @Test fun folhaDossieSobreviveRecriacaoNaAnalise() {
        val restauracao = StateRestorationTester(compose)
        val salva =
            SessaoAnalise(
                "sessao-dossie-recriacao",
                "caso-ficticio",
                etapa = Etapa.HIPOTESES,
                criadaEm = 1,
                atualizadaEm = 10,
            )

        restauracao.setContent {
            TelaAnalise(
                caso = casoFicticio(),
                inicial = salva,
                investigador = investigadorNaoEsperado(),
                arquivo = ArquivoMemoria(salva),
                arquivoCasos = CasosVazios,
                contraditor = contraditorNaoEsperado(),
                avaliador = avaliadorNaoEsperado(),
                onDossie = {},
                onInicio = {},
            )
        }

        compose.waitUntil(10_000) {
            compose.onAllNodesWithText("Hipóteses e contradições").fetchSemanticsNodes().isNotEmpty()
        }
        compose.onNodeWithContentDescription("Abrir dossiê").assertHeightIsAtLeast(48.dp)
        compose.onNodeWithContentDescription("Abrir dossiê").performClick()
        compose.onNodeWithText("Dossiê do caso").assertIsDisplayed()

        restauracao.emulateSavedInstanceStateRestore()
        compose.waitUntil(10_000) {
            compose.onAllNodesWithText("Dossiê do caso").fetchSemanticsNodes().isNotEmpty()
        }
    }

    @Test fun resultadoPreservaSliderEFolhaExportacaoAposRecriacao() {
        val restauracao = StateRestorationTester(compose)
        val sessao =
            SessaoAnalise(
                id = "sessao-resultado-recriacao",
                casoId = "caso-ficticio",
                etapa = Etapa.RESULTADO,
                decisao =
                    Decisao(
                        opcao = OpcaoDecisao.APROVAR,
                        justificativa = "Margem operacional consistente nos últimos trimestres.",
                        confianca = 50,
                    ),
                confiancaAntes = 50,
                avaliacao =
                    Avaliacao(
                        criterios = emptyList(),
                        total = 82,
                        observado = listOf("Margem estável"),
                        inferencia = emptyList(),
                        desconhecido = emptyList(),
                        desfechosAlternativos = emptyList(),
                        avaliadaEm = 20L,
                    ),
                criadaEm = 1,
                atualizadaEm = 10,
            )
        val modelo = AnaliseViewModel(ArquivoMemoria(sessao), sessao)

        restauracao.setContent {
            TelaResultado(
                caso = casoFicticio(),
                sessao = sessao,
                avaliador = avaliadorNaoEsperado(),
                onSessao = {},
                onConcluir = {},
                onDossie = {},
                modelo = modelo,
            )
        }

        compose
            .onNode(hasContentDescription("Confiança depois da contraprova: 50 por cento"))
            .performSemanticsAction(SemanticsActions.SetProgress) { it(80f) }
        compose
            .onNode(hasContentDescription("Confiança depois da contraprova: 80 por cento"))
            .assertExists()

        compose.onNodeWithContentDescription("Exportar relatório").performClick()
        compose.waitUntil(10_000) {
            compose.onAllNodesWithText("Seções incluídas").fetchSemanticsNodes().isNotEmpty()
        }

        restauracao.emulateSavedInstanceStateRestore()
        compose.waitUntil(10_000) {
            compose.onAllNodesWithText("Seções incluídas").fetchSemanticsNodes().isNotEmpty()
        }
        compose
            .onNode(hasContentDescription("Confiança depois da contraprova: 80 por cento"))
            .assertExists()
    }

    @Test fun acessibilidadeHipotesesContraprovaEResultadoExpoemSemanticaEsperada() {
        val sessaoHipoteses =
            SessaoAnalise(
                id = "sessao-a11y-hipoteses",
                casoId = "caso-ficticio",
                etapa = Etapa.HIPOTESES,
                perguntas =
                    listOf(
                        Pergunta("p1", "Qual o prazo de recebimento?", "30 dias.", emptyList(), 10L),
                    ),
                criadaEm = 1,
                atualizadaEm = 10,
            )

        compose.setContent {
            TelaAnalise(
                caso = casoFicticio(),
                inicial = sessaoHipoteses,
                investigador = investigadorNaoEsperado(),
                arquivo = ArquivoMemoria(sessaoHipoteses),
                arquivoCasos = CasosVazios,
                contraditor = contraditorNaoEsperado(),
                avaliador = avaliadorNaoEsperado(),
                onDossie = {},
                onInicio = {},
            )
        }

        compose.waitUntil(10_000) {
            compose.onAllNodesWithText("Perguntas relacionadas").fetchSemanticsNodes().isNotEmpty()
        }
        compose.onNodeWithContentDescription("Abrir dossiê").assertHeightIsAtLeast(48.dp)
        compose.onNodeWithText("Perguntas relacionadas").assert(isHeading())
    }

    @Test fun resultadoDetalhesAbremOQueANotaLeuEVoltarDoSistemaFechaAntesDeSair() {
        val sessao =
            SessaoAnalise(
                id = "sessao-detalhes-voltar",
                casoId = "caso-ficticio",
                etapa = Etapa.RESULTADO,
                confiancaAntes = 72,
                confiancaDepois = 64,
                avaliacao =
                    Avaliacao(
                        criterios =
                            listOf(
                                NotaCriterio(
                                    Criterio.CAPACIDADE_PAGAMENTO,
                                    24,
                                    "A cobertura aguenta a parcela nova",
                                    "Bom cálculo de cobertura.",
                                ),
                            ),
                        total = 78,
                        observado = listOf("Cobertura de 1,62x com o pedido"),
                        inferencia = listOf("O desconto do fornecedor paga o juro"),
                        desconhecido = listOf("Quanto custa o crédito por mês"),
                        desfechosAlternativos = listOf("Negar e oferecer limite rotativo"),
                        avaliadaEm = 20L,
                    ),
                criadaEm = 1,
                atualizadaEm = 10,
            )
        val voltasDossie = AtomicInteger()
        val modelo = AnaliseViewModel(ArquivoMemoria(sessao), sessao)

        compose.setContent {
            TelaResultado(
                caso = casoFicticio(),
                sessao = sessao,
                avaliador = avaliadorNaoEsperado(),
                onSessao = {},
                onConcluir = {},
                onDossie = { voltasDossie.incrementAndGet() },
                modelo = modelo,
            )
        }

        compose.onNodeWithText("Detalhes").performClick()
        compose.onNodeWithText("O que a nota leu").assertIsDisplayed()
        compose.onNodeWithText("Cobertura de 1,62x com o pedido").assertIsDisplayed()
        compose.onNodeWithText("O desconto do fornecedor paga o juro").assertIsDisplayed()
        compose.onNodeWithText("Quanto custa o crédito por mês").performScrollTo().assertIsDisplayed()
        compose.onNodeWithText("Negar e oferecer limite rotativo").performScrollTo().assertIsDisplayed()

        // Primeiro Voltar do sistema fecha apenas a seção de detalhes.
        compose.runOnUiThread { compose.activity.onBackPressedDispatcher.onBackPressed() }
        compose.waitForIdle()
        assertEquals(0, voltasDossie.get())
        compose.onNodeWithText("Resultado da análise").assertIsDisplayed()

        // Segundo Voltar do sistema sai para o dossiê.
        compose.runOnUiThread { compose.activity.onBackPressedDispatcher.onBackPressed() }
        compose.waitForIdle()
        assertEquals(1, voltasDossie.get())
    }

    @Test fun sliderDecidirAceitaPassoPorLeitorESemanticaDeConfianca() {
        val salva =
            SessaoAnalise(
                id = "sessao-slider-passo",
                casoId = "caso-ficticio",
                etapa = Etapa.DECISAO,
                decisao = Decisao(opcao = OpcaoDecisao.APROVAR, confianca = 72),
                criadaEm = 1,
                atualizadaEm = 10,
            )
        val arquivo = ArquivoMemoria(salva)

        compose.setContent {
            TelaAnalise(
                caso = casoFicticio(),
                inicial = salva,
                investigador = investigadorNaoEsperado(),
                arquivo = arquivo,
                arquivoCasos = CasosVazios,
                contraditor = contraditorNaoEsperado(),
                avaliador = avaliadorNaoEsperado(),
                onDossie = {},
                onInicio = {},
            )
        }

        compose.waitUntil(10_000) {
            compose.onAllNodesWithText("Decisão").fetchSemanticsNodes().isNotEmpty()
        }
        compose
            .onNode(hasContentDescription("Confiança, 72 por cento"))
            .performSemanticsAction(SemanticsActions.SetProgress) { it(85f) }
        compose
            .onNode(hasContentDescription("Confiança, 85 por cento"))
            .assertIsDisplayed()
    }

    @Test fun contraprovaExibeToggleSemanticaECarregamentoComLiveRegionPolite() {
        val sessaoCarregando =
            SessaoAnalise(
                id = "sessao-a11y-contraprova-load",
                casoId = "caso-ficticio",
                etapa = Etapa.CONTRAPROVA,
                criadaEm = 1,
                atualizadaEm = 10,
            )
        val bloqueio = CompletableDeferred<Contraprova>()
        val modelo = AnaliseViewModel(ArquivoMemoria(sessaoCarregando), sessaoCarregando)
        val contraditor =
            object : Contraditor {
                override suspend fun gerar(
                    caso: Caso,
                    sessao: SessaoAnalise,
                ): Contraprova = bloqueio.await()
            }

        compose.setContent {
            TelaContraprova(
                caso = casoFicticio(),
                sessao = sessaoCarregando,
                contraditor = contraditor,
                onSessao = {},
                onResposta = {},
                onInicio = {},
                modelo = modelo,
            )
        }

        compose.waitUntil(10_000) {
            compose.onAllNodesWithText("Preparando a contraprova…").fetchSemanticsNodes().isNotEmpty()
        }
        compose
            .onNodeWithText("Preparando a contraprova…")
            .assert(SemanticsMatcher.expectValue(SemanticsProperties.LiveRegion, LiveRegionMode.Polite))
        compose.onNodeWithText("Cancelar").assertIsDisplayed()

        bloqueio.complete(
            Contraprova(
                teseOposta = "Risco de concentração.",
                argumentos = listOf("Dois clientes concentram receita."),
                fatoNovo = "Contrato em renegociação.",
                geradaEm = 20L,
            ),
        )
        compose.waitUntil(10_000) {
            compose.onAllNodesWithText("Não tinha pensado nisso").fetchSemanticsNodes().isNotEmpty()
        }
        compose
            .onNodeWithText("Não tinha pensado nisso")
            .assertIsToggleable()
            .assertIsOff()
            .performClick()
            .assertIsOn()
    }

    @Test fun resultadoExibeCarregamentoComLiveRegionPolite() {
        val sessao =
            SessaoAnalise(
                id = "sessao-a11y-resultado-load",
                casoId = "caso-ficticio",
                etapa = Etapa.RESULTADO,
                criadaEm = 1,
                atualizadaEm = 10,
            )
        val bloqueio = CompletableDeferred<Avaliacao>()
        val modelo = AnaliseViewModel(ArquivoMemoria(sessao), sessao)
        val avaliador =
            object : Avaliador {
                override suspend fun avaliar(
                    caso: Caso,
                    sessao: SessaoAnalise,
                ): Avaliacao = bloqueio.await()
            }

        compose.setContent {
            TelaResultado(
                caso = casoFicticio(),
                sessao = sessao,
                avaliador = avaliador,
                onSessao = {},
                onConcluir = {},
                onDossie = {},
                modelo = modelo,
            )
        }

        compose.waitUntil(10_000) {
            compose.onAllNodesWithText("Avaliando sua análise…").fetchSemanticsNodes().isNotEmpty()
        }
        compose
            .onNodeWithText("Avaliando sua análise…")
            .assert(SemanticsMatcher.expectValue(SemanticsProperties.LiveRegion, LiveRegionMode.Polite))
        compose.onNodeWithText("Cancelar").assertIsDisplayed()
        bloqueio.cancel()
    }

    @Test fun fichaDaAnaliseSoFechaDepoisDeGravarANotaEMantemBloqueioAoReabrir() {
        val inicial =
            SessaoAnalise(
                "sessao-ficha",
                "caso-ficticio",
                etapa = Etapa.RESULTADO,
                avaliacao = Avaliacao(emptyList(), 76, emptyList(), emptyList(), emptyList(), emptyList(), 20),
                fichaPendente = true,
                criadaEm = 1,
                atualizadaEm = 10,
            )
        var falhar = true
        val aberta = mutableStateOf(true)
        val memoria = ArquivoMemoria(inicial)
        val arquivo =
            object : ArquivoSessoes by memoria {
                override suspend fun salvar(sessao: SessaoAnalise) {
                    if (falhar) error("sem espaço")
                    memoria.salvar(sessao)
                }
            }
        compose.setContent {
            if (aberta.value) {
                TelaAnalise(
                    caso = casoFicticio(),
                    inicial = inicial,
                    investigador = investigadorNaoEsperado(),
                    arquivo = arquivo,
                    arquivoCasos = CasosVazios,
                    contraditor = contraditorNaoEsperado(),
                    avaliador = avaliadorNaoEsperado(),
                    onDossie = { aberta.value = false },
                    onInicio = {},
                )
            }
        }
        compose.waitUntil(10_000) { compose.onAllNodesWithText("Sua nota primeiro").fetchSemanticsNodes().isNotEmpty() }
        Criterio.entries.forEach { criterio ->
            compose
                .onNodeWithContentDescription("Sua nota em ${criterio.rotulo}")
                .performScrollTo()
                .performSemanticsAction(SemanticsActions.SetProgress) { mudar -> mudar(5f) }
        }
        compose.onNodeWithText("Ver a nota da IA").performClick()

        compose.waitUntil(10_000) { compose.onAllNodesWithText("Não foi possível guardar a sua nota.").fetchSemanticsNodes().isNotEmpty() }
        compose.onNodeWithText("Sua nota primeiro").assertIsDisplayed()

        // Sair para o dossiê e reabrir na mesma atividade não pode revelar a nota da IA.
        compose.onNodeWithContentDescription("Voltar").performClick()
        compose.onNodeWithText("Sair").performClick()
        compose.waitUntil(5_000) { !aberta.value }
        compose.runOnIdle { aberta.value = true }

        compose.waitUntil(10_000) { compose.onAllNodesWithText("Sua nota primeiro").fetchSemanticsNodes().isNotEmpty() }
        compose.onNodeWithContentDescription("Pontuação total: 76 de 100").assertDoesNotExist()

        Criterio.entries.forEach { criterio ->
            compose
                .onNodeWithContentDescription("Sua nota em ${criterio.rotulo}")
                .performScrollTo()
                .performSemanticsAction(SemanticsActions.SetProgress) { mudar -> mudar(5f) }
        }
        falhar = false
        compose.onNodeWithText("Ver a nota da IA").performClick()
        compose.waitUntil(10_000) { compose.onAllNodesWithText("Sua nota primeiro").fetchSemanticsNodes().isEmpty() }
        assertEquals(
            5,
            memoria.sessao
                ?.calibracao
                ?.notas
                ?.get(Criterio.RISCO.name),
        )
        assertEquals(false, memoria.sessao?.fichaPendente)
    }

    /** O teclado move os botões; sem recolhê-lo, o toque pode cair fora do alvo. */
    private fun recolherTeclado() {
        Espresso.closeSoftKeyboard()
        compose.waitForIdle()
    }

    private class ArquivoMemoria(
        inicial: SessaoAnalise,
    ) : ArquivoSessoes {
        @Volatile var sessao: SessaoAnalise? = inicial

        override suspend fun salvar(sessao: SessaoAnalise) {
            this.sessao = sessao
        }

        override suspend fun buscar(id: String): SessaoAnalise? = sessao?.takeIf { it.id == id }

        override suspend fun listar(): List<SessaoAnalise> = listOfNotNull(sessao)

        override suspend fun doCaso(casoId: String): SessaoAnalise? =
            sessao?.takeIf {
                it.casoId ==
                    casoId
            }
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

    private fun investigadorNaoEsperado() =
        object : Investigador {
            override suspend fun perguntar(
                caso: Caso,
                sessao: SessaoAnalise,
                texto: String,
            ) = error("Não esperado neste fluxo")

            override fun sugestoes(
                caso: Caso,
                sessao: SessaoAnalise,
            ) = emptyList<String>()
        }

    private fun contraditorNaoEsperado() =
        object : Contraditor {
            override suspend fun gerar(
                caso: Caso,
                sessao: SessaoAnalise,
            ): Contraprova = error("Não esperado neste fluxo")
        }

    private fun avaliadorNaoEsperado() =
        object : Avaliador {
            override suspend fun avaliar(
                caso: Caso,
                sessao: SessaoAnalise,
            ): Avaliacao = error("Não esperado neste fluxo")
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
