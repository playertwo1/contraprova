package contraprova

import androidx.activity.compose.BackHandler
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
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import contraprova.abertura.TelaAbertura
import contraprova.abertura.TelaPrimeiraDecisao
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
import contraprova.caso.rememberMarcacaoCaso
import contraprova.clientes.TelaClientes
import contraprova.clientes.TelaFichaCliente
import contraprova.clientes.TelaPrepararEncontro
import contraprova.clientes.criarSessaoEncontro
import contraprova.config.TelaConfiguracoes
import contraprova.conta.TelaConta
import contraprova.conversa.*
import contraprova.dados.ConfigApp
import contraprova.dados.RegistroFalhas
import contraprova.dados.normalizarVelocidadeLeitura
import contraprova.diagnostico.TelaTesteIa
import contraprova.ia.EstadoConta
import contraprova.ia.Papel
import contraprova.laboratorio.CASO_PARES
import contraprova.laboratorio.TelaLaboratorio
import contraprova.progresso.*
import contraprova.registro.TipoEventoUso
import contraprova.treino.ExerciciosRapidosViewModel
import contraprova.treino.RecomendacaoDia
import contraprova.treino.TelaExerciciosRapidos
import contraprova.treino.TelaTreino
import contraprova.treino.TipoExercicioRapido
import contraprova.treino.TreinoViewModel
import contraprova.treino.abrirRegistroTreino
import contraprova.treino.calcularPerfil
import contraprova.treino.carregarCasosReferenciaAssets
import contraprova.treino.modeloDoPapel
import contraprova.treino.novaSessaoAnalise
import contraprova.treino.novaSessaoConversa
import contraprova.treino.recomendarOuPadrao
import contraprova.ui.ContraprovaTema
import contraprova.ui.EstadoCarregamento
import contraprova.ui.LocalAbrirConta
import contraprova.ui.LocalAnimacoes
import contraprova.ui.PainelErroLocal
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.util.UUID

