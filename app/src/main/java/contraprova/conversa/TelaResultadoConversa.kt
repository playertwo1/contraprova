package contraprova.conversa

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewmodel.compose.viewModel
import contraprova.caso.Caso
import contraprova.ia.ErroIa
import contraprova.ia.TipoErroIa
import contraprova.relatorio.FolhaExportarRelatorio
import contraprova.relatorio.RelatorioCoaching
import contraprova.relatorio.montarRelatorioConversa
import contraprova.ui.BlocoLacunaResultado
import contraprova.ui.BotaoExportarRelatorio
import contraprova.ui.BotaoVoltarPadrao
import contraprova.ui.CabecalhoCriterioResultado
import contraprova.ui.CartaoAncoradoResultado
import contraprova.ui.CartaoItemCitadoResultado
import contraprova.ui.Espacamento
import contraprova.ui.IconesContraprova
import contraprova.ui.PainelErroIa
import contraprova.ui.PontuacaoTotalResultado
import contraprova.ui.VinculoCriterioResultado
import contraprova.ui.formatarAjusteNota
import contraprova.ui.rememberEstadoAncorasResultado
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch

@Composable
fun TelaResultadoConversa(
    caso: Caso,
    inicial: SessaoConversa,
    avaliador: AvaliadorConversa,
    arquivo: ArquivoConversas,
    onSessao: (SessaoConversa) -> Unit,
    onReplay: (SessaoConversa) -> Unit,
    onVoltar: () -> Unit,
    aposAvaliar: suspend (SessaoConversa) -> Unit = {},
    onSecundaria: (() -> Unit)? = null,
    onReplayEmMensagem: ((SessaoConversa, String) -> Unit)? = null,
) {
    val scope = rememberCoroutineScope()
    val fabrica =
        remember(caso, inicial.id, avaliador, arquivo) {
            object : ViewModelProvider.Factory {
                @Suppress("UNCHECKED_CAST")
                override fun <T : ViewModel> create(modelClass: Class<T>): T = ResultadoConversaViewModel(caso, inicial, avaliador, arquivo) as T
            }
        }
    val modelo =
        viewModel<ResultadoConversaViewModel>(
            key = "resultado-conversa-${inicial.id}",
            factory = fabrica,
        )
    EfeitoOperacaoSessao(
        chave = modelo,
        inicial = inicial,
        onSessao = onSessao,
        definirAoSessao = modelo::definirAoSessao,
        sincronizarEntrada = modelo::sincronizarEntrada,
        iniciarSeNecessario = modelo::avaliarInicialSeNecessario,
    )
    val estado by modelo.estado.collectAsState()
    val s = estado.sessao
    val carregando = estado.carregando
    val erro = estado.erro
    val cancelada = estado.cancelada
    var erroAgenda by remember(inicial.id) { mutableStateOf<ErroIa?>(null) }
    var original by remember(inicial.id) { mutableStateOf<SessaoConversa?>(null) }
    var relatorioExportacao by remember(inicial.id) { mutableStateOf<RelatorioCoaching?>(null) }
    val estadoAncoras = rememberEstadoAncorasResultado(inicial.id)

    suspend fun agendar() {
        try {
            aposAvaliar(s)
            erroAgenda = null
        } catch (
            e: CancellationException,
        ) {
            throw e
        } catch (e: ErroIa) {
            erroAgenda = e
        } catch (_: Exception) {
            erroAgenda = ErroIa("Não foi possível agendar a revisão. Tente de novo.", TipoErroIa.OUTRO)
        }
    }

    fun voltarOuCancelar() {
        if (carregando) {
            modelo.cancelar()
        } else {
            onVoltar()
        }
    }
    BackHandler { voltarOuCancelar() }
    LaunchedEffect(s.id, s.avaliacao?.avaliadaEm) {
        if (s.avaliacao != null) {
            agendar()
        }
    }
    LaunchedEffect(s.tentativaDe) { original = s.tentativaDe?.let { arquivo.buscar(it) } }
    Column(
        Modifier
            .fillMaxSize()
            .safeDrawingPadding()
            .verticalScroll(
                rememberScrollState(),
            ).padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        BotaoVoltarPadrao(onClick = ::voltarOuCancelar)
        Text(
            "Resultado da conversa",
            style = MaterialTheme.typography.headlineMedium,
            modifier = Modifier.semantics { heading() },
        )
        if (carregando) {
            CircularProgressIndicator()
            Text("Avaliando a conversa…")
            TextButton(onClick = modelo::cancelar) { Text("Cancelar") }
        }
        erro?.let { PainelErroIa(it, onTentarDeNovo = modelo::avaliar, onSecundaria = onSecundaria) }
        erroAgenda?.let {
            PainelErroIa(it, onTentarDeNovo = { scope.launch { agendar() } }, onSecundaria = onSecundaria)
        }
        if (cancelada && !carregando && s.avaliacao == null && erro == null) {
            Text("A avaliação foi cancelada.")
            Text(
                "Conclua a avaliação da conversa para liberar a exportação do relatório em PDF.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Button(onClick = { modelo.avaliar() }, modifier = Modifier.fillMaxWidth()) { Text("Avaliar de novo") }
        }
        s.avaliacao?.let { a ->
            val vinculos = vinculosConversa(a)
            val resumoEntrega = remember(s) { s.resumoEntregaEfetivo() }
            val abrirReplayEm: (String) -> Unit = { mensagemId ->
                if (onReplayEmMensagem != null) onReplayEmMensagem(s, mensagemId) else onReplay(s)
            }
            PontuacaoTotalResultado(total = a.total)
            textoTentativaAssistida(s.dicasUsadas)?.let { rotulo ->
                Surface(shape = CircleShape, color = MaterialTheme.colorScheme.primaryContainer) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(
                            imageVector = IconesContraprova.Dica,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onPrimaryContainer,
                            modifier = Modifier.size(16.dp),
                        )
                        Text(
                            text = rotulo,
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.onPrimaryContainer,
                        )
                    }
                }
            }
            Text(a.resumo)
            val falasBase = falasDoResumo(a, s.mensagens)
            if (falasBase.isEmpty()) {
                Text(
                    "Este resumo não cita falas da conversa.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            } else {
                Text("Baseado em", style = MaterialTheme.typography.labelLarge)
                falasBase.forEach { fala ->
                    Text(
                        "${if (fala.autor == Autor.GERENTE) "Você" else "Cliente"}: “${fala.texto}”",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            CartaoEntregaFala(
                resumo = resumoEntrega,
                onVerNoReplay = abrirReplayEm,
            )
            Text(
                "Desfecho",
                style = MaterialTheme.typography.titleLarge,
                modifier = Modifier.semantics { heading() },
            )
            Text(s.encerramento ?: "Encerrada por você")
            val pontosFortes = comentariosDoGerente(a, s.mensagens, TipoComentario.PONTO_FORTE)
            if (pontosFortes.isNotEmpty()) {
                Text(
                    "Ponto forte",
                    style = MaterialTheme.typography.titleLarge,
                    modifier = Modifier.semantics { heading() },
                )
                pontosFortes.forEach { (fala, comentario) ->
                    CartaoComentarioGerente(fala, comentario, comReescrita = false)
                }
            }
            val melhorias = comentariosDoGerente(a, s.mensagens, TipoComentario.PONTO_FRACO)
            if (melhorias.isNotEmpty()) {
                Text(
                    "O que melhorar",
                    style = MaterialTheme.typography.titleLarge,
                    modifier = Modifier.semantics { heading() },
                )
                melhorias.forEach { (fala, comentario) ->
                    CartaoComentarioGerente(fala, comentario, comReescrita = true)
                }
            }
            if (s.tentativaDe != null) {
                val comparacaoEntrega =
                    remember(original, resumoEntrega) {
                        compararEntrega(
                            original = original?.resumoEntregaEfetivo(),
                            tentativa = resumoEntrega,
                        )
                    }
                ComparacaoCard(
                    comparacao =
                        compararNotas(
                            original?.avaliacao,
                            a,
                            avaliador.criterios.map {
                                it.id
                            },
                        ),
                    criterios = avaliador.criterios,
                    comparacaoEntrega = comparacaoEntrega,
                )
            }
            Text(
                "Critérios",
                style = MaterialTheme.typography.titleLarge,
                modifier = Modifier.semantics { heading() },
            )
            a.criterios.forEach { n ->
                val c = avaliador.criterios.firstOrNull { it.id == n.criterioId }
                val idCriterio = "criterio:${n.criterioId}"
                val lacuna = lacunaDoCriterio(n, avaliador.criterios)
                CartaoAncoradoResultado(
                    id = idCriterio,
                    estadoAncoras = estadoAncoras,
                ) {
                    CabecalhoCriterioResultado(
                        rotulo = c?.nome ?: n.criterioId,
                        pontos = n.nota,
                        maximo = c?.maximo ?: 0,
                    )
                    Text(n.justificativa)
                    textoAjusteConversa(n)?.let {
                        Text(it, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    BlocoLacunaResultado(
                        incerto = lacuna.incerto,
                        porqueImporta = lacuna.porqueImporta,
                        perguntaAlternativa = lacuna.perguntaAlternativa,
                    )
                    mensagensDoCriterio(vinculos, n.criterioId).forEach { id ->
                        val mensagem = s.mensagens.firstOrNull { it.id == id }
                        Text(
                            "“${mensagem?.texto ?: id}”",
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        if (mensagem != null) {
                            TextButton(onClick = { estadoAncoras.irPara("mensagem:$id") }) { Text("Ver a fala citada") }
                        }
                    }
                }
            }
            val citadas =
                vinculos.map { it.mensagemId }.distinct().mapNotNull { id ->
                    s.mensagens.firstOrNull {
                        it.id == id
                    }
                }
            if (citadas.isNotEmpty()) {
                Text(
                    "Falas citadas",
                    style = MaterialTheme.typography.titleLarge,
                    modifier = Modifier.semantics { heading() },
                )
                citadas.forEach { m ->
                    CartaoItemCitadoResultado(
                        id = "mensagem:${m.id}",
                        rotulo = if (m.autor == Autor.GERENTE) "Gerente" else "Cliente",
                        texto = m.texto,
                        criteriosVinculados =
                            criteriosDaMensagem(vinculos, m.id).map { criterioId ->
                                val nome =
                                    avaliador.criterios.firstOrNull { it.id == criterioId }?.nome
                                        ?: criterioId
                                VinculoCriterioResultado(
                                    idAncora = "criterio:$criterioId",
                                    rotuloCriterio = nome,
                                )
                            },
                        estadoAncoras = estadoAncoras,
                    )
                }
            }
            BotaoExportarRelatorio(
                onClick = { relatorioExportacao = montarRelatorioConversa(caso, s, avaliador.criterios) },
            )
            Button(onClick = { onReplay(s) }, modifier = Modifier.fillMaxWidth()) { Text("Ver replay comentado") }
        }
    }
    relatorioExportacao?.let { relatorio ->
        FolhaExportarRelatorio(
            relatorio = relatorio,
            onDispensar = { relatorioExportacao = null },
        )
    }
}

/** Falas que sustentam o resumo, na ordem da conversa. Ids que não existem na sessão ficam de fora. */
private fun falasDoResumo(
    avaliacao: AvaliacaoConversa,
    mensagens: List<Mensagem>,
): List<Mensagem> {
    val citadas = avaliacao.resumoMensagens.toSet()
    return mensagens.filter { it.id in citadas }
}

/** Comentários de um tipo que citam fala do gerente, com a fala citada. Falas do cliente ficam de fora. */
private fun comentariosDoGerente(
    avaliacao: AvaliacaoConversa,
    mensagens: List<Mensagem>,
    tipo: TipoComentario,
): List<Pair<Mensagem, ComentarioReplay>> {
    val gerente = mensagens.filter { it.autor == Autor.GERENTE }.associateBy { it.id }
    return avaliacao.comentarios
        .filter { it.tipo == tipo }
        .mapNotNull { c -> gerente[c.mensagemId]?.let { it to c } }
}

@Composable
private fun CartaoComentarioGerente(
    fala: Mensagem,
    comentario: ComentarioReplay,
    comReescrita: Boolean,
) {
    Card(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(
                "“${fala.texto}”",
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Text(comentario.texto)
            val reescrita = comentario.reescrita?.takeIf { comReescrita && it.isNotBlank() }
            if (reescrita != null) {
                Text("Reescrita", style = MaterialTheme.typography.labelLarge)
                Text(reescrita)
            }
        }
    }
}

@Composable
private fun ComparacaoCard(
    comparacao: ComparacaoNotas,
    criterios: List<CriterioConversa>,
    comparacaoEntrega: ComparacaoEntrega? = null,
) {
    Card(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(
                "Comparação com a tentativa original",
                style = MaterialTheme.typography.titleMedium,
                modifier = Modifier.semantics { heading() },
            )
            Text(
                "Original: ${notaOuSem(
                    comparacao.originalTotal,
                )} · esta tentativa: ${notaOuSem(comparacao.tentativaTotal)}",
            )
            comparacao.criterios.forEach { linha ->
                val nome = criterios.firstOrNull { it.id == linha.criterioId }?.nome ?: linha.criterioId
                Text("$nome · original ${linha.original ?: "—"} · esta ${linha.tentativa ?: "—"}")
            }
            comparacaoEntrega?.let { delta ->
                HorizontalDivider(
                    modifier = Modifier.padding(vertical = Espacamento.xs),
                    color = MaterialTheme.colorScheme.outlineVariant,
                )
                Text(
                    "Entrega da fala",
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                val diffFala = delta.percentualGerenteTentativa - delta.percentualGerenteOriginal
                Text(
                    "Fala você: ${delta.percentualGerenteOriginal}% → ${delta.percentualGerenteTentativa}% (${formatarDeltaComSinal(diffFala, " p.p.")})",
                    style = MaterialTheme.typography.bodySmall,
                )
                val diffVicios = delta.totalViciosTentativa - delta.totalViciosOriginal
                Text(
                    "Vícios: ${delta.totalViciosOriginal} → ${delta.totalViciosTentativa} (${formatarDeltaComSinal(diffVicios)})",
                    style = MaterialTheme.typography.bodySmall,
                )
                if (delta.ritmoOriginalPpm != null && delta.ritmoTentativaPpm != null) {
                    val diffRitmo = delta.ritmoTentativaPpm - delta.ritmoOriginalPpm
                    Text(
                        "Ritmo médio: ${delta.ritmoOriginalPpm} → ${delta.ritmoTentativaPpm} ppm (${formatarDeltaComSinal(diffRitmo, " ppm")})",
                        style = MaterialTheme.typography.bodySmall,
                    )
                }
                if (delta.maiorTurnoPalavrasOriginal != null && delta.maiorTurnoPalavrasTentativa != null) {
                    val diffMaior = delta.maiorTurnoPalavrasTentativa - delta.maiorTurnoPalavrasOriginal
                    Text(
                        "Maior turno: ${delta.maiorTurnoPalavrasOriginal} → ${delta.maiorTurnoPalavrasTentativa} palavras (${formatarDeltaComSinal(diffMaior)})",
                        style = MaterialTheme.typography.bodySmall,
                    )
                }
            }
        }
    }
}

private fun notaOuSem(total: Int?): String = total?.let { "$it/100" } ?: "sem nota"

/** Explica a redução automática da nota: original, teto e razão. Nulo quando o app não ajustou. */
internal fun textoAjusteConversa(n: NotaCriterioConversa): String? =
    formatarAjusteNota(
        notaFinal = n.nota,
        notaOriginal = n.notaOriginal,
        teto = n.teto,
        razaoAjuste = n.razaoAjuste,
    )
