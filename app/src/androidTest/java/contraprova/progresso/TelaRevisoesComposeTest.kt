package contraprova.progresso

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.hasScrollToKeyAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isSelectable
import androidx.compose.ui.test.junit4.StateRestorationTester
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToKey
import androidx.compose.ui.unit.Density
import contraprova.analise.SessaoAnalise
import contraprova.caso.Caso
import contraprova.conversa.SessaoConversa
import contraprova.dados.ModoTema
import contraprova.ui.ContraprovaTema
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

class TelaRevisoesComposeTest {
    @get:Rule val compose = createComposeRule()

    private class ServicoRevisaoMemoria(
        iniciais: List<ItemRevisao>,
    ) : ServicoProgresso {
        private val itens = iniciais.associateBy { it.id }.toMutableMap()
        var agora: Long = 10_000L
        var chamadasPendentes: Int = 0
        var chamadasRetencao: Int = 0

        override suspend fun metricas(agora: Long): MetricasD9 = MetricasD9(0, 3)

        override suspend fun revisoesPendentes(agora: Long): List<ItemRevisao> {
            chamadasPendentes++
            return pendentes(itens.values.toList(), this.agora)
        }

        override suspend fun revisoesProximas(
            agora: Long,
            ate: Long?,
        ): List<ItemRevisao> = proximas(itens.values.toList(), this.agora, ate)

        override suspend fun revisoesSuspensas(): List<ItemRevisao> = suspensas(itens.values.toList())

        override suspend fun concluirRevisao(
            id: String,
            agora: Long,
        ) {
            itens[id]?.let { itens[id] = concluir(it, this.agora) }
        }

        override suspend fun responderRevisao(
            id: String,
            resposta: RespostaRevisao,
            agora: Long,
            permitirAntecipada: Boolean,
            estadoEsperado: EstadoEsperadoRevisao?,
        ) {
            itens[id]?.let { atual ->
                if (!atual.concluido &&
                    !atual.suspenso &&
                    (permitirAntecipada || atual.proximaEm <= this.agora) &&
                    (estadoEsperado == null || atual.estadoEsperado() == estadoEsperado)
                ) {
                    itens[id] = responder(atual, resposta, this.agora)
                }
            }
        }

        override suspend fun adiarRevisaoParaAmanha(
            id: String,
            agora: Long,
        ) {
            itens[id]?.let { atual ->
                if (!atual.concluido && !atual.suspenso) {
                    itens[id] = adiarParaAmanha(atual, this.agora)
                }
            }
        }

        override suspend fun suspenderRevisao(
            id: String,
            suspenso: Boolean,
            agora: Long,
        ) {
            itens[id]?.let { atual ->
                if (!atual.concluido) {
                    itens[id] = alternarSuspensao(atual, suspenso, this.agora)
                }
            }
        }

        override suspend fun excluirRevisao(id: String) {
            itens.remove(id)
        }

        override suspend fun restaurarRevisao(item: ItemRevisao) {
            itens[item.id] = item
        }

        override suspend fun retencaoRevisoes(): RetencaoRevisao {
            chamadasRetencao++
            return retencaoDe(itens.values.toList())
        }

        override suspend fun registrarDiario(
            texto: String,
            pontoId: String?,
            agora: Long,
        ) = Unit

        override suspend fun diario(): List<EntradaDiario> = emptyList()

        override suspend fun aposAnalise(
            caso: Caso,
            sessao: SessaoAnalise,
        ): MapaPontosCegos = throw UnsupportedOperationException()

        override suspend fun aposConversa(sessao: SessaoConversa) = Unit

        override suspend fun mapaDaSessao(
            sessaoId: String,
            sessaoAtualizadaEm: Long?,
        ): MapaPontosCegos? = null
    }

