package contraprova.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp

@Composable
fun DialogoRascunhoPendente(
    titulo: String,
    mensagem: String,
    onDescartarEContinuar: () -> Unit,
    onContinuarEditando: () -> Unit,
    onSalvarEContinuar: (() -> Unit)? = null,
    rotuloDescartar: String = "Descartar e continuar",
    rotuloContinuarEditando: String = "Continuar editando",
) {
    AlertDialog(
        onDismissRequest = onContinuarEditando,
        title = { Text(titulo) },
        text = { Text(mensagem) },
        confirmButton = {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                if (onSalvarEContinuar != null) {
                    Button(
                        onClick = onSalvarEContinuar,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Text("Salvar e continuar")
                    }
                    OutlinedButton(
                        onClick = onDescartarEContinuar,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Text(rotuloDescartar)
                    }
                    TextButton(
                        onClick = onContinuarEditando,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Text(rotuloContinuarEditando)
                    }
                } else {
                    Button(
                        onClick = onContinuarEditando,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Text(rotuloContinuarEditando)
                    }
                    OutlinedButton(
                        onClick = onDescartarEContinuar,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Text(rotuloDescartar)
                    }
                }
            }
        },
    )
}
