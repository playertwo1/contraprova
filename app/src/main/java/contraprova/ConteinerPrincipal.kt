package contraprova

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.exclude
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.contentDescription
import contraprova.conversa.*
import contraprova.progresso.*
import contraprova.ui.IconesContraprova

private val ROTAS_COM_BARRA_INFERIOR = setOf(Rota.INICIO, Rota.CASOS, Rota.PROGRESSO, Rota.AJUSTES)

@Composable
internal fun ConteinerPrincipalApp(
    rotaAtual: Rota,
    aoSelecionarRota: (Rota) -> Unit,
    conteudo: @Composable () -> Unit,
) {
    Scaffold(
        modifier = Modifier.fillMaxSize(),
        bottomBar = {
            if (rotaAtual in ROTAS_COM_BARRA_INFERIOR) {
                BarraNavegacaoPrincipal(rotaAtual = rotaAtual, aoSelecionar = aoSelecionarRota)
            }
        },
        contentWindowInsets = WindowInsets.safeDrawing.exclude(WindowInsets.ime),
    ) { innerPadding ->
        Box(
            modifier =
                Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
                    .consumeWindowInsets(innerPadding),
        ) {
            conteudo()
        }
    }
}

@Composable
internal fun BarraNavegacaoPrincipal(
    rotaAtual: Rota,
    aoSelecionar: (Rota) -> Unit,
) {
    val abas =
        listOf(
            Triple(Rota.INICIO, "Início", IconesContraprova.Inicio),
            Triple(Rota.CASOS, "Casos", IconesContraprova.Casos),
            Triple(Rota.PROGRESSO, "Progresso", IconesContraprova.Progresso),
            Triple(Rota.AJUSTES, "Ajustes", IconesContraprova.Ajustes),
        )
    NavigationBar {
        abas.forEach { (destino, rotulo, icone) ->
            NavigationBarItem(
                selected = rotaAtual == destino,
                onClick = { aoSelecionar(destino) },
                icon = { Icon(imageVector = icone, contentDescription = null) },
                label = { Text(rotulo) },
            )
        }
    }
}
