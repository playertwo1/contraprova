package contraprova.progresso

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import contraprova.ui.BotaoVoltarPadrao
import contraprova.ui.Titulo

@Composable internal fun Pagina(
    titulo: String,
    voltar: () -> Unit,
    mostrarBotaoVoltar: Boolean = true,
    modifier: Modifier = Modifier,
    conteudo: @Composable ColumnScope.() -> Unit,
) {
    BackHandler(onBack = voltar)
    Column(
        modifier
            .fillMaxSize()
            .safeDrawingPadding()
            .imePadding()
            .verticalScroll(
                rememberScrollState(),
            ).padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        if (mostrarBotaoVoltar) {
            BotaoVoltarPadrao(onClick = voltar)
        }
        Titulo(titulo)
        conteudo()
    }
}