    @Test
    fun telaRevisoesOcultaExplicacaoEBotaoDeNotaAteRevelarEPermiteDesfazer() {
        val conversa =
            ItemRevisao(
                id = "r-conv",
                origem = OrigemRevisao.CONVERSA,
                referencia = "m1",
                texto = "A pergunta foi fechada demais.",
                etapa = 0,
                proximaEm = 1_000L,
                contexto = "Qual o faturamento mensal da empresa?",
            )
        val pontoCego =
            ItemRevisao(
                id = "r-pc",
                origem = OrigemRevisao.PONTO_CEGO,
                referencia = "s1:concentracao_clientes",
                texto = "Verificar se um único cliente representa grande fatia da receita.",
                etapa = 2,
                proximaEm = 2_000L,
            )
        val servico = ServicoRevisaoMemoria(listOf(conversa, pontoCego))

        compose.setContent {
            ContraprovaTema(ModoTema.CLARO) {
                TelaRevisoes(progresso = servico, voltar = {})
            }
        }

        compose.waitUntil(5_000) {
            compose.onAllNodesWithText("“Qual o faturamento mensal da empresa?”").fetchSemanticsNodes().isNotEmpty()
        }
        compose.onNodeWithText("O que você investigaria sobre concentração de clientes?").assertIsDisplayed()
        compose.onNodeWithText("A pergunta foi fechada demais.").assertDoesNotExist()
        compose.onNodeWithText("Acertei").assertDoesNotExist()

        compose.onAllNodesWithText("Mostrar resposta")[0].performClick()
        compose.onNodeWithText("Explicação").assertIsDisplayed()
        compose.onNodeWithText("A pergunta foi fechada demais.").assertIsDisplayed()
        compose.onNodeWithText("1 dia").assertIsDisplayed()
        compose.onNodeWithText("2 dias").assertIsDisplayed()
        compose.onNodeWithText("3 dias").assertIsDisplayed()
        compose.onNodeWithText("4 dias").assertIsDisplayed()

        compose.onNodeWithText("Acertei").performScrollTo().performClick()
        compose.waitUntil(5_000) {
            compose.onAllNodesWithText("Desfazer").fetchSemanticsNodes().isNotEmpty()
        }
        compose.onNodeWithText("“Qual o faturamento mensal da empresa?”").assertDoesNotExist()
        compose.runOnIdle {
            assertEquals(1, servico.chamadasPendentes)
            assertEquals(2, servico.chamadasRetencao)
        }

        compose.onNodeWithText("Desfazer").performClick()
        compose.waitUntil(5_000) {
            compose.onAllNodesWithText("“Qual o faturamento mensal da empresa?”").fetchSemanticsNodes().isNotEmpty()
        }
        compose.runOnIdle {
            assertEquals(1, servico.chamadasPendentes)
            assertEquals(3, servico.chamadasRetencao)
            assertEquals(0, retencaoDe(listOf(conversa)).total)
        }
    }

