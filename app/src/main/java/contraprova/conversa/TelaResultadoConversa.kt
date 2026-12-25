package contraprova.conversa

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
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
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.viewModel
import contraprova.caso.Caso
import contraprova.ia.ErroIa
import contraprova.ia.TipoErroIa
import contraprova.relatorio.FolhaExportarRelatorio
import contraprova.relatorio.RelatorioCoaching
import contraprova.relatorio.montarRelatorioConversa
import contraprova.ui.BotaoVoltarPadrao
import contraprova.ui.IconesContraprova
import contraprova.ui.PainelErroIa
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

internal data class EstadoResultadoConversa(
    val sessao: SessaoConversa,
    val carregando: Boolean = false,
    val erro: ErroIa? = null,
    val cancelada: Boolean = false,
)

internal fun sessaoEhMaisRecente(
    atual: SessaoConversa,
    candidata: SessaoConversa,
): Boolean {
    if (candidata.id != atual.id || candidata == atual) return false
    if (candidata.atualizadaEm != atual.atualizadaEm) {
        return candidata.atualizadaEm > atual.atualizadaEm
    }
    val perdeuAvaliacao = atual.avaliacao != null && candidata.avaliacao == null
    val perdeuPersona = atual.persona != null && candidata.persona == null
    if (perdeuAvaliacao || perdeuPersona) return false
    return candidata.mensagens.size > atual.mensagens.size ||
        candidata.fatosRevelados.size > atual.fatosRevelados.size ||
        candidata.dicasUsadas > atual.dicasUsadas ||
        (atual.encerramento == null && candidata.encerramento != null) ||
        (atual.persona == null && candidata.persona != null) ||
        (atual.avaliacao == null && candidata.avaliacao != null) ||
        candidata.mensagens != atual.mensagens ||
        candidata.humor != atual.humor
}

internal class ResultadoConversaViewModel(
    private val caso: Caso,
    inicial: SessaoConversa,
    private val avaliador: AvaliadorConversa,
    private val arquivo: ArquivoConversas,
) : ViewModel() {
    private val _estado = MutableStateFlow(EstadoResultadoConversa(inicial))
    val estado: StateFlow<EstadoResultadoConversa> = _estado.asStateFlow()
    private var job: Job? = null
    private var aoSessao: ((SessaoConversa) -> Unit)? = null
    private var sessaoPendenteEntrega: SessaoConversa? = null

    fun definirAoSessao(callback: ((SessaoConversa) -> Unit)?) {
        aoSessao = callback
        if (callback != null) {
            val pendente = sessaoPendenteEntrega
            if (pendente != null) {
                sessaoPendenteEntrega = null
                callback(pendente)
            }
        }
    }

    private fun notificarSessao(sessao: SessaoConversa) {
        val callback = aoSessao
        if (callback != null) {
            sessaoPendenteEntrega = null
            callback(sessao)
        } else {
            sessaoPendenteEntrega = sessao
        }
    }

    fun sincronizarEntrada(
        inicial: SessaoConversa,
        limparEstadoAnterior: Boolean,
    ) {
        val atual = _estado.value
        val maisRecente = sessaoEhMaisRecente(atual.sessao, inicial)
        val pendente = sessaoPendenteEntrega
        if (pendente != null && (inicial == pendente || sessaoEhMaisRecente(pendente, inicial))) {
            sessaoPendenteEntrega = null
        }
        val emAndamento = atual.carregando || job?.isActive == true
        val limpar = (limparEstadoAnterior || maisRecente) && !emAndamento
        if (!maisRecente && !limpar) return
        _estado.value =
            atual.copy(
                sessao = if (maisRecente) inicial else atual.sessao,
                erro = if (limpar) null else atual.erro,
                cancelada = if (limpar) false else atual.cancelada,
            )
    }

    fun avaliar() {
        if (_estado.value.carregando || job?.isActive == true) return
        _estado.value = _estado.value.copy(carregando = true, erro = null, cancelada = false)
        job =
            viewModelScope.launch {
                try {
                    val atualEmMemoria = _estado.value.sessao
                    val baseAvaliacao = arquivo.buscar(atualEmMemoria.id) ?: atualEmMemoria
                    if (baseAvaliacao != atualEmMemoria) {
                        _estado.value = _estado.value.copy(sessao = baseAvaliacao)
                    }
                    val a = avaliador.avaliar(caso, baseAvaliacao)
                    val maisRecente = arquivo.buscar(baseAvaliacao.id) ?: baseAvaliacao
                    val atualizado =
                        maisRecente.copy(
                            avaliacao = a,
                            atualizadaEm = maxOf(System.currentTimeMillis(), maisRecente.atualizadaEm),
                        )
                    arquivo.salvar(atualizado)
                    _estado.value = _estado.value.copy(sessao = atualizado)
                    notificarSessao(atualizado)
                } catch (e: CancellationException) {
                    _estado.value = _estado.value.copy(cancelada = true)
                    throw e
                } catch (e: ErroIa) {
                    _estado.value = _estado.value.copy(erro = e)
                } catch (_: Exception) {
                    _estado.value =
                        _estado.value.copy(
                            erro =
                                ErroIa("A avaliação não pôde ser concluída. Tente novamente.", TipoErroIa.OUTRO),
                        )
                } finally {
                    _estado.value = _estado.value.copy(carregando = false)
                    job = null
                }
            }
    }

    fun avaliarInicialSeNecessario() {
        val atual = _estado.value
        if (atual.sessao.avaliacao == null && atual.erro == null && !atual.cancelada && !atual.carregando) {
            avaliar()
        }
    }

    fun cancelar() {
        job?.cancel()
    }
}

