package contraprova.analise

import contraprova.caso.*
import contraprova.ia.ErroIa
import contraprova.ia.Papel
import contraprova.ia.ProvedorIa
import contraprova.ia.TipoErroIa
import contraprova.ia.validarSchemaEstritoCompartilhado
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.Json
import org.junit.Assert.*
import org.junit.Test

class ContraprovaAvaliacaoIaTest {
    private class Falso(
        var respostaJson: String,
    ) : ProvedorIa {
        var papel: Papel? = null
        var prompt = ""
        var schema = ""

        override suspend fun gerarJson(
            papel: Papel,
            prompt: String,
            schema: String,
            timeoutSegundos: Long,
        ): String {
            this.papel = papel
            this.prompt = prompt
            this.schema = schema
            return respostaJson
        }
    }

    @Test fun schemasSaoEstritos() {
        validarSchemaEstritoCompartilhado(Json.parseToJsonElement(ContraditorIa.SCHEMA))
        validarSchemaEstritoCompartilhado(Json.parseToJsonElement(AvaliadorIa.SCHEMA))
    }

    @Test fun contraditorIncluiDecisaoEFatoOcultoNaoLiberado() =
        runBlocking {
            val p =
                Falso(
                    """{"teseOposta":"Negar o pedido","argumentos":["Margem estreita","Concentração relevante"],"fatoNovo":"Cliente principal pode sair."}""",
                )
            val s =
                sessao().copy(
                    perguntas = listOf(Pergunta("p", "Qual prazo?", "30 dias", emptyList(), 1)),
                )
            val got = ContraditorIa(p) { 99 }.gerar(caso(), s)
            assertEquals(99L, got.geradaEm)
            assertEquals(Papel.CONTRAPROVA, p.papel)
            assertTrue(p.prompt.contains("APROVAR_COM_CONDICOES"))
            assertTrue(p.prompt.contains("reinvestimento de dividendos"))
            assertTrue(p.prompt.contains("Fatos ocultos ainda não liberados"))
            assertTrue(p.prompt.contains("impacto prático na atividade da empresa"))
            validarSchemaEstritoCompartilhado(Json.parseToJsonElement(p.schema))
        }

    @Test fun contraditorRejeitaArgumentosForaDoLimite() =
        runBlocking {
            val p = Falso("""{"teseOposta":"Tese","argumentos":["um"],"fatoNovo":"novo"}""")
            assertThrows(ErroIa::class.java) {
                runBlocking { ContraditorIa(p) { 1 }.gerar(caso(), sessao()) }
            }
            Unit
        }

    @Test fun avaliacaoValidaSomaPontosNoAplicativo() =
        runBlocking {
            val p = Falso(avaliacaoJson())
            val got = AvaliadorIa(p) { 77 }.avaliar(caso(), sessaoComResposta())
            assertEquals(62, got.total)
            assertEquals(77L, got.avaliadaEm)
            assertEquals(Papel.AVALIADOR, p.papel)
            validarSchemaEstritoCompartilhado(Json.parseToJsonElement(p.schema))
        }

    @Test fun promptPedeEscalaInteiraComFaixasDeReferencia() =
        runBlocking {
            val p = Falso(avaliacaoJson())
            AvaliadorIa(p) { 77 }.avaliar(caso(), sessaoComResposta())
            assertTrue(p.prompt.contains("excelente ≥ 85%"))
            assertTrue(p.prompt.contains("bom 65–84%"))
            assertTrue(p.prompt.contains("regular 40–64%"))
            assertTrue(p.prompt.contains("fraco < 40%"))
            assertTrue(p.prompt.contains("Use a escala inteira"))
        }

    @Test fun ajustaIncertezaERecalculaTotal() {
        val base =
            Avaliacao(dados().criterios, 62, emptyList(), emptyList(), emptyList(), emptyList(), 1)
        val got = ajustarIncerteza(base, 96, 4)
        assertEquals(4, got.criterios.single { it.criterio == Criterio.INCERTEZA }.pontos)
        assertTrue(
            got.criterios
                .single {
                    it.criterio == Criterio.INCERTEZA
                }.comentario
                .contains("confiança de 96% com 4 documentos faltando"),
        )
        assertEquals(60, got.total)
    }

