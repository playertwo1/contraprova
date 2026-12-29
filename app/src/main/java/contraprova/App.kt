package contraprova

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import contraprova.analise.SessaoAnalise
import contraprova.analise.TelaAnalise
import contraprova.android.BuildConfig
import contraprova.caso.Caso
import contraprova.caso.Nivel
import contraprova.caso.TelaCasoGerado
import contraprova.caso.TelaCasosReferencia
import contraprova.caso.TelaDossie
import contraprova.caso.TelaNovoCaso
import contraprova.caso.carregarDossiesReferenciaAssets
import contraprova.caso.garantirCasoReferenciaSalvo
import contraprova.config.TelaConfiguracoes
import contraprova.conta.TelaConta
import contraprova.conversa.*
import contraprova.dados.ConfigApp
import contraprova.dados.RegistroFalhas
import contraprova.dados.normalizarVelocidadeLeitura
import contraprova.diagnostico.TelaTesteIa
import contraprova.ia.EstadoConta
import contraprova.laboratorio.CASO_PARES
import contraprova.laboratorio.TelaLaboratorio
import contraprova.progresso.*
import contraprova.treino.ExerciciosRapidosViewModel
import contraprova.treino.RecomendacaoDia
import contraprova.treino.TelaExerciciosRapidos
import contraprova.treino.TelaTreino
import contraprova.treino.TreinoViewModel
import contraprova.treino.abrirRegistroTreino
import contraprova.treino.calcularPerfil
import contraprova.treino.carregarCasosReferenciaAssets
import contraprova.treino.novaSessaoAnalise
import contraprova.treino.novaSessaoConversa
import contraprova.treino.recomendarTreino
import contraprova.ui.ContraprovaTema
import contraprova.ui.EstadoCarregamento
import contraprova.ui.PainelErroLocal
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import java.util.UUID

