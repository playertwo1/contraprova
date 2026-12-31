package contraprova.ui

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.interaction.InteractionSource
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.ProvideTextStyle
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp

private val RECUO_BOTAO = PaddingValues(horizontal = 16.dp, vertical = 12.dp)
private val RECUO_TEXTO = PaddingValues(horizontal = 12.dp, vertical = 8.dp)

/** Afunda como um carimbo enquanto o dedo está em cima. Só a camada muda; nada é medido de novo. */
@Composable
private fun Modifier.carimbo(toques: InteractionSource): Modifier {
    val apertado by toques.collectIsPressedAsState()
    val escala = animateFloatAsState(if (apertado) 0.97f else 1f, Molas.passo.ouDireto(), label = "carimbo")
    return graphicsLayer {
        scaleX = escala.value
        scaleY = escala.value
    }
}

/** Ícone de 18 dp e rótulo, na ordem de leitura. */
@Composable
fun RotuloComIcone(
    texto: String,
    icone: ImageVector,
    maxLines: Int = Int.MAX_VALUE,
) {
    Icon(icone, contentDescription = null, Modifier.size(18.dp))
    Spacer(Modifier.width(Espacamento.sm))
    Text(texto, maxLines = maxLines)
}

/** A ação que a tela espera de você. Sobre um bloco vermelho, use a cor sobreVermelho: preto nos dois temas. */
@Composable
fun Botao(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    cor: Color = LocalTintas.current.azul,
    conteudo: @Composable RowScope.() -> Unit,
) {
    val toques = remember { MutableInteractionSource() }
    Button(
        onClick,
        modifier.heightIn(min = 56.dp).carimbo(toques),
        enabled,
        colors = ButtonDefaults.buttonColors(cor, corSobre(cor)),
        contentPadding = RECUO_BOTAO,
        interactionSource = toques,
    ) { ProvideTextStyle(Escala.botao) { conteudo() } }
}

/** Outro caminho, com o mesmo tamanho e sem disputar com [Botao]. Dentro de um bloco de tinta, passe a cor do bloco. */
@Composable
fun BotaoContorno(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    cor: Color = MaterialTheme.colorScheme.onSurface,
    conteudo: @Composable RowScope.() -> Unit,
) {
    val toques = remember { MutableInteractionSource() }
    OutlinedButton(
        onClick,
        modifier.heightIn(min = 56.dp).carimbo(toques),
        enabled,
        colors = ButtonDefaults.outlinedButtonColors(contentColor = cor),
        border = BorderStroke(2.dp, if (enabled) cor else MaterialTheme.colorScheme.outlineVariant),
        contentPadding = RECUO_BOTAO,
        interactionSource = toques,
    ) { ProvideTextStyle(Escala.botao) { conteudo() } }
}

/** Ação de apoio, sublinhada como num texto impresso. */
@Composable
fun BotaoTexto(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    contentPadding: PaddingValues = RECUO_TEXTO,
    cor: Color = MaterialTheme.colorScheme.onSurface,
    conteudo: @Composable RowScope.() -> Unit,
) = TextButton(
    onClick,
    modifier.heightIn(min = 48.dp),
    enabled,
    colors = ButtonDefaults.textButtonColors(contentColor = cor),
    contentPadding = contentPadding,
) {
    ProvideTextStyle(MaterialTheme.typography.labelLarge.copy(textDecoration = TextDecoration.Underline)) { conteudo() }
}
