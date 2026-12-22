package contraprova.progresso

import contraprova.analise.Nota
import contraprova.analise.Pergunta
import contraprova.analise.SessaoAnalise
import contraprova.analise.TipoNota
import contraprova.caso.*
import contraprova.ia.ErroIa
import contraprova.ia.Papel
import contraprova.ia.ProvedorIa
import contraprova.ia.TipoErroIa
import contraprova.ia.validarSchemaEstritoCompartilhado
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.decodeFromString
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import org.junit.Assert.*
import org.junit.Test

class MapeadorPontosCegosIaTest {
    private class Falso(
        private val resposta: String? = null,
        private val falha: Throwable? = null,
    ) : ProvedorIa {
        var prompt = ""
        var chamadas = 0

        override suspend fun gerarJson(
            papel: Papel,
            prompt: String,
            schema: String,
            timeoutSegundos: Long,
        ): String {
            chamadas++
            this.prompt = prompt
            falha?.let { throw it }
            return resposta!!
        }
    }

    @Test fun schemaEEstritoEUsaAsQuatroSituacoes() {
        val schema = Json.parseToJsonElement(MapeadorPontosCegosIa.SCHEMA)
        validarSchemaEstritoCompartilhado(schema)
        listOf("investigado", "esquecido", "nao_aplicavel", "informacao_insuficiente").forEach {
            assertTrue(MapeadorPontosCegosIa.SCHEMA.contains("\"$it\""))
        }
    }

    @Test fun duasEmpresasTemRiscosAplicaveisDistintos() =
        runBlocking {
            val varejo = caso("varejo", "varejo")
            val servicos = caso("servicos", "serviços")
            val mapaVarejo =
                MapeadorPontosCegosIa(
                    Falso(
                        resposta(
                            "sazonalidade" to
                                ponto("esquecido", observado = "Receita concentrada no fim do ano"),
                            "tributos_trabalhistas" to
                                ponto("nao_aplicavel", inferencia = "Empresa sem funcionários próprios"),
                        ),
                    ),
                ) { 1 }.mapear(varejo, sessao("varejo", "s1"))
            val mapaServicos =
                MapeadorPontosCegosIa(
                    Falso(
                        resposta(
                            "concentracao_clientes" to
                                ponto("esquecido", observado = "Um cliente responde por 70% da receita"),
                            "sazonalidade" to
                                ponto(
                                    "nao_aplicavel",
                                    inferencia = "Contratos mensais fixos",
                                ),
                        ),
                    ),
                ) { 1 }.mapear(servicos, sessao("servicos", "s2"))
            assertEquals(listOf("sazonalidade"), mapaVarejo.esquecidos)
            assertEquals(listOf("concentracao_clientes"), mapaServicos.esquecidos)
            assertEquals(
                SituacaoPonto.NAO_APLICAVEL,
                mapaServicos.pontos
                    .single {
                        it.id ==
                            "sazonalidade"
                    }.situacao,
            )
            assertEquals(CATALOGO_PONTOS.size, mapaVarejo.pontos.size)
            assertEquals(CATALOGO_PONTOS.size, mapaServicos.pontos.size)
        }

    @Test fun riscoIrrelevanteOuSemInformacaoNaoPenalizaNemEntraNaRecorrencia() =
        runBlocking {
            val mapas =
                (1..4).map { n ->
                    MapeadorPontosCegosIa(
                        Falso(
                            resposta(
                                "sazonalidade" to
                                    ponto("nao_aplicavel", inferencia = "Receita estável o ano todo"),
                                "partes_relacionadas" to
                                    ponto("informacao_insuficiente", inferencia = "Dossiê não informa"),
                                "ciclo_caixa" to
                                    ponto("esquecido", observado = "Prazo de recebimento de 90 dias"),
                            ),
                        ),
                    ) { n.toLong() }.mapear(caso("c$n", "serviços"), sessao("c$n", "s$n"))
                }
            mapas.forEach {
                assertEquals(listOf("ciclo_caixa"), it.esquecidos)
                assertEquals(listOf("ciclo_caixa"), it.esquecidosAplicaveis())
            }
            assertEquals(setOf("ciclo_caixa"), recorrentes(mapas, mapas.map { it.casoId }.toSet()))
        }

