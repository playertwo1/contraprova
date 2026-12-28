package contraprova

import androidx.activity.OnBackPressedDispatcher
import androidx.activity.OnBackPressedDispatcherOwner
import androidx.activity.compose.LocalOnBackPressedDispatcherOwner
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.LifecycleRegistry
import contraprova.analise.SessaoAnalise
import contraprova.caso.ArquivoCasos
import contraprova.caso.Balanco
import contraprova.caso.Caso
import contraprova.caso.Dre
import contraprova.caso.Empresa
import contraprova.caso.FluxoCaixa
import contraprova.caso.GeradorCaso
import contraprova.caso.Nivel
import contraprova.caso.Pedido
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
import org.junit.Assert.assertTrue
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
            compose
                .onAllNodesWithText(
                    "Pratique offline antes de conectar",
                ).fetchSemanticsNodes()
                .isNotEmpty()
        }
        compose.onNodeWithText("Modo offline").assertIsDisplayed()
        compose.onAllNodesWithText("Conectar conta de IA").assertCountEquals(1)
        compose.onNodeWithText("Treino de hoje").assertDoesNotExist()
        compose.onNodeWithText("Exercícios rápidos").assertDoesNotExist()
        compose.onNodeWithText("Novo caso").assertDoesNotExist()
        compose.onNodeWithText("Casos de referência").assertDoesNotExist()
        compose.onNodeWithText("Analisar").assertDoesNotExist()
        compose.onNodeWithText("Histórico de casos").assertDoesNotExist()
        compose.onNodeWithText("Conversar").assertDoesNotExist()
        compose.onNodeWithText("Revisões pendentes (0)").assertDoesNotExist()

        compose.onNodeWithText("Explorar 12 casos de referência").performScrollTo().performClick()
        compose.onNodeWithText("Fazer exercício de 5 minutos").performScrollTo().performClick()
        compose.onNodeWithText("Conectar conta de IA").performScrollTo().performClick()

        assertEquals(1, abriuReferencias)
        assertEquals(1, abriuExercicios)
        assertEquals(1, abriuConta)
    }

    @Test
    fun telaInicioExibeEntradaDeRevisoesParaProximasESuspensasQuandoSemPendentes() {
        var abriuProximas = 0
        val progressoComProximas =
            progressoCom(
                casos = emptyList(),
                casoDoDia = null,
                revisoesPendentes = 0,
                revisoesProximas = 2,
                revisoesSuspensas = 1,
            )

        compose.setContent {
            ContraprovaTema(ModoTema.CLARO) {
                TelaInicio(
                    progresso = progressoComProximas,
                    conectada = false,
                    onAbrirRevisoes = { abriuProximas++ },
                )
            }
        }

        compose.waitUntil(5_000) {
            compose.onAllNodesWithText("Revisões · 2 próximas").fetchSemanticsNodes().isNotEmpty()
        }
        compose.onNodeWithText("Revisões · 2 próximas").performScrollTo().performClick()
        assertEquals(1, abriuProximas)
    }

    @Test
    fun telaInicioConectadaExibeEntradaDeRevisoesSuspensasQuandoSoHaSuspensas() {
        var abriuSuspensas = 0
        val progressoComSuspensas =
            progressoCom(
                casos = emptyList(),
                casoDoDia = null,
                revisoesPendentes = 0,
                revisoesProximas = 0,
                revisoesSuspensas = 1,
            )

        compose.setContent {
            ContraprovaTema(ModoTema.CLARO) {
                TelaInicio(
                    progresso = progressoComSuspensas,
                    conectada = true,
                    onAbrirRevisoes = { abriuSuspensas++ },
                )
            }
        }

        compose.waitUntil(5_000) {
            compose.onAllNodesWithText("Revisões · 1 suspensas").fetchSemanticsNodes().isNotEmpty()
        }
        compose.onNodeWithText("Revisões · 1 suspensas").performScrollTo().performClick()
        assertEquals(1, abriuSuspensas)
    }

    @Test
    fun telaInicioDesconectadaComCasoReferenciaSalvoMantemConectarContaEConversarVinculado() {
        val casoSalvo = casoFicticio("ref-01", "Padaria Central", "Varejo alimentício")
        var abriuConta = 0
        var casoAberto: Caso? = null
        var acaoDialogo: AcaoIaPendente? = null
        val progressoComCaso =
            progressoCom(
                casos = listOf(casoSalvo),
                casoDoDia = casoSalvo,
                revisoesPendentes = 0,
            )

        compose.setContent {
            var dialogoPendente by remember { mutableStateOf<AcaoIaPendente?>(null) }
            ContraprovaTema(ModoTema.CLARO) {
                TelaInicio(
                    progresso = progressoComCaso,
                    conectada = false,
                    onAbrirCaso = { casoAberto = it },
                    onConversar = { caso ->
                        val acao = AcaoIaPendente.IniciarConversa(caso)
                        acaoDialogo = acao
                        dialogoPendente = acao
                    },
                    onAbrirConta = { abriuConta++ },
                )
                DialogoContaNecessaria(
                    acao = dialogoPendente,
                    aoContinuarOffline = { dialogoPendente = null },
                    aoConectar = { dialogoPendente = null },
                )
            }
        }

        compose.waitUntil(5_000) {
            compose
                .onAllNodesWithText(
                    "Padaria Central · Varejo alimentício",
                ).fetchSemanticsNodes()
                .isNotEmpty()
        }
        compose.onNodeWithText("Modo offline").assertIsDisplayed()
        compose.onAllNodesWithText("Conectar conta de IA").assertCountEquals(1)
        compose.onNodeWithText("Treino de hoje").performScrollTo().assertIsDisplayed()
        compose.onAllNodesWithText("Abrir treino").assertCountEquals(1)
        compose.onAllNodesWithText("Exercícios rápidos").assertCountEquals(1)
        compose.onAllNodesWithText("Novo caso").assertCountEquals(1)
        compose.onAllNodesWithText("Casos de referência").assertCountEquals(1)

        compose.onNodeWithText("Pratique offline antes de conectar").assertDoesNotExist()
        compose.onNodeWithText("Explorar 12 casos de referência").assertDoesNotExist()
        compose.onNodeWithText("Fazer exercício de 5 minutos").assertDoesNotExist()
        compose.onNodeWithText("Analisar").assertDoesNotExist()
        compose.onNodeWithText("Histórico de casos").assertDoesNotExist()
        compose.onNodeWithText("Revisões pendentes (0)").assertDoesNotExist()

        compose.onNodeWithText("Conectar conta de IA").performScrollTo().performClick()
        assertEquals(1, abriuConta)

        compose.onNodeWithText("Abrir caso").performScrollTo().performClick()
        assertEquals(casoSalvo, casoAberto)

        compose.onNodeWithText("Conversar").performScrollTo().performClick()
        compose.onNodeWithText(AcaoIaPendente.IniciarConversa(casoSalvo).titulo).assertIsDisplayed()
        compose.onNodeWithText(AcaoIaPendente.NovoCaso.titulo).assertDoesNotExist()
        assertEquals(AcaoIaPendente.IniciarConversa(casoSalvo), acaoDialogo)
    }

    @Test
    fun telaInicioConectadaSemCasosOcultaBannerOfflineConversarERevisoesZeradas() {
        var abriuNovoCaso = 0
        var abriuReferencias = 0

        compose.setContent {
            ContraprovaTema(ModoTema.CLARO) {
                TelaInicio(
                    progresso = ProgressoVazio,
                    conectada = true,
                    onNovoCaso = { abriuNovoCaso++ },
                    onAbrirCasosReferencia = { abriuReferencias++ },
                )
            }
        }

        compose.waitUntil(5_000) {
            compose.onAllNodesWithText("Treino de hoje").fetchSemanticsNodes().isNotEmpty()
        }
        compose.onNodeWithText("Modo offline").assertDoesNotExist()
        compose.onNodeWithText("Conectar conta de IA").assertDoesNotExist()
        compose.onNodeWithText("Conversar").assertDoesNotExist()
        compose.onNodeWithText("Revisões pendentes (0)").assertDoesNotExist()
        compose.onNodeWithText("Analisar").assertDoesNotExist()
        compose.onNodeWithText("Histórico de casos").assertDoesNotExist()
        compose
            .onNodeWithText(
                "Seus casos gerados aparecerão aqui.",
            ).performScrollTo()
            .assertIsDisplayed()

        compose.onNodeWithText("Novo caso").performScrollTo().performClick()
        compose.onNodeWithText("Casos de referência").performScrollTo().performClick()

        assertEquals(1, abriuNovoCaso)
        assertEquals(1, abriuReferencias)
    }

    @Test
    fun telaInicioExibeRevisoesPendentesApenasQuandoMaiorQueZero() {
        var abriuRevisoes = 0
        val progressoComRevisoes =
            progressoCom(
                casos = emptyList(),
                casoDoDia = null,
                revisoesPendentes = 2,
            )

        compose.setContent {
            ContraprovaTema(ModoTema.CLARO) {
                TelaInicio(
                    progresso = progressoComRevisoes,
                    conectada = true,
                    onAbrirRevisoes = { abriuRevisoes++ },
                )
            }
        }

        compose.waitUntil(5_000) {
            compose.onAllNodesWithText("Revisões pendentes (2)").fetchSemanticsNodes().isNotEmpty()
        }
        compose.onNodeWithText("Revisões pendentes (2)").performScrollTo().performClick()
        assertEquals(1, abriuRevisoes)
    }

    @Test
    fun telaInicioNaoInterceptaBotaoVoltarDoSistema() {
        var voltouParaSistema = false
        val dispatcher = OnBackPressedDispatcher { voltouParaSistema = true }
        val owner =
            object : OnBackPressedDispatcherOwner, LifecycleOwner {
                // createUnsafe: o owner é montado na thread de teste, fora da main thread.
                private val registry =
                    LifecycleRegistry.createUnsafe(this).apply {
                        currentState = Lifecycle.State.RESUMED
                    }
                override val lifecycle: Lifecycle get() = registry
                override val onBackPressedDispatcher: OnBackPressedDispatcher get() = dispatcher
            }

        compose.setContent {
            CompositionLocalProvider(LocalOnBackPressedDispatcherOwner provides owner) {
                ContraprovaTema(ModoTema.CLARO) {
                    TelaInicio(
                        progresso = ProgressoVazio,
                        conectada = false,
                    )
                }
            }
        }

        compose.waitUntil(5_000) {
            compose.onAllNodesWithText("Modo offline").fetchSemanticsNodes().isNotEmpty()
        }
        compose.runOnIdle {
            dispatcher.onBackPressed()
        }
        assertTrue(voltouParaSistema)
    }

    @Test
    fun telaTreinoInterceptaGeracaoQuandoDesconectadaSemChamarGerador() {
        var chamadasGerador = 0
        val niveisInterceptados = mutableListOf<Nivel>()
        val gerador =
            object : GeradorCaso {
                override suspend fun gerar(nivel: Nivel): Caso {
                    chamadasGerador++
                    error("Nao deveria chamar gerador enquanto desconectada")
                }
            }
        val recomendacao =
            RecomendacaoDia(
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

        override suspend fun marcarFraco(
            id: String,
            motivo: String,
            agora: Long,
        ) = Unit
    }

    private object ProgressoVazio : ServicoProgresso {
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
        ): MapaPontosCegos = error("Não esperado")

        override suspend fun aposConversa(sessao: SessaoConversa) = Unit

        override suspend fun mapaDaSessao(
            sessaoId: String,
            sessaoAtualizadaEm: Long?,
        ): MapaPontosCegos? = null

        override suspend fun resumoInicio(agora: Long): ResumoInicio =
            ResumoInicio(
                casos = emptyList(),
                metricas = MetricasD9(0, 3),
                revisoesPendentes = 0,
                casoDoDia = null,
            )
    }

    private fun progressoCom(
        casos: List<Caso>,
        casoDoDia: Caso?,
        revisoesPendentes: Int,
        revisoesProximas: Int = 0,
        revisoesSuspensas: Int = 0,
    ): ServicoProgresso =
        object : ServicoProgresso {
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
            ): MapaPontosCegos = error("Não esperado")

            override suspend fun aposConversa(sessao: SessaoConversa) = Unit

            override suspend fun mapaDaSessao(
                sessaoId: String,
                sessaoAtualizadaEm: Long?,
            ): MapaPontosCegos? = null

            override suspend fun resumoInicio(agora: Long): ResumoInicio =
                ResumoInicio(
                    casos = casos,
                    metricas = MetricasD9(0, 3),
                    revisoesPendentes = revisoesPendentes,
                    revisoesProximas = revisoesProximas,
                    revisoesSuspensas = revisoesSuspensas,
                    casoDoDia = casoDoDia,
                )
        }

    private fun casoFicticio(
        id: String,
        nome: String,
        setor: String,
    ) = Caso(
        id = id,
        empresa = Empresa(nome, "$nome Ltda.", setor, "SP", 2012, 8, "Empresa totalmente fictícia"),
        nivel = Nivel.INICIANTE,
        incomum = false,
        pedido = Pedido("Capital de giro", 50_000, 12, "Reforço de caixa", 0),
        dre = Dre("2025", 100_000, 0, 100_000, 50_000, 20_000, 30_000, 0, 0, 30_000),
        balanco = Balanco("2025", 10, 10, 20, 10, 0, 10, 20, 30, 20, 0),
        fluxo = FluxoCaixa("2025", 30_000, 0, 0),
        dividas = emptyList(),
        garantias = emptyList(),
        documentosFaltantes = emptyList(),
        fatosOcultos = emptyList(),
        criadoEm = 1,
    )
}
