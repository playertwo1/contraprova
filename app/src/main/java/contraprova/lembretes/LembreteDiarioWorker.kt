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
 * Consulta primeiro a contagem indexada de revisões pendentes e só lê as sessões da semana
 * quando o lembrete de meta semanal está ativo e as revisões não atingem o limite configurado.
 */
internal suspend fun decidirLembreteDoDia(
    config: ConfigApp,
    progresso: ServicoProgresso,
    agoraMs: Long,
): ConteudoLembrete? {
    if (!config.lembretesAtivos) return null
    val pendentes = progresso.contarRevisoesPendentes(agoraMs)
    val minimoRevisoes = config.lembreteMinimoRevisoes.coerceAtLeast(1)
    val sessoesNaSemana =
        if (config.lembreteMetaSemanal && pendentes < minimoRevisoes) {
            progresso.sessoesNaSemana(agoraMs)
        } else {
            0
        }
    return decidirLembrete(
        config = config,
        revisoesPendentes = pendentes,
        sessoesNaSemana = sessoesNaSemana,
        metaSemanal = META_SESSOES_SEMANA,
    )
}

class LembreteDiarioWorker(
    context: Context,
    params: WorkerParameters,
) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result {
        return try {
            val appContext = applicationContext
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                ContextCompat.checkSelfPermission(
                    appContext,
                    Manifest.permission.POST_NOTIFICATIONS,
                ) != PackageManager.PERMISSION_GRANTED
            ) {
                return Result.success()
            }

            Dependencias.inicializar(appContext)
            val config = Dependencias.repositorioConfig.carregar()
            if (!config.lembretesAtivos) return Result.success()

            val prefs = appContext.getSharedPreferences(PREFS_LEMBRETES, Context.MODE_PRIVATE)
            val hoje = LocalDate.now()
            if (jaNotificouNoDia(prefs, hoje)) return Result.success()

            val agoraMs = System.currentTimeMillis()
            val conteudo =
                decidirLembreteDoDia(
                    config = config,
                    progresso = Dependencias.progresso,
                    agoraMs = agoraMs,
                ) ?: return Result.success()

            criarCanalLembretes(appContext)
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

            NotificationManagerCompat.from(appContext).notify(NOTIFICACAO_LEMBRETE_ID, notificacao)
            registrarNotificacaoNoDia(prefs, hoje)
            Result.success()
        } catch (cancelamento: CancellationException) {
            throw cancelamento
        } catch (_: SecurityException) {
            Result.success()
        } catch (erro: Exception) {
            RegistroFalhas.registrar("lembrete diário", erro)
            Result.retry()
        }
    }
}
