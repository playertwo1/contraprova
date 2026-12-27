package contraprova.analise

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
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isDialog
import androidx.compose.ui.test.isHeading
import androidx.compose.ui.test.junit4.StateRestorationTester
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.unit.dp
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
    @get:Rule val compose = createComposeRule()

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
        compose.onNodeWithText("76/100").assertIsDisplayed()
        compose.onNodeWithText("Ver pontos cegos").performClick()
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
        compose.onNodeWithText("Ver pontos cegos").assertDoesNotExist()
        assertEquals(null, arquivo.sessao?.avaliacao)

        compose.onNodeWithText("← Voltar ao dossiê").performClick()
        assertEquals(1, voltasAoDossie.get())

        compose.runOnIdle { aberta.value = true }
        compose.waitUntil(10_000) { chamadas.get() == 2 }
        compose.waitUntil(10_000) { arquivo.sessao?.avaliacao?.total == 76 }
        compose.onNodeWithText("76/100").assertIsDisplayed()
        compose.onNodeWithText("Concluir").assertIsEnabled()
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
            compose.onAllNodesWithText("2/5 · Hipóteses").fetchSemanticsNodes().isNotEmpty()
        }
        compose
            .onNode(
                hasContentDescription("Progresso da análise: 40 por cento"),
            ).assertIsDisplayed()
        compose
            .onNode(
                hasSetTextAction() and hasText("Anotação"),
            ).performTextInput("Rascunho preservado")
        compose.onNodeWithText("Dossiê").performClick()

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
        compose.waitUntil(10_000) { compose.onAllNodesWithText("Salvo").fetchSemanticsNodes().isNotEmpty() }

        compose.onNode(hasSetTextAction() and hasText("Anotação")).performTextInput("Estoque parado")
        compose.onNodeWithText("Anotação ainda não salva").assertIsDisplayed()
        compose.onNodeWithText("Salvo").assertDoesNotExist()

        compose.onNodeWithText("Adicionar anotação").performScrollTo().performClick()
        compose.waitUntil(5_000) { compose.onAllNodesWithText("Salvo").fetchSemanticsNodes().isNotEmpty() }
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
            compose.onAllNodesWithText("1/5 · Investigar").fetchSemanticsNodes().isNotEmpty()
        }
        compose
            .onNode(
                hasSetTextAction() and hasText("Faça uma pergunta sobre o caso"),
            ).performTextInput("Como está o fluxo?")
        compose.onNodeWithText("Perguntar").performClick()
        compose.waitUntil(5_000) {
            compose.onAllNodesWithText("Investigando…").fetchSemanticsNodes().isNotEmpty()
        }

        compose.onNodeWithContentDescription("Voltar").performClick()
        compose.waitUntil(5_000) {
            compose.onAllNodesWithText("Perguntar").fetchSemanticsNodes().isNotEmpty()
        }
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
            compose.onAllNodesWithText("2/5 · Hipóteses").fetchSemanticsNodes().isNotEmpty()
        }
        compose.onNode(hasSetTextAction() and hasText("Anotação")).performTextInput("Margem comprimida")
        compose.onNodeWithText("Seguir para decisão").performScrollTo().performClick()

        compose.onNode(hasText("Anotação ainda não salva") and hasAnyAncestor(isDialog())).assertIsDisplayed()
        compose.onNodeWithText("Continuar editando").performClick()
        compose.onNodeWithText("2/5 · Hipóteses").assertIsDisplayed()

        compose.onNodeWithText("Seguir para decisão").performScrollTo().performClick()
        compose.onNodeWithText("Salvar e continuar").performClick()

        compose.waitUntil(10_000) {
            compose.onAllNodesWithText("3/5 · Decidir").fetchSemanticsNodes().isNotEmpty()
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
            compose.onAllNodesWithText("3/5 · Decidir").fetchSemanticsNodes().isNotEmpty()
        }
        compose.onNode(hasSetTextAction() and hasText("Condição")).performScrollTo().performTextInput("Trava bancária")
        compose.onNodeWithText("Condição ainda não salva").assertIsDisplayed()
        compose.onNodeWithText("Concluir decisão").performScrollTo().performClick()

        compose.onNodeWithText("Descartar e continuar").performClick()
        compose.waitUntil(10_000) { arquivo.sessao?.etapa == Etapa.CONTRAPROVA }
        assertEquals(listOf("Aval dos sócios"), arquivo.sessao?.decisao?.condicoes)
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
            compose.onAllNodesWithText("1/5 · Investigar").fetchSemanticsNodes().isNotEmpty()
        }
        compose.onNodeWithText("Salvo").assertIsDisplayed()

        // Sem pergunta digitada, voltar vai direto ao dossiê sem diálogo.
        compose.onNodeWithContentDescription("Voltar").performClick()
        assertEquals(1, voltasDossie.get())

        // Ao digitar uma pergunta, o cabeçalho indica rascunho não enviado.
        compose
            .onNode(hasSetTextAction() and hasText("Faça uma pergunta sobre o caso"))
            .performTextInput("Qual o prazo médio de recebimento?")
        compose.onNodeWithText("Pergunta ainda não enviada").assertIsDisplayed()
        compose.onNodeWithText("Salvo").assertDoesNotExist()

        // Voltar com pergunta aberta pede confirmação; continuar editando permanece na etapa.
        compose.onNodeWithContentDescription("Voltar").performClick()
        compose.onNode(hasText("Pergunta ainda não enviada") and hasAnyAncestor(isDialog())).assertIsDisplayed()
        compose.onNodeWithText("Continuar editando").performClick()
        assertEquals(1, voltasDossie.get())
        compose.onNodeWithText("1/5 · Investigar").assertIsDisplayed()

        // Seguir para hipóteses com pergunta não enviada pede confirmação; descartar limpa e avança.
        compose.onNodeWithText("Seguir para hipóteses").performScrollTo().performClick()
        compose.onNode(hasText("Pergunta ainda não enviada") and hasAnyAncestor(isDialog())).assertIsDisplayed()
        compose.onNodeWithText("Descartar e continuar").performClick()

        compose.waitUntil(10_000) {
            compose.onAllNodesWithText("2/5 · Hipóteses").fetchSemanticsNodes().isNotEmpty()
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
            compose.onAllNodesWithText("1/5 · Investigar").fetchSemanticsNodes().isNotEmpty()
        }
        compose
            .onNode(hasSetTextAction() and hasText("Faça uma pergunta sobre o caso"))
            .performTextInput("Os sócios oferecem aval?")
        compose.onNodeWithContentDescription("Voltar").performClick()
        compose.onNodeWithText("Descartar e sair").performClick()

        assertEquals(1, voltasDossie.get())
        compose.onNodeWithText("Salvo").assertIsDisplayed()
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

        compose.onNodeWithText("4/5 · Contraprova").assertIsDisplayed()
        compose.onNodeWithText("Salvo").assertIsDisplayed()

        // Sem edições, voltar chama onInicio diretamente sem diálogo.
        compose.onNodeWithContentDescription("Voltar").performClick()
        assertEquals(1, saidas.get())
        compose.onNodeWithText("Sair sem enviar a resposta?").assertDoesNotExist()

        // Ao digitar rascunho, cabeçalho muda para "Rascunho não enviado".
        compose
            .onNode(hasSetTextAction() and hasText("Seu argumento (mínimo 30 caracteres)"))
            .performScrollTo()
            .performTextInput("Os contratos principais possuem cláusula de reajuste.")
        compose.onNodeWithText("Rascunho não enviado").assertIsDisplayed()

        // Voltar com rascunho abre o diálogo de confirmação; "Continuar editando" mantém na tela.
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
            compose.onAllNodesWithText("1/5 · Investigar").fetchSemanticsNodes().isNotEmpty()
        }
        compose
            .onNode(hasSetTextAction() and hasText("Faça uma pergunta sobre o caso"))
            .performTextInput("Como está o fluxo de caixa?")
        compose.onNodeWithText("Perguntar").performClick()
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
        compose.onNodeWithText("Salvo").assertIsDisplayed()

        // Erro da investigação também sobrevive à recriação sem disparar nova chamada.
        compose
            .onNode(hasSetTextAction() and hasText("Faça uma pergunta sobre o caso"))
            .performTextInput("Há atraso com fornecedores?")
        compose.onNodeWithText("Perguntar").performClick()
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
            compose.onAllNodesWithText("2/5 · Hipóteses").fetchSemanticsNodes().isNotEmpty()
        }
        compose.onNodeWithText("Dossiê").assertHeightIsAtLeast(48.dp)
        compose.onNodeWithText("Dossiê").performClick()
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

        compose.onNodeWithText("Exportar relatório").performScrollTo().performClick()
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
        compose.onNodeWithText("Dossiê").assertHeightIsAtLeast(48.dp)
        compose.onNodeWithText("Perguntas relacionadas").assert(isHeading())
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
            .performScrollTo()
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
