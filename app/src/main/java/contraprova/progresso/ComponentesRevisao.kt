package contraprova.progresso

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import contraprova.ui.BotaoTexto
import contraprova.ui.ChipEscolha
import contraprova.ui.Escala
import contraprova.ui.Espacamento
import contraprova.ui.IconesContraprova
import contraprova.ui.LocalTintas
import contraprova.ui.Raios
import contraprova.ui.archivo

private val LINHAS_RESPOSTA_REVISAO = RespostaRevisao.entries.chunked(2)
private val FORMA_BOTAO_LEMBRANCA = RoundedCornerShape(20.dp)

@Composable
internal fun BannerAcaoRevisao(
    texto: String,
    rotuloAcao: String,
    onAcao: () -> Unit,
) {
    val tintas = LocalTintas.current
    val empilhar = LocalDensity.current.fontScale >= 1.5f
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(Raios.papel),
        color = tintas.bandeja,
        border = BorderStroke(1.dp, tintas.fio),
    ) {
        if (empilhar) {
            Column(
                Modifier.padding(Espacamento.lg),
                verticalArrangement = Arrangement.spacedBy(Espacamento.sm),
            ) {
                Text(texto, color = tintas.tinta2, style = Escala.apoio)
                BotaoTexto(onClick = onAcao) { Text(rotuloAcao) }
            }
        } else {
            Row(
                modifier = Modifier.fillMaxWidth().padding(Espacamento.lg),
                horizontalArrangement = Arrangement.spacedBy(Espacamento.md),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(texto, Modifier.weight(1f), color = tintas.tinta2, style = Escala.apoio)
                BotaoTexto(onClick = onAcao) { Text(rotuloAcao) }
            }
        }
    }
}

