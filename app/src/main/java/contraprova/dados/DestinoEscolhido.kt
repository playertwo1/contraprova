package contraprova.dados

import android.content.ContentResolver
import android.net.Uri
import android.provider.DocumentsContract
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.withContext

/**
 * Grava no arquivo escolhido no seletor do sistema. Se algo falha ou é cancelado, apaga só o que não serve:
 * o arquivo vazio que o seletor criou ou o que ficou pela metade. Um arquivo antigo que ainda não foi tocado fica.
 */
internal suspend fun gravarNoDestino(
    resolver: ContentResolver,
    uri: Uri,
    apagar: (Uri) -> Unit = { DocumentsContract.deleteDocument(resolver, it) },
    gerar: suspend () -> ByteArray,
) {
    var comecouAGravar = false
    try {
        val bytes = gerar()
        withContext(Dispatchers.IO) {
            // "wt" trunca: sem isso, substituir um arquivo maior deixa sobras do antigo no fim.
            val saida = resolver.openOutputStream(uri, "wt") ?: error("Não foi possível abrir o destino escolhido.")
            comecouAGravar = true
            saida.use { it.write(bytes) }
        }
    } catch (e: Throwable) {
        withContext(NonCancellable + Dispatchers.IO) {
            if (comecouAGravar) runCatching { apagar(uri) } else descartarDestinoVazio(resolver, uri, apagar)
        }
        throw e
    }
}

/** Apaga o arquivo recém-criado pelo seletor quando nada chegou a ser gravado nele. */
internal fun descartarDestinoVazio(
    resolver: ContentResolver,
    uri: Uri,
    apagar: (Uri) -> Unit = { DocumentsContract.deleteDocument(resolver, it) },
) {
    runCatching {
        val vazio = resolver.openInputStream(uri)?.use { it.read() == -1 } ?: false
        if (vazio) apagar(uri)
    }
}
