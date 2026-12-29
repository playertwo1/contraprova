package contraprova.ui

import androidx.compose.material3.Typography
import androidx.compose.ui.text.ExperimentalTextApi
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import contraprova.android.R
import java.util.concurrent.ConcurrentHashMap
import kotlin.math.roundToInt

private val familiasArchivo = ConcurrentHashMap<Pair<Int, Float>, FontFamily>()

@OptIn(ExperimentalTextApi::class)
fun archivo(
    peso: Int,
    largura: Float = 100f,
): FontFamily {
    val chave = peso to largura
    return familiasArchivo.computeIfAbsent(chave) {
        FontFamily(
            Font(
                resId = R.font.archivo,
                weight = FontWeight(peso),
                variationSettings =
                    FontVariation.Settings(
                        FontVariation.weight(peso),
                        FontVariation.width(largura),
                    ),
            ),
        )
    }
}

internal fun usaArchivo(familia: FontFamily): Boolean = familiasArchivo.containsValue(familia)

fun pesoDaConfianca(confianca: Int): Int {
    val c = confianca.coerceIn(0, 100)
    return 180 + c * 7
}

fun larguraDaConfianca(confianca: Int): Float {
    val c = confianca.coerceIn(0, 100)
    return (78 + c * 0.34).roundToInt().toFloat()
}

object Escala {
    val nota = estilo(78, 80, 760, 88f, (-0.03).em).copy(fontFeatureSettings = "tnum")
    val titulo1 = estilo(40, 40, 720, 88f, (-0.018).em)
    val titulo2 = estilo(27, 29, 690, 92f, (-0.012).em)
    val titulo3 = estilo(19, 23.5, 650, 100f)
    val corpo = estilo(16, 23, 400, 100f)
    val apoio = estilo(14.5, 20, 400, 100f)
    val botao = estilo(17, 22, 640, 100f)
    val navegacao = estilo(15.5, 20, 500, 100f)
    val numero = estilo(16, 22, 600, 100f).copy(fontFeatureSettings = "tnum")

    val material =
        Typography(
            displayLarge = titulo1,
            displayMedium = titulo1,
            displaySmall = titulo2.copy(fontSize = 27.sp, lineHeight = 30.sp, fontFeatureSettings = "tnum"),
            headlineLarge = titulo1,
            headlineMedium = titulo2,
            headlineSmall = titulo2.copy(fontSize = 23.sp, lineHeight = 26.sp),
            titleLarge = titulo2.copy(fontSize = 22.sp, lineHeight = 26.sp),
            titleMedium = titulo3.copy(fontSize = 17.sp, lineHeight = 22.sp),
            titleSmall = estilo(15, 20, 650, 100f),
            bodyLarge = corpo,
            bodyMedium = estilo(15, 21.5, 400, 100f),
            bodySmall = estilo(13.5, 18.5, 400, 100f),
            labelLarge = estilo(15, 20, 640, 100f),
            labelMedium = estilo(13.5, 18, 600, 100f),
            labelSmall = estilo(12.5, 16, 600, 100f),
        )

    private fun estilo(
        tamanho: Number,
        linha: Number,
        peso: Int,
        largura: Float,
        espaco: TextUnit = TextUnit.Unspecified,
    ) = TextStyle(
        fontFamily = archivo(peso, largura),
        fontWeight = FontWeight(peso),
        fontSize = tamanho.toFloat().sp,
        lineHeight = linha.toFloat().sp,
        letterSpacing = espaco,
    )
}
