package contraprova.conversa

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import contraprova.caso.Caso
import contraprova.ia.ErroIa
import contraprova.ia.TipoErroIa
import contraprova.relatorio.FolhaExportarRelatorio
import contraprova.relatorio.RelatorioCoaching
import contraprova.relatorio.montarRelatorioConversa
import contraprova.ui.Apoio
import contraprova.ui.BlocoLacunaResultado
import contraprova.ui.Botao
import contraprova.ui.BotaoExportarRelatorio
import contraprova.ui.BotaoTexto
import contraprova.ui.BotaoVoltarPadrao
import contraprova.ui.CabecalhoCriterioResultado
import contraprova.ui.Cartao
import contraprova.ui.CartaoAncoradoResultado
import contraprova.ui.CartaoItemCitadoResultado
import contraprova.ui.Espacamento
import contraprova.ui.EsperaCancelavel
import contraprova.ui.Etiqueta
import contraprova.ui.PainelErroIa
import contraprova.ui.PontuacaoTotalResultado
import contraprova.ui.Secao
import contraprova.ui.Titulo
import contraprova.ui.VinculoCriterioResultado
import contraprova.ui.formatarAjusteNota
import contraprova.ui.pagina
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
    val modelo = viewModel(key = "resultado-conversa-${inicial.id}") { ResultadoConversaViewModel(caso, inicial, avaliador, arquivo) }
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
    var erroAgenda by remember(inicial.id) { mutableStateOf<ErroIa?>(null) }
    var original by remember(inicial.id) { mutableStateOf<SessaoConversa?>(null) }
    var relatorioExportacao by remember(inicial.id) { mutableStateOf<RelatorioCoaching?>(null) }
    val estadoAncoras = rememberEstadoAncorasResultado(inicial.id)

    suspend fun agendar() {
        try {
            aposAvaliar(s)
            erroAgenda = null
        } catch (e: CancellationException) {
            throw e
        } catch (e: ErroIa) {
            erroAgenda = e
        } catch (_: Exception) {
            erroAgenda = ErroIa("Não foi possível agendar a revisão. Tente de novo.", TipoErroIa.OUTRO)
        }
    }

    fun voltarOuCancelar() = if (carregando) modelo.cancelar() else onVoltar()
    BackHandler(onBack = ::voltarOuCancelar)
    LaunchedEffect(s.id, s.avaliacao?.avaliadaEm) {
        if (s.avaliacao != null) agendar()
    }
    LaunchedEffect(s.tentativaDe) { original = s.tentativaDe?.let { arquivo.buscar(it) } }
    Column(
        Modifier.pagina(),
        verticalArrangement = Arrangement.spacedBy(Espacamento.lg),
    ) {
        BotaoVoltarPadrao(onClick = ::voltarOuCancelar)
        Titulo("Resultado da conversa")
        if (carregando) EsperaCancelavel("Avaliando a conversa…", modelo::cancelar)
        erro?.let { PainelErroIa(it, onTentarDeNovo = modelo::avaliar, onSecundaria = onSecundaria) }
        erroAgenda?.let {
            PainelErroIa(it, onTentarDeNovo = { scope.launch { agendar() } }, onSecundaria = onSecundaria)
        }
        if (estado.cancelada && !carregando && s.avaliacao == null && erro == null) {
            Text("A avaliação foi cancelada.")
            Apoio("Conclua a avaliação da conversa para liberar a exportação do relatório em PDF.")
            Botao(onClick = { modelo.avaliar() }, modifier = Modifier.fillMaxWidth()) { Text("Avaliar de novo") }
        }
        s.avaliacao?.let { a ->
            val vinculos = remember(a) { vinculosConversa(a) }
            val criterios = avaliador.criterios.associateBy { it.id }
            val mensagens = remember(s.mensagens) { s.mensagens.associateBy { it.id } }
            val resumoEntrega = remember(s) { s.resumoEntregaEfetivo() }
            val abrirReplayEm: (String) -> Unit = { mensagemId ->
                if (onReplayEmMensagem != null) onReplayEmMensagem(s, mensagemId) else onReplay(s)
            }
            PontuacaoTotalResultado(total = a.total)
            textoTentativaAssistida(s.dicasUsadas)?.let { rotulo ->
                Etiqueta(rotulo)
            }
            Text(a.resumo)
            val falasBase = falasDoResumo(a, s.mensagens)
            if (falasBase.isEmpty()) {
                Apoio("Este resumo não cita falas da conversa.")
            } else {
                Text("Baseado em", style = MaterialTheme.typography.labelLarge)
                falasBase.forEach { fala ->
                    Apoio("${if (fala.autor == Autor.GERENTE) "Você" else "Cliente"}: “${fala.texto}”")
                }
            }
            CartaoEntregaFala(resumoEntrega, abrirReplayEm)
            Titulo("Desfecho", estilo = MaterialTheme.typography.titleLarge)
            Text(s.encerramento ?: "Encerrada por você")
            ComentariosDoGerente("Ponto forte", comentariosDoGerente(a, s.mensagens, TipoComentario.PONTO_FORTE), comReescrita = false)
            ComentariosDoGerente("O que melhorar", comentariosDoGerente(a, s.mensagens, TipoComentario.PONTO_FRACO), comReescrita = true)
            if (s.tentativaDe != null) {
                ComparacaoCard(
                    comparacao = remember(original, a) { compararNotas(original?.avaliacao, a, avaliador.criterios.map { it.id }) },
                    criterios = avaliador.criterios,
                    entrega = remember(original, resumoEntrega) { compararEntrega(original?.resumoEntregaEfetivo(), resumoEntrega) },
                )
            }
            Titulo("Critérios", estilo = MaterialTheme.typography.titleLarge)
            a.criterios.forEach { n ->
                val c = criterios[n.criterioId]
                val lacuna = lacunaDoCriterio(n, avaliador.criterios)
                CartaoAncoradoResultado("criterio:${n.criterioId}", estadoAncoras) {
                    CabecalhoCriterioResultado(c?.nome ?: n.criterioId, n.nota, c?.maximo ?: 0)
                    Text(n.justificativa)
                    textoAjusteConversa(n)?.let { Apoio(it) }
                    BlocoLacunaResultado(lacuna.incerto, lacuna.porqueImporta, lacuna.perguntaAlternativa)
                    mensagensDoCriterio(vinculos, n.criterioId).forEach { id ->
                        val mensagem = mensagens[id]
                        Apoio("“${mensagem?.texto ?: id}”")
                        if (mensagem != null) {
                            BotaoTexto(onClick = { estadoAncoras.irPara("mensagem:$id") }) { Text("Ver a fala citada") }
                        }
                    }
                }
            }
            val citadas = vinculos.map { it.mensagemId }.distinct().mapNotNull(mensagens::get)
            if (citadas.isNotEmpty()) {
                Titulo("Falas citadas", estilo = MaterialTheme.typography.titleLarge)
                citadas.forEach { m ->
                    CartaoItemCitadoResultado(
                        id = "mensagem:${m.id}",
                        rotulo = if (m.autor == Autor.GERENTE) "Gerente" else "Cliente",
                        texto = m.texto,
                        criteriosVinculados =
                            criteriosDaMensagem(vinculos, m.id).map { criterioId ->
                                VinculoCriterioResultado("criterio:$criterioId", criterios[criterioId]?.nome ?: criterioId)
                            },
                        estadoAncoras = estadoAncoras,
                    )
                }
            }
            BotaoExportarRelatorio({ relatorioExportacao = montarRelatorioConversa(caso, s, avaliador.criterios) })
            Botao(onClick = { onReplay(s) }, modifier = Modifier.fillMaxWidth()) { Text("Ver replay comentado") }
        }
    }
    relatorioExportacao?.let { FolhaExportarRelatorio(it, onDispensar = { relatorioExportacao = null }) }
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
private fun ComentariosDoGerente(
    titulo: String,
    comentarios: List<Pair<Mensagem, ComentarioReplay>>,
    comReescrita: Boolean,
) {
    if (comentarios.isEmpty()) return
    Titulo(titulo, estilo = MaterialTheme.typography.titleLarge)
    comentarios.forEach { (fala, comentario) ->
        Cartao {
            Apoio("“${fala.texto}”")
            Text(comentario.texto)
            comentario.reescrita?.takeIf { comReescrita && it.isNotBlank() }?.let {
                Text("Reescrita", style = MaterialTheme.typography.labelLarge)
                Text(it)
            }
        }
    }
}

