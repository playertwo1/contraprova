package contraprova.progresso

import androidx.activity.ComponentActivity
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import contraprova.analise.ArquivoSessoes
import contraprova.analise.SessaoAnalise
import contraprova.caso.ArquivoCasos
import contraprova.caso.Balanco
import contraprova.caso.Caso
import contraprova.caso.Dre
import contraprova.caso.Empresa
import contraprova.caso.FluxoCaixa
import contraprova.caso.Nivel
import contraprova.caso.Pedido
import contraprova.conversa.ArquivoConversas
import contraprova.conversa.SessaoConversa
import contraprova.dados.ModoTema
import contraprova.ui.ContraprovaTema
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test

class NavegacaoVoltarProgressoComposeTest {
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()

    @Test
    fun voltarDoSistemaNaTelaProgressoChamaCallbackVoltar() {
        var voltas = 0
        compose.setContent {
            ContraprovaTema(ModoTema.CLARO) {
                TelaProgresso(
                    progresso = ProgressoFicticio(),
                    voltar = { voltas++ },
                    abrirDiario = {},
                )
            }
        }

        compose.onNodeWithText("Progresso").assertIsDisplayed()
        compose.runOnUiThread {
            compose.activity.onBackPressedDispatcher.onBackPressed()
        }
        compose.waitForIdle()

        assertEquals(1, voltas)
    }

    @Test
    fun voltarDoSistemaNaTelaDiarioChamaCallbackVoltar() {
        var voltas = 0
        compose.setContent {
            ContraprovaTema(ModoTema.CLARO) {
                TelaDiario(
                    progresso = ProgressoFicticio(),
                    voltar = { voltas++ },
                )
            }
        }

        compose.onNodeWithText("O que você levou para o trabalho?").assertIsDisplayed()
        compose.runOnUiThread {
            compose.activity.onBackPressedDispatcher.onBackPressed()
        }
        compose.waitForIdle()

        assertEquals(1, voltas)
    }

    @Test
    fun voltarDoSistemaNaTelaRevisoesChamaCallbackVoltar() {
        var voltas = 0
        compose.setContent {
            ContraprovaTema(ModoTema.CLARO) {
                TelaRevisoes(
                    progresso = ProgressoFicticio(),
                    voltar = { voltas++ },
                )
            }
        }

        compose.onNodeWithText("Revisões pendentes").assertIsDisplayed()
        compose.runOnUiThread {
            compose.activity.onBackPressedDispatcher.onBackPressed()
        }
        compose.waitForIdle()

        assertEquals(1, voltas)
    }

    @Test
    fun voltarDoSistemaNaTelaMapaPontosCegosChamaCallbackVoltar() {
        var voltas = 0
        val caso = casoFicticio()
        val sessao =
            SessaoAnalise(
                id = "sessao-1",
                casoId = caso.id,
                criadaEm = 1L,
                atualizadaEm = 1L,
            )
        compose.setContent {
            ContraprovaTema(ModoTema.CLARO) {
                TelaMapaPontosCegos(
                    sessaoId = sessao.id,
                    caso = caso,
                    sessao = sessao,
                    progresso = ProgressoFicticio(),
                    voltar = { voltas++ },
                )
            }
        }

        compose.onNodeWithText("Pontos cegos deste caso").assertIsDisplayed()
        compose.runOnUiThread {
            compose.activity.onBackPressedDispatcher.onBackPressed()
        }
        compose.waitForIdle()

        assertEquals(1, voltas)
    }

    @Test
    fun voltarDoSistemaNaTelaHistoricoChamaCallbackVoltar() {
        var voltas = 0
        compose.setContent {
            ContraprovaTema(ModoTema.CLARO) {
                TelaHistorico(
                    arquivoCasos = CasosVazios,
                    arquivoSessoes = SessoesVazias,
                    arquivoConversas = ConversasVazias,
                    voltar = { voltas++ },
                    abrir = {},
                )
            }
        }

        compose.waitUntil(5_000) {
            compose.onAllNodesWithText("Casos").fetchSemanticsNodes().isNotEmpty()
        }
        compose.runOnUiThread {
            compose.activity.onBackPressedDispatcher.onBackPressed()
        }
        compose.waitForIdle()

        assertEquals(1, voltas)
    }

    @Test
    fun telaProgressoNaoExibeBotaoVoltarVisivel() {
        compose.setContent {
            ContraprovaTema(ModoTema.CLARO) {
                TelaProgresso(
                    progresso = ProgressoFicticio(),
                    voltar = {},
                    abrirDiario = {},
                )
            }
        }

        compose.onNodeWithText("Progresso").assertIsDisplayed()
        compose.onNodeWithText("Voltar", substring = true).assertDoesNotExist()
    }

    @Test
    fun telaHistoricoNaoExibeBotaoVoltarVisivel() {
        compose.setContent {
            ContraprovaTema(ModoTema.CLARO) {
                TelaHistorico(
                    arquivoCasos = CasosVazios,
                    arquivoSessoes = SessoesVazias,
                    arquivoConversas = ConversasVazias,
                    voltar = {},
                    abrir = {},
                )
            }
        }

        compose.waitUntil(5_000) {
            compose.onAllNodesWithText("Casos").fetchSemanticsNodes().isNotEmpty()
        }
        compose.onNodeWithText("Voltar", substring = true).assertDoesNotExist()
    }

    private class ProgressoFicticio : ServicoProgresso {
        override suspend fun metricas(agora: Long): MetricasD9 = MetricasD9(0, 3)

        override suspend fun revisoesPendentes(agora: Long): List<ItemRevisao> = emptyList()

        override suspend fun concluirRevisao(
            id: String,
            agora: Long,
        ) = Unit

        override suspend fun retencaoRevisoes(): RetencaoRevisao = RetencaoRevisao(0)

        override suspend fun registrarDiario(
            texto: String,
            pontoId: String?,
            agora: Long,
        ) = Unit

        override suspend fun diario(): List<EntradaDiario> = emptyList()

        override suspend fun aposAnalise(
            caso: Caso,
            sessao: SessaoAnalise,
        ): MapaPontosCegos = MapaPontosCegos(caso.id, sessao.id, emptyList(), emptyList(), emptyList(), 1L)

        override suspend fun aposConversa(sessao: SessaoConversa) = Unit

        override suspend fun mapaDaSessao(
            sessaoId: String,
            sessaoAtualizadaEm: Long?,
        ): MapaPontosCegos = MapaPontosCegos("caso-1", sessaoId, emptyList(), emptyList(), emptyList(), 1L)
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

    private object SessoesVazias : ArquivoSessoes {
        override suspend fun salvar(sessao: SessaoAnalise) = Unit

        override suspend fun buscar(id: String): SessaoAnalise? = null

        override suspend fun listar(): List<SessaoAnalise> = emptyList()

        override suspend fun doCaso(casoId: String): SessaoAnalise? = null
    }

    private object ConversasVazias : ArquivoConversas {
        override suspend fun salvar(sessao: SessaoConversa) = Unit

        override suspend fun buscar(id: String): SessaoConversa? = null

        override suspend fun listar(): List<SessaoConversa> = emptyList()

        override suspend fun doCaso(casoId: String): SessaoConversa? = null
    }

    private fun casoFicticio() =
        Caso(
            id = "caso-1",
            empresa =
                Empresa(
                    "Aurora Fictícia",
                    "Aurora Fictícia Ltda.",
                    "Comércio",
                    "SP",
                    2010,
                    5,
                    "Caso fictício",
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
            criadoEm = 1L,
        )
}