@Composable
fun App(
    destinoNotificacao: Rota? = null,
    aoConsumirDestinoNotificacao: () -> Unit = {},
    aberturaFria: Boolean = false,
    oferecerPrimeiraDecisao: Boolean = aberturaFria,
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
        var tipoExercicioPendente by rememberSaveable { mutableStateOf<TipoExercicioRapido?>(null) }
        var gerarTreinoNivelPendente by remember { mutableStateOf<Nivel?>(null) }
        var casoSelecionado by remember { mutableStateOf<Caso?>(null) }
        var sessaoSelecionada by remember { mutableStateOf<SessaoAnalise?>(null) }
        var conversaSelecionada by remember { mutableStateOf<SessaoConversa?>(null) }
        var clienteSelecionadoId by remember { mutableStateOf(estadoNavegacao.clienteSelecionadoId) }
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
        val marcacao = rememberMarcacaoCaso(casoSelecionado?.id, Dependencias.arquivoMarcas)
        // A seleção abaixo nasce vazia quando a Activity é recriada; nada é gravado nem desenhado antes de restaurá-la.
        var restaurado by remember { mutableStateOf(false) }
        val notificacaoAtual by rememberUpdatedState(destinoNotificacao)
        val animacoes = LocalAnimacoes.current
        var tempoAberturaCumprido by remember { mutableStateOf(!aberturaFria) }
        LaunchedEffect(animacoes) {
            if (aberturaFria && animacoes && !tempoAberturaCumprido) delay(650)
            tempoAberturaCumprido = true
        }
        val exibirAbertura = aberturaFria && (!restaurado || (animacoes && !tempoAberturaCumprido))
        LaunchedEffect(Unit) {
            val rotaInicial = rotaDe(estadoNavegacao.rota)
            navegacao.restaurar(
                scope,
                Dependencias.arquivoCasos,
                Dependencias.arquivoSessoes,
                Dependencias.arquivoConversas,
            ) { rotaRestaurada, caso, analise, conversa ->
                rota =
                    resolverRotaParaEstadoConta(
                        rotaRestaurada,
                        conectada,
                        resultadoSalvo = analise?.avaliacao != null || conversa?.avaliacao != null,
                    )
                val mesmaRota = rota == rotaRestaurada
                casoSelecionado = caso.takeIf { mesmaRota }
                sessaoSelecionada = analise.takeIf { mesmaRota }
                conversaSelecionada = conversa.takeIf { mesmaRota }
                scope.launch {
                    try {
                        val config = Dependencias.repositorioConfig.carregar()
                        val encontroAtivo =
                            if (rota == Rota.INICIO && conversaSelecionada == null && notificacaoAtual == null && conectada) {
                                config.encontroAtivoId
                                    ?.takeIf(String::isNotBlank)
                                    ?.let { id -> Dependencias.arquivoConversas.buscar(id) }
                                    ?.takeIf { it.ehEncontro && it.avaliacao == null && it.encerramento == null }
                            } else {
                                null
                            }
                        if (encontroAtivo != null) {
                            val casoSintetico = casoSinteticoDaSessao(encontroAtivo)
                            if (casoSintetico != null) {
                                clienteSelecionadoId = encontroAtivo.clienteId
                                navegacao.definirClienteSelecionado(encontroAtivo.clienteId)
                                casoSelecionado = casoSintetico
                                conversaSelecionada = encontroAtivo
                                rota = Rota.CONVERSA
                                navegacao.atualizarContexto(Rota.CONVERSA.name, null, null, encontroAtivo.id)
                            } else {
                                Dependencias.repositorioConfig.atualizar { it.copy(encontroAtivoId = null) }
                            }
                        } else if (config.encontroAtivoId != null && rota == Rota.INICIO && conversaSelecionada == null) {
                            Dependencias.repositorioConfig.atualizar { it.copy(encontroAtivoId = null) }
                        }
                        if (rota == Rota.INICIO &&
                            oferecerPrimeiraDecisao &&
                            deveMostrarPrimeiraDecisao(rotaInicial, notificacaoAtual, conectada, false, false)
                        ) {
                            val temCaso = !config.primeiraDecisaoVista && Dependencias.arquivoCasos.listar().isNotEmpty()
                            if (deveMostrarPrimeiraDecisao(rotaInicial, notificacaoAtual, conectada, temCaso, config.primeiraDecisaoVista)) {
                                Dependencias.repositorioConfig.atualizar { it.copy(primeiraDecisaoVista = true) }
                                if (notificacaoAtual == null) {
                                    rota = Rota.PRIMEIRA_DECISAO
                                    navegacao.atualizarContexto(rota.name, null, null, null)
                                }
                            }
                        }
                    } catch (cancelamento: CancellationException) {
                        throw cancelamento
                    } catch (erro: Exception) {
                        RegistroFalhas.registrar("preparar retomada inicial", erro)
                    }
                    restaurado = true
                }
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
            conversaSelecionada?.id,
            conversaSelecionada?.ehEncontro,
            conversaSelecionada?.avaliacao,
            conversaSelecionada?.encerramento,
            restaurado,
        ) {
            if (!restaurado) return@LaunchedEffect
            val ativoId =
                conversaSelecionada
                    ?.takeIf {
                        rota == Rota.CONVERSA && it.ehEncontro && it.avaliacao == null && it.encerramento == null
                    }?.id
            try {
                Dependencias.repositorioConfig.atualizar { atual ->
                    if (atual.encontroAtivoId == ativoId) atual else atual.copy(encontroAtivoId = ativoId)
                }
            } catch (cancelamento: CancellationException) {
                throw cancelamento
            } catch (erro: Exception) {
                RegistroFalhas.registrar("atualizar encontro ativo", erro)
            }
        }
        LaunchedEffect(
            rota,
            casoSelecionado?.id,
            sessaoSelecionada?.id,
            conversaSelecionada?.id,
            conversaSelecionada?.ehEncontro,
            estadoNavegacao.carregando,
            restaurado,
        ) {
            if (restaurado && !estadoNavegacao.carregando) {
                navegacao.atualizarContexto(
                    rota.name,
                    casoSelecionado?.id?.takeUnless { conversaSelecionada?.ehEncontro == true },
                    sessaoSelecionada?.id,
                    conversaSelecionada?.id,
                )
            }
        }

        fun irParaAjustes() {
            navegacao.abrirAjustes(rota)
            rota = Rota.AJUSTES
        }

        fun resultadoAberto(destino: Rota): Boolean =
            when (destino) {
                Rota.ANALISE, Rota.MAPA -> sessaoSelecionada?.avaliacao != null
                Rota.RESULTADO_CONVERSA, Rota.REPLAY -> conversaSelecionada?.avaliacao != null
                else -> false
            }

        fun voltarDosAjustes() {
            val destino = navegacao.desempilharRetorno()
            rota = resolverRotaParaEstadoConta(destino, conectada, resultadoSalvo = resultadoAberto(destino))
        }

        fun voltarDaConversa() {
            val topo = estadoNavegacao.pilhaRetorno.lastOrNull()
            if (topo == Rota.CLIENTES.name || topo == Rota.FICHA_CLIENTE.name || topo == Rota.CASOS.name) {
                rota = navegacao.desempilharRetorno()
            } else {
                navegacao.limparPilhaRetorno()
                rota = Rota.INICIO
            }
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

        /** Relê as credenciais: a conta pode mudar sem passar por [concluirConta]. */
        fun contaPronta(): Boolean {
            conectada = algumaContaConectada()
            return conectada
        }

        /** Só segue com uma conta de IA; sem ela, pergunta antes. */
        fun comConta(
            acao: AcaoIaPendente,
            seguir: () -> Unit,
        ) {
            if (contaPronta()) seguir() else dialogoContaPendente = acao
        }

        fun abrirNovoCaso() = comConta(AcaoIaPendente.NovoCaso) { rota = Rota.NOVO_CASO }

        fun abrirCliente(clienteId: String) {
            clienteSelecionadoId = clienteId
            navegacao.definirClienteSelecionado(clienteId)
            abrirDe(rota, Rota.FICHA_CLIENTE)
        }

        fun abrirPrepararEncontro(clienteId: String) {
            clienteSelecionadoId = clienteId
            navegacao.definirClienteSelecionado(clienteId)
            abrirDe(Rota.FICHA_CLIENTE, Rota.PREPARAR_ENCONTRO)
        }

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

        fun abrirAnalise(
            caso: Caso,
            sessaoId: String? = null,
        ) {
            executarAcaoDossie(
                "iniciar análise",
                "Não foi possível iniciar a análise. Tente novamente.",
                preparar = { casoSelecionado = caso },
            ) {
                val existente =
                    if (sessaoId == null) {
                        Dependencias.arquivoSessoes.doCaso(caso.id)
                    } else {
                        Dependencias.arquivoSessoes.buscar(sessaoId)?.takeIf { it.casoId == caso.id }
                            ?: error("Análise não encontrada")
                    }
                if (casoSelecionado?.id != caso.id) return@executarAcaoDossie
                // Resultado já avaliado é leitura e abre sem conta (D16).
                if (existente?.avaliacao == null && !contaPronta()) {
                    dialogoContaPendente = AcaoIaPendente.IniciarAnalise(caso, sessaoId)
                    return@executarAcaoDossie
                }
                if (existente == null) return@executarAcaoDossie avisarCotaOuIniciar(caso, ModoInicioAviso.ANALISE)
                sessaoSelecionada = existente
                rota = Rota.ANALISE
            }
        }

        fun abrirConversa(
            caso: Caso,
            sessaoId: String? = null,
        ) {
            executarAcaoDossie(
                "abrir conversa",
                "Não foi possível abrir a conversa. Tente novamente.",
                preparar = { casoSelecionado = caso },
            ) {
                val existente =
                    if (sessaoId == null) {
                        Dependencias.arquivoConversas.doCaso(caso.id)
                    } else {
                        Dependencias.arquivoConversas
                            .buscar(sessaoId)
                            ?.takeIf { sessaoConversaPertenceAoCaso(caso.id, it) }
                            ?: error("Conversa não encontrada")
                    }
                if (casoSelecionado?.id != caso.id) return@executarAcaoDossie
                if (existente?.avaliacao == null && !contaPronta()) {
                    dialogoContaPendente = AcaoIaPendente.IniciarConversa(caso, sessaoId)
                    return@executarAcaoDossie
                }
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

        fun abrirEncontro(
            sessaoId: String,
            origemExplicita: Rota? = null,
        ) {
            val origem = origemExplicita ?: rota
            executarAcaoDossie(
                "abrir encontro",
                "Não foi possível abrir o encontro. Tente novamente.",
                preparar = {},
            ) {
                val existente =
                    Dependencias.arquivoConversas.buscar(sessaoId)?.takeIf { it.ehEncontro }
                        ?: error("Encontro não encontrado")
                if (existente.avaliacao == null && !contaPronta()) {
                    dialogoContaPendente = AcaoIaPendente.AbrirEncontro(sessaoId)
                    return@executarAcaoDossie
                }
                val casoSintetico =
                    casoSinteticoDaSessao(existente)
                        ?: error("Cliente ou situação do encontro não encontrados")
                clienteSelecionadoId = existente.clienteId
                navegacao.definirClienteSelecionado(existente.clienteId)
                casoSelecionado = casoSintetico
                conversaSelecionada = existente
                if (origem !in setOf(Rota.CONVERSA, Rota.RESULTADO_CONVERSA, Rota.REPLAY, Rota.CONTA)) {
                    navegacao.empilharRetorno(origem)
                }
                rota = if (existente.avaliacao != null) Rota.RESULTADO_CONVERSA else Rota.CONVERSA
            }
        }

        fun iniciarEncontro(
            cliente: ClienteElenco,
            situacao: SituacaoEncontro,
            nivel: Int,
            treinadorLigado: Boolean,
        ) = comConta(AcaoIaPendente.IniciarEncontro(cliente.id, situacao.id, nivel, treinadorLigado)) {
            val veioDoPreparo = rota == Rota.PREPARAR_ENCONTRO
            executarAcaoDossie(
                "iniciar encontro",
                "Não foi possível iniciar o encontro. Tente novamente.",
                preparar = {
                    clienteSelecionadoId = cliente.id
                    navegacao.definirClienteSelecionado(cliente.id)
                },
            ) {
                val anteriores =
                    Dependencias.arquivoConversas
                        .listar()
                        .filter { it.ehEncontro && it.clienteId == cliente.id }
                val sessao =
                    criarSessaoEncontro(
                        cliente = cliente,
                        situacao = situacao,
                        nivel = nivel,
                        treinadorLigado = treinadorLigado,
                        encontrosAnterioresDoCliente = anteriores,
                        idSessao = UUID.randomUUID().toString(),
                        idMensagemInicial = UUID.randomUUID().toString(),
                        agora = System.currentTimeMillis(),
                    )
                val casoSintetico =
                    casoSinteticoDaSessao(sessao)
                        ?: error("Cliente ou situação do encontro não encontrados")
                Dependencias.arquivoConversas.salvar(sessao)
                casoSelecionado = casoSintetico
                conversaSelecionada = sessao
                if (!veioDoPreparo) {
                    navegacao.empilharRetorno(Rota.FICHA_CLIENTE)
                }
                rota = Rota.CONVERSA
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
                    abrirAnalise(pendente.caso, pendente.sessaoId)
                }
                is AcaoIaPendente.IniciarConversa -> {
                    casoSelecionado = pendente.caso
                    rota = origem
                    abrirConversa(pendente.caso, pendente.sessaoId)
                }
                is AcaoIaPendente.IniciarEncontro -> {
                    val cliente = clienteElenco(pendente.clienteId)
                    val situacao = situacaoEncontro(pendente.situacaoId)
                    if (cliente != null && situacao != null) {
                        iniciarEncontro(cliente, situacao, pendente.nivel, pendente.treinadorLigado)
                    } else {
                        rota = Rota.CLIENTES
                    }
                }
                is AcaoIaPendente.AbrirEncontro -> {
                    abrirEncontro(pendente.sessaoId, origemExplicita = origem)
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
            contaPronta()
            erroAcaoCaso = null
            Dependencias.registroUso.registrar(TipoEventoUso.TELA, mapOf("rota" to rota.name))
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
            exibirAbas = restaurado && !exibirAbertura,
            rotasEmAjustes =
                if (rota == Rota.AJUSTES || Rota.AJUSTES.name in estadoNavegacao.pilhaRetorno) {
                    estadoNavegacao.pilhaRetorno
                } else {
                    emptyList()
                },
            aoSelecionarRota = { destino ->
                navegacao.selecionarAbaPrincipal(destino)
                rota = destino
            },
        ) {
            CompositionLocalProvider(
                LocalAbrirConta provides { abrirContaManual(rota) },
            ) {
                if (exibirAbertura) {
                    TelaAbertura()
                } else if (estadoNavegacao.carregando || !restaurado || destinoNotificacao != null) {
                    EstadoCarregamento(
                        "Restaurando sessão…",
                        Modifier.fillMaxSize().safeDrawingPadding(),
                    )
                } else {
                    when (rota) {
                        Rota.PRIMEIRA_DECISAO -> {
                            BackHandler(onBack = ::voltarInicio)
                            TelaPrimeiraDecisao(
                                onConta = { abrirContaManual(Rota.INICIO) },
                                onOffline = ::voltarInicio,
                            )
                        }
                        Rota.CLIENTES ->
                            TelaClientes(
                                arquivoCasos = Dependencias.arquivoCasos,
                                arquivoConversas = Dependencias.arquivoConversas,
                                abrirCasos = {
                                    navegacao.selecionarAbaPrincipal(Rota.CASOS)
                                    rota = Rota.CASOS
                                },
                                abrirConversa = ::abrirConversa,
                                erroAoAbrir = erroAcaoCaso,
                                onDispensarErro = { erroAcaoCaso = null },
                                abrirCliente = ::abrirCliente,
                            )
                        Rota.FICHA_CLIENTE -> {
                            val cliente = clienteSelecionadoId?.let(::clienteElenco)
                            if (cliente != null) {
                                TelaFichaCliente(
                                    cliente = cliente,
                                    arquivoConversas = Dependencias.arquivoConversas,
                                    onVoltar = { rota = navegacao.desempilharRetorno(padrao = Rota.CLIENTES) },
                                    onNovoEncontro = { abrirPrepararEncontro(cliente.id) },
                                    onAbrirEncontro = { abrirEncontro(it.id) },
                                    erroAoAbrir = erroAcaoCaso,
                                    onDispensarErro = { erroAcaoCaso = null },
                                )
                            } else {
                                rota = Rota.CLIENTES
                            }
                        }
                        Rota.PREPARAR_ENCONTRO -> {
                            val cliente = clienteSelecionadoId?.let(::clienteElenco)
                            if (cliente != null) {
                                TelaPrepararEncontro(
                                    cliente = cliente,
                                    onVoltar = { rota = navegacao.desempilharRetorno(padrao = Rota.FICHA_CLIENTE) },
                                    onComecar = { situacao, nivel, treinadorLigado ->
                                        iniciarEncontro(cliente, situacao, nivel, treinadorLigado)
                                    },
                                    erroAoIniciar = erroAcaoCaso,
                                    onDispensarErro = { erroAcaoCaso = null },
                                )
                            } else {
                                rota = Rota.CLIENTES
                            }
                        }
                        Rota.CONTA ->
                            TelaConta(
                                conta = Dependencias.conta,
                                contaGemini = Dependencias.contaGemini,
                                repositorioConfig = Dependencias.repositorioConfig,
                                onConcluido = ::concluirConta,
                                onVoltar = {
                                    navegacao.limparAcaoIaPendente()
                                    val origem = navegacao.desempilharRetorno(padrao = rotaDe(estadoNavegacao.rotaAnteriorConta))
                                    rota = resolverAoVoltarDaConta(origem, contaPronta(), resultadoAberto(origem))
                                },
                            )
                        Rota.AJUSTES ->
                            TelaConfiguracoes(
                                repo = Dependencias.repositorioConfig,
                                onVoltar = ::voltarDosAjustes,
                                configAtual = configApp,
                                abrirConta = { abrirContaManual(Rota.AJUSTES) },
                                casos = Dependencias.arquivoCasos,
                                sessoes = Dependencias.arquivoSessoes,
                                conversas = Dependencias.arquivoConversas,
                                progresso = Dependencias.progresso,
                                marcas = Dependencias.arquivoMarcas,
                                registro = Dependencias.registroUso,
                                testarIa = { comConta(AcaoIaPendente.TestarIa, ::irParaTesteIa) },
                                abrirLaboratorio = { if (BuildConfig.DEBUG) abrirDe(Rota.AJUSTES, Rota.LABORATORIO) },
                                exibirLaboratorio = BuildConfig.DEBUG,
                                openAiConectada = Dependencias.conta.estado() != EstadoConta.DESCONECTADA,
                                geminiConectada = Dependencias.contaGemini.conectada(),
                            )
                        Rota.LABORATORIO ->
                            if (BuildConfig.DEBUG) {
                                TelaLaboratorio(
                                    onVoltar = { rota = navegacao.desempilharRetorno(padrao = Rota.AJUSTES) },
                                    carregarCaso = {
                                        carregarDossiesReferenciaAssets(contexto.assets).first { it.id == CASO_PARES }
                                    },
                                )
                            } else {
                                LaunchedEffect(Unit) {
                                    if (estadoNavegacao.pilhaRetorno.lastOrNull() == Rota.AJUSTES.name) {
                                        rota = navegacao.desempilharRetorno()
                                    } else {
                                        irParaAjustes()
                                    }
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
                                // Quem veio de Ajustes volta para lá, sem empilhar o teste de novo.
                                onSecundaria = {
                                    if (estadoNavegacao.pilhaRetorno.lastOrNull() == Rota.AJUSTES.name) {
                                        navegacao.definirVeioDeAjustesTeste(false)
                                        rota = navegacao.desempilharRetorno()
                                    } else {
                                        irParaAjustes()
                                    }
                                },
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
                                abrirCasosProntos = { abrirDe(Rota.CASOS, Rota.CASOS_REFERENCIA) },
                                abrirEncontro = { abrirEncontro(it.id) },
                            ) {
                                casoSelecionado = it
                                abrirDe(Rota.CASOS, Rota.DOSSIÊ)
                            }
                        Rota.CASOS_REFERENCIA ->
                            TelaCasosReferencia({ rota = navegacao.desempilharRetorno() }) { ref ->
                                scope.launch {
                                    casoSelecionado = garantirCasoReferenciaSalvo(ref, Dependencias.arquivoCasos)
                                    abrirDe(Rota.CASOS_REFERENCIA, Rota.DOSSIÊ)
                                }
                            }
                        Rota.PROGRESSO ->
                            TelaProgresso(
                                Dependencias.progresso,
                                ::voltarInicio,
                                abrirRevisoes = { abrirDe(Rota.PROGRESSO, Rota.REVISOES) },
                                carregarAnalises = Dependencias.arquivoSessoes::listar,
                            ) { rota = Rota.DIARIO }
                        Rota.DIARIO -> TelaDiario(Dependencias.progresso) { rota = Rota.PROGRESSO }
                        Rota.REVISOES -> {
                            val modeloRevisoes = viewModel(key = "revisoes") { RevisoesViewModel(Dependencias.progresso) }
                            TelaRevisoes(
                                progresso = Dependencias.progresso,
                                modelo = modeloRevisoes,
                            ) {
                                modeloRevisoes.invalidar()
                                rota = navegacao.desempilharRetorno(padrao = Rota.INICIO)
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
                                    onExercicios = { tipo ->
                                        tipoExercicioPendente = tipo
                                        abrirDe(Rota.TREINO, Rota.EXERCICIOS_RAPIDOS)
                                    },
                                    onVoltar = ::voltarInicio,
                                    onAbrirAjustes = ::irParaAjustes,
                                    onCasosProntos = { abrirDe(Rota.TREINO, Rota.CASOS_REFERENCIA) },
                                    onAntesDeGerar = { nivel ->
                                        if (contaPronta()) {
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
                                tipoInicial = tipoExercicioPendente,
                                aoAbrirTipoInicial = { tipoExercicioPendente = null },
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
                                onSecundaria = ::irParaAjustes,
                                onCasosProntos = { abrirDe(Rota.NOVO_CASO, Rota.CASOS_REFERENCIA) },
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
                                    marcacao = marcacao,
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
                                    carregarMapaPontosCegos = { Dependencias.progresso.mapaDaSessao(it) },
                                    marcacao = marcacao,
                                    notaAntesDaIa = configApp.notaAntesDaIa,
                                    modeloAvaliador = modeloDoPapel(configApp, Papel.AVALIADOR),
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
                                    onVoltar = ::voltarDaConversa,
                                    onSecundaria = ::irParaAjustes,
                                )
                            } else {
                                rota = Rota.INICIO
                            }
                        }
                        Rota.CONVERSA -> {
                            val caso = casoSelecionado
                            val conversa = conversaSelecionada
                            if (caso != null && conversa != null && sessaoConversaCompativel(caso, conversa)) {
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
                                    onVoltar = ::voltarDaConversa,
                                    onSecundaria = ::irParaAjustes,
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
                            if (caso != null && conversa != null && sessaoConversaCompativel(caso, conversa)) {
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
                                    onVoltar = ::voltarDaConversa,
                                    aposAvaliar = { Dependencias.progresso.aposConversa(it) },
                                    onSecundaria = ::irParaAjustes,
                                    onReplayEmMensagem = { atual, mensagemId ->
                                        mensagemFocoReplay = mensagemId
                                        conversaSelecionada = atual
                                        rota = Rota.REPLAY
                                    },
                                    notaAntesDaIa = configApp.notaAntesDaIa,
                                    modeloAvaliador = modeloDoPapel(configApp, Papel.AVALIADOR),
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
                                        if (!contaPronta()) {
                                            // Sem conta nada é criado; ao conectar, volta a este resultado.
                                            dialogoContaPendente =
                                                if (atual.ehEncontro) {
                                                    AcaoIaPendente.AbrirEncontro(atual.id)
                                                } else {
                                                    casoSelecionado?.let { AcaoIaPendente.IniciarConversa(it, atual.id) }
                                                }
                                            return@TelaReplay
                                        }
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
                                onAbrirRevisoes = { abrirDe(Rota.INICIO, Rota.REVISOES) },
                                onAbrirCasosReferencia = { rota = Rota.CASOS_REFERENCIA },
                                onAbrirProgresso = { rota = Rota.PROGRESSO },
                                conectada = conectada,
                                onAbrirConta = { abrirContaManual(Rota.INICIO) },
                                onAbrirAjustes = ::irParaAjustes,
                                onRetomar = { parada ->
                                    when (parada) {
                                        is SessaoParada.Analise -> abrirAnalise(parada.caso, parada.sessao.id)
                                        is SessaoParada.Conversa -> abrirConversa(parada.caso, parada.sessao.id)
                                    }
                                },
                                carregarCapasProntas = { carregarDossiesReferenciaAssets(contexto.assets) },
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

internal fun sessaoConversaCompativel(
    caso: Caso,
    sessao: SessaoConversa,
): Boolean =
    if (sessao.ehEncontro) {
        casoSinteticoDaSessao(sessao)?.id == caso.id
    } else {
        sessaoConversaPertenceAoCaso(caso.id, sessao)
    }
