package contraprova.relatorio

import kotlin.math.ceil
import kotlin.math.max

/** Dimensões A4 em pontos PostScript (72 dpi). */
object DimensoesA4 {
    const val LARGURA = 595
    const val ALTURA = 842
    const val MARGEM_HORIZONTAL = 44
    const val MARGEM_TOPO = 42
    const val MARGEM_BASE = 42
    const val ALTURA_CABECALHO = 54
    const val ALTURA_RODAPE = 30
    const val LARGURA_CONTEUDO = LARGURA - (MARGEM_HORIZONTAL * 2)
    const val Y_INICIO_CORPO = MARGEM_TOPO + ALTURA_CABECALHO + 14
    const val Y_FIM_CORPO = ALTURA - MARGEM_BASE - ALTURA_RODAPE - 10
    const val ALTURA_CORPO = Y_FIM_CORPO - Y_INICIO_CORPO
}

/** Estilo tipográfico lógico usado tanto no paginador quanto no renderizador Android. */
enum class EstiloTextoPdf(
    val tamanhoSp: Float,
    val negrito: Boolean,
    val alturaLinha: Int,
) {
    TITULO_SECAO(13f, true, 18),
    SUBTITULO(11f, true, 16),
    CORPO(10f, false, 15),
    DESTAQUE(11f, true, 16),
    SECUNDARIO(9.5f, false, 14),
    CITACAO(9.5f, false, 14),
}

/** Linha ou grupo visual já posicionado em uma página A4. */
sealed interface ElementoPaginaPdf {
    val altura: Int

    data class Texto(
        val linhas: List<String>,
        val estilo: EstiloTextoPdf,
        val recuoEsquerda: Int = 0,
        val espacoAntes: Int = 0,
        val espacoDepois: Int = 6,
    ) : ElementoPaginaPdf {
        override val altura: Int
            get() = espacoAntes + (linhas.size * estilo.alturaLinha) + espacoDepois
    }

    /** Grupo indivisível de critério (nota + justificativa + citações) ou meta do ciclo, separado por fio. */
    data class CartaoPareado(
        val tituloEsquerda: String,
        val destaqueDireita: String?,
        val linhasTitulo: List<String>,
        val itensInternos: List<Texto>,
        val espacoAntes: Int = 4,
        val espacoDepois: Int = 10,
    ) : ElementoPaginaPdf {
        override val altura: Int
            get() {
                val topo = max(linhasTitulo.size, 1) * EstiloTextoPdf.SUBTITULO.alturaLinha
                val corpo = itensInternos.sumOf { it.altura }
                return espacoAntes + PADDING_CARTAO + topo + 6 + corpo + PADDING_CARTAO + espacoDepois
            }

        companion object {
            const val PADDING_CARTAO = 10
        }
    }
}

/** Página A4 planejada com cabeçalho repetido e numeração explícita. */
data class PaginaPdf(
    val numero: Int,
    val totalPaginas: Int,
    val cabecalhoTitulo: String,
    val cabecalhoSubtitulo: String,
    val elementos: List<ElementoPaginaPdf>,
    val rodapePrivacidade: String,
) {
    val textoNumeracao: String get() = "Página $numero de $totalPaginas"
}

data class DocumentoPaginado(
    val paginas: List<PaginaPdf>,
)

/**
 * Interface de quebra de linhas para desacoplar o paginador do framework Android nos testes JVM.
 * No aparelho, o renderizador usa [android.text.StaticLayout] para medição exata.
 */
fun interface MedidorTextoPdf {
    fun quebrarLinhas(
        texto: String,
        larguraDisponivel: Int,
        estilo: EstiloTextoPdf,
    ): List<String>
}

/**
 * Quebra de linhas determinística em Kotlin puro (usada na estimativa de páginas e em testes unitários).
 * Preserva acentos UTF-8 e quebra palavras muito longas sem gerar loop infinito.
 */