    @Test
    fun telaRevisoesVirtualizaCemCartoesIsolaRecomposicoesERolaAteChave() {
        val itens =
            List(100) { indice ->
                ItemRevisao(
                    id = "rev-$indice",
                    origem = OrigemRevisao.CONVERSA,
                    referencia = "m-$indice",
                    texto = "Explicação da revisão $indice.",
                    etapa = indice % 4,
                    proximaEm = 1_000L + indice,
                    contexto = "Fala da revisão $indice",
                )
            }
        val servico = ServicoRevisaoMemoria(itens)
        val composicoes = mutableMapOf<String, Int>()

        compose.setContent {
            CompositionLocalProvider(
                LocalAoComporCartaoRevisao provides { id ->
                    composicoes[id] = (composicoes[id] ?: 0) + 1
                },
            ) {
                ContraprovaTema(ModoTema.CLARO) {
                    TelaRevisoes(progresso = servico, voltar = {})
                }
            }
        }

        compose.waitUntil(5_000) {
            compose.onAllNodesWithText("“Fala da revisão 0”").fetchSemanticsNodes().isNotEmpty()
        }
        compose.waitForIdle()

        val composicoesIniciais = composicoes.toMap()
        assertTrue(
            "Esperava virtualização dos 100 cartões, mas foram compostos ${composicoesIniciais.size}",
            composicoesIniciais.size < itens.size,
        )
        assertTrue("rev-0" in composicoesIniciais)
        assertTrue("rev-1" in composicoesIniciais)
        assertFalse("rev-99" in composicoesIniciais)
        compose.onNodeWithText("“Fala da revisão 99”").assertDoesNotExist()

        compose.onAllNodesWithText("Mostrar resposta")[0].performClick()
        compose.waitUntil(5_000) {
            compose.onAllNodesWithText("Explicação da revisão 0.").fetchSemanticsNodes().isNotEmpty()
        }
        compose.waitForIdle()

        assertTrue(
            "Esperava recomposição do cartão revelado rev-0",
            (composicoes["rev-0"] ?: 0) > (composicoesIniciais["rev-0"] ?: 0),
        )
        composicoesIniciais.keys
            .filter { it != "rev-0" }
            .forEach { id ->
                assertEquals(
                    "Cartão não alterado $id não deveria recompor ao revelar rev-0",
                    composicoesIniciais[id],
                    composicoes[id],
                )
            }

        compose.onNode(hasScrollToKeyAction()).performScrollToKey("rev-99")
        compose.onNodeWithText("“Fala da revisão 99”").assertIsDisplayed()
    }

    @Test
    fun telaRevisoesFiltraPorOrigemGerenciaCartoesEPermiteEstudarProximas() {
        val dia = 24L * 60 * 60 * 1000
        val conversa =
            ItemRevisao(
                id = "r-conv",
                origem = OrigemRevisao.CONVERSA,
                referencia = "m1",
                texto = "Explicação conversa.",
                etapa = 0,
                proximaEm = 1_000L,
                contexto = "Fala pendente",
            )
        val pontoCego =
            ItemRevisao(
                id = "r-pc",
                origem = OrigemRevisao.PONTO_CEGO,
                referencia = "s1:concentracao_clientes",
                texto = "Explicação ponto cego.",
                etapa = 1,
                proximaEm = 2_000L,
            )
        val proxima =
            ItemRevisao(
                id = "r-prox",
                origem = OrigemRevisao.PONTO_CEGO,
                referencia = "s2:ciclo_caixa",
                texto = "Explicação ciclo de caixa.",
                etapa = 0,
                proximaEm = 10_000L + dia,
            )
        val servico = ServicoRevisaoMemoria(listOf(conversa, pontoCego, proxima))

        compose.setContent {
            ContraprovaTema(ModoTema.CLARO) {
                TelaRevisoes(progresso = servico, voltar = {}, agora = { servico.agora })
            }
        }

        compose.waitUntil(5_000) {
            compose.onAllNodesWithText("Pendentes (2)").fetchSemanticsNodes().isNotEmpty()
        }
        compose.onNodeWithText("Próximas (1)").assertIsDisplayed()
        compose.onNodeWithText("Suspensas (0)").assertIsDisplayed()

        // Filtrar por Ponto cego atualiza contadores e lista exibida.
        compose.onNode(hasText("Ponto cego") and isSelectable()).performClick()
        compose.onNodeWithText("Pendentes (1)").assertIsDisplayed()
        compose.onNodeWithText("“Fala pendente”").assertDoesNotExist()
        compose.onNodeWithText("O que você investigaria sobre concentração de clientes?").assertIsDisplayed()

        // Suspender o único cartão de Ponto cego mantendo Conversa pendente exibe estado vazio do filtro com "Mostrar todas".
        compose.onNodeWithContentDescription("Mais opções").performClick()
        compose.onNodeWithText("Suspender").performClick()
        compose.waitUntil(5_000) {
            compose.onAllNodesWithText("Nenhuma revisão pendente neste filtro.").fetchSemanticsNodes().isNotEmpty()
        }
        compose.onNodeWithText("Mostrar todas").assertIsDisplayed()
        compose.onNodeWithText("Suspensas (1)").assertIsDisplayed()

        // Limpar o filtro restaura a conversa pendente e mostra o banner Estudar próximas (3 dias).
        compose.onNodeWithText("Mostrar todas").performClick()
        compose.waitUntil(5_000) {
            compose.onAllNodesWithText("“Fala pendente”").fetchSemanticsNodes().isNotEmpty()
        }
        compose.onNodeWithText("Estudar próximas (3 dias)").performScrollTo().performClick()
        compose.waitUntil(5_000) {
            compose.onAllNodesWithText("O que você investigaria sobre ciclo de caixa?").fetchSemanticsNodes().isNotEmpty()
        }

        // Voltar para Suspensas, reativar e excluir com desfazer.
        compose.onNodeWithText("Suspensas (1)").performClick()
        compose.waitUntil(5_000) {
            compose.onAllNodesWithText("Reativar").fetchSemanticsNodes().isNotEmpty()
        }
        compose.onAllNodesWithContentDescription("Mais opções")[0].performClick()
        compose.onNodeWithText("Excluir").performClick()
        compose.waitUntil(5_000) {
            compose.onAllNodesWithText("Desfazer").fetchSemanticsNodes().isNotEmpty()
        }
        compose.onNodeWithText("Suspensas (0)").assertIsDisplayed()
        compose.onNodeWithText("Desfazer").performClick()
        compose.waitUntil(5_000) {
            compose.onAllNodesWithText("Suspensas (1)").fetchSemanticsNodes().isNotEmpty()
        }
    }

