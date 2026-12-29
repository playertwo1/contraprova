package contraprova.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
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
                    Botao(
                        onClick = onSalvarEContinuar,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Text("Salvar e continuar")
                    }
                    BotaoContorno(
                        onClick = onDescartarEContinuar,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Text(rotuloDescartar)
                    }
                    BotaoTexto(
                        onClick = onContinuarEditando,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Text(rotuloContinuarEditando)
                    }
                } else {
                    Botao(
                        onClick = onContinuarEditando,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Text(rotuloContinuarEditando)
                    }
                    BotaoContorno(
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
