package contraprova

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Scaffold
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.ui.Modifier
import contraprova.ui.BarraAbas
import contraprova.ui.entrarNaTela

@Composable
internal fun ConteinerPrincipalApp(
    rotaAtual: Rota,
    aoSelecionarRota: (Rota) -> Unit,
    exibirAbas: Boolean = true,
    rotasEmAjustes: List<String> = emptyList(),
    conteudo: @Composable () -> Unit,
) {
    val telas = rememberSaveableStateHolder()
    val rotasAnteriores = remember { mutableSetOf<String>() }
    LaunchedEffect(rotaAtual, rotasEmAjustes) {
        val ativas = rotasEmAjustes.toSet() + rotaAtual.name
        (rotasAnteriores - ativas).forEach(telas::removeState)
        rotasAnteriores.clear()
        rotasAnteriores.addAll(ativas)
    }
    Scaffold(
        modifier = Modifier.fillMaxSize(),
        bottomBar = {
            if (exibirAbas && ABAS.any { it.first == rotaAtual }) BarraNavegacaoPrincipal(rotaAtual, aoSelecionarRota)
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
            content = { telas.SaveableStateProvider(rotaAtual.name) { conteudo() } },
        )
    }
}

private val ABAS =
    listOf(
        Rota.INICIO to "Início",
        Rota.CASOS to "Casos",
        Rota.CLIENTES to "Clientes",
        Rota.PROGRESSO to "Progresso",
    )

@Composable
internal fun BarraNavegacaoPrincipal(
    rotaAtual: Rota,
    aoSelecionar: (Rota) -> Unit,
) = BarraAbas(ABAS, rotaAtual, aoSelecionar)
