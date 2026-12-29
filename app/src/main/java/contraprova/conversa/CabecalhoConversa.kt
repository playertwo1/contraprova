package contraprova.conversa

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import contraprova.dados.VELOCIDADE_LEITURA_PADRAO
import contraprova.dados.formatarVelocidadeLeitura
import contraprova.dados.normalizarVelocidadeLeitura
import contraprova.ui.IconesContraprova
import contraprova.ui.numero

@Composable
internal fun CabecalhoConversa(
    nomePersona: String,
    nomeEmpresa: String,
    humor: String,
    falas: Int,
    limiteFalas: Int,
    emLinhaUnica: Boolean,
    mostrarDica: Boolean,
    mostrarLeituraAutomatica: Boolean,
    leituraAutomaticaAtiva: Boolean,
    mostrarMaosLivres: Boolean,
    maosLivresAtivo: Boolean,
    velocidadeLeitura: Float,
    onVoltar: () -> Unit,
    onAbrirDica: () -> Unit,
    onAbrirContexto: () -> Unit,
    onAlternarLeituraAutomatica: () -> Unit,
    onAlternarMaosLivres: () -> Unit,
    onAlternarVelocidadeLeitura: () -> Unit,
) {
    // Os mesmos elementos aparecem em uma linha (celular deitado) ou em duas (em pé); só o contêiner muda.
    val identidade: @Composable RowScope.() -> Unit = {
        IconButton(onClick = onVoltar) {
            Icon(
                imageVector = IconesContraprova.Voltar,
                contentDescription = "Voltar",
                tint = MaterialTheme.colorScheme.onSurface,
            )
        }
        Box(
            modifier =
                Modifier
                    .size(36.dp)
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.primaryContainer),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                text = iniciaisPersona(nomePersona),
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onPrimaryContainer,
            )
        }
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = nomePersona,
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = "$nomeEmpresa · ${formatarHumor(humor)}",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        Surface(
            shape = CircleShape,
            color = MaterialTheme.colorScheme.surfaceVariant,
            modifier =
                Modifier.semantics {
                    contentDescription = "$falas de $limiteFalas falas"
                },
        ) {
            Text(
                text = "$falas/$limiteFalas",
                style =
                    MaterialTheme.typography.numero.copy(
                        fontSize = 12.sp,
                        lineHeight = 16.sp,
                    ),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
            )
        }
    }
    val acoes: @Composable RowScope.() -> Unit = {
        if (mostrarDica) {
            BotaoAcaoCabecalho(
                texto = "Dica",
                icone = IconesContraprova.Dica,
                destaque = true,
                onClick = onAbrirDica,
            )
        }
        BotaoAcaoCabecalho(
            texto = "Contexto",
            icone = IconesContraprova.Documento,
            onClick = onAbrirContexto,
        )
        if (mostrarLeituraAutomatica) {
            BotaoAcaoCabecalho(
                texto = "Leitura automática",
                icone = IconesContraprova.AltoFalante,
                selecionado = leituraAutomaticaAtiva,
                alternavel = true,
                onClick = onAlternarLeituraAutomatica,
            )
        }
        if (mostrarMaosLivres) {
            BotaoAcaoCabecalho(
                texto = "Modo mãos livres",
                icone = IconesContraprova.Microfone,
                selecionado = maosLivresAtivo,
                alternavel = true,
                onClick = onAlternarMaosLivres,
            )
        }
        if (mostrarLeituraAutomatica) {
            PilulaVelocidadeLeitura(
                velocidade = velocidadeLeitura,
                onClick = onAlternarVelocidadeLeitura,
            )
        }
    }
    Surface(
        color = MaterialTheme.colorScheme.surface,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(Modifier.fillMaxWidth()) {
            if (emLinhaUnica) {
                Row(
                    modifier =
                        Modifier
                            .fillMaxWidth()
                            .padding(start = 4.dp, end = 12.dp, top = 6.dp, bottom = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    identidade()
                    Row(
                        modifier = Modifier.weight(2f, fill = false).horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        acoes()
                    }
                }
            } else {
                Row(
                    modifier =
                        Modifier
                            .fillMaxWidth()
                            .padding(start = 4.dp, end = 12.dp, top = 6.dp, bottom = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    identidade()
                }
                Row(
                    modifier =
                        Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState())
                            .padding(start = 12.dp, end = 12.dp, bottom = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    acoes()
                }
            }
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f))
        }
    }
}