@Composable
private fun ComparacaoCard(
    comparacao: ComparacaoNotas,
    criterios: List<CriterioConversa>,
    entrega: ComparacaoEntrega?,
) = Cartao(espaco = 6.dp) {
    Secao("Comparação com a tentativa original")
    Text("Original: ${notaOuSem(comparacao.originalTotal)} · esta tentativa: ${notaOuSem(comparacao.tentativaTotal)}")
    comparacao.criterios.forEach { linha ->
        val nome = criterios.firstOrNull { it.id == linha.criterioId }?.nome ?: linha.criterioId
        Text("$nome · original ${linha.original ?: "—"} · esta ${linha.tentativa ?: "—"}")
    }
    if (entrega != null) {
        HorizontalDivider(Modifier.padding(vertical = Espacamento.xs))
        Apoio("Entrega da fala", estilo = MaterialTheme.typography.labelLarge)
        LinhaDelta("Fala você", entrega.percentualGerenteOriginal, entrega.percentualGerenteTentativa, "%", " p.p.")
        LinhaDelta("Vícios", entrega.totalViciosOriginal, entrega.totalViciosTentativa)
        LinhaDelta("Ritmo médio", entrega.ritmoOriginalPpm, entrega.ritmoTentativaPpm, sufixoFinal = " ppm", sufixoDelta = " ppm")
        LinhaDelta("Maior turno", entrega.maiorTurnoPalavrasOriginal, entrega.maiorTurnoPalavrasTentativa, sufixoFinal = " palavras")
    }
}

/** Uma medida nas duas tentativas; some quando falta uma delas. */
@Composable
private fun LinhaDelta(
    rotulo: String,
    original: Int?,
    tentativa: Int?,
    unidade: String = "",
    sufixoDelta: String = "",
    sufixoFinal: String = "",
) {
    if (original == null || tentativa == null) return
    Text(
        "$rotulo: $original$unidade → $tentativa$unidade$sufixoFinal (${formatarDeltaComSinal(tentativa - original, sufixoDelta)})",
        style = MaterialTheme.typography.bodySmall,
    )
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
