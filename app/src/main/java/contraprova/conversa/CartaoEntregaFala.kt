package contraprova.conversa

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import contraprova.ui.Apoio
import contraprova.ui.BotaoTexto
import contraprova.ui.Cartao
import contraprova.ui.Escala
import contraprova.ui.Espacamento
import contraprova.ui.Etiqueta
import contraprova.ui.Fileira
import contraprova.ui.Fio
import contraprova.ui.LocalTintas
import contraprova.ui.Secao
import contraprova.ui.numero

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
    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(Espacamento.md),
    ) {
        Fio()
        Secao("Entrega da fala")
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
                        color = tintas.tinta,
                        modifier =
                            Modifier.semantics {
                                contentDescription = "Ritmo médio: ${resumo.ritmoMedioPpm} palavras por minuto"
                            },
                    )
                    Apoio(formatarPausasLongas(resumo.pausasLongas), estilo = Escala.apoio)
                } else {
                    Apoio(
                        "—",
                        Modifier.semantics { contentDescription = "Ritmo médio indisponível" },
                        estilo = estiloMetricaGrande,
                    )
                    Apoio("Requer ditado por voz com ritmo autorizado.", estilo = Escala.apoio)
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
                    color = tintas.tinta,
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
                    Apoio("Nenhum vício detectado", estilo = Escala.apoio)
                }
            }
        }
        resumo.maiorTurno?.let { maior ->
            if (maior.alertaMonologo) {
                Cartao(cor = tintas.bandeja, espaco = Espacamento.xs) {
                    Text("Monólogo longo no turno ${maior.indiceTurno}", style = MaterialTheme.typography.titleMedium)
                    Text(formatarDetalheMonologo(maior), style = MaterialTheme.typography.bodyMedium)
                    BotaoTexto({ onVerNoReplay(maior.mensagemId) }, contentPadding = PaddingValues(vertical = 4.dp)) {
                        Text("Ver no replay →")
                    }
                }
            } else {
                Apoio(
                    "Maior turno: turno ${maior.indiceTurno} (${formatarDetalheMonologo(maior)}) · sem monólogo longo.",
                    estilo = Escala.apoio,
                )
            }
        }
    }
}