@Composable
private fun BotaoAcaoCabecalho(
    texto: String,
    icone: ImageVector,
    destaque: Boolean = false,
    selecionado: Boolean = false,
    alternavel: Boolean = false,
    onClick: () -> Unit,
) {
    val corFundo = if (selecionado) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surface
    val corConteudo =
        when {
            selecionado -> MaterialTheme.colorScheme.onPrimaryContainer
            destaque -> MaterialTheme.colorScheme.primary
            else -> MaterialTheme.colorScheme.onSurface
        }
    val corBorda = if (selecionado) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant
    OutlinedButton(
        onClick = onClick,
        shape = CircleShape,
        border = BorderStroke(1.dp, corBorda),
        colors =
            ButtonDefaults.outlinedButtonColors(
                containerColor = corFundo,
                contentColor = corConteudo,
            ),
        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
        modifier =
            Modifier
                .heightIn(min = 48.dp)
                .semantics {
                    if (alternavel) {
                        role = Role.Switch
                        stateDescription = if (selecionado) "Ativada" else "Desativada"
                    }
                },
    ) {
        Icon(
            imageVector = icone,
            contentDescription = null,
            tint = if (selecionado) corConteudo else MaterialTheme.colorScheme.primary,
            modifier = Modifier.size(16.dp),
        )
        Spacer(Modifier.width(6.dp))
        Text(
            text = texto,
            style = MaterialTheme.typography.labelLarge,
            color = corConteudo,
            maxLines = 1,
        )
    }
}

@Composable
internal fun PilulaVelocidadeLeitura(
    velocidade: Float,
    onClick: () -> Unit,
    compacta: Boolean = false,
) {
    val rotulo = formatarVelocidadeLeitura(velocidade)
    val destaque = normalizarVelocidadeLeitura(velocidade) != VELOCIDADE_LEITURA_PADRAO
    val corFundo = if (destaque) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surface
    val corConteudo =
        if (destaque) {
            MaterialTheme.colorScheme.onPrimaryContainer
        } else {
            MaterialTheme.colorScheme.onSurfaceVariant
        }
    val corBorda = if (destaque) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant
    val descricao = "Velocidade de leitura $rotulo"
    if (compacta) {
        Surface(
            onClick = onClick,
            shape = CircleShape,
            color = corFundo,
            contentColor = corConteudo,
            border = BorderStroke(1.dp, corBorda),
            modifier =
                Modifier.semantics {
                    role = Role.Button
                    contentDescription = descricao
                },
        ) {
            Text(
                text = rotulo,
                style =
                    MaterialTheme.typography.numero.copy(
                        fontSize = 12.sp,
                        lineHeight = 16.sp,
                    ),
                color = corConteudo,
                maxLines = 1,
                modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
            )
        }
    } else {
        OutlinedButton(
            onClick = onClick,
            shape = CircleShape,
            border = BorderStroke(1.dp, corBorda),
            colors =
                ButtonDefaults.outlinedButtonColors(
                    containerColor = corFundo,
                    contentColor = corConteudo,
                ),
            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
            modifier =
                Modifier
                    .heightIn(min = 48.dp)
                    .semantics {
                        contentDescription = descricao
                    },
        ) {
            Text(
                text = rotulo,
                style =
                    MaterialTheme.typography.numero.copy(
                        fontSize = 12.sp,
                        lineHeight = 16.sp,
                    ),
                color = corConteudo,
                maxLines = 1,
            )
        }
    }
}