    @Test
    fun telaRevisoesPreservaCartoesReveladosAposRestauracaoDeEstado() {
        val item =
            ItemRevisao(
                id = "rev-rotacao",
                origem = OrigemRevisao.CONVERSA,
                referencia = "m-rot",
                texto = "Explicação preservada após rotação.",
                etapa = 1,
                proximaEm = 1_000L,
                contexto = "Fala preservada",
            )
        val servico = ServicoRevisaoMemoria(listOf(item))
        val restauracao = StateRestorationTester(compose)

        restauracao.setContent {
            ContraprovaTema(ModoTema.CLARO) {
                TelaRevisoes(progresso = servico, voltar = {})
            }
        }

        compose.waitUntil(5_000) {
            compose.onAllNodesWithText("Mostrar resposta").fetchSemanticsNodes().isNotEmpty()
        }
        compose.onNodeWithText("Mostrar resposta").performClick()
        compose.onNodeWithText("Explicação preservada após rotação.").assertIsDisplayed()

        restauracao.emulateSavedInstanceStateRestore()

        compose.waitUntil(5_000) {
            compose.onAllNodesWithText("Explicação preservada após rotação.").fetchSemanticsNodes().isNotEmpty()
        }
        compose.onNodeWithText("Explicação preservada após rotação.").assertIsDisplayed()
        compose.onNodeWithText("Acertei").assertExists()
    }

