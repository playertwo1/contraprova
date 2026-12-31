package contraprova.relatorio

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.nio.file.Files
import java.time.Instant
import java.time.ZoneOffset

class PaginadorPdfTest {
    private val agoraMs = Instant.parse("2026-12-23T12:00:00Z").toEpochMilli()

    @Test
    fun paginacaoMantemNotaPareadaComCitacaoERepeteCabecalhoENumeracao() {
        val criteriosLongos =
            (1..10).map { i ->
                BlocoRelatorio.BlocoCriterio(
                    nome = "Critério $i — Avaliação de crédito e negociação com acentuação (áéíóúãõç)",
                    notaTexto = "${10 + i}/20",
                    justificativa =
                        "Justificativa detalhada número $i sobre capacidade de pagamento, " +
                            "exposição cambial, garantias reais e cláusulas de proteção financeira.",
                    citacoes =
                        listOf(
                            "Você: “Evidência citada número $i com acentos: atenção à projeção de caixa.”",
                        ),
                    detalhes =
                        listOf(
                            "O que ficou incerto" to "Cenário de inadimplência acima de 8% no trimestre.",
                            "Pergunta alternativa" to "Como a empresa sustenta o capital de giro se o maior cliente atrasar 30 dias?",
                        ),
                )
            }

        val relatorio =
            RelatorioCoaching(
                tipo = TipoRelatorio.SESSAO_CONVERSA,
                tituloDocumento = "Contraprova · Relatório de Sessão",
                tituloPrincipal = "Metalúrgica Planalto Ltda",
                subtitulo = "Data: 23/12/2026 · Rubrica de conversa",
                pontuacaoDestaque = "82/100",
                resumoCurto = "Resumo curto com acentuação.",
                nomeArquivoSugerido = "contraprova-conversa-metalurgica-2026-12-23.pdf",
                secoes =
                    listOf(
                        SecaoRelatorio(
                            id = SecoesRelatorio.CRITERIOS_EVIDENCIAS,
                            titulo = "Critérios e falas citadas",
                            incluidaPorPadrao = true,
                            blocos = listOf(BlocoRelatorio.CabecalhoSecao("Critérios e falas citadas")) + criteriosLongos,
                        ),
                    ),
                geradoEm = agoraMs,
            )

        val paginado = paginarRelatorio(relatorio, relatorio.secoesPadrao())
        assertTrue("Esperava relatório multipágina", paginado.paginas.size >= 2)

        // Cabeçalho repetido e numeração exata em todas as páginas
        paginado.paginas.forEachIndexed { idx, pagina ->
            assertEquals(idx + 1, pagina.numero)
            assertEquals(paginado.paginas.size, pagina.totalPaginas)
            assertEquals("Página ${idx + 1} de ${paginado.paginas.size}", pagina.textoNumeracao)
            assertEquals("Contraprova · Relatório de Sessão", pagina.cabecalhoTitulo)
            assertTrue(pagina.cabecalhoSubtitulo.contains("Metalúrgica Planalto Ltda"))
            assertEquals(AVISO_PRIVACIDADE_RELATORIO, pagina.rodapePrivacidade)
        }

        // Cada critério continua como CartaoPareado indivisível com nota e citação na mesma página
        val cartoes =
            paginado.paginas.flatMap { pagina ->
                pagina.elementos.filterIsInstance<ElementoPaginaPdf.CartaoPareado>()
            }
        assertEquals(10, cartoes.size)
        cartoes.forEachIndexed { idx, cartao ->
            val numero = idx + 1
            assertEquals("${10 + numero}/20", cartao.destaqueDireita)
            val textoInterno = cartao.itensInternos.flatMap { it.linhas }.joinToString(" ")
            assertTrue(
                "Citação do critério $numero deve permanecer no mesmo cartão que a nota",
                textoInterno.contains("Evidência citada número $numero"),
            )
            assertTrue(
                "Acentos portugueses preservados",
                textoInterno.contains("atenção à projeção de caixa"),
            )
        }
    }

    @Test
    fun textoPortuguesExtremoQuebraSemPerderConteudoOuLoopInfinito() {
        val palavraGigante = "inconstitucionalissimamente".repeat(10)
        val textoLongo =
            "Atenção: operação de crédito com garantias fiduciárias, cessão de recebíveis e " +
                "$palavraGigante. " +
                "Observação complementar com acentos ÁÉÍÓÚÃÕÇâêô. ".repeat(120)

        val relatorio =
            RelatorioCoaching(
                tipo = TipoRelatorio.SESSAO_ANALISE,
                tituloDocumento = "Contraprova · Relatório de Análise",
                tituloPrincipal = "Indústria São João & Irmãos Ltda",
                subtitulo = "Data: 23/12/2026",
                pontuacaoDestaque = "75/100",
                resumoCurto = "Resumo.",
                nomeArquivoSugerido = "contraprova-analise-industria-2026-12-23.pdf",
                secoes =
                    listOf(
                        SecaoRelatorio(
                            id = SecoesRelatorio.RESUMO_PONTUACAO,
                            titulo = "Resumo",
                            incluidaPorPadrao = true,
                            blocos = listOf(BlocoRelatorio.Paragrafo(textoLongo)),
                        ),
                    ),
                geradoEm = agoraMs,
            )

        val paginado = paginarRelatorio(relatorio, relatorio.secoesPadrao())
        assertTrue(paginado.paginas.size >= 2)
        val reconstruido =
            paginado.paginas
                .flatMap { it.elementos }
                .filterIsInstance<ElementoPaginaPdf.Texto>()
                .flatMap { it.linhas }
                .joinToString(" ")
        assertTrue(reconstruido.contains("ÁÉÍÓÚÃÕÇâêô"))
        assertTrue(reconstruido.contains("fiduciárias"))
    }

