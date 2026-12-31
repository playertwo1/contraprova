package contraprova.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier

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
            val largo = Modifier.fillMaxWidth()
            Column(verticalArrangement = Arrangement.spacedBy(Espacamento.sm)) {
                if (onSalvarEContinuar == null) {
                    Botao(onContinuarEditando, largo) { Text(rotuloContinuarEditando) }
                    BotaoContorno(onDescartarEContinuar, largo) { Text(rotuloDescartar) }
                } else {
                    Botao(onSalvarEContinuar, largo) { Text("Salvar e continuar") }
                    BotaoContorno(onDescartarEContinuar, largo) { Text(rotuloDescartar) }
                    BotaoTexto(onContinuarEditando, largo) { Text(rotuloContinuarEditando) }
                }
            }
        },
    )
}
