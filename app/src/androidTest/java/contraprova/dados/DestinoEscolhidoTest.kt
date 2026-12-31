package contraprova.dados

import android.net.Uri
import androidx.test.platform.app.InstrumentationRegistry
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.io.IOException

/** O que acontece com o arquivo escolhido quando a exportação falha. Conteúdo fictício. */
class DestinoEscolhidoTest {
    private val contexto = InstrumentationRegistry.getInstrumentation().targetContext
    private val arquivo = File.createTempFile("destino-ficticio", ".json", contexto.cacheDir)
    private val apagar: (Uri) -> Unit = { File(it.path!!).delete() }

    @After fun limpar() {
        arquivo.delete()
    }

    @Test fun gravacaoSubstituiTodoOConteudoAntigo() {
        arquivo.writeText("antigo ".repeat(1_000))

        gravar { "novo".encodeToByteArray() }

        assertEquals("novo", arquivo.readText())
    }

    @Test fun falhaAntesDeGravarPreservaOArquivoAntigo() {
        arquivo.writeText("backup antigo")

        val falha = runCatching { gravar { throw IOException("falha fictícia") } }

        assertTrue(falha.exceptionOrNull() is IOException)
        assertEquals("backup antigo", arquivo.readText())
    }

    @Test fun falhaOuCancelamentoAntesDeGravarApagaOArquivoVazioDoSeletor() {
        listOf(IOException("falha fictícia"), CancellationException("cancelamento fictício")).forEach { causa ->
            arquivo.writeText("")

            assertTrue(runCatching { gravar { throw causa } }.isFailure)

            assertFalse("Sobrou arquivo vazio após ${causa::class.simpleName}", arquivo.exists())
        }
    }

    private fun gravar(gerar: suspend () -> ByteArray) = runBlocking { gravarNoDestino(contexto.contentResolver, Uri.fromFile(arquivo), apagar, gerar) }
}
