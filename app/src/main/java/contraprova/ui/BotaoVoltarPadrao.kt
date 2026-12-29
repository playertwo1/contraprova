package contraprova.ui

import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp

/** Botão de retorno padrão para telas secundárias, com ícone vetorial e alvo de toque mínimo de 48dp. */
@Composable
fun BotaoVoltarPadrao(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    rotulo: String = "Voltar",
) {
    BotaoTexto(onClick, modifier, contentPadding = PaddingValues(end = Espacamento.md)) {
        Icon(IconesContraprova.Voltar, contentDescription = null, Modifier.size(24.dp))
        Spacer(Modifier.width(Espacamento.sm))
        Text(rotulo)
    }
}