    @Test
    fun botoesDeNotaEmpilhamEmColunaUnicaComFonte200() {
        val item =
            ItemRevisao(
                id = "rev-fonte",
                origem = OrigemRevisao.CONVERSA,
                referencia = "m-fonte",
                texto = "Explicação para testar fonte 200%.",
                etapa = 0,
                proximaEm = 1_000L,
                contexto = "Fala para fonte 200%",
            )
        val servico = ServicoRevisaoMemoria(listOf(item))

        compose.setContent {
            CompositionLocalProvider(LocalDensity provides Density(LocalDensity.current.density, 2f)) {
                ContraprovaTema(ModoTema.CLARO) {
                    TelaRevisoes(progresso = servico, voltar = {})
                }
            }
        }

        compose.waitUntil(5_000) {
            compose.onAllNodesWithText("Mostrar resposta").fetchSemanticsNodes().isNotEmpty()
        }
        compose.onNodeWithText("Mostrar resposta").performScrollTo().performClick()
        compose.waitUntil(5_000) {
            compose.onAllNodesWithText("Não lembrei").fetchSemanticsNodes().isNotEmpty()
        }

        val naoLembrei = compose.onNodeWithText("Não lembrei").performScrollTo().getUnclippedBoundsInRoot()
        val parcial = compose.onNodeWithText("Parcial").performScrollTo().getUnclippedBoundsInRoot()
        val acertei = compose.onNodeWithText("Acertei").performScrollTo().getUnclippedBoundsInRoot()
        val facil = compose.onNodeWithText("Fácil").performScrollTo().getUnclippedBoundsInRoot()

        assertTrue("Esperava Parcial abaixo de Não lembrei em fonte 200%", parcial.top >= naoLembrei.bottom)
        assertTrue("Esperava Acertei abaixo de Parcial em fonte 200%", acertei.top >= parcial.bottom)
        assertTrue("Esperava Fácil abaixo de Acertei em fonte 200%", facil.top >= acertei.bottom)
    }

    @Test
    fun barraFilasEBannersEmpilhamEmFonte200EExpoemSelectableGroup() {
        val dia = 24L * 60 * 60 * 1000
        val pendente =
            ItemRevisao(
                id = "r-pend",
                origem = OrigemRevisao.CONVERSA,
                referencia = "m1",
                texto = "Explicação pendente.",
                etapa = 0,
                proximaEm = 1_000L,
                contexto = "Fala pendente",
            )
        val proxima =
            ItemRevisao(
                id = "r-prox",
                origem = OrigemRevisao.PONTO_CEGO,
                referencia = "s1:ciclo_caixa",
                texto = "Explicação próxima.",
                etapa = 0,
                proximaEm = 10_000L + dia,
            )
        val suspensa =
            ItemRevisao(
                id = "r-susp",
                origem = OrigemRevisao.PONTO_CEGO,
                referencia = "s2:sazonalidade",
                texto = "Explicação suspensa.",
                etapa = 0,
                proximaEm = 2_000L,
                suspenso = true,
            )
        val servico = ServicoRevisaoMemoria(listOf(pendente, proxima, suspensa))

        compose.setContent {
            CompositionLocalProvider(LocalDensity provides Density(LocalDensity.current.density, 2f)) {
                ContraprovaTema(ModoTema.CLARO) {
                    TelaRevisoes(progresso = servico, voltar = {}, agora = { servico.agora })
                }
            }
        }

        compose.waitUntil(5_000) {
            compose.onAllNodesWithText("Pendentes (1)").fetchSemanticsNodes().isNotEmpty()
        }
        compose
            .onNode(SemanticsMatcher.keyIsDefined(SemanticsProperties.SelectableGroup))
            .assertExists()

        val pendentesBounds = compose.onNodeWithText("Pendentes (1)").performScrollTo().getUnclippedBoundsInRoot()
        val proximasBounds = compose.onNodeWithText("Próximas (1)").performScrollTo().getUnclippedBoundsInRoot()
        val suspensasBounds = compose.onNodeWithText("Suspensas (1)").performScrollTo().getUnclippedBoundsInRoot()
        assertTrue("Esperava Próximas abaixo de Pendentes em fonte 200%", proximasBounds.top >= pendentesBounds.bottom)
        assertTrue("Esperava Suspensas abaixo de Próximas em fonte 200%", suspensasBounds.top >= proximasBounds.bottom)

        val semPressaBounds = compose.onNodeWithText("Sem pressa?").performScrollTo().getUnclippedBoundsInRoot()
        val estudarBounds =
            compose.onNodeWithText("Estudar próximas (3 dias)").performScrollTo().getUnclippedBoundsInRoot()
        assertTrue("Esperava botão abaixo do texto no banner inferior em fonte 200%", estudarBounds.top >= semPressaBounds.bottom)

        compose.onNodeWithText("Estudar próximas (3 dias)").performClick()
        compose.waitUntil(5_000) {
            compose.onAllNodesWithText("Estudando próximas (3 dias)").fetchSemanticsNodes().isNotEmpty()
        }
        val janelaBounds = compose.onNodeWithText("Estudando próximas (3 dias)").performScrollTo().getUnclippedBoundsInRoot()
        val verTodasBounds = compose.onNodeWithText("Ver todas").performScrollTo().getUnclippedBoundsInRoot()
        assertTrue("Esperava Ver todas abaixo do texto no banner de janela em fonte 200%", verTodasBounds.top >= janelaBounds.bottom)
    }

