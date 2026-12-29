package contraprova.conversa

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import contraprova.ui.IconesContraprova
import contraprova.ui.Raios

@Composable
internal fun BarraModoMaosLivres(
    estado: EstadoMaosLivres,
    transcricao: String,
    restanteContagemMs: Long,
    duracaoContagemMs: Long,
    compacta: Boolean,
    onEditar: () -> Unit,
    onCancelarContagem: () -> Unit,
    onCancelarTurno: () -> Unit,
    onInterromperEFalar: () -> Unit,
    onPausar: () -> Unit,
    onRetomar: () -> Unit,
    onTeclado: () -> Unit,
) {
    val rotuloStatus = rotuloEstadoMaosLivres(estado, restanteContagemMs)
    val iconeStatus =
        when (estado) {
            EstadoMaosLivres.OUVINDO,
            EstadoMaosLivres.CONTAGEM_ENVIO,
            -> IconesContraprova.Microfone
            EstadoMaosLivres.CLIENTE_PENSANDO -> IconesContraprova.IaBrilho
            EstadoMaosLivres.CLIENTE_FALANDO -> IconesContraprova.AltoFalante
            EstadoMaosLivres.PAUSADO -> IconesContraprova.Pausar
        }
    val pausado = estado == EstadoMaosLivres.PAUSADO
    val corFundo =
        if (pausado) {
            MaterialTheme.colorScheme.surfaceVariant
        } else {
            MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f)
        }
    val corBorda = if (pausado) MaterialTheme.colorScheme.outlineVariant else MaterialTheme.colorScheme.primary
    val corIcone = if (pausado) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.primary

    Surface(
        color = corFundo,
        shape = RoundedCornerShape(Raios.lg),
        border = BorderStroke(1.dp, corBorda),
        modifier = Modifier.fillMaxWidth(),
    ) {
        if (compacta) {
            Column(Modifier.fillMaxWidth()) {
                Row(
                    modifier =
                        Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Row(
                        modifier =
                            Modifier
                                .weight(1f)
                                .semantics(mergeDescendants = true) {
                                    liveRegion = LiveRegionMode.Polite
                                },
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Icon(
                            imageVector = iconeStatus,
                            contentDescription = null,
                            tint = corIcone,
                            modifier = Modifier.size(18.dp),
                        )
                        Text(
                            text = rotuloStatus,
                            style = MaterialTheme.typography.titleSmall,
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    when (estado) {
                        EstadoMaosLivres.CLIENTE_FALANDO -> {
                            FilledTonalButton(
                                onClick = onInterromperEFalar,
                                shape = CircleShape,
                                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                                modifier = Modifier.heightIn(min = 48.dp),
                            ) {
                                Text("Interromper e falar", maxLines = 1)
                            }
                        }
                        EstadoMaosLivres.PAUSADO -> {
                            FilledTonalButton(
                                onClick = onRetomar,
                                shape = CircleShape,
                                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                                modifier = Modifier.heightIn(min = 48.dp),
                            ) {
                                Text("Retomar", maxLines = 1)
                            }
                        }
                        else -> {
                            OutlinedButton(
                                onClick = onPausar,
                                shape = CircleShape,
                                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                                modifier = Modifier.heightIn(min = 48.dp),
                            ) {
                                Text("Pausar", maxLines = 1)
                            }
                        }
                    }
                    TextButton(
                        onClick = onTeclado,
                        shape = CircleShape,
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp),
                        modifier = Modifier.heightIn(min = 48.dp),
                    ) {
                        Icon(
                            imageVector = IconesContraprova.Teclado,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp),
                        )
                        Spacer(Modifier.width(4.dp))
                        Text("Teclado", maxLines = 1)
                    }
                }
                if (estado == EstadoMaosLivres.CONTAGEM_ENVIO) {
                    LinearProgressIndicator(
                        progress = { progressoContagemEnvio(restanteContagemMs, duracaoContagemMs) },
                        modifier =
                            Modifier
                                .fillMaxWidth()
                                .height(4.dp),
                    )
                } else if (estado == EstadoMaosLivres.CLIENTE_PENSANDO) {
                    LinearProgressIndicator(
                        modifier =
                            Modifier
                                .fillMaxWidth()
                                .height(4.dp),
                    )
                }
            }
        } else {
            Column(
                modifier =
                    Modifier
                        .fillMaxWidth()
                        .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Row(
                    modifier =
                        Modifier
                            .fillMaxWidth()
                            .semantics(mergeDescendants = true) {
                                liveRegion = LiveRegionMode.Polite
                            },
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Icon(
                        imageVector = iconeStatus,
                        contentDescription = null,
                        tint = corIcone,
                        modifier = Modifier.size(20.dp),
                    )
                    Text(
                        text = rotuloStatus,
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                }

                when (estado) {
                    EstadoMaosLivres.CONTAGEM_ENVIO -> {
                        LinearProgressIndicator(
                            progress = { progressoContagemEnvio(restanteContagemMs, duracaoContagemMs) },
                            modifier =
                                Modifier
                                    .fillMaxWidth()
                                    .height(6.dp)
                                    .clip(CircleShape),
                            color = MaterialTheme.colorScheme.primary,
                            trackColor = MaterialTheme.colorScheme.primaryContainer,
                        )
                    }
                    EstadoMaosLivres.CLIENTE_PENSANDO -> {
                        LinearProgressIndicator(
                            modifier =
                                Modifier
                                    .fillMaxWidth()
                                    .height(6.dp)
                                    .clip(CircleShape),
                            color = MaterialTheme.colorScheme.primary,
                            trackColor = MaterialTheme.colorScheme.primaryContainer,
                        )
                    }
                    else -> Unit
                }

                val textoPreview =
                    transcricao.takeIf { it.isNotBlank() }
                        ?: when (estado) {
                            EstadoMaosLivres.OUVINDO -> "Fale naturalmente em português (pt-BR)…"
                            EstadoMaosLivres.CLIENTE_PENSANDO -> "Aguardando a resposta do cliente…"
                            EstadoMaosLivres.CLIENTE_FALANDO -> "Toque em Interromper e falar para responder antes do fim."
                            EstadoMaosLivres.PAUSADO -> "Modo mãos livres pausado. Toque em Retomar ou mude para o teclado."
                            EstadoMaosLivres.CONTAGEM_ENVIO -> ""
                        }
                if (textoPreview.isNotBlank()) {
                    Text(
                        text = textoPreview,
                        style = MaterialTheme.typography.bodyMedium,
                        color =
                            if (transcricao.isNotBlank()) {
                                MaterialTheme.colorScheme.onSurface
                            } else {
                                MaterialTheme.colorScheme.onSurfaceVariant
                            },
                    )
                }

                FlowRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    when (estado) {
                        EstadoMaosLivres.CONTAGEM_ENVIO -> {
                            FilledTonalButton(
                                onClick = onEditar,
                                shape = CircleShape,
                                modifier = Modifier.heightIn(min = 48.dp),
                            ) {
                                Text("Editar")
                            }
                            OutlinedButton(
                                onClick = onCancelarContagem,
                                shape = CircleShape,
                                modifier = Modifier.heightIn(min = 48.dp),
                            ) {
                                Text("Cancelar")
                            }
                            OutlinedButton(
                                onClick = onPausar,
                                shape = CircleShape,
                                modifier = Modifier.heightIn(min = 48.dp),
                            ) {
                                Text("Pausar")
                            }
                        }
                        EstadoMaosLivres.CLIENTE_FALANDO -> {
                            Button(
                                onClick = onInterromperEFalar,
                                shape = CircleShape,
                                modifier = Modifier.heightIn(min = 48.dp),
                            ) {
                                Icon(
                                    imageVector = IconesContraprova.Microfone,
                                    contentDescription = null,
                                    modifier = Modifier.size(18.dp),
                                )
                                Spacer(Modifier.width(6.dp))
                                Text("Interromper e falar")
                            }
                            OutlinedButton(
                                onClick = onPausar,
                                shape = CircleShape,
                                modifier = Modifier.heightIn(min = 48.dp),
                            ) {
                                Text("Pausar")
                            }
                        }
                        EstadoMaosLivres.CLIENTE_PENSANDO -> {
                            OutlinedButton(
                                onClick = onCancelarTurno,
                                shape = CircleShape,
                                modifier = Modifier.heightIn(min = 48.dp),
                            ) {
                                Text("Cancelar")
                            }
                            OutlinedButton(
                                onClick = onPausar,
                                shape = CircleShape,
                                modifier = Modifier.heightIn(min = 48.dp),
                            ) {
                                Text("Pausar")
                            }
                        }
                        EstadoMaosLivres.OUVINDO -> {
                            OutlinedButton(
                                onClick = onPausar,
                                shape = CircleShape,
                                modifier = Modifier.heightIn(min = 48.dp),
                            ) {
                                Text("Pausar")
                            }
                        }
                        EstadoMaosLivres.PAUSADO -> {
                            Button(
                                onClick = onRetomar,
                                shape = CircleShape,
                                modifier = Modifier.heightIn(min = 48.dp),
                            ) {
                                Icon(
                                    imageVector = IconesContraprova.Microfone,
                                    contentDescription = null,
                                    modifier = Modifier.size(18.dp),
                                )
                                Spacer(Modifier.width(6.dp))
                                Text("Retomar")
                            }
                        }
                    }
                    TextButton(
                        onClick = onTeclado,
                        shape = CircleShape,
                        modifier = Modifier.heightIn(min = 48.dp),
                    ) {
                        Icon(
                            imageVector = IconesContraprova.Teclado,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp),
                        )
                        Spacer(Modifier.width(6.dp))
                        Text("Teclado")
                    }
                }
            }
        }
    }
}
