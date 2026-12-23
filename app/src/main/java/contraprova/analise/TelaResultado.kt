package contraprova.analise

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import contraprova.caso.Caso
import contraprova.conversa.LacunaFeedback
import contraprova.conversa.derivarLacuna
import contraprova.ia.ErroIa
import contraprova.ia.TipoErroIa
import contraprova.normalizarEspacos
import contraprova.progresso.MapaPontosCegos
import contraprova.relatorio.FolhaExportarRelatorio
import contraprova.relatorio.RelatorioCoaching
import contraprova.relatorio.montarRelatorioAnalise
import contraprova.ui.IconesContraprova
import contraprova.ui.PainelErroIa
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

/** Trecho do autor que uma nota pode citar: pergunta, hipótese, contradição, decisão ou resposta. */
internal data class AlvoAnalise(
    val id: String,
    val rotulo: String,
    val texto: String,
)

internal data class ParCriterioAlvo(
    val criterio: Criterio,
    val alvo: AlvoAnalise,
)

internal fun alvosCitaveis(sessao: SessaoAnalise): List<AlvoAnalise> =
    buildList {
        sessao.perguntas.forEach { add(AlvoAnalise("pergunta:${it.id}", "Pergunta", it.texto)) }
        sessao.notas.forEach { nota ->
            val rotulo = if (nota.tipo == TipoNota.HIPOTESE) "Hipótese" else "Contradição"
            add(AlvoAnalise("nota:${nota.id}", rotulo, nota.texto))
        }
        if (sessao.decisao.justificativa.isNotBlank()) {
            add(
                AlvoAnalise("decisao:justificativa", "Decisão", sessao.decisao.justificativa),
            )
        }
        sessao.decisao.condicoes.forEachIndexed { indice, condicao ->
            add(AlvoAnalise("decisao:condicao:$indice", "Condição", condicao))
        }
        sessao.resposta?.let { resposta ->
            if (resposta.argumento.isNotBlank()) {
                add(
                    AlvoAnalise("resposta:argumento", "Resposta à contraprova", resposta.argumento),
                )
            }
            resposta.novaDecisao?.let { decisao ->
                if (decisao.justificativa.isNotBlank()) {
                    add(
                        AlvoAnalise("revisao:justificativa", "Decisão revista", decisao.justificativa),
                    )
                }
                decisao.condicoes.forEachIndexed { indice, condicao ->
                    add(AlvoAnalise("revisao:condicao:$indice", "Condição revista", condicao))
                }
            }
        }
    }

/** Liga cada critério à pergunta, hipótese, mensagem de decisão ou resposta cujo texto contém a evidência. */
internal fun citacoesDaAnalise(sessao: SessaoAnalise): List<ParCriterioAlvo> {
    val avaliacao = sessao.avaliacao ?: return emptyList()
    val alvos = alvosCitaveis(sessao)
    return avaliacao.criterios.flatMap { nota ->
        val encontrados = alvos.filter { contemCitacao(it.texto, nota.evidencia) }
        val usados =
            encontrados.ifEmpty {
                listOf(AlvoAnalise("citacao:${nota.criterio.name}", "Citação", nota.evidencia))
            }
        usados.map { ParCriterioAlvo(nota.criterio, it) }
    }
}

internal fun alvosDoCriterio(
    citacoes: List<ParCriterioAlvo>,
    criterio: Criterio,
): List<String> = citacoes.filter { it.criterio == criterio }.map { it.alvo.id }.distinct()

internal fun criteriosDoAlvo(
    citacoes: List<ParCriterioAlvo>,
    alvoId: String,
): List<Criterio> = citacoes.filter { it.alvo.id == alvoId }.map { it.criterio }.distinct()

internal fun lacunaDaNota(nota: NotaCriterio): LacunaFeedback = derivarLacuna(nota.comentario, nota.criterio.rotulo)

