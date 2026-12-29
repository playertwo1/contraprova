package contraprova.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.progressSemantics
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.unit.dp

/** Um "C" centrado na origem; o mesmo traçado do ícone e da abertura. */
private const val CONTORNO_TINTA = "M72.83 -72.83A103 103 0 1 0 72.83 72.83L43.13 43.13A61 61 0 1 1 43.13 -43.13Z"
private const val LADO_SIMBOLO = 250f
private const val AFASTAMENTO = 22f

/**
 * As duas tintas do Contraprova. Onde se cruzam, a impressão é preta: é o fato.
 * [fora] diz quanto a tinta vermelha está fora de registro, de 0 (encaixada) a 1; é lido só no desenho.
 */
@Composable
fun Simbolo(
    modifier: Modifier = Modifier,
    fora: () -> Float = { 0f },
) {
    val tintas = LocalTintas.current
    val contorno = remember { PathParser().parsePathString(CONTORNO_TINTA).toPath() }

    fun DrawScope.espelhado(
        x: Float,
        y: Float,
        desenho: DrawScope.() -> Unit,
    ) = translate(x, y) { scale(-1f, 1f, Offset.Zero, desenho) }

    Canvas(modifier.size(48.dp)) {
        val x = AFASTAMENTO + 34f * fora()
        val y = -16f * fora()
        val escala = size.minDimension / LADO_SIMBOLO
        withTransform({
            translate(size.width / 2, size.height / 2)
            scale(escala, escala, Offset.Zero)
        }) {
            translate(-AFASTAMENTO) { drawPath(contorno, tintas.azul) }
            espelhado(x, y) { drawPath(contorno, tintas.vermelho) }
            translate(-AFASTAMENTO) {
                clipPath(contorno) { espelhado(x + AFASTAMENTO, y) { drawPath(contorno, tintas.fato) } }
            }
        }
    }
}

/** Espera: as tintas procuram o registro. Sem animações, o símbolo fica parado e o texto ao lado informa. */
@Composable
fun Registrando(modifier: Modifier = Modifier) {
    if (!LocalAnimacoes.current) return Simbolo(modifier.progressSemantics(), fora = { 0.5f })
    val fora =
        rememberInfiniteTransition(label = "registrando").animateFloat(
            initialValue = 1f,
            targetValue = 0f,
            animationSpec = infiniteRepeatable(tween(720, easing = FastOutSlowInEasing), RepeatMode.Reverse),
            label = "fora",
        )
    Simbolo(modifier.progressSemantics(), fora = { fora.value })
}

/** Falha: o símbolo sai de registro uma vez e fica assim. */
@Composable
fun SimboloFalha(modifier: Modifier = Modifier) {
    val mola = Molas.erro.ouDireto<Float>()
    val fora = remember { Animatable(0f) }
    LaunchedEffect(Unit) { fora.animateTo(1f, mola) }
    Simbolo(modifier, fora = { fora.value })
}
