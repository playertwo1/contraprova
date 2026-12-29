package contraprova.conversa

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import contraprova.caso.Caso
import contraprova.caso.FatoOculto
import contraprova.caso.formatarReais
import contraprova.dados.VELOCIDADE_LEITURA_PADRAO
import contraprova.ui.IconesContraprova
import contraprova.ui.Raios
import contraprova.ui.numero

@Composable
internal fun FaixaFatosRevelados(
    fatos: List<FatoOculto>,
    selecionadoId: String?,
    aoTocar: (FatoOculto) -> Unit,
) {
    Surface(
        color = MaterialTheme.colorScheme.surfaceVariant,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(Modifier.fillMaxWidth()) {
            Row(
                modifier =
                    Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState())
                        .padding(horizontal = 16.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Text(
                    text = "Fatos (${fatos.size})",
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                fatos.forEach { fato ->
                    FilterChip(
                        selected = selecionadoId == fato.id,
                        onClick = { aoTocar(fato) },
                        shape = CircleShape,
                        colors =
                            FilterChipDefaults.filterChipColors(
                                containerColor = MaterialTheme.colorScheme.surface,
                                labelColor = MaterialTheme.colorScheme.onSurface,
                                selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                                selectedLabelColor = MaterialTheme.colorScheme.onPrimaryContainer,
                            ),
                        border =
                            FilterChipDefaults.filterChipBorder(
                                enabled = true,
                                selected = selecionadoId == fato.id,
                                borderColor = MaterialTheme.colorScheme.outlineVariant,
                                selectedBorderColor = MaterialTheme.colorScheme.primary,
                            ),
                        label = {
                            Text(
                                text = fato.descricao,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.widthIn(max = 200.dp),
                            )
                        },
                    )
                }
            }
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
        }
    }
}

@Composable
internal fun CartaoFatoSelecionado(
    fato: FatoOculto,
    onFechar: () -> Unit,
) {
    Surface(
        color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f),
        shape = RoundedCornerShape(Raios.padrao),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.35f)),
        modifier =
            Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 8.dp),
    ) {
        Row(
            modifier =
                Modifier
                    .fillMaxWidth()
                    .padding(start = 14.dp, top = 8.dp, bottom = 10.dp, end = 4.dp),
            verticalAlignment = Alignment.Top,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Column(
                modifier =
                    Modifier
                        .weight(1f)
                        .padding(top = 4.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Text(
                    text = "Fato novo",
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.primary,
                )
                Text(
                    text = fato.descricao,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                )
            }
            IconButton(onClick = onFechar) {
                Icon(
                    imageVector = IconesContraprova.Fechar,
                    contentDescription = "Fechar fato",
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

@Composable
internal fun CartaoAberturaConversa(
    caso: Caso,
    nomePersona: String?,
) {
    Surface(
        color = MaterialTheme.colorScheme.surface,
        shape = RoundedCornerShape(Raios.lg),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text(
                text = "Abertura da reunião",
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.primary,
            )
            Text(
                text = caso.empresa.nomeFantasia,
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurface,
            )
            Text(
                text = "${caso.pedido.linha} · ${formatarReais(
                    caso.pedido.valor,
                )} · ${caso.pedido.prazoMeses} meses",
                style = MaterialTheme.typography.numero,
                color = MaterialTheme.colorScheme.onSurface,
            )
            Text(
                text = caso.pedido.finalidade,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Text(
                text = "Cumprimente ${nomePersona ?: "o cliente"} e abra a conversa sobre o pedido. Use Contexto acima para consultar o dossiê ou a persona sem perder seu rascunho.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
internal fun BannerEdicaoFala(
    contexto: ContextoEdicaoMensagem,
    onCancelar: () -> Unit,
) {
    val texto =
        when (contexto.turnosSeguintesDescartados) {
            0 -> "Editando fala ${contexto.numeroFala} · A resposta será refeita"
            1 -> "Editando fala ${contexto.numeroFala} · 1 turno seguinte será descartado"
            else ->
                "Editando fala ${contexto.numeroFala} · ${contexto.turnosSeguintesDescartados} turnos seguintes serão descartados"
        }
    Surface(
        color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f),
        shape = RoundedCornerShape(Raios.sm),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.35f)),
        modifier =
            Modifier
                .fillMaxWidth()
                .semantics {
                    liveRegion = LiveRegionMode.Polite
                    contentDescription = texto
                },
    ) {
        Row(
            modifier =
                Modifier
                    .fillMaxWidth()
                    .padding(start = 12.dp, top = 4.dp, bottom = 4.dp, end = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Icon(
                imageVector = IconesContraprova.Editar,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(18.dp),
            )
            Text(
                text = texto,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
            TextButton(
                onClick = onCancelar,
                modifier = Modifier.heightIn(min = 48.dp),
            ) {
                Text("Cancelar edição")
            }
        }
    }
}

@Composable
internal fun BolhaMensagem(
    mensagem: Mensagem,
    mostrarLeitura: Boolean = false,
    estaLendo: Boolean = false,
    velocidadeLeitura: Float = VELOCIDADE_LEITURA_PADRAO,
    onAlternarLeitura: () -> Unit = {},
    onAlternarVelocidadeLeitura: () -> Unit = {},
    mostrarEditar: Boolean = false,
    editando: Boolean = false,
    esmaecida: Boolean = false,
    numeroFalaGerente: Int? = null,
    onEditar: () -> Unit = {},
) {
    val ehGerente = mensagem.autor == Autor.GERENTE
    val forma =
        if (ehGerente) {
            RoundedCornerShape(topStart = 16.dp, topEnd = 4.dp, bottomEnd = 16.dp, bottomStart = 16.dp)
        } else {
            RoundedCornerShape(topStart = 4.dp, topEnd = 16.dp, bottomEnd = 16.dp, bottomStart = 16.dp)
        }
    BoxWithConstraints(
        modifier =
            Modifier
                .fillMaxWidth()
                .alpha(if (esmaecida) 0.5f else 1f),
    ) {
        val larguraMaxima = maxWidth * 0.85f
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = if (ehGerente) Arrangement.End else Arrangement.Start,
        ) {
            Column(
                horizontalAlignment = if (ehGerente) Alignment.End else Alignment.Start,
            ) {
                Surface(
                    shape = forma,
                    color = if (ehGerente) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surface,
                    contentColor = if (ehGerente) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface,
                    border =
                        when {
                            ehGerente && editando -> BorderStroke(2.dp, MaterialTheme.colorScheme.primaryContainer)
                            ehGerente -> null
                            else ->
                                BorderStroke(
                                    1.dp,
                                    MaterialTheme.colorScheme.outlineVariant,
                                )
                        },
                    modifier =
                        Modifier
                            .widthIn(max = larguraMaxima)
                            .semantics(mergeDescendants = true) {
                                contentDescription = "${if (ehGerente) "Gerente" else "Cliente"}: ${mensagem.texto}"
                            },
                ) {
                    Column(
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        if (ehGerente && editando) {
                            Surface(
                                shape = CircleShape,
                                color = MaterialTheme.colorScheme.onPrimary.copy(alpha = 0.18f),
                                contentColor = MaterialTheme.colorScheme.onPrimary,
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                                ) {
                                    Icon(
                                        imageVector = IconesContraprova.Editar,
                                        contentDescription = null,
                                        modifier = Modifier.size(12.dp),
                                    )
                                    Text(
                                        text = "Editando",
                                        style = MaterialTheme.typography.labelSmall,
                                    )
                                }
                            }
                        }
                        Text(
                            text = mensagem.texto,
                            style = MaterialTheme.typography.bodyMedium,
                        )
                    }
                }
                if (ehGerente && mostrarEditar && !editando) {
                    val descricaoEditar = numeroFalaGerente?.let { "Editar fala $it" } ?: "Editar fala"
                    TextButton(
                        onClick = onEditar,
                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp),
                        colors =
                            ButtonDefaults.textButtonColors(
                                contentColor = MaterialTheme.colorScheme.onSurfaceVariant,
                            ),
                        modifier =
                            Modifier
                                .heightIn(min = 48.dp)
                                .semantics {
                                    contentDescription = descricaoEditar
                                },
                    ) {
                        Icon(
                            imageVector = IconesContraprova.Editar,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp),
                        )
                        Spacer(Modifier.width(4.dp))
                        Text(
                            text = "Editar",
                            style = MaterialTheme.typography.labelMedium,
                        )
                    }
                }
                if (mostrarLeitura) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        TextButton(
                            onClick = onAlternarLeitura,
                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp),
                        ) {
                            Icon(
                                imageVector = if (estaLendo) IconesContraprova.Parar else IconesContraprova.AltoFalante,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp),
                            )
                            Spacer(Modifier.width(4.dp))
                            Text(
                                text = if (estaLendo) "Parar áudio" else "Ouvir",
                                style = MaterialTheme.typography.labelMedium,
                            )
                        }
                        PilulaVelocidadeLeitura(
                            velocidade = velocidadeLeitura,
                            compacta = true,
                            onClick = onAlternarVelocidadeLeitura,
                        )
                    }
                }
            }
        }
    }
}
