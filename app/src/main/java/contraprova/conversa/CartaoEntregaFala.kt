package contraprova.conversa

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import contraprova.ui.Apoio
import contraprova.ui.BotaoTexto
import contraprova.ui.Cartao
import contraprova.ui.Espacamento
import contraprova.ui.Etiqueta
import contraprova.ui.Fileira
import contraprova.ui.LocalTintas
import contraprova.ui.Titulo
import contraprova.ui.numero

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun CartaoEntregaFala(
    resumo: ResumoEntrega,
    onVerNoReplay: (String) -> Unit,
) {
    val tintas = LocalTintas.current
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
            Row(Modifier.fillMaxWidth()) {
                Text(
                    "Você ${resumo.percentualGerente}% · ${formatarPalavras(resumo.palavrasGerente)}",
                    Modifier.weight(1f),
                    style = MaterialTheme.typography.labelMedium,
                )
                Text(
                    "Cliente ${resumo.percentualCliente}% · ${formatarPalavras(resumo.palavrasCliente)}",
                    style = MaterialTheme.typography.labelMedium,
                )
            }
            val descricaoBarra =
                "Equilíbrio de fala: você ${resumo.percentualGerente}%, ${formatarPalavras(resumo.palavrasGerente)}; " +
                    "cliente ${resumo.percentualCliente}%, ${formatarPalavras(resumo.palavrasCliente)}"
            Canvas(Modifier.fillMaxWidth().height(16.dp).semantics { contentDescription = descricaoBarra }) {
                val total = resumo.percentualGerente + resumo.percentualCliente
                drawRect(if (total > 0) tintas.vermelho else tintas.fio)
                if (total > 0) drawRect(tintas.azul, size = Size(size.width * resumo.percentualGerente / total, size.height))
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
                        resumo.topVicios.take(4).forEach { Etiqueta("${it.termo} ×${it.ocorrencias}") }
                    }
                } else {
                    Apoio("Nenhum vício detectado", estilo = MaterialTheme.typography.bodySmall)
                }
            }
        }
        resumo.maiorTurno?.let { maior ->
            if (maior.alertaMonologo) {
                Cartao(cor = tintas.bandeja, espaco = Espacamento.xs) {
                    Text("Monólogo longo no turno ${maior.indiceTurno}", style = MaterialTheme.typography.titleMedium)
                    Text(formatarDetalheMonologo(maior), style = MaterialTheme.typography.bodyMedium)
                    BotaoTexto({ onVerNoReplay(maior.mensagemId) }, contentPadding = PaddingValues(vertical = 4.dp)) { Text("Ver no replay →") }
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