    @Test fun evidenciaDoGerenteEmFalaOuHipoteseEReconhecida() =
        runBlocking {
            val sessao =
                sessao("c", "s").copy(
                    perguntas =
                        listOf(
                            Pergunta(
                                "p1",
                                "Qual é o prazo médio de recebimento dos clientes?",
                                "SEGREDO_DA_IA",
                                emptyList(),
                                1,
                            ),
                        ),
                    notas =
                        listOf(
                            Nota(
                                "n1",
                                TipoNota.HIPOTESE,
                                "Hipótese: a receita depende de poucos contratos grandes",
                                emptyList(),
                                2,
                            ),
                        ),
                )
            val falso =
                Falso(
                    resposta(
                        "ciclo_caixa" to
                            ponto(
                                "investigado",
                                observado = "O gerente perguntou o prazo",
                                evidencia = "Qual é o PRAZO médio de recebimento",
                            ),
                        "concentracao_clientes" to
                            ponto(
                                "investigado",
                                observado = "Hipótese sobre poucos contratos",
                                evidencia = "a receita depende de poucos contratos grandes",
                            ),
                    ),
                )
            val mapa = MapeadorPontosCegosIa(falso) { 5 }.mapear(caso("c", "serviços"), sessao)
            assertEquals(setOf("ciclo_caixa", "concentracao_clientes"), mapa.cobertos.toSet())
            assertTrue(mapa.esquecidos.isEmpty())
            assertEquals(
                "Qual é o PRAZO médio de recebimento",
                mapa.pontos
                    .single {
                        it.id ==
                            "ciclo_caixa"
                    }.evidenciaGerente,
            )
            assertEquals(
                "O gerente perguntou o prazo",
                mapa.pontos
                    .single {
                        it.id == "ciclo_caixa"
                    }.observado,
            )
        }

    @Test fun coberturaSemTrechoLiteralDoGerenteEhRebaixadaComMotivo() =
        runBlocking {
            val sessao =
                sessao(
                    "c",
                    "s",
                ).copy(
                    perguntas =
                        listOf(
                            Pergunta(
                                "p1",
                                "Qual o prazo?",
                                "A IA explicou a sazonalidade da receita",
                                emptyList(),
                                1,
                            ),
                        ),
                )
            val falso =
                Falso(
                    resposta(
                        // trecho que só existe na resposta da IA ao gerente: não vale como cobertura
                        "sazonalidade" to
                            ponto("investigado", evidencia = "A IA explicou a sazonalidade da receita"),
                        "historico_pagamento" to
                            ponto("investigado", evidencia = "citação inventada pelo modelo"),
                        "documentos_faltantes" to ponto("esquecido", observado = ""),
                    ),
                )
            val mapa = MapeadorPontosCegosIa(falso) { 5 }.mapear(caso("c", "serviços"), sessao)
            assertTrue(mapa.cobertos.isEmpty())
            assertTrue(mapa.esquecidos.isEmpty())
            listOf("sazonalidade", "historico_pagamento", "documentos_faltantes").forEach { id ->
                val p = mapa.pontos.single { it.id == id }
                assertEquals(SituacaoPonto.INFORMACAO_INSUFICIENTE, p.situacao)
                assertTrue("sem motivo para $id", p.motivoAjuste.isNotBlank())
            }
        }

    @Test fun pontoNaoClassificadoNaoContaComoEsquecidoEETemMotivo() =
        runBlocking {
            val mapa =
                MapeadorPontosCegosIa(
                    Falso("""{"pontos":[],"riscosDoCaso":["Risco específico"]}"""),
                ) {
                    1
                }.mapear(caso("c", "serviços"), sessao("c", "s"))
            assertTrue(mapa.esquecidos.isEmpty())
            assertEquals(CATALOGO_PONTOS.size, mapa.pontos.size)
            assertTrue(
                mapa.pontos.all {
                    it.situacao == SituacaoPonto.INFORMACAO_INSUFICIENTE &&
                        it.motivoAjuste.isNotBlank()
                },
            )
        }

