package contraprova.laboratorio

import contraprova.conversa.ELENCO_CLIENTES
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import kotlin.random.Random

/** Testes determinísticos do pacote de atribuição cega (CP28). */
class PacoteAtribuicaoCegaTest {
    @get:Rule
    val pastaTemporaria = TemporaryFolder()

    @Test
    fun geraPlanilhaAnonimizadaSemVazamentoDeNomesEPontuaLimiarCp28() {
        val amostras =
            ELENCO_CLIENTES.flatMap { cliente ->
                listOf(
                    AmostraAtribuicaoCega(
                        clienteId = cliente.id,
                        perguntaGerente = "Como você acompanha o caixa na ${cliente.empresa}?",
                        respostaCliente =
                            "Eu, ${cliente.persona.nome}, acompanho cada conta da ${cliente.empresa} " +
                                "e peço ajuda de ${cliente.persona.pessoasEmVolta.first().substringBefore(",")} antes de assinar.",
                    ),
                    AmostraAtribuicaoCega(
                        clienteId = cliente.id,
                        perguntaGerente = "Qual sua prioridade no crédito?",
                        respostaCliente = "Prefiro clareza na parcela e zero surpresa no contrato (${cliente.id}).",
                    ),
                )
            }

        val pacote = PacoteAtribuicaoCega.gerar(amostras, versao = "cliente-virtual-v7", random = Random(42))

        assertEquals(12, pacote.planilha.itens.size)
        assertEquals(12, pacote.gabarito.gabarito.size)
        assertEquals(emptyList<String>(), PacoteAtribuicaoCega.verificarSemVazamentoNomes(pacote.planilha))

        val pasta = File(pastaTemporaria.root, "cega")
        val arquivos = PacoteAtribuicaoCega.exportarArquivos(pacote, pasta)
        assertTrue(arquivos.planilhaMarkdown.isFile)
        assertTrue(arquivos.planilhaJson.isFile)
        assertTrue(arquivos.gabaritoSelado.isFile)

        val mdTexto = arquivos.planilhaMarkdown.readText(Charsets.UTF_8)
        ELENCO_CLIENTES.forEach { cliente ->
            assertFalse("MD não pode conter id ${cliente.id}", mdTexto.contains(cliente.id, ignoreCase = true))
            assertFalse("MD não pode conter nome ${cliente.persona.nome}", mdTexto.contains(cliente.persona.nome, ignoreCase = true))
            assertFalse("MD não pode conter empresa ${cliente.empresa}", mdTexto.contains(cliente.empresa, ignoreCase = true))
        }

        // 9 de 12 acertos -> aprovado no limiar CP28
        val chavesOrdenadas =
            pacote.gabarito.gabarito.keys
                .sorted()
        val palpites9De12 =
            chavesOrdenadas
                .mapIndexed { idx, itemId ->
                    val esperado = pacote.gabarito.gabarito.getValue(itemId)
                    val palpite =
                        if (idx < 9) {
                            esperado
                        } else {
                            ELENCO_CLIENTES.first { it.id != esperado }.id
                        }
                    itemId to palpite
                }.toMap()

        val resultado9 = PacoteAtribuicaoCega.pontuar(palpites9De12, pacote.gabarito)
        assertEquals(9, resultado9.acertos)
        assertEquals(12, resultado9.total)
        assertTrue(resultado9.aprovadoCp28)
        assertEquals(6, resultado9.matrizConfusao.size)
        val relatorio = PacoteAtribuicaoCega.formatarRelatorioPontuacao(resultado9)
        assertTrue(relatorio.contains("9/12"))
        assertTrue(relatorio.contains("APROVADO"))

        // 8 de 12 acertos -> reprovado no limiar CP28
        val palpites8De12 =
            chavesOrdenadas
                .mapIndexed { idx, itemId ->
                    val esperado = pacote.gabarito.gabarito.getValue(itemId)
                    val palpite = if (idx < 8) esperado else ELENCO_CLIENTES.first { it.id != esperado }.id
                    itemId to palpite
                }.toMap()
        val resultado8 = PacoteAtribuicaoCega.pontuar(palpites8De12, pacote.gabarito)
        assertEquals(8, resultado8.acertos)
        assertFalse(resultado8.aprovadoCp28)
    }

    @Test
    fun lePalpitesDePlanilhaMarkdownPreenchidaERecusaGabaritoAdulterado() {
        val amostras =
            ELENCO_CLIENTES.flatMap { cliente ->
                listOf(
                    AmostraAtribuicaoCega(cliente.id, "P1", "Fala um limpa sem nomes."),
                    AmostraAtribuicaoCega(cliente.id, "P2", "Fala dois limpa sem nomes."),
                )
            }
        val pacote = PacoteAtribuicaoCega.gerar(amostras, versao = "v7", random = Random(7))
        val pasta = File(pastaTemporaria.root, "cega-md")
        val arquivos = PacoteAtribuicaoCega.exportarArquivos(pacote, pasta)

        // Preenche todos os palpites corretamente no arquivo Markdown
        val mdPreenchido =
            buildString {
                var itemAtual: String? = null
                arquivos.planilhaMarkdown.readLines(Charsets.UTF_8).forEach { linha ->
                    val atual = itemAtual
                    if (linha.startsWith("## ")) {
                        itemAtual = linha.removePrefix("## ").trim()
                        appendLine(linha)
                    } else if (linha.startsWith("- palpite:") && atual != null) {
                        appendLine("- palpite: ${pacote.gabarito.gabarito.getValue(atual)}")
                    } else {
                        appendLine(linha)
                    }
                }
            }
        arquivos.planilhaMarkdown.writeText(mdPreenchido, Charsets.UTF_8)

        val lidos = PacoteAtribuicaoCega.lerPalpites(arquivos.planilhaMarkdown)
        val gabaritoLido = PacoteAtribuicaoCega.lerGabarito(arquivos.gabaritoSelado)
        val pontuacao = PacoteAtribuicaoCega.pontuar(lidos, gabaritoLido)
        assertEquals(12, pontuacao.acertos)
        assertTrue(pontuacao.aprovadoCp28)

        // Gabarito adulterado falha na verificação do selo SHA-256
        val adulterado = gabaritoLido.copy(seloSha256 = "0000")
        assertThrows(IllegalArgumentException::class.java) {
            PacoteAtribuicaoCega.pontuar(lidos, adulterado)
        }
    }
}
