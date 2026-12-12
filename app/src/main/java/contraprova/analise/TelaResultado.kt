package contraprova.analise

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import contraprova.caso.Caso
import contraprova.ia.ErroIa
import contraprova.ia.TipoErroIa
import contraprova.ui.PainelErroIa
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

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
) {
    val scope = rememberCoroutineScope()
    var avaliacao by remember(sessao.id) { mutableStateOf(sessao.avaliacao) }
    var carregando by remember(sessao.id) { mutableStateOf(false) }
    var erro by remember(sessao.id) { mutableStateOf<ErroIa?>(null) }
    var pedido by remember(sessao.id) { mutableStateOf<Job?>(null) }
    fun avaliar() {
        pedido?.cancel(); carregando = true; erro = null
        pedido = scope.launch {
            try {
                val resultado = avaliador.avaliar(caso, sessao)
                avaliacao = resultado
                onSessao(sessao.copy(avaliacao = resultado, atualizadaEm = System.currentTimeMillis()))
            } catch (_: CancellationException) {
            } catch (e: ErroIa) {
                erro = e
                avaliacao = null
            } catch (_: Exception) {
                erro = ErroIa("A avaliação não pôde ser concluída. Tente novamente.", TipoErroIa.OUTRO)
                avaliacao = null
            } finally { carregando = false }
        }
    }
    LaunchedEffect(sessao.id, avaliacao, somenteLeitura) { if (!somenteLeitura && avaliacao == null && erro == null && !carregando) avaliar() }

    Column(Modifier.fillMaxSize().safeDrawingPadding().verticalScroll(rememberScrollState()).padding(20.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
        TextButton(onClick = onDossie) { Text("← Voltar ao dossiê") }
        Text("5/5 · Resultado", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
        LinearProgressIndicator(progress = { 1f }, modifier = Modifier.fillMaxWidth().semantics { contentDescription = "Progresso da análise: 100 por cento" })
        Text("Resultado da análise", style = MaterialTheme.typography.headlineMedium, modifier = Modifier.semantics { heading() })
        BlocoConfianca(sessao, editavel = !somenteLeitura && !carregando, onSessao = onSessao)
        if (avaliacao != null) OutlinedButton(onClick = onMapaPontosCegos, modifier = Modifier.fillMaxWidth()) { Text("Ver pontos cegos") }
        if (carregando) {
            CircularProgressIndicator()
            Text("Avaliando sua análise…")
            TextButton(onClick = { pedido?.cancel(); carregando = false }) { Text("Cancelar") }
        }
        if (avaliacao == null && somenteLeitura) {
            Text("Não há uma avaliação salva para esta sessão.", color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        if (!somenteLeitura && avaliacao == null && erro != null) {
            erro?.let { PainelErroIa(it, onTentarDeNovo = ::avaliar, onSecundaria = onSecundaria) }
        }
        avaliacao?.let { a ->
            Text("${a.total}/100", style = MaterialTheme.typography.displaySmall, color = MaterialTheme.colorScheme.primary, modifier = Modifier.semantics { contentDescription = "Pontuação total: ${a.total} de 100" })
            Text("Avaliação com evidências da sua análise", color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text("Critérios", style = MaterialTheme.typography.titleLarge, modifier = Modifier.semantics { heading() })
            a.criterios.forEach { n ->
                Card(Modifier.fillMaxWidth().semantics(mergeDescendants = true) { contentDescription = "${n.criterio.rotulo}: ${n.pontos} de ${n.criterio.maximo} pontos. Evidência: ${n.evidencia}. ${n.comentario}${textoAjusteNota(n)?.let { " $it" }.orEmpty()}" }) {
                    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text(n.criterio.rotulo, style = MaterialTheme.typography.titleMedium)
                            Text("${n.pontos}/${n.criterio.maximo}", style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.primary)
                        }
                        Text("“${n.evidencia}”", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Text(n.comentario)
                        textoAjusteNota(n)?.let { Text(it, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant) }
                    }
                }
            }
            BlocoResultado("Observado", a.observado)
            BlocoResultado("Inferência", a.inferencia)
            BlocoResultado("Desconhecido", a.desconhecido)
            BlocoResultado("Outros desfechos possíveis", a.desfechosAlternativos)
            if (!somenteLeitura) Button(enabled = avaliacao != null && !carregando, onClick = onConcluir, modifier = Modifier.fillMaxWidth()) { Text("Concluir") }
            OutlinedButton(onClick = onDossie, modifier = Modifier.fillMaxWidth()) { Text("Ver dossiê") }
        }
    }
}

/** Explica a redução automática da nota: original, teto e razão. Nulo quando o app não ajustou. */
internal fun textoAjusteNota(n: NotaCriterio): String? {
    val razao = n.razaoAjuste ?: return null
    val original = n.pontosOriginais?.let { "de $it para ${n.pontos} pontos" } ?: "para ${n.pontos} pontos"
    val teto = n.teto?.let { " (teto $it)" }.orEmpty()
    return "Ajuste do app: nota reduzida $original$teto: $razao."
}

/** Aviso fixo junto da mudança de confiança (M11): a variação não é probabilidade de acerto. */
internal const val AVISO_CONFIANCA = "Indicador exploratório: mostra só como a sua confiança mudou depois da contraprova. Não é a probabilidade de a decisão estar certa e não mede a nota da IA."

/** Variação em pontos (depois menos antes); nula quando falta um dos dois registros. */
internal fun variacaoConfianca(antes: Int?, depois: Int?): Int? = if (antes == null || depois == null) null else depois - antes

internal fun textoMudancaConfianca(antes: Int?, depois: Int?): String {
    val antesTexto = antes?.let { "$it%" } ?: "não registrada"
    val depoisTexto = depois?.let { "$it%" } ?: "não registrada"
    val variacao = variacaoConfianca(antes, depois)
        ?: return "Confiança antes da contraprova: $antesTexto · depois: $depoisTexto."
    val mudanca = when {
        variacao > 0 -> "subiu $variacao ${if (variacao == 1) "ponto" else "pontos"}"
        variacao < 0 -> "caiu ${-variacao} ${if (variacao == -1) "ponto" else "pontos"}"
        else -> "não mudou"
    }
    return "Confiança antes da contraprova: $antesTexto · depois: $depoisTexto · $mudanca."
}

@Composable
private fun BlocoConfianca(sessao: SessaoAnalise, editavel: Boolean, onSessao: (SessaoAnalise) -> Unit) {
    var valor by remember(sessao.id) { mutableStateOf((sessao.confiancaDepois ?: sessao.confiancaAntes ?: sessao.decisao.confianca).toFloat()) }
    Card(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("Confiança antes e depois da contraprova", style = MaterialTheme.typography.titleMedium, modifier = Modifier.semantics { heading() })
            Text(textoMudancaConfianca(sessao.confiancaAntes, sessao.confiancaDepois))
            if (editavel && sessao.confiancaDepois == null) {
                Text("Depois da contraprova, quão confiante você está na sua decisão? ${valor.toInt()}%")
                Slider(valor, { valor = it }, valueRange = 0f..100f, modifier = Modifier.semantics { contentDescription = "Confiança depois da contraprova: ${valor.toInt()} por cento" })
                Button(onClick = { onSessao(sessao.copy(confiancaDepois = valor.toInt())) }, modifier = Modifier.fillMaxWidth()) { Text("Registrar confiança depois") }
            }
            Text(AVISO_CONFIANCA, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable
private fun BlocoResultado(titulo: String, itens: List<String>) {
    Card(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(titulo, style = MaterialTheme.typography.titleMedium)
            if (itens.isEmpty()) Text("Sem itens registrados.", color = MaterialTheme.colorScheme.onSurfaceVariant)
            else itens.forEach { Text("• $it") }
        }
    }
}
