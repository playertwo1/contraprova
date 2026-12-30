package contraprova.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import kotlin.math.PI
import kotlin.math.sqrt

private const val QUADRADO_NA_CAPA = 0.64f

/** Raio do disco em relação ao lado do quadrado, para as duas áreas valerem o mesmo por real. */
internal fun raioDaCapa(
    gerado: Long,
    parcelas: Long,
): Float = if (gerado <= 0 || parcelas <= 0) 0f else sqrt(parcelas.toDouble() / gerado / PI).toFloat()

/**
 * Capa do caso: o quadrado azul é o caixa gerado no ano, o disco vermelho são as parcelas do ano com o pedido.
 * Vermelho para fora do quadrado quer dizer parcela maior que o caixa. [disco] vai de 0 a 1 e é lido só no desenho.
 */
@Composable
fun Capa(
    gerado: Long,
    parcelas: Long,
    lado: Dp,
    descricao: String?,
    modifier: Modifier = Modifier,
    disco: () -> Float = { 1f },
) {
    val tintas = LocalTintas.current
    val raio = remember(gerado, parcelas) { raioDaCapa(gerado, parcelas) }
    Canvas(modifier.size(lado).semantics { descricao?.let { contentDescription = it } }) {
        val quadrado = size.minDimension * QUADRADO_NA_CAPA
        val canto = Offset((size.width - quadrado) / 2, (size.height - quadrado) / 2)
        val r = (quadrado * raio).coerceAtMost(size.minDimension / 2) * disco()
        drawRect(tintas.azul, canto, Size(quadrado, quadrado))
        drawCircle(tintas.vermelho, r)
        val area = Rect(canto, Size(quadrado, quadrado))
        clipRect(area.left, area.top, area.right, area.bottom) { drawCircle(tintas.fato, r) }
    }
}
