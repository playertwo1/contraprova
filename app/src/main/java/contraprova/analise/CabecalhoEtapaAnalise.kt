package contraprova.analise

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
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
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.path
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import contraprova.ui.Espacamento
import contraprova.ui.IconesContraprova

/** Metadados visuais e de acessibilidade para cada etapa do fluxo de análise. */
data class MetadadosEtapaAnalise(
    val rotulo: String,
    val progresso: Float,
    val porcentagem: Int,
    val permiteDossie: Boolean,
) {
    val descricaoProgresso: String get() = "Progresso da análise: $porcentagem por cento"
}

/** Mapeia as 5 etapas contínuas da análise (1/5 a 5/5). */
fun metadadosEtapaAnalise(etapa: Etapa): MetadadosEtapaAnalise =
    when (etapa) {
        Etapa.INVESTIGACAO -> MetadadosEtapaAnalise("1/5 · Investigar", 0.2f, 20, permiteDossie = true)
        Etapa.HIPOTESES -> MetadadosEtapaAnalise("2/5 · Hipóteses", 0.4f, 40, permiteDossie = true)
        Etapa.DECISAO -> MetadadosEtapaAnalise("3/5 · Decidir", 0.6f, 60, permiteDossie = true)
        Etapa.CONTRAPROVA -> MetadadosEtapaAnalise("4/5 · Contraprova", 0.8f, 80, permiteDossie = true)
        Etapa.RESULTADO, Etapa.CONCLUIDA ->
            MetadadosEtapaAnalise(
                "5/5 · Resultado",
                1.0f,
                100,
                permiteDossie = false,
            )
    }

/** Prioridade do botão Voltar nas telas de análise: fechar folha, cancelar IA ou navegar. */
enum class AcaoVoltarAnalise {
    FECHAR_FOLHA,
    CANCELAR_IA,
    ETAPA_HIPOTESES,
    ETAPA_INVESTIGACAO,
    IR_DOSSIE,
    IR_INICIO,
}

/** Resolve o comportamento unificado de voltar para todas as etapas do fluxo de análise. */
fun resolverVoltarAnalise(
    etapa: Etapa,
    folhaAberta: Boolean,
    iaAtiva: Boolean,
): AcaoVoltarAnalise =
    when {
        folhaAberta -> AcaoVoltarAnalise.FECHAR_FOLHA
        iaAtiva -> AcaoVoltarAnalise.CANCELAR_IA
        else ->
            when (etapa) {
                Etapa.DECISAO -> AcaoVoltarAnalise.ETAPA_HIPOTESES
                Etapa.HIPOTESES -> AcaoVoltarAnalise.ETAPA_INVESTIGACAO
                Etapa.INVESTIGACAO -> AcaoVoltarAnalise.IR_DOSSIE
                Etapa.CONTRAPROVA -> AcaoVoltarAnalise.IR_INICIO
                Etapa.RESULTADO, Etapa.CONCLUIDA -> AcaoVoltarAnalise.IR_DOSSIE
            }
    }

/** Cabeçalho compartilhado e fixo no topo para as 5 etapas da análise, com barra de progresso e acesso ao dossiê. */
@Composable
fun CabecalhoEtapaAnalise(
    etapa: Etapa,
    onVoltar: () -> Unit,
    modifier: Modifier = Modifier,
    subtitulo: String? = null,
    subtituloErro: Boolean = false,
    onAbrirDossie: (() -> Unit)? = null,
    rotuloVoltar: String? = null,
) {
    val meta = metadadosEtapaAnalise(etapa)
    Surface(
        modifier = modifier.fillMaxWidth(),
        color = MaterialTheme.colorScheme.surface,
        tonalElevation = 1.dp,
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            if (rotuloVoltar != null) {
                Column(
                    modifier =
                        Modifier
                            .fillMaxWidth()
                            .padding(horizontal = Espacamento.lg, vertical = Espacamento.sm),
                    verticalArrangement = Arrangement.spacedBy(Espacamento.xs),
                ) {
                    TextButton(
                        onClick = onVoltar,
                        contentPadding = PaddingValues(horizontal = 4.dp, vertical = 4.dp),
                    ) {
                        Text(rotuloVoltar)
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = meta.rotulo,
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.semantics { heading() },
                        )
                        if (subtitulo != null) {
                            Text(
                                text = subtitulo,
                                style = MaterialTheme.typography.labelSmall,
                                color = if (subtituloErro) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }
            } else {
                Row(
                    modifier =
                        Modifier
                            .fillMaxWidth()
                            .padding(horizontal = Espacamento.md, vertical = Espacamento.sm),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(Espacamento.sm),
                ) {
                    IconButton(onClick = onVoltar) {
                        Icon(
                            imageVector = IconesContraprova.Voltar,
                            contentDescription = "Voltar",
                            tint = MaterialTheme.colorScheme.onSurface,
                        )
                    }
                    Column(
                        modifier = Modifier.weight(1f),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        Text(
                            text = meta.rotulo,
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.semantics { heading() },
                        )
                        if (subtitulo != null) {
                            Text(
                                text = subtitulo,
                                style = MaterialTheme.typography.labelSmall,
                                color = if (subtituloErro) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                    if (meta.permiteDossie && onAbrirDossie != null) {
                        OutlinedButton(
                            onClick = onAbrirDossie,
                            shape = CircleShape,
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                            contentPadding =
                                PaddingValues(
                                    horizontal = Espacamento.md,
                                    vertical = 6.dp,
                                ),
                            modifier = Modifier.heightIn(min = 48.dp),
                        ) {
                            Icon(
                                imageVector = IconesContraprova.Documento,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(16.dp),
                            )
                            Spacer(Modifier.width(6.dp))
                            Text(
                                text = "Dossiê",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.primary,
                            )
                        }
                    } else {
                        Spacer(Modifier.size(48.dp))
                    }
                }
            }
            LinearProgressIndicator(
                progress = { meta.progresso },
                modifier =
                    Modifier
                        .fillMaxWidth()
                        .height(4.dp)
                        .semantics { contentDescription = meta.descricaoProgresso },
            )
        }
    }
}

internal val IconeCheckAnalise: ImageVector by lazy {
    ImageVector
        .Builder(
            name = "CheckAnalise",
            defaultWidth = 24.dp,
            defaultHeight = 24.dp,
            viewportWidth = 24f,
            viewportHeight = 24f,
        ).apply {
            path(fill = SolidColor(Color.Black)) {
                moveTo(9f, 16.17f)
                lineTo(4.83f, 12f)
                lineTo(3.41f, 13.41f)
                lineTo(9f, 19f)
                lineTo(21f, 7f)
                lineTo(19.59f, 5.59f)
                lineTo(9f, 16.17f)
                close()
            }
        }.build()
}
