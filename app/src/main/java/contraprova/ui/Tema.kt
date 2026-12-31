package contraprova.ui

import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.dp
import contraprova.dados.ModoTema

data class CoresContraprova(
    val success: Color,
    val onSuccess: Color,
    val successContainer: Color,
    val onSuccessContainer: Color,
    val danger: Color,
    val onDanger: Color,
    val dangerContainer: Color,
    val onDangerContainer: Color,
    val warning: Color,
    val onWarning: Color,
    val warningContainer: Color,
    val onWarningContainer: Color,
)

internal fun coresContraprova(
    t: Tintas,
    escuro: Boolean = false,
) = CoresContraprova(
    success = t.azulTexto,
    onSuccess = if (escuro) t.sobreVermelho else t.sobreAzul,
    successContainer = t.azulClaro,
    onSuccessContainer = t.azulTexto,
    danger = t.vermelhoTexto,
    onDanger = t.papel,
    dangerContainer = t.vermelhoClaro,
    onDangerContainer = t.vermelhoTexto,
    warning = t.tinta,
    onWarning = t.papel,
    warningContainer = t.fio,
    onWarningContainer = t.tinta,
)

val LocalCoresContraprova = staticCompositionLocalOf { coresContraprova(TintasClaras) }

val Typography.numero: TextStyle get() = Escala.numero

object Espacamento {
    val xs = 4.dp
    val sm = 8.dp
    val md = 12.dp
    val lg = 16.dp
    val xl = 20.dp
    val xxl = 24.dp
}

/** Papel tem canto quase reto; o que se toca ou se arrasta é arredondado. */
object Raios {
    val papel = 2.dp
    val campo = 18.dp
    val escolha = 22.dp
    val folha = 26.dp
}

private val formas =
    Shapes(
        extraSmall = RoundedCornerShape(Raios.campo),
        small = RoundedCornerShape(Raios.escolha),
        medium = RoundedCornerShape(Raios.papel),
        large = RoundedCornerShape(Raios.papel),
        extraLarge = RoundedCornerShape(Raios.folha),
    )

internal fun esquema(
    t: Tintas,
    escuro: Boolean,
): ColorScheme =
    (if (escuro) darkColorScheme() else lightColorScheme()).copy(
        primary = t.azulTexto,
        onPrimary = if (escuro) t.sobreVermelho else t.sobreAzul,
        primaryContainer = t.azulClaro,
        onPrimaryContainer = t.azulTexto,
        secondary = t.tinta2,
        onSecondary = t.papel,
        secondaryContainer = t.bandeja,
        onSecondaryContainer = t.tinta,
        tertiary = t.tinta,
        onTertiary = t.papel,
        tertiaryContainer = t.fio,
        onTertiaryContainer = t.tinta,
        background = t.bandeja,
        onBackground = t.tinta,
        surface = t.papel,
        surfaceBright = t.papel,
        surfaceTint = t.papel,
        surfaceContainerLowest = t.papel,
        surfaceContainerLow = t.papel,
        surfaceContainer = t.papel,
        surfaceContainerHigh = t.papel,
        surfaceContainerHighest = t.papel,
        surfaceVariant = t.bandeja,
        surfaceDim = t.bandeja,
        onSurface = t.tinta,
        onSurfaceVariant = t.tinta2,
        outline = t.tinta2,
        outlineVariant = t.fio,
        error = t.tinta,
        onError = t.papel,
        errorContainer = t.fio,
        onErrorContainer = t.tinta,
        inverseSurface = t.tinta,
        inverseOnSurface = t.papel,
        inversePrimary = t.azulClaro,
    )

@Composable
fun ContraprovaTema(
    modo: ModoTema,
    content: @Composable () -> Unit,
) {
    val escuro =
        when (modo) {
            ModoTema.SISTEMA -> isSystemInDarkTheme()
            ModoTema.CLARO -> false
            ModoTema.ESCURO -> true
        }
    val tintas = if (escuro) TintasEscuras else TintasClaras
    val cores = remember(escuro) { coresContraprova(tintas, escuro) }
    val material = remember(escuro) { esquema(tintas, escuro) }
    val view = LocalView.current
    if (!view.isInEditMode) {
        DisposableEffect(view, escuro) {
            val activity = view.context as? ComponentActivity
            if (activity != null) {
                val estilo =
                    if (escuro) {
                        SystemBarStyle.dark(android.graphics.Color.TRANSPARENT)
                    } else {
                        SystemBarStyle.light(
                            android.graphics.Color.TRANSPARENT,
                            android.graphics.Color.TRANSPARENT,
                        )
                    }
                activity.enableEdgeToEdge(statusBarStyle = estilo, navigationBarStyle = estilo)
            }
            onDispose {}
        }
    }
    CompositionLocalProvider(
        LocalTintas provides tintas,
        LocalCoresContraprova provides cores,
        LocalAnimacoes provides observarAnimacoes(),
    ) {
        MaterialTheme(material, formas, Escala.material, content)
    }
}
