package contraprova.relatorio

import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint
import androidx.compose.ui.graphics.toArgb
import contraprova.ui.TintasClaras
import java.io.ByteArrayOutputStream
import java.io.OutputStream

/**
 * Renderiza [RelatorioCoaching] para PDF A4 multipágina usando exclusivamente
 * `android.graphics.pdf.PdfDocument` e `android.text.StaticLayout` (API 26+), sem dependências externas.
 */
object RenderizadorPdfAndroid {
    // O PDF é sempre papel claro: fato em preto, separação por fio, sem cartão.
    private val COR_TINTA = TintasClaras.tinta.toArgb()
    private val COR_TINTA2 = TintasClaras.tinta2.toArgb()
    private val COR_FIO = TintasClaras.fio.toArgb()

    /** Páginas que o PDF terá, com a mesma medição usada para desenhar. */
    fun contarPaginas(
        relatorio: RelatorioCoaching,
        secoesSelecionadas: Set<String>,
    ): Int = paginarRelatorio(relatorio, secoesSelecionadas, MedidorTextoStaticLayout()).paginas.size

    /** Gera os bytes completos do PDF A4 em memória para escrita segura no destino escolhido pelo usuário. */
    fun gerarBytes(
        relatorio: RelatorioCoaching,
        secoesSelecionadas: Set<String> = relatorio.secoesPadrao(),
    ): ByteArray =
        ByteArrayOutputStream().use { saida ->
            renderizar(relatorio, secoesSelecionadas, saida)
            saida.toByteArray()
        }

    fun renderizar(
        relatorio: RelatorioCoaching,
        secoesSelecionadas: Set<String>,
        destino: OutputStream,
    ) {
        val medidorAndroid = MedidorTextoStaticLayout()
        val documentoPaginado = paginarRelatorio(relatorio, secoesSelecionadas, medidorAndroid)
        val pdf = PdfDocument()
        try {
            documentoPaginado.paginas.forEach { pagina ->
                val info =
                    PdfDocument.PageInfo
                        .Builder(DimensoesA4.LARGURA, DimensoesA4.ALTURA, pagina.numero)
                        .create()
                val paginaPdf = pdf.startPage(info)
                desenharPagina(paginaPdf.canvas, pagina, medidorAndroid)
                pdf.finishPage(paginaPdf)
            }
            pdf.writeTo(destino)
            destino.flush()
        } finally {
            pdf.close()
        }
    }

    private fun desenharPagina(
        canvas: Canvas,
        pagina: PaginaPdf,
        medidor: MedidorTextoStaticLayout,
    ) {
        desenharCabecalho(canvas, pagina, medidor)
        var cursorY = DimensoesA4.Y_INICIO_CORPO.toFloat()
        val xBase = DimensoesA4.MARGEM_HORIZONTAL.toFloat()

        pagina.elementos.forEachIndexed { indice, elemento ->
            when (elemento) {
                is ElementoPaginaPdf.Texto -> {
                    cursorY += elemento.espacoAntes
                    val tinta = medidor.tintaPara(elemento.estilo)
                    val x = xBase + elemento.recuoEsquerda
                    val largura = DimensoesA4.LARGURA_CONTEUDO - elemento.recuoEsquerda
                    desenharLinhasStaticLayout(canvas, elemento.linhas, tinta, x, cursorY, largura, elemento.estilo.alturaLinha)
                    cursorY += (elemento.linhas.size * elemento.estilo.alturaLinha) + elemento.espacoDepois
                }
                is ElementoPaginaPdf.CartaoPareado -> {
                    cursorY += elemento.espacoAntes
                    val alturaInterna = elemento.altura - elemento.espacoAntes - elemento.espacoDepois
                    val xInterno = xBase
                    val larguraInterna = DimensoesA4.LARGURA_CONTEUDO
                    val tintaFio =
                        Paint(Paint.ANTI_ALIAS_FLAG).apply {
                            color = COR_FIO
                            strokeWidth = 0.8f
                        }
                    // No topo da página, o fio do cabeçalho já separa.
                    if (indice > 0) canvas.drawLine(xInterno, cursorY, xInterno + larguraInterna, cursorY, tintaFio)
                    var yInterno = cursorY + ElementoPaginaPdf.CartaoPareado.PADDING_CARTAO

                    val tintaTitulo = medidor.tintaPara(EstiloTextoPdf.SUBTITULO)
                    desenharLinhasStaticLayout(
                        canvas,
                        elemento.linhasTitulo,
                        tintaTitulo,
                        xInterno,
                        yInterno,
                        larguraInterna,
                        EstiloTextoPdf.SUBTITULO.alturaLinha,
                    )
                    elemento.destaqueDireita?.let { destaque ->
                        val tintaDestaque =
                            TextPaint(tintaTitulo).apply {
                                textAlign = Paint.Align.RIGHT
                            }
                        canvas.drawText(
                            destaque,
                            xInterno + larguraInterna,
                            yInterno - tintaTitulo.ascent(),
                            tintaDestaque,
                        )
                    }
                    yInterno += (elemento.linhasTitulo.size.coerceAtLeast(1) * EstiloTextoPdf.SUBTITULO.alturaLinha) + 6

                    elemento.itensInternos.forEach { item ->
                        yInterno += item.espacoAntes
                        val tintaItem = medidor.tintaPara(item.estilo)
                        desenharLinhasStaticLayout(
                            canvas,
                            item.linhas,
                            tintaItem,
                            xInterno + item.recuoEsquerda,
                            yInterno,
                            larguraInterna - item.recuoEsquerda,
                            item.estilo.alturaLinha,
                        )
                        yInterno += (item.linhas.size * item.estilo.alturaLinha) + item.espacoDepois
                    }
                    cursorY += alturaInterna + elemento.espacoDepois
                }
            }
        }

        desenharRodape(canvas, pagina, medidor)
    }

