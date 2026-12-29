package contraprova.ui

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch

/** Controla o cartão em foco e o mapa de âncoras de rolagem nas telas de resultado. */
@OptIn(ExperimentalFoundationApi::class)
@Stable
class EstadoAncorasResultado(
    private val scope: CoroutineScope,
    focoInicial: String? = null,
    private val aoMudarFoco: (String?) -> Unit = {},
) {
    var foco by mutableStateOf(focoInicial)
        private set

    private val ancoras = mutableMapOf<String, BringIntoViewRequester>()

    internal val quantidadeAncoras: Int
        get() = ancoras.size

    fun registrar(
        id: String,
        ancora: BringIntoViewRequester,
    ) {
        ancoras[id] = ancora
    }

    fun remover(
        id: String,
        ancora: BringIntoViewRequester,
    ) {
        if (ancoras[id] === ancora) {
            ancoras.remove(id)
        }
    }

    fun irPara(id: String) {
        foco = id
        aoMudarFoco(id)
        ancoras[id]?.let { alvo -> scope.launch { alvo.bringIntoView() } }
    }
}

/** Cria e lembra um [EstadoAncorasResultado] vinculado a [chave], preservando o foco entre recriações. */
@Composable
fun rememberEstadoAncorasResultado(chave: Any? = Unit): EstadoAncorasResultado {
    val scope = rememberCoroutineScope()
    var focoSalvo by rememberSaveable(chave) { mutableStateOf<String?>(null) }
    return remember(chave, scope) {
        EstadoAncorasResultado(
            scope = scope,
            focoInicial = focoSalvo,
            aoMudarFoco = { focoSalvo = it },
        )
    }
}

/** Cartão de resultado ancorável com destaque visual quando em foco e limpeza automática de âncora. */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun CartaoAncoradoResultado(
    id: String,
    estadoAncoras: EstadoAncorasResultado,
    modifier: Modifier = Modifier,
    conteudo: @Composable ColumnScope.() -> Unit,
) {
    val ancora = remember(estadoAncoras, id) { BringIntoViewRequester() }
    DisposableEffect(estadoAncoras, id, ancora) {
        estadoAncoras.registrar(id, ancora)
        onDispose { estadoAncoras.remover(id, ancora) }
    }
    val tintas = LocalTintas.current
    val cor by animateColorAsState(if (estadoAncoras.foco == id) tintas.azulClaro else tintas.papel, Molas.sobe.ouDireto(), label = "foco")
    Cartao(modifier.bringIntoViewRequester(ancora), cor, conteudo = conteudo)
}

/** Exibe a pontuação total da avaliação com descrição acessível para leitores de tela. */
@Composable
fun PontuacaoTotalResultado(
    total: Int,
    modifier: Modifier = Modifier,
    maximo: Int = 100,
) {
    val nota =
        buildAnnotatedString {
            withStyle(Escala.nota.toSpanStyle()) { append("$total") }
            append("/$maximo")
        }
    Text(
        nota,
        modifier.semantics { contentDescription = "Pontuação total: $total de $maximo" },
        color = MaterialTheme.colorScheme.onSurface,
        style = MaterialTheme.typography.numero,
    )
}

/** Nome do critério, pontos e a barra que se enche uma vez quando ele aparece. */
@Composable
fun CabecalhoCriterioResultado(
    rotulo: String,
    pontos: Int,
    maximo: Int,
    modifier: Modifier = Modifier,
) = Column(modifier.fillMaxWidth(), Arrangement.spacedBy(Espacamento.sm)) {
    Row(horizontalArrangement = Arrangement.spacedBy(Espacamento.sm)) {
        Text(rotulo, Modifier.weight(1f), style = MaterialTheme.typography.titleMedium)
        Text(
            "$pontos/$maximo",
            Modifier.semantics { contentDescription = "$rotulo: $pontos de $maximo pontos" },
            style = MaterialTheme.typography.numero,
        )
    }
    if (maximo > 0) BarraNota(pontos.toFloat() / maximo)
}

/** Barra azul sobre o fio. A animação só redesenha. */
@Composable
fun BarraNota(
    fracao: Float,
    modifier: Modifier = Modifier,
) {
    val tintas = LocalTintas.current
    val mola = Molas.tese.ouDireto<Float>()
    val cheia = remember { Animatable(0f) }
    LaunchedEffect(fracao) { cheia.animateTo(fracao.coerceIn(0f, 1f), mola) }
    Canvas(modifier.fillMaxWidth().height(9.dp)) {
        drawRect(tintas.fio)
        drawRect(tintas.azul, size = Size(size.width * cheia.value, size.height))
    }
}

/** Bloco padronizado de lacuna em três partes: incerto, impacto e pergunta alternativa. */
@Composable
fun BlocoLacunaResultado(
    incerto: String,
    porqueImporta: String,
    perguntaAlternativa: String,
    modifier: Modifier = Modifier,
) {
    Column(modifier, Arrangement.spacedBy(Espacamento.sm)) {
        listOf(
            "O que ficou incerto" to incerto,
            "Por que importa" to porqueImporta,
            "Pergunta alternativa" to perguntaAlternativa,
        ).forEach { (titulo, texto) ->
            Column {
                Text(titulo, style = MaterialTheme.typography.labelLarge)
                Text(texto)
            }
        }
    }
}

/** Referência de salto de um item citado para o critério associado. */
data class VinculoCriterioResultado(
    val idAncora: String,
    val rotuloCriterio: String,
)

/** Cartão de trecho ou fala citada com botões de salto reverso para os critérios vinculados. */
@Composable
fun CartaoItemCitadoResultado(
    id: String,
    rotulo: String,
    texto: String,
    criteriosVinculados: List<VinculoCriterioResultado>,
    estadoAncoras: EstadoAncorasResultado,
    modifier: Modifier = Modifier,
) {
    CartaoAncoradoResultado(id, estadoAncoras, modifier) {
        Text(rotulo, style = MaterialTheme.typography.labelLarge)
        Text(texto)
        criteriosVinculados.forEach { vinculo ->
            BotaoTexto(onClick = { estadoAncoras.irPara(vinculo.idAncora) }) {
                Text("Ver critério ${vinculo.rotuloCriterio}")
            }
        }
    }
}

/** Botão padrão de exportação de relatório em PDF com alvo de toque mínimo de 48dp. */
@Composable
fun BotaoExportarRelatorio(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    rotulo: String = "Exportar relatório",
) {
    BotaoContorno(onClick, modifier.fillMaxWidth()) { RotuloComIcone(rotulo, IconesContraprova.Exportar) }
}

/** Explica a redução automática da nota: original, teto e razão. Nulo quando o app não ajustou. */
fun formatarAjusteNota(
    notaFinal: Int,
    notaOriginal: Int?,
    teto: Int?,
    razaoAjuste: String?,
    sufixoUnidade: String = "",
): String? {
    val razao = razaoAjuste ?: return null
    val destino = "$notaFinal$sufixoUnidade"
    val original = notaOriginal?.let { "de $it para $destino" } ?: "para $destino"
    val trechoTeto = teto?.let { " (teto $it)" }.orEmpty()
    return "Ajuste do app: nota reduzida $original$trechoTeto: $razao."
}
