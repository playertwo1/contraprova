package contraprova.lembretes

import android.content.SharedPreferences
import contraprova.Rota
import contraprova.dados.ConfigApp
import contraprova.progresso.META_SESSOES_SEMANA
import java.time.Duration
import java.time.LocalDate
import java.time.ZonedDateTime
import java.util.Locale

const val TRABALHO_LEMBRETE_DIARIO = "contraprova_lembrete_diario"
const val CANAL_LEMBRETES_ID = "lembretes_pratica"
const val NOTIFICACAO_LEMBRETE_ID = 4101
const val EXTRA_DESTINO_NOTIFICACAO = "contraprova.destino_notificacao"

val MINIMO_REVISOES_OPCOES = listOf(1, 3, 5)

internal const val PREFS_LEMBRETES = "contraprova_lembretes"
private const val CHAVE_ULTIMO_DIA_NOTIFICADO = "ultimo_dia_notificado"

enum class DestinoLembrete(
    val rota: Rota,
) {
    REVISOES(Rota.REVISOES),
    INICIO(Rota.INICIO),
}

data class ConteudoLembrete(
    val titulo: String,
    val mensagem: String,
    val destino: DestinoLembrete,
)

/**
 * Calcula quantos milissegundos faltam até o próximo horário local preferido.
 * Se o horário de hoje já passou ou é exatamente igual a [agora], agenda para o dia seguinte.
 */
fun calcularAtrasoInicialMs(
    agora: ZonedDateTime,
    horaPreferida: Int,
    minutoPreferido: Int,
): Long {
    val hora = horaPreferida.coerceIn(0, 23)
    val minuto = minutoPreferido.coerceIn(0, 59)
    var alvo =
        agora
            .withHour(hora)
            .withMinute(minuto)
            .withSecond(0)
            .withNano(0)
    if (!alvo.isAfter(agora)) {
        alvo = alvo.plusDays(1)
    }
    return Duration.between(agora, alvo).toMillis().coerceAtLeast(0L)
}

/**
 * Decide qual notificação exibir no dia.
 * Revisões pendentes acima do limite têm prioridade sobre o lembrete da meta semanal.
 * Devolve nulo quando os lembretes estão desligados ou quando não há pendências.
 */
fun decidirLembrete(
    config: ConfigApp,
    revisoesPendentes: Int,
    sessoesNaSemana: Int,
    metaSemanal: Int = META_SESSOES_SEMANA,
): ConteudoLembrete? {
    if (!config.lembretesAtivos) return null
    val minimoRevisoes = config.lembreteMinimoRevisoes.coerceAtLeast(1)
    if (revisoesPendentes >= minimoRevisoes) {
        val mensagem =
            if (revisoesPendentes == 1) {
                "Você tem 1 revisão pendente para concluir."
            } else {
                "Você tem $revisoesPendentes revisões pendentes para concluir."
            }
        return ConteudoLembrete(
            titulo = "Hora de revisar",
            mensagem = mensagem,
            destino = DestinoLembrete.REVISOES,
        )
    }
    if (config.lembreteMetaSemanal && sessoesNaSemana < metaSemanal) {
        val restantes = metaSemanal - sessoesNaSemana
        val mensagem =
            if (restantes == 1) {
                "Falta 1 sessão para completar sua meta de $metaSemanal na semana."
            } else {
                "Faltam $restantes sessões para completar sua meta de $metaSemanal na semana."
            }
        return ConteudoLembrete(
            titulo = "Continue sua prática semanal",
            mensagem = mensagem,
            destino = DestinoLembrete.INICIO,
        )
    }
    return null
}

fun formatarHorarioLembrete(
    hora: Int,
    minuto: Int,
): String =
    String.format(
        Locale.ROOT,
        "%02d:%02d",
        hora.coerceIn(0, 23),
        minuto.coerceIn(0, 59),
    )

fun resolverDestinoNotificacao(valorExtra: String?): Rota? =
    when (valorExtra?.trim()) {
        Rota.REVISOES.name -> Rota.REVISOES
        Rota.INICIO.name -> Rota.INICIO
        else -> null
    }

internal fun jaNotificouNoDia(
    prefs: SharedPreferences,
    dia: LocalDate,
): Boolean = prefs.getString(CHAVE_ULTIMO_DIA_NOTIFICADO, null) == dia.toString()

internal fun registrarNotificacaoNoDia(
    prefs: SharedPreferences,
    dia: LocalDate,
) {
    prefs.edit().putString(CHAVE_ULTIMO_DIA_NOTIFICADO, dia.toString()).apply()
}
