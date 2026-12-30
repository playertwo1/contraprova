package contraprova.progresso

import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.Animatable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.viewmodel.compose.viewModel
import contraprova.ui.BlocoTinta
import contraprova.ui.BotaoContorno
import contraprova.ui.BotaoTexto
import contraprova.ui.Escala
import contraprova.ui.EstadoCarregamento
import contraprova.ui.EstadoTela
import contraprova.ui.EstadoVazio
import contraprova.ui.Fio
import contraprova.ui.LocalTintas
import contraprova.ui.MARGEM_TELA
import contraprova.ui.Molas
import contraprova.ui.PainelErroLocal
import contraprova.ui.Tela
import contraprova.ui.Titulo
import contraprova.ui.archivo
import contraprova.ui.ouDireto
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

@Composable
fun TelaRevisoes(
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
    var indiceAtual by rememberSaveable { mutableIntStateOf(0) }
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

    val tintas = LocalTintas.current
    val dados = (estado.estadoTela as? EstadoTela.Sucesso)?.dados
    val momentoAtual = agora()
    val pendentesFiltradas = dados?.pendentes?.filtrarPorOrigem(filtroOrigem).orEmpty()
    val proximasFiltradas = dados?.proximas?.filtrarPorOrigem(filtroOrigem).orEmpty()
    val suspensasFiltradas = dados?.suspensas?.filtrarPorOrigem(filtroOrigem).orEmpty()
    val proximasTresDias = proximasFiltradas.filter { it.proximaEm <= momentoAtual + JANELA_ESTUDAR_PROXIMAS_MS }
    val visiveis =
        when (filaAtual) {
            FilaRevisao.PENDENTES -> pendentesFiltradas
            FilaRevisao.PROXIMAS ->
                if (somenteProximosTresDias) proximasTresDias else proximasFiltradas
            FilaRevisao.SUSPENSAS -> suspensasFiltradas
        }
    val indiceSeguro = if (visiveis.isEmpty()) 0 else indiceAtual.coerceIn(0, visiveis.lastIndex)
    val itemAtual = visiveis.getOrNull(indiceSeguro)
    val revelada = itemAtual != null && itemAtual.id in reveladas

    Scaffold(
        snackbarHost = { SnackbarHost(snackbarHostState) },
        contentWindowInsets = WindowInsets(0),
    ) { innerPadding ->
        Tela(
            modifier = Modifier.padding(innerPadding),
            cor = tintas.papel,
            topo = {
                if (itemAtual != null) {
                    val origemTexto = if (itemAtual.origem == OrigemRevisao.PONTO_CEGO) "Ponto cego" else "Conversa"
                    val subtituloTopo =
                        when (filaAtual) {
                            FilaRevisao.PENDENTES -> origemTexto
                            FilaRevisao.PROXIMAS -> "$origemTexto · Vence em ${dataCurta(itemAtual.proximaEm, zona)}"
                            FilaRevisao.SUSPENSAS -> "$origemTexto · Suspensa"
                        }
                    contraprova.ui.TopoTela(
                        titulo = "${indiceSeguro + 1} de ${visiveis.size}",
                        subtitulo = subtituloTopo,
                        onVoltar = voltar,
                        acoes = {
                            MenuCartaoRevisao(
                                itemId = itemAtual.id,
                                suspenso = itemAtual.suspenso,
                                gravando = itemAtual.id in estado.gravando,
                                onAdiar = { viewModel.adiar(itemAtual, filaAtual) },
                                onAlternarSuspensao = { viewModel.alternarSuspensao(itemAtual, filaAtual, it) },
                                onExcluir = { viewModel.excluir(itemAtual, filaAtual) },
                            )
                        },
                    )
                } else {
                    contraprova.ui.TopoTela(
                        titulo = tituloFilaRevisao(filaAtual),
                        onVoltar = voltar,
                    )
                }
            },
            rodape =
                if (itemAtual != null) {
                    {
                        val gravando = itemAtual.id in estado.gravando
                        when {
                            itemAtual.suspenso -> {
                                BotaoContorno(
                                    enabled = !gravando,
                                    onClick = { viewModel.alternarSuspensao(itemAtual, filaAtual, false) },
                                    modifier = Modifier.fillMaxWidth(),
                                ) { Text("Reativar") }
                            }
                            !revelada -> {
                                BotaoContorno(
                                    onClick = { reveladas = reveladas + itemAtual.id },
                                    modifier = Modifier.fillMaxWidth(),
                                ) { Text("Mostrar resposta") }
                            }
                            else -> {
                                Text(
                                    text = "Você lembrou?",
                                    style = Escala.corpo.copy(fontFamily = archivo(640), fontWeight = FontWeight(640)),
                                    modifier = Modifier.padding(bottom = 4.dp),
                                )
                                BotoesRespostaRevisao(
                                    etapa = itemAtual.etapa,
                                    gravando = gravando,
                                    onResponder = { viewModel.responder(itemAtual, filaAtual, it) },
                                )
                            }
                        }
                    }
                } else {
                    null
                },
        ) {
            when (val atual = estado.estadoTela) {
                is EstadoTela.Carregando -> {
                    EstadoCarregamento(
                        "Carregando revisões…",
                        Modifier.fillMaxWidth().padding(vertical = 32.dp),
                    )
                }
                is EstadoTela.Erro -> {
                    PainelErroLocal(
                        titulo = atual.titulo,
                        mensagem = atual.mensagem,
                        onTentarDeNovo = { viewModel.tentarNovamente() },
                        modifier = Modifier.padding(horizontal = MARGEM_TELA, vertical = 12.dp),
                    )
                }
                is EstadoTela.Sucesso -> {
                    estado.erroAcao?.let { mensagem ->
                        PainelErroLocal(
                            titulo = "Não foi possível atualizar a revisão",
                            mensagem = mensagem,
                            onDispensar = { viewModel.dispensarErroAcao() },
                            modifier = Modifier.padding(horizontal = MARGEM_TELA, vertical = 8.dp),
                        )
                    }
                    if (itemAtual != null) {
                        val aoCompor = LocalAoComporCartaoRevisao.current
                        if (aoCompor != null) {
                            SideEffect { aoCompor(itemAtual.id) }
                        }
                        Text(
                            text = perguntaDaRevisao(itemAtual),
                            modifier =
                                Modifier
                                    .fillMaxWidth()
                                    .padding(start = MARGEM_TELA, end = MARGEM_TELA, top = 8.dp, bottom = 18.dp)
                                    .semantics { heading() },
                            style = Escala.titulo1,
                        )
                        itemAtual.contexto?.takeIf(String::isNotBlank)?.let { fala ->
                            CitacaoContextoRevisao(
                                fala = fala,
                                modifier = Modifier.padding(start = MARGEM_TELA, end = MARGEM_TELA, bottom = 16.dp),
                            )
                        }
                        if (revelada && !itemAtual.suspenso) {
                            BlocoRespostaDobra(
                                item = itemAtual,
                            )
                        }
                        if (visiveis.size > 1) {
                            Row(
                                modifier = Modifier.fillMaxWidth().padding(horizontal = MARGEM_TELA, vertical = 8.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                            ) {
                                BotaoTexto(
                                    onClick = { indiceAtual = (indiceSeguro - 1).coerceAtLeast(0) },
                                    enabled = indiceSeguro > 0,
                                ) { Text("Anterior") }
                                BotaoTexto(
                                    onClick = { indiceAtual = (indiceSeguro + 1).coerceAtMost(visiveis.lastIndex) },
                                    enabled = indiceSeguro < visiveis.lastIndex,
                                ) { Text("Próxima") }
                            }
                        }
                        Spacer(Modifier.height(12.dp))
                        Fio()
                    }
                    Column(
                        modifier = Modifier.fillMaxWidth().padding(horizontal = MARGEM_TELA, vertical = 16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        if (itemAtual == null) {
                            Titulo(tituloFilaRevisao(filaAtual))
                        }
                        Text(
                            text = textoRetencao(atual.dados.retencao),
                            color = tintas.tinta2,
                            style = Escala.apoio,
                        )
                        BarraFilasRevisao(
                            filaAtual = filaAtual,
                            pendentes = pendentesFiltradas.size,
                            proximas = proximasFiltradas.size,
                            suspensas = suspensasFiltradas.size,
                            onSelecionar = { novaFila ->
                                filaAtual = novaFila
                                somenteProximosTresDias = false
                                indiceAtual = 0
                            },
                        )
                        LinhaFiltrosOrigem(
                            filtroAtual = filtroOrigem,
                            onSelecionar = {
                                filtroOrigem = it
                                indiceAtual = 0
                            },
                        )
                        if (filaAtual == FilaRevisao.PROXIMAS && somenteProximosTresDias) {
                            BannerAcaoRevisao(
                                texto = "Estudando próximas (3 dias)",
                                rotuloAcao = "Ver todas",
                                onAcao = {
                                    somenteProximosTresDias = false
                                    indiceAtual = 0
                                },
                            )
                        }
                        if (visiveis.isEmpty()) {
                            EstadoVazioRevisoes(
                                filaAtual = filaAtual,
                                filtroOrigem = filtroOrigem,
                                somenteProximosTresDias = somenteProximosTresDias,
                                dados = atual.dados,
                                proximasFiltradas = proximasFiltradas,
                                proximasTresDias = proximasTresDias,
                                onLimparFiltro = {
                                    filtroOrigem = null
                                    indiceAtual = 0
                                },
                                onEstudarProximas = {
                                    filaAtual = FilaRevisao.PROXIMAS
                                    somenteProximosTresDias = proximasTresDias.isNotEmpty()
                                    indiceAtual = 0
                                },
                                onVerTodasProximas = {
                                    somenteProximosTresDias = false
                                    indiceAtual = 0
                                },
                            )
                        } else if (filaAtual == FilaRevisao.PENDENTES && proximasFiltradas.isNotEmpty()) {
                            BannerAcaoRevisao(
                                texto = "Sem pressa?",
                                rotuloAcao = rotuloEstudarProximas(proximasTresDias.isNotEmpty()),
                                onAcao = {
                                    filaAtual = FilaRevisao.PROXIMAS
                                    somenteProximosTresDias = proximasTresDias.isNotEmpty()
                                    indiceAtual = 0
                                },
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun BlocoRespostaDobra(item: ItemRevisao) {
    val tintas = LocalTintas.current
    val specDobra = Molas.dobra.ouDireto<Float>()
    val densidade = LocalDensity.current.density
    val rotacao = remember(item.id) { Animatable(-96f) }
    LaunchedEffect(item.id) {
        rotacao.animateTo(0f, specDobra)
    }
    BlocoTinta(
        cor = tintas.vermelho,
        modifier =
            Modifier.graphicsLayer {
                rotationX = rotacao.value
                transformOrigin = TransformOrigin(0.5f, 0f)
                cameraDistance = 12f * densidade
                alpha = ((96f + rotacao.value) / 96f).coerceIn(0f, 1f)
            },
        recuo = PaddingValues(horizontal = MARGEM_TELA, vertical = 22.dp),
        arranjo = Arrangement.spacedBy(12.dp),
    ) {
        Titulo("Uma boa resposta passa por", estilo = Escala.titulo3)
        Text(
            text = explicacaoDaRevisao(item),
            style =
                Escala.titulo2.copy(
                    fontSize = 24.sp,
                    lineHeight = 30.sp,
                    fontFamily = archivo(560, 94f),
                    fontWeight = FontWeight(560),
                ),
        )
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
