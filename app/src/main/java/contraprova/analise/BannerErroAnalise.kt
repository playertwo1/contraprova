package contraprova.analise

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import contraprova.ui.BotaoTexto
import contraprova.ui.Escala
import contraprova.ui.LocalTintas
import contraprova.ui.MARGEM_TELA

@Composable
fun BannerErroAnalise(
    mensagem: String,
    textoAcao: String,
    onAcao: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val tintas = LocalTintas.current
    Row(
        modifier =
            modifier
                .fillMaxWidth()
                .background(tintas.papel)
                .padding(horizontal = MARGEM_TELA, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Text(
            text = mensagem,
            color = tintas.tinta,
            style = Escala.apoio,
            modifier = Modifier.weight(1f),
        )
        BotaoTexto(onClick = onAcao, cor = tintas.azulTexto) { Text(textoAcao) }
    }
}
