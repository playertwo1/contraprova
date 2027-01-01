package contraprova.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.FlowRowScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/** Texto que o leitor de tela anuncia como cabeçalho. Sem [estilo], é o título da tela. */
@Composable
fun Titulo(
    texto: String,
    modifier: Modifier = Modifier,
    estilo: TextStyle = MaterialTheme.typography.headlineMedium,
    alinhamento: TextAlign? = null,
) = Text(texto, modifier.semantics { heading() }, style = estilo, textAlign = alinhamento)

/** Cabeçalho de um trecho da tela. */
@Composable
fun Secao(
    texto: String,
    modifier: Modifier = Modifier,
) = Titulo(texto, modifier, MaterialTheme.typography.titleMedium)

/** Texto de apoio, em tinta mais fraca. */
@Composable
fun Apoio(
    texto: String,
    modifier: Modifier = Modifier,
    estilo: TextStyle = MaterialTheme.typography.bodyMedium,
    alinhamento: TextAlign? = null,
) = Text(texto, modifier, MaterialTheme.colorScheme.onSurfaceVariant, style = estilo, textAlign = alinhamento)

/** Tela inteira que rola na vertical, dentro das áreas seguras. */
@Composable
fun Modifier.pagina(margem: Dp = Espacamento.xl): Modifier =
    fillMaxSize()
        .safeDrawingPadding()
        .verticalScroll(rememberScrollState())
        .padding(margem)

/** Folha de papel com canto reto. Com [onClick], a folha inteira responde ao toque. */
@Composable
fun Cartao(
    modifier: Modifier = Modifier,
    cor: Color = MaterialTheme.colorScheme.surface,
    borda: BorderStroke? = null,
    recuo: Dp = Espacamento.lg,
    espaco: Dp = Espacamento.sm,
    onClick: (() -> Unit)? = null,
    conteudo: @Composable ColumnScope.() -> Unit,
) {
    val forma = RoundedCornerShape(Raios.papel)
    val coluna = @Composable {
        Column(Modifier.padding(recuo), verticalArrangement = Arrangement.spacedBy(espaco), content = conteudo)
    }
    if (onClick == null) {
        Surface(modifier.fillMaxWidth(), forma, cor, border = borda, content = coluna)
    } else {
        Surface(onClick, modifier.fillMaxWidth(), shape = forma, color = cor, border = borda, content = coluna)
    }
}

/** Agrupa opções de escolha única para que leitores de tela anunciem o contexto do grupo. */
@Composable
fun GrupoSelecionavel(
    modifier: Modifier = Modifier,
    espaco: Dp = Espacamento.sm,
    conteudo: @Composable ColumnScope.() -> Unit,
) = Column(
    modifier = modifier.selectableGroup(),
    verticalArrangement = Arrangement.spacedBy(espaco),
    content = conteudo,
)

/** Cartão de opção única dentro de um [GrupoSelecionavel]. Expõe papel de rádio e estado selecionado. */
@Composable
fun CartaoSelecionavel(
    selecionado: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    cor: Color = if (selecionado) LocalTintas.current.azulClaro else LocalTintas.current.papel,
    borda: BorderStroke =
        BorderStroke(
            if (selecionado) 2.dp else 1.dp,
            if (selecionado) LocalTintas.current.azul else LocalTintas.current.fio,
        ),
    recuo: Dp = Espacamento.lg,
    espaco: Dp = Espacamento.sm,
    conteudo: @Composable ColumnScope.() -> Unit,
) {
    val forma = RoundedCornerShape(Raios.papel)
    Surface(
        modifier =
            modifier
                .fillMaxWidth()
                .clip(forma)
                .selectable(
                    selected = selecionado,
                    enabled = enabled,
                    role = Role.RadioButton,
                    onClick = onClick,
                ),
        shape = forma,
        color = cor,
        border = borda,
    ) {
        Column(Modifier.padding(recuo), verticalArrangement = Arrangement.spacedBy(espaco), content = conteudo)
    }
}

