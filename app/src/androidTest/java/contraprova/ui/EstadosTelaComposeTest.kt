package contraprova.ui

import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import contraprova.BarraNavegacaoPrincipal
import contraprova.Rota
import contraprova.TelaInicio
import contraprova.analise.ArquivoSessoes
import contraprova.analise.Avaliacao
import contraprova.analise.SessaoAnalise
import contraprova.caso.ArquivoCasos
import contraprova.caso.Balanco
import contraprova.caso.Caso
import contraprova.caso.Dre
import contraprova.caso.Empresa
import contraprova.caso.FluxoCaixa
import contraprova.caso.Nivel
import contraprova.caso.Pedido
import contraprova.caso.TelaDossie
import contraprova.conversa.ArquivoConversas
import contraprova.conversa.AvaliacaoConversa
import contraprova.conversa.SessaoConversa
import contraprova.dados.ModoTema
import contraprova.progresso.EntradaDiario
import contraprova.progresso.EstadoEsperadoRevisao
import contraprova.progresso.ItemRevisao
import contraprova.progresso.MapaPontosCegos
import contraprova.progresso.MetricasD9
import contraprova.progresso.OrigemRevisao
import contraprova.progresso.RespostaRevisao
import contraprova.progresso.ResumoInicio
import contraprova.progresso.ResumoSequencia
import contraprova.progresso.RetencaoRevisao
import contraprova.progresso.ServicoProgresso
import contraprova.progresso.TelaDiario
import contraprova.progresso.TelaHistorico
import contraprova.progresso.TelaProgresso
import contraprova.progresso.TelaRevisoes
import kotlinx.coroutines.CompletableDeferred
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import java.util.concurrent.atomic.AtomicInteger

class EstadosTelaComposeTest {
    @get:Rule val compose = createComposeRule()

    @Test
    fun telaInicioMostraCarregamentoSemFlashDeZerosEDepoisRecuperaDeErro() {
        val primeiraCarga = CompletableDeferred<ResumoInicio>()
        val tentativas = AtomicInteger(0)
        val mensagemErroResumo = "Não foi possível carregar o resumo inicial."
        val caso = casoFicticio("c1", "Metalúrgica Norte", "Indústria")
        val progresso =
            object : ProgressoBase() {
                override suspend fun resumoInicio(agora: Long): ResumoInicio =
                    when (tentativas.incrementAndGet()) {
                        1 -> primeiraCarga.await()
                        2 -> throw IllegalStateException("Falha simulada no resumo")
                        else ->
                            ResumoInicio(
                                casos = listOf(caso),
                                metricas = MetricasD9(sessoesNaSemana = 2, metaSemanal = 3),
                                revisoesPendentes = 1,
                                casoDoDia = caso,
                            )
                    }
            }

        var avisoDispensado = false
        compose.setContent {
            ContraprovaTema(ModoTema.CLARO) {
                TelaInicio(
                    progresso = progresso,
                    avisoRestauracao = if (avisoDispensado) null else "Sessão anterior indisponível",
                    onDispensarAvisoRestauracao = { avisoDispensado = true },
                )
            }
        }

        // Enquanto carrega, exibe indicador de carregamento e não mostra valores padrão zerados.
        compose.onNodeWithText("Carregando seu resumo…").assertIsDisplayed()
        compose.onNodeWithText("0 de 3 sessões nesta semana").assertDoesNotExist()
        compose.onNodeWithText("Você está em dia com seus casos.").assertDoesNotExist()
        compose.onNodeWithText("Sessão anterior indisponível").assertIsDisplayed()
        compose.onNodeWithText("Dispensar").performClick()

        // Completa com erro na primeira carga falhando o Deferred: a tela mostra só a mensagem fixa.
        primeiraCarga.completeExceptionally(IllegalStateException("Erro ao abrir banco"))
        compose.waitUntil(5_000) {
            compose.onAllNodesWithText(mensagemErroResumo).fetchSemanticsNodes().isNotEmpty()
        }
        assertEquals(0, compose.onAllNodesWithText("Erro ao abrir banco").fetchSemanticsNodes().size)
        compose.onNodeWithText("Tentar de novo").performClick()
        compose.waitUntil(5_000) { tentativas.get() == 2 }
        compose.waitUntil(5_000) {
            compose.onAllNodesWithText(mensagemErroResumo).fetchSemanticsNodes().isNotEmpty()
        }
        assertEquals(0, compose.onAllNodesWithText("Falha simulada no resumo").fetchSemanticsNodes().size)
        compose.onNodeWithText("Tentar de novo").performClick()
        compose.waitUntil(5_000) {
            compose
                .onAllNodesWithText(
                    "2 de 3 sessões nesta semana",
                ).fetchSemanticsNodes()
                .isNotEmpty()
        }
        compose
            .onNodeWithText(
                "Metalúrgica Norte",
            ).performScrollTo()
            .assertIsDisplayed()
        compose.onNodeWithText("Abrir caso").performScrollTo().assertIsDisplayed()
    }