    private fun desenharCabecalho(
        canvas: Canvas,
        pagina: PaginaPdf,
        medidor: MedidorTextoStaticLayout,
    ) {
        val x = DimensoesA4.MARGEM_HORIZONTAL.toFloat()
        val yTopo = DimensoesA4.MARGEM_TOPO.toFloat()
        val tintaMarca =
            TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
                color = COR_TINTA
                textSize = 11f
                typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
            }
        val tintaSub =
            TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
                color = COR_TINTA2
                textSize = 9f
                typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.NORMAL)
            }
        canvas.drawText(pagina.cabecalhoTitulo, x, yTopo + 12f, tintaMarca)

        val linhasSub =
            medidor
                .quebrarLinhas(
                    pagina.cabecalhoSubtitulo,
                    DimensoesA4.LARGURA_CONTEUDO,
                    EstiloTextoPdf.SECUNDARIO,
                ).take(2)
        desenharLinhasStaticLayout(canvas, linhasSub, tintaSub, x, yTopo + 18f, DimensoesA4.LARGURA_CONTEUDO, 13)

        val tintaLinha =
            Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = COR_FIO
                strokeWidth = 0.8f
            }
        val yDivisor = (DimensoesA4.MARGEM_TOPO + DimensoesA4.ALTURA_CABECALHO).toFloat()
        canvas.drawLine(x, yDivisor, x + DimensoesA4.LARGURA_CONTEUDO, yDivisor, tintaLinha)
    }

    private fun desenharRodape(
        canvas: Canvas,
        pagina: PaginaPdf,
        medidor: MedidorTextoStaticLayout,
    ) {
        val x = DimensoesA4.MARGEM_HORIZONTAL.toFloat()
        val yLinha = (DimensoesA4.ALTURA - DimensoesA4.MARGEM_BASE - DimensoesA4.ALTURA_RODAPE).toFloat()
        val tintaLinha =
            Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = COR_FIO
                strokeWidth = 0.7f
            }
        canvas.drawLine(x, yLinha, x + DimensoesA4.LARGURA_CONTEUDO, yLinha, tintaLinha)

        val tintaRodape =
            TextPaint(medidor.tintaPara(EstiloTextoPdf.SECUNDARIO)).apply {
                textSize = 8.5f
                color = COR_TINTA2
            }
        val yTexto = yLinha + 16f
        canvas.drawText(pagina.rodapePrivacidade, x, yTexto, tintaRodape)

        val tintaPagina =
            TextPaint(tintaRodape).apply {
                textAlign = Paint.Align.RIGHT
                typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
            }
        canvas.drawText(
            pagina.textoNumeracao,
            x + DimensoesA4.LARGURA_CONTEUDO,
            yTexto,
            tintaPagina,
        )
    }

    private fun desenharLinhasStaticLayout(
        canvas: Canvas,
        linhas: List<String>,
        tinta: TextPaint,
        x: Float,
        yInicial: Float,
        largura: Int,
        alturaLinha: Int,
    ) {
        val larguraSegura = largura.coerceAtLeast(32)
        linhas.forEachIndexed { indice, linha ->
            val layout =
                StaticLayout.Builder
                    .obtain(linha, 0, linha.length, tinta, larguraSegura)
                    .setAlignment(Layout.Alignment.ALIGN_NORMAL)
                    .setIncludePad(false)
                    .build()
            canvas.save()
            canvas.translate(x, yInicial + (indice * alturaLinha))
            layout.draw(canvas)
            canvas.restore()
        }
    }

    private class MedidorTextoStaticLayout : MedidorTextoPdf {
        private val cacheTintas = mutableMapOf<EstiloTextoPdf, TextPaint>()

        fun tintaPara(estilo: EstiloTextoPdf): TextPaint =
            cacheTintas.getOrPut(estilo) {
                TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
                    textSize = estilo.tamanhoSp
                    typeface =
                        Typeface.create(
                            Typeface.SANS_SERIF,
                            when {
                                estilo.negrito -> Typeface.BOLD
                                estilo == EstiloTextoPdf.CITACAO -> Typeface.ITALIC
                                else -> Typeface.NORMAL
                            },
                        )
                    color =
                        when (estilo) {
                            EstiloTextoPdf.SECUNDARIO, EstiloTextoPdf.CITACAO -> COR_TINTA2
                            EstiloTextoPdf.TITULO_SECAO,
                            EstiloTextoPdf.DESTAQUE,
                            EstiloTextoPdf.SUBTITULO,
                            EstiloTextoPdf.CORPO,
                            -> COR_TINTA
                        }
                }
            }

        override fun quebrarLinhas(
            texto: String,
            larguraDisponivel: Int,
            estilo: EstiloTextoPdf,
        ): List<String> {
            val larguraSegura = larguraDisponivel.coerceAtLeast(32)
            val tinta = tintaPara(estilo)
            val layout =
                StaticLayout.Builder
                    .obtain(texto, 0, texto.length, tinta, larguraSegura)
                    .setAlignment(Layout.Alignment.ALIGN_NORMAL)
                    .setIncludePad(false)
                    .build()
            return (0 until layout.lineCount)
                .map { i ->
                    texto.substring(layout.getLineStart(i), layout.getLineEnd(i)).trimEnd('\n', '\r')
                }.ifEmpty { listOf("") }
        }
    }
}