    @Test fun promptEntregaODossieEMantemEvidenciaSoDoGerente() =
        runBlocking {
            val falso = Falso(resposta())
            MapeadorPontosCegosIa(falso) {
                1
            }.mapear(
                caso("c", "serviços").copy(documentosFaltantes = listOf("Contrato social fictício")),
                sessao(
                    "c",
                    "s",
                ).copy(
                    perguntas =
                        listOf(
                            Pergunta("p", "Pergunta do gerente", "RESPOSTA_DA_IA", emptyList(), 1),
                        ),
                ),
            )
            assertTrue(falso.prompt.contains("Contrato social fictício"))
            assertTrue(falso.prompt.contains("Pergunta do gerente"))
            assertFalse(falso.prompt.contains("RESPOSTA_DA_IA"))
            assertTrue(falso.prompt.contains("SOMENTE dos textos do gerente"))
            assertTrue(falso.prompt.contains("observado"))
            assertTrue(falso.prompt.contains("inferencia"))
            assertTrue(falso.prompt.contains("atividade financeira"))
        }

    @Test fun mapaAntigoSemClassificacaoContinuaLegivelERecorrente() {
        val legado = """[{"casoId":"c1","sessaoId":"s1","esquecidos":["ciclo_caixa","sazonalidade"],"cobertos":[],"riscosDoCaso":["x"],"geradoEm":1,"sessaoAtualizadaEm":9}]"""
        val mapa = Json.decodeFromString<List<MapaPontosCegos>>(legado).single()
        assertTrue(mapa.pontos.isEmpty())
        assertEquals(listOf("ciclo_caixa", "sazonalidade"), mapa.esquecidosAplicaveis())
        val tres =
            (1..3).map {
                mapa.copy(casoId = "c$it", sessaoId = "s$it", geradoEm = it.toLong())
            }
        assertEquals(
            setOf("ciclo_caixa", "sazonalidade"),
            recorrentes(
                tres,
                tres
                    .map {
                        it.casoId
                    }.toSet(),
            ),
        )
        val novo =
            mapa.copy(
                pontos =
                    listOf(
                        ClassificacaoPonto("ciclo_caixa", SituacaoPonto.ESQUECIDO),
                        ClassificacaoPonto("sazonalidade", SituacaoPonto.NAO_APLICAVEL),
                    ),
            )
        assertEquals(novo, Json.decodeFromString<MapaPontosCegos>(Json.encodeToString(novo)))
        assertEquals(listOf("ciclo_caixa"), novo.esquecidosAplicaveis())
    }

    @Test fun errosDoProvedorSaoPreservados() =
        runBlocking {
            listOf(TipoErroIa.SEM_INTERNET, TipoErroIa.AUTENTICACAO, TipoErroIa.COTA).forEach { tipo ->
                val original = ErroIa("falha $tipo", tipo)
                val capturado =
                    try {
                        MapeadorPontosCegosIa(
                            Falso(falha = original),
                        ).mapear(caso("c", "serviços"), sessao("c", "s"))
                        null
                    } catch (
                        e: ErroIa,
                    ) {
                        e
                    }
                assertSame(original, capturado)
                assertEquals(tipo, capturado!!.tipo)
            }
        }

    @Test fun cancelamentoEPropagadoEOutrasFalhasNaoViramFormatoInvalido() =
        runBlocking {
            try {
                MapeadorPontosCegosIa(
                    Falso(falha = CancellationException("cancelado")),
                ).mapear(caso("c", "serviços"), sessao("c", "s"))
                fail("cancelamento engolido")
            } catch (
                _: CancellationException,
            ) {
            }
            try {
                MapeadorPontosCegosIa(
                    Falso(falha = IllegalStateException("bug")),
                ).mapear(caso("c", "serviços"), sessao("c", "s"))
                fail("falha engolida")
            } catch (
                e: IllegalStateException,
            ) {
                assertEquals("bug", e.message)
            }
        }