    @Test fun naoAjustaIncertezaQuandoAbaixoDoTetoOuSemGatilhos() {
        val base =
            Avaliacao(dados().criterios, 62, emptyList(), emptyList(), emptyList(), emptyList(), 1)
        assertEquals(base, ajustarIncerteza(base, 89, 4))
        assertEquals(base, ajustarIncerteza(base, 90, 2))
        val abaixoDoTeto =
            base.copy(
                criterios =
                    base.criterios.map {
                        if (it.criterio ==
                            Criterio.INCERTEZA
                        ) {
                            it.copy(pontos = 3)
                        } else {
                            it
                        }
                    },
                total = 59,
            )
        assertEquals(abaixoDoTeto, ajustarIncerteza(abaixoDoTeto, 90, 3))
    }

    @Test fun rejeitaCriterioFaltandoOuDuplicado() {
        assertTrue(
            problemasAvaliacao(
                dados().copy(criterios = dados().criterios.dropLast(1)),
                textos(),
            ).isNotEmpty(),
        )
        assertTrue(
            problemasAvaliacao(
                dados().copy(
                    criterios =
                        dados().criterios.dropLast(1) + dados().criterios.first(),
                ),
                textos(),
            ).isNotEmpty(),
        )
    }

    @Test fun rejeitaPontosForaDaFaixa() {
        val d =
            dados().copy(
                criterios =
                    dados().criterios.map {
                        if (it.criterio ==
                            Criterio.INCERTEZA
                        ) {
                            it.copy(pontos = 11)
                        } else {
                            it
                        }
                    },
            )
        assertTrue(problemasAvaliacao(d, textos()).isNotEmpty())
    }

    @Test fun rejeitaEvidenciaQueNaoFoiEscrita() {
        val d =
            dados().copy(
                criterios =
                    dados().criterios.map {
                        if (it.criterio ==
                            Criterio.RISCO
                        ) {
                            it.copy(evidencia = "texto que nunca escrevi")
                        } else {
                            it
                        }
                    },
            )
        assertTrue(problemasAvaliacao(d, textos()).isNotEmpty())
    }

    @Test fun avaliacaoRejeitadaRecebeTipoEspecifico() =
        runBlocking {
            val jsonInvalido = avaliacaoJson().replace("receita líquida anual", "trecho inventado")
            try {
                AvaliadorIa(Falso(jsonInvalido)) { 1 }.avaliar(caso(), sessaoComResposta())
                fail("esperava rejeição")
            } catch (
                e: ErroIa,
            ) {
                assertEquals(TipoErroIa.AVALIACAO_INVALIDA, e.tipo)
            }
        }

    @Test fun aceitaEvidenciaComAcentoECaixaDiferentes() {
        val d =
            dados().copy(
                criterios =
                    dados().criterios.map {
                        if (it.criterio ==
                            Criterio.JUSTIFICATIVA
                        ) {
                            it.copy(evidencia = "Receita liquida anual")
                        } else {
                            it
                        }
                    },
            )
        assertTrue(problemasAvaliacao(d, textos()).isEmpty())
    }

    @Test fun rejeitaDeclaracaoDeDecisaoCerta() {
        val d = dados().copy(inferencia = listOf("Esta é a decisão certa"))
        assertTrue(problemasAvaliacao(d, textos()).isNotEmpty())
    }

    @Test fun aceitaEvidenciaComAspasEPontuacao() {
        val d =
            dados().copy(
                criterios =
                    dados().criterios.map {
                        if (it.criterio ==
                            Criterio.JUSTIFICATIVA
                        ) {
                            it.copy(evidencia = "“Receita líquida anual.”")
                        } else {
                            it
                        }
                    },
            )
        assertTrue(problemasAvaliacao(d, textos()).isEmpty())
    }

