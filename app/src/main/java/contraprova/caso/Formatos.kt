package contraprova.caso

import java.text.NumberFormat
import java.util.Locale

private val localePtBr = Locale.forLanguageTag("pt-BR")

/** Formata reais inteiros no padrão brasileiro, sem casas decimais. */
fun formatarReais(valor: Long): String = "R$ " + NumberFormat.getIntegerInstance(localePtBr).format(valor)

/** Recebe a proporção (por exemplo, 0.123) e exibe uma casa decimal. */
fun formatarPercentual(valor: Double): String =
    NumberFormat
        .getPercentInstance(localePtBr)
        .apply {
            minimumFractionDigits = 1
            maximumFractionDigits =
                1
        }.format(valor)

/** Formata múltiplos com uma casa decimal. */
fun formatarVezes(valor: Double): String =
    NumberFormat
        .getNumberInstance(localePtBr)
        .apply {
            minimumFractionDigits = 1
            maximumFractionDigits =
                1
        }.format(valor) +
        "x"