    @Test fun evidenciaIgnoraPontuacaoDoTrechoDoGerente() =
        runBlocking {
            val sessao =
                sessao(
                    "c",
                    "s",
                ).copy(
                    perguntas =
                        listOf(
                            Pergunta("p1", "Qual é o prazo médio de recebimento?", "ok", emptyList(), 1),
                        ),
                )
            val mapa =
                MapeadorPontosCegosIa(
                    Falso(
                        resposta(
                            "ciclo_caixa" to ponto("investigado", evidencia = "prazo médio."),
                        ),
                    ),
                ) { 5 }.mapear(caso("c", "serviços"), sessao)
            assertEquals(listOf("ciclo_caixa"), mapa.cobertos)
        }

    @Test fun riscosVaziosSaoIgnoradosEListaMaiorQueTresECortada() =
        runBlocking {
            val mapa =
                MapeadorPontosCegosIa(
                    Falso(
                        """{"pontos":[],"riscosDoCaso":[" ","Primeiro","Segundo","Terceiro","Quarto"]}""",
                    ),
                ) {
                    1
                }.mapear(caso("c", "serviços"), sessao("c", "s"))
            assertEquals(listOf("Primeiro", "Segundo", "Terceiro"), mapa.riscosDoCaso)
            try {
                MapeadorPontosCegosIa(
                    Falso("""{"pontos":[],"riscosDoCaso":[" ","\t"]}"""),
                ).mapear(caso("c", "serviços"), sessao("c", "s"))
                fail("só vazios")
            } catch (
                e: ErroIa,
            ) {
                assertEquals(TipoErroIa.AVALIACAO_INVALIDA, e.tipo)
            }
        }

    @Test fun respostaInvalidaViraErroDeFormato() =
        runBlocking {
            listOf(
                "nao é json",
                """{"pontos":[{"id":"ciclo_caixa","situacao":"talvez","observado":"","inferencia":"","evidenciaGerente":""}],"riscosDoCaso":["x"]}""",
                """{"pontos":[]}""",
            ).forEach { bruto ->
                try {
                    MapeadorPontosCegosIa(Falso(bruto)).mapear(caso("c", "serviços"), sessao("c", "s"))
                    fail("aceitou $bruto")
                } catch (
                    e: ErroIa,
                ) {
                    assertEquals(TipoErroIa.AVALIACAO_INVALIDA, e.tipo)
                }
            }
            try {
                MapeadorPontosCegosIa(
                    Falso("""{"pontos":[],"riscosDoCaso":[]}"""),
                ).mapear(caso("c", "serviços"), sessao("c", "s"))
                fail("sem riscos")
            } catch (
                e: ErroIa,
            ) {
                assertEquals(TipoErroIa.AVALIACAO_INVALIDA, e.tipo)
            }
        }

    private fun ponto(
        situacao: String,
        observado: String = "",
        inferencia: String = "",
        evidencia: String = "",
    ) = """{"situacao":"$situacao","observado":"$observado","inferencia":"$inferencia","evidenciaGerente":"$evidencia"}"""

    /** Resposta completa: os pontos citados como informados e todo o resto do catálogo como informação insuficiente. */
    private fun resposta(vararg pontos: Pair<String, String>): String {
        val dados = pontos.toMap()
        val itens =
            CATALOGO_PONTOS.map { it.id }.joinToString(",") { id ->
                """{"id":"$id",${(dados[id] ?: ponto("informacao_insuficiente")).removePrefix("{")}"""
            }
        return """{"pontos":[$itens],"riscosDoCaso":["Risco específico fictício"]}"""
    }

    private fun sessao(
        caso: String,
        id: String,
    ) = SessaoAnalise(id, caso, criadaEm = 1, atualizadaEm = 1)

    private fun caso(
        id: String,
        setor: String,
    ) = Caso(
        id,
        Empresa(
            "Fictícia $id",
            "Fictícia $id LTDA",
            setor,
            "Cidade/BR",
            2000,
            5,
            "História fictícia",
        ),
        Nivel.INICIANTE,
        false,
        Pedido(
            "capital de giro",
            1000,
            12,
            "estoque",
            0,
        ),
        Dre("2025", 10000, 0, 10000, 5000, 2000, 3000, 0, 0, 3000),
        Balanco("2025", 100, 100, 200, 50, 50, 100, 200, 30, 30, 30),
        FluxoCaixa(
            "2025",
            3000,
            500,
            700,
        ),
        emptyList(),
        emptyList(),
        emptyList(),
        emptyList(),
        1,
    )
}