    @Test
    fun telaInicioExibeResumoCompactoDeSequenciaEProtecaoSemanal() {
        val progresso =
            object : ProgressoBase() {
                override suspend fun resumoInicio(agora: Long): ResumoInicio =
                    ResumoInicio(
                        metricas =
                            MetricasD9(
                                sessoesNaSemana = 2,
                                metaSemanal = 3,
                                sequencia =
                                    ResumoSequencia(
                                        diasConsecutivos = 4,
                                        melhorSequenciaDias = 7,
                                        protecaoUsadaNaSemana = false,
                                    ),
                            ),
                    )
            }

        compose.setContent {
            ContraprovaTema(ModoTema.CLARO) {
                TelaInicio(progresso = progresso)
            }
        }

        compose.waitUntil(5_000) {
            compose.onAllNodesWithText("4 dias seguidos").fetchSemanticsNodes().isNotEmpty()
        }
        compose.onNodeWithText("4 dias seguidos").assertIsDisplayed()
        compose.onNodeWithText("Proteção disponível").assertIsDisplayed()
        compose
            .onNodeWithContentDescription(
                "Sequência atual: 4 dias seguidos. Proteção semanal disponível.",
            ).assertIsDisplayed()
    }

    @Test
    fun telaInicioAbreProgressoAoTocarNoResumoDeSequencia() {
        var abriuProgresso = 0
        val progresso =
            object : ProgressoBase() {
                override suspend fun resumoInicio(agora: Long): ResumoInicio =
                    ResumoInicio(
                        metricas =
                            MetricasD9(
                                sessoesNaSemana = 2,
                                metaSemanal = 3,
                                sequencia =
                                    ResumoSequencia(
                                        diasConsecutivos = 4,
                                        melhorSequenciaDias = 7,
                                        protecaoUsadaNaSemana = false,
                                    ),
                            ),
                    )
            }

        compose.setContent {
            ContraprovaTema(ModoTema.CLARO) {
                TelaInicio(
                    progresso = progresso,
                    onAbrirProgresso = { abriuProgresso++ },
                )
            }
        }

        val descricao = "Sequência atual: 4 dias seguidos. Proteção semanal disponível."
        compose.waitUntil(5_000) {
            compose.onAllNodesWithText("4 dias seguidos").fetchSemanticsNodes().isNotEmpty()
        }
        compose
            .onNodeWithContentDescription(descricao)
            .assert(SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.Button))
            .performClick()