@Composable
fun App(
    destinoNotificacao: Rota? = null,
    aoConsumirDestinoNotificacao: () -> Unit = {},
) {
    val navegacao = viewModel<NavegacaoViewModel>()
    val estadoNavegacao by navegacao.estado.collectAsState()
    val configApp by
        remember(Dependencias.repositorioConfig) {
            Dependencias.repositorioConfig.observar()
        }.collectAsState(initial = ConfigApp())
    ContraprovaTema(configApp.modoTema) {
        var conectada by remember {
            mutableStateOf(
                Dependencias.conta.estado() != EstadoConta.DESCONECTADA || Dependencias.contaGemini.conectada(),
            )
        }
        var rota by remember {
            val rotaInicial =
                runCatching {
                    Rota.valueOf(estadoNavegacao.rota)
                }.getOrDefault(Rota.INICIO)
            mutableStateOf(resolverRotaParaEstadoConta(rotaInicial, conectada))
        }
        val rotaAnteriorConta =
            runCatching { Rota.valueOf(estadoNavegacao.rotaAnteriorConta) }
                .getOrDefault(Rota.INICIO)
        var dialogoContaPendente by remember { mutableStateOf<AcaoIaPendente?>(null) }
        var gerarTreinoNivelPendente by remember { mutableStateOf<Nivel?>(null) }
        var casoSelecionado by remember { mutableStateOf<Caso?>(null) }
        var sessaoSelecionada by remember { mutableStateOf<SessaoAnalise?>(null) }
        var conversaSelecionada by remember { mutableStateOf<SessaoConversa?>(null) }
        var mensagemFocoReplay by remember { mutableStateOf<String?>(null) }
        var avisoInicial by remember { mutableStateOf<String?>(null) }
        var avisoRestauracao by remember { mutableStateOf<String?>(null) }
        var erroAcaoCaso by remember { mutableStateOf<String?>(null) }
        var mostrarAviso by remember { mutableStateOf(false) }
        var acaoAvisoPendente by remember { mutableStateOf<AcaoAvisoPendente?>(null) }
        var iniciandoAcaoDossie by remember { mutableStateOf(false) }
        var temAnaliseDoCaso by remember { mutableStateOf(false) }
        var revisoesPendentes by remember { mutableStateOf(0) }
        var recomendacao by remember { mutableStateOf<RecomendacaoDia?>(null) }
        val contexto = LocalContext.current
        val registroTreino = remember { abrirRegistroTreino(contexto) }
        val scope = rememberCoroutineScope()
        // A seleção abaixo nasce vazia quando a Activity é recriada; nada é gravado nem desenhado antes de restaurá-la.
        var restaurado by remember { mutableStateOf(false) }
        androidx.compose.runtime.LaunchedEffect(Unit) {
            navegacao.restaurar(
                scope,
                Dependencias.arquivoCasos,
                Dependencias.arquivoSessoes,
                Dependencias.arquivoConversas,
            ) {
                rotaRestaurada,
                caso,
                analise,
                conversa,
                ->
                val rotaEfetiva = resolverRotaParaEstadoConta(rotaRestaurada, conectada)
                rota = rotaEfetiva
                if (rotaEfetiva == rotaRestaurada) {
                    casoSelecionado = caso
                    sessaoSelecionada = analise
                    conversaSelecionada = conversa
                } else {
                    casoSelecionado = null
                    sessaoSelecionada = null
                    conversaSelecionada = null
                }
                restaurado = true
            }
        }
        androidx.compose.runtime.LaunchedEffect(destinoNotificacao, restaurado) {
            if (restaurado && destinoNotificacao != null) {
                navegacao.limparPilhaRetorno()
                rota = resolverRotaParaEstadoConta(destinoNotificacao, conectada)
                casoSelecionado = null
                sessaoSelecionada = null
                conversaSelecionada = null
                aoConsumirDestinoNotificacao()
            }
        }
        androidx.compose.runtime.LaunchedEffect(
            rota,
            casoSelecionado?.id,
            sessaoSelecionada?.id,
            conversaSelecionada?.id,
            estadoNavegacao.carregando,
            restaurado,
        ) {
            if (restaurado && !estadoNavegacao.carregando) {
                navegacao.atualizarContexto(
                    rota.name,
                    casoSelecionado?.id,
                    sessaoSelecionada?.id,
                    conversaSelecionada?.id,
                )
            }
        }
        val abrirContaManual: (Rota) -> Unit = { origem ->
            navegacao.limparAcaoIaPendente()
            dialogoContaPendente = null
            navegacao.definirRotaAnteriorConta(origem)
            navegacao.empilharRetorno(origem)
            rota = Rota.CONTA
        }
        val abrirNovoCaso: () -> Unit = {
            if (conectada) {
                rota = Rota.NOVO_CASO
            } else {
                dialogoContaPendente = AcaoIaPendente.NovoCaso
            }
        }
        val abrirTesteIa: () -> Unit = {
            if (conectada) {
                navegacao.definirVeioDeAjustesTeste(true)
                navegacao.empilharRetorno(Rota.AJUSTES)
                rota = Rota.TESTE_IA
            } else {
                dialogoContaPendente = AcaoIaPendente.TestarIa
            }
        }
        val abrirLaboratorio: () -> Unit = {
            if (BuildConfig.DEBUG) {
                rota = Rota.LABORATORIO
            }
        }
        val abrirAnalise: (Caso) -> Unit = { caso ->
            if (!conectada) {
                dialogoContaPendente = AcaoIaPendente.IniciarAnalise(caso)
            } else if (!iniciandoAcaoDossie) {
                iniciandoAcaoDossie = true
                erroAcaoCaso = null
                casoSelecionado = caso
                scope.launch {
                    try {
                        val existente = Dependencias.arquivoSessoes.doCaso(caso.id)
                        if (casoSelecionado?.id != caso.id) return@launch
                        if (existente != null) {
                            sessaoSelecionada = existente
                            rota = Rota.ANALISE
                        } else {
                            avisoInicial = Dependencias.avisoCota.aviso()
                            mostrarAviso = avisoInicial != null
                            acaoAvisoPendente =
                                AcaoAvisoPendente(ModoInicioAviso.ANALISE, caso.id).takeIf {
                                    avisoInicial != null
                                }
                            if (avisoInicial == null) {
                                iniciarAnalise(caso, {
                                    sessaoSelecionada = it
                                    rota = Rota.ANALISE
                                }, Dependencias.arquivoSessoes)
                            }
                        }
                    } catch (cancelamento: CancellationException) {
                        throw cancelamento
                    } catch (erro: Exception) {
                        RegistroFalhas.registrar("iniciar análise", erro)
                        erroAcaoCaso = "Não foi possível iniciar a análise. Tente novamente."
                    } finally {
                        iniciandoAcaoDossie = false
                    }
                }
            }
        }
        val abrirConversa: (Caso) -> Unit = { caso ->
            if (!conectada) {
                dialogoContaPendente = AcaoIaPendente.IniciarConversa(caso)
            } else if (!iniciandoAcaoDossie) {
                iniciandoAcaoDossie = true
                erroAcaoCaso = null
                casoSelecionado = caso
                scope.launch {
                    try {
                        val existente = Dependencias.arquivoConversas.doCaso(caso.id)
                        if (casoSelecionado?.id != caso.id) return@launch
                        if (existente != null && sessaoConversaPertenceAoCaso(caso.id, existente)) {
                            conversaSelecionada = existente
                            rota =
                                if (existente.persona == null) {
                                    Rota.PERSONA
                                } else if (existente.avaliacao != null) {
                                    Rota.RESULTADO_CONVERSA
                                } else {
                                    Rota.CONVERSA
                                }
                        } else {
                            avisoInicial = Dependencias.avisoCota.aviso()
                            mostrarAviso = avisoInicial != null
                            acaoAvisoPendente =
                                AcaoAvisoPendente(ModoInicioAviso.CONVERSA, caso.id).takeIf {
                                    avisoInicial != null
                                }
                            if (avisoInicial == null) {
                                iniciarConversa(caso, Dependencias.arquivoConversas) {
                                    conversaSelecionada = it
                                    rota = Rota.PERSONA
                                }
                            }
                        }
                    } catch (cancelamento: CancellationException) {
                        throw cancelamento
                    } catch (erro: Exception) {
                        RegistroFalhas.registrar("abrir conversa", erro)
                        erroAcaoCaso = "Não foi possível abrir a conversa. Tente novamente."
                    } finally {
                        iniciandoAcaoDossie = false
                    }
                }
            }
        }
        val retomarAcaoIaPendente: (AcaoIaPendente, Rota) -> Unit = { pendente, origem ->
            when (pendente) {
                AcaoIaPendente.NovoCaso -> rota = Rota.NOVO_CASO
                AcaoIaPendente.TestarIa -> {
                    navegacao.definirVeioDeAjustesTeste(true)
                    navegacao.empilharRetorno(Rota.AJUSTES)
                    rota = Rota.TESTE_IA
                }
                is AcaoIaPendente.GerarCasoTreino -> {
                    gerarTreinoNivelPendente = pendente.nivel
                    rota = Rota.TREINO
                }
                is AcaoIaPendente.IniciarAnalise -> {
                    casoSelecionado = pendente.caso
                    rota = Rota.DOSSIÊ
                    abrirAnalise(pendente.caso)
                }
                is AcaoIaPendente.IniciarConversa -> {
                    casoSelecionado = pendente.caso
                    rota = origem
                    abrirConversa(pendente.caso)
                }
            }
        }
        androidx.compose.runtime.LaunchedEffect(rota) {
            erroAcaoCaso = null
        }
        androidx.compose.runtime.LaunchedEffect(casoSelecionado?.id, rota) {
            temAnaliseDoCaso = casoSelecionado?.let { Dependencias.arquivoSessoes.doCaso(it.id) != null } ?: false
        }
        androidx.compose.runtime.LaunchedEffect(rota) {
            if (rota == Rota.TREINO) {
                recomendacao =
                    try {
                        recomendarTreino(
                            calcularPerfil(
                                Dependencias.arquivoSessoes.listar(),
                                Dependencias.arquivoConversas.listar(),
                                Dependencias.progresso.exportarMapas(),
                                Dependencias.progresso.exportarRevisoes(),
                            ),
                        )
                    } catch (cancelamento: CancellationException) {
                        throw cancelamento
                    } catch (_: Exception) {
                        recomendarTreino(
                            calcularPerfil(emptyList(), emptyList(), emptyList(), emptyList()),
                        )
                    }
            }
        }
        val voltarInicio: () -> Unit = {
            navegacao.limparPilhaRetorno()
            rota = Rota.INICIO
        }
        androidx.compose.runtime.LaunchedEffect(estadoNavegacao.erro) {
            estadoNavegacao.erro?.let {
                avisoRestauracao = it
                navegacao.limparErro()
            }
        }

        ConteinerPrincipalApp(
            rotaAtual = rota,
            aoSelecionarRota = { destino ->
                navegacao.selecionarAbaPrincipal(destino)
                rota = destino
            },
        ) {
            androidx.compose.runtime.CompositionLocalProvider(
                contraprova.ui.LocalAbrirConta provides { abrirContaManual(rota) },
            ) {
                if (estadoNavegacao.carregando || !restaurado) {
                    EstadoCarregamento(
                        "Restaurando sessão…",
                        Modifier.fillMaxSize().safeDrawingPadding(),
                    )
                } else {
                    when (rota) {
                        Rota.CONTA ->
                            TelaConta(
                                conta = Dependencias.conta,
                                contaGemini = Dependencias.contaGemini,
                                repositorioConfig = Dependencias.repositorioConfig,
                                onConcluido = {
                                    val estavaConectada = conectada
                                    val agoraConectada =
                                        Dependencias.conta.estado() != EstadoConta.DESCONECTADA ||
                                            Dependencias.contaGemini.conectada()
                                    conectada = agoraConectada
                                    val pendenteSalva = estadoNavegacao.acaoIaPendente
                                    navegacao.limparAcaoIaPendente()
                                    val origem = navegacao.desempilharRetorno(padrao = rotaAnteriorConta)
                                    if (agoraConectada && pendenteSalva != null) {
                                        scope.launch {
                                            val pendente =
                                                try {
                                                    pendenteSalva.resolver(
                                                        casoSelecionado,
                                                        Dependencias.arquivoCasos,
                                                    )
                                                } catch (cancelamento: CancellationException) {
                                                    throw cancelamento
                                                } catch (erro: Exception) {
                                                    RegistroFalhas.registrar("retomar ação de IA", erro)
                                                    null
                                                }
                                            when (
                                                val retorno =
                                                    resolverAposConclusaoConta(
                                                        estavaConectada,
                                                        agoraConectada,
                                                        origem,
                                                        pendente,
                                                    )
                                            ) {
                                                is RetornoConta.RetomarAcao ->
                                                    retomarAcaoIaPendente(retorno.acao, origem)
                                                is RetornoConta.Navegar -> rota = retorno.rota
                                            }
                                        }
                                    } else {
                                        when (
                                            val retorno =
                                                resolverAposConclusaoConta(
                                                    estavaConectada,
                                                    agoraConectada,
                                                    origem,
                                                    null,
                                                )
                                        ) {
                                            is RetornoConta.RetomarAcao ->
                                                retomarAcaoIaPendente(retorno.acao, origem)
                                            is RetornoConta.Navegar -> {
                                                if (!agoraConectada) {
                                                    navegacao.definirRotaAnteriorConta(Rota.INICIO)
                                                }
                                                rota = retorno.rota
                                            }
                                        }
                                    }
                                },
                                onVoltar = {
                                    navegacao.limparAcaoIaPendente()
                                    val origem = navegacao.desempilharRetorno(padrao = rotaAnteriorConta)
                                    rota = resolverAoVoltarDaConta(origem, conectada)
                                },
                            )
                        Rota.AJUSTES ->
                            TelaConfiguracoes(
                                repo = Dependencias.repositorioConfig,
                                onVoltar = voltarInicio,
                                configAtual = configApp,
                                abrirConta = { abrirContaManual(Rota.AJUSTES) },
                                casos = Dependencias.arquivoCasos,
                                sessoes = Dependencias.arquivoSessoes,
                                conversas = Dependencias.arquivoConversas,
                                progresso = Dependencias.progresso,
                                testarIa = abrirTesteIa,
                                abrirLaboratorio = abrirLaboratorio,
                                exibirLaboratorio = BuildConfig.DEBUG,
                                openAiConectada = Dependencias.conta.estado() != EstadoConta.DESCONECTADA,
                                geminiConectada = Dependencias.contaGemini.conectada(),
                            )
                        Rota.LABORATORIO ->
                            if (BuildConfig.DEBUG) {
                                TelaLaboratorio(
                                    onVoltar = { rota = Rota.AJUSTES },
                                    carregarCaso = {
                                        carregarDossiesReferenciaAssets(contexto.assets).first { it.id == CASO_PARES }
                                    },
                                )
                            } else {
                                androidx.compose.runtime.LaunchedEffect(Unit) {
                                    rota = Rota.AJUSTES
                                }
                            }
                        Rota.TESTE_IA ->
                            TelaTesteIa(
                                Dependencias.provedorIa,
                                Dependencias.repositorioConfig,
                                {
                                    val padrao = if (estadoNavegacao.veioDeAjustesTeste) Rota.AJUSTES else Rota.INICIO
                                    navegacao.definirVeioDeAjustesTeste(false)
                                    rota = navegacao.desempilharRetorno(padrao = padrao)
                                },
                                onSecundaria = {
                                    navegacao.selecionarAbaPrincipal(Rota.AJUSTES)
                                    rota = Rota.AJUSTES
                                },
                            )
                        Rota.CASOS ->
                            TelaHistorico(
                                arquivoCasos = Dependencias.arquivoCasos,
                                arquivoSessoes = Dependencias.arquivoSessoes,
                                arquivoConversas = Dependencias.arquivoConversas,
                                voltar = voltarInicio,
                                novoCaso = abrirNovoCaso,
                                modoSelecionado = estadoNavegacao.filtroModoCasos,
                                setorSelecionado = estadoNavegacao.filtroSetorCasos,
                                buscaAtual = estadoNavegacao.buscaCasos,
                                ordenacaoSelecionada = estadoNavegacao.ordenacaoCasos,
                                onModoSelecionado = navegacao::definirFiltroModoCasos,
                                onSetorSelecionado = navegacao::definirFiltroSetorCasos,
                                onBuscaAlterada = navegacao::definirBuscaCasos,
                                onOrdenacaoSelecionada = navegacao::definirOrdenacaoCasos,
                            ) {
                                navegacao.empilharRetorno(Rota.CASOS)
                                casoSelecionado = it
                                rota = Rota.DOSSIÊ
                            }
                        Rota.CASOS_REFERENCIA ->
                            TelaCasosReferencia(voltarInicio) { ref ->
                                scope.launch {
                                    casoSelecionado = garantirCasoReferenciaSalvo(ref, Dependencias.arquivoCasos)
                                    navegacao.empilharRetorno(Rota.CASOS_REFERENCIA)
                                    rota = Rota.DOSSIÊ
                                }
                            }
                        Rota.PROGRESSO ->
                            TelaProgresso(Dependencias.progresso, voltarInicio) {
                                rota = Rota.DIARIO
                            }
                        Rota.DIARIO -> TelaDiario(Dependencias.progresso) { rota = Rota.PROGRESSO }
                        Rota.REVISOES -> {
                            val fabricaRevisoes =
                                remember(Dependencias.progresso) {
                                    RevisoesViewModel.Factory(Dependencias.progresso)
                                }
                            val modeloRevisoes =
                                viewModel<RevisoesViewModel>(
                                    key = "revisoes",
                                    factory = fabricaRevisoes,
                                )
                            TelaRevisoes(
                                progresso = Dependencias.progresso,
                                modelo = modeloRevisoes,
                            ) {
                                modeloRevisoes.invalidar()
                                rota = Rota.INICIO
                            }
                        }
                        Rota.TREINO -> {
                            val fabricaTreino =
                                remember(Dependencias.geradorCaso, Dependencias.arquivoCasos) {
                                    TreinoViewModel.Factory(Dependencias.geradorCaso, Dependencias.arquivoCasos)
                                }
                            val modeloTreino = viewModel<TreinoViewModel>(key = "treino", factory = fabricaTreino)
                            val estadoTreino by modeloTreino.estado.collectAsState()
                            androidx.compose.runtime.LaunchedEffect(recomendacao) {
                                recomendacao?.let(modeloTreino::atualizarRecomendacao)
                            }
                            val recomendacaoAtual = recomendacao ?: estadoTreino.recomendacao
                            recomendacaoAtual?.let { rec ->
                                TelaTreino(
                                    rec,
                                    Dependencias.geradorCaso,
                                    Dependencias.arquivoCasos,
                                    onCasoGerado = {
                                        casoSelecionado = it
                                        rota = Rota.CASO_GERADO
                                    },
                                    onLivre = abrirNovoCaso,
                                    onExercicios = {
                                        navegacao.empilharRetorno(Rota.TREINO)
                                        rota = Rota.EXERCICIOS_RAPIDOS
                                    },
                                    onVoltar = voltarInicio,
                                    onAbrirAjustes = {
                                        navegacao.selecionarAbaPrincipal(Rota.AJUSTES)
                                        rota = Rota.AJUSTES
                                    },
                                    onAntesDeGerar = { nivel ->
                                        if (conectada) {
                                            true
                                        } else {
                                            dialogoContaPendente = AcaoIaPendente.GerarCasoTreino(nivel)
                                            false
                                        }
                                    },
                                    nivelGeracaoAutomatica = gerarTreinoNivelPendente,
                                    onGeracaoAutomaticaIniciada = { gerarTreinoNivelPendente = null },
                                    modelo = modeloTreino,
                                )
                            }
                                ?: EstadoCarregamento(
                                    "Calculando o treino…",
                                    Modifier.fillMaxSize().safeDrawingPadding(),
                                )
                        }
                        Rota.EXERCICIOS_RAPIDOS -> {
                            val fabricaExercicios =
                                remember(registroTreino, contexto) {
                                    ExerciciosRapidosViewModel.Factory(
                                        registro = registroTreino,
                                        carregar = { carregarCasosReferenciaAssets(contexto) },
                                    )
                                }
                            val modeloExercicios =
                                viewModel<ExerciciosRapidosViewModel>(
                                    key = "exercicios-rapidos",
                                    factory = fabricaExercicios,
                                )
                            TelaExerciciosRapidos(
                                registro = registroTreino,
                                onVoltar = { rota = navegacao.desempilharRetorno(padrao = Rota.INICIO) },
                                modelo = modeloExercicios,
                            )
                        }
                        Rota.NOVO_CASO ->
                            TelaNovoCaso(
                                Dependencias.geradorCaso,
                                Dependencias.arquivoCasos,
                                onCasoGerado = {
                                    casoSelecionado = it
                                    rota = Rota.CASO_GERADO
                                },
                                onVoltar = voltarInicio,
                                onSecundaria = { rota = Rota.AJUSTES },
                            )
                        Rota.CASO_GERADO ->
                            casoSelecionado?.let { caso ->
                                Column(Modifier.fillMaxSize()) {
                                    erroAcaoCaso?.let { mensagem ->
                                        PainelErroLocal(
                                            titulo = "Não foi possível abrir a conversa",
                                            mensagem = mensagem,
                                            modifier =
                                                Modifier.safeDrawingPadding().padding(
                                                    horizontal = 20.dp,
                                                    vertical = 12.dp,
                                                ),
                                            onDispensar = { erroAcaoCaso = null },
                                        )
                                    }
                                    Box(Modifier.weight(1f)) {
                                        TelaCasoGerado(caso, onAnalisar = {
                                            navegacao.empilharRetorno(Rota.CASO_GERADO)
                                            rota = Rota.DOSSIÊ
                                        }, onVoltar = voltarInicio, onConversar = { abrirConversa(caso) })
                                    }
                                }
                            } ?: run { rota = Rota.INICIO }
                        Rota.DOSSIÊ ->
                            casoSelecionado?.let { caso ->
                                TelaDossie(
                                    caso,
                                    Dependencias.arquivoCasos,
                                    { rota = navegacao.desempilharRetorno(padrao = Rota.INICIO) },
                                    onComecarAnalise = { abrirAnalise(caso) },
                                    textoAcaoAnalise = if (temAnaliseDoCaso) "Continuar análise" else "Começar análise",
                                    onConversar = { abrirConversa(caso) },
                                    acoesBloqueadas = iniciandoAcaoDossie || mostrarAviso || dialogoContaPendente != null,
                                    erroAcao = erroAcaoCaso,
                                    onDispensarErroAcao = { erroAcaoCaso = null },
                                )
                            } ?: run { rota = Rota.INICIO }
                        Rota.ANALISE -> {
                            val caso = casoSelecionado
                            val sessao = sessaoSelecionada
                            if (caso != null && sessao != null && sessao.casoId == caso.id) {
                                TelaAnalise(caso, sessao, Dependencias.investigador, Dependencias.arquivoSessoes, Dependencias.arquivoCasos, Dependencias.contraditor, Dependencias.avaliador, {
                                    rota = Rota.DOSSIÊ
                                }, voltarInicio, { atual ->
                                    sessaoSelecionada = atual
                                    navegacao.empilharRetorno(Rota.ANALISE)
                                    rota = Rota.MAPA
                                }, {
                                    navegacao.selecionarAbaPrincipal(Rota.AJUSTES)
                                    rota = Rota.AJUSTES
                                }, { atual -> Dependencias.progresso.mapaDaSessao(atual.id, atual.atualizadaEm) })
                            } else {
                                rota = Rota.INICIO
                            }
                        }
                        Rota.MAPA -> {
                            val c = casoSelecionado
                            val s = sessaoSelecionada
                            if (c != null && s != null) {
                                TelaMapaPontosCegos(
                                    s.id,
                                    c,
                                    s,
                                    Dependencias.progresso,
                                    { rota = navegacao.desempilharRetorno(padrao = Rota.ANALISE) },
                                    { id ->
                                        contraprova.progresso.CATALOGO_PONTOS
                                            .find {
                                                it.id == id
                                            }?.texto
                                            ?: id
                                    },
                                    { id ->
                                        contraprova.progresso.CATALOGO_PONTOS
                                            .find { it.id == id }
                                            ?.tipo
                                    },
                                    {
                                        navegacao.selecionarAbaPrincipal(Rota.AJUSTES)
                                        rota = Rota.AJUSTES
                                    },
                                )
                            } else {
                                rota = Rota.INICIO
                            }
                        }
                        Rota.PERSONA -> {
                            val c = casoSelecionado
                            val s = conversaSelecionada
                            if (c != null && s != null && sessaoConversaPertenceAoCaso(c.id, s)) {
                                TelaPersona(c, s, Dependencias.geradorPersona, Dependencias.arquivoConversas, {
                                    conversaSelecionada = it
                                }, {
                                    conversaSelecionada = it
                                    rota = Rota.CONVERSA
                                }, voltarInicio) {
                                    rota = Rota.AJUSTES
                                }
                            } else {
                                rota = Rota.INICIO
                            }
                        }
                        Rota.CONVERSA -> {
                            val c = casoSelecionado
                            val s = conversaSelecionada
                            if (c != null && s != null && sessaoConversaPertenceAoCaso(c.id, s)) {
                                TelaConversa(
                                    caso = c,
                                    inicial = s,
                                    cliente = Dependencias.clienteVirtual,
                                    arquivo = Dependencias.arquivoConversas,
                                    onSessao = { conversaSelecionada = it },
                                    onAvaliar = {
                                        conversaSelecionada = it
                                        rota = Rota.RESULTADO_CONVERSA
                                    },
                                    onVoltar = voltarInicio,
                                    onSecundaria = { rota = Rota.AJUSTES },
                                    treinadorIa = Dependencias.treinadorConversa,
                                    velocidadeLeituraInicial = configApp.velocidadeLeitura,
                                    onAlterarVelocidadeLeitura = { novaVelocidade ->
                                        val normalizada = normalizarVelocidadeLeitura(novaVelocidade)
                                        scope.launch {
                                            try {
                                                Dependencias.repositorioConfig.atualizar {
                                                    it.copy(velocidadeLeitura = normalizada)
                                                }
                                            } catch (e: CancellationException) {
                                                throw e
                                            } catch (e: Exception) {
                                                RegistroFalhas.registrar("salvar velocidade de leitura", e)
                                            }
                                        }
                                    },
                                )
                            } else {
                                rota = Rota.INICIO
                            }
                        }
                        Rota.RESULTADO_CONVERSA -> {
                            val c = casoSelecionado
                            val s = conversaSelecionada
                            if (c != null && s != null && sessaoConversaPertenceAoCaso(c.id, s)) {
                                TelaResultadoConversa(
                                    caso = c,
                                    inicial = s,
                                    avaliador = Dependencias.avaliadorConversa,
                                    arquivo = Dependencias.arquivoConversas,
                                    onSessao = { conversaSelecionada = it },
                                    onReplay = {
                                        mensagemFocoReplay = null
                                        conversaSelecionada = it
                                        rota = Rota.REPLAY
                                    },
                                    onVoltar = voltarInicio,
                                    aposAvaliar = { Dependencias.progresso.aposConversa(it) },
                                    onSecundaria = { rota = Rota.AJUSTES },
                                    onReplayEmMensagem = { atual, mensagemId ->
                                        mensagemFocoReplay = mensagemId
                                        conversaSelecionada = atual
                                        rota = Rota.REPLAY
                                    },
                                )
                            } else {
                                rota = Rota.INICIO
                            }
                        }
                        Rota.REPLAY ->
                            conversaSelecionada?.let { atual ->
                                TelaReplay(
                                    sessao = atual,
                                    onRepetir = { nova ->
                                        scope.launch {
                                            Dependencias.arquivoConversas.salvar(nova)
                                            mensagemFocoReplay = null
                                            conversaSelecionada = nova
                                            rota = if (nova.persona == null) Rota.PERSONA else Rota.CONVERSA
                                        }
                                    },
                                    mensagemDestacadaId = mensagemFocoReplay,
                                ) {
                                    mensagemFocoReplay = null
                                    rota = Rota.RESULTADO_CONVERSA
                                }
                            }
                                ?: run { rota = Rota.INICIO }
                        Rota.INICIO -> {
                            TelaInicio(
                                progresso = Dependencias.progresso,
                                avisoRestauracao = avisoRestauracao,
                                onDispensarAvisoRestauracao = { avisoRestauracao = null },
                                erroAcao = erroAcaoCaso,
                                onDispensarErroAcao = { erroAcaoCaso = null },
                                onResumoCarregado = { resumo, rec ->
                                    revisoesPendentes = resumo.revisoesPendentes
                                    recomendacao = rec
                                },
                                onAbrirTreino = { rota = Rota.TREINO },
                                onAbrirExerciciosRapidos = {
                                    navegacao.empilharRetorno(Rota.INICIO)
                                    rota = Rota.EXERCICIOS_RAPIDOS
                                },
                                onAbrirCaso = {
                                    navegacao.empilharRetorno(Rota.INICIO)
                                    casoSelecionado = it
                                    rota = Rota.DOSSIÊ
                                },
                                onConversar = { abrirConversa(it) },
                                onNovoCaso = abrirNovoCaso,
                                onAbrirRevisoes = { rota = Rota.REVISOES },
                                onAbrirCasosReferencia = { rota = Rota.CASOS_REFERENCIA },
                                onAbrirProgresso = { rota = Rota.PROGRESSO },
                                conectada = conectada,
                                onAbrirConta = { abrirContaManual(Rota.INICIO) },
                            )
                        }
                    }
                }
            }
        }
        DialogoContaNecessaria(
            acao = dialogoContaPendente,
            aoContinuarOffline = { dialogoContaPendente = null },
            aoConectar = { pendente ->
                dialogoContaPendente = null
                navegacao.definirAcaoIaPendente(pendente.paraSalva())
                navegacao.definirRotaAnteriorConta(rota)
                navegacao.empilharRetorno(rota)
                rota = Rota.CONTA
            },
        )
        if (mostrarAviso && acaoAvisoPendente != null) {
            DialogoAvisoCota(
                texto = avisoInicial.orEmpty(),
                acao = acaoAvisoPendente,
                aoDispensar = {
                    mostrarAviso = false
                    acaoAvisoPendente = null
                },
                aoConfirmar = { pendente ->
                    if (!iniciandoAcaoDossie) {
                        // O estado é limpo antes de iniciar trabalho assíncrono: um segundo toque não repete a ação.
                        acaoAvisoPendente = null
                        mostrarAviso = false
                        iniciandoAcaoDossie = true
                        erroAcaoCaso = null
                        scope.launch {
                            try {
                                val caso =
                                    Dependencias.arquivoCasos.buscar(pendente.casoId)
                                        ?: return@launch
                                when (pendente.modo) {
                                    ModoInicioAviso.ANALISE ->
                                        iniciarAnalise(caso, {
                                            sessaoSelecionada = it
                                            rota = Rota.ANALISE
                                        }, Dependencias.arquivoSessoes)
                                    ModoInicioAviso.CONVERSA ->
                                        iniciarConversa(
                                            caso,
                                            Dependencias.arquivoConversas,
                                        ) {
                                            conversaSelecionada = it
                                            rota = Rota.PERSONA
                                        }
                                }
                            } catch (cancelamento: CancellationException) {
                                throw cancelamento
                            } catch (erro: Exception) {
                                RegistroFalhas.registrar("iniciar sessão do dossiê", erro)
                                erroAcaoCaso = "Não foi possível iniciar a sessão. Tente novamente."
                            } finally {
                                iniciandoAcaoDossie = false
                            }
                        }
                    }
                },
            )
        }
    }
}

private suspend fun iniciarAnalise(
    caso: Caso,
    aoIniciar: (SessaoAnalise) -> Unit,
    arquivo: contraprova.analise.ArquivoSessoes,
) {
    val sessao =
        novaSessaoAnalise(
            caso.id,
            Dependencias.repositorioConfig.carregar(),
            System.currentTimeMillis(),
        ) {
            UUID.randomUUID().toString()
        }
    arquivo.salvar(sessao)
    aoIniciar(sessao)
}

private suspend fun iniciarConversa(
    caso: Caso,
    arquivo: ArquivoConversas,
    aoIniciar: (SessaoConversa) -> Unit,
) {
    val sessao =
        novaSessaoConversa(
            caso.id,
            Dependencias.repositorioConfig.carregar(),
            System.currentTimeMillis(),
        ) {
            UUID.randomUUID().toString()
        }
    arquivo.salvar(sessao)
    aoIniciar(sessao)
}

internal fun sessaoConversaPertenceAoCaso(
    casoId: String,
    sessao: SessaoConversa,
): Boolean = sessao.casoId == casoId