    @Test
    fun estadosVaziosFiltradosEmProximasESuspensasMostramMostrarTodas() {
        val dia = 24L * 60 * 60 * 1000
        val proxima =
            ItemRevisao(
                id = "r-prox",
                origem = OrigemRevisao.PONTO_CEGO,
                referencia = "s1:ciclo_caixa",
                texto = "Explicação próxima.",
                etapa = 0,
                proximaEm = 10_000L + dia,
            )
        val suspensa =
            ItemRevisao(
                id = "r-susp",
                origem = OrigemRevisao.PONTO_CEGO,
                referencia = "s2:sazonalidade",
                texto = "Explicação suspensa.",
                etapa = 0,
                proximaEm = 2_000L,
                suspenso = true,
            )
        val servico = ServicoRevisaoMemoria(listOf(proxima, suspensa))

        compose.setContent {
            ContraprovaTema(ModoTema.CLARO) {
                TelaRevisoes(progresso = servico, voltar = {}, agora = { servico.agora })
            }
        }

        compose.waitUntil(5_000) {
            compose.onAllNodesWithText("Próximas (1)").fetchSemanticsNodes().isNotEmpty()
        }

        compose.onNodeWithText("Próximas (1)").performClick()
        compose.onNodeWithText("Próximas revisões").assertIsDisplayed()
        compose.onNode(hasText("Conversa") and isSelectable()).performClick()
        compose.onNodeWithText("Nenhuma revisão programada neste filtro.").assertIsDisplayed()
        compose.onNodeWithText("Mostrar todas").performClick()
        compose.onNodeWithText("O que você investigaria sobre ciclo de caixa?").assertIsDisplayed()

        compose.onNodeWithText("Suspensas (1)").performClick()
        compose.onNodeWithText("Revisões suspensas").assertIsDisplayed()
        compose.onNode(hasText("Conversa") and isSelectable()).performClick()
        compose.onNodeWithText("Nenhuma revisão suspensa neste filtro.").assertIsDisplayed()
        compose.onNodeWithText("Mostrar todas").performClick()
        compose.onNodeWithText("Reativar").assertIsDisplayed()
    }

