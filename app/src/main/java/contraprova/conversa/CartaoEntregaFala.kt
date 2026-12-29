package contraprova.conversa

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import contraprova.ui.Espacamento
import contraprova.ui.IconesContraprova
import contraprova.ui.LocalCoresContraprova
import contraprova.ui.Raios
import contraprova.ui.numero

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun CartaoEntregaFala(
    resumo: ResumoEntrega,
    onVerNoReplay: (String) -> Unit,
) {
    val cores = LocalCoresContraprova.current
    val estiloMetricaGrande =
        MaterialTheme.typography.numero.copy(
            fontSize = 24.sp,
            lineHeight = 28.sp,
            fontWeight = FontWeight.Bold,
        )
    OutlinedCard(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(Raios.padrao),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        colors = CardDefaults.outlinedCardColors(containerColor = MaterialTheme.colorScheme.surface),
    ) {
        Column(
            modifier = Modifier.padding(Espacamento.lg),
            verticalArrangement = Arrangement.spacedBy(Espacamento.lg),
        ) {
            Text(
                text = "Entrega da fala",
                style = MaterialTheme.typography.titleLarge,
                modifier = Modifier.semantics { heading() },
            )
            Column(verticalArrangement = Arrangement.spacedBy(Espacamento.sm)) {
                Text(
                    text = "Equilíbrio de fala",
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text(
                        text = "Você ${resumo.percentualGerente}% · ${formatarPalavras(resumo.palavrasGerente)}",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.weight(1f),
                    )
                    Text(
                        text = "Cliente ${resumo.percentualCliente}% · ${formatarPalavras(resumo.palavrasCliente)}",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                val descricaoBarra =
                    "Equilíbrio de fala: você ${resumo.percentualGerente}%, ${formatarPalavras(resumo.palavrasGerente)}; " +
                        "cliente ${resumo.percentualCliente}%, ${formatarPalavras(resumo.palavrasCliente)}"
                Row(
                    modifier =
                        Modifier
                            .fillMaxWidth()
                            .height(10.dp)
                            .clip(CircleShape)
                            .background(MaterialTheme.colorScheme.surfaceVariant)
                            .semantics { contentDescription = descricaoBarra },
                ) {
                    if (resumo.percentualGerente > 0) {
                        Box(
                            modifier =
                                Modifier
                                    .weight(resumo.percentualGerente.toFloat())
                                    .fillMaxHeight()
                                    .background(MaterialTheme.colorScheme.primary),
                        )
                    }
                    if (resumo.percentualCliente > 0) {
                        Box(
                            modifier =
                                Modifier
                                    .weight(resumo.percentualCliente.toFloat())
                                    .fillMaxHeight()
                                    .background(MaterialTheme.colorScheme.outlineVariant),
                        )
                    }
                }
                Text(
                    text = "Meta equilibrada: 40–55% você",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(Espacamento.md),
            ) {
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(Espacamento.xs),
                ) {
                    Text(
                        text = "Ritmo médio",
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    if (resumo.ritmoMedioPpm != null) {
                        Text(
                            text = "${resumo.ritmoMedioPpm} ppm",
                            style = estiloMetricaGrande,
                            color = MaterialTheme.colorScheme.onSurface,
                            modifier =
                                Modifier.semantics {
                                    contentDescription = "Ritmo médio: ${resumo.ritmoMedioPpm} palavras por minuto"
                                },
                        )
                        Text(
                            text = formatarPausasLongas(resumo.pausasLongas),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    } else {
                        Text(
                            text = "—",
                            style = estiloMetricaGrande,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier =
                                Modifier.semantics {
                                    contentDescription = "Ritmo médio indisponível"
                                },
                        )
                        Text(
                            text = "Requer ditado por voz com ritmo autorizado.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(Espacamento.xs),
                ) {
                    Text(
                        text = "Vícios de linguagem",
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Text(
                        text = "${resumo.totalVicios}",
                        style = estiloMetricaGrande,
                        color = MaterialTheme.colorScheme.onSurface,
                        modifier =
                            Modifier.semantics {
                                contentDescription = "Vícios de linguagem: ${resumo.totalVicios}"
                            },
                    )
                    if (resumo.topVicios.isNotEmpty()) {
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(Espacamento.xs),
                            verticalArrangement = Arrangement.spacedBy(Espacamento.xs),
                        ) {
                            resumo.topVicios.take(4).forEach { vicio ->
                                Surface(
                                    shape = CircleShape,
                                    color = MaterialTheme.colorScheme.surfaceVariant,
                                ) {
                                    Text(
                                        text = "${vicio.termo} ×${vicio.ocorrencias}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.padding(horizontal = Espacamento.sm, vertical = Espacamento.xs),
                                    )
                                }
                            }
                        }
                    } else {
                        Text(
                            text = "Nenhum vício detectado",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
            resumo.maiorTurno?.let { maior ->
                if (maior.alertaMonologo) {
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(Raios.padrao),
                        color = cores.warningContainer,
                    ) {
                        Row(
                            modifier = Modifier.padding(Espacamento.md),
                            horizontalArrangement = Arrangement.spacedBy(Espacamento.md),
                            verticalAlignment = Alignment.Top,
                        ) {
                            Icon(
                                imageVector = IconesContraprova.Alerta,
                                contentDescription = null,
                                tint = cores.onWarningContainer,
                                modifier = Modifier.size(20.dp).padding(top = 2.dp),
                            )
                            Column(
                                modifier = Modifier.weight(1f),
                                verticalArrangement = Arrangement.spacedBy(Espacamento.xs),
                            ) {
                                Text(
                                    text = "Monólogo longo no turno ${maior.indiceTurno}",
                                    style = MaterialTheme.typography.titleMedium,
                                    color = cores.onWarningContainer,
                                )
                                Text(
                                    text = formatarDetalheMonologo(maior),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = cores.onWarningContainer,
                                )
                                TextButton(
                                    onClick = { onVerNoReplay(maior.mensagemId) },
                                    contentPadding = PaddingValues(horizontal = 0.dp, vertical = 4.dp),
                                    modifier = Modifier.heightIn(min = 48.dp),
                                ) {
                                    Text("Ver no replay →")
                                }
                            }
                        }
                    }
                } else {
                    Text(
                        text = "Maior turno: turno ${maior.indiceTurno} (${formatarDetalheMonologo(maior)}) · sem monólogo longo.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
    }
}
