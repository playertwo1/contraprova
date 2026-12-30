package contraprova.ui

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.graphics.Matrix
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathMeasure
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/** Risco a lápis embaixo do conteúdo, desenhado da esquerda para a direita conforme [avanco] vai de 0 a 1. */
@Composable
fun Modifier.riscoALapis(avanco: () -> Float): Modifier {
    val cor = LocalTintas.current.azulTexto
    val parcial = remember { Path() }
    return drawWithCache {
        val altura = 8.dp.toPx()
        val base = size.height - altura
        val linha =
            Path().apply {
                fun x(v: Float) = size.width * v

                fun y(v: Float) = base + altura * v
                moveTo(x(0.02f), y(0.67f))
                cubicTo(x(0.22f), y(0.28f), x(0.41f), y(0.83f), x(0.6f), y(0.47f))
                cubicTo(x(0.79f), y(0.1f), x(0.88f), y(0.33f), x(0.98f), y(0.61f))
            }
        val medida = PathMeasure().apply { setPath(linha, false) }
        val traco = Stroke(3.2.dp.toPx(), cap = StrokeCap.Round)
        onDrawWithContent {
            drawContent()
            val quanto = avanco()
            if (quanto > 0f) {
                parcial.reset()
                medida.getSegment(0f, medida.length * quanto.coerceAtMost(1f), parcial)
                drawPath(parcial, cor, style = traco)
            }
        }
    }
}

/** Volta a lápis em torno de um número, um pouco maior que ele; [avanco] vai de 0 a 1 e é lido só no desenho. */
@Composable
fun Modifier.circuloALapis(avanco: () -> Float): Modifier {
    val cor = LocalTintas.current.azulTexto
    val parcial = remember { Path() }
    return drawWithCache {
        val folgaX = 13.dp.toPx()
        val folgaY = 9.dp.toPx()
        val volta = PathParser().parsePathString(VOLTA_LAPIS).toPath()
        volta.transform(
            Matrix().apply {
                translate(-folgaX, -folgaY)
                scale((size.width + folgaX * 2) / 200f, (size.height + folgaY * 2) / 100f)
            },
        )
        val medida = PathMeasure().apply { setPath(volta, false) }
        val traco = Stroke(3.2.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
        onDrawWithContent {
            drawContent()
            val quanto = avanco()
            if (quanto > 0f) {
                parcial.reset()
                medida.getSegment(0f, medida.length * quanto.coerceAtMost(1f), parcial)
                drawPath(parcial, cor, style = traco)
            }
        }
    }
}

private const val VOLTA_LAPIS = "M22 62C2 34 38 9 98 7c62-2 98 17 95 44-3 28-52 43-104 41C38 90 3 74 11 45 17 26 47 12 84 9"

/** Barra inferior só com palavras; a aba aberta leva o risco a lápis. */
@Composable
fun <T> BarraAbas(
    abas: List<Pair<T, String>>,
    atual: T,
    aoSelecionar: (T) -> Unit,
) {
    Surface(color = LocalTintas.current.papel) {
        Row(
            Modifier
                .navigationBarsPadding()
                .fillMaxWidth()
                .height(62.dp)
                .padding(horizontal = 10.dp)
                .selectableGroup(),
        ) {
            abas.forEach { (destino, rotulo) ->
                val aberta = destino == atual
                val risco by animateFloatAsState(if (aberta) 1f else 0f, Molas.passo.ouDireto(), label = "risco")
                Box(
                    Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .selectable(aberta, role = Role.Tab) { aoSelecionar(destino) },
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        rotulo,
                        Modifier.riscoALapis { risco }.padding(horizontal = 4.dp, vertical = 9.dp),
                        color = if (aberta) LocalTintas.current.tinta else LocalTintas.current.tinta2,
                        autoSize = TextAutoSize.StepBased(minFontSize = 11.sp, maxFontSize = Escala.navegacao.fontSize),
                        maxLines = 1,
                        style = Escala.navegacao.copy(fontFamily = archivo(if (aberta) 700 else 500), fontWeight = FontWeight(if (aberta) 700 else 500)),
                    )
                }
            }
        }
    }
}
