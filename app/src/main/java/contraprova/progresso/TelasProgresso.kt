package contraprova.progresso

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import contraprova.dados.RegistroFalhas
import contraprova.ia.ErroIa
import contraprova.ia.TipoErroIa
import contraprova.relatorio.FolhaExportarRelatorio
import contraprova.relatorio.montarRelatorioCiclo
import contraprova.ui.BotaoVoltarPadrao
import contraprova.ui.CoresContraprova
import contraprova.ui.EstadoCarregamento
import contraprova.ui.EstadoTela
import contraprova.ui.EstadoVazio
import contraprova.ui.IconesContraprova
import contraprova.ui.LocalCoresContraprova
import contraprova.ui.PainelErroIa
import contraprova.ui.PainelErroLocal
import contraprova.ui.Raios
import contraprova.ui.executarEstadoTela
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import java.time.DayOfWeek
import java.time.ZoneId
import java.util.UUID

internal fun tituloFilaRevisao(fila: FilaRevisao): String =
    when (fila) {
        FilaRevisao.PENDENTES -> "Revisões pendentes"
        FilaRevisao.PROXIMAS -> "Próximas revisões"
        FilaRevisao.SUSPENSAS -> "Revisões suspensas"
    }

internal fun rotuloEstudarProximas(temNosProximosTresDias: Boolean): String = if (temNosProximosTresDias) "Estudar próximas (3 dias)" else "Estudar próximas"

private val LINHAS_RESPOSTA_REVISAO = RespostaRevisao.entries.chunked(2)

private val SaverConjuntoTexto =
    listSaver<Set<String>, String>(
        save = { it.toList() },
        restore = { it.toSet() },
    )

private fun chaveCiclo(m: MetricasCiclo): String = "${m.ciclo.inicioMs}:${m.ciclo.fimMs}:${m.ciclo.iniciadoPeloUsuario}"

internal val LocalAoComporCartaoRevisao = staticCompositionLocalOf<((String) -> Unit)?> { null }

@Composable private fun Pagina(
    titulo: String,
    voltar: () -> Unit,
    mostrarBotaoVoltar: Boolean = true,
    modifier: Modifier = Modifier,
    conteudo: @Composable ColumnScope.() -> Unit,
) {
    BackHandler(onBack = voltar)
    Column(
        modifier
            .fillMaxSize()
            .safeDrawingPadding()
            .imePadding()
            .verticalScroll(
                rememberScrollState(),
            ).padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        if (mostrarBotaoVoltar) {
            BotaoVoltarPadrao(onClick = voltar)
        }
        Text(
            titulo,
            style = MaterialTheme.typography.headlineMedium,
            modifier =
                Modifier.semantics {
                    heading()
                },
        )
        conteudo()
    }
}

@Composable fun TelaMapaPontosCegos(
    sessaoId: String,
    caso: contraprova.caso.Caso,
    sessao: contraprova.analise.SessaoAnalise,
    progresso: ServicoProgresso,
    voltar: () -> Unit,
    textoDoPonto: (String) -> String = {
        it
    },
    tipoDoPonto: (String) -> TipoPonto? = { null },
    onSecundaria: (() -> Unit)? = null,
) {
    val scope = rememberCoroutineScope()
    var mapa by remember(sessaoId) { mutableStateOf<MapaPontosCegos?>(null) }
    var expandido by rememberSaveable(sessaoId) { mutableStateOf(false) }
    var erro by remember { mutableStateOf<ErroIa?>(null) }
    var carregando by remember { mutableStateOf(true) }
    var job by remember { mutableStateOf<Job?>(null) }
    var carga by remember { mutableStateOf(0) }

    fun carregar() {
        val token = carga + 1
        carga = token
        job?.cancel()
        job =
            scope.launch {
                carregando = true
                erro = null
                try {
                    val resultado =
                        progresso.mapaDaSessao(sessaoId, sessao.atualizadaEm)
                            ?: progresso.aposAnalise(caso, sessao)
                    if (carga == token) mapa = resultado
                } catch (e: CancellationException) {
                    throw e
                } catch (e: ErroIa) {
                    if (carga ==
                        token
                    ) {
                        erro = e
                    }
                } catch (_: Exception) {
                    if (carga ==
                        token
                    ) {
                        erro = ErroIa("Não foi possível carregar o mapa.", TipoErroIa.OUTRO)
                    }
                } finally {
                    if (carga == token) carregando = false
                }
            }
    }
    LaunchedEffect(sessaoId) { carregar() }
    Pagina("Pontos cegos deste caso", voltar) {
        if (carregando) {
            EstadoCarregamento(
                "Carregando pontos cegos…",
                Modifier.fillMaxWidth().padding(vertical = 32.dp),
            )
        }
        erro?.let { PainelErroIa(it, onTentarDeNovo = ::carregar, onSecundaria = onSecundaria) }
        mapa?.let { m ->
            listOf(
                TipoPonto.PERGUNTA to "Perguntas que você não fez",
                TipoPonto.RISCO to "Riscos que você não citou",
            ).forEach { (tipo, titulo) ->
                Text(
                    titulo,
                    style = MaterialTheme.typography.titleLarge,
                    modifier =
                        Modifier.semantics {
                            heading()
                        },
                )
                val itens =
                    m.esquecidos.filter {
                        tipoDoPonto(it) ==
                            tipo
                    }
                if (itens.isEmpty()) {
                    Text("Nenhum ponto registrado.")
                } else {
                    itens.forEach {
                        Text("• ${textoDoPonto(it)}")
                    }
                }
            }
            Text(
                "Riscos deste caso",
                style = MaterialTheme.typography.titleLarge,
                modifier =
                    Modifier.semantics {
                        heading()
                    },
            )
            m.riscosDoCaso.forEach { Text("• $it") }
            TextButton(onClick = {
                expandido = !expandido
            }) { Text(if (expandido) "Ocultar pontos cobertos" else "Ver pontos cobertos") }
            if (expandido) {
                if (m.cobertos.isEmpty()) {
                    Text("Nenhum ponto coberto registrado.")
                } else {
                    m.cobertos.forEach { Text("• ${textoDoPonto(it)}") }
                }
            }
        }
    }
}