    @Test fun fraseProibidaSoComoAfirmacaoDePalavraInteira() {
        val certamente =
            dados().copy(
                inferencia = listOf("A projeção indica decisão certamente conservadora"),
            )
        val negada = dados().copy(inferencia = listOf("Não é a decisão certa"))
        val negadaNaOutraFrase =
            dados().copy(
                desconhecido = listOf("Não falhou. A resposta correta é outra."),
            )
        val afirmada = dados().copy(inferencia = listOf("Esta é a decisão certa."))
        assertTrue(problemasAvaliacao(certamente, textos()).isEmpty())
        assertTrue(problemasAvaliacao(negada, textos()).isEmpty())
        assertTrue(problemasAvaliacao(negadaNaOutraFrase, textos()).isNotEmpty())
        assertTrue(problemasAvaliacao(afirmada, textos()).isNotEmpty())
    }

    @Test fun itemEmBrancoNaListaNaoInvalidaORestante() {
        val comBranco =
            dados().copy(
                observado = listOf("observado", "  "),
                inferencia = listOf("", "inferência"),
            )
        assertTrue(problemasAvaliacao(comBranco, textos()).isEmpty())
        val soBranco = dados().copy(desconhecido = listOf(" ", ""))
        assertTrue(problemasAvaliacao(soBranco, textos()).any { it.contains("Desconhecido") })
    }

    @Test fun avaliadorExigeRespostaAContraprova() =
        runBlocking {
            assertThrows(ErroIa::class.java) {
                runBlocking { AvaliadorIa(Falso(avaliacaoJson())) { 0 }.avaliar(caso(), sessao()) }
            }
            Unit
        }

    private fun avaliacaoJson(): String = """{"criterios":[{"criterio":"CAPACIDADE_PAGAMENTO","pontos":20,"evidencia":"receita líquida anual","comentario":"Adequado"},{"criterio":"EVIDENCIAS","pontos":15,"evidencia":"margem EBITDA","comentario":"Consistente"},{"criterio":"RISCO","pontos":12,"evidencia":"concentração de clientes","comentario":"Mitigação parcial"},{"criterio":"JUSTIFICATIVA","pontos":9,"evidencia":"Receita líquida anual","comentario":"Argumento claro"},{"criterio":"INCERTEZA","pontos":6,"evidencia":"Receita líquida anual","comentario":"Reconhece limites"}],"observado":["Receita documentada"],"inferencia":["Há espaço de melhora"],"desconhecido":["Retenção do maior cliente"],"desfechosAlternativos":["Renovar com prazo menor"]}"""

    private fun textos() = listOf("receita líquida anual", "margem EBITDA", "concentração de clientes")

    private fun dados() =
        DadosAvaliacao(
            Criterio.entries.mapIndexed { i, c ->
                NotaCriterio(c, listOf(20, 15, 12, 9, 6)[i], textos()[i.coerceAtMost(2)], "comentário")
            },
            listOf("observado"),
            listOf("inferência"),
            listOf("desconhecido"),
            listOf("alternativo"),
        )

    private fun sessaoComResposta() =
        sessao().copy(
            resposta = RespostaContraprova(Escolha.SUSTENTO, "margem EBITDA", respondidaEm = 2),
        )

    private fun sessao() =
        SessaoAnalise(
            "s",
            "c",
            perguntas =
                listOf(
                    Pergunta("p", "receita líquida anual", "margem EBITDA", emptyList(), 1),
                ),
            decisao =
                Decisao(
                    OpcaoDecisao.APROVAR_COM_CONDICOES,
                    "concentração de clientes",
                    listOf("Receita líquida anual"),
                ),
            criadaEm = 1,
            atualizadaEm = 1,
        )

    private fun caso() =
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
            emptyList(),
            listOf(
                FatoOculto("oculto", "fato confidencial não liberado", "pergunta específica", "risco"),
                FatoOculto("visto", "reinvestimento de dividendos", "pergunta", "impacto"),
            ),
            1,
        )
}