        assertEquals(1, abriuProgresso)
    }

    @Test
    fun telaHistoricoExibeEstadoVazioEFiltradoVazioComLimparFiltrosENovoCaso() {
        var toquesNovoCaso = 0
        val casoIndustria = casoFicticio("c1", "Metalúrgica Norte", "Indústria")
        val casos =
            object : ArquivoCasos {
                override suspend fun salvar(caso: Caso) = Unit

                override suspend fun buscar(id: String): Caso? = casoIndustria.takeIf { it.id == id }

                override suspend fun listar(): List<Caso> = listOf(casoIndustria)

                override suspend fun marcarFraco(
                    id: String,
                    motivo: String,
                    agora: Long,
                ) = Unit
            }
        val sessoes =
            object : ArquivoSessoes {
                override suspend fun salvar(sessao: SessaoAnalise) = Unit

                override suspend fun buscar(id: String): SessaoAnalise? = null

                override suspend fun listar(): List<SessaoAnalise> = emptyList()

                override suspend fun doCaso(casoId: String): SessaoAnalise? = null
            }
        val conversas =
            object : ArquivoConversas {
                override suspend fun salvar(sessao: SessaoConversa) = Unit

                override suspend fun buscar(id: String): SessaoConversa? = null

                override suspend fun listar(): List<SessaoConversa> = emptyList()

                override suspend fun doCaso(casoId: String): SessaoConversa? = null
            }

        compose.setContent {
            ContraprovaTema(ModoTema.CLARO) {
                TelaHistorico(
                    arquivoCasos = casos,
                    arquivoSessoes = sessoes,
                    arquivoConversas = conversas,
                    voltar = {},
                    novoCaso = { toquesNovoCaso++ },
                    abrir = {},
                )
            }
        }

        compose.waitUntil(5_000) {
            compose
                .onAllNodesWithText("Metalúrgica Norte")
                .fetchSemanticsNodes()
                .isNotEmpty()
        }
        compose.onNodeWithText("Não praticado").assertIsDisplayed()
        // Filtra por Análise (sem sessões) -> estado vazio filtrado.
        compose.onNodeWithText("Análise").performClick()
        compose.onNodeWithText("Nenhum caso com estes filtros").assertIsDisplayed()
        compose.onNodeWithText("Novo caso").performClick()
        assertEquals(1, toquesNovoCaso)

        // Limpar filtros restaura o caso listado.
        compose.onNodeWithText("Limpar filtros").performClick()
        compose.onNodeWithText("Metalúrgica Norte").assertIsDisplayed()
    }

    @Test
    fun telaHistoricoExibeBuscaOrdenacaoESelosDeNotaEStatus() {
        val casoHorizonte =
            casoFicticio("c1", "Distribuidora Horizonte", "Comércio", Nivel.INTERMEDIARIO, criadoEm = 100L)
        val casoClinica =
            casoFicticio("c2", "Clínica Vida Plena", "Serviços", Nivel.AVANCADO, criadoEm = 200L)
        val casoPadaria =
            casoFicticio("c3", "Padaria São Bento", "Comércio", Nivel.INICIANTE, criadoEm = 300L)
        val listaCasos = listOf(casoHorizonte, casoClinica, casoPadaria)
        val casos =
            object : ArquivoCasos {
                override suspend fun salvar(caso: Caso) = Unit

                override suspend fun buscar(id: String): Caso? = listaCasos.firstOrNull { it.id == id }

                override suspend fun listar(): List<Caso> = listaCasos

                override suspend fun marcarFraco(
                    id: String,
                    motivo: String,
                    agora: Long,
                ) = Unit
            }
        val listaSessoes =
            listOf(
                SessaoAnalise(
                    "a1",
                    "c1",
                    avaliacao = Avaliacao(emptyList(), 68, emptyList(), emptyList(), emptyList(), emptyList(), 500L),
                    criadaEm = 400L,
                    atualizadaEm = 500L,
                ),
                SessaoAnalise(
                    "a2",
                    "c2",
                    avaliacao = Avaliacao(emptyList(), 86, emptyList(), emptyList(), emptyList(), emptyList(), 450L),
                    criadaEm = 400L,
                    atualizadaEm = 450L,
                ),
            )
        val listaConversas =
            listOf(
                SessaoConversa(
                    "v1",
                    "c1",
                    avaliacao = AvaliacaoConversa(emptyList(), 54, "", emptyList(), 510L),
                    criadaEm = 400L,
                    atualizadaEm = 510L,
                ),
                SessaoConversa(
                    "v2",
                    "c2",
                    avaliacao = null,
                    criadaEm = 400L,
                    atualizadaEm = 460L,
                ),
            )
        val sessoes =
            object : ArquivoSessoes {
                override suspend fun salvar(sessao: SessaoAnalise) = Unit

                override suspend fun buscar(id: String): SessaoAnalise? = null

                override suspend fun listar(): List<SessaoAnalise> = listaSessoes

                override suspend fun doCaso(casoId: String): SessaoAnalise? = null
            }
        val conversas =
            object : ArquivoConversas {
                override suspend fun salvar(sessao: SessaoConversa) = Unit

                override suspend fun buscar(id: String): SessaoConversa? = null

                override suspend fun listar(): List<SessaoConversa> = listaConversas

                override suspend fun doCaso(casoId: String): SessaoConversa? = null
            }

        compose.setContent {
            ContraprovaTema(ModoTema.CLARO) {
                TelaHistorico(
                    arquivoCasos = casos,
                    arquivoSessoes = sessoes,
                    arquivoConversas = conversas,
                    voltar = {},
                    abrir = {},
                )
            }
        }

        compose.waitUntil(5_000) {
            compose.onAllNodesWithText("Distribuidora Horizonte").fetchSemanticsNodes().isNotEmpty()
        }
        compose.onNodeWithText("Análise 68/100", substring = true).assertIsDisplayed()
        compose.onNodeWithText("Conversa 54/100", substring = true).assertIsDisplayed()
        compose.onNodeWithText("Análise 86/100", substring = true).assertIsDisplayed()
        compose.onNodeWithText("Conversa em andamento", substring = true).assertIsDisplayed()

        compose.onNodeWithText("Setor e ordem").performClick()

        // Ordenar por Não praticados traz Padaria São Bento ao topo.
        compose.onNodeWithText("Não praticados").performClick()
        compose.onNodeWithText("Padaria São Bento").assertIsDisplayed()
        compose.onNodeWithText("Não praticado").assertIsDisplayed()

        // Ordenar por Menor nota e buscar por empresa.
        compose.onNodeWithText("Menor nota").performClick()
        compose.onNodeWithText("Ocultar filtros de setor e ordem").performClick()
        compose.onNodeWithContentDescription("Buscar caso").performClick()
        compose.onNode(hasSetTextAction()).performTextInput("clinica")
        // A busca espera a digitação parar antes de filtrar.
        compose.waitUntil(5_000) {
            compose.onAllNodesWithText("Distribuidora Horizonte").fetchSemanticsNodes().isEmpty()
        }
        compose.onNodeWithText("Clínica Vida Plena").assertIsDisplayed()

        // Limpar busca restaura a lista completa.
        compose.onNodeWithContentDescription("Limpar busca").performClick()
        compose.onNodeWithText("Distribuidora Horizonte").assertIsDisplayed()
    }

    @Test
    fun telaHistoricoVaziaMostraAcaoNovoCaso() {
        var toquesNovoCaso = 0
        val casosVazios =
            object : ArquivoCasos {
                override suspend fun salvar(caso: Caso) = Unit

                override suspend fun buscar(id: String): Caso? = null

                override suspend fun listar(): List<Caso> = emptyList()

                override suspend fun marcarFraco(
                    id: String,
                    motivo: String,
                    agora: Long,
                ) = Unit
            }
        val sessoes =
            object : ArquivoSessoes {
                override suspend fun salvar(sessao: SessaoAnalise) = Unit

                override suspend fun buscar(id: String): SessaoAnalise? = null

                override suspend fun listar(): List<SessaoAnalise> = emptyList()

                override suspend fun doCaso(casoId: String): SessaoAnalise? = null
            }
        val conversas =
            object : ArquivoConversas {
                override suspend fun salvar(sessao: SessaoConversa) = Unit

                override suspend fun buscar(id: String): SessaoConversa? = null

                override suspend fun listar(): List<SessaoConversa> = emptyList()

                override suspend fun doCaso(casoId: String): SessaoConversa? = null
            }

        compose.setContent {
            ContraprovaTema(ModoTema.CLARO) {
                TelaHistorico(
                    arquivoCasos = casosVazios,
                    arquivoSessoes = sessoes,
                    arquivoConversas = conversas,
                    voltar = {},
                    novoCaso = { toquesNovoCaso++ },
                    abrir = {},
                )
            }
        }

        compose.waitUntil(5_000) {
            compose.onAllNodesWithText("Nenhum caso salvo ainda").fetchSemanticsNodes().isNotEmpty()
        }
        compose.onNodeWithText("Novo caso").performClick()
        assertEquals(1, toquesNovoCaso)
    }

    @Test
    fun telaRevisoesNaoPiscaVazioDuranteCargaEMostraErroAoResponder() {
        val carga = CompletableDeferred<List<ItemRevisao>>()
        val item =
            ItemRevisao("rev-1", OrigemRevisao.PONTO_CEGO, "p1", "Explicação fictícia", 0, 1L)
        val progresso =
            object : ProgressoBase() {
                override suspend fun revisoesPendentes(agora: Long): List<ItemRevisao> = carga.await()

                override suspend fun responderRevisao(
                    id: String,
                    resposta: RespostaRevisao,
                    agora: Long,
                    permitirAntecipada: Boolean,
                    estadoEsperado: EstadoEsperadoRevisao?,
                ): Unit = throw IllegalStateException("Erro ao gravar revisão")
            }

        compose.setContent {
            ContraprovaTema(ModoTema.CLARO) {
                TelaRevisoes(progresso = progresso, voltar = {})
            }
        }

        compose.onNodeWithText("Carregando revisões…").assertIsDisplayed()
        compose.onNodeWithText("Você não tem revisões pendentes.").assertDoesNotExist()

        carga.complete(listOf(item))
        compose.waitUntil(5_000) {
            compose.onAllNodesWithText("Mostrar resposta").fetchSemanticsNodes().isNotEmpty()
        }
        compose.onNodeWithText("Mostrar resposta").performClick()
        compose.waitUntil(5_000) {
            compose.onAllNodesWithText("Acertei").fetchSemanticsNodes().isNotEmpty()
        }
        compose.onNodeWithText("Acertei").performClick()
        compose.waitUntil(5_000) {
            compose
                .onAllNodesWithText("Não foi possível salvar sua resposta. Tente novamente.")
                .fetchSemanticsNodes()
                .isNotEmpty()
        }
        assertEquals(0, compose.onAllNodesWithText("Erro ao gravar revisão").fetchSemanticsNodes().size)
        compose.onNodeWithText("Dispensar").performClick()
        compose.onNodeWithText("Não foi possível salvar sua resposta. Tente novamente.").assertDoesNotExist()
    }

    @Test
    fun telaRevisoesNaoRecarregaRetencaoDuasVezesAoContinuar() {
        val chamadasRetencao = AtomicInteger(0)
        val chamadasPendentes = AtomicInteger(0)
        val item1 =
            ItemRevisao("rev-1", OrigemRevisao.PONTO_CEGO, "s1:ciclo_caixa", "Explicação 1", 0, 1L)
        val item2 =
            ItemRevisao("rev-2", OrigemRevisao.PONTO_CEGO, "s2:sazonalidade", "Explicação 2", 0, 2L)
        val pendentes = mutableListOf(item1, item2)
        val progresso =
            object : ProgressoBase() {
                override suspend fun revisoesPendentes(agora: Long): List<ItemRevisao> {
                    chamadasPendentes.incrementAndGet()
                    return pendentes.toList()
                }

                override suspend fun responderRevisao(
                    id: String,
                    resposta: RespostaRevisao,
                    agora: Long,
                    permitirAntecipada: Boolean,
                    estadoEsperado: EstadoEsperadoRevisao?,
                ) {
                    pendentes.removeAll { it.id == id }
                }

                override suspend fun retencaoRevisoes(): RetencaoRevisao {
                    val n = chamadasRetencao.incrementAndGet()
                    return if (n == 1) RetencaoRevisao(0) else RetencaoRevisao(total = 1, acertei = 1)
                }
            }

        compose.setContent {
            ContraprovaTema(ModoTema.CLARO) {
                TelaRevisoes(progresso = progresso, voltar = {})
            }
        }

        compose.waitUntil(5_000) {
            compose.onAllNodesWithText("Mostrar resposta").fetchSemanticsNodes().isNotEmpty()
        }
        compose.onNodeWithText("1 de 2").assertIsDisplayed()
        compose.onNodeWithText("Mostrar resposta").performClick()
        compose.waitUntil(5_000) {
            compose.onAllNodesWithText("Acertei").fetchSemanticsNodes().isNotEmpty()
        }
        assertEquals(1, chamadasRetencao.get())
        assertEquals(1, chamadasPendentes.get())

        compose.onNodeWithText("Acertei").performClick()
        compose.waitUntil(5_000) {
            compose.onAllNodesWithText("Desfazer").fetchSemanticsNodes().isNotEmpty()
        }
        // Cada resposta relê a retenção uma única vez; a fila é atualizada em memória, sem reler as pendentes.
        compose.waitForIdle()
        assertEquals(2, chamadasRetencao.get())
        assertEquals(1, chamadasPendentes.get())
        compose.onNodeWithText("1 de 1").assertIsDisplayed()
        compose.onNodeWithText("Mostrar resposta").assertIsDisplayed()
    }

    @Test
    fun telaProgressoEDiarioMostramCarregamentoEstadoVazioERecuperacaoDeErro() {
        val tentativasMetricas = AtomicInteger(0)
        val progresso =
            object : ProgressoBase() {
                override suspend fun metricas(agora: Long): MetricasD9 {
                    if (tentativasMetricas.incrementAndGet() ==
                        1
                    ) {
                        throw IllegalStateException("Erro nas métricas")
                    }
                    return MetricasD9(sessoesNaSemana = 1, metaSemanal = 3)
                }

                override suspend fun diario(): List<EntradaDiario> = emptyList()

                override suspend fun registrarDiario(
                    texto: String,
                    pontoId: String?,
                    agora: Long,
                ): Unit = throw IllegalStateException("Erro ao salvar diário")
            }

        compose.setContent {
            ContraprovaTema(ModoTema.ESCURO) {
                TelaProgresso(progresso = progresso, voltar = {}, abrirDiario = {})
            }
        }

        compose.waitUntil(5_000) {
            compose.onAllNodesWithText("Não foi possível carregar seu progresso.").fetchSemanticsNodes().isNotEmpty()
        }
        assertEquals(0, compose.onAllNodesWithText("Erro nas métricas").fetchSemanticsNodes().size)
        compose.onNodeWithText("Tentar de novo").performClick()
        compose.waitUntil(5_000) {
            compose
                .onAllNodesWithText(
                    "Hábito · 1 de 3 sessões nesta semana",
                ).fetchSemanticsNodes()
                .isNotEmpty()
        }
    }

    @Test
    fun telaDiarioExibeEstadoVazioEErroAoRegistrar() {
        val progresso =
            object : ProgressoBase() {
                override suspend fun diario(): List<EntradaDiario> = emptyList()

                override suspend fun registrarDiario(
                    texto: String,
                    pontoId: String?,
                    agora: Long,
                ): Unit = throw IllegalStateException("Falha ao gravar no diário")
            }

        compose.setContent {
            ContraprovaTema(ModoTema.CLARO) {
                TelaDiario(progresso = progresso, voltar = {})
            }
        }

        compose.waitUntil(5_000) {
            compose
                .onAllNodesWithText(
                    "Nenhum registro no diário ainda",
                ).fetchSemanticsNodes()
                .isNotEmpty()
        }
        compose.onNode(hasSetTextAction()).performTextInput("Perguntar sobre prazo de estoque")
        compose.onNodeWithText("Guardar").performClick()
        compose.waitUntil(5_000) {
            compose
                .onAllNodesWithText(
                    "Não foi possível salvar o registro no diário. Tente novamente.",
                ).fetchSemanticsNodes()
                .isNotEmpty()
        }
        assertEquals(0, compose.onAllNodesWithText("Falha ao gravar no diário").fetchSemanticsNodes().size)
    }

    @Test
    fun telaDiarioInsereNovaEntradaNoTopoSemRecarregarTodoODiario() {
        val chamadasDiario = AtomicInteger(0)
        val chamadasRegistrar = AtomicInteger(0)
        val progresso =
            object : ProgressoBase() {
                override suspend fun diario(): List<EntradaDiario> {
                    chamadasDiario.incrementAndGet()
                    return listOf(EntradaDiario("d-antiga", "Registro anterior", null, 100L))
                }

                override suspend fun registrarDiario(
                    texto: String,
                    pontoId: String?,
                    agora: Long,
                ) {
                    chamadasRegistrar.incrementAndGet()
                }
            }

        compose.setContent {
            ContraprovaTema(ModoTema.CLARO) {
                TelaDiario(progresso = progresso, voltar = {})
            }
        }

        compose.waitUntil(5_000) {
            compose.onAllNodesWithText("Registro anterior").fetchSemanticsNodes().isNotEmpty()
        }
        assertEquals(1, chamadasDiario.get())

        compose.onNode(hasSetTextAction()).performTextInput("Nova anotação do comitê")
        compose.onNodeWithText("Guardar").performClick()

        compose.waitUntil(5_000) {
            compose.onAllNodesWithText("Nova anotação do comitê").fetchSemanticsNodes().isNotEmpty()
        }
        compose.onNodeWithText("Registro anterior").assertIsDisplayed()
        assertEquals(1, chamadasRegistrar.get())
        // Não deve chamar diario() de novo após registrar.
        assertEquals(1, chamadasDiario.get())
    }

    @Test
    fun telaDossieRecuperaDeErroEmMarcarFracoComTentarDeNovo() {
        val chamadas = AtomicInteger(0)
        val caso = casoFicticio("c1", "Armazém Aurora", "Comércio")
        val arquivo =
            object : ArquivoCasos {
                override suspend fun salvar(caso: Caso) = Unit

                override suspend fun buscar(id: String): Caso? = null

                override suspend fun listar(): List<Caso> = listOf(caso)

                override suspend fun marcarFraco(
                    id: String,
                    motivo: String,
                    agora: Long,
                ) {
                    if (chamadas.incrementAndGet() ==
                        1
                    ) {
                        throw IllegalStateException("Falha ao marcar fraco")
                    }
                }
            }

        compose.setContent {
            ContraprovaTema(ModoTema.CLARO) {
                TelaDossie(casoInicial = caso, arquivo = arquivo, onVoltar = {})
            }
        }

        compose.onNodeWithText("Caso fraco").performScrollTo().performClick()
        compose.onNodeWithText("Pouco realista").performClick()
        compose.onNodeWithText("Confirmar").performClick()
        compose.waitUntil(5_000) {
            compose
                .onAllNodesWithText("Não foi possível marcar o caso como fraco. Tente novamente.")
                .fetchSemanticsNodes()
                .isNotEmpty()
        }
        assertEquals(0, compose.onAllNodesWithText("Falha ao marcar fraco").fetchSemanticsNodes().size)
        compose.onNodeWithText("Tentar de novo").performScrollTo().performClick()
        compose.waitUntil(5_000) {
            compose
                .onAllNodesWithText(
                    "Caso marcado como fraco: Pouco realista",
                ).fetchSemanticsNodes()
                .isNotEmpty()
        }
    }

    @Test
    fun barraNavegacaoPrincipalExibeQuatroAbasNoTemaClaroEEscuro() {
        var selecionada = Rota.CASOS
        compose.setContent {
            ContraprovaTema(ModoTema.ESCURO) {
                BarraNavegacaoPrincipal(rotaAtual = selecionada, aoSelecionar = {
                    selecionada = it
                })
            }
        }
        compose.onNodeWithText("Início").assertIsDisplayed()
        compose.onNodeWithText("Casos").assertIsDisplayed().assertIsSelected()
        compose.onNodeWithText("Progresso").assertIsDisplayed()
        compose.onNodeWithText("Clientes").assertIsDisplayed()
        compose.onNodeWithText("Ajustes").assertDoesNotExist()
    }

    private open class ProgressoBase : ServicoProgresso {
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
    }

    private fun casoFicticio(
        id: String,
        nome: String,
        setor: String,
        nivel: Nivel = Nivel.INICIANTE,
        criadoEm: Long = 1,
    ) = Caso(
        id = id,
        empresa = Empresa(nome, "$nome Ltda.", setor, "SP", 2010, 5, "Caso totalmente fictício"),
        nivel = nivel,
        incomum = false,
        pedido = Pedido("Giro", 1000, 12, "Estoque", 0),
        dre = Dre("2026", 0, 0, 0, 0, 0, 0, 0, 0, 0),
        balanco = Balanco("2026", 0, 0, 0, 0, 0, 0, 0, 0, 0, 0),
        fluxo = FluxoCaixa("2026", 0, 0, 0),
        dividas = emptyList(),
        garantias = emptyList(),
        documentosFaltantes = emptyList(),
        fatosOcultos = emptyList(),
        criadoEm = criadoEm,
    )
}
