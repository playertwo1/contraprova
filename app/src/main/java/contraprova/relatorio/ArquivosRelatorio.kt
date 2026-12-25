package contraprova.relatorio

import android.content.ClipData
import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.core.content.FileProvider
import java.io.File
import java.io.FileOutputStream

/** Pasta exclusiva de temporários de compartilhamento dentro de `cacheDir` (C20.4). */
const val PASTA_TEMPORARIOS_RELATORIO = "relatorios"

/** Retenção padrão (24 h) para PDFs temporários compartilhados via `FileProvider`. */
const val RETENCAO_TEMPORARIOS_RELATORIO_MS = 24L * 60L * 60L * 1000L

/**
 * Remove arquivos temporários de relatórios em `cacheDir/relatorios/` cuja idade
 * seja igual ou superior a [idadeMaximaMs] em relação a [agoraMs].
 */
fun limparTemporariosRelatorio(
    cacheDir: File,
    idadeMaximaMs: Long = RETENCAO_TEMPORARIOS_RELATORIO_MS,
    agoraMs: Long = System.currentTimeMillis(),
) {
    val pasta = File(cacheDir, PASTA_TEMPORARIOS_RELATORIO)
    if (!pasta.exists()) return
    val limiteIdadeMs = idadeMaximaMs.coerceAtLeast(0L)
    pasta.listFiles()?.forEach { arquivo ->
        runCatching {
            val idadeMs = agoraMs - arquivo.lastModified()
            if (arquivo.isFile && idadeMs >= limiteIdadeMs) {
                arquivo.delete()
            }
        }
    }
}

/** Remove um arquivo temporário específico, ignorando se já não existir. */
fun apagarTemporarioRelatorio(arquivo: File?) {
    if (arquivo == null) return
    runCatching {
        if (arquivo.exists()) {
            arquivo.delete()
        }
    }
}

private fun gravarBytesEmArquivo(
    destino: File,
    bytesPdf: ByteArray,
) {
    FileOutputStream(destino).use { saida ->
        saida.write(bytesPdf)
        saida.flush()
    }
}

/**
 * Varre temporários expirados e grava [bytesPdf] em `cacheDir/relatorios/<nomeArquivo>`
 * para compartilhamento explícito. Se ocorrer falha de escrita, remove o arquivo parcial
 * antes de propagar a exceção.
 */
fun criarArquivoTemporarioRelatorio(
    cacheDir: File,
    nomeArquivo: String,
    bytesPdf: ByteArray,
    idadeMaximaMs: Long = RETENCAO_TEMPORARIOS_RELATORIO_MS,
    agoraMs: Long = System.currentTimeMillis(),
    gravar: (File, ByteArray) -> Unit = ::gravarBytesEmArquivo,
): File {
    limparTemporariosRelatorio(
        cacheDir = cacheDir,
        idadeMaximaMs = idadeMaximaMs,
        agoraMs = agoraMs,
    )
    val pasta = File(cacheDir, PASTA_TEMPORARIOS_RELATORIO)
    if (!pasta.exists() && !pasta.mkdirs()) {
        error("Não foi possível criar a pasta temporária de relatórios.")
    }
    val nomeSeguro = File(nomeArquivo).name.ifBlank { "contraprova-relatorio.pdf" }
    val destino = File(pasta, nomeSeguro)
    try {
        gravar(destino, bytesPdf)
        return destino
    } catch (erro: Exception) {
        apagarTemporarioRelatorio(destino)
        throw erro
    }
}

/** Cria o `Intent.ACTION_SEND` com URI do `FileProvider` e permissão somente-leitura. */
fun criarIntentCompartilharPdf(
    context: Context,
    arquivoPdf: File,
    tituloRelatorio: String,
): Intent {
    val autoridade = "${context.packageName}.fileprovider"
    val uri: Uri = FileProvider.getUriForFile(context, autoridade, arquivoPdf)
    val envio =
        Intent(Intent.ACTION_SEND).apply {
            type = "application/pdf"
            putExtra(Intent.EXTRA_STREAM, uri)
            putExtra(Intent.EXTRA_SUBJECT, tituloRelatorio)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            clipData = ClipData.newRawUri(tituloRelatorio, uri)
        }
    return Intent.createChooser(envio, "Compartilhar relatório")
}
