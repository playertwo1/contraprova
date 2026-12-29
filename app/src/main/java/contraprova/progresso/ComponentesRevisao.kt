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
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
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
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import contraprova.ui.Apoio
import contraprova.ui.Botao
import contraprova.ui.BotaoContorno
import contraprova.ui.BotaoTexto
import contraprova.ui.Cartao
import contraprova.ui.ChipEscolha
import contraprova.ui.Espacamento
import contraprova.ui.IconesContraprova
import contraprova.ui.Raios
import java.time.ZoneId

private val LINHAS_RESPOSTA_REVISAO = RespostaRevisao.entries.chunked(2)

@Composable
internal fun BannerAcaoRevisao(
    texto: String,
    rotuloAcao: String,
    onAcao: () -> Unit,
) {
    val empilhar = LocalDensity.current.fontScale >= 1.5f
    Cartao(
        borda = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        recuo = Espacamento.lg,
    ) {
        if (empilhar) {
            Column(verticalArrangement = Arrangement.spacedBy(Espacamento.sm)) {
                Apoio(texto, estilo = MaterialTheme.typography.bodySmall)
                BotaoTexto(onClick = onAcao) { Text(rotuloAcao) }
            }
        } else {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(Espacamento.md),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Apoio(texto, Modifier.weight(1f), estilo = MaterialTheme.typography.bodySmall)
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
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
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
    val estiloContador = MaterialTheme.typography.labelMedium.copy(fontFeatureSettings = "tnum")
    Box(
        modifier =
            modifier
                .heightIn(min = 48.dp)
                .clip(RoundedCornerShape(Raios.papel))
                .background(if (selecionada) MaterialTheme.colorScheme.primaryContainer else Color.Transparent)
                .selectable(selected = selecionada, role = Role.Tab, onClick = onClick)
                .padding(horizontal = 10.dp, vertical = 8.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = "$rotulo ($contagem)",
            style = estiloContador,
            color =
                if (selecionada) {
                    MaterialTheme.colorScheme.onPrimaryContainer
                } else {
                    MaterialTheme.colorScheme.onSurfaceVariant
                },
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
internal fun CartaoRevisao(
    item: ItemRevisao,
    fila: FilaRevisao,
    zona: ZoneId,
    revelada: Boolean,
    gravando: Boolean,
    onRevelar: () -> Unit,
    onResponder: (RespostaRevisao) -> Unit,
    onAdiar: () -> Unit,
    onAlternarSuspensao: (Boolean) -> Unit,
    onExcluir: () -> Unit,
) {
    val aoCompor = LocalAoComporCartaoRevisao.current
    if (aoCompor != null) {
        SideEffect { aoCompor(item.id) }
    }

    Cartao(espaco = Espacamento.md) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                Apoio(
                    if (item.origem == OrigemRevisao.PONTO_CEGO) "Ponto cego" else "Conversa",
                    estilo = MaterialTheme.typography.labelMedium,
                )
                when (fila) {
                    FilaRevisao.PROXIMAS -> {
                        Text(
                            "Vence em ${dataCurta(item.proximaEm, zona)}",
                            style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"),
                            color = MaterialTheme.colorScheme.primary,
                        )
                    }
                    FilaRevisao.SUSPENSAS -> Apoio("Suspensa", estilo = MaterialTheme.typography.labelSmall)
                    FilaRevisao.PENDENTES -> Unit
                }
            }
            MenuCartaoRevisao(
                itemId = item.id,
                suspenso = item.suspenso,
                gravando = gravando,
                onAdiar = onAdiar,
                onAlternarSuspensao = onAlternarSuspensao,
                onExcluir = onExcluir,
            )
        }
        Text(perguntaDaRevisao(item), style = MaterialTheme.typography.titleMedium)
        item.contexto?.takeIf(String::isNotBlank)?.let { CitacaoContextoRevisao(it) }
        when {
            item.suspenso -> {
                BotaoContorno(
                    enabled = !gravando,
                    onClick = { onAlternarSuspensao(false) },
                    modifier = Modifier.fillMaxWidth(),
                ) { Text("Reativar") }
            }
            !revelada -> {
                Botao(onClick = onRevelar, modifier = Modifier.fillMaxWidth()) {
                    Text("Mostrar resposta")
                }
            }
            else -> {
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Apoio("Explicação", estilo = MaterialTheme.typography.labelMedium)
                    Apoio(explicacaoDaRevisao(item))
                }
                BotoesRespostaRevisao(item.etapa, gravando, onResponder)
            }
        }
    }
}

@Composable
private fun MenuCartaoRevisao(
    itemId: String,
    suspenso: Boolean,
    gravando: Boolean,
    onAdiar: () -> Unit,
    onAlternarSuspensao: (Boolean) -> Unit,
    onExcluir: () -> Unit,
) {
    var menuAberto by remember(itemId) { mutableStateOf(false) }
    Box {
        IconButton(onClick = { menuAberto = true }, enabled = !gravando) {
            Icon(
                imageVector = IconesContraprova.MaisOpcoes,
                contentDescription = "Mais opções",
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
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
                text = { Text("Excluir", color = MaterialTheme.colorScheme.error) },
                onClick = {
                    menuAberto = false
                    onExcluir()
                },
            )
        }
    }
}

@Composable
private fun CitacaoContextoRevisao(fala: String) {
    val corDestaque = MaterialTheme.colorScheme.primary
    Box(
        modifier =
            Modifier
                .fillMaxWidth()
                .background(
                    MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
                    RoundedCornerShape(topEnd = 8.dp, bottomEnd = 8.dp),
                ).drawBehind {
                    val larguraBarra = 4.dp.toPx()
                    val inicioX = if (layoutDirection == LayoutDirection.Rtl) size.width - larguraBarra else 0f
                    drawRect(color = corDestaque, topLeft = Offset(inicioX, 0f), size = Size(larguraBarra, size.height))
                },
    ) {
        Text(
            text = "“$fala”",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.padding(PaddingValues(start = 16.dp, end = 12.dp, top = 10.dp, bottom = 10.dp)),
        )
    }
}

@Composable
private fun BotoesRespostaRevisao(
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
                    modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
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
                        modifier = Modifier.weight(1f).heightIn(min = 48.dp),
                    )
                }
            }
        }
    }
}

@Composable
private fun BotaoRespostaRevisao(
    resposta: RespostaRevisao,
    etapa: Int,
    gravando: Boolean,
    onResponder: (RespostaRevisao) -> Unit,
    modifier: Modifier = Modifier,
) {
    val intervalo = textoIntervalo(resposta, etapa)
    BotaoContorno({ onResponder(resposta) }, modifier, enabled = !gravando) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(rotuloResposta(resposta), textAlign = TextAlign.Center)
            Apoio(intervalo, estilo = MaterialTheme.typography.labelMedium, alinhamento = TextAlign.Center)
        }
    }
}
