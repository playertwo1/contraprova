package contraprova.ui

import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
    TextButton(
        onClick = onClick,
        modifier = modifier.defaultMinSize(minWidth = 48.dp, minHeight = 48.dp),
        contentPadding = PaddingValues(horizontal = Espacamento.sm, vertical = Espacamento.sm),
    ) {
        Icon(
            imageVector = IconesContraprova.Voltar,
            contentDescription = null,
            modifier = Modifier.size(20.dp),
        )
        Spacer(Modifier.width(ButtonDefaults.IconSpacing))
        Text(rotulo)
    }
}
