package contraprova.lembretes

import android.Manifest
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import androidx.work.CoroutineWorker
import androidx.work.ListenableWorker
import androidx.work.WorkerParameters
import contraprova.Dependencias
import contraprova.MainActivity
import contraprova.android.R
import contraprova.dados.ConfigApp
import contraprova.dados.RegistroFalhas
import contraprova.progresso.META_SESSOES_SEMANA
import contraprova.progresso.ServicoProgresso
import kotlinx.coroutines.CancellationException
import java.time.LocalDate

/**
 * Consulta primeiro a contagem indexada de revisões pendentes, depois o resumo leve da sequência
 * e só lê as sessões da semana quando o lembrete de meta semanal está ativo e nenhum alerta
 * prioritário (revisões ou sequência em risco) disparou.
 */
internal suspend fun decidirLembreteDoDia(
    config: ConfigApp,
    progresso: ServicoProgresso,
    agoraMs: Long,
): ConteudoLembrete? {
    if (!config.lembretesAtivos) return null
    val pendentes = progresso.contarRevisoesPendentes(agoraMs)
    val minimoRevisoes = config.lembreteMinimoRevisoes.coerceAtLeast(1)
    if (pendentes >= minimoRevisoes) {
        return decidirLembrete(
            config = config,
            revisoesPendentes = pendentes,
            sessoesNaSemana = 0,
            metaSemanal = META_SESSOES_SEMANA,
        )
    }
    val sequencia = progresso.resumoSequencia(agoraMs)
    val sequenciaEmRisco = sequencia.diasConsecutivos > 0 && !sequencia.praticouHoje
    val sessoesNaSemana =
        if (!sequenciaEmRisco && config.lembreteMetaSemanal) {
            progresso.sessoesNaSemana(agoraMs)
        } else {
            0
        }
    return decidirLembrete(
        config = config,
        revisoesPendentes = pendentes,
        sessoesNaSemana = sessoesNaSemana,
        metaSemanal = META_SESSOES_SEMANA,
        diasConsecutivos = sequencia.diasConsecutivos,
        praticouHoje = sequencia.praticouHoje,
        protecaoPendenteHoje = sequencia.protecaoPendenteHoje,
    )
}

class LembreteDiarioWorker(
    context: Context,
    params: WorkerParameters,
) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result {
        val appContext = applicationContext
        val prefs = appContext.getSharedPreferences(PREFS_LEMBRETES, Context.MODE_PRIVATE)
        val hoje = LocalDate.now()
        return executarLembreteDiario(
            podeNotificar = { temPermissaoNotificacao(appContext) },
            cancelarTrabalho = { cancelarLembreteDiario(appContext) },
            carregarConfig = {
                Dependencias.inicializar(appContext)
                Dependencias.repositorioConfig.carregar()
            },
            jaNotificouHoje = { jaNotificouNoDia(prefs, hoje) },
            decidirConteudo = { config ->
                decidirLembreteDoDia(
                    config = config,
                    progresso = Dependencias.progresso,
                    agoraMs = System.currentTimeMillis(),
                )
            },
            prepararCanal = { criarCanalLembretes(appContext) },
            exibirNotificacao = { conteudo ->
                val intent =
                    Intent(appContext, MainActivity::class.java).apply {
                        flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
                        putExtra(EXTRA_DESTINO_NOTIFICACAO, conteudo.destino.rota.name)
                    }
                val pendingIntent =
                    PendingIntent.getActivity(
                        appContext,
                        NOTIFICACAO_LEMBRETE_ID,
                        intent,
                        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
                    )
                val notificacao =
                    NotificationCompat
                        .Builder(appContext, CANAL_LEMBRETES_ID)
                        .setSmallIcon(R.drawable.ic_launcher_monochrome)
                        .setContentTitle(conteudo.titulo)
                        .setContentText(conteudo.mensagem)
                        .setStyle(NotificationCompat.BigTextStyle().bigText(conteudo.mensagem))
                        .setPriority(NotificationCompat.PRIORITY_DEFAULT)
                        .setAutoCancel(true)
                        .setContentIntent(pendingIntent)
                        .build()

                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                    ContextCompat.checkSelfPermission(
                        appContext,
                        Manifest.permission.POST_NOTIFICATIONS,
                    ) != PackageManager.PERMISSION_GRANTED
                ) {
                    throw SecurityException("Permissão POST_NOTIFICATIONS ausente.")
                }
                NotificationManagerCompat.from(appContext).notify(NOTIFICACAO_LEMBRETE_ID, notificacao)
            },
            registrarNotificacaoHoje = { registrarNotificacaoNoDia(prefs, hoje) },
            registrarFalha = { erro -> RegistroFalhas.registrar("lembrete diário", erro) },
        )
    }
}

internal suspend fun executarLembreteDiario(
    podeNotificar: () -> Boolean,
    cancelarTrabalho: () -> Unit,
    carregarConfig: suspend () -> ConfigApp,
    jaNotificouHoje: () -> Boolean,
    decidirConteudo: suspend (ConfigApp) -> ConteudoLembrete?,
    prepararCanal: () -> Unit,
    exibirNotificacao: (ConteudoLembrete) -> Unit,
    registrarNotificacaoHoje: () -> Unit,
    registrarFalha: (Exception) -> Unit,
): ListenableWorker.Result =
    try {
        if (!podeNotificar()) {
            cancelarTrabalho()
            ListenableWorker.Result.success()
        } else {
            val config = carregarConfig()
            if (!config.lembretesAtivos) {
                cancelarTrabalho()
                ListenableWorker.Result.success()
            } else if (jaNotificouHoje()) {
                ListenableWorker.Result.success()
            } else {
                val conteudo = decidirConteudo(config)
                if (conteudo == null) {
                    ListenableWorker.Result.success()
                } else {
                    prepararCanal()
                    if (!podeNotificar()) {
                        cancelarTrabalho()
                        ListenableWorker.Result.success()
                    } else {
                        exibirNotificacao(conteudo)
                        registrarNotificacaoHoje()
                        ListenableWorker.Result.success()
                    }
                }
            }
        }
    } catch (cancelamento: CancellationException) {
        throw cancelamento
    } catch (_: SecurityException) {
        cancelarTrabalho()
        ListenableWorker.Result.success()
    } catch (erro: Exception) {
        registrarFalha(erro)
        ListenableWorker.Result.retry()
    }
