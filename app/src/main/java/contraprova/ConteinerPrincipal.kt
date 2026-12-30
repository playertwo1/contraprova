package contraprova

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Scaffold
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import contraprova.ui.BarraAbas
import contraprova.ui.entrarNaTela

@Composable
internal fun ConteinerPrincipalApp(
    rotaAtual: Rota,
    aoSelecionarRota: (Rota) -> Unit,
    conteudo: @Composable () -> Unit,
) {
    Scaffold(
        modifier = Modifier.fillMaxSize(),
        bottomBar = {
            if (ABAS.any { it.first == rotaAtual }) BarraNavegacaoPrincipal(rotaAtual, aoSelecionarRota)
        },
        // Cada tela pinta até as bordas e aplica as próprias áreas seguras.
        contentWindowInsets = WindowInsets(0),
    ) { innerPadding ->
        Box(
            Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .consumeWindowInsets(innerPadding)
                .entrarNaTela(rotaAtual),
            content = { conteudo() },
        )
    }
}

private val ABAS =
    listOf(
        Rota.INICIO to "Início",
        Rota.CASOS to "Casos",
        Rota.PROGRESSO to "Progresso",
        Rota.AJUSTES to "Ajustes",
    )

@Composable
internal fun BarraNavegacaoPrincipal(
    rotaAtual: Rota,
    aoSelecionar: (Rota) -> Unit,
) = BarraAbas(ABAS, rotaAtual, aoSelecionar)
