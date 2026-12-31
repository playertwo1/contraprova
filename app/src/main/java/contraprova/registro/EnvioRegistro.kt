package contraprova.registro

import android.content.ClipData
import android.content.Context
import android.content.Intent
import android.os.Build
import androidx.core.content.FileProvider
import contraprova.android.BuildConfig
import contraprova.dados.RegistroFalhas
import contraprova.relatorio.criarArquivoTemporarioRelatorio
import java.io.File
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.concurrent.Executors

fun aparelhoAtual() = AparelhoRegistro(BuildConfig.VERSION_NAME, BuildConfig.VERSION_CODE, Build.VERSION.SDK_INT, Build.MODEL.orEmpty())

/** Abre o registro do processo e passa a ouvir falhas e quedas. Chame uma vez. */
internal fun iniciarRegistroUso(context: Context): RegistroUso {
    val executor = Executors.newSingleThreadExecutor { tarefa -> Thread(tarefa, "registro-uso").apply { isDaemon = true } }
    val registro = RegistroUso(File(context.filesDir, "registro-uso"), executor)
    RegistroFalhas.ouvinte = { operacao, tipo ->
        registro.registrar(TipoEventoUso.FALHA, mapOf("operacao" to operacao, "tipo" to tipo))
    }
    val anterior = Thread.getDefaultUncaughtExceptionHandler()
    Thread.setDefaultUncaughtExceptionHandler { thread, causa ->
        runCatching { registro.registrarQueda(causa) }
        anterior?.uncaughtException(thread, causa)
    }
    val aparelho = aparelhoAtual()
    registro.registrar(TipoEventoUso.APP_ABERTO, mapOf("versao" to aparelho.versaoApp, "build" to "${aparelho.build}"))
    return registro
}

/** Grava o arquivo temporário do envio, que some sozinho depois de um dia. Escreve no disco: chame fora da thread principal. */
internal fun gravarPacoteParaEnvio(
    cacheDir: File,
    pacote: PacoteRegistro,
    fuso: ZoneId = ZoneId.systemDefault(),
): File {
    val data = DateTimeFormatter.ofPattern("yyyy-MM-dd-HHmm").withZone(fuso).format(Instant.ofEpochMilli(pacote.geradoEm))
    return criarArquivoTemporarioRelatorio(cacheDir, "contraprova-registro-$data.json", codificarPacote(pacote).encodeToByteArray())
}

internal fun intentEnviarRegistro(
    context: Context,
    arquivo: File,
): Intent {
    val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", arquivo)
    val envio =
        Intent(Intent.ACTION_SEND).apply {
            type = "application/json"
            putExtra(Intent.EXTRA_STREAM, uri)
            putExtra(Intent.EXTRA_SUBJECT, "Registro de uso do Contraprova")
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            clipData = ClipData.newRawUri("Registro de uso", uri)
        }
    return Intent.createChooser(envio, "Enviar registro")
}
