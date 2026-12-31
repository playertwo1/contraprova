package contraprova.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp

/** De 0 a [maximo], em pontos inteiros quando não é porcentagem, numa régua fina com um botão redondo. A semântica e o teclado são os do Slider. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun Deslizante(
    valor: Float,
    onValor: (Float) -> Unit,
    modifier: Modifier = Modifier,
    onFim: (() -> Unit)? = null,
    maximo: Int = 100,
) {
    val tintas = LocalTintas.current
    // No escuro o azul cheio fica abaixo de 3:1 sobre o papel; o azul de texto passa nos dois temas.
    val cores = SliderDefaults.colors(activeTrackColor = tintas.azulTexto, inactiveTrackColor = tintas.tinta2.copy(alpha = 0.7f))
    Slider(
        value = valor,
        onValueChange = onValor,
        modifier = modifier,
        onValueChangeFinished = onFim,
        valueRange = 0f..maximo.toFloat(),
        steps = if (maximo == 100) 0 else maximo - 1,
        thumb = { Box(Modifier.size(28.dp).background(tintas.azulTexto, CircleShape)) },
        track = {
            SliderDefaults.Track(
                sliderState = it,
                modifier = Modifier.height(5.dp),
                colors = cores,
                drawStopIndicator = null,
                drawTick = { _, _ -> },
                thumbTrackGapSize = 0.dp,
            )
        },
    )
}