object MedidorTextoPadrao : MedidorTextoPdf {
    override fun quebrarLinhas(
        texto: String,
        larguraDisponivel: Int,
        estilo: EstiloTextoPdf,
    ): List<String> {
        val fatorLargura = if (estilo.negrito) 0.60f else 0.54f
        val maxCaracteres = max(8, (larguraDisponivel / (estilo.tamanhoSp * fatorLargura)).toInt())
        val resultado = mutableListOf<String>()
        val paragrafos = texto.replace("\r\n", "\n").split('\n')
        for (paragrafo in paragrafos) {
            val limpo = paragrafo.trim()
            if (limpo.isEmpty()) {
                resultado.add("")
                continue
            }
            var linhaAtual = StringBuilder()
            for (palavra in limpo.split(Regex("\\s+"))) {
                if (palavra.length > maxCaracteres) {
                    if (linhaAtual.isNotEmpty()) {
                        resultado.add(linhaAtual.toString())
                        linhaAtual = StringBuilder()
                    }
                    var inicio = 0
                    while (inicio < palavra.length) {
                        val fim = (inicio + maxCaracteres).coerceAtMost(palavra.length)
                        resultado.add(palavra.substring(inicio, fim))
                        inicio = fim
                    }
                } else if (linhaAtual.isEmpty()) {
                    linhaAtual.append(palavra)
                } else if (linhaAtual.length + 1 + palavra.length <= maxCaracteres) {
                    linhaAtual.append(' ').append(palavra)
                } else {
                    resultado.add(linhaAtual.toString())
                    linhaAtual = StringBuilder(palavra)
                }
            }
            if (linhaAtual.isNotEmpty()) {
                resultado.add(linhaAtual.toString())
            }
        }
        return resultado.ifEmpty { listOf("") }
    }
}

/**
 * Pagina [relatorio] considerando apenas [secoesSelecionadas] em páginas A4 com cabeçalho repetido,
 * numeração "Página X de Y" e blocos keep-together para critérios e metas.
 */
fun paginarRelatorio(
    relatorio: RelatorioCoaching,
    secoesSelecionadas: Set<String> = relatorio.secoesPadrao(),
    medidor: MedidorTextoPdf = MedidorTextoPadrao,
): DocumentoPaginado {
    val blocos = relatorio.secoesAtivas(secoesSelecionadas).flatMap { it.blocos }
    val elementos =
        if (blocos.isEmpty()) {
            listOf(
                ElementoPaginaPdf.Texto(
                    linhas =
                        medidor.quebrarLinhas(
                            "Nenhuma seção selecionada para exportação.",
                            DimensoesA4.LARGURA_CONTEUDO,
                            EstiloTextoPdf.SECUNDARIO,
                        ),
                    estilo = EstiloTextoPdf.SECUNDARIO,
                ),
            )
        } else {
            blocos.flatMap { expandirBloco(it, medidor) }
        }

    val paginasBrutas = mutableListOf<MutableList<ElementoPaginaPdf>>()
    var paginaAtual = mutableListOf<ElementoPaginaPdf>()
    var alturaUsada = 0

    fun fecharPagina() {
        if (paginaAtual.isNotEmpty()) {
            paginasBrutas.add(paginaAtual)
            paginaAtual = mutableListOf()
            alturaUsada = 0
        }
    }

    fun adicionar(elemento: ElementoPaginaPdf) {
        paginaAtual.add(elemento)
        alturaUsada += elemento.altura
    }

    fun adicionarComQuebraSeNecessario(elemento: ElementoPaginaPdf) {
        // Página só com títulos não fecha: o título ficaria sozinho nela.
        val soTitulos = paginaAtual.isNotEmpty() && paginaAtual.all(::ehTitulo)
        if (alturaUsada + elemento.altura > DimensoesA4.ALTURA_CORPO && !soTitulos) fecharPagina()
        if (alturaUsada + elemento.altura <= DimensoesA4.ALTURA_CORPO) {
            adicionar(elemento)
            return
        }
        // Não cabe no espaço de uma página nova: divide em fatias sem perder texto e repete a nota em cada página.
        val continuacao = (elemento as? ElementoPaginaPdf.CartaoPareado)?.let { tituloDoCartaoFatiado(it, " (continuação)") }
        val reservado = alturaUsada + (continuacao?.altura ?: 0)
        fatiarElementoGigante(elemento, DimensoesA4.ALTURA_CORPO - reservado).forEach { fatia ->
            if (alturaUsada + fatia.altura > DimensoesA4.ALTURA_CORPO) {
                fecharPagina()
                continuacao?.let(::adicionar)
            }
            adicionar(fatia)
        }
    }

    var indice = 0
    while (indice < elementos.size) {
        val atual = elementos[indice]
        // Evita título órfão no fim da página: títulos seguidos ficam juntos do primeiro conteúdo.
        if (ehTitulo(atual) && !paginaAtual.all(::ehTitulo)) {
            val titulos = elementos.drop(indice).takeWhile(::ehTitulo)
            val alturaCombinada = titulos.sumOf { it.altura } + (elementos.getOrNull(indice + titulos.size)?.altura ?: 0)
            if (alturaUsada + alturaCombinada > DimensoesA4.ALTURA_CORPO) fecharPagina()
        }
        adicionarComQuebraSeNecessario(atual)
        indice++
    }
    fecharPagina()

    if (paginasBrutas.isEmpty()) {
        paginasBrutas.add(mutableListOf())
    }

    val total = paginasBrutas.size
    val paginas =
        paginasBrutas.mapIndexed { idx, itens ->
            PaginaPdf(
                numero = idx + 1,
                totalPaginas = total,
                cabecalhoTitulo = relatorio.tituloDocumento,
                cabecalhoSubtitulo = "${relatorio.tituloPrincipal} · ${relatorio.subtitulo}",
                elementos = itens.toList(),
                rodapePrivacidade = relatorio.avisoPrivacidade,
            )
        }
    return DocumentoPaginado(paginas)
}

