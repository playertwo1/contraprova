package contraprova.progresso

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasScrollToKeyAction
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToKey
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
        ) {
            itens[id]?.let { itens[id] = responder(it, resposta, this.agora) }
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
}