@OptIn(ExperimentalFoundationApi::class)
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
    DisposableEffect(modelo, onSessao) {
        modelo.definirAoSessao(onSessao)
        onDispose { modelo.definirAoSessao(null) }
    }
    val estado by modelo.estado.collectAsState()
    val s = estado.sessao
    val carregando = estado.carregando
    val erro = estado.erro
    val cancelada = estado.cancelada
    var erroAgenda by remember(inicial.id) { mutableStateOf<ErroIa?>(null) }
    var original by remember(inicial.id) { mutableStateOf<SessaoConversa?>(null) }
    var foco by remember(inicial.id) { mutableStateOf<String?>(null) }
    var relatorioExportacao by remember(inicial.id) { mutableStateOf<RelatorioCoaching?>(null) }
    val ancoras = remember(inicial.id) { mutableMapOf<String, BringIntoViewRequester>() }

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
            erroAgenda =
                ErroIa("Não foi possível agendar a revisão. Tente de novo.", TipoErroIa.OUTRO)
        }
    }

    fun irPara(id: String) {
        foco = id
        ancoras[id]?.let { alvo -> scope.launch { alvo.bringIntoView() } }
    }

    fun voltarOuCancelar() {
        if (carregando) {
            modelo.cancelar()
        } else {
            onVoltar()
        }
    }
    var entradaRegistrada by rememberSaveable(inicial.id) { mutableStateOf(false) }
    BackHandler { voltarOuCancelar() }
    LaunchedEffect(modelo, inicial) {
        val novaEntrada = !entradaRegistrada
        entradaRegistrada = true
        modelo.sincronizarEntrada(inicial, limparEstadoAnterior = novaEntrada)
        modelo.avaliarInicialSeNecessario()
    }
    LaunchedEffect(s.id, s.avaliacao?.avaliadaEm) {
        if (s.avaliacao !=
            null
        ) {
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
            PainelErroIa(it, onTentarDeNovo = {
                scope.launch { agendar() }
            }, onSecundaria = onSecundaria)
        }
        if (cancelada &&
            !carregando &&
            s.avaliacao == null &&
            erro == null
        ) {
            Text("A avaliação foi cancelada.")
            Text(
                "Conclua a avaliação da conversa para liberar a exportação do relatório em PDF.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Button(onClick = {
                modelo.avaliar()
            }, modifier = Modifier.fillMaxWidth()) { Text("Avaliar de novo") }
        }
        s.avaliacao?.let { a ->
            val vinculos = vinculosConversa(a)
            Text(
                "${a.total}/100",
                style = MaterialTheme.typography.displaySmall,
                color = MaterialTheme.colorScheme.primary,
                modifier =
                    Modifier.semantics {
                        contentDescription = "Pontuação total: ${a.total} de 100"
                    },
            )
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
            if (s.tentativaDe !=
                null
            ) {
                ComparacaoCard(
                    compararNotas(
                        original?.avaliacao,
                        a,
                        avaliador.criterios.map {
                            it.id
                        },
                    ),
                    avaliador.criterios,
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
                val ancora = remember(idCriterio) { BringIntoViewRequester() }
                DisposableEffect(idCriterio) {
                    ancoras[idCriterio] = ancora
                    onDispose { ancoras.remove(idCriterio) }
                }
                val lacuna = lacunaDoCriterio(n, avaliador.criterios)
                Card(
                    Modifier.fillMaxWidth().bringIntoViewRequester(ancora),
                    colors =
                        CardDefaults.cardColors(
                            containerColor =
                                if (foco ==
                                    idCriterio
                                ) {
                                    MaterialTheme.colorScheme.primaryContainer
                                } else {
                                    MaterialTheme.colorScheme.surface
                                },
                        ),
                ) {
                    Column(
                        Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Row(
                            Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Text(
                                c?.nome ?: n.criterioId,
                                style = MaterialTheme.typography.titleMedium,
                                modifier = Modifier.weight(1f),
                            )
                            Text(
                                "${n.nota}/${c?.maximo ?: 0}",
                                color = MaterialTheme.colorScheme.primary,
                                modifier =
                                    Modifier.semantics {
                                        contentDescription =
                                            "${c?.nome ?: n.criterioId}: ${n.nota} de ${c?.maximo ?: 0} pontos"
                                    },
                            )
                        }
                        Text(n.justificativa)
                        textoAjusteConversa(n)?.let {
                            Text(it, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        Text("O que ficou incerto", style = MaterialTheme.typography.labelLarge)
                        Text(lacuna.incerto)
                        Text("Por que importa", style = MaterialTheme.typography.labelLarge)
                        Text(lacuna.porqueImporta)
                        Text("Pergunta alternativa", style = MaterialTheme.typography.labelLarge)
                        Text(lacuna.perguntaAlternativa)
                        mensagensDoCriterio(vinculos, n.criterioId).forEach { id ->
                            val mensagem = s.mensagens.firstOrNull { it.id == id }
                            Text(
                                "“${mensagem?.texto ?: id}”",
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            if (mensagem != null) {
                                TextButton(onClick = {
                                    irPara("mensagem:$id")
                                }) { Text("Ver a fala citada") }
                            }
                        }
                    }
                }
            }
            val citadas =
                vinculos.map { it.mensagemId }.distinct().mapNotNull { id ->
                    s.mensagens.firstOrNull {
                        it.id ==
                            id
                    }
                }
            if (citadas.isNotEmpty()) {
                Text(
                    "Falas citadas",
                    style = MaterialTheme.typography.titleLarge,
                    modifier = Modifier.semantics { heading() },
                )
                citadas.forEach { m ->
                    val idMensagem = "mensagem:${m.id}"
                    val ancora = remember(idMensagem) { BringIntoViewRequester() }
                    DisposableEffect(idMensagem) {
                        ancoras[idMensagem] = ancora
                        onDispose { ancoras.remove(idMensagem) }
                    }
                    Card(
                        Modifier.fillMaxWidth().bringIntoViewRequester(ancora),
                        colors =
                            CardDefaults.cardColors(
                                containerColor =
                                    if (foco ==
                                        idMensagem
                                    ) {
                                        MaterialTheme.colorScheme.primaryContainer
                                    } else {
                                        MaterialTheme.colorScheme.surface
                                    },
                            ),
                    ) {
                        Column(
                            Modifier.padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Text(
                                if (m.autor ==
                                    Autor.GERENTE
                                ) {
                                    "Gerente"
                                } else {
                                    "Cliente"
                                },
                                style = MaterialTheme.typography.labelLarge,
                            )
                            Text(m.texto)
                            criteriosDaMensagem(vinculos, m.id).forEach { criterioId ->
                                val nome =
                                    avaliador.criterios.firstOrNull { it.id == criterioId }?.nome
                                        ?: criterioId
                                TextButton(onClick = {
                                    irPara("criterio:$criterioId")
                                }) { Text("Ver critério $nome") }
                            }
                        }
                    }
                }
            }
            OutlinedButton(
                onClick = {
                    relatorioExportacao = montarRelatorioConversa(caso, s, avaliador.criterios)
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
            Button(onClick = {
                onReplay(s)
            }, modifier = Modifier.fillMaxWidth()) { Text("Ver replay comentado") }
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
                val nome =
                    criterios.firstOrNull { it.id == linha.criterioId }?.nome ?: linha.criterioId
                Text("$nome · original ${linha.original ?: "—"} · esta ${linha.tentativa ?: "—"}")
            }
        }
    }
}

private fun notaOuSem(total: Int?): String = total?.let { "$it/100" } ?: "sem nota"

/** Explica a redução automática da nota: original, teto e razão. Nulo quando o app não ajustou. */
internal fun textoAjusteConversa(n: NotaCriterioConversa): String? {
    val razao = n.razaoAjuste ?: return null
    val original = n.notaOriginal?.let { "de $it para ${n.nota}" } ?: "para ${n.nota}"
    val teto = n.teto?.let { " (teto $it)" }.orEmpty()
    return "Ajuste do app: nota reduzida $original$teto: $razao."
}
