package contraprova.ui

import androidx.compose.material3.ColorScheme
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import org.junit.Assert.assertTrue
import org.junit.Test

class ContrasteTest {
    @Test
    fun `tokens e pares semanticos dos dois temas atendem WCAG AA`() {
        val falhas = mutableListOf<String>()
        listOf(TintasClaras to false, TintasEscuras to true).forEach { (t, escuro) ->
            val esquema = esquemaDoTeste(t, escuro)
            val sem = coresParaTeste(t, escuro)
            val pares =
                mutableListOf(
                    "tinta/papel" to (t.tinta to t.papel),
                    "tinta/bandeja" to (t.tinta to t.bandeja),
                    "tinta/fio" to (t.tinta to t.fio),
                    "tinta2/papel" to (t.tinta2 to t.papel),
                    "tinta2/bandeja" to (t.tinta2 to t.bandeja),
                    "azulTexto/papel" to (t.azulTexto to t.papel),
                    "azulTexto/bandeja" to (t.azulTexto to t.bandeja),
                    "azulTexto/azulClaro" to (t.azulTexto to t.azulClaro),
                    "tinta/azulClaro" to (t.tinta to t.azulClaro),
                    "vermelhoTexto/papel" to (t.vermelhoTexto to t.papel),
                    "vermelhoTexto/bandeja" to (t.vermelhoTexto to t.bandeja),
                    "vermelhoTexto/vermelhoClaro" to (t.vermelhoTexto to t.vermelhoClaro),
                    "tinta/vermelhoClaro" to (t.tinta to t.vermelhoClaro),
                    "sobreAzul/azul" to (t.sobreAzul to t.azul),
                    "sobreVermelho/vermelho" to (t.sobreVermelho to t.vermelho),
                    "sobreFato/fato" to (t.sobreFato to t.fato),
                    "onPrimary/primary" to (esquema.onPrimary to esquema.primary),
                    "onPrimaryContainer/primaryContainer" to
                        (esquema.onPrimaryContainer to esquema.primaryContainer),
                    "onSecondary/secondary" to (esquema.onSecondary to esquema.secondary),
                    "onSecondaryContainer/secondaryContainer" to
                        (esquema.onSecondaryContainer to esquema.secondaryContainer),
                    "onTertiary/tertiary" to (esquema.onTertiary to esquema.tertiary),
                    "onTertiaryContainer/tertiaryContainer" to
                        (esquema.onTertiaryContainer to esquema.tertiaryContainer),
                    "onBackground/background" to (esquema.onBackground to esquema.background),
                    "onSurface/surface" to (esquema.onSurface to esquema.surface),
                    "onSurfaceVariant/surfaceVariant" to
                        (esquema.onSurfaceVariant to esquema.surfaceVariant),
                    "onError/error" to (esquema.onError to esquema.error),
                    "onErrorContainer/errorContainer" to
                        (esquema.onErrorContainer to esquema.errorContainer),
                    "inverseOnSurface/inverseSurface" to
                        (esquema.inverseOnSurface to esquema.inverseSurface),
                    "onSuccess/success" to (sem.onSuccess to sem.success),
                    "onSuccessContainer/successContainer" to
                        (sem.onSuccessContainer to sem.successContainer),
                    "onDanger/danger" to (sem.onDanger to sem.danger),
                    "onDangerContainer/dangerContainer" to
                        (sem.onDangerContainer to sem.dangerContainer),
                    "onWarning/warning" to (sem.onWarning to sem.warning),
                    "onWarningContainer/warningContainer" to
                        (sem.onWarningContainer to sem.warningContainer),
                )

            listOf(
                "surfaceContainerLowest" to esquema.surfaceContainerLowest,
                "surfaceContainerLow" to esquema.surfaceContainerLow,
                "surfaceContainer" to esquema.surfaceContainer,
                "surfaceContainerHigh" to esquema.surfaceContainerHigh,
                "surfaceContainerHighest" to esquema.surfaceContainerHighest,
                "surfaceDim" to esquema.surfaceDim,
            ).forEach { (papel, fundo) ->
                pares += "onSurface/$papel" to (esquema.onSurface to fundo)
            }

            pares.forEach { (nome, cores) ->
                val razao = razaoContraste(cores.first, cores.second)
                if (razao < 4.5) {
                    falhas += "${rotulo(nome, escuro)} ficou em ${"%.2f".format(razao)}:1"
                }
            }
        }
        assertTrue("Contrastes abaixo de 4,5:1:\n${falhas.joinToString("\n")}", falhas.isEmpty())
    }

    private fun rotulo(
        nome: String,
        escuro: Boolean,
    ) = "${if (escuro) "escuro" else "claro"} $nome"

    private fun esquemaDoTeste(
        t: Tintas,
        escuro: Boolean,
    ): ColorScheme = esquema(t, escuro)

    private fun coresParaTeste(
        t: Tintas,
        escuro: Boolean,
    ) = coresContraprova(t, escuro)

    private fun razaoContraste(
        primeiro: Color,
        segundo: Color,
    ): Double {
        val l1 = luminancia(primeiro.toArgb())
        val l2 = luminancia(segundo.toArgb())
        return (maxOf(l1, l2) + 0.05) / (minOf(l1, l2) + 0.05)
    }

    private fun luminancia(cor: Int): Double {
        fun canal(deslocamento: Int): Double {
            val sRgb = ((cor shr deslocamento) and 0xFF).toDouble() / 255.0
            return if (sRgb <= 0.04045) sRgb / 12.92 else Math.pow((sRgb + 0.055) / 1.055, 2.4)
        }
        return 0.2126 * canal(16) + 0.7152 * canal(8) + 0.0722 * canal(0)
    }
}
