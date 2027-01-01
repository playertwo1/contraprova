package contraprova.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/** Fio de 1 dp que separa linhas. */
@Composable
fun Fio(modifier: Modifier = Modifier) = HorizontalDivider(modifier, 1.dp, LocalTintas.current.fio)

/** Linha de borda a borda que abre outra tela. Mostra [valor] no fim ou, sem ele, a seta. */
@Composable
fun LinhaIr(
    titulo: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    apoio: String? = null,
    destaque: String? = null,
    valor: String? = null,
    fio: Boolean = true,
    enabled: Boolean = true,
    recuo: PaddingValues = PaddingValues(horizontal = MARGEM_TELA, vertical = 12.dp),
    antes: (@Composable () -> Unit)? = null,
) = Column(modifier.fillMaxWidth()) {
    if (fio) Fio()
    val corDesabilitada = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.38f)
    Row(
        Modifier
            .fillMaxWidth()
            .clickable(enabled = enabled, role = Role.Button, onClick = onClick)
            .heightIn(min = 64.dp)
            .padding(recuo),
        Arrangement.spacedBy(14.dp),
        Alignment.CenterVertically,
    ) {
        antes?.invoke()
        Column(Modifier.weight(1f)) {
            Text(
                titulo,
                color = if (enabled) Color.Unspecified else corDesabilitada,
                style = MaterialTheme.typography.titleMedium,
            )
            apoio?.let {
                Text(
                    it,
                    color = if (enabled) LocalTintas.current.tinta2 else corDesabilitada,
                    style = Escala.apoio,
                )
            }
            destaque?.let {
                Text(
                    it,
                    color = if (enabled) LocalTintas.current.azulTexto else corDesabilitada,
                    style = Escala.apoio.copy(fontFamily = archivo(640)),
                )
            }
        }
        if (valor == null) {
            Icon(
                IconesContraprova.SetaDireita,
                contentDescription = null,
                Modifier.size(22.dp),
                tint = if (enabled) LocalContentColor.current else corDesabilitada,
            )
        } else {
            Text(
                valor,
                color = if (enabled) Color.Unspecified else corDesabilitada,
                style = MaterialTheme.typography.displaySmall,
            )
        }
    }
}

/** Rótulo à esquerda e o valor, em destaque, à direita; o leitor de tela lê os dois juntos. */
@Composable
fun LinhaDado(
    rotulo: String,
    valor: String,
    modifier: Modifier = Modifier,
    fio: Boolean = true,
    corValor: Color = Color.Unspecified,
) = Column(modifier.fillMaxWidth()) {
    if (fio) Fio()
    Row(
        Modifier.fillMaxWidth().padding(vertical = 9.dp).semantics(mergeDescendants = true) {},
        Arrangement.spacedBy(Espacamento.lg),
    ) {
        // Quem tem mais texto leva mais largura, e o valor termina sempre na margem direita.
        Text(rotulo, Modifier.weight(pesoDoTexto(rotulo)).alignByBaseline(), style = MaterialTheme.typography.bodyLarge)
        Text(valor, Modifier.weight(pesoDoTexto(valor)).alignByBaseline(), corValor, style = Escala.numero, textAlign = TextAlign.End)
    }
}

private fun pesoDoTexto(texto: String): Float = texto.length.coerceIn(10, 30).toFloat()

private val FORMA_MINHA = RoundedCornerShape(20.dp, 20.dp, 3.dp, 20.dp)
private val FORMA_DELE = RoundedCornerShape(20.dp, 20.dp, 20.dp, 3.dp)

/** Fala na conversa: a sua em azul à direita, a do outro lado em vermelho claro à esquerda. */
@Composable
fun Balao(
    meu: Boolean,
    modifier: Modifier = Modifier,
    larguraMaxima: Dp = 310.dp,
    conteudo: @Composable () -> Unit,
) {
    val tintas = LocalTintas.current
    Box(modifier.fillMaxWidth(), if (meu) Alignment.CenterEnd else Alignment.CenterStart) {
        Surface(
            Modifier.widthIn(max = larguraMaxima),
            shape = if (meu) FORMA_MINHA else FORMA_DELE,
            color = if (meu) tintas.azul else tintas.vermelhoClaro,
            contentColor = if (meu) tintas.sobreAzul else tintas.tinta,
        ) { Column(Modifier.padding(horizontal = 16.dp, vertical = 13.dp)) { conteudo() } }
    }
}

/** Texto de apoio na cor do bloco, para usar dentro de [BlocoTinta]. */
@Composable
fun ApoioNoBloco(
    texto: String,
    modifier: Modifier = Modifier,
) = Text(texto, modifier, LocalContentColor.current, style = Escala.apoio)
