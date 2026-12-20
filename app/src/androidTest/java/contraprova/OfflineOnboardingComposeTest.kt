package contraprova

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import contraprova.analise.SessaoAnalise
import contraprova.caso.ArquivoCasos
import contraprova.caso.Caso
import contraprova.caso.GeradorCaso
import contraprova.caso.Nivel
import contraprova.conversa.SessaoConversa
import contraprova.dados.ModoTema
import contraprova.progresso.EntradaDiario
import contraprova.progresso.ItemRevisao
import contraprova.progresso.MapaPontosCegos
import contraprova.progresso.MetricasD9
import contraprova.progresso.ResumoInicio
import contraprova.progresso.RetencaoRevisao
import contraprova.progresso.ServicoProgresso
import contraprova.treino.Competencia
import contraprova.treino.RecomendacaoDia
import contraprova.treino.TelaTreino
import contraprova.treino.TipoExercicioRapido
import contraprova.ui.ContraprovaTema
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test

class OfflineOnboardingComposeTest {
    @get:Rule val compose = createComposeRule()

    @Test
    fun dialogoContaNecessariaPermiteContinuarOfflineOuConectar() {
        var conectadas = 0
        var dispensadas = 0

        compose.setContent {
            var pendente by remember { mutableStateOf<AcaoIaPendente?>(AcaoIaPendente.NovoCaso) }
            ContraprovaTema(ModoTema.CLARO) {
                DialogoContaNecessaria(
                    acao = pendente,
                    aoContinuarOffline = {
                        dispensadas++
                        pendente = null
                    },
                    aoConectar = {
                        conectadas++
                        pendente = null
                    },
                )
            }
        }

        compose.onNodeWithText(AcaoIaPendente.NovoCaso.titulo).assertIsDisplayed()
        compose.onNodeWithText("Continuar offline").performClick()
        compose.onNodeWithText(AcaoIaPendente.NovoCaso.titulo).assertDoesNotExist()
        assertEquals(1, dispensadas)
        assertEquals(0, conectadas)
    }

    @Test
    fun telaInicioDesconectadaSemCasosDestacaPraticaOffline() {
        var abriuReferencias = 0
        var abriuExercicios = 0
        var abriuConta = 0

        compose.setContent {
            ContraprovaTema(ModoTema.CLARO) {
                TelaInicio(
                    progresso = ProgressoVazio,
                    conectada = false,
                    onAbrirCasosReferencia = { abriuReferencias++ },
                    onAbrirExerciciosRapidos = { abriuExercicios++ },
                    onAbrirConta = { abriuConta++ },
                )
            }
        }

        compose.waitUntil(5_000) {
            compose.onAllNodesWithText("Pratique offline antes de conectar").fetchSemanticsNodes().isNotEmpty()
        }
        compose.onNodeWithText("Explorar 12 casos de referência").performClick()
        compose.onNodeWithText("Fazer exercício de 5 minutos").performClick()
        compose.onNodeWithText("Conectar conta de IA").performClick()

        assertEquals(1, abriuReferencias)
        assertEquals(1, abriuExercicios)
        assertEquals(1, abriuConta)
    }

    @Test
    fun telaTreinoInterceptaGeracaoQuandoDesconectadaSemChamarGerador() {
        var chamadasGerador = 0
        val niveisInterceptados = mutableListOf<Nivel>()
        val gerador = object : GeradorCaso {
            override suspend fun gerar(nivel: Nivel): Caso {
                chamadasGerador++
                error("Nao deveria chamar gerador enquanto desconectada")
            }
        }
        val recomendacao = RecomendacaoDia(
            competencia = Competencia.entries.first(),
            justificativa = "Justificativa fictícia",
            focoGeracao = "caixa",
            tipoRapido = TipoExercicioRapido.entries.first(),
        )

        compose.setContent {
            ContraprovaTema(ModoTema.CLARO) {
                TelaTreino(
                    recomendacao = recomendacao,
                    gerador = gerador,
                    arquivo = CasosVazios,
                    onCasoGerado = {},
                    onLivre = {},
                    onExercicios = {},
                    onVoltar = {},
                    onAntesDeGerar = { nivel ->
                        niveisInterceptados += nivel
                        false
                    },
                )
            }
        }

        compose.onNodeWithText("Gerar caso recomendado").performClick()
        compose.waitForIdle()

        assertEquals(0, chamadasGerador)
        assertEquals(listOf(Nivel.INICIANTE), niveisInterceptados)
    }

    private object CasosVazios : ArquivoCasos {
        override suspend fun salvar(caso: Caso) = Unit
        override suspend fun buscar(id: String): Caso? = null
        override suspend fun listar(): List<Caso> = emptyList()
        override suspend fun marcarFraco(id: String, motivo: String, agora: Long) = Unit
    }

    private object ProgressoVazio : ServicoProgresso {
        override suspend fun metricas(agora: Long): MetricasD9 = MetricasD9(0, 3)
        override suspend fun revisoesPendentes(agora: Long): List<ItemRevisao> = emptyList()
        override suspend fun concluirRevisao(id: String, agora: Long) = Unit
        override suspend fun retencaoRevisoes(): RetencaoRevisao = RetencaoRevisao(0)
        override suspend fun registrarDiario(texto: String, pontoId: String?, agora: Long) = Unit
        override suspend fun diario(): List<EntradaDiario> = emptyList()
        override suspend fun aposAnalise(caso: Caso, sessao: SessaoAnalise): MapaPontosCegos = error("Não esperado")
        override suspend fun aposConversa(sessao: SessaoConversa) = Unit
        override suspend fun mapaDaSessao(sessaoId: String, sessaoAtualizadaEm: Long?): MapaPontosCegos? = null
        override suspend fun resumoInicio(agora: Long): ResumoInicio = ResumoInicio(
            casos = emptyList(),
            metricas = MetricasD9(0, 3),
            revisoesPendentes = 0,
            casoDoDia = null,
        )
    }
}