internal fun contemCitacao(
    texto: String,
    evidencia: String,
): Boolean {
    val trecho = normalizarEspacos(evidencia)
    return trecho.length >= 8 && normalizarEspacos(texto).contains(trecho)
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun TelaResultado(
    caso: Caso,
    sessao: SessaoAnalise,
    avaliador: Avaliador,
    onSessao: (SessaoAnalise) -> Unit,
    onConcluir: () -> Unit,
    onDossie: () -> Unit,
    somenteLeitura: Boolean = false,
    onMapaPontosCegos: () -> Unit = {},
    onSecundaria: (() -> Unit)? = null,
    carregarMapaPontosCegos: (suspend (SessaoAnalise) -> MapaPontosCegos?)? = null,
) {
    val scope = rememberCoroutineScope()
    var foco by remember(sessao.id) { mutableStateOf<String?>(null) }
    var relatorioExportacao by remember(sessao.id) { mutableStateOf<RelatorioCoaching?>(null) }
    val ancoras = remember(sessao.id) { mutableMapOf<String, BringIntoViewRequester>() }

    fun irPara(id: String) {
        foco = id
        ancoras[id]?.let { alvo -> scope.launch { alvo.bringIntoView() } }
    }
    var avaliacao by remember(sessao.id) { mutableStateOf(sessao.avaliacao) }
    var carregando by remember(sessao.id) { mutableStateOf(false) }
    var erro by remember(sessao.id) { mutableStateOf<ErroIa?>(null) }
    var pedido by remember(sessao.id) { mutableStateOf<Job?>(null) }
    var geracao by remember(sessao.id) { mutableIntStateOf(0) }

    fun avaliar() {
        val minha = ++geracao
        pedido?.cancel()
        carregando = true
        erro = null
        pedido =
            scope.launch {
                try {
                    val resultado = avaliador.avaliar(caso, sessao)
                    if (minha != geracao) return@launch
                    avaliacao = resultado
                    onSessao(
                        sessao.copy(avaliacao = resultado, atualizadaEm = System.currentTimeMillis()),
                    )
                } catch (e: CancellationException) {
                    if (minha == geracao &&
                        avaliacao == null
                    ) {
                        erro =
                            ErroIa("A avaliação foi cancelada. Tente de novo.", TipoErroIa.OUTRO)
                    }
                    throw e
                } catch (e: ErroIa) {
                    if (minha == geracao) {
                        erro = e
                        avaliacao = null
                    }
                } catch (_: Exception) {
                    if (minha == geracao) {
                        erro =
                            ErroIa(
                                "A avaliação não pôde ser concluída. Tente novamente.",
                                TipoErroIa.OUTRO,
                            )
                        avaliacao = null
                    }
                } finally {
                    if (minha == geracao) {
                        carregando = false
                        pedido = null
                    }
                }
            }
    }
    LaunchedEffect(sessao.id, avaliacao, somenteLeitura) {
        if (!somenteLeitura &&
            avaliacao == null &&
            erro == null &&
            !carregando
        ) {
            avaliar()
        }
    }

    fun voltarOuCancelar() {
        when (
            resolverVoltarAnalise(
                sessao.etapa,
                folhaAberta = false,
                iaAtiva =
                    pedido?.isActive == true,
            )
        ) {
            AcaoVoltarAnalise.CANCELAR_IA -> pedido?.cancel()
            else -> onDossie()
        }
    }
    BackHandler { voltarOuCancelar() }

    Column(Modifier.fillMaxSize().safeDrawingPadding()) {
        CabecalhoEtapaAnalise(
            etapa = Etapa.RESULTADO,
            onVoltar = ::voltarOuCancelar,
            rotuloVoltar = "← Voltar ao dossiê",
        )
        Column(
            Modifier
                .weight(1f)
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Text(
                "Resultado da análise",
                style = MaterialTheme.typography.headlineMedium,
                modifier =
                    Modifier.semantics {
                        heading()
                    },
            )
            BlocoConfianca(sessao, editavel = !somenteLeitura && !carregando, onSessao = onSessao)
            if (avaliacao !=
                null
            ) {
                OutlinedButton(onClick = onMapaPontosCegos, modifier = Modifier.fillMaxWidth()) {
                    Text("Ver pontos cegos")
                }
            }
            if (carregando) {
                CircularProgressIndicator()
                Text("Avaliando sua análise…")
                TextButton(onClick = { pedido?.cancel() }) { Text("Cancelar") }
            }
            if (avaliacao == null && somenteLeitura) {
                Text(
                    "Não há uma avaliação salva para esta sessão. Conclua a avaliação para exportar o relatório em PDF.",
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            if (!somenteLeitura && avaliacao == null && erro != null) {
                erro?.let {
                    PainelErroIa(it, onTentarDeNovo = ::avaliar, onSecundaria = onSecundaria)
                }
            }
            avaliacao?.let { a ->
                Text(
                    "${a.total}/100",
                    style = MaterialTheme.typography.displaySmall,
                    color = MaterialTheme.colorScheme.primary,
                    modifier =
                        Modifier.semantics {
                            contentDescription =
                                "Pontuação total: ${a.total} de 100"
                        },
                )
                Text(
                    "Avaliação com evidências da sua análise",
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Text(
                    "Critérios",
                    style = MaterialTheme.typography.titleLarge,
                    modifier =
                        Modifier.semantics {
                            heading()
                        },
                )
                val citacoes = citacoesDaAnalise(sessao.copy(avaliacao = a))
                a.criterios.forEach { n ->
                    val idCriterio = "criterio:${n.criterio.name}"
                    val ancora = remember(idCriterio) { BringIntoViewRequester() }
                    DisposableEffect(idCriterio) {
                        ancoras[idCriterio] = ancora
                        onDispose { ancoras.remove(idCriterio) }
                    }
                    val lacuna = lacunaDaNota(n)
                    val alvos =
                        citacoes
                            .filter {
                                it.criterio == n.criterio
                            }.map { it.alvo }
                            .distinctBy { it.id }
                    Card(
                        Modifier
                            .fillMaxWidth()
                            .bringIntoViewRequester(ancora),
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
                                horizontalArrangement = Arrangement.SpaceBetween,
                            ) {
                                Text(
                                    n.criterio.rotulo,
                                    style = MaterialTheme.typography.titleMedium,
                                )
                                Text(
                                    "${n.pontos}/${n.criterio.maximo}",
                                    style = MaterialTheme.typography.titleMedium,
                                    color = MaterialTheme.colorScheme.primary,
                                    modifier =
                                        Modifier.semantics {
                                            contentDescription =
                                                "${n.criterio.rotulo}: ${n.pontos} de ${n.criterio.maximo} pontos"
                                        },
                                )
                            }
                            Text(
                                "“${n.evidencia}”",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            Text(n.comentario)
                            textoAjusteNota(n)?.let {
                                Text(
                                    it,
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                            Text("O que ficou incerto", style = MaterialTheme.typography.labelLarge)
                            Text(lacuna.incerto)
                            Text("Por que importa", style = MaterialTheme.typography.labelLarge)
                            Text(lacuna.porqueImporta)
                            Text(
                                "Pergunta alternativa",
                                style = MaterialTheme.typography.labelLarge,
                            )
                            Text(lacuna.perguntaAlternativa)
                            alvos.forEach { alvo ->
                                TextButton(onClick = {
                                    irPara(alvo.id)
                                }) { Text("Ver ${alvo.rotulo.lowercase()}") }
                            }
                        }
                    }
                }
                val citados = citacoes.map { it.alvo }.distinctBy { it.id }
                if (citados.isNotEmpty()) {
                    Text(
                        "O que a nota citou",
                        style = MaterialTheme.typography.titleLarge,
                        modifier =
                            Modifier.semantics {
                                heading()
                            },
                    )
                    citados.forEach { alvo ->
                        val ancora = remember(alvo.id) { BringIntoViewRequester() }
                        DisposableEffect(alvo.id) {
                            ancoras[alvo.id] = ancora
                            onDispose { ancoras.remove(alvo.id) }
                        }
                        Card(
                            Modifier.fillMaxWidth().bringIntoViewRequester(ancora),
                            colors =
                                CardDefaults.cardColors(
                                    containerColor =
                                        if (foco ==
                                            alvo.id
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
                                Text(alvo.rotulo, style = MaterialTheme.typography.labelLarge)
                                Text(alvo.texto)
                                criteriosDoAlvo(citacoes, alvo.id).forEach { criterio ->
                                    TextButton(onClick = {
                                        irPara("criterio:${criterio.name}")
                                    }) { Text("Ver critério ${criterio.rotulo}") }
                                }
                            }
                        }
                    }
                }
                BlocoResultado("Observado", a.observado)
                BlocoResultado("Inferência", a.inferencia)
                BlocoResultado("Desconhecido", a.desconhecido)
                BlocoResultado("Outros desfechos possíveis", a.desfechosAlternativos)
                OutlinedButton(
                    onClick = {
                        val sessaoAtual = sessao.copy(avaliacao = a)
                        scope.launch {
                            val mapa =
                                runCatching { carregarMapaPontosCegos?.invoke(sessaoAtual) }
                                    .getOrNull()
                            relatorioExportacao = montarRelatorioAnalise(caso, sessaoAtual, mapa)
                        }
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
                if (!somenteLeitura) {
                    Button(
                        enabled = avaliacao != null && !carregando,
                        onClick = onConcluir,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Text("Concluir")
                    }
                }
                OutlinedButton(onClick = onDossie, modifier = Modifier.fillMaxWidth()) {
                    Text("Ver dossiê")
                }
            }
        }
    }
    relatorioExportacao?.let { relatorio ->
        FolhaExportarRelatorio(
            relatorio = relatorio,
            onDispensar = { relatorioExportacao = null },
        )
    }
}

/** Explica a redução automática da nota: original, teto e razão. Nulo quando o app não ajustou. */
internal fun textoAjusteNota(n: NotaCriterio): String? {
    val razao = n.razaoAjuste ?: return null
    val original =
        n.pontosOriginais?.let { "de $it para ${n.pontos} pontos" } ?: "para ${n.pontos} pontos"
    val teto = n.teto?.let { " (teto $it)" }.orEmpty()
    return "Ajuste do app: nota reduzida $original$teto: $razao."
}

/** Aviso fixo junto da mudança de confiança (M11): a variação não é probabilidade de acerto. */
internal const val AVISO_CONFIANCA = "Indicador exploratório: mostra só como a sua confiança mudou depois da contraprova. Não é a probabilidade de a decisão estar certa e não mede a nota da IA."

/** Variação em pontos (depois menos antes); nula quando falta um dos dois registros. */
internal fun variacaoConfianca(
    antes: Int?,
    depois: Int?,
): Int? =
    if (antes == null ||
        depois == null
    ) {
        null
    } else {
        depois - antes
    }

internal fun textoMudancaConfianca(
    antes: Int?,
    depois: Int?,
): String {
    val antesTexto = antes?.let { "$it%" } ?: "não registrada"
    val depoisTexto = depois?.let { "$it%" } ?: "não registrada"
    val variacao =
        variacaoConfianca(antes, depois)
            ?: return "Confiança antes da contraprova: $antesTexto · depois: $depoisTexto."
    val mudanca =
        when {
            variacao > 0 -> "subiu $variacao ${if (variacao == 1) "ponto" else "pontos"}"
            variacao < 0 -> "caiu ${-variacao} ${if (variacao == -1) "ponto" else "pontos"}"
            else -> "não mudou"
        }
    return "Confiança antes da contraprova: $antesTexto · depois: $depoisTexto · $mudanca."
}

@Composable
private fun BlocoConfianca(
    sessao: SessaoAnalise,
    editavel: Boolean,
    onSessao: (SessaoAnalise) -> Unit,
) {
    var valor by remember(sessao.id) {
        mutableStateOf(
            (
                sessao.confiancaDepois
                    ?: sessao.confiancaAntes
                    ?: sessao.decisao.confianca
            ).toFloat(),
        )
    }
    Card(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(
                "Confiança antes e depois da contraprova",
                style = MaterialTheme.typography.titleMedium,
                modifier =
                    Modifier.semantics {
                        heading()
                    },
            )
            Text(textoMudancaConfianca(sessao.confiancaAntes, sessao.confiancaDepois))
            if (editavel && sessao.confiancaDepois == null) {
                Text(
                    "Depois da contraprova, quão confiante você está na sua decisão? ${valor.toInt()}%",
                )
                Slider(
                    valor,
                    { valor = it },
                    valueRange = 0f..100f,
                    modifier =
                        Modifier.semantics {
                            contentDescription =
                                "Confiança depois da contraprova: ${valor.toInt()} por cento"
                        },
                )
                Button(onClick = {
                    onSessao(sessao.copy(confiancaDepois = valor.toInt()))
                }, modifier = Modifier.fillMaxWidth()) { Text("Registrar confiança depois") }
            }
            Text(
                AVISO_CONFIANCA,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun BlocoResultado(
    titulo: String,
    itens: List<String>,
) {
    Card(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(titulo, style = MaterialTheme.typography.titleMedium)
            if (itens.isEmpty()) {
                Text("Sem itens registrados.", color = MaterialTheme.colorScheme.onSurfaceVariant)
            } else {
                itens.forEach { Text("• $it") }
            }
        }
    }
}
