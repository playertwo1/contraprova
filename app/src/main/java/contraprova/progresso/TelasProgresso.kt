package contraprova.progresso

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import contraprova.dados.RegistroFalhas
import contraprova.ia.ErroIa
import contraprova.ia.TipoErroIa
import contraprova.relatorio.FolhaExportarRelatorio
import contraprova.relatorio.RelatorioCoaching
import contraprova.relatorio.montarRelatorioCiclo
import contraprova.ui.BotaoVoltarPadrao
import contraprova.ui.EstadoCarregamento
import contraprova.ui.EstadoTela
import contraprova.ui.EstadoVazio
import contraprova.ui.IconesContraprova
import contraprova.ui.PainelErroIa
import contraprova.ui.PainelErroLocal
import contraprova.ui.executarEstadoTela
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import java.time.ZoneId
import java.util.UUID

private data class DadosRevisoes(
    val itens: List<ItemRevisao>,
    val retencao: RetencaoRevisao,
)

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
        if (carregando) CircularProgressIndicator()
        erro?.let { PainelErroIa(it, onTentarDeNovo = ::carregar, onSecundaria = onSecundaria) }
        mapa?.let { m ->
            listOf(
                TipoPonto.PERGUNTA to "Perguntas que você não fez",
                TipoPonto.RISCO to "Riscos que você não citou",
            ).forEach { (tipo, titulo) ->
                Text(titulo, style = MaterialTheme.typography.titleLarge)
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
            Text("Riscos deste caso", style = MaterialTheme.typography.titleLarge)
            m.riscosDoCaso.forEach { Text("• $it") }
            var expandido by remember { mutableStateOf(false) }
            TextButton(onClick = {
                expandido = !expandido
            }) { Text(if (expandido) "Ocultar pontos cobertos" else "Ver pontos cobertos") }
            if (expandido)m.cobertos.forEach { Text("• ${textoDoPonto(it)}") }
        }
    }
}

