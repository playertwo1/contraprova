package contraprova.analise

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import contraprova.caso.Caso
import contraprova.progresso.MapaPontosCegos
import contraprova.relatorio.FolhaExportarRelatorio
import contraprova.relatorio.RelatorioCoaching
import contraprova.relatorio.montarRelatorioAnalise
import contraprova.ui.BlocoLacunaResultado
import contraprova.ui.BotaoExportarRelatorio
import contraprova.ui.CabecalhoCriterioResultado
import contraprova.ui.CartaoAncoradoResultado
import contraprova.ui.CartaoItemCitadoResultado
import contraprova.ui.EstadoCarregamento
import contraprova.ui.PainelErroIa
import contraprova.ui.PontuacaoTotalResultado
import contraprova.ui.VinculoCriterioResultado
import contraprova.ui.formatarAjusteNota
import contraprova.ui.rememberEstadoAncorasResultado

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
    modelo: AnaliseViewModel,
) {
    val estadoAncoras = rememberEstadoAncorasResultado(sessao.id)
    var exibirFolhaExportacao by rememberSaveable(sessao.id) { mutableStateOf(false) }
    var relatorioExportacao by remember(sessao.id) { mutableStateOf<RelatorioCoaching?>(null) }

    val estadoAnalise by modelo.estado.collectAsState()
    val avaliacao = estadoAnalise.sessao.avaliacao ?: sessao.avaliacao
    val carregando = estadoAnalise.carregandoAvaliacao
    val erro = estadoAnalise.erroAvaliacao

    fun avaliar() = modelo.avaliarAnalise(caso, avaliador)

    fun cancelarAvaliacao() = modelo.cancelarAvaliacao()

    LaunchedEffect(sessao.id, avaliacao, somenteLeitura) {
        if (!somenteLeitura && avaliacao == null && erro == null && !carregando) {
            avaliar()
        }
    }

    LaunchedEffect(exibirFolhaExportacao, sessao.id, avaliacao) {
        if (!exibirFolhaExportacao) {
            relatorioExportacao = null
            return@LaunchedEffect
        }
        val avaliacaoAtual = avaliacao ?: return@LaunchedEffect
        val sessaoAtual = sessao.copy(avaliacao = avaliacaoAtual)
        val mapa =
            runCatching { carregarMapaPontosCegos?.invoke(sessaoAtual) }
                .getOrNull()
        relatorioExportacao = montarRelatorioAnalise(caso, sessaoAtual, mapa)
    }

    fun voltarOuCancelar() {
        when (
            resolverVoltarAnalise(
                sessao.etapa,
                folhaAberta = false,
                iaAtiva = carregando,
            )
        ) {
            AcaoVoltarAnalise.CANCELAR_IA -> cancelarAvaliacao()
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
            if (avaliacao != null) {
                OutlinedButton(onClick = onMapaPontosCegos, modifier = Modifier.fillMaxWidth()) {
                    Text("Ver pontos cegos")
                }
            }
            if (carregando) {
                EstadoCarregamento(
                    mensagem = "Avaliando sua análise…",
                    modifier = Modifier.fillMaxWidth(),
                )
                TextButton(onClick = ::cancelarAvaliacao) { Text("Cancelar") }
            }
            if (avaliacao == null && somenteLeitura) {
                Text(
                    "Não há uma avaliação salva para esta sessão. Conclua a avaliação para exportar o relatório em PDF.",
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            if (!somenteLeitura && avaliacao == null && erro != null) {
                PainelErroIa(erro, onTentarDeNovo = ::avaliar, onSecundaria = onSecundaria)
            }
            avaliacao?.let { a ->
                PontuacaoTotalResultado(total = a.total)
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
                    val lacuna = lacunaDaNota(n)
                    val alvos =
                        citacoes
                            .filter {
                                it.criterio == n.criterio
                            }.map { it.alvo }
                            .distinctBy { it.id }
                    CartaoAncoradoResultado(
                        id = idCriterio,
                        estadoAncoras = estadoAncoras,
                    ) {
                        CabecalhoCriterioResultado(
                            rotulo = n.criterio.rotulo,
                            pontos = n.pontos,
                            maximo = n.criterio.maximo,
                        )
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
                        BlocoLacunaResultado(
                            incerto = lacuna.incerto,
                            porqueImporta = lacuna.porqueImporta,
                            perguntaAlternativa = lacuna.perguntaAlternativa,
                        )
                        alvos.forEach { alvo ->
                            TextButton(onClick = {
                                estadoAncoras.irPara(alvo.id)
                            }) { Text("Ver ${alvo.rotulo.lowercase()}") }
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
                        CartaoItemCitadoResultado(
                            id = alvo.id,
                            rotulo = alvo.rotulo,
                            texto = alvo.texto,
                            criteriosVinculados =
                                criteriosDoAlvo(citacoes, alvo.id).map { criterio ->
                                    VinculoCriterioResultado(
                                        idAncora = "criterio:${criterio.name}",
                                        rotuloCriterio = criterio.rotulo,
                                    )
                                },
                            estadoAncoras = estadoAncoras,
                        )
                    }
                }
                BlocoResultado("Observado", a.observado)
                BlocoResultado("Inferência", a.inferencia)
                BlocoResultado("Desconhecido", a.desconhecido)
                BlocoResultado("Outros desfechos possíveis", a.desfechosAlternativos)
                BotaoExportarRelatorio(onClick = { exibirFolhaExportacao = true })
                if (!somenteLeitura) {
                    Button(
                        enabled = !carregando,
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
    if (exibirFolhaExportacao) {
        relatorioExportacao?.let { relatorio ->
            FolhaExportarRelatorio(
                relatorio = relatorio,
                onDispensar = {
                    exibirFolhaExportacao = false
                    relatorioExportacao = null
                },
            )
        }
    }
}

/** Explica a redução automática da nota: original, teto e razão. Nulo quando o app não ajustou. */
internal fun textoAjusteNota(n: NotaCriterio): String? =
    formatarAjusteNota(
        notaFinal = n.pontos,
        notaOriginal = n.pontosOriginais,
        teto = n.teto,
        razaoAjuste = n.razaoAjuste,
        sufixoUnidade = " pontos",
    )

/** Aviso fixo junto da mudança de confiança (M11): a variação não é probabilidade de acerto. */
internal const val AVISO_CONFIANCA = "Indicador exploratório: mostra só como a sua confiança mudou depois da contraprova. Não é a probabilidade de a decisão estar certa e não mede a nota da IA."

/** Variação em pontos (depois menos antes); nula quando falta um dos dois registros. */
internal fun variacaoConfianca(
    antes: Int?,
    depois: Int?,
): Int? = if (antes == null || depois == null) null else depois - antes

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
    var valor by rememberSaveable(sessao.id) {
        mutableFloatStateOf(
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
                            contentDescription = "Confiança depois da contraprova: ${valor.toInt()} por cento"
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
            Text(
                titulo,
                style = MaterialTheme.typography.titleMedium,
                modifier = Modifier.semantics { heading() },
            )
            if (itens.isEmpty()) {
                Text("Sem itens registrados.", color = MaterialTheme.colorScheme.onSurfaceVariant)
            } else {
                itens.forEach { Text("• $it") }
            }
        }
    }
}
