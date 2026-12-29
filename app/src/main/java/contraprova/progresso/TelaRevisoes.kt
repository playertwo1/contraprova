package contraprova.progresso

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import contraprova.ui.Apoio
import contraprova.ui.BotaoVoltarPadrao
import contraprova.ui.EstadoCarregamento
import contraprova.ui.EstadoTela
import contraprova.ui.EstadoVazio
import contraprova.ui.PainelErroLocal
import contraprova.ui.Titulo
import java.time.ZoneId

internal fun tituloFilaRevisao(fila: FilaRevisao): String =
    when (fila) {
        FilaRevisao.PENDENTES -> "Revisões pendentes"
        FilaRevisao.PROXIMAS -> "Próximas revisões"
        FilaRevisao.SUSPENSAS -> "Revisões suspensas"
    }

internal fun rotuloEstudarProximas(temNosProximosTresDias: Boolean): String = if (temNosProximosTresDias) "Estudar próximas (3 dias)" else "Estudar próximas"

private val SaverConjuntoTexto =
    listSaver<Set<String>, String>(
        save = { it.toList() },
        restore = { it.toSet() },
    )

internal val LocalAoComporCartaoRevisao = staticCompositionLocalOf<((String) -> Unit)?> { null }

@Composable fun TelaRevisoes(
    progresso: ServicoProgresso,
    agora: () -> Long = System::currentTimeMillis,
    modelo: RevisoesViewModel? = null,
    voltar: () -> Unit,
) {
    val snackbarHostState = remember { SnackbarHostState() }
    val zona = remember { ZoneId.systemDefault() }
    val viewModel = modelo ?: viewModel { RevisoesViewModel(progresso, agora, zona) }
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
        reveladas = if (evento.revelar) reveladas + evento.itemId else reveladas - evento.itemId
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
                Titulo(tituloFilaRevisao(filaAtual))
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
                    val proximasTresDias = proximasFiltradas.filter { it.proximaEm <= momentoAtual + JANELA_ESTUDAR_PROXIMAS_MS }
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
                        Apoio(textoRetencao(dados.retencao))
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
                            EstadoVazioRevisoes(
                                filaAtual = filaAtual,
                                filtroOrigem = filtroOrigem,
                                somenteProximosTresDias = somenteProximosTresDias,
                                dados = dados,
                                proximasFiltradas = proximasFiltradas,
                                proximasTresDias = proximasTresDias,
                                onLimparFiltro = { filtroOrigem = null },
                                onEstudarProximas = {
                                    filaAtual = FilaRevisao.PROXIMAS
                                    somenteProximosTresDias = proximasTresDias.isNotEmpty()
                                },
                                onVerTodasProximas = { somenteProximosTresDias = false },
                            )
                        }
                    } else {
                        val filaDaLista = filaAtual
                        items(visiveis, key = { it.id }) { item ->
                            CartaoRevisao(
                                item = item,
                                fila = filaDaLista,
                                zona = zona,
                                revelada = item.id in reveladas,
                                gravando = item.id in estado.gravando,
                                onRevelar = { reveladas = reveladas + item.id },
                                onResponder = { viewModel.responder(item, filaDaLista, it) },
                                onAdiar = { viewModel.adiar(item, filaDaLista) },
                                onAlternarSuspensao = { viewModel.alternarSuspensao(item, filaDaLista, it) },
                                onExcluir = { viewModel.excluir(item, filaDaLista) },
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
private fun EstadoVazioRevisoes(
    filaAtual: FilaRevisao,
    filtroOrigem: OrigemRevisao?,
    somenteProximosTresDias: Boolean,
    dados: DadosRevisoes,
    proximasFiltradas: List<ItemRevisao>,
    proximasTresDias: List<ItemRevisao>,
    onLimparFiltro: () -> Unit,
    onEstudarProximas: () -> Unit,
    onVerTodasProximas: () -> Unit,
) {
    when (filaAtual) {
        FilaRevisao.PENDENTES ->
            when {
                filtroOrigem != null && dados.pendentes.isNotEmpty() ->
                    EstadoVazio(
                        titulo = "Nenhuma revisão pendente neste filtro.",
                        descricao = "Limpe o filtro para ver todas as revisões pendentes.",
                        acaoPrincipal = "Mostrar todas",
                        onAcaoPrincipal = onLimparFiltro,
                    )
                proximasFiltradas.isNotEmpty() -> {
                    val temTresDias = proximasTresDias.isNotEmpty()
                    val qtd = if (temTresDias) proximasTresDias.size else proximasFiltradas.size
                    val periodo = if (temTresDias) "nos próximos $DIAS_ESTUDAR_PROXIMAS dias" else "para os próximos dias"
                    val descricaoProximas =
                        if (qtd == 1) "Há 1 revisão programada $periodo." else "Há $qtd revisões programadas $periodo."
                    EstadoVazio(
                        titulo = "Você não tem revisões pendentes.",
                        descricao = descricaoProximas,
                        acaoPrincipal = rotuloEstudarProximas(temTresDias),
                        onAcaoPrincipal = onEstudarProximas,
                    )
                }
                else ->
                    EstadoVazio(
                        titulo = "Você não tem revisões pendentes.",
                        descricao = "Novas revisões aparecem automaticamente após concluir análises e conversas.",
                    )
            }
        FilaRevisao.PROXIMAS ->
            when {
                filtroOrigem != null && proximasFiltradas.isEmpty() && dados.proximas.isNotEmpty() ->
                    EstadoVazio(
                        titulo = "Nenhuma revisão programada neste filtro.",
                        descricao = "Limpe o filtro para ver todas as revisões programadas.",
                        acaoPrincipal = "Mostrar todas",
                        onAcaoPrincipal = onLimparFiltro,
                    )
                somenteProximosTresDias && proximasFiltradas.isNotEmpty() ->
                    EstadoVazio(
                        titulo = "Nenhuma revisão nos próximos 3 dias.",
                        descricao = "Ainda há revisões programadas para datas mais à frente.",
                        acaoPrincipal = "Ver todas as próximas",
                        onAcaoPrincipal = onVerTodasProximas,
                    )
                else ->
                    EstadoVazio(
                        titulo = "Nenhuma revisão programada.",
                        descricao = "Quando você responder ou agendar revisões futuras, elas aparecerão aqui.",
                    )
            }
        FilaRevisao.SUSPENSAS ->
            if (filtroOrigem != null && dados.suspensas.isNotEmpty()) {
                EstadoVazio(
                    titulo = "Nenhuma revisão suspensa neste filtro.",
                    descricao = "Limpe o filtro para ver todas as revisões suspensas.",
                    acaoPrincipal = "Mostrar todas",
                    onAcaoPrincipal = onLimparFiltro,
                )
            } else {
                EstadoVazio(
                    titulo = "Nenhuma revisão suspensa.",
                    descricao = "Cartões suspensos ficam guardados aqui até você decidir reativá-los.",
                )
            }
    }
}
