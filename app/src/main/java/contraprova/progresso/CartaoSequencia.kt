package contraprova.progresso

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import contraprova.ui.CoresContraprova
import contraprova.ui.Escala
import contraprova.ui.LocalTintas
import contraprova.ui.Titulo
import java.time.DayOfWeek

@Composable
internal fun CartaoSequenciaPratica(
    sequencia: ResumoSequencia,
    modifier: Modifier = Modifier,
) {
    Column(modifier, Arrangement.spacedBy(8.dp)) {
        Titulo("Sequência de prática", estilo = Escala.titulo3)
        DiasDaSemana(sequencia)
        Text(textoDiasSeguidos(sequencia.diasConsecutivos), style = Escala.titulo3)
        Text("Melhor: ${textoQuantidadeDias(sequencia.melhorSequenciaDias)}", style = Escala.apoio)
        Text(textoStatusProtecaoSemanal(sequencia), style = Escala.apoio)
        Text(textoSemanasSeguidasNaMeta(sequencia.semanasConsecutivasNaMeta), style = Escala.apoio)
    }
}

@Composable
internal fun DiasDaSemana(sequencia: ResumoSequencia) {
    val tintas = LocalTintas.current
    val dias =
        sequencia.diasDaSemana.ifEmpty {
            DayOfWeek.entries.map { DiaSemanaSequencia(it, EstadoDiaSequencia.VAZIO) }
        }
    Row(Modifier.fillMaxWidth()) {
        dias.forEach { dia ->
            Column(
                Modifier.weight(1f).semantics { contentDescription = descricaoAcessivelDiaSequencia(dia) },
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Text(infoDia(dia.diaSemana).inicial, color = if (dia.ehHoje) tintas.tinta else tintas.tinta2, style = Escala.apoio)
                Box(
                    Modifier.size(26.dp).drawBehind {
                        when (dia.estado) {
                            EstadoDiaSequencia.PRATICADO -> {
                                val queda = Offset(size.width * 0.38f, size.height * 0.78f)
                                drawLine(tintas.azulTexto, Offset(size.width * 0.13f, size.height * 0.49f), queda, 2.dp.toPx())
                                drawLine(tintas.azulTexto, queda, Offset(size.width * 0.87f, size.height * 0.19f), 2.dp.toPx())
                            }
                            EstadoDiaSequencia.VAZIO -> drawCircle(tintas.tinta2, radius = 2.dp.toPx())
                            else -> drawLine(tintas.tinta2, Offset(size.width * 0.33f, center.y), Offset(size.width * 0.67f, center.y), 1.dp.toPx())
                        }
                    },
                )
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
): String = infoDia(dia).let { if (fontScale > 1.3f) it.inicial else it.sigla }

internal fun textoStatusProtecaoSemanal(sequencia: ResumoSequencia): String {
    val diaUsado = sequencia.diaProtecaoNaSemana
    val diaPendente = sequencia.diaProtecaoPendente
    return when {
        sequencia.protecaoPendenteHoje && diaPendente != null ->
            "Pratique hoje para ativar a proteção ${infoDia(diaPendente).de} · Proteção ainda disponível"
        sequencia.protecaoPendenteHoje ->
            "Pratique hoje para ativar a proteção semanal · Proteção ainda disponível"
        sequencia.protecaoUsadaNaSemana && diaUsado != null ->
            "Proteção semanal usada ${infoDia(diaUsado).na} · Nova proteção na segunda"
        sequencia.protecaoUsadaNaSemana ->
            "Proteção semanal usada · Nova proteção na segunda"
        else ->
            "Proteção semanal disponível · Protege 1 dia sem prática"
    }
}

private data class InfoDia(
    val inicial: String,
    val sigla: String,
    val nome: String,
    val na: String,
    val de: String,
)

private fun infoDia(dia: DayOfWeek): InfoDia =
    when (dia) {
        DayOfWeek.MONDAY -> InfoDia("S", "Seg", "Segunda-feira", "na segunda", "de segunda")
        DayOfWeek.TUESDAY -> InfoDia("T", "Ter", "Terça-feira", "na terça", "de terça")
        DayOfWeek.WEDNESDAY -> InfoDia("Q", "Qua", "Quarta-feira", "na quarta", "de quarta")
        DayOfWeek.THURSDAY -> InfoDia("Q", "Qui", "Quinta-feira", "na quinta", "de quinta")
        DayOfWeek.FRIDAY -> InfoDia("S", "Sex", "Sexta-feira", "na sexta", "de sexta")
        DayOfWeek.SATURDAY -> InfoDia("S", "Sáb", "Sábado", "no sábado", "de sábado")
        DayOfWeek.SUNDAY -> InfoDia("D", "Dom", "Domingo", "no domingo", "de domingo")
    }

private fun descricaoAcessivelDiaSequencia(dia: DiaSemanaSequencia): String {
    val status =
        when (dia.estado) {
            EstadoDiaSequencia.PRATICADO -> "praticado"
            EstadoDiaSequencia.PROTEGIDO -> "protegido pela proteção semanal"
            EstadoDiaSequencia.PROTECAO_PENDENTE -> "proteção semanal pendente — pratique hoje para proteger"
            EstadoDiaSequencia.VAZIO -> "sem prática"
        }
    return "${infoDia(dia.diaSemana).nome}: $status"
}
