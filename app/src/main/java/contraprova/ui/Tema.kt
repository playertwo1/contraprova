package contraprova.ui

import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import contraprova.dados.ModoTema

private fun cor(hex: Long) = Color(hex)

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

val LocalCoresContraprova =
    staticCompositionLocalOf {
        CoresContraprova(
            Color(
                0xFF10B981,
            ),
            Color(
                0xFF022C22,
            ),
            Color(
                0xFFECFDF5,
            ),
            Color(
                0xFF047857,
            ),
            Color(
                0xFFE11D48,
            ),
            Color.White,
            Color(
                0xFFFFF1F2,
            ),
            Color(
                0xFFBE123C,
            ),
            Color(0xFFD97706),
            Color(0xFF2A2A2A),
            Color(0xFFFFFBEB),
            Color(0xFFB45309),
        )
    }
private val LocalNumero =
    staticCompositionLocalOf {
        TextStyle(
            fontFamily = FontFamily.Monospace,
            fontFeatureSettings = "tnum",
            fontSize = 15.sp,
            lineHeight = 20.sp,
            fontWeight = FontWeight.Medium,
        )
    }
val Typography.numero: TextStyle @Composable get() = LocalNumero.current

object Espacamento {
    val xs = 4.dp
    val sm = 8.dp
    val md = 12.dp
    val lg = 16.dp
    val xl = 20.dp
    val xxl = 24.dp
    val xxxl = 32.dp
}

object Raios {
    val sm = 8.dp
    val padrao = 12.dp
    val lg = 16.dp
    val xl = 20.dp
}

@Composable fun ContraprovaTema(
    modo: ModoTema,
    content: @Composable () -> Unit,
) {
    val escuro =
        when (modo) {
            ModoTema.SISTEMA -> isSystemInDarkTheme()
            ModoTema.CLARO -> false
            ModoTema.ESCURO -> true
        }
    val sem =
        if (escuro) {
            CoresContraprova(
                cor(
                    0xFF34D399,
                ),
                cor(
                    0xFF022C22,
                ),
                cor(
                    0xFF064E3B,
                ),
                cor(
                    0xFFA7F3D0,
                ),
                cor(
                    0xFFFB7185,
                ),
                cor(
                    0xFF4C0519,
                ),
                cor(
                    0xFF4C0519,
                ),
                cor(
                    0xFFFECDD3,
                ),
                cor(
                    0xFFFBBF24,
                ),
                cor(0xFF451A03),
                cor(0xFF451A03),
                cor(0xFFFDE68A),
            )
        } else {
            LocalCoresContraprova.current
        }
    val scheme =
        if (escuro) {
            darkColorScheme(
                primary =
                    cor(
                        0xFF06B6D4,
                    ),
                onPrimary =
                    cor(
                        0xFF001F26,
                    ),
                primaryContainer =
                    cor(
                        0xFF083344,
                    ),
                onPrimaryContainer =
                    cor(
                        0xFF67E8F9,
                    ),
                secondary =
                    cor(
                        0xFF94A3B8,
                    ),
                onSecondary =
                    cor(
                        0xFF0F172A,
                    ),
                tertiary = sem.success,
                onTertiary = sem.onSuccess,
                tertiaryContainer = sem.successContainer,
                onTertiaryContainer = sem.onSuccessContainer,
                background = Color.Black,
                onBackground =
                    cor(
                        0xFFF1F5F9,
                    ),
                surface =
                    cor(
                        0xFF0A0D10,
                    ),
                onSurface =
                    cor(
                        0xFFF1F5F9,
                    ),
                surfaceVariant =
                    cor(
                        0xFF12171E,
                    ),
                onSurfaceVariant =
                    cor(
                        0xFF94A3B8,
                    ),
                outline =
                    cor(
                        0xFF1E293B,
                    ),
                outlineVariant =
                    cor(
                        0xFF334155,
                    ),
                error = sem.danger,
                onError = sem.onDanger,
                errorContainer = sem.dangerContainer,
                onErrorContainer = sem.onDangerContainer,
            )
        } else {
            lightColorScheme(
                primary =
                    cor(
                        0xFF2563EB,
                    ),
                onPrimary = Color.White,
                primaryContainer =
                    cor(
                        0xFFEFF6FF,
                    ),
                onPrimaryContainer =
                    cor(
                        0xFF1D4ED8,
                    ),
                secondary =
                    cor(
                        0xFF64748B,
                    ),
                onSecondary = Color.White,
                tertiary = sem.success,
                onTertiary = sem.onSuccess,
                tertiaryContainer = sem.successContainer,
                onTertiaryContainer = sem.onSuccessContainer,
                background =
                    cor(
                        0xFFF8FAFC,
                    ),
                onBackground =
                    cor(
                        0xFF0F172A,
                    ),
                surface = Color.White,
                onSurface =
                    cor(
                        0xFF0F172A,
                    ),
                surfaceVariant =
                    cor(
                        0xFFF1F5F9,
                    ),
                onSurfaceVariant =
                    cor(
                        0xFF475569,
                    ),
                outline =
                    cor(
                        0xFFE2E8F0,
                    ),
                outlineVariant =
                    cor(
                        0xFFCBD5E1,
                    ),
                error = sem.danger,
                onError = sem.onDanger,
                errorContainer = sem.dangerContainer,
                onErrorContainer = sem.onDangerContainer,
            )
        }
    val base = Typography()
    val numero =
        TextStyle(
            fontFamily = FontFamily.Monospace,
            fontFeatureSettings = "tnum",
            fontSize = 15.sp,
            lineHeight = 20.sp,
            fontWeight = FontWeight.Medium,
        )
    val typography =
        Typography(
            displayLarge =
                base.displayLarge.copy(
                    fontWeight = FontWeight.ExtraBold,
                    letterSpacing = (-0.6).sp,
                ),
            headlineLarge =
                base.headlineLarge.copy(
                    fontWeight = FontWeight.Bold,
                    letterSpacing = (-0.4).sp,
                ),
            titleLarge =
                base.titleLarge.copy(
                    fontWeight = FontWeight.Bold,
                    letterSpacing = (-0.2).sp,
                ),
            titleMedium =
                base.titleMedium.copy(
                    fontWeight = FontWeight.SemiBold,
                ),
            bodyLarge =
                base.bodyLarge.copy(
                    fontSize = 16.sp,
                    lineHeight = 24.sp,
                ),
            bodyMedium =
                base.bodyMedium.copy(
                    fontSize = 15.sp,
                    lineHeight = 22.sp,
                ),
            labelLarge =
                base.labelLarge.copy(
                    fontSize = 14.sp,
                    fontWeight = FontWeight.SemiBold,
                ),
            labelSmall =
                base.labelSmall.copy(
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold,
                ),
            displaySmall =
                numero.copy(
                    fontSize = 24.sp,
                    lineHeight = 28.sp,
                    fontWeight = FontWeight.Bold,
                ),
        )
    val view = LocalView.current
    if (!view.isInEditMode) {
        SideEffect {
            val activity = view.context as? ComponentActivity ?: return@SideEffect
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
    }
    CompositionLocalProvider(LocalCoresContraprova provides sem, LocalNumero provides numero) {
        MaterialTheme(colorScheme = scheme, typography = typography, content = content)
    }
}
