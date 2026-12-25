package contraprova.relatorio

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test
import java.io.File
import java.io.IOException
import java.nio.file.Files

class ArquivosRelatorioTest {
    private val agoraMs = 1_766_500_000_000L

    @Test
    fun limparTemporariosPreservaArquivosRecentesERemoveExpirados() {
        val cacheRaiz = Files.createTempDirectory("contraprova-arquivos-test").toFile()
        try {
            val pasta = File(cacheRaiz, PASTA_TEMPORARIOS_RELATORIO).apply { mkdirs() }
            val recente =
                File(pasta, "recente.pdf").apply {
                    writeBytes("%PDF-recente".toByteArray())
                    setLastModified(agoraMs - RETENCAO_TEMPORARIOS_RELATORIO_MS + 60_000L)
                }
            val noLimite =
                File(pasta, "no-limite.pdf").apply {
                    writeBytes("%PDF-limite".toByteArray())
                    setLastModified(agoraMs - RETENCAO_TEMPORARIOS_RELATORIO_MS)
                }
            val antigo =
                File(pasta, "antigo.pdf").apply {
                    writeBytes("%PDF-antigo".toByteArray())
                    setLastModified(agoraMs - RETENCAO_TEMPORARIOS_RELATORIO_MS - 3_600_000L)
                }

            limparTemporariosRelatorio(cacheDir = cacheRaiz, agoraMs = agoraMs)

            assertTrue("Arquivo recente deve permanecer no cache", recente.exists())
            assertFalse("Arquivo no limite exato da retenção deve ser removido", noLimite.exists())
            assertFalse("Arquivo expirado deve ser removido", antigo.exists())
        } finally {
            cacheRaiz.deleteRecursively()
        }
    }

    @Test
    fun criarArquivoTemporarioVarreExpiradosMantendoRecentesAntesDeGravar() {
        val cacheRaiz = Files.createTempDirectory("contraprova-arquivos-sweep-test").toFile()
        try {
            val pasta = File(cacheRaiz, PASTA_TEMPORARIOS_RELATORIO).apply { mkdirs() }
            val recente =
                File(pasta, "recente.pdf").apply {
                    writeBytes("%PDF-recente".toByteArray())
                    setLastModified(agoraMs - 1_000L)
                }
            val expirado =
                File(pasta, "expirado.pdf").apply {
                    writeBytes("%PDF-expirado".toByteArray())
                    setLastModified(agoraMs - RETENCAO_TEMPORARIOS_RELATORIO_MS - 1_000L)
                }
            val conteudoNovo = "%PDF-1.4 novo".toByteArray()

            val novo =
                criarArquivoTemporarioRelatorio(
                    cacheDir = cacheRaiz,
                    nomeArquivo = "novo.pdf",
                    bytesPdf = conteudoNovo,
                    agoraMs = agoraMs,
                )

            assertTrue("Novo PDF deve existir", novo.exists())
            assertArrayEquals(conteudoNovo, novo.readBytes())
            assertTrue("PDF recente anterior deve continuar disponível", recente.exists())
            assertFalse("PDF expirado deve ser removido antes da nova gravação", expirado.exists())
        } finally {
            cacheRaiz.deleteRecursively()
        }
    }

    @Test
    fun falhaDeEscritaParcialRemoveArquivoDestinoEPropagaExcecao() {
        val cacheRaiz = Files.createTempDirectory("contraprova-arquivos-falha-test").toFile()
        try {
            val destinoEsperado = File(File(cacheRaiz, PASTA_TEMPORARIOS_RELATORIO), "parcial.pdf")
            try {
                criarArquivoTemporarioRelatorio(
                    cacheDir = cacheRaiz,
                    nomeArquivo = "parcial.pdf",
                    bytesPdf = "%PDF-1.4".toByteArray(),
                    agoraMs = agoraMs,
                    gravar = { destino, _ ->
                        destino.writeBytes("%PDF-parcial".toByteArray())
                        assertTrue("Arquivo parcial deveria existir antes da falha", destino.exists())
                        throw IOException("Falha simulada durante escrita do PDF")
                    },
                )
                fail("Esperava IOException ao falhar a escrita parcial")
            } catch (erro: IOException) {
                assertTrue(erro.message.orEmpty().contains("Falha simulada"))
            }

            assertFalse(
                "Arquivo parcial deve ser removido quando a escrita falha",
                destinoEsperado.exists(),
            )
        } finally {
            cacheRaiz.deleteRecursively()
        }
    }
}
