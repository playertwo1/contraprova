package contraprova

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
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
import contraprova.treino.recomendarOuPadrao
import contraprova.ui.ContraprovaTema
import contraprova.ui.EstadoCarregamento
import contraprova.ui.LocalAbrirConta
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
        var conectada by remember { mutableStateOf(algumaContaConectada()) }
        var rota by remember { mutableStateOf(resolverRotaParaEstadoConta(rotaDe(estadoNavegacao.rota), conectada)) }
        var dialogoContaPendente by remember { mutableStateOf<AcaoIaPendente?>(null) }
        var gerarTreinoNivelPendente by remember { mutableStateOf<Nivel?>(null) }
        var casoSelecionado by remember { mutableStateOf<Caso?>(null) }
        var sessaoSelecionada by remember { mutableStateOf<SessaoAnalise?>(null) }
        var conversaSelecionada by remember { mutableStateOf<SessaoConversa?>(null) }
        var mensagemFocoReplay by remember { mutableStateOf<String?>(null) }
        var avisoRestauracao by remember { mutableStateOf<String?>(null) }
        var erroAcaoCaso by remember { mutableStateOf<String?>(null) }
        var avisoCota by remember { mutableStateOf("") }
        var acaoAvisoPendente by remember { mutableStateOf<AcaoAvisoPendente?>(null) }
        var iniciandoAcaoDossie by remember { mutableStateOf(false) }
        var temAnaliseDoCaso by remember { mutableStateOf(false) }
        var recomendacao by remember { mutableStateOf<RecomendacaoDia?>(null) }
        val contexto = LocalContext.current
        val registroTreino = remember { abrirRegistroTreino(contexto) }
        val scope = rememberCoroutineScope()
        // A seleção abaixo nasce vazia quando a Activity é recriada; nada é gravado nem desenhado antes de restaurá-la.
        var restaurado by remember { mutableStateOf(false) }
        LaunchedEffect(Unit) {
            navegacao.restaurar(
                scope,
                Dependencias.arquivoCasos,
                Dependencias.arquivoSessoes,
                Dependencias.arquivoConversas,
            ) { rotaRestaurada, caso, analise, conversa ->
                rota = resolverRotaParaEstadoConta(rotaRestaurada, conectada)
                val mesmaRota = rota == rotaRestaurada
                casoSelecionado = caso.takeIf { mesmaRota }
                sessaoSelecionada = analise.takeIf { mesmaRota }
                conversaSelecionada = conversa.takeIf { mesmaRota }
                restaurado = true
            }
        }
        LaunchedEffect(destinoNotificacao, restaurado) {
            if (restaurado && destinoNotificacao != null) {
                navegacao.limparPilhaRetorno()
                rota = resolverRotaParaEstadoConta(destinoNotificacao, conectada)
                casoSelecionado = null
                sessaoSelecionada = null
                conversaSelecionada = null
                aoConsumirDestinoNotificacao()
            }
        }
        LaunchedEffect(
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

        fun irParaAjustes() {
            navegacao.selecionarAbaPrincipal(Rota.AJUSTES)
            rota = Rota.AJUSTES
        }

        fun voltarInicio() {
            navegacao.limparPilhaRetorno()
            rota = Rota.INICIO
        }

        /** Abre [destino] guardando [origem] para o Voltar. */
        fun abrirDe(
            origem: Rota,
            destino: Rota,
        ) {
            navegacao.empilharRetorno(origem)
            rota = destino
        }

        fun irParaConta(origem: Rota) {
            navegacao.definirRotaAnteriorConta(origem)
            abrirDe(origem, Rota.CONTA)
        }

        fun abrirContaManual(origem: Rota) {
            navegacao.limparAcaoIaPendente()
            dialogoContaPendente = null
            irParaConta(origem)
        }

        fun irParaTesteIa() {
            navegacao.definirVeioDeAjustesTeste(true)
            abrirDe(Rota.AJUSTES, Rota.TESTE_IA)
        }

        /** Só segue com uma conta de IA; sem ela, pergunta antes. */
        fun comConta(
            acao: AcaoIaPendente,
            seguir: () -> Unit,
        ) {
            if (conectada) seguir() else dialogoContaPendente = acao
        }

        fun abrirNovoCaso() = comConta(AcaoIaPendente.NovoCaso) { rota = Rota.NOVO_CASO }

        suspend fun iniciarSessao(
            caso: Caso,
            modo: ModoInicioAviso,
        ) {
            val config = Dependencias.repositorioConfig.carregar()
            val agora = System.currentTimeMillis()
            val novoId = { UUID.randomUUID().toString() }
            when (modo) {
                ModoInicioAviso.ANALISE -> {
                    val sessao = novaSessaoAnalise(caso.id, config, agora, novoId)
                    Dependencias.arquivoSessoes.salvar(sessao)
                    sessaoSelecionada = sessao
                    rota = Rota.ANALISE
                }
                ModoInicioAviso.CONVERSA -> {
                    val sessao = novaSessaoConversa(caso.id, config, agora, novoId)
                    Dependencias.arquivoConversas.salvar(sessao)
                    conversaSelecionada = sessao
                    rota = Rota.PERSONA
                }
            }
        }

        suspend fun avisarCotaOuIniciar(
            caso: Caso,
            modo: ModoInicioAviso,
        ) {
            val aviso = Dependencias.avisoCota.aviso() ?: return iniciarSessao(caso, modo)
            avisoCota = aviso
            acaoAvisoPendente = AcaoAvisoPendente(modo, caso.id)
        }

        /** Uma ação do dossiê por vez: toques durante o trabalho são ignorados. */
        fun executarAcaoDossie(
            operacao: String,
            falha: String,
            preparar: () -> Unit,
            acao: suspend () -> Unit,
        ) {
            if (iniciandoAcaoDossie) return
            iniciandoAcaoDossie = true
            erroAcaoCaso = null
            preparar()
            scope.launch {
                try {
                    acao()
                } catch (cancelamento: CancellationException) {
                    throw cancelamento
                } catch (erro: Exception) {
                    RegistroFalhas.registrar(operacao, erro)
                    erroAcaoCaso = falha
                } finally {
                    iniciandoAcaoDossie = false
                }
            }
        }

        fun abrirAnalise(caso: Caso) =
            comConta(AcaoIaPendente.IniciarAnalise(caso)) {
                executarAcaoDossie(
                    "iniciar análise",
                    "Não foi possível iniciar a análise. Tente novamente.",
                    preparar = { casoSelecionado = caso },
                ) {
                    val existente = Dependencias.arquivoSessoes.doCaso(caso.id)
                    if (casoSelecionado?.id != caso.id) return@executarAcaoDossie
                    if (existente == null) return@executarAcaoDossie avisarCotaOuIniciar(caso, ModoInicioAviso.ANALISE)
                    sessaoSelecionada = existente
                    rota = Rota.ANALISE
                }
            }

        fun abrirConversa(caso: Caso) =
            comConta(AcaoIaPendente.IniciarConversa(caso)) {
                executarAcaoDossie(
                    "abrir conversa",
                    "Não foi possível abrir a conversa. Tente novamente.",
                    preparar = { casoSelecionado = caso },
                ) {
                    val existente = Dependencias.arquivoConversas.doCaso(caso.id)
                    if (casoSelecionado?.id != caso.id) return@executarAcaoDossie
                    if (existente == null || !sessaoConversaPertenceAoCaso(caso.id, existente)) {
                        return@executarAcaoDossie avisarCotaOuIniciar(caso, ModoInicioAviso.CONVERSA)
                    }
                    conversaSelecionada = existente
                    rota =
                        when {
                            existente.persona == null -> Rota.PERSONA
                            existente.avaliacao != null -> Rota.RESULTADO_CONVERSA
                            else -> Rota.CONVERSA
                        }
                }
            }

        fun retomarAcaoIaPendente(
            pendente: AcaoIaPendente,
            origem: Rota,
        ) {
            when (pendente) {
                AcaoIaPendente.NovoCaso -> rota = Rota.NOVO_CASO
                AcaoIaPendente.TestarIa -> irParaTesteIa()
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

        fun concluirConta() {
            val estavaConectada = conectada
            conectada = algumaContaConectada()
            val salva = estadoNavegacao.acaoIaPendente
            navegacao.limparAcaoIaPendente()
            val origem = navegacao.desempilharRetorno(padrao = rotaDe(estadoNavegacao.rotaAnteriorConta))

            fun seguir(pendente: AcaoIaPendente?) {
                when (val retorno = resolverAposConclusaoConta(estavaConectada, conectada, origem, pendente)) {
                    is RetornoConta.RetomarAcao -> retomarAcaoIaPendente(retorno.acao, origem)
                    is RetornoConta.Navegar -> rota = retorno.rota
                }
            }

            if (!conectada) navegacao.definirRotaAnteriorConta(Rota.INICIO)
            if (!conectada || salva == null) return seguir(null)
            scope.launch {
                val pendente =
                    try {
                        salva.resolver(casoSelecionado, Dependencias.arquivoCasos)
                    } catch (cancelamento: CancellationException) {
                        throw cancelamento
                    } catch (erro: Exception) {
                        RegistroFalhas.registrar("retomar ação de IA", erro)
                        null
                    }
                seguir(pendente)
            }
        }

        LaunchedEffect(rota) {
            erroAcaoCaso = null
        }
        LaunchedEffect(casoSelecionado?.id, rota) {
            temAnaliseDoCaso = casoSelecionado?.let { Dependencias.arquivoSessoes.doCaso(it.id) } != null
        }
        LaunchedEffect(rota) {
            if (rota == Rota.TREINO) {
                recomendacao =
                    recomendarOuPadrao {
                        calcularPerfil(
                            Dependencias.arquivoSessoes.listar(),
                            Dependencias.arquivoConversas.listar(),
                            Dependencias.progresso.exportarMapas(),
                            Dependencias.progresso.exportarRevisoes(),
                        )
                    }
            }
        }
        LaunchedEffect(estadoNavegacao.erro) {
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
            CompositionLocalProvider(
                LocalAbrirConta provides { abrirContaManual(rota) },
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
                                onConcluido = ::concluirConta,
                                onVoltar = {
                                    navegacao.limparAcaoIaPendente()
                                    val origem = navegacao.desempilharRetorno(padrao = rotaDe(estadoNavegacao.rotaAnteriorConta))
                                    rota = resolverAoVoltarDaConta(origem, conectada)
                                },
                            )
                        Rota.AJUSTES ->
                            TelaConfiguracoes(
                                repo = Dependencias.repositorioConfig,
                                onVoltar = ::voltarInicio,
                                configAtual = configApp,
                                abrirConta = { abrirContaManual(Rota.AJUSTES) },
                                casos = Dependencias.arquivoCasos,
                                sessoes = Dependencias.arquivoSessoes,
                                conversas = Dependencias.arquivoConversas,
                                progresso = Dependencias.progresso,
                                testarIa = { comConta(AcaoIaPendente.TestarIa, ::irParaTesteIa) },
                                abrirLaboratorio = { if (BuildConfig.DEBUG) rota = Rota.LABORATORIO },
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
                                LaunchedEffect(Unit) {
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
                                onSecundaria = ::irParaAjustes,
                            )
                        Rota.CASOS ->
                            TelaHistorico(
                                arquivoCasos = Dependencias.arquivoCasos,
                                arquivoSessoes = Dependencias.arquivoSessoes,
                                arquivoConversas = Dependencias.arquivoConversas,
                                voltar = ::voltarInicio,
                                novoCaso = ::abrirNovoCaso,
                                modoSelecionado = estadoNavegacao.filtroModoCasos,
                                setorSelecionado = estadoNavegacao.filtroSetorCasos,
                                buscaAtual = estadoNavegacao.buscaCasos,
                                ordenacaoSelecionada = estadoNavegacao.ordenacaoCasos,
                                onModoSelecionado = navegacao::definirFiltroModoCasos,
                                onSetorSelecionado = navegacao::definirFiltroSetorCasos,
                                onBuscaAlterada = navegacao::definirBuscaCasos,
                                onOrdenacaoSelecionada = navegacao::definirOrdenacaoCasos,
                            ) {
                                casoSelecionado = it
                                abrirDe(Rota.CASOS, Rota.DOSSIÊ)
                            }
                        Rota.CASOS_REFERENCIA ->
                            TelaCasosReferencia(::voltarInicio) { ref ->
                                scope.launch {
                                    casoSelecionado = garantirCasoReferenciaSalvo(ref, Dependencias.arquivoCasos)
                                    abrirDe(Rota.CASOS_REFERENCIA, Rota.DOSSIÊ)
                                }
                            }
                        Rota.PROGRESSO ->
                            TelaProgresso(Dependencias.progresso, ::voltarInicio) { rota = Rota.DIARIO }
                        Rota.DIARIO -> TelaDiario(Dependencias.progresso) { rota = Rota.PROGRESSO }
                        Rota.REVISOES -> {
                            val modeloRevisoes = viewModel(key = "revisoes") { RevisoesViewModel(Dependencias.progresso) }
                            TelaRevisoes(
                                progresso = Dependencias.progresso,
                                modelo = modeloRevisoes,
                            ) {
                                modeloRevisoes.invalidar()
                                rota = Rota.INICIO
                            }
                        }
                        Rota.TREINO -> {
                            val modeloTreino = viewModel(key = "treino") { TreinoViewModel(Dependencias.geradorCaso, Dependencias.arquivoCasos) }
                            val estadoTreino by modeloTreino.estado.collectAsState()
                            LaunchedEffect(recomendacao) {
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
                                    onLivre = ::abrirNovoCaso,
                                    onExercicios = { abrirDe(Rota.TREINO, Rota.EXERCICIOS_RAPIDOS) },
                                    onVoltar = ::voltarInicio,
                                    onAbrirAjustes = ::irParaAjustes,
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
                            val modeloExercicios =
                                viewModel(key = "exercicios-rapidos") {
                                    ExerciciosRapidosViewModel(registroTreino, { carregarCasosReferenciaAssets(contexto) })
                                }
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
                                onVoltar = ::voltarInicio,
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
                                        TelaCasoGerado(caso, { abrirDe(Rota.CASO_GERADO, Rota.DOSSIÊ) }, ::voltarInicio, onConversar = { abrirConversa(caso) })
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
                                    acoesBloqueadas = iniciandoAcaoDossie || acaoAvisoPendente != null || dialogoContaPendente != null,
                                    erroAcao = erroAcaoCaso,
                                    onDispensarErroAcao = { erroAcaoCaso = null },
                                )
                            } ?: run { rota = Rota.INICIO }
                        Rota.ANALISE -> {
                            val caso = casoSelecionado
                            val sessao = sessaoSelecionada
                            if (caso != null && sessao != null && sessao.casoId == caso.id) {
                                TelaAnalise(
                                    caso,
                                    sessao,
                                    Dependencias.investigador,
                                    Dependencias.arquivoSessoes,
                                    Dependencias.arquivoCasos,
                                    Dependencias.contraditor,
                                    Dependencias.avaliador,
                                    onDossie = { rota = Rota.DOSSIÊ },
                                    onInicio = ::voltarInicio,
                                    onMapaPontosCegos = {
                                        sessaoSelecionada = it
                                        abrirDe(Rota.ANALISE, Rota.MAPA)
                                    },
                                    onSecundaria = ::irParaAjustes,
                                    carregarMapaPontosCegos = { Dependencias.progresso.mapaDaSessao(it.id, it.atualizadaEm) },
                                )
                            } else {
                                rota = Rota.INICIO
                            }
                        }
                        Rota.MAPA -> {
                            val caso = casoSelecionado
                            val sessao = sessaoSelecionada
                            if (caso != null && sessao != null) {
                                TelaMapaPontosCegos(
                                    sessao.id,
                                    caso,
                                    sessao,
                                    Dependencias.progresso,
                                    { rota = navegacao.desempilharRetorno(padrao = Rota.ANALISE) },
                                    { id -> pontoDoCatalogo(id)?.texto ?: id },
                                    { id -> pontoDoCatalogo(id)?.tipo },
                                    ::irParaAjustes,
                                )
                            } else {
                                rota = Rota.INICIO
                            }
                        }
                        Rota.PERSONA -> {
                            val caso = casoSelecionado
                            val conversa = conversaSelecionada
                            if (caso != null && conversa != null && sessaoConversaPertenceAoCaso(caso.id, conversa)) {
                                TelaPersona(
                                    caso,
                                    conversa,
                                    Dependencias.geradorPersona,
                                    Dependencias.arquivoConversas,
                                    onSessao = { conversaSelecionada = it },
                                    onComecar = {
                                        conversaSelecionada = it
                                        rota = Rota.CONVERSA
                                    },
                                    onVoltar = ::voltarInicio,
                                    onSecundaria = { rota = Rota.AJUSTES },
                                )
                            } else {
                                rota = Rota.INICIO
                            }
                        }
                        Rota.CONVERSA -> {
                            val caso = casoSelecionado
                            val conversa = conversaSelecionada
                            if (caso != null && conversa != null && sessaoConversaPertenceAoCaso(caso.id, conversa)) {
                                TelaConversa(
                                    caso = caso,
                                    inicial = conversa,
                                    cliente = Dependencias.clienteVirtual,
                                    arquivo = Dependencias.arquivoConversas,
                                    onSessao = { conversaSelecionada = it },
                                    onAvaliar = {
                                        conversaSelecionada = it
                                        rota = Rota.RESULTADO_CONVERSA
                                    },
                                    onVoltar = ::voltarInicio,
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
                            val caso = casoSelecionado
                            val conversa = conversaSelecionada
                            if (caso != null && conversa != null && sessaoConversaPertenceAoCaso(caso.id, conversa)) {
                                TelaResultadoConversa(
                                    caso = caso,
                                    inicial = conversa,
                                    avaliador = Dependencias.avaliadorConversa,
                                    arquivo = Dependencias.arquivoConversas,
                                    onSessao = { conversaSelecionada = it },
                                    onReplay = {
                                        mensagemFocoReplay = null
                                        conversaSelecionada = it
                                        rota = Rota.REPLAY
                                    },
                                    onVoltar = ::voltarInicio,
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
                                onResumoCarregado = { recomendacao = it },
                                onAbrirTreino = { rota = Rota.TREINO },
                                onAbrirExerciciosRapidos = { abrirDe(Rota.INICIO, Rota.EXERCICIOS_RAPIDOS) },
                                onAbrirCaso = {
                                    casoSelecionado = it
                                    abrirDe(Rota.INICIO, Rota.DOSSIÊ)
                                },
                                onConversar = { abrirConversa(it) },
                                onNovoCaso = ::abrirNovoCaso,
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
                irParaConta(rota)
            },
        )
        DialogoAvisoCota(
            texto = avisoCota,
            acao = acaoAvisoPendente,
            aoDispensar = { acaoAvisoPendente = null },
            aoConfirmar = { pendente ->
                executarAcaoDossie(
                    "iniciar sessão do dossiê",
                    "Não foi possível iniciar a sessão. Tente novamente.",
                    // O aviso fecha antes do trabalho assíncrono: um segundo toque não repete a ação.
                    preparar = { acaoAvisoPendente = null },
                ) { Dependencias.arquivoCasos.buscar(pendente.casoId)?.let { iniciarSessao(it, pendente.modo) } }
            },
        )
    }
}

private fun algumaContaConectada() = Dependencias.conta.estado() != EstadoConta.DESCONECTADA || Dependencias.contaGemini.conectada()

private fun rotaDe(nome: String): Rota = Rota.entries.find { it.name == nome } ?: Rota.INICIO

internal fun sessaoConversaPertenceAoCaso(
    casoId: String,
    sessao: SessaoConversa,
): Boolean = sessao.casoId == casoId