/** Itens lado a lado que quebram de linha quando falta largura. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun Fileira(
    modifier: Modifier = Modifier,
    espaco: Dp = Espacamento.sm,
    entreLinhas: Dp = espaco,
    conteudo: @Composable FlowRowScope.() -> Unit,
) = FlowRow(
    modifier,
    horizontalArrangement = Arrangement.spacedBy(espaco),
    verticalArrangement = Arrangement.spacedBy(entreLinhas),
    content = conteudo,
)

/** Opção de um grupo. A marcada fica impressa em preto; a largura não muda ao marcar. */
@Composable
fun ChipEscolha(
    rotulo: String,
    marcado: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
) {
    val tintas = LocalTintas.current
    FilterChip(
        selected = marcado,
        onClick = onClick,
        label = { Text(rotulo) },
        modifier = modifier.widthIn(min = 48.dp).heightIn(min = 48.dp),
        enabled = enabled,
        shape = RoundedCornerShape(Raios.escolha),
        colors =
            FilterChipDefaults.filterChipColors(
                containerColor = tintas.papel,
                labelColor = tintas.tinta,
                selectedContainerColor = tintas.fato,
                selectedLabelColor = tintas.sobreFato,
            ),
        border = FilterChipDefaults.filterChipBorder(enabled, marcado, borderColor = tintas.fio, borderWidth = 1.5.dp),
    )
}

/** Linha que liga e desliga ao toque em qualquer ponto dela. */
@Composable
fun LinhaLigaDesliga(
    titulo: String,
    ligado: Boolean,
    onMudar: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
    apoio: String? = null,
    enabled: Boolean = true,
    recuo: PaddingValues = PaddingValues(vertical = Espacamento.xs),
) = Row(
    modifier
        .fillMaxWidth()
        .toggleable(value = ligado, enabled = enabled, role = Role.Switch, onValueChange = onMudar)
        .heightIn(min = 48.dp)
        .padding(recuo),
    horizontalArrangement = Arrangement.spacedBy(Espacamento.lg),
    verticalAlignment = Alignment.CenterVertically,
) {
    Column(Modifier.weight(1f)) {
        Text(titulo, style = if (apoio == null) MaterialTheme.typography.bodyLarge else MaterialTheme.typography.titleMedium)
        apoio?.let { Apoio(it, estilo = MaterialTheme.typography.bodySmall) }
    }
    Switch(checked = ligado, onCheckedChange = null, enabled = enabled)
}

/** Pílula pequena de ação ou de estado. Marcada, fica impressa em preto. */
@Composable
fun Pilula(
    texto: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    icone: ImageVector? = null,
    marcada: Boolean = false,
    altura: Dp = 48.dp,
) {
    val tintas = LocalTintas.current
    Surface(
        onClick,
        modifier.semantics { role = Role.Button },
        shape = CircleShape,
        color = if (marcada) tintas.fato else tintas.papel,
        contentColor = if (marcada) tintas.sobreFato else tintas.tinta,
        border = if (marcada) null else BorderStroke(1.5.dp, tintas.fio),
    ) {
        Row(
            Modifier.heightIn(min = altura).padding(horizontal = 14.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            icone?.let { Icon(it, contentDescription = null, Modifier.size(18.dp)) }
            Text(texto, maxLines = 1, style = MaterialTheme.typography.labelLarge.copy(fontFeatureSettings = "tnum"))
        }
    }
}

/** Etiqueta que só informa. */
@Composable
fun Etiqueta(
    texto: String,
    modifier: Modifier = Modifier,
    cor: Color = LocalTintas.current.bandeja,
    corTexto: Color = LocalTintas.current.tinta2,
) = Text(
    texto,
    modifier.background(cor, RoundedCornerShape(Raios.papel)).padding(horizontal = 10.dp, vertical = 4.dp),
    color = corTexto,
    style = MaterialTheme.typography.labelMedium.copy(fontFeatureSettings = "tnum"),
)