private fun ehTitulo(elemento: ElementoPaginaPdf): Boolean =
    elemento is ElementoPaginaPdf.Texto &&
        (elemento.estilo == EstiloTextoPdf.TITULO_SECAO || elemento.estilo == EstiloTextoPdf.SUBTITULO)

private fun expandirBloco(
    bloco: BlocoRelatorio,
    medidor: MedidorTextoPdf,
): List<ElementoPaginaPdf> {
    val largura = DimensoesA4.LARGURA_CONTEUDO
    val larguraCartao = largura
    return when (bloco) {
        is BlocoRelatorio.CabecalhoSecao ->
            listOf(
                ElementoPaginaPdf.Texto(
                    linhas = medidor.quebrarLinhas(bloco.titulo, largura, EstiloTextoPdf.TITULO_SECAO),
                    estilo = EstiloTextoPdf.TITULO_SECAO,
                    espacoAntes = 10,
                    espacoDepois = 6,
                ),
            )
        is BlocoRelatorio.Paragrafo -> {
            val estilo =
                when {
                    bloco.destaque -> EstiloTextoPdf.DESTAQUE
                    bloco.secundario -> EstiloTextoPdf.SECUNDARIO
                    else -> EstiloTextoPdf.CORPO
                }
            listOf(
                ElementoPaginaPdf.Texto(
                    linhas = medidor.quebrarLinhas(bloco.texto, largura, estilo),
                    estilo = estilo,
                    espacoDepois = 6,
                ),
            )
        }
        is BlocoRelatorio.BlocoCriterio -> {
            val larguraTitulo = (larguraCartao - 72).coerceAtLeast(120)
            val itens =
                buildList {
                    add(
                        ElementoPaginaPdf.Texto(
                            linhas = medidor.quebrarLinhas(bloco.justificativa, larguraCartao, EstiloTextoPdf.CORPO),
                            estilo = EstiloTextoPdf.CORPO,
                            espacoDepois = 4,
                        ),
                    )
                    bloco.ajusteApp?.let { ajuste ->
                        add(
                            ElementoPaginaPdf.Texto(
                                linhas = medidor.quebrarLinhas(ajuste, larguraCartao, EstiloTextoPdf.SECUNDARIO),
                                estilo = EstiloTextoPdf.SECUNDARIO,
                                espacoDepois = 4,
                            ),
                        )
                    }
                    bloco.citacoes.forEach { citacao ->
                        add(
                            ElementoPaginaPdf.Texto(
                                linhas = medidor.quebrarLinhas(citacao, larguraCartao - 8, EstiloTextoPdf.CITACAO),
                                estilo = EstiloTextoPdf.CITACAO,
                                recuoEsquerda = 8,
                                espacoDepois = 4,
                            ),
                        )
                    }
                    bloco.detalhes.forEach { (rotulo, valor) ->
                        add(
                            ElementoPaginaPdf.Texto(
                                linhas =
                                    medidor.quebrarLinhas(
                                        "$rotulo: $valor",
                                        larguraCartao,
                                        EstiloTextoPdf.SECUNDARIO,
                                    ),
                                estilo = EstiloTextoPdf.SECUNDARIO,
                                espacoDepois = 3,
                            ),
                        )
                    }
                }
            listOf(
                ElementoPaginaPdf.CartaoPareado(
                    tituloEsquerda = bloco.nome,
                    destaqueDireita = bloco.notaTexto,
                    linhasTitulo = medidor.quebrarLinhas(bloco.nome, larguraTitulo, EstiloTextoPdf.SUBTITULO),
                    itensInternos = itens,
                ),
            )
        }
        is BlocoRelatorio.BlocoMeta -> {
            val larguraTitulo = (larguraCartao - 120).coerceAtLeast(120)
            val itens =
                listOf(
                    ElementoPaginaPdf.Texto(
                        linhas = medidor.quebrarLinhas(bloco.detalhe, larguraCartao, EstiloTextoPdf.CORPO),
                        estilo = EstiloTextoPdf.CORPO,
                        espacoDepois = 2,
                    ),
                )
            listOf(
                ElementoPaginaPdf.CartaoPareado(
                    tituloEsquerda = bloco.nome,
                    destaqueDireita = bloco.status,
                    linhasTitulo = medidor.quebrarLinhas(bloco.nome, larguraTitulo, EstiloTextoPdf.SUBTITULO),
                    itensInternos = itens,
                ),
            )
        }
        is BlocoRelatorio.BlocoDestaque -> {
            val itens =
                buildList {
                    bloco.subtitulo?.let { sub ->
                        add(
                            ElementoPaginaPdf.Texto(
                                linhas = medidor.quebrarLinhas(sub, larguraCartao, EstiloTextoPdf.CITACAO),
                                estilo = EstiloTextoPdf.CITACAO,
                                espacoDepois = 4,
                            ),
                        )
                    }
                    bloco.itens.forEach { item ->
                        add(
                            ElementoPaginaPdf.Texto(
                                linhas = medidor.quebrarLinhas(item, larguraCartao, EstiloTextoPdf.CORPO),
                                estilo = EstiloTextoPdf.CORPO,
                                espacoDepois = 4,
                            ),
                        )
                    }
                }
            listOf(
                ElementoPaginaPdf.CartaoPareado(
                    tituloEsquerda = bloco.titulo,
                    destaqueDireita = null,
                    linhasTitulo = medidor.quebrarLinhas(bloco.titulo, larguraCartao, EstiloTextoPdf.SUBTITULO),
                    itensInternos = itens,
                ),
            )
        }
        is BlocoRelatorio.ListaItens ->
            buildList {
                bloco.titulo?.let { titulo ->
                    add(
                        ElementoPaginaPdf.Texto(
                            linhas = medidor.quebrarLinhas(titulo, largura, EstiloTextoPdf.SUBTITULO),
                            estilo = EstiloTextoPdf.SUBTITULO,
                            espacoAntes = 4,
                            espacoDepois = 4,
                        ),
                    )
                }
                bloco.itens.forEach { item ->
                    add(
                        ElementoPaginaPdf.Texto(
                            linhas = medidor.quebrarLinhas("• $item", largura - 8, EstiloTextoPdf.CORPO),
                            estilo = EstiloTextoPdf.CORPO,
                            recuoEsquerda = 8,
                            espacoDepois = 4,
                        ),
                    )
                }
            }
    }
}

