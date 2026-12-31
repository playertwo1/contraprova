package contraprova.relatorio

import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.pdf.PdfRenderer
import android.net.Uri
import android.os.ParcelFileDescriptor
import androidx.activity.ComponentActivity
import androidx.activity.compose.LocalActivityResultRegistryOwner
import androidx.activity.result.ActivityResultRegistry
import androidx.activity.result.ActivityResultRegistryOwner
import androidx.activity.result.contract.ActivityResultContract
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.test.assertIsOff
import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isToggleable
import androidx.compose.ui.test.junit4.StateRestorationTester
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.core.app.ActivityOptionsCompat
import androidx.test.platform.app.InstrumentationRegistry
import contraprova.dados.ModoTema
import contraprova.ui.ContraprovaTema
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import java.io.File

/** PDF desenhado e reaberto pelo leitor do Android, e gravação no destino escolhido. Dados fictícios. */
class RelatorioPdfTest {
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()

    private val pasta = File(InstrumentationRegistry.getInstrumentation().targetContext.cacheDir, "teste-relatorio").apply { mkdirs() }

    /** Com `-e guardarPdf true`, os arquivos ficam para conferência visual. */
    @After
    fun limpar() {
        if (InstrumentationRegistry.getArguments().getString("guardarPdf") != "true") pasta.deleteRecursively()
    }

    @Test
    fun pdfAbreNoLeitorComAsPaginasAnunciadasSemPaginaVazia() {
        listOf(1, 8, 40).forEach { criterios ->
            val relatorio = relatorio(criterios)
            val arquivo = File(pasta, "relatorio-$criterios.pdf").apply { writeBytes(RenderizadorPdfAndroid.gerarBytes(relatorio)) }

            val paginas = abrirPaginas(arquivo)

            assertEquals(RenderizadorPdfAndroid.contarPaginas(relatorio, relatorio.secoesPadrao()), paginas.size)
            assertTrue("Página em branco", paginas.all(::temTinta))
        }
    }

    @Test
    fun salvarPorCimaDeArquivoMaiorNaoDeixaSobras() {
        val destino = File(pasta, "existente.pdf").apply { writeBytes(ByteArray(TAMANHO_ANTIGO) { 'x'.code.toByte() }) }
        abrirFolha(relatorio(3), Uri.fromFile(destino))

        compose.onNodeWithText("Salvar PDF").performClick()
        compose.waitUntil(10_000) { compose.onAllNodesWithText("PDF salvo localmente.").fetchSemanticsNodes().isNotEmpty() }

        assertTrue("Sobrou conteúdo antigo: ${destino.length()} bytes", destino.length() < TAMANHO_ANTIGO)
        assertTrue(abrirPaginas(destino).isNotEmpty())
    }

    @Test
    fun recriarATelaMantemAsSecoesEscolhidas() {
        val relatorio = relatorio(2)
        val restauracao = StateRestorationTester(compose)
        restauracao.setContent { ContraprovaTema(ModoTema.CLARO) { FolhaExportarRelatorio(relatorio, onDispensar = {}) } }
        val criterios = isToggleable() and hasText("Critérios")
        compose
            .onNode(criterios)
            .performScrollTo()
            .assertIsOn()
            .performClick()
        compose.onNode(criterios).assertIsOff()

        restauracao.emulateSavedInstanceStateRestore()

        compose.onNode(criterios).assertIsOff()
    }

    private fun abrirFolha(
        relatorio: RelatorioCoaching,
        destino: Uri,
    ) {
        val registro =
            object : ActivityResultRegistry() {
                override fun <I, O> onLaunch(
                    requestCode: Int,
                    contract: ActivityResultContract<I, O>,
                    input: I,
                    options: ActivityOptionsCompat?,
                ) {
                    dispatchResult(requestCode, destino)
                }
            }
        val dono =
            object : ActivityResultRegistryOwner {
                override val activityResultRegistry = registro
            }
        compose.setContent {
            CompositionLocalProvider(LocalActivityResultRegistryOwner provides dono) {
                ContraprovaTema(ModoTema.CLARO) { FolhaExportarRelatorio(relatorio, onDispensar = {}) }
            }
        }
    }

    private fun abrirPaginas(arquivo: File): List<Bitmap> =
        PdfRenderer(ParcelFileDescriptor.open(arquivo, ParcelFileDescriptor.MODE_READ_ONLY)).use { leitor ->
            (0 until leitor.pageCount).map { indice ->
                leitor.openPage(indice).use { pagina ->
                    Bitmap.createBitmap(pagina.width, pagina.height, Bitmap.Config.ARGB_8888).also {
                        it.eraseColor(Color.WHITE)
                        pagina.render(it, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
                    }
                }
            }
        }

    /** Só o corpo: cabeçalho e rodapé existem em toda página. */
    private fun temTinta(pagina: Bitmap): Boolean =
        (DimensoesA4.Y_INICIO_CORPO until DimensoesA4.Y_FIM_CORPO).any { y ->
            (0 until pagina.width step 2).any { x -> Color.red(pagina.getPixel(x, y)) < 128 }
        }

    private fun relatorio(criterios: Int): RelatorioCoaching =
        RelatorioCoaching(
            tipo = TipoRelatorio.SESSAO_CONVERSA,
            tituloDocumento = "Contraprova · Relatório de Sessão",
            tituloPrincipal = "Indústria e Comércio São João da Conceição Ltda (fictícia)",
            subtitulo = "Data: 31/12/2026 · Régua de conversa · Tentativa assistida",
            pontuacaoDestaque = "72/100",
            resumoCurto = "Resumo fictício.",
            nomeArquivoSugerido = "contraprova-conversa-teste.pdf",
            secoes = listOf(secaoResumo(), secaoCriterios(criterios)),
            geradoEm = 1_798_700_000_000,
        )

    private fun secaoResumo() =
        SecaoRelatorio(
            "resumo",
            "Resumo",
            true,
            listOf(
                BlocoRelatorio.CabecalhoSecao("Resumo e pontuação"),
                BlocoRelatorio.Paragrafo("Pontuação total: 72/100", destaque = true),
                BlocoRelatorio.Paragrafo("Você ouviu bem, mas não confirmou a exceção de prazo. À vista, a condição é outra."),
                BlocoRelatorio.ListaItens("Falas que sustentam o resumo", listOf("Você: “Qual é o prazo de que precisa?”")),
            ),
        )

    private fun secaoCriterios(quantos: Int) =
        SecaoRelatorio(
            "criterios",
            "Critérios",
            true,
            listOf(BlocoRelatorio.CabecalhoSecao("Critérios e falas citadas")) +
                List(quantos) {
                    BlocoRelatorio.BlocoCriterio(
                        nome = "Tratamento de objeções ${it + 1}",
                        notaTexto = "12/20",
                        justificativa = "Reconheceu a objeção, mas não verificou a razão. ".repeat(3),
                        citacoes = listOf("Você: “Entendo. Posso explicar a tarifa?”", "Cliente: “Já ouvi isso de outro gerente.”"),
                        detalhes = listOf("Pergunta alternativa" to "O que precisaria mudar para a proposta fazer sentido?"),
                    )
                },
        )

    private companion object {
        const val TAMANHO_ANTIGO = 3_000_000
    }
}
