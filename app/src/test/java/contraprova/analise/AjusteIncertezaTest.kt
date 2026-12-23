package contraprova.analise

import contraprova.caso.*
import contraprova.ia.ErroIa
import contraprova.ia.Papel
import contraprova.ia.ProvedorIa
import contraprova.ia.TipoErroIa
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Test

/** F01: a redução automática da incerteza guarda pontos originais, teto e razão, e aparece no resultado. */
class AjusteIncertezaTest {
    private class Falso(
        private val saida: String,
    ) : ProvedorIa {
        override suspend fun gerarJson(
            papel: Papel,
            prompt: String,
            schema: String,
            timeoutSegundos: Long,
        ) = saida
    }

    private fun avaliacaoJson(pontosIncerteza: Int): String = """{"criterios":[{"criterio":"CAPACIDADE_PAGAMENTO","pontos":20,"evidencia":"receita líquida anual","comentario":"Adequado"},{"criterio":"EVIDENCIAS","pontos":15,"evidencia":"margem EBITDA","comentario":"Consistente"},{"criterio":"RISCO","pontos":12,"evidencia":"concentração de clientes","comentario":"Mitigação parcial"},{"criterio":"JUSTIFICATIVA","pontos":9,"evidencia":"Receita líquida anual","comentario":"Argumento claro"},{"criterio":"INCERTEZA","pontos":$pontosIncerteza,"evidencia":"Receita líquida anual","comentario":"Reconhece limites"}],"observado":["Receita documentada"],"inferencia":["Há espaço de melhora"],"desconhecido":["Retenção do maior cliente"],"desfechosAlternativos":["Renovar com prazo menor"]}"""

    @Test fun ajusteGuardaPontosOriginaisTetoERazaoERecalculaTotal() =
        runBlocking {
            val a =
                AvaliadorIa(Falso(avaliacaoJson(8))) {
                    1
                }.avaliar(caso(documentosFaltantes = 3), sessao(confianca = 95))
            val n = a.criterios.single { it.criterio == Criterio.INCERTEZA }
            assertEquals(4, n.pontos)
            assertEquals(8, n.pontosOriginais)
            assertEquals(4, n.teto)
            assertTrue(n.razaoAjuste!!.contains("confiança de 95% com 3 documentos faltando"))
            assertTrue(n.comentario.startsWith("Reconhece limites"))
            assertTrue(n.comentario.contains("ajustado pelo app"))
            assertEquals(20 + 15 + 12 + 9 + 4, a.total)
        }

    @Test fun semAjusteNaoHaCamposNemTexto() =
        runBlocking {
            val a =
                AvaliadorIa(Falso(avaliacaoJson(4))) {
                    1
                }.avaliar(caso(documentosFaltantes = 3), sessao(confianca = 95))
            assertTrue(
                a.criterios.all {
                    it.pontosOriginais == null &&
                        it.teto == null &&
                        it.razaoAjuste == null &&
                        textoAjusteNota(it) == null
                },
            )
            val baixaConfianca =
                AvaliadorIa(Falso(avaliacaoJson(8))) {
                    1
                }.avaliar(caso(documentosFaltantes = 3), sessao(confianca = 60))
            assertEquals(
                8,
                baixaConfianca.criterios
                    .single {
                        it.criterio == Criterio.INCERTEZA
                    }.pontos,
            )
            assertTrue(baixaConfianca.criterios.all { it.razaoAjuste == null })
        }

    @Test fun textoDaTelaMostraOriginalTetoERazao() {
        val base = NotaCriterio(Criterio.INCERTEZA, 6, "trecho", "comentário")
        val a =
            ajustarIncerteza(
                Avaliacao(listOf(base), 6, emptyList(), emptyList(), emptyList(), emptyList(), 1),
                96,
                4,
            )
        val texto = textoAjusteNota(a.criterios.single())!!
        assertTrue(texto.contains("de 6 para 4 pontos"))
        assertTrue(texto.contains("teto 4"))
        assertTrue(texto.contains("confiança de 96% com 4 documentos faltando"))
        assertEquals(4, a.total)
    }

    @Test fun avaliacaoAntigaSemCamposDeAjusteContinuaLegivel() {
        val antiga =
            kotlinx.serialization.json.Json.decodeFromString<NotaCriterio>(
                """{"criterio":"INCERTEZA","pontos":4,"evidencia":"x","comentario":"y"}""",
            )
        assertNull(antiga.pontosOriginais)
        assertNull(textoAjusteNota(antiga))
    }

    @Test fun errosDoProvedorChegamComOTipoOriginal() =
        runBlocking {
            val provedor =
                object : ProvedorIa {
                    override suspend fun gerarJson(
                        papel: Papel,
                        prompt: String,
                        schema: String,
                        timeoutSegundos: Long,
                    ): String = throw ErroIa("cota", TipoErroIa.COTA)
                }
            try {
                AvaliadorIa(provedor) {
                    1
                }.avaliar(caso(documentosFaltantes = 0), sessao(confianca = 50))
                fail("esperava ErroIa")
            } catch (
                e: ErroIa,
            ) {
                assertEquals(TipoErroIa.COTA, e.tipo)
            }
        }

    private fun sessao(confianca: Int) =
        SessaoAnalise(
            "s",
            "c",
            perguntas = listOf(Pergunta("p", "receita líquida anual", "margem EBITDA", emptyList(), 1)),
            decisao =
                Decisao(
                    OpcaoDecisao.APROVAR_COM_CONDICOES,
                    "concentração de clientes",
                    listOf("Receita líquida anual"),
                    confianca,
                ),
            resposta = RespostaContraprova(Escolha.SUSTENTO, "margem EBITDA", respondidaEm = 2),
            criadaEm = 1,
            atualizadaEm = 1,
        )

    private fun caso(documentosFaltantes: Int) =
        Caso(
            "c",
            Empresa(
                "Fictícia",
                "Fictícia LTDA",
                "serviços",
                "Cidade/BR",
                2000,
                5,
                "História",
            ),
            Nivel.INICIANTE,
            false,
            Pedido(
                "capital",
                1000,
                12,
                "caixa",
                0,
            ),
            Dre("ano 2025", 10000, 0, 10000, 5000, 2000, 3000, 0, 0, 3000),
            Balanco("31/12/2025", 1, 1, 2, 1, 0, 1, 2, 30, 20, 0),
            FluxoCaixa(
                "ano 2025",
                3000,
                0,
                0,
            ),
            emptyList(),
            emptyList(),
            List(documentosFaltantes) { "Documento fictício $it" },
            emptyList(),
            1,
        )
}
