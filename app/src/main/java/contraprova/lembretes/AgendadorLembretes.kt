package contraprova.lembretes

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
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

fun temPermissaoNotificacao(context: Context): Boolean =
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
        ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.POST_NOTIFICATIONS,
        ) == PackageManager.PERMISSION_GRANTED
    } else {
        true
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
