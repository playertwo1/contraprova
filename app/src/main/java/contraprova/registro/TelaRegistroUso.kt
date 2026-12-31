package contraprova.registro

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import contraprova.ui.Apoio
import contraprova.ui.Botao
import contraprova.ui.BotaoContorno
import contraprova.ui.BotaoTexto
import contraprova.ui.DialogoConfirmacao
import contraprova.ui.Escala
import contraprova.ui.Fio
import contraprova.ui.MARGEM_TELA
import contraprova.ui.Titulo

/** Conteúdo de Ajustes → Registro de uso: anotar um atrito, enviar o arquivo ou apagar. O texto só some quando [aoAnotar] confirma. */
@Composable
internal fun ConteudoRegistroUso(
    aoAnotar: (texto: String, aoGuardar: () -> Unit) -> Unit,
    aoEnviar: () -> Unit,
    aoApagar: () -> Unit,
    enviando: Boolean,
    aviso: String?,
) {
    var texto by rememberSaveable { mutableStateOf("") }
    var confirmarApagar by rememberSaveable { mutableStateOf(false) }
    Column(Modifier.fillMaxWidth().padding(horizontal = MARGEM_TELA, vertical = 8.dp), Arrangement.spacedBy(12.dp)) {
        Titulo("Anotar o que percebeu", estilo = MaterialTheme.typography.titleLarge)
        OutlinedTextField(
            value = texto,
            onValueChange = { texto = it },
            label = { Text("O que incomodou ou funcionou bem?") },
            modifier = Modifier.fillMaxWidth(),
            minLines = 3,
        )
        BotaoContorno(
            onClick = {
                val enviado = texto
                aoAnotar(enviado) { if (texto == enviado) texto = "" }
            },
            enabled = texto.isNotBlank() && !enviando,
            modifier = Modifier.fillMaxWidth(),
        ) { Text("Guardar anotação") }
        Fio()
        Titulo("Enviar para análise", estilo = MaterialTheme.typography.titleLarge)
        Text(
            "O arquivo leva as $SESSOES_NO_PACOTE conversas e análises mais recentes, com as notas e comentários, suas anotações, as telas abertas, " +
                "as chamadas de IA e as falhas.",
            style = Escala.corpo,
        )
        Apoio("Não leva sua conta, chaves, diário nem o ritmo da sua voz. Nada sai do aparelho sem você enviar.")
        Botao(onClick = aoEnviar, enabled = !enviando, modifier = Modifier.fillMaxWidth()) {
            Text(if (enviando) "Preparando o arquivo…" else "Enviar registro")
        }
        aviso?.let { Text(it, style = Escala.corpo) }
        BotaoTexto(onClick = { confirmarApagar = true }, enabled = !enviando, modifier = Modifier.fillMaxWidth()) { Text("Apagar registro") }
    }
    if (confirmarApagar) {
        DialogoConfirmacao(
            titulo = "Apagar o registro?",
            confirmar = "Apagar",
            onConfirmar = {
                confirmarApagar = false
                aoApagar()
            },
            onDispensar = { confirmarApagar = false },
        ) { Text("Apaga as anotações, as telas e as falhas guardadas. Suas conversas, análises e notas continuam no app.") }
    }
}
