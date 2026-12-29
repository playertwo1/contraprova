package contraprova.progresso

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import contraprova.relatorio.FolhaExportarRelatorio
import contraprova.relatorio.montarRelatorioCiclo
import contraprova.ui.EstadoCarregamento
import contraprova.ui.EstadoTela
import contraprova.ui.IconesContraprova
import contraprova.ui.PainelErroLocal
import contraprova.ui.executarEstadoTela
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import java.time.ZoneId

private fun chaveCiclo(m: MetricasCiclo): String = "${m.ciclo.inicioMs}:${m.ciclo.fimMs}:${m.ciclo.iniciadoPeloUsuario}"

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
        DialogoInicioCiclo(em, zona, confirmar = { iniciar(em) }, cancelar = { confirmarEm = null })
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
                            contentDescription = "Progresso semanal: ${d9.sessoesNaSemana} de ${d9.metaSemanal} sessões"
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
                        if (d9.ciclo == null) {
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
    TextButton(onClick = { expandido = !expandido }, modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)) {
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
            PainelErroLocal(titulo = atual.titulo, mensagem = atual.mensagem, onTentarDeNovo = { tentativa++ })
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
        onClick = { relatorioExportacaoEm = System.currentTimeMillis() },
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
