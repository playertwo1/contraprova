package contraprova.lembretes

import android.Manifest
import android.app.Activity
import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.ContextWrapper
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.core.app.ActivityCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import contraprova.dados.ConfigApp
import java.time.ZonedDateTime
import java.util.concurrent.TimeUnit

fun criarCanalLembretes(context: Context) {
    val manager = context.getSystemService(NotificationManager::class.java) ?: return
    val canal =
        NotificationChannel(
            CANAL_LEMBRETES_ID,
            "Lembretes de prática e revisão",
            NotificationManager.IMPORTANCE_DEFAULT,
        ).apply {
            description =
                "Avisos diários quando houver revisões pendentes ou sessões restantes na meta semanal."
        }
    manager.createNotificationChannel(canal)
}

fun marcarPermissaoNotificacaoSolicitada(context: Context) {
    val prefs = context.getSharedPreferences(PREFS_LEMBRETES, Context.MODE_PRIVATE)
    registrarPermissaoNotificacaoSolicitada(prefs)
}

fun verificarStatusNotificacao(
    context: Context,
    activity: Activity? = context.encontrarActivity(),
): StatusNotificacaoSistema {
    val sdkInt = Build.VERSION.SDK_INT
    val prefs = context.getSharedPreferences(PREFS_LEMBRETES, Context.MODE_PRIVATE)
    val permissaoRuntimeConcedida =
        if (sdkInt >= Build.VERSION_CODES.TIRAMISU) {
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS,
            ) == PackageManager.PERMISSION_GRANTED
        } else {
            true
        }
    if (sdkInt >= Build.VERSION_CODES.TIRAMISU && permissaoRuntimeConcedida && !permissaoNotificacaoJaSolicitada(prefs)) {
        registrarPermissaoNotificacaoSolicitada(prefs)
    }
    val podePedirPermissaoRuntime =
        if (sdkInt >= Build.VERSION_CODES.TIRAMISU && !permissaoRuntimeConcedida) {
            val deveMostrarJustificativa =
                activity != null &&
                    ActivityCompat.shouldShowRequestPermissionRationale(
                        activity,
                        Manifest.permission.POST_NOTIFICATIONS,
                    )
            deveMostrarJustificativa || (activity != null && !permissaoNotificacaoJaSolicitada(prefs))
        } else {
            false
        }
    val notificacoesAppAtivas = NotificationManagerCompat.from(context).areNotificationsEnabled()
    val manager = context.getSystemService(NotificationManager::class.java)
    val canal = manager?.getNotificationChannel(CANAL_LEMBRETES_ID)
    val canalSilenciado = canal != null && canal.importance == NotificationManager.IMPORTANCE_NONE
    return avaliarStatusNotificacao(
        sdkInt = sdkInt,
        permissaoRuntimeConcedida = permissaoRuntimeConcedida,
        podePedirPermissaoRuntime = podePedirPermissaoRuntime,
        notificacoesAppAtivas = notificacoesAppAtivas,
        canalSilenciado = canalSilenciado,
    )
}

fun temPermissaoNotificacao(context: Context): Boolean = verificarStatusNotificacao(context, activity = null).podeNotificar

fun abrirConfiguracoesNotificacao(
    context: Context,
    status: StatusNotificacaoSistema,
): Boolean {
    val destinos = ordemDestinosConfiguracoesNotificacao(status)
    for (destino in destinos) {
        val intent = criarIntentConfiguracoes(context.packageName, destino)
        if (context !is Activity) {
            intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        if (intent.resolveActivity(context.packageManager) == null) continue
        try {
            context.startActivity(intent)
            return true
        } catch (_: ActivityNotFoundException) {
            // Tenta o próximo destino de fallback.
        }
    }
    return false
}

private fun criarIntentConfiguracoes(
    packageName: String,
    destino: AcaoConfiguracoesNotificacao,
): Intent =
    when (destino) {
        AcaoConfiguracoesNotificacao.CANAL ->
            Intent(Settings.ACTION_CHANNEL_NOTIFICATION_SETTINGS).apply {
                putExtra(Settings.EXTRA_APP_PACKAGE, packageName)
                putExtra(Settings.EXTRA_CHANNEL_ID, CANAL_LEMBRETES_ID)
            }
        AcaoConfiguracoesNotificacao.APP ->
            Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).apply {
                putExtra(Settings.EXTRA_APP_PACKAGE, packageName)
            }
        AcaoConfiguracoesNotificacao.DETALHES_APP ->
            Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
                data = Uri.fromParts("package", packageName, null)
            }
    }

private tailrec fun Context.encontrarActivity(): Activity? =
    when (this) {
        is Activity -> this
        is ContextWrapper -> baseContext.encontrarActivity()
        else -> null
    }

fun agendarLembreteDiario(
    context: Context,
    config: ConfigApp,
    agora: ZonedDateTime = ZonedDateTime.now(),
) {
    if (!config.lembretesAtivos || !temPermissaoNotificacao(context)) {
        cancelarLembreteDiario(context)
        return
    }
    criarCanalLembretes(context)
    val atrasoMs = calcularAtrasoInicialMs(agora, config.lembreteHora, config.lembreteMinuto)
    val requisicao =
        PeriodicWorkRequestBuilder<LembreteDiarioWorker>(24, TimeUnit.HOURS)
            .setInitialDelay(atrasoMs, TimeUnit.MILLISECONDS)
            .build()
    WorkManager
        .getInstance(context)
        .enqueueUniquePeriodicWork(
            TRABALHO_LEMBRETE_DIARIO,
            ExistingPeriodicWorkPolicy.CANCEL_AND_REENQUEUE,
            requisicao,
        )
}

fun cancelarLembreteDiario(context: Context) {
    WorkManager.getInstance(context).cancelUniqueWork(TRABALHO_LEMBRETE_DIARIO)
}

fun sincronizarLembretes(
    context: Context,
    config: ConfigApp,
) {
    if (config.lembretesAtivos && temPermissaoNotificacao(context)) {
        agendarLembreteDiario(context, config)
    } else {
        cancelarLembreteDiario(context)
    }
}