private fun tituloDoCartaoFatiado(
    cartao: ElementoPaginaPdf.CartaoPareado,
    sufixo: String = "",
): ElementoPaginaPdf.Texto {
    val linhas = cartao.linhasTitulo.ifEmpty { listOf(cartao.tituloEsquerda) }
    val ultima = listOfNotNull(linhas.last().trimEnd(), cartao.destaqueDireita).joinToString(" · ") + sufixo
    return ElementoPaginaPdf.Texto(
        linhas = linhas.dropLast(1) + ultima,
        estilo = EstiloTextoPdf.SUBTITULO,
        espacoAntes = 4,
        espacoDepois = 4,
    )
}

private fun fatiarElementoGigante(
    elemento: ElementoPaginaPdf,
    alturaMaxima: Int,
): List<ElementoPaginaPdf> =
    when (elemento) {
        is ElementoPaginaPdf.Texto -> {
            val maxLinhas =
                max(
                    1,
                    ((alturaMaxima - elemento.espacoAntes - elemento.espacoDepois) / elemento.estilo.alturaLinha),
                )
            val totalFatias = ceil(elemento.linhas.size.toDouble() / maxLinhas).toInt().coerceAtLeast(1)
            (0 until totalFatias).map { idx ->
                val inicio = idx * maxLinhas
                val fim = (inicio + maxLinhas).coerceAtMost(elemento.linhas.size)
                elemento.copy(
                    linhas = elemento.linhas.subList(inicio, fim),
                    espacoAntes = if (idx == 0) elemento.espacoAntes else 0,
                    espacoDepois = if (idx == totalFatias - 1) elemento.espacoDepois else 4,
                )
            }
        }
        is ElementoPaginaPdf.CartaoPareado -> {
            // Caso extremo: cartão individual maior que 1 página inteira; converte em sequência fatiável mantendo o título primeiro.
            listOf(tituloDoCartaoFatiado(elemento)) + elemento.itensInternos.flatMap { fatiarElementoGigante(it, alturaMaxima) }
        }
    }