@Composable fun TelaRevisoes(
    progresso: ServicoProgresso,
    agora: () -> Long = System::currentTimeMillis,
    modelo: RevisoesViewModel? = null,
    voltar: () -> Unit,
) {
    val snackbarHostState = remember { SnackbarHostState() }
    val zona = remember { ZoneId.systemDefault() }
    val viewModel =
        modelo ?: viewModel<RevisoesViewModel>(
            factory =
                remember(progresso, agora, zona) {
                    RevisoesViewModel.Factory(progresso, agora, zona)
                },
        )
    val estado by viewModel.estado.collectAsState()
    var filaAtual by rememberSaveable { mutableStateOf(FilaRevisao.PENDENTES) }
    var selecaoInicialAplicada by rememberSaveable { mutableStateOf(false) }
    var filtroOrigem by rememberSaveable { mutableStateOf<OrigemRevisao?>(null) }
    var somenteProximosTresDias by rememberSaveable { mutableStateOf(false) }
    var reveladas by rememberSaveable(stateSaver = SaverConjuntoTexto) { mutableStateOf(setOf<String>()) }

    LaunchedEffect(viewModel) {
        viewModel.carregarSeNecessario()
    }

    LaunchedEffect(estado.estadoTela, selecaoInicialAplicada) {
        val dados = (estado.estadoTela as? EstadoTela.Sucesso)?.dados ?: return@LaunchedEffect
        if (!selecaoInicialAplicada) {
            selecaoInicialAplicada = true
            if (dados.pendentes.isEmpty() && dados.proximas.isEmpty() && dados.suspensas.isNotEmpty()) {
                filaAtual = FilaRevisao.SUSPENSAS
            }
        }
    }

    LaunchedEffect(estado.eventoRevelacao?.id) {
        val evento = estado.eventoRevelacao ?: return@LaunchedEffect
        reveladas =
            if (evento.revelar) {
                reveladas + evento.itemId
            } else {
                reveladas - evento.itemId
            }
        viewModel.consumirEventoRevelacao(evento.id)
    }

    LaunchedEffect(estado.desfazerPendente?.id) {
        val pendente = estado.desfazerPendente ?: return@LaunchedEffect
        snackbarHostState.currentSnackbarData?.dismiss()
        val resultado =
            snackbarHostState.showSnackbar(
                message = pendente.mensagemSnackbar,
                actionLabel = "Desfazer",
                duration = SnackbarDuration.Short,
            )
        when (resultado) {
            SnackbarResult.ActionPerformed -> viewModel.desfazer(pendente.id)
            SnackbarResult.Dismissed -> viewModel.dispensarDesfazer(pendente.id)
        }
    }

    val aoResponder: (ItemRevisao, FilaRevisao, RespostaRevisao) -> Unit =
        remember(viewModel) {
            { item, filaOrigem, resposta ->
                viewModel.responder(item, filaOrigem, resposta)
            }
        }

    val aoAdiar: (ItemRevisao, FilaRevisao) -> Unit =
        remember(viewModel) {
            { item, filaOrigem ->
                viewModel.adiar(item, filaOrigem)
            }
        }

    val aoAlternarSuspensao: (ItemRevisao, FilaRevisao, Boolean) -> Unit =
        remember(viewModel) {
            { item, filaOrigem, suspender ->
                viewModel.alternarSuspensao(item, filaOrigem, suspender)
            }
        }

    val aoExcluir: (ItemRevisao, FilaRevisao) -> Unit =
        remember(viewModel) {
            { item, filaOrigem ->
                viewModel.excluir(item, filaOrigem)
            }
        }

    BackHandler(onBack = voltar)

    Scaffold(
        snackbarHost = { SnackbarHost(snackbarHostState) },
    ) { innerPadding ->
        LazyColumn(
            modifier =
                Modifier
                    .padding(innerPadding)
                    .fillMaxSize()
                    .safeDrawingPadding()
                    .imePadding(),
            contentPadding = PaddingValues(20.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            item(key = "revisoes_voltar") {
                BotaoVoltarPadrao(onClick = voltar)
            }
            item(key = "revisoes_titulo") {
                Text(
                    tituloFilaRevisao(filaAtual),
                    style = MaterialTheme.typography.headlineMedium,
                    modifier =
                        Modifier.semantics {
                            heading()
                        },
                )
            }
            when (val atual = estado.estadoTela) {
                is EstadoTela.Carregando -> {
                    item(key = "revisoes_carregando") {
                        EstadoCarregamento(
                            "Carregando revisões…",
                            Modifier.fillMaxWidth().padding(vertical = 32.dp),
                        )
                    }
                }
                is EstadoTela.Erro -> {
                    item(key = "revisoes_erro") {
                        PainelErroLocal(
                            titulo = atual.titulo,
                            mensagem = atual.mensagem,
                            onTentarDeNovo = { viewModel.tentarNovamente() },
                        )
                    }
                }
                is EstadoTela.Sucesso -> {
                    val dados = atual.dados
                    val momentoAtual = agora()
                    val pendentesFiltradas = dados.pendentes.filtrarPorOrigem(filtroOrigem)
                    val proximasFiltradas = dados.proximas.filtrarPorOrigem(filtroOrigem)
                    val suspensasFiltradas = dados.suspensas.filtrarPorOrigem(filtroOrigem)
                    val proximasTresDias =
                        proximasFiltradas.filter { it.proximaEm <= momentoAtual + JANELA_ESTUDAR_PROXIMAS_MS }
                    val visiveis =
                        when (filaAtual) {
                            FilaRevisao.PENDENTES -> pendentesFiltradas
                            FilaRevisao.PROXIMAS ->
                                if (somenteProximosTresDias) proximasTresDias else proximasFiltradas
                            FilaRevisao.SUSPENSAS -> suspensasFiltradas
                        }

                    estado.erroAcao?.let { mensagem ->
                        item(key = "revisoes_erro_acao") {
                            PainelErroLocal(
                                titulo = "Não foi possível atualizar a revisão",
                                mensagem = mensagem,
                                onDispensar = { viewModel.dispensarErroAcao() },
                            )
                        }
                    }
                    item(key = "revisoes_retencao") {
                        Text(
                            textoRetencao(dados.retencao),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    item(key = "revisoes_filas") {
                        BarraFilasRevisao(
                            filaAtual = filaAtual,
                            pendentes = pendentesFiltradas.size,
                            proximas = proximasFiltradas.size,
                            suspensas = suspensasFiltradas.size,
                            onSelecionar = { novaFila ->
                                filaAtual = novaFila
                                somenteProximosTresDias = false
                            },
                        )
                    }
                    item(key = "revisoes_filtros") {
                        LinhaFiltrosOrigem(
                            filtroAtual = filtroOrigem,
                            onSelecionar = { filtroOrigem = it },
                        )
                    }
                    if (filaAtual == FilaRevisao.PROXIMAS && somenteProximosTresDias) {
                        item(key = "revisoes_banner_janela") {
                            BannerAcaoRevisao(
                                texto = "Estudando próximas (3 dias)",
                                rotuloAcao = "Ver todas",
                                onAcao = { somenteProximosTresDias = false },
                            )
                        }
                    }
                    if (visiveis.isEmpty()) {
                        item(key = "revisoes_vazio") {
                            when (filaAtual) {
                                FilaRevisao.PENDENTES -> {
                                    when {
                                        filtroOrigem != null && dados.pendentes.isNotEmpty() -> {
                                            EstadoVazio(
                                                titulo = "Nenhuma revisão pendente neste filtro.",
                                                descricao = "Limpe o filtro para ver todas as revisões pendentes.",
                                                acaoPrincipal = "Mostrar todas",
                                                onAcaoPrincipal = { filtroOrigem = null },
                                            )
                                        }
                                        proximasFiltradas.isNotEmpty() -> {
                                            val qtd =
                                                if (proximasTresDias.isNotEmpty()) {
                                                    proximasTresDias.size
                                                } else {
                                                    proximasFiltradas.size
                                                }
                                            val periodo =
                                                if (proximasTresDias.isNotEmpty()) {
                                                    "nos próximos $DIAS_ESTUDAR_PROXIMAS dias"
                                                } else {
                                                    "para os próximos dias"
                                                }
                                            val descricaoProximas =
                                                if (qtd == 1) {
                                                    "Há 1 revisão programada $periodo."
                                                } else {
                                                    "Há $qtd revisões programadas $periodo."
                                                }
                                            EstadoVazio(
                                                titulo = "Você não tem revisões pendentes.",
                                                descricao = descricaoProximas,
                                                acaoPrincipal = rotuloEstudarProximas(proximasTresDias.isNotEmpty()),
                                                onAcaoPrincipal = {
                                                    filaAtual = FilaRevisao.PROXIMAS
                                                    somenteProximosTresDias = proximasTresDias.isNotEmpty()
                                                },
                                            )
                                        }
                                        else -> {
                                            EstadoVazio(
                                                titulo = "Você não tem revisões pendentes.",
                                                descricao = "Novas revisões aparecem automaticamente após concluir análises e conversas.",
                                            )
                                        }
                                    }
                                }
                                FilaRevisao.PROXIMAS -> {
                                    when {
                                        filtroOrigem != null && proximasFiltradas.isEmpty() && dados.proximas.isNotEmpty() -> {
                                            EstadoVazio(
                                                titulo = "Nenhuma revisão programada neste filtro.",
                                                descricao = "Limpe o filtro para ver todas as revisões programadas.",
                                                acaoPrincipal = "Mostrar todas",
                                                onAcaoPrincipal = { filtroOrigem = null },
                                            )
                                        }
                                        somenteProximosTresDias && proximasFiltradas.isNotEmpty() -> {
                                            EstadoVazio(
                                                titulo = "Nenhuma revisão nos próximos 3 dias.",
                                                descricao = "Ainda há revisões programadas para datas mais à frente.",
                                                acaoPrincipal = "Ver todas as próximas",
                                                onAcaoPrincipal = { somenteProximosTresDias = false },
                                            )
                                        }
                                        else -> {
                                            EstadoVazio(
                                                titulo = "Nenhuma revisão programada.",
                                                descricao = "Quando você responder ou agendar revisões futuras, elas aparecerão aqui.",
                                            )
                                        }
                                    }
                                }
                                FilaRevisao.SUSPENSAS -> {
                                    if (filtroOrigem != null && dados.suspensas.isNotEmpty()) {
                                        EstadoVazio(
                                            titulo = "Nenhuma revisão suspensa neste filtro.",
                                            descricao = "Limpe o filtro para ver todas as revisões suspensas.",
                                            acaoPrincipal = "Mostrar todas",
                                            onAcaoPrincipal = { filtroOrigem = null },
                                        )
                                    } else {
                                        EstadoVazio(
                                            titulo = "Nenhuma revisão suspensa.",
                                            descricao = "Cartões suspensos ficam guardados aqui até você decidir reativá-los.",
                                        )
                                    }
                                }
                            }
                        }
                    } else {
                        val filaDaLista = filaAtual
                        items(visiveis, key = { it.id }) { item ->
                            val onRevelar = remember(item.id) { { reveladas = reveladas + item.id } }
                            val onResponder =
                                remember(item, filaDaLista, aoResponder) {
                                    { resposta: RespostaRevisao -> aoResponder(item, filaDaLista, resposta) }
                                }
                            val onAdiar =
                                remember(item, filaDaLista, aoAdiar) {
                                    { aoAdiar(item, filaDaLista) }
                                }
                            val onAlternarSuspensao =
                                remember(item, filaDaLista, aoAlternarSuspensao) {
                                    { suspender: Boolean -> aoAlternarSuspensao(item, filaDaLista, suspender) }
                                }
                            val onExcluir =
                                remember(item, filaDaLista, aoExcluir) {
                                    { aoExcluir(item, filaDaLista) }
                                }
                            CartaoRevisao(
                                item = item,
                                fila = filaDaLista,
                                zona = zona,
                                revelada = item.id in reveladas,
                                gravando = item.id in estado.gravando,
                                onRevelar = onRevelar,
                                onResponder = onResponder,
                                onAdiar = onAdiar,
                                onAlternarSuspensao = onAlternarSuspensao,
                                onExcluir = onExcluir,
                            )
                        }
                        if (filaAtual == FilaRevisao.PENDENTES && proximasFiltradas.isNotEmpty()) {
                            item(key = "revisoes_estudar_proximas_banner") {
                                BannerAcaoRevisao(
                                    texto = "Sem pressa?",
                                    rotuloAcao = rotuloEstudarProximas(proximasTresDias.isNotEmpty()),
                                    onAcao = {
                                        filaAtual = FilaRevisao.PROXIMAS
                                        somenteProximosTresDias = proximasTresDias.isNotEmpty()
                                    },
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun BannerAcaoRevisao(
    texto: String,
    rotuloAcao: String,
    onAcao: () -> Unit,
) {
    val empilhar = LocalDensity.current.fontScale >= 1.5f
    OutlinedCard(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(Raios.padrao),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
    ) {
        if (empilhar) {
            Column(
                modifier =
                    Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Text(
                    texto,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                TextButton(
                    onClick = onAcao,
                    modifier = Modifier.heightIn(min = 48.dp),
                ) {
                    Text(rotuloAcao)
                }
            }
        } else {
            Row(
                modifier =
                    Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 10.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    texto,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.weight(1f),
                )
                TextButton(
                    onClick = onAcao,
                    modifier = Modifier.heightIn(min = 48.dp),
                ) {
                    Text(rotuloAcao)
                }
            }
        }
    }
}

@Composable
private fun BarraFilasRevisao(
    filaAtual: FilaRevisao,
    pendentes: Int,
    proximas: Int,
    suspensas: Int,
    onSelecionar: (FilaRevisao) -> Unit,
) {
    val empilhar = LocalDensity.current.fontScale >= 1.5f
    val estiloContador =
        MaterialTheme.typography.labelMedium.copy(fontFeatureSettings = "tnum")
    val abas =
        listOf(
            Triple(FilaRevisao.PENDENTES, "Pendentes", pendentes),
            Triple(FilaRevisao.PROXIMAS, "Próximas", proximas),
            Triple(FilaRevisao.SUSPENSAS, "Suspensas", suspensas),
        )
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(Raios.padrao),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
    ) {
        if (empilhar) {
            Column(
                modifier = Modifier.fillMaxWidth().selectableGroup().padding(4.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                abas.forEach { (fila, rotulo, contagem) ->
                    val selecionada = filaAtual == fila
                    Box(
                        modifier =
                            Modifier
                                .fillMaxWidth()
                                .heightIn(min = 48.dp)
                                .clip(RoundedCornerShape(Raios.sm))
                                .background(
                                    if (selecionada) {
                                        MaterialTheme.colorScheme.primaryContainer
                                    } else {
                                        Color.Transparent
                                    },
                                ).selectable(
                                    selected = selecionada,
                                    role = Role.Tab,
                                    onClick = { onSelecionar(fila) },
                                ).padding(horizontal = 12.dp, vertical = 10.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = "$rotulo ($contagem)",
                            style = estiloContador,
                            color =
                                if (selecionada) {
                                    MaterialTheme.colorScheme.onPrimaryContainer
                                } else {
                                    MaterialTheme.colorScheme.onSurfaceVariant
                                },
                            textAlign = TextAlign.Center,
                        )
                    }
                }
            }
        } else {
            Row(
                modifier = Modifier.fillMaxWidth().selectableGroup().padding(4.dp),
                horizontalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                abas.forEach { (fila, rotulo, contagem) ->
                    val selecionada = filaAtual == fila
                    Box(
                        modifier =
                            Modifier
                                .weight(1f)
                                .heightIn(min = 48.dp)
                                .clip(RoundedCornerShape(Raios.sm))
                                .background(
                                    if (selecionada) {
                                        MaterialTheme.colorScheme.primaryContainer
                                    } else {
                                        Color.Transparent
                                    },
                                ).selectable(
                                    selected = selecionada,
                                    role = Role.Tab,
                                    onClick = { onSelecionar(fila) },
                                ).padding(horizontal = 6.dp, vertical = 8.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = "$rotulo ($contagem)",
                            style = estiloContador,
                            color =
                                if (selecionada) {
                                    MaterialTheme.colorScheme.onPrimaryContainer
                                } else {
                                    MaterialTheme.colorScheme.onSurfaceVariant
                                },
                            textAlign = TextAlign.Center,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun LinhaFiltrosOrigem(
    filtroAtual: OrigemRevisao?,
    onSelecionar: (OrigemRevisao?) -> Unit,
) {
    Row(
        modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        listOf(
            null to "Todas",
            OrigemRevisao.PONTO_CEGO to "Ponto cego",
            OrigemRevisao.CONVERSA to "Conversa",
        ).forEach { (origem, rotulo) ->
            FilterChip(
                selected = filtroAtual == origem,
                onClick = { onSelecionar(origem) },
                label = { Text(rotulo) },
            )
        }
    }
}

@Composable
private fun CartaoRevisao(
    item: ItemRevisao,
    fila: FilaRevisao,
    zona: ZoneId,
    revelada: Boolean,
    gravando: Boolean,
    onRevelar: () -> Unit,
    onResponder: (RespostaRevisao) -> Unit,
    onAdiar: () -> Unit,
    onAlternarSuspensao: (Boolean) -> Unit,
    onExcluir: () -> Unit,
) {
    val aoCompor = LocalAoComporCartaoRevisao.current
    if (aoCompor != null) {
        SideEffect { aoCompor(item.id) }
    }
    var menuAberto by remember(item.id) { mutableStateOf(false) }

    Card(
        Modifier.fillMaxWidth(),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
    ) {
        Column(
            Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(2.dp),
                ) {
                    Text(
                        if (item.origem == OrigemRevisao.PONTO_CEGO) {
                            "Ponto cego"
                        } else {
                            "Conversa"
                        },
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    when (fila) {
                        FilaRevisao.PROXIMAS -> {
                            Text(
                                "Vence em ${dataCurta(item.proximaEm, zona)}",
                                style =
                                    MaterialTheme.typography.labelSmall.copy(
                                        fontFeatureSettings = "tnum",
                                    ),
                                color = MaterialTheme.colorScheme.primary,
                            )
                        }
                        FilaRevisao.SUSPENSAS -> {
                            Text(
                                "Suspensa",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        FilaRevisao.PENDENTES -> Unit
                    }
                }
                Box {
                    IconButton(
                        onClick = { menuAberto = true },
                        enabled = !gravando,
                    ) {
                        Icon(
                            imageVector = IconesContraprova.MaisOpcoes,
                            contentDescription = "Mais opções",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    DropdownMenu(
                        expanded = menuAberto,
                        onDismissRequest = { menuAberto = false },
                    ) {
                        if (!item.suspenso) {
                            DropdownMenuItem(
                                text = { Text("Adiar para amanhã") },
                                onClick = {
                                    menuAberto = false
                                    onAdiar()
                                },
                            )
                            DropdownMenuItem(
                                text = { Text("Suspender") },
                                onClick = {
                                    menuAberto = false
                                    onAlternarSuspensao(true)
                                },
                            )
                        } else {
                            DropdownMenuItem(
                                text = { Text("Reativar") },
                                onClick = {
                                    menuAberto = false
                                    onAlternarSuspensao(false)
                                },
                            )
                        }
                        DropdownMenuItem(
                            text = {
                                Text(
                                    "Excluir",
                                    color = MaterialTheme.colorScheme.error,
                                )
                            },
                            onClick = {
                                menuAberto = false
                                onExcluir()
                            },
                        )
                    }
                }
            }
            Text(
                perguntaDaRevisao(item),
                style = MaterialTheme.typography.titleMedium,
            )
            item.contexto?.takeIf(String::isNotBlank)?.let { fala ->
                val corDestaque = MaterialTheme.colorScheme.primary
                Box(
                    modifier =
                        Modifier
                            .fillMaxWidth()
                            .background(
                                MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
                                RoundedCornerShape(topEnd = 8.dp, bottomEnd = 8.dp),
                            ).drawBehind {
                                val larguraBarra = 4.dp.toPx()
                                val inicioX =
                                    if (layoutDirection == LayoutDirection.Rtl) {
                                        size.width - larguraBarra
                                    } else {
                                        0f
                                    }
                                drawRect(
                                    color = corDestaque,
                                    topLeft = Offset(inicioX, 0f),
                                    size = Size(larguraBarra, size.height),
                                )
                            },
                ) {
                    Text(
                        text = "“$fala”",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                        modifier =
                            Modifier.padding(
                                PaddingValues(start = 16.dp, end = 12.dp, top = 10.dp, bottom = 10.dp),
                            ),
                    )
                }
            }
            if (item.suspenso) {
                OutlinedButton(
                    enabled = !gravando,
                    onClick = { onAlternarSuspensao(false) },
                    modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
                ) {
                    Text("Reativar")
                }
            } else if (!revelada) {
                Button(
                    onClick = onRevelar,
                    modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
                ) {
                    Text("Mostrar resposta")
                }
            } else {
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        "Explicação",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Text(
                        explicacaoDaRevisao(item),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                val empilharBotoes = LocalDensity.current.fontScale >= 1.5f
                if (empilharBotoes) {
                    Column(
                        modifier = Modifier.fillMaxWidth(),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        RespostaRevisao.entries.forEach { resposta ->
                            BotaoRespostaRevisao(
                                resposta = resposta,
                                etapa = item.etapa,
                                gravando = gravando,
                                onResponder = onResponder,
                                modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
                            )
                        }
                    }
                } else {
                    LINHAS_RESPOSTA_REVISAO.forEach { linha ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            linha.forEach { resposta ->
                                BotaoRespostaRevisao(
                                    resposta = resposta,
                                    etapa = item.etapa,
                                    gravando = gravando,
                                    onResponder = onResponder,
                                    modifier = Modifier.weight(1f).heightIn(min = 48.dp),
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun BotaoRespostaRevisao(
    resposta: RespostaRevisao,
    etapa: Int,
    gravando: Boolean,
    onResponder: (RespostaRevisao) -> Unit,
    modifier: Modifier = Modifier,
) {
    val intervalo = textoIntervalo(resposta, etapa)
    val containerColor =
        when (resposta) {
            RespostaRevisao.NAO_LEMBREI ->
                MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.4f)
            RespostaRevisao.PARCIAL ->
                MaterialTheme.colorScheme.tertiaryContainer.copy(alpha = 0.45f)
            RespostaRevisao.ACERTEI ->
                MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f)
            RespostaRevisao.FACIL ->
                MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.55f)
        }
    val contentColor =
        when (resposta) {
            RespostaRevisao.NAO_LEMBREI ->
                MaterialTheme.colorScheme.onErrorContainer
            RespostaRevisao.PARCIAL ->
                MaterialTheme.colorScheme.onTertiaryContainer
            RespostaRevisao.ACERTEI ->
                MaterialTheme.colorScheme.onPrimaryContainer
            RespostaRevisao.FACIL ->
                MaterialTheme.colorScheme.onSecondaryContainer
        }
    OutlinedButton(
        enabled = !gravando,
        onClick = { onResponder(resposta) },
        colors =
            ButtonDefaults.outlinedButtonColors(
                containerColor = containerColor,
                contentColor = contentColor,
            ),
        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp),
        modifier = modifier,
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            Text(
                text = rotuloResposta(resposta),
                style = MaterialTheme.typography.labelLarge,
                textAlign = TextAlign.Center,
            )
            Text(
                text = intervalo,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
            )
        }
    }
}

@Composable fun TelaProgresso(
    progresso: ServicoProgresso,
    voltar: () -> Unit,
    abrirDiario: () -> Unit,
) {
    val scope = rememberCoroutineScope()
    var estadoTela by remember { mutableStateOf<EstadoTela<MetricasD9>>(EstadoTela.Carregando) }
    // Momento em que o diálogo foi aberto: a data confirmada é a data gravada.
    var confirmarEm by rememberSaveable { mutableStateOf<Long?>(null) }
    var iniciando by remember { mutableStateOf(false) }
    var falhaAoIniciar by remember { mutableStateOf<Long?>(null) }
    var tentativa by remember { mutableStateOf(0) }
    val zona = remember { ZoneId.systemDefault() }

    LaunchedEffect(tentativa) {
        estadoTela = EstadoTela.Carregando
        estadoTela =
            executarEstadoTela("Não foi possível carregar seu progresso.") {
                progresso.metricas()
            }
    }

    fun iniciar(em: Long) {
        if (iniciando) return
        iniciando = true
        confirmarEm = null
        falhaAoIniciar = null
        scope.launch {
            try {
                progresso.iniciarCiclo(em)
                tentativa++
            } catch (cancelamento: CancellationException) {
                throw cancelamento
            } catch (_: Exception) {
                falhaAoIniciar = em
            } finally {
                iniciando = false
            }
        }
    }

    confirmarEm?.let { em ->
        DialogoInicioCiclo(em, zona, confirmar = { iniciar(em) }, cancelar = {
            confirmarEm =
                null
        })
    }

    Pagina("Progresso", voltar, mostrarBotaoVoltar = false) {
        when (val atual = estadoTela) {
            is EstadoTela.Carregando -> {
                EstadoCarregamento(
                    "Carregando progresso…",
                    Modifier.fillMaxWidth().padding(vertical = 32.dp),
                )
            }
            is EstadoTela.Erro -> {
                PainelErroLocal(
                    titulo = atual.titulo,
                    mensagem = atual.mensagem,
                    onTentarDeNovo = { tentativa++ },
                )
            }
            is EstadoTela.Sucesso -> {
                val d9 = atual.dados
                CartaoSequenciaPratica(d9.sequencia)
                Text(
                    "Hábito · ${textoMetaSemanal(d9.sessoesNaSemana, d9.metaSemanal)} nesta semana",
                    style = MaterialTheme.typography.titleLarge,
                    modifier =
                        Modifier.semantics {
                            heading()
                        },
                )
                val fracao =
                    (
                        d9.sessoesNaSemana.toFloat() /
                            d9.metaSemanal.coerceAtLeast(
                                1,
                            )
                    ).coerceIn(0f, 1f)
                LinearProgressIndicator(
                    progress = { fracao },
                    modifier =
                        Modifier.fillMaxWidth().semantics {
                            contentDescription =
                                "Progresso semanal: ${d9.sessoesNaSemana} de ${d9.metaSemanal} sessões"
                        },
                )
                Text(
                    "Conta sessão avaliada com 10 a 20 minutos ativos. Pausas de mais de 5 minutos em segundo plano não entram no tempo.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                val agora = remember(d9) { System.currentTimeMillis() }
                d9.ciclo?.let { PainelCiclo(it, zona, agora) }
                if (d9.ciclo == null || agora >= d9.ciclo.ciclo.fimMs) {
                    Text(
                        if (d9.ciclo ==
                            null
                        ) {
                            "Nenhum ciclo de 4 semanas em andamento."
                        } else {
                            "Este ciclo terminou."
                        },
                        style = MaterialTheme.typography.titleMedium,
                    )
                    Text(
                        "O treino livre continua disponível, mas não entra nas metas. Para medir as quatro metas e exportar o relatório do ciclo em PDF, inicie um ciclo.",
                    )
                    falhaAoIniciar?.let { em ->
                        PainelErroLocal(
                            titulo = "Não foi possível iniciar o ciclo",
                            mensagem = "Nada foi gravado. Tente novamente.",
                            onTentarDeNovo = { iniciar(em) },
                            onDispensar = { falhaAoIniciar = null },
                        )
                    }
                    Button(
                        onClick = { confirmarEm = System.currentTimeMillis() },
                        enabled = !iniciando,
                        modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
                    ) { Text(if (iniciando) "Iniciando…" else "Iniciar quatro semanas") }
                }
                CiclosAnteriores(progresso, zona)
                Button(onClick = abrirDiario) { Text("Registrar no diário") }
            }
        }
    }
}

@Composable
internal fun CartaoSequenciaPratica(
    sequencia: ResumoSequencia,
    modifier: Modifier = Modifier,
) {
    val cores = LocalCoresContraprova.current
    val diasExibidos =
        sequencia.diasDaSemana.ifEmpty {
            DayOfWeek.entries.map { DiaSemanaSequencia(it, EstadoDiaSequencia.VAZIO) }
        }
    val textoDias = textoDiasSeguidos(sequencia.diasConsecutivos)
    val textoMelhor = "Melhor: ${textoQuantidadeDias(sequencia.melhorSequenciaDias)}"
    val textoProtecao = textoStatusProtecaoSemanal(sequencia)
    val textoSemanas = textoSemanasSeguidasNaMeta(sequencia.semanasConsecutivasNaMeta)

    OutlinedCard(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(Raios.padrao),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        colors = CardDefaults.outlinedCardColors(containerColor = MaterialTheme.colorScheme.surface),
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Text(
                text = "Sequência de prática",
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.semantics { heading() },
            )
            Row(
                modifier =
                    Modifier
                        .fillMaxWidth()
                        .semantics(mergeDescendants = true) {
                            contentDescription = "Sequência atual: $textoDias. $textoMelhor."
                        },
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Row(
                    modifier = Modifier.weight(1f),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Icon(
                        imageVector = IconesContraprova.Chama,
                        contentDescription = null,
                        tint =
                            if (sequencia.diasConsecutivos > 0) {
                                cores.onSuccessContainer
                            } else {
                                MaterialTheme.colorScheme.onSurfaceVariant
                            },
                        modifier = Modifier.size(28.dp),
                    )
                    Text(
                        text = textoDias,
                        style = MaterialTheme.typography.headlineSmall,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                }
                Text(
                    text = textoMelhor,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            val fontScale = LocalDensity.current.fontScale
            val (fundoPraticado, iconePraticado) = coresDiaPraticado(cores)
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                diasExibidos.forEach { dia ->
                    val rotulo = rotuloDiaSemana(dia.diaSemana, fontScale)
                    val descricaoDia = descricaoAcessivelDiaSequencia(dia)
                    Column(
                        modifier =
                            Modifier
                                .weight(1f)
                                .semantics(mergeDescendants = true) {
                                    contentDescription = descricaoDia
                                },
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        val fundo =
                            when (dia.estado) {
                                EstadoDiaSequencia.PRATICADO -> fundoPraticado
                                EstadoDiaSequencia.PROTEGIDO -> cores.warningContainer
                                EstadoDiaSequencia.PROTECAO_PENDENTE -> MaterialTheme.colorScheme.surface
                                EstadoDiaSequencia.VAZIO -> MaterialTheme.colorScheme.surface
                            }
                        val borda =
                            when (dia.estado) {
                                EstadoDiaSequencia.PRATICADO -> null
                                EstadoDiaSequencia.PROTEGIDO -> BorderStroke(1.dp, cores.warning)
                                EstadoDiaSequencia.PROTECAO_PENDENTE -> null
                                EstadoDiaSequencia.VAZIO ->
                                    BorderStroke(
                                        width = if (dia.ehHoje) 1.5.dp else 1.dp,
                                        color =
                                            if (dia.ehHoje) {
                                                MaterialTheme.colorScheme.primary
                                            } else {
                                                MaterialTheme.colorScheme.outlineVariant
                                            },
                                    )
                            }
                        Box(
                            modifier =
                                Modifier
                                    .size(36.dp)
                                    .clip(CircleShape)
                                    .background(fundo)
                                    .then(
                                        when {
                                            dia.estado == EstadoDiaSequencia.PROTECAO_PENDENTE ->
                                                Modifier.drawBehind {
                                                    val espessura = 2.dp.toPx()
                                                    drawCircle(
                                                        color = cores.warning,
                                                        radius = (size.minDimension - espessura) / 2f,
                                                        style =
                                                            Stroke(
                                                                width = espessura,
                                                                pathEffect =
                                                                    PathEffect.dashPathEffect(
                                                                        floatArrayOf(5.dp.toPx(), 4.dp.toPx()),
                                                                        0f,
                                                                    ),
                                                            ),
                                                    )
                                                }
                                            borda != null -> Modifier.border(borda, CircleShape)
                                            else -> Modifier
                                        },
                                    ),
                            contentAlignment = Alignment.Center,
                        ) {
                            when (dia.estado) {
                                EstadoDiaSequencia.PRATICADO -> {
                                    Icon(
                                        imageVector = IconesContraprova.Check,
                                        contentDescription = null,
                                        tint = iconePraticado,
                                        modifier = Modifier.size(18.dp),
                                    )
                                }
                                EstadoDiaSequencia.PROTEGIDO -> {
                                    Icon(
                                        imageVector = IconesContraprova.FlocoNeve,
                                        contentDescription = null,
                                        tint = cores.onWarningContainer,
                                        modifier = Modifier.size(18.dp),
                                    )
                                }
                                EstadoDiaSequencia.PROTECAO_PENDENTE -> {
                                    Icon(
                                        imageVector = IconesContraprova.Escudo,
                                        contentDescription = null,
                                        tint = cores.warning,
                                        modifier = Modifier.size(18.dp),
                                    )
                                }
                                EstadoDiaSequencia.VAZIO -> Unit
                            }
                        }
                        Text(
                            text = rotulo,
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = if (dia.ehHoje) FontWeight.Bold else FontWeight.Medium,
                            maxLines = 1,
                            softWrap = false,
                            overflow = TextOverflow.Clip,
                            color =
                                when {
                                    dia.estado == EstadoDiaSequencia.PROTECAO_PENDENTE -> cores.warning
                                    dia.ehHoje -> MaterialTheme.colorScheme.primary
                                    else -> MaterialTheme.colorScheme.onSurfaceVariant
                                },
                        )
                    }
                }
            }
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                val bannerAviso = sequencia.protecaoUsadaNaSemana || sequencia.protecaoPendenteHoje
                val fundoBanner =
                    if (bannerAviso) {
                        cores.warningContainer
                    } else {
                        cores.successContainer
                    }
                val bordaBanner =
                    if (bannerAviso) {
                        cores.warning.copy(alpha = 0.6f)
                    } else {
                        cores.success.copy(alpha = 0.4f)
                    }
                val corTextoBanner =
                    if (bannerAviso) {
                        cores.onWarningContainer
                    } else {
                        cores.onSuccessContainer
                    }
                Row(
                    modifier =
                        Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(Raios.sm))
                            .background(fundoBanner)
                            .border(BorderStroke(1.dp, bordaBanner), RoundedCornerShape(Raios.sm))
                            .padding(horizontal = 12.dp, vertical = 8.dp)
                            .semantics(mergeDescendants = true) {
                                contentDescription = textoProtecao
                            },
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Icon(
                        imageVector = IconesContraprova.Escudo,
                        contentDescription = null,
                        tint = corTextoBanner,
                        modifier = Modifier.size(16.dp),
                    )
                    Text(
                        text = textoProtecao,
                        style = MaterialTheme.typography.bodySmall,
                        color = corTextoBanner,
                    )
                }
                Row(
                    modifier =
                        Modifier
                            .fillMaxWidth()
                            .semantics(mergeDescendants = true) {
                                contentDescription = textoSemanas
                            },
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Icon(
                        imageVector = IconesContraprova.SeloVerificado,
                        contentDescription = null,
                        tint =
                            if (sequencia.semanasConsecutivasNaMeta > 0) {
                                cores.onSuccessContainer
                            } else {
                                MaterialTheme.colorScheme.onSurfaceVariant
                            },
                        modifier = Modifier.size(16.dp),
                    )
                    Text(
                        text = textoSemanas,
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
    }
}

internal fun textoDiasSeguidos(dias: Int): String =
    when (dias) {
        1 -> "1 dia seguido"
        else -> "$dias dias seguidos"
    }

private fun textoQuantidadeDias(dias: Int): String =
    when (dias) {
        1 -> "1 dia"
        else -> "$dias dias"
    }

internal fun textoSemanasSeguidasNaMeta(semanas: Int): String =
    when (semanas) {
        1 -> "1 semana seguida na meta"
        else -> "$semanas semanas seguidas na meta"
    }

internal fun coresDiaPraticado(cores: CoresContraprova): Pair<Color, Color> = cores.success to cores.onSuccess

internal fun rotuloDiaSemana(
    dia: DayOfWeek,
    fontScale: Float,
): String =
    if (fontScale > 1.3f) {
        inicialDiaSemana(dia)
    } else {
        siglaDiaSemana(dia)
    }

internal fun textoStatusProtecaoSemanal(sequencia: ResumoSequencia): String {
    val diaUsado = sequencia.diaProtecaoNaSemana
    val diaPendente = sequencia.diaProtecaoPendente
    return when {
        sequencia.protecaoPendenteHoje && diaPendente != null ->
            "Pratique hoje para ativar a proteção ${preposicaoDeDiaSemana(diaPendente)} · Proteção ainda disponível"
        sequencia.protecaoPendenteHoje ->
            "Pratique hoje para ativar a proteção semanal · Proteção ainda disponível"
        sequencia.protecaoUsadaNaSemana && diaUsado != null ->
            "Proteção semanal usada ${preposicaoDiaSemana(diaUsado)} · Nova proteção na segunda"
        sequencia.protecaoUsadaNaSemana ->
            "Proteção semanal usada · Nova proteção na segunda"
        else ->
            "Proteção semanal disponível · Protege 1 dia sem prática"
    }
}

private fun inicialDiaSemana(dia: DayOfWeek): String =
    when (dia) {
        DayOfWeek.MONDAY -> "S"
        DayOfWeek.TUESDAY -> "T"
        DayOfWeek.WEDNESDAY -> "Q"
        DayOfWeek.THURSDAY -> "Q"
        DayOfWeek.FRIDAY -> "S"
        DayOfWeek.SATURDAY -> "S"
        DayOfWeek.SUNDAY -> "D"
    }

private fun siglaDiaSemana(dia: DayOfWeek): String =
    when (dia) {
        DayOfWeek.MONDAY -> "Seg"
        DayOfWeek.TUESDAY -> "Ter"
        DayOfWeek.WEDNESDAY -> "Qua"
        DayOfWeek.THURSDAY -> "Qui"
        DayOfWeek.FRIDAY -> "Sex"
        DayOfWeek.SATURDAY -> "Sáb"
        DayOfWeek.SUNDAY -> "Dom"
    }

private fun nomeDiaSemana(dia: DayOfWeek): String =
    when (dia) {
        DayOfWeek.MONDAY -> "Segunda-feira"
        DayOfWeek.TUESDAY -> "Terça-feira"
        DayOfWeek.WEDNESDAY -> "Quarta-feira"
        DayOfWeek.THURSDAY -> "Quinta-feira"
        DayOfWeek.FRIDAY -> "Sexta-feira"
        DayOfWeek.SATURDAY -> "Sábado"
        DayOfWeek.SUNDAY -> "Domingo"
    }

private fun preposicaoDiaSemana(dia: DayOfWeek): String =
    when (dia) {
        DayOfWeek.MONDAY -> "na segunda"
        DayOfWeek.TUESDAY -> "na terça"
        DayOfWeek.WEDNESDAY -> "na quarta"
        DayOfWeek.THURSDAY -> "na quinta"
        DayOfWeek.FRIDAY -> "na sexta"
        DayOfWeek.SATURDAY -> "no sábado"
        DayOfWeek.SUNDAY -> "no domingo"
    }

private fun preposicaoDeDiaSemana(dia: DayOfWeek): String =
    when (dia) {
        DayOfWeek.MONDAY -> "de segunda"
        DayOfWeek.TUESDAY -> "de terça"
        DayOfWeek.WEDNESDAY -> "de quarta"
        DayOfWeek.THURSDAY -> "de quinta"
        DayOfWeek.FRIDAY -> "de sexta"
        DayOfWeek.SATURDAY -> "de sábado"
        DayOfWeek.SUNDAY -> "de domingo"
    }

private fun descricaoAcessivelDiaSequencia(dia: DiaSemanaSequencia): String {
    val status =
        when (dia.estado) {
            EstadoDiaSequencia.PRATICADO -> "praticado"
            EstadoDiaSequencia.PROTEGIDO -> "protegido pela proteção semanal"
            EstadoDiaSequencia.PROTECAO_PENDENTE -> "proteção semanal pendente — pratique hoje para proteger"
            EstadoDiaSequencia.VAZIO -> "sem prática"
        }
    return "${nomeDiaSemana(dia.diaSemana)}: $status"
}

@Composable private fun DialogoInicioCiclo(
    em: Long,
    zona: ZoneId,
    confirmar: () -> Unit,
    cancelar: () -> Unit,
) {
    val ciclo = novoCiclo(em, zona)
    AlertDialog(
        onDismissRequest = cancelar,
        title = { Text("Iniciar quatro semanas?", modifier = Modifier.semantics { heading() }) },
        text = {
            Column(
                Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Text("Início: ${dataCurta(ciclo.inicioMs, zona)} (hoje).")
                Text("Último dia: ${dataCurta(ciclo.fimMs - 1, zona)}.")
                Text("Sessões já concluídas hoje entram no ciclo.")
            }
        },
        confirmButton = {
            TextButton(onClick = confirmar, modifier = Modifier.heightIn(min = 48.dp)) {
                Text("Confirmar")
            }
        },
        dismissButton = {
            TextButton(onClick = cancelar, modifier = Modifier.heightIn(min = 48.dp)) {
                Text("Cancelar")
            }
        },
    )
}

/** Seção recolhível: os ciclos anteriores só são calculados quando alguém pede. */
@Composable private fun CiclosAnteriores(
    progresso: ServicoProgresso,
    zona: ZoneId,
) {
    var expandido by rememberSaveable { mutableStateOf(false) }
    var relatorioCicloChave by rememberSaveable { mutableStateOf<String?>(null) }
    var relatorioCicloGeradoEm by rememberSaveable { mutableStateOf<Long?>(null) }
    var tentativa by remember { mutableStateOf(0) }
    var estado by remember {
        mutableStateOf<EstadoTela<List<MetricasCiclo>>>(EstadoTela.Carregando)
    }
    LaunchedEffect(expandido, tentativa) {
        if (!expandido) {
            relatorioCicloChave = null
            relatorioCicloGeradoEm = null
            return@LaunchedEffect
        }
        estado = EstadoTela.Carregando
        estado =
            executarEstadoTela("Não foi possível carregar os ciclos anteriores.") {
                progresso.ciclosAnteriores()
            }
    }
    TextButton(onClick = {
        expandido = !expandido
    }, modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)) {
        Text(if (expandido) "Ocultar ciclos anteriores" else "Ver ciclos anteriores")
    }
    if (!expandido) return
    Text(
        "Ciclos anteriores",
        style = MaterialTheme.typography.titleLarge,
        modifier =
            Modifier.semantics {
                heading()
            },
    )
    when (val atual = estado) {
        is EstadoTela.Carregando ->
            EstadoCarregamento(
                "Carregando ciclos…",
                Modifier.fillMaxWidth(),
            )
        is EstadoTela.Erro ->
            PainelErroLocal(titulo = atual.titulo, mensagem = atual.mensagem, onTentarDeNovo = {
                tentativa++
            })
        is EstadoTela.Sucesso -> {
            val cicloSelecionado =
                relatorioCicloChave?.let { chave ->
                    atual.dados.firstOrNull { chaveCiclo(it) == chave }
                }
            LaunchedEffect(atual.dados, relatorioCicloChave) {
                if (relatorioCicloChave != null && cicloSelecionado == null) {
                    relatorioCicloChave = null
                    relatorioCicloGeradoEm = null
                }
            }
            val relatorioCicloAnterior =
                remember(cicloSelecionado, relatorioCicloGeradoEm, zona) {
                    cicloSelecionado?.let { ciclo ->
                        montarRelatorioCiclo(ciclo, relatorioCicloGeradoEm ?: System.currentTimeMillis(), zona)
                    }
                }
            if (atual.dados.isEmpty()) Text("Nenhum ciclo anterior guardado.")
            val agora = System.currentTimeMillis()
            atual.dados.forEach { m ->
                val situacao = if (agora >= m.ciclo.fimMs) "Encerrado" else "Em andamento"
                val origem = if (m.ciclo.iniciadoPeloUsuario) "" else " · Automático de versão anterior"
                Card(Modifier.fillMaxWidth()) {
                    Column(
                        Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Text(
                            textoPeriodo(m, zona),
                            style = MaterialTheme.typography.titleMedium,
                            modifier =
                                Modifier.semantics {
                                    heading()
                                },
                        )
                        Text(situacao + origem, style = MaterialTheme.typography.labelLarge)
                        SelectionContainer {
                            Text(
                                resumoCiclo(m, agora, zona),
                                style = MaterialTheme.typography.bodyMedium,
                            )
                        }
                        OutlinedButton(
                            onClick = {
                                relatorioCicloChave = chaveCiclo(m)
                                relatorioCicloGeradoEm = System.currentTimeMillis()
                            },
                            modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
                        ) {
                            Icon(
                                imageVector = IconesContraprova.Exportar,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp),
                            )
                            Spacer(Modifier.width(8.dp))
                            Text("Exportar relatório")
                        }
                    }
                }
            }
            relatorioCicloAnterior?.let { relatorio ->
                FolhaExportarRelatorio(
                    relatorio = relatorio,
                    onDispensar = {
                        relatorioCicloChave = null
                        relatorioCicloGeradoEm = null
                    },
                )
            }
        }
    }
}

@Composable private fun PainelCiclo(
    m: MetricasCiclo,
    zona: ZoneId,
    agora: Long,
) {
    val chave = chaveCiclo(m)
    var resumo by rememberSaveable(chave) { mutableStateOf<String?>(null) }
    var relatorioExportacaoEm by rememberSaveable(chave) { mutableStateOf<Long?>(null) }
    val relatorioExportacao =
        remember(m, relatorioExportacaoEm, zona) {
            relatorioExportacaoEm?.let { montarRelatorioCiclo(m, it, zona) }
        }
    Text(
        "Ciclo de 4 semanas · ${textoPeriodo(m, zona)}",
        style = MaterialTheme.typography.titleLarge,
        modifier =
            Modifier.semantics {
                heading()
            },
    )
    resultadoDasMetas(m, agora).forEach { meta ->
        Card(
            Modifier.fillMaxWidth().semantics(mergeDescendants = true) {},
        ) {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                    "${meta.nome} · ${meta.status.rotulo}",
                    style = MaterialTheme.typography.titleMedium,
                )
                Text(meta.detalhe)
            }
        }
    }
    val r = m.recorrencia
    if (r.recorrentesSemana4.isNotEmpty()) {
        Text("Pontos recorrentes na semana 4", style = MaterialTheme.typography.titleMedium)
        r.recorrentesSemana4.forEach { Text("• ${it.texto}") }
    }
    Text(
        "Semana a semana",
        style = MaterialTheme.typography.titleMedium,
        modifier =
            Modifier.semantics {
                heading()
            },
    )
    m.semanas.forEach { Text(textoSemana(it, agora)) }
    Text(
        "Casos novos: ${m.casosNovos} · repetições: ${m.repeticoes} · análises sem mapa: ${m.casosSemMapa}",
    )
    Button(
        onClick = {
            relatorioExportacaoEm = System.currentTimeMillis()
        },
        modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
    ) {
        Icon(
            imageVector = IconesContraprova.Exportar,
            contentDescription = null,
            modifier = Modifier.size(18.dp),
        )
        Spacer(Modifier.width(8.dp))
        Text("Exportar relatório")
    }
    OutlinedButton(onClick = {
        resumo = resumoCiclo(m, System.currentTimeMillis(), zona)
    }, modifier = Modifier.fillMaxWidth()) { Text("Gerar resumo do ciclo") }
    resumo?.let { SelectionContainer { Text(it, style = MaterialTheme.typography.bodyMedium) } }
    relatorioExportacao?.let { relatorio ->
        FolhaExportarRelatorio(
            relatorio = relatorio,
            onDispensar = { relatorioExportacaoEm = null },
        )
    }
}

@Composable fun TelaDiario(
    progresso: ServicoProgresso,
    voltar: () -> Unit,
) {
    val scope = rememberCoroutineScope()
    var estadoTela by remember {
        mutableStateOf<EstadoTela<List<EntradaDiario>>>(EstadoTela.Carregando)
    }
    var tentativa by remember { mutableStateOf(0) }
    var texto by rememberSaveable { mutableStateOf("") }
    var registrando by remember { mutableStateOf(false) }
    var erroAcao by remember { mutableStateOf<String?>(null) }
    val zona = remember { ZoneId.systemDefault() }

    LaunchedEffect(tentativa) {
        estadoTela = EstadoTela.Carregando
        estadoTela =
            executarEstadoTela("Não foi possível carregar o diário.") {
                progresso.diario()
            }
    }

    Pagina("Diário", voltar) {
        when (val atual = estadoTela) {
            is EstadoTela.Carregando -> {
                EstadoCarregamento(
                    "Carregando diário…",
                    Modifier.fillMaxWidth().padding(vertical = 32.dp),
                )
            }
            is EstadoTela.Erro -> {
                PainelErroLocal(
                    titulo = atual.titulo,
                    mensagem = atual.mensagem,
                    onTentarDeNovo = { tentativa++ },
                )
            }
            is EstadoTela.Sucesso -> {
                erroAcao?.let { mensagem ->
                    PainelErroLocal(
                        titulo = "Não foi possível registrar no diário",
                        mensagem = mensagem,
                        onDispensar = { erroAcao = null },
                    )
                }
                OutlinedTextField(
                    value = texto,
                    onValueChange = { texto = it },
                    label = { Text("Levei para o trabalho") },
                    modifier = Modifier.fillMaxWidth(),
                )
                Button(
                    enabled = texto.isNotBlank() && !registrando,
                    onClick = {
                        val entrada = texto.trim()
                        if (entrada.isBlank() || registrando) return@Button
                        registrando = true
                        erroAcao = null
                        scope.launch {
                            try {
                                val agora = System.currentTimeMillis()
                                progresso.registrarDiario(entrada, agora = agora)
                                val existentes = (estadoTela as? EstadoTela.Sucesso)?.dados.orEmpty()
                                val novaEntrada =
                                    EntradaDiario(
                                        id = UUID.randomUUID().toString(),
                                        texto = entrada,
                                        pontoId = null,
                                        criadaEm = agora,
                                    )
                                texto = ""
                                estadoTela = EstadoTela.Sucesso(listOf(novaEntrada) + existentes)
                            } catch (cancelamento: CancellationException) {
                                throw cancelamento
                            } catch (erro: Exception) {
                                RegistroFalhas.registrar("salvar registro no diário", erro)
                                erroAcao = "Não foi possível salvar o registro no diário. Tente novamente."
                            } finally {
                                registrando = false
                            }
                        }
                    },
                ) { Text(if (registrando) "Registrando…" else "Registrar") }
                if (atual.dados.isEmpty()) {
                    EstadoVazio(
                        titulo = "Nenhum registro no diário ainda",
                        descricao = "Anote acima um aprendizado ou pergunta que você levou para o trabalho.",
                    )
                } else {
                    atual.dados.forEach { entrada ->
                        Card(
                            modifier = Modifier.fillMaxWidth(),
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                        ) {
                            Column(
                                modifier = Modifier.padding(16.dp),
                                verticalArrangement = Arrangement.spacedBy(4.dp),
                            ) {
                                Text(
                                    text = dataCurta(entrada.criadaEm, zona),
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                                Text(
                                    text = entrada.texto,
                                    style = MaterialTheme.typography.bodyMedium,
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}
