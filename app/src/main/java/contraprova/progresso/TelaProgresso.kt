package contraprova.progresso

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import contraprova.analise.Criterio
import contraprova.analise.SessaoAnalise
import contraprova.calibracao.avaliacaoVisivel
import contraprova.relatorio.FolhaExportarRelatorio
import contraprova.relatorio.montarRelatorioCiclo
import contraprova.ui.*
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import java.time.ZoneId

private fun chaveCiclo(m: MetricasCiclo): String = "${m.ciclo.inicioMs}:${m.ciclo.fimMs}:${m.ciclo.iniciadoPeloUsuario}"

@Composable fun TelaProgresso(
    progresso: ServicoProgresso,
    voltar: () -> Unit,
    abrirRevisoes: (() -> Unit)? = null,
    carregarAnalises: suspend () -> List<SessaoAnalise> = { emptyList() },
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
    val cicloAtual = (estadoTela as? EstadoTela.Sucesso)?.dados?.ciclo
    var exportarEm by rememberSaveable { mutableStateOf<Long?>(null) }
    var notas by remember { mutableStateOf(emptyMap<Criterio, Double>()) }
    LaunchedEffect(cicloAtual) {
        val ciclo = cicloAtual?.ciclo ?: return@LaunchedEffect
        val leitura =
            executarEstadoTela("Não foi possível carregar as notas.") {
                carregarAnalises()
                    .mapNotNull { it.avaliacaoVisivel }
                    .filter { it.avaliadaEm in ciclo.inicioMs until ciclo.fimMs }
                    .flatMap { it.criterios }
                    .groupBy { it.criterio }
                    .mapValues { (_, notas) -> notas.map { it.pontos }.average() }
            }
        notas = (leitura as? EstadoTela.Sucesso)?.dados.orEmpty()
    }
    BackHandler(onBack = voltar)
    exportarEm?.let { quando ->
        cicloAtual?.let { m ->
            FolhaExportarRelatorio(
                relatorio = remember(m, quando, zona) { montarRelatorioCiclo(m, quando, zona) },
                onDispensar = { exportarEm = null },
            )
        }
    }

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

    val tintas = LocalTintas.current
    Tela(
        cor = tintas.bandeja,
        topo = {
            Row(
                Modifier.fillMaxWidth().padding(start = MARGEM_TELA, end = 12.dp).heightIn(min = 56.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text("Progresso", Modifier.weight(1f).semantics { heading() }, style = Escala.titulo2)
                if (cicloAtual != null) BotaoIcone(IconesContraprova.Exportar, "Exportar relatório", { exportarEm = System.currentTimeMillis() })
            }
        },
    ) {
        when (val atual = estadoTela) {
            is EstadoTela.Carregando -> {
                EstadoCarregamento(
                    "Carregando progresso…",
                    Modifier.fillMaxWidth().padding(vertical = 32.dp),
                )
            }
            is EstadoTela.Erro -> {
                PainelErroLocal(
                    modifier = Modifier.padding(horizontal = MARGEM_TELA, vertical = 8.dp),
                    titulo = atual.titulo,
                    mensagem = atual.mensagem,
                    onTentarDeNovo = { tentativa++ },
                )
            }
            is EstadoTela.Sucesso -> {
                val d9 = atual.dados
                val agora = remember(d9) { System.currentTimeMillis() }
                d9.ciclo?.let { m ->
                    GraficoCiclo(m, zona, agora, d9.metaSemanal)
                    PainelCiclo(m, zona, agora, notas, onExportar = { exportarEm = System.currentTimeMillis() })
                }
                abrirRevisoes?.let { LinhaIr("Revisões", it) }
                LinhaIr("Registrar no diário", abrirDiario)
                Column(Modifier.fillMaxWidth().background(tintas.papel).padding(MARGEM_TELA), Arrangement.spacedBy(12.dp)) {
                    CartaoSequenciaPratica(d9.sequencia)
                    Titulo("Hábito · ${textoMetaSemanal(d9.sessoesNaSemana, d9.metaSemanal)} nesta semana", estilo = Escala.titulo3)
                    Apoio("Conta sessão avaliada com 10 a 20 minutos ativos. Pausas de mais de 5 minutos em segundo plano não entram no tempo.")
                }
                Column(Modifier.fillMaxWidth().padding(MARGEM_TELA), Arrangement.spacedBy(12.dp)) {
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
                        Botao(
                            onClick = { confirmarEm = System.currentTimeMillis() },
                            enabled = !iniciando,
                            modifier = Modifier.fillMaxWidth(),
                        ) { Text(if (iniciando) "Iniciando…" else "Iniciar quatro semanas") }
                    }
                    CiclosAnteriores(progresso, zona)
                }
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
    DialogoConfirmacao(
        titulo = "Iniciar quatro semanas?",
        confirmar = "Confirmar",
        onConfirmar = confirmar,
        onDispensar = cancelar,
    ) {
        Column(
            Modifier.verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(Espacamento.sm),
        ) {
            Text("Início: ${dataCurta(ciclo.inicioMs, zona)} (hoje).")
            Text("Último dia: ${dataCurta(ciclo.fimMs - 1, zona)}.")
            Text("Sessões já concluídas hoje entram no ciclo.")
        }
    }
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
    BotaoTexto(onClick = { expandido = !expandido }, modifier = Modifier.fillMaxWidth()) {
        Text(if (expandido) "Ocultar ciclos anteriores" else "Ver ciclos anteriores")
    }
    if (!expandido) return
    Titulo("Ciclos anteriores", estilo = MaterialTheme.typography.titleLarge)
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
                Cartao {
                    Secao(textoPeriodo(m, zona))
                    Text(situacao + origem, style = MaterialTheme.typography.labelLarge)
                    SelectionContainer {
                        Text(
                            resumoCiclo(m, agora, zona),
                            style = MaterialTheme.typography.bodyMedium,
                        )
                    }
                    BotaoExportarRelatorio(
                        onClick = {
                            relatorioCicloChave = chaveCiclo(m)
                            relatorioCicloGeradoEm = System.currentTimeMillis()
                        },
                    )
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

@Composable private fun GraficoCiclo(
    m: MetricasCiclo,
    zona: ZoneId,
    agora: Long,
    meta: Int,
) {
    val tintas = LocalTintas.current
    val emCurso = m.semanas.firstOrNull { agora in it.inicioMs until it.fimMs }
    val altura = maxOf(meta, m.semanas.maxOfOrNull { it.sessoesNaFaixa } ?: 0).coerceAtMost(5)
    Column(Modifier.fillMaxWidth().padding(MARGEM_TELA), Arrangement.spacedBy(10.dp)) {
        Text(
            if (emCurso == null) "Ciclo de 4 semanas · ${textoPeriodo(m, zona)}" else "Semana ${emCurso.numero} de 4",
            style = Escala.titulo3,
        )
        Apoio("Período de ${textoPeriodo(m, zona)}")
        Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(8.dp), Alignment.Bottom) {
            m.semanas.forEach { semana ->
                Column(
                    Modifier.weight(1f).semantics(mergeDescendants = true) {
                        contentDescription = "Semana ${semana.numero}: ${semana.sessoesNaFaixa} de $meta sessões na faixa de 10 a 20 minutos"
                    },
                    Arrangement.spacedBy(4.dp, Alignment.Bottom),
                ) {
                    Column(Modifier.height((altura * 25).dp), Arrangement.spacedBy(4.dp, Alignment.Bottom)) {
                        for (bloco in minOf(altura, maxOf(meta, semana.sessoesNaFaixa)) downTo 1) {
                            Box(
                                Modifier.fillMaxWidth().height(21.dp).then(
                                    if (bloco <= semana.sessoesNaFaixa) {
                                        Modifier.background(tintas.azul)
                                    } else {
                                        Modifier.border(1.dp, tintas.fio)
                                    },
                                ),
                            )
                        }
                    }
                    Apoio(if (semana == emCurso) "Esta" else diaEMes(semana.inicioMs, zona))
                    Text("${semana.sessoesNaFaixa}/$meta", style = Escala.numero)
                }
            }
        }
        Apoio("Cada bloco é uma sessão de 10 a 20 minutos. Meta de $meta por semana.")
    }
}

@Composable private fun PainelCiclo(
    m: MetricasCiclo,
    zona: ZoneId,
    agora: Long,
    notas: Map<Criterio, Double>,
    onExportar: () -> Unit,
) {
    val chave = chaveCiclo(m)
    val tintas = LocalTintas.current
    var resumo by rememberSaveable(chave) { mutableStateOf<String?>(null) }
    var detalhes by rememberSaveable(chave) { mutableStateOf(false) }
    Column(Modifier.background(tintas.papel).padding(horizontal = MARGEM_TELA, vertical = 12.dp)) {
        resultadoDasMetas(m, agora).forEachIndexed { i, meta ->
            LinhaDado(meta.nome, meta.status.rotulo, fio = i != 0)
            Apoio(meta.detalhe, Modifier.padding(bottom = 10.dp))
        }
        if (notas.isNotEmpty()) {
            Fio()
            Titulo("Nota média por critério", Modifier.padding(vertical = 10.dp), estilo = Escala.titulo3)
            notas.toSortedMap().forEach { (criterio, media) ->
                val fracao = (media / criterio.maximo).toFloat().coerceIn(0f, 1f)
                LinhaDado(criterio.rotulo, "${java.text.NumberFormat.getNumberInstance().apply { maximumFractionDigits = 1 }.format(media)}/${criterio.maximo}", fio = false)
                BarraNota(fracao)
            }
        }
        BotaoTexto(onExportar) { Text("Exportar relatório") }
        BotaoTexto({ detalhes = !detalhes }) { Text(if (detalhes) "Ocultar detalhes do ciclo" else "Detalhes do ciclo") }
        if (detalhes) {
            val recorrentes = m.recorrencia.recorrentesSemana4
            if (recorrentes.isNotEmpty()) {
                Secao("Pontos recorrentes na semana 4")
                recorrentes.forEach { Text("• ${it.texto}") }
            }
            Secao("Semana a semana")
            m.semanas.forEach { Text(textoSemana(it, agora), Modifier.padding(vertical = 6.dp)) }
            Text("Casos novos: ${m.casosNovos} · repetições: ${m.repeticoes} · análises sem mapa: ${m.casosSemMapa}")
        }
        BotaoContorno({ resumo = resumoCiclo(m, System.currentTimeMillis(), zona) }, Modifier.fillMaxWidth()) {
            Text("Gerar resumo do ciclo")
        }
        resumo?.let { SelectionContainer { Text(it, style = MaterialTheme.typography.bodyMedium) } }
    }
}
