package contraprova.abertura

import androidx.compose.animation.core.Animatable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import contraprova.ui.Escala
import contraprova.ui.LocalAnimacoes
import contraprova.ui.Molas
import contraprova.ui.Simbolo
import contraprova.ui.Tela
import contraprova.ui.ouDireto

@Composable
internal fun TelaAbertura() {
    val animacoes = LocalAnimacoes.current
    val fora = remember { Animatable(if (animacoes) 1f else 0f) }
    val mola = Molas.registro.ouDireto<Float>()
    LaunchedEffect(animacoes) { fora.animateTo(0f, mola) }
    Tela(
        arranjo = Arrangement.Center,
        rodape = {
            Text(
                "Empresas e pessoas fictícias",
                Modifier.fillMaxWidth(),
                textAlign = TextAlign.Center,
                style = Escala.apoio,
            )
        },
    ) {
        Column(Modifier.fillMaxWidth(), Arrangement.spacedBy(16.dp), Alignment.CenterHorizontally) {
            Simbolo(Modifier.size(230.dp)) { fora.value }
            Text("Contraprova", Modifier.semantics { heading() }, style = Escala.titulo2)
        }
    }
}
