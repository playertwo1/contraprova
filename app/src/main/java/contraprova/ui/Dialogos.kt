package contraprova.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable

/** Pergunta com uma confirmação e uma saída. [ocupado] trava as duas enquanto a ação roda. */
@Composable
fun DialogoConfirmacao(
    titulo: String,
    confirmar: String,
    onConfirmar: () -> Unit,
    onDispensar: () -> Unit,
    dispensar: String = "Cancelar",
    podeConfirmar: Boolean = true,
    ocupado: Boolean = false,
    onFechar: () -> Unit = onDispensar,
    corpo: @Composable ColumnScope.() -> Unit,
) = AlertDialog(
    onDismissRequest = onFechar,
    title = { Titulo(titulo, estilo = MaterialTheme.typography.titleLarge) },
    text = { Column(verticalArrangement = Arrangement.spacedBy(Espacamento.md), content = corpo) },
    confirmButton = { Botao(onConfirmar, enabled = podeConfirmar && !ocupado) { Text(confirmar) } },
    dismissButton = { BotaoTexto(onDispensar, enabled = !ocupado) { Text(dispensar) } },
)