@Composable fun TelaRevisoes(
    progresso: ServicoProgresso,
    voltar: () -> Unit,
) {
    val scope = rememberCoroutineScope()
    val snackbarHostState = remember { SnackbarHostState() }
    var estadoTela by remember { mutableStateOf<EstadoTela<DadosRevisoes>>(EstadoTela.Carregando) }
    var tentativa by remember { mutableStateOf(0) }
    var reveladas by remember { mutableStateOf(setOf<String>()) }
    var gravando by remember { mutableStateOf(setOf<String>()) }
    var erroAcao by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(tentativa) {
        estadoTela = EstadoTela.Carregando
        estadoTela =
            executarEstadoTela("Não foi possível carregar as revisões pendentes.") {
                DadosRevisoes(progresso.revisoesPendentes(), progresso.retencaoRevisoes())
            }
    }

    Scaffold(
        snackbarHost = { SnackbarHost(snackbarHostState) },
    ) { innerPadding ->
        Pagina("Revisões pendentes", voltar, modifier = Modifier.padding(innerPadding)) {
            when (val atual = estadoTela) {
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
                        onTentarDeNovo = { tentativa++ },
                    )
                }
                is EstadoTela.Sucesso -> {
                    val dados = atual.dados
                    erroAcao?.let { mensagem ->
                        PainelErroLocal(
                            titulo = "Não foi possível atualizar a revisão",
                            mensagem = mensagem,
                            onDispensar = { erroAcao = null },
                        )
                    }
                    Text(
                        textoRetencao(dados.retencao),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    if (dados.itens.isEmpty()) {
                        EstadoVazio(
                            titulo = "Você não tem revisões pendentes.",
                            descricao = "Novas revisões aparecem automaticamente após concluir análises e conversas.",
                        )
                    }
                    dados.itens.forEach { item ->
                        val revelada = item.id in reveladas
                        Card(
                            Modifier.fillMaxWidth(),
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                        ) {
                            Column(
                                Modifier.padding(16.dp),
                                verticalArrangement = Arrangement.spacedBy(12.dp),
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
                                Text(
                                    perguntaDaRevisao(item),
                                    style = MaterialTheme.typography.titleMedium,
                                )
                                item.contexto?.takeIf(String::isNotBlank)?.let { fala ->
                                    Row(
                                        modifier =
                                            Modifier
                                                .fillMaxWidth()
                                                .height(IntrinsicSize.Min)
                                                .background(
                                                    MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
                                                    RoundedCornerShape(topEnd = 8.dp, bottomEnd = 8.dp),
                                                ),
                                    ) {
                                        Box(
                                            Modifier
                                                .width(4.dp)
                                                .fillMaxHeight()
                                                .background(MaterialTheme.colorScheme.primary),
                                        )
                                        Text(
                                            text = "“$fala”",
                                            style = MaterialTheme.typography.bodyMedium,
                                            color = MaterialTheme.colorScheme.onSurface,
                                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                                        )
                                    }
                                }
                                if (!revelada) {
                                    Button(
                                        onClick = { reveladas = reveladas + item.id },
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
                                    RespostaRevisao.entries.chunked(2).forEach { linha ->
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                                        ) {
                                            linha.forEach { resposta ->
                                                val intervalo = textoIntervalo(resposta, item.etapa)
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
                                                    enabled = item.id !in gravando,
                                                    onClick = {
                                                        if (item.id in gravando) return@OutlinedButton
                                                        val snapshot = item
                                                        gravando = gravando + item.id
                                                        erroAcao = null
                                                        scope.launch {
                                                            var gravado = false
                                                            try {
                                                                progresso.responderRevisao(item.id, resposta)
                                                                val novaRetencao = progresso.retencaoRevisoes()
                                                                reveladas = reveladas - item.id
                                                                (estadoTela as? EstadoTela.Sucesso)?.let { sucesso ->
                                                                    estadoTela =
                                                                        EstadoTela.Sucesso(
                                                                            DadosRevisoes(
                                                                                sucesso.dados.itens.filterNot { it.id == item.id },
                                                                                novaRetencao,
                                                                            ),
                                                                        )
                                                                }
                                                                gravado = true
                                                            } catch (cancelamento: CancellationException) {
                                                                throw cancelamento
                                                            } catch (erro: Exception) {
                                                                RegistroFalhas.registrar(
                                                                    "salvar resposta da revisão",
                                                                    erro,
                                                                )
                                                                erroAcao =
                                                                    "Não foi possível salvar sua resposta. Tente novamente."
                                                            } finally {
                                                                gravando = gravando - item.id
                                                            }
                                                            if (gravado) {
                                                                snackbarHostState.currentSnackbarData?.dismiss()
                                                                val resultado =
                                                                    snackbarHostState.showSnackbar(
                                                                        message =
                                                                            "Resposta registrada · ${rotuloResposta(resposta)}",
                                                                        actionLabel = "Desfazer",
                                                                        duration = SnackbarDuration.Short,
                                                                    )
                                                                if (resultado == SnackbarResult.ActionPerformed &&
                                                                    snapshot.id !in gravando
                                                                ) {
                                                                    gravando = gravando + snapshot.id
                                                                    erroAcao = null
                                                                    try {
                                                                        progresso.restaurarRevisao(snapshot)
                                                                        val retencaoRestaurada =
                                                                            progresso.retencaoRevisoes()
                                                                        reveladas = reveladas + snapshot.id
                                                                        (estadoTela as? EstadoTela.Sucesso)?.let { sucesso ->
                                                                            val pendentesRestauradas =
                                                                                (
                                                                                    sucesso.dados.itens.filterNot {
                                                                                        it.id == snapshot.id
                                                                                    } + snapshot
                                                                                ).sortedBy { it.proximaEm }
                                                                            estadoTela =
                                                                                EstadoTela.Sucesso(
                                                                                    DadosRevisoes(
                                                                                        pendentesRestauradas,
                                                                                        retencaoRestaurada,
                                                                                    ),
                                                                                )
                                                                        }
                                                                    } catch (cancelamento: CancellationException) {
                                                                        throw cancelamento
                                                                    } catch (erro: Exception) {
                                                                        RegistroFalhas.registrar(
                                                                            "desfazer resposta da revisão",
                                                                            erro,
                                                                        )
                                                                        erroAcao =
                                                                            "Não foi possível desfazer a resposta. Tente novamente."
                                                                    } finally {
                                                                        gravando = gravando - snapshot.id
                                                                    }
                                                                }
                                                            }
                                                        }
                                                    },
                                                    colors =
                                                        ButtonDefaults.outlinedButtonColors(
                                                            containerColor = containerColor,
                                                            contentColor = contentColor,
                                                        ),
                                                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp),
                                                    modifier = Modifier.weight(1f).heightIn(min = 48.dp),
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
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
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
    var confirmarEm by remember { mutableStateOf<Long?>(null) }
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
    var expandido by remember { mutableStateOf(false) }
    var tentativa by remember { mutableStateOf(0) }
    var estado by remember {
        mutableStateOf<EstadoTela<List<MetricasCiclo>>>(EstadoTela.Carregando)
    }
    LaunchedEffect(expandido, tentativa) {
        if (!expandido) return@LaunchedEffect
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
            var relatorioCicloAnterior by remember { mutableStateOf<RelatorioCoaching?>(null) }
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
                                relatorioCicloAnterior =
                                    montarRelatorioCiclo(m, System.currentTimeMillis(), zona)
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
                    onDispensar = { relatorioCicloAnterior = null },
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
    var resumo by remember(m) { mutableStateOf<String?>(null) }
    var relatorioExportacao by remember(m) { mutableStateOf<RelatorioCoaching?>(null) }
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
            relatorioExportacao = montarRelatorioCiclo(m, System.currentTimeMillis(), zona)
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
            onDispensar = { relatorioExportacao = null },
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
    var texto by remember { mutableStateOf("") }
    var registrando by remember { mutableStateOf(false) }
    var erroAcao by remember { mutableStateOf<String?>(null) }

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
                ) { Text("Registrar") }
                if (atual.dados.isEmpty()) {
                    EstadoVazio(
                        titulo = "Nenhum registro no diário ainda",
                        descricao = "Anote acima um aprendizado ou pergunta que você levou para o trabalho.",
                    )
                } else {
                    atual.dados.forEach { Text(it.texto) }
                }
            }
        }
    }
}
