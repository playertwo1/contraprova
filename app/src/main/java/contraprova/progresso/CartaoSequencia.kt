package contraprova.progresso

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import contraprova.ui.CoresContraprova
import contraprova.ui.IconesContraprova
import contraprova.ui.LocalCoresContraprova
import contraprova.ui.Raios
import java.time.DayOfWeek

@Composable
internal fun CartaoSequenciaPratica(
    sequencia: ResumoSequencia,
    modifier: Modifier = Modifier,
) {
    val cores = LocalCoresContraprova.current
    val diasExibidos =
        sequencia.diasDaSemana.ifEmpty {
            DayOfWeek.entries.map { DiaSemanaSequencia(it, EstadoDiaSequencia.VAZIO) }
        }
    val textoDias = textoDiasSeguidos(sequencia.diasConsecutivos)
    val textoMelhor = "Melhor: ${textoQuantidadeDias(sequencia.melhorSequenciaDias)}"
    val textoProtecao = textoStatusProtecaoSemanal(sequencia)
    val textoSemanas = textoSemanasSeguidasNaMeta(sequencia.semanasConsecutivasNaMeta)

    OutlinedCard(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(Raios.padrao),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        colors = CardDefaults.outlinedCardColors(containerColor = MaterialTheme.colorScheme.surface),
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Text(
                text = "Sequência de prática",
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.semantics { heading() },
            )
            Row(
                modifier =
                    Modifier
                        .fillMaxWidth()
                        .semantics(mergeDescendants = true) {
                            contentDescription = "Sequência atual: $textoDias. $textoMelhor."
                        },
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Row(
                    modifier = Modifier.weight(1f),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Icon(
                        imageVector = IconesContraprova.Chama,
                        contentDescription = null,
                        tint =
                            if (sequencia.diasConsecutivos > 0) {
                                cores.onSuccessContainer
                            } else {
                                MaterialTheme.colorScheme.onSurfaceVariant
                            },
                        modifier = Modifier.size(28.dp),
                    )
                    Text(
                        text = textoDias,
                        style = MaterialTheme.typography.headlineSmall,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                }
                Text(
                    text = textoMelhor,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            val fontScale = LocalDensity.current.fontScale
            val (fundoPraticado, iconePraticado) = coresDiaPraticado(cores)
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                diasExibidos.forEach { dia ->
                    val rotulo = rotuloDiaSemana(dia.diaSemana, fontScale)
                    val descricaoDia = descricaoAcessivelDiaSequencia(dia)
                    Column(
                        modifier =
                            Modifier
                                .weight(1f)
                                .semantics(mergeDescendants = true) {
                                    contentDescription = descricaoDia
                                },
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        val fundo =
                            when (dia.estado) {
                                EstadoDiaSequencia.PRATICADO -> fundoPraticado
                                EstadoDiaSequencia.PROTEGIDO -> cores.warningContainer
                                EstadoDiaSequencia.PROTECAO_PENDENTE -> MaterialTheme.colorScheme.surface
                                EstadoDiaSequencia.VAZIO -> MaterialTheme.colorScheme.surface
                            }
                        val borda =
                            when (dia.estado) {
                                EstadoDiaSequencia.PRATICADO -> null
                                EstadoDiaSequencia.PROTEGIDO -> BorderStroke(1.dp, cores.warning)
                                EstadoDiaSequencia.PROTECAO_PENDENTE -> null
                                EstadoDiaSequencia.VAZIO ->
                                    BorderStroke(
                                        width = if (dia.ehHoje) 1.5.dp else 1.dp,
                                        color =
                                            if (dia.ehHoje) {
                                                MaterialTheme.colorScheme.primary
                                            } else {
                                                MaterialTheme.colorScheme.outlineVariant
                                            },
                                    )
                            }
                        Box(
                            modifier =
                                Modifier
                                    .size(36.dp)
                                    .clip(CircleShape)
                                    .background(fundo)
                                    .then(
                                        when {
                                            dia.estado == EstadoDiaSequencia.PROTECAO_PENDENTE ->
                                                Modifier.drawBehind {
                                                    val espessura = 2.dp.toPx()
                                                    drawCircle(
                                                        color = cores.warning,
                                                        radius = (size.minDimension - espessura) / 2f,
                                                        style =
                                                            Stroke(
                                                                width = espessura,
                                                                pathEffect =
                                                                    PathEffect.dashPathEffect(
                                                                        floatArrayOf(5.dp.toPx(), 4.dp.toPx()),
                                                                        0f,
                                                                    ),
                                                            ),
                                                    )
                                                }
                                            borda != null -> Modifier.border(borda, CircleShape)
                                            else -> Modifier
                                        },
                                    ),
                            contentAlignment = Alignment.Center,
                        ) {
                            when (dia.estado) {
                                EstadoDiaSequencia.PRATICADO -> {
                                    Icon(
                                        imageVector = IconesContraprova.Check,
                                        contentDescription = null,
                                        tint = iconePraticado,
                                        modifier = Modifier.size(18.dp),
                                    )
                                }
                                EstadoDiaSequencia.PROTEGIDO -> {
                                    Icon(
                                        imageVector = IconesContraprova.FlocoNeve,
                                        contentDescription = null,
                                        tint = cores.onWarningContainer,
                                        modifier = Modifier.size(18.dp),
                                    )
                                }
                                EstadoDiaSequencia.PROTECAO_PENDENTE -> {
                                    Icon(
                                        imageVector = IconesContraprova.Escudo,
                                        contentDescription = null,
                                        tint = cores.warning,
                                        modifier = Modifier.size(18.dp),
                                    )
                                }
                                EstadoDiaSequencia.VAZIO -> Unit
                            }
                        }
                        Text(
                            text = rotulo,
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = if (dia.ehHoje) FontWeight.Bold else FontWeight.Medium,
                            maxLines = 1,
                            softWrap = false,
                            overflow = TextOverflow.Clip,
                            color =
                                when {
                                    dia.estado == EstadoDiaSequencia.PROTECAO_PENDENTE -> cores.warning
                                    dia.ehHoje -> MaterialTheme.colorScheme.primary
                                    else -> MaterialTheme.colorScheme.onSurfaceVariant
                                },
                        )
                    }
                }
            }
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                val bannerAviso = sequencia.protecaoUsadaNaSemana || sequencia.protecaoPendenteHoje
                val fundoBanner = if (bannerAviso) cores.warningContainer else cores.successContainer
                val bordaBanner = if (bannerAviso) cores.warning.copy(alpha = 0.6f) else cores.success.copy(alpha = 0.4f)
                val corTextoBanner = if (bannerAviso) cores.onWarningContainer else cores.onSuccessContainer
                Row(
                    modifier =
                        Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(Raios.sm))
                            .background(fundoBanner)
                            .border(BorderStroke(1.dp, bordaBanner), RoundedCornerShape(Raios.sm))
                            .padding(horizontal = 12.dp, vertical = 8.dp)
                            .semantics(mergeDescendants = true) {
                                contentDescription = textoProtecao
                            },
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Icon(
                        imageVector = IconesContraprova.Escudo,
                        contentDescription = null,
                        tint = corTextoBanner,
                        modifier = Modifier.size(16.dp),
                    )
                    Text(
                        text = textoProtecao,
                        style = MaterialTheme.typography.bodySmall,
                        color = corTextoBanner,
                    )
                }
                Row(
                    modifier =
                        Modifier
                            .fillMaxWidth()
                            .semantics(mergeDescendants = true) {
                                contentDescription = textoSemanas
                            },
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Icon(
                        imageVector = IconesContraprova.SeloVerificado,
                        contentDescription = null,
                        tint =
                            if (sequencia.semanasConsecutivasNaMeta > 0) {
                                cores.onSuccessContainer
                            } else {
                                MaterialTheme.colorScheme.onSurfaceVariant
                            },
                        modifier = Modifier.size(16.dp),
                    )
                    Text(
                        text = textoSemanas,
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
    }
}

internal fun textoDiasSeguidos(dias: Int): String =
    when (dias) {
        1 -> "1 dia seguido"
        else -> "$dias dias seguidos"
    }

private fun textoQuantidadeDias(dias: Int): String =
    when (dias) {
        1 -> "1 dia"
        else -> "$dias dias"
    }

internal fun textoSemanasSeguidasNaMeta(semanas: Int): String =
    when (semanas) {
        1 -> "1 semana seguida na meta"
        else -> "$semanas semanas seguidas na meta"
    }

internal fun coresDiaPraticado(cores: CoresContraprova): Pair<Color, Color> = cores.success to cores.onSuccess

internal fun rotuloDiaSemana(
    dia: DayOfWeek,
    fontScale: Float,
): String = if (fontScale > 1.3f) inicialDiaSemana(dia) else siglaDiaSemana(dia)

internal fun textoStatusProtecaoSemanal(sequencia: ResumoSequencia): String {
    val diaUsado = sequencia.diaProtecaoNaSemana
    val diaPendente = sequencia.diaProtecaoPendente
    return when {
        sequencia.protecaoPendenteHoje && diaPendente != null ->
            "Pratique hoje para ativar a proteção ${preposicaoDeDiaSemana(diaPendente)} · Proteção ainda disponível"
        sequencia.protecaoPendenteHoje ->
            "Pratique hoje para ativar a proteção semanal · Proteção ainda disponível"
        sequencia.protecaoUsadaNaSemana && diaUsado != null ->
            "Proteção semanal usada ${preposicaoDiaSemana(diaUsado)} · Nova proteção na segunda"
        sequencia.protecaoUsadaNaSemana ->
            "Proteção semanal usada · Nova proteção na segunda"
        else ->
            "Proteção semanal disponível · Protege 1 dia sem prática"
    }
}

private fun inicialDiaSemana(dia: DayOfWeek): String =
    when (dia) {
        DayOfWeek.MONDAY -> "S"
        DayOfWeek.TUESDAY -> "T"
        DayOfWeek.WEDNESDAY -> "Q"
        DayOfWeek.THURSDAY -> "Q"
        DayOfWeek.FRIDAY -> "S"
        DayOfWeek.SATURDAY -> "S"
        DayOfWeek.SUNDAY -> "D"
    }

private fun siglaDiaSemana(dia: DayOfWeek): String =
    when (dia) {
        DayOfWeek.MONDAY -> "Seg"
        DayOfWeek.TUESDAY -> "Ter"
        DayOfWeek.WEDNESDAY -> "Qua"
        DayOfWeek.THURSDAY -> "Qui"
        DayOfWeek.FRIDAY -> "Sex"
        DayOfWeek.SATURDAY -> "Sáb"
        DayOfWeek.SUNDAY -> "Dom"
    }

private fun nomeDiaSemana(dia: DayOfWeek): String =
    when (dia) {
        DayOfWeek.MONDAY -> "Segunda-feira"
        DayOfWeek.TUESDAY -> "Terça-feira"
        DayOfWeek.WEDNESDAY -> "Quarta-feira"
        DayOfWeek.THURSDAY -> "Quinta-feira"
        DayOfWeek.FRIDAY -> "Sexta-feira"
        DayOfWeek.SATURDAY -> "Sábado"
        DayOfWeek.SUNDAY -> "Domingo"
    }

private fun preposicaoDiaSemana(dia: DayOfWeek): String =
    when (dia) {
        DayOfWeek.MONDAY -> "na segunda"
        DayOfWeek.TUESDAY -> "na terça"
        DayOfWeek.WEDNESDAY -> "na quarta"
        DayOfWeek.THURSDAY -> "na quinta"
        DayOfWeek.FRIDAY -> "na sexta"
        DayOfWeek.SATURDAY -> "no sábado"
        DayOfWeek.SUNDAY -> "no domingo"
    }

private fun preposicaoDeDiaSemana(dia: DayOfWeek): String =
    when (dia) {
        DayOfWeek.MONDAY -> "de segunda"
        DayOfWeek.TUESDAY -> "de terça"
        DayOfWeek.WEDNESDAY -> "de quarta"
        DayOfWeek.THURSDAY -> "de quinta"
        DayOfWeek.FRIDAY -> "de sexta"
        DayOfWeek.SATURDAY -> "de sábado"
        DayOfWeek.SUNDAY -> "de domingo"
    }

private fun descricaoAcessivelDiaSequencia(dia: DiaSemanaSequencia): String {
    val status =
        when (dia.estado) {
            EstadoDiaSequencia.PRATICADO -> "praticado"
            EstadoDiaSequencia.PROTEGIDO -> "protegido pela proteção semanal"
            EstadoDiaSequencia.PROTECAO_PENDENTE -> "proteção semanal pendente — pratique hoje para proteger"
            EstadoDiaSequencia.VAZIO -> "sem prática"
        }
    return "${nomeDiaSemana(dia.diaSemana)}: $status"
}