@Composable
internal fun BarraFilasRevisao(
    filaAtual: FilaRevisao,
    pendentes: Int,
    proximas: Int,
    suspensas: Int,
    onSelecionar: (FilaRevisao) -> Unit,
) {
    val tintas = LocalTintas.current
    val empilhar = LocalDensity.current.fontScale >= 1.5f
    val abas =
        listOf(
            Triple(FilaRevisao.PENDENTES, "Pendentes", pendentes),
            Triple(FilaRevisao.PROXIMAS, "Próximas", proximas),
            Triple(FilaRevisao.SUSPENSAS, "Suspensas", suspensas),
        )
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(Raios.papel),
        color = tintas.papel,
        border = BorderStroke(1.dp, tintas.fio),
    ) {
        if (empilhar) {
            Column(
                modifier = Modifier.fillMaxWidth().selectableGroup().padding(Espacamento.xs),
                verticalArrangement = Arrangement.spacedBy(Espacamento.xs),
            ) {
                abas.forEach { (fila, rotulo, contagem) ->
                    ItemFilaRevisao(
                        rotulo = rotulo,
                        contagem = contagem,
                        selecionada = filaAtual == fila,
                        onClick = { onSelecionar(fila) },
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            }
        } else {
            Row(
                modifier = Modifier.fillMaxWidth().selectableGroup().padding(Espacamento.xs),
                horizontalArrangement = Arrangement.spacedBy(Espacamento.xs),
            ) {
                abas.forEach { (fila, rotulo, contagem) ->
                    ItemFilaRevisao(
                        rotulo = rotulo,
                        contagem = contagem,
                        selecionada = filaAtual == fila,
                        onClick = { onSelecionar(fila) },
                        modifier = Modifier.weight(1f),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
    }
}

@Composable
private fun ItemFilaRevisao(
    rotulo: String,
    contagem: Int,
    selecionada: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    maxLines: Int = Int.MAX_VALUE,
    overflow: TextOverflow = TextOverflow.Clip,
) {
    val tintas = LocalTintas.current
    val estiloContador = MaterialTheme.typography.labelMedium.copy(fontFeatureSettings = "tnum")
    Box(
        modifier =
            modifier
                .heightIn(min = 48.dp)
                .clip(RoundedCornerShape(Raios.papel))
                .background(if (selecionada) tintas.azulClaro else Color.Transparent)
                .selectable(selected = selecionada, role = Role.Tab, onClick = onClick)
                .padding(horizontal = 6.dp, vertical = 8.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = "$rotulo ($contagem)",
            style = estiloContador,
            color = if (selecionada) tintas.azulTexto else tintas.tinta2,
            textAlign = TextAlign.Center,
            maxLines = maxLines,
            overflow = overflow,
        )
    }
}

@Composable
internal fun LinhaFiltrosOrigem(
    filtroAtual: OrigemRevisao?,
    onSelecionar: (OrigemRevisao?) -> Unit,
) {
    Row(
        modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(Espacamento.sm),
    ) {
        listOf(
            null to "Todas",
            OrigemRevisao.PONTO_CEGO to "Ponto cego",
            OrigemRevisao.CONVERSA to "Conversa",
        ).forEach { (origem, rotulo) ->
            ChipEscolha(rotulo, filtroAtual == origem, { onSelecionar(origem) })
        }
    }
}

@Composable
internal fun MenuCartaoRevisao(
    itemId: String,
    suspenso: Boolean,
    gravando: Boolean,
    onAdiar: () -> Unit,
    onAlternarSuspensao: (Boolean) -> Unit,
    onExcluir: () -> Unit,
) {
    var menuAberto by remember(itemId) { mutableStateOf(false) }
    val tintas = LocalTintas.current
    Box {
        IconButton(onClick = { menuAberto = true }, enabled = !gravando) {
            Icon(
                imageVector = IconesContraprova.MaisOpcoes,
                contentDescription = "Mais opções",
                tint = LocalContentColor.current,
            )
        }
        DropdownMenu(expanded = menuAberto, onDismissRequest = { menuAberto = false }) {
            if (!suspenso) {
                DropdownMenuItem(
                    text = { Text("Adiar para amanhã") },
                    onClick = {
                        menuAberto = false
                        onAdiar()
                    },
                )
                DropdownMenuItem(
                    text = { Text("Suspender") },
                    onClick = {
                        menuAberto = false
                        onAlternarSuspensao(true)
                    },
                )
            } else {
                DropdownMenuItem(
                    text = { Text("Reativar") },
                    onClick = {
                        menuAberto = false
                        onAlternarSuspensao(false)
                    },
                )
            }
            DropdownMenuItem(
                text = { Text("Excluir", color = tintas.tinta) },
                onClick = {
                    menuAberto = false
                    onExcluir()
                },
            )
        }
    }
}

@Composable
internal fun CitacaoContextoRevisao(
    fala: String,
    modifier: Modifier = Modifier,
) {
    val tintas = LocalTintas.current
    Box(
        modifier =
            modifier
                .fillMaxWidth()
                .background(
                    tintas.bandeja,
                    RoundedCornerShape(topEnd = 8.dp, bottomEnd = 8.dp),
                ).drawBehind {
                    val larguraBarra = 4.dp.toPx()
                    val inicioX = if (layoutDirection == LayoutDirection.Rtl) size.width - larguraBarra else 0f
                    drawRect(color = tintas.azulTexto, topLeft = Offset(inicioX, 0f), size = Size(larguraBarra, size.height))
                },
    ) {
        Text(
            text = "“$fala”",
            style = Escala.corpo.copy(fontSize = 17.sp, lineHeight = 23.sp),
            color = tintas.tinta,
            modifier = Modifier.padding(PaddingValues(start = 16.dp, end = 12.dp, top = 12.dp, bottom = 12.dp)),
        )
    }
}

@Composable
internal fun BotoesRespostaRevisao(
    etapa: Int,
    gravando: Boolean,
    onResponder: (RespostaRevisao) -> Unit,
) {
    val empilharBotoes = LocalDensity.current.fontScale >= 1.5f
    if (empilharBotoes) {
        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(Espacamento.sm),
        ) {
            RespostaRevisao.entries.forEach { resposta ->
                BotaoRespostaRevisao(
                    resposta = resposta,
                    etapa = etapa,
                    gravando = gravando,
                    onResponder = onResponder,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        }
    } else {
        LINHAS_RESPOSTA_REVISAO.forEach { linha ->
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(Espacamento.sm),
            ) {
                linha.forEach { resposta ->
                    BotaoRespostaRevisao(
                        resposta = resposta,
                        etapa = etapa,
                        gravando = gravando,
                        onResponder = onResponder,
                        modifier = Modifier.weight(1f),
                    )
                }
            }
        }
    }
}

internal fun rotuloBotaoRevisao(resposta: RespostaRevisao): String =
    when (resposta) {
        RespostaRevisao.NAO_LEMBREI -> "Não lembrei"
        RespostaRevisao.PARCIAL -> "Em parte"
        RespostaRevisao.ACERTEI -> "Acertei"
        RespostaRevisao.FACIL -> "Foi fácil"
    }

@Composable
private fun BotaoRespostaRevisao(
    resposta: RespostaRevisao,
    etapa: Int,
    gravando: Boolean,
    onResponder: (RespostaRevisao) -> Unit,
    modifier: Modifier = Modifier,
) {
    val tintas = LocalTintas.current
    val intervalo = textoIntervalo(resposta, etapa)
    val subtitulo =
        if (resposta == RespostaRevisao.NAO_LEMBREI && intervalo != "Conclui") {
            "volta em $intervalo"
        } else {
            intervalo
        }
    val destaque = resposta == RespostaRevisao.ACERTEI
    Surface(
        onClick = { onResponder(resposta) },
        modifier = modifier.heightIn(min = 62.dp).semantics(mergeDescendants = true) {},
        enabled = !gravando,
        shape = FORMA_BOTAO_LEMBRANCA,
        color = if (destaque) tintas.azul else tintas.papel,
        contentColor = if (destaque) tintas.sobreAzul else tintas.tinta,
        border = if (destaque) null else BorderStroke(1.5.dp, tintas.tinta2),
    ) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 18.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.Center,
        ) {
            Text(
                text = rotuloBotaoRevisao(resposta),
                style = Escala.corpo.copy(fontFamily = archivo(660), fontWeight = FontWeight(660)),
            )
            Text(
                text = subtitulo,
                color = LocalContentColor.current.copy(alpha = 0.86f),
                style = Escala.apoio.copy(fontFeatureSettings = "tnum"),
            )
        }
    }
}