    @Test
    fun ctaEstudarProximasOmiteTresDiasQuandoCartoesEstaoAlemDeTresDias() {
        val dia = 24L * 60 * 60 * 1000
        val pendente =
            ItemRevisao(
                id = "r-pend",
                origem = OrigemRevisao.CONVERSA,
                referencia = "m1",
                texto = "Explicação pendente.",
                etapa = 0,
                proximaEm = 1_000L,
                contexto = "Fala pendente",
            )
        val proximaDistante =
            ItemRevisao(
                id = "r-prox-distante",
                origem = OrigemRevisao.PONTO_CEGO,
                referencia = "s1:ciclo_caixa",
                texto = "Explicação distante.",
                etapa = 0,
                proximaEm = 10_000L + 5 * dia,
            )
        val servico = ServicoRevisaoMemoria(listOf(pendente, proximaDistante))

        compose.setContent {
            ContraprovaTema(ModoTema.CLARO) {
                TelaRevisoes(progresso = servico, voltar = {}, agora = { servico.agora })
            }
        }

        compose.waitUntil(5_000) {
            compose.onAllNodesWithText("Estudar próximas").fetchSemanticsNodes().isNotEmpty()
        }
        compose.onNodeWithText("Estudar próximas (3 dias)").assertDoesNotExist()

        // Suspender a única pendente leva ao estado vazio de PENDENTES com botão "Estudar próximas".
        compose.onNodeWithContentDescription("Mais opções").performClick()
        compose.onNodeWithText("Suspender").performClick()
        compose.waitUntil(5_000) {
            compose.onAllNodesWithText("Você não tem revisões pendentes.").fetchSemanticsNodes().isNotEmpty()
        }
        compose.onNodeWithText("Estudar próximas").assertIsDisplayed()
        compose.onNodeWithText("Estudar próximas (3 dias)").assertDoesNotExist()
    }

    @Test
    fun telaRevisoesSelecionaSuspensasAutomaticamenteQuandoSoHaSuspensas() {
        val suspensa =
            ItemRevisao(
                id = "r-susp",
                origem = OrigemRevisao.PONTO_CEGO,
                referencia = "s2:sazonalidade",
                texto = "Explicação suspensa.",
                etapa = 0,
                proximaEm = 2_000L,
                suspenso = true,
            )
        val servico = ServicoRevisaoMemoria(listOf(suspensa))

        compose.setContent {
            ContraprovaTema(ModoTema.CLARO) {
                TelaRevisoes(progresso = servico, voltar = {}, agora = { servico.agora })
            }
        }

        compose.waitUntil(5_000) {
            compose.onAllNodesWithText("Revisões suspensas").fetchSemanticsNodes().isNotEmpty()
        }
        compose.onNodeWithText("Reativar").assertIsDisplayed()
    }

    @Test
    fun desfazerSobreviveRecriacaoComMesmoViewModelSemRecarregar() {
        val item =
            ItemRevisao(
                id = "rev-undo-rotacao",
                origem = OrigemRevisao.CONVERSA,
                referencia = "m-rot",
                texto = "Explicação para testar desfazer após rotação.",
                etapa = 1,
                proximaEm = 1_000L,
                contexto = "Fala para desfazer",
            )
        val servico = ServicoRevisaoMemoria(listOf(item))
        val modelo = RevisoesViewModel(servico, agora = { servico.agora })
        var geracao by mutableStateOf(0)

        compose.setContent {
            key(geracao) {
                ContraprovaTema(ModoTema.CLARO) {
                    TelaRevisoes(progresso = servico, agora = { servico.agora }, modelo = modelo, voltar = {})
                }
            }
        }

        compose.waitUntil(5_000) {
            compose.onAllNodesWithText("Mostrar resposta").fetchSemanticsNodes().isNotEmpty()
        }
        compose.onNodeWithText("Mostrar resposta").performClick()
        compose.onNodeWithText("Acertei").performScrollTo().performClick()
        compose.waitUntil(5_000) {
            compose.onAllNodesWithText("Desfazer").fetchSemanticsNodes().isNotEmpty()
        }

        // Recria TelaRevisoes simulando rotação com o mesmo ViewModel.
        compose.runOnIdle { geracao++ }
        compose.waitUntil(5_000) {
            compose.onAllNodesWithText("Desfazer").fetchSemanticsNodes().isNotEmpty()
        }
        compose.runOnIdle {
            assertEquals(1, servico.chamadasPendentes)
        }

        compose.onNodeWithText("Desfazer").performClick()
        compose.waitUntil(5_000) {
            compose.onAllNodesWithText("“Fala para desfazer”").fetchSemanticsNodes().isNotEmpty()
        }
        compose.runOnIdle {
            assertEquals(1, servico.chamadasPendentes)
        }
    }
}