    @Test
    fun sanitizacaoDeNomeArquivoRemoveAcentosECaracteresInvalidos() {
        val nome =
            sanitizarNomeArquivo(
                prefixo = "conversa",
                referencia = "Metalúrgica São João & Cia / Filial #2",
                dataMs = agoraMs,
                zona = ZoneOffset.UTC,
            )
        assertEquals("contraprova-conversa-metalurgica-sao-joao-cia-filial-2-2026-12-23.pdf", nome)
    }

    @Test
    fun temporariosFicamEmCacheRelatoriosESaoLimposCorretamente() {
        val cacheRaiz = Files.createTempDirectory("contraprova-cache-test").toFile()
        try {
            val arquivo =
                criarArquivoTemporarioRelatorio(
                    cacheDir = cacheRaiz,
                    nomeArquivo = "../tentativa-path-traversal/relatorio.pdf",
                    bytesPdf = "%PDF-1.4\n".toByteArray(),
                )
            assertTrue(arquivo.exists())
            assertEquals(File(cacheRaiz, PASTA_TEMPORARIOS_RELATORIO), arquivo.parentFile)
            assertEquals("relatorio.pdf", arquivo.name)

            limparTemporariosRelatorio(cacheRaiz)
            assertTrue(arquivo.exists())

            limparTemporariosRelatorio(cacheRaiz, idadeMaximaMs = 0L)
            assertFalse(arquivo.exists())
        } finally {
            cacheRaiz.deleteRecursively()
        }
    }

    private fun documento(blocos: List<BlocoRelatorio>): DocumentoPaginado =
        paginarRelatorio(
            RelatorioCoaching(
                tipo = TipoRelatorio.SESSAO_CONVERSA,
                tituloDocumento = "Contraprova",
                tituloPrincipal = "Empresa fictícia",
                subtitulo = "Data: 31/12/2026",
                resumoCurto = "Resumo.",
                nomeArquivoSugerido = "contraprova.pdf",
                secoes = listOf(SecaoRelatorio("s", "Seção", true, blocos)),
                geradoEm = agoraMs,
            ),
        )

    @Test
    fun tituloNuncaFicaSozinhoNoFimDaPagina() {
        (1..60).forEach { linhasAntes ->
            val blocos =
                List(linhasAntes) { BlocoRelatorio.Paragrafo("Linha $it") } +
                    BlocoRelatorio.CabecalhoSecao("Seção seguinte") +
                    BlocoRelatorio.ListaItens("Título da lista", listOf("Primeiro item", "Segundo item"))

            documento(blocos).paginas.forEach { pagina ->
                val ultimo = pagina.elementos.last() as ElementoPaginaPdf.Texto
                assertEquals("Título órfão com $linhasAntes linhas antes", EstiloTextoPdf.CORPO, ultimo.estilo)
            }
        }
    }

    @Test
    fun criterioMaiorQueUmaPaginaRepeteANotaEmCadaPagina() {
        val falas = (1..90).map { "Você: “Fala fictícia número $it.”" }
        val paginas =
            documento(
                listOf(
                    BlocoRelatorio.CabecalhoSecao("Critérios"),
                    BlocoRelatorio.BlocoCriterio("Clareza", "10/15", "Justificativa.", citacoes = falas),
                ),
            ).paginas

        assertTrue(paginas.size >= 3)
        paginas.forEach { pagina ->
            val textos = pagina.elementos.filterIsInstance<ElementoPaginaPdf.Texto>()
            assertTrue("Página ${pagina.numero} sem a nota", textos.any { t -> t.linhas.any { it.startsWith("Clareza · 10/15") } })
            assertEquals(EstiloTextoPdf.CITACAO, textos.last().estilo)
            assertTrue(pagina.elementos.sumOf { it.altura } <= DimensoesA4.ALTURA_CORPO)
        }
        val linhas = paginas.flatMap { it.elementos }.filterIsInstance<ElementoPaginaPdf.Texto>().flatMap { it.linhas }
        falas.forEach { fala -> assertEquals(1, linhas.count { it == fala }) }
    }
}
