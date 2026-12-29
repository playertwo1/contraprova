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
private const val CHAVE_PERMISSAO_NOTIFICACAO_SOLICITADA = "permissao_notificacao_solicitada"
private const val API_NOTIFICACOES_RUNTIME = 33

enum class StatusNotificacaoSistema {
    AUTORIZADA,
    SOLICITAR_PERMISSAO,
    BLOQUEADA_APP,
    CANAL_SILENCIADO,
    ;

    val podeNotificar: Boolean
        get() = this == AUTORIZADA

    val bloqueadaNoSistema: Boolean
        get() = this == BLOQUEADA_APP || this == CANAL_SILENCIADO
}

enum class AcaoConfiguracoesNotificacao {
    CANAL,
    APP,
    DETALHES_APP,
}

/**
 * Classifica o estado real de entrega de notificações no Android (API 26–35)
 * combinando permissão em tempo de execução (API 33+), bloqueio do app e silenciamento do canal.
 */
fun avaliarStatusNotificacao(
    sdkInt: Int,
    permissaoRuntimeConcedida: Boolean,
    podePedirPermissaoRuntime: Boolean,
    notificacoesAppAtivas: Boolean,
    canalSilenciado: Boolean,
): StatusNotificacaoSistema {
    if (sdkInt >= API_NOTIFICACOES_RUNTIME && !permissaoRuntimeConcedida) {
        return if (podePedirPermissaoRuntime) {
            StatusNotificacaoSistema.SOLICITAR_PERMISSAO
        } else {
            StatusNotificacaoSistema.BLOQUEADA_APP
        }
    }
    if (!notificacoesAppAtivas) {
        return StatusNotificacaoSistema.BLOQUEADA_APP
    }
    if (canalSilenciado) {
        return StatusNotificacaoSistema.CANAL_SILENCIADO
    }
    return StatusNotificacaoSistema.AUTORIZADA
}

fun ordemDestinosConfiguracoesNotificacao(
    status: StatusNotificacaoSistema,
): List<AcaoConfiguracoesNotificacao> =
    when (status) {
        StatusNotificacaoSistema.CANAL_SILENCIADO ->
            listOf(
                AcaoConfiguracoesNotificacao.CANAL,
                AcaoConfiguracoesNotificacao.APP,
                AcaoConfiguracoesNotificacao.DETALHES_APP,
            )
        else ->
            listOf(
                AcaoConfiguracoesNotificacao.APP,
                AcaoConfiguracoesNotificacao.DETALHES_APP,
            )
    }

fun formatarResumoAgendamentoLembrete(config: ConfigApp): String {
    val horario = formatarHorarioLembrete(config.lembreteHora, config.lembreteMinuto)
    val minimo = config.lembreteMinimoRevisoes.coerceAtLeast(1)
    val revisoes = if (minimo == 1) "1 revisão" else "$minimo revisões"
    val partes =
        buildList {
            add(horario)
            add(revisoes)
            if (config.lembreteMetaSemanal) add("Meta semanal")
        }
    return "Agendamento salvo: ${partes.joinToString(" · ")}"
}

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
 * Prioridade: revisões pendentes acima do limite > sequência ativa em risco hoje > meta semanal.
 * Devolve nulo quando os lembretes estão desligados ou quando não há pendências.
 */
fun decidirLembrete(
    config: ConfigApp,
    revisoesPendentes: Int,
    sessoesNaSemana: Int,
    metaSemanal: Int = META_SESSOES_SEMANA,
    diasConsecutivos: Int = 0,
    praticouHoje: Boolean = false,
    protecaoPendenteHoje: Boolean = false,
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
    if (diasConsecutivos > 0 && !praticouHoje) {
        if (protecaoPendenteHoje) {
            val mensagem =
                if (diasConsecutivos == 1) {
                    "Pratique hoje para ativar a proteção semanal de ontem e manter seu 1 dia seguido."
                } else {
                    "Pratique hoje para ativar a proteção semanal de ontem e manter sua sequência de $diasConsecutivos dias seguidos."
                }
            return ConteudoLembrete(
                titulo = "Proteja sua sequência hoje",
                mensagem = mensagem,
                destino = DestinoLembrete.INICIO,
            )
        }
        val mensagem =
            if (diasConsecutivos == 1) {
                "Você está há 1 dia seguido praticando. Faça uma sessão hoje para manter sua sequência."
            } else {
                "Você está há $diasConsecutivos dias seguidos praticando. Faça uma sessão hoje para manter sua sequência."
            }
        return ConteudoLembrete(
            titulo = "Sua sequência está em risco",
            mensagem = mensagem,
            destino = DestinoLembrete.INICIO,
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

internal fun permissaoNotificacaoJaSolicitada(prefs: SharedPreferences): Boolean = prefs.getBoolean(CHAVE_PERMISSAO_NOTIFICACAO_SOLICITADA, false)

internal fun registrarPermissaoNotificacaoSolicitada(prefs: SharedPreferences) {
    prefs.edit().putBoolean(CHAVE_PERMISSAO_NOTIFICACAO_SOLICITADA, true).apply()
}
