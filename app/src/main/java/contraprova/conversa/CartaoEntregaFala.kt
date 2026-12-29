package contraprova.conversa

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import contraprova.ui.Apoio
import contraprova.ui.BotaoTexto
import contraprova.ui.Cartao
import contraprova.ui.Espacamento
import contraprova.ui.Fileira
import contraprova.ui.IconesContraprova
import contraprova.ui.LocalCoresContraprova
import contraprova.ui.Raios
import contraprova.ui.Titulo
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
    Cartao(espaco = Espacamento.lg) {
        Titulo("Entrega da fala", estilo = MaterialTheme.typography.titleLarge)
        Column(verticalArrangement = Arrangement.spacedBy(Espacamento.sm)) {
            Apoio("Equilíbrio de fala", estilo = MaterialTheme.typography.labelLarge)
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
                Apoio(
                    "Cliente ${resumo.percentualCliente}% · ${formatarPalavras(resumo.palavrasCliente)}",
                    estilo = MaterialTheme.typography.labelSmall,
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
            Apoio("Meta equilibrada: 40–55% você", estilo = MaterialTheme.typography.bodySmall)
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
                Apoio("Ritmo médio", estilo = MaterialTheme.typography.labelLarge)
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
                    Apoio(formatarPausasLongas(resumo.pausasLongas), estilo = MaterialTheme.typography.bodySmall)
                } else {
                    Apoio(
                        "—",
                        Modifier.semantics {
                            contentDescription = "Ritmo médio indisponível"
                        },
                        estilo = estiloMetricaGrande,
                    )
                    Apoio("Requer ditado por voz com ritmo autorizado.", estilo = MaterialTheme.typography.bodySmall)
                }
            }
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(Espacamento.xs),
            ) {
                Apoio("Vícios de linguagem", estilo = MaterialTheme.typography.labelLarge)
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
                    Fileira(espaco = Espacamento.xs) {
                        resumo.topVicios.take(4).forEach { vicio ->
                            Surface(
                                shape = CircleShape,
                                color = MaterialTheme.colorScheme.surfaceVariant,
                            ) {
                                Apoio(
                                    "${vicio.termo} ×${vicio.ocorrencias}",
                                    Modifier.padding(horizontal = Espacamento.sm, vertical = Espacamento.xs),
                                    estilo = MaterialTheme.typography.labelSmall,
                                )
                            }
                        }
                    }
                } else {
                    Apoio("Nenhum vício detectado", estilo = MaterialTheme.typography.bodySmall)
                }
            }
        }
        resumo.maiorTurno?.let { maior ->
            if (maior.alertaMonologo) {
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(Raios.papel),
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
                            BotaoTexto(
                                onClick = { onVerNoReplay(maior.mensagemId) },
                                contentPadding = PaddingValues(horizontal = 0.dp, vertical = 4.dp),
                            ) {
                                Text("Ver no replay →")
                            }
                        }
                    }
                }
            } else {
                Apoio(
                    "Maior turno: turno ${maior.indiceTurno} (${formatarDetalheMonologo(maior)}) · sem monólogo longo.",
                    estilo = MaterialTheme.typography.bodySmall,
                )
            }
        }
    }
}
