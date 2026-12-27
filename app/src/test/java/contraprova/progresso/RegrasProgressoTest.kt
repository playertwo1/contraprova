package contraprova.progresso

import contraprova.analise.*
import contraprova.caso.*
import contraprova.conversa.*
import contraprova.dados.ChaveRevisaoEntidade
import contraprova.dados.CicloEntidade
import contraprova.dados.ContagemRetencao
import contraprova.dados.DiarioEntidade
import contraprova.dados.MapaEntidade
import contraprova.dados.ProgressoDao
import contraprova.dados.RevisaoEntidade
import contraprova.dados.TrechoEntidade
import contraprova.ia.Papel
import contraprova.ia.ProvedorIa
import contraprova.ia.validarSchemaEstritoCompartilhado
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.Json
import org.junit.Assert.*
import org.junit.Test
import java.time.Instant
import java.time.ZoneId

class RegrasProgressoTest {
    @Test fun recorrenciaContaTresDosDezCasosNovos() {
        val mapas = (1..10).map { mapa("c$it", listOf("concentracao_clientes"), it.toLong()) }
        assertEquals(
            setOf("concentracao_clientes"),
            recorrentes(
                mapas,
                mapas
                    .map {
                        it.casoId
                    }.toSet(),
            ),
        )
    }

    @Test fun recorrenciaNaoContaDuasOcorrencias() {
        val mapas =
            (1..10).map {
                mapa(
                    "c$it",
                    if (it <=
                        2
                    ) {
                        listOf("ciclo_caixa")
                    } else {
                        emptyList()
                    },
                    it.toLong(),
                )
            }
        assertTrue(recorrentes(mapas, mapas.map { it.casoId }.toSet()).isEmpty())
    }

    @Test fun recorrenciaIgnoraMapasRepetidosDoMesmoCasoUsandoOPrimeiro() {
        val mapas =
            listOf(
                mapa("a", emptyList(), 1),
                mapa("a", listOf("sazonalidade"), 2),
                mapa("b", listOf("sazonalidade"), 3),
                mapa("c", listOf("sazonalidade"), 4),
            )
        assertTrue(recorrentes(mapas, setOf("a", "b", "c")).isEmpty())
    }

    @Test fun recorrenciaConsideraSomenteOsDezCasosNovosMaisRecentes() {
        val mapas =
            (1..12).map {
                mapa(
                    "c$it",
                    if (it <= 3 ||
                        it == 4
                    ) {
                        listOf("historico_pagamento")
                    } else {
                        emptyList()
                    },
                    it.toLong(),
                )
            }
        assertTrue(recorrentes(mapas, mapas.map { it.casoId }.toSet()).isEmpty())
    }

    @Test fun revisaoAgendaUmTresESeteDiasESuprimeDuplicataAberta() {
        val primeiro =
            agendar(
                emptyList(),
                OrigemRevisao.PONTO_CEGO,
                "ciclo_caixa",
                "Ciclo de caixa",
                0,
            ) {
                "r1"
            }.single()
        assertEquals(DIA_MS, primeiro.proximaEm)
        assertEquals(
            listOf(primeiro),
            agendar(listOf(primeiro), OrigemRevisao.PONTO_CEGO, "ciclo_caixa", "Outro", 0) {
                "r2"
            },
        )
        val segundo = concluir(primeiro, primeiro.proximaEm)
        assertEquals(1, segundo.etapa)
        assertEquals(DIA_MS * 4, segundo.proximaEm)
        val terceiro = concluir(segundo, segundo.proximaEm)
        assertEquals(2, terceiro.etapa)
        assertEquals(DIA_MS * 11, terceiro.proximaEm)
        val final = concluir(terceiro, terceiro.proximaEm)
        assertTrue(final.concluido)
        assertEquals(listOf(primeiro), pendentes(listOf(primeiro), DIA_MS))
    }

    @Test fun reabrirAvaliacaoConcluidaNaoReagendaRevisaoB12() {
        val concluido =
            ItemRevisao(
                "r1",
                OrigemRevisao.CONVERSA,
                "msg-7",
                "Ponto fraco",
                etapa = 3,
                proximaEm = 5,
                concluido = true,
            )
        val aposReabrir =
            agendar(
                listOf(concluido),
                OrigemRevisao.CONVERSA,
                "msg-7",
                "Ponto fraco",
                99 * DIA_MS,
            ) { "novo" }
        assertEquals(listOf(concluido), aposReabrir)
        // Outro comentário ou outra origem com a mesma referência continuam agendando normalmente.
        assertEquals(
            2,
            agendar(listOf(concluido), OrigemRevisao.CONVERSA, "msg-8", "Outro", 0) {
                "r2"
            }.size,
        )
        assertEquals(
            2,
            agendar(listOf(concluido), OrigemRevisao.PONTO_CEGO, "msg-7", "Outro", 0) {
                "r3"
            }.size,
        )
    }

    @Test fun metricasD9ContaSessoesDeDezAVinteMinutosNaSemanaLocal() {
        val zone = ZoneId.of("America/Sao_Paulo")
        val agora = Instant.parse("2026-12-09T15:00:00Z").toEpochMilli()
        val semana = Instant.parse("2026-12-08T14:00:00Z").toEpochMilli()
        val fora = Instant.parse("2026-12-06T14:00:00Z").toEpochMilli()
        val analises =
            listOf(
                analise("a1", "caso1", semana, true),
                analise("a2", "caso1", semana, false),
                analise("a3", "caso2", semana, false),
                analise("a4", "caso3", fora, true),
            )
        val conversas =
            listOf(
                conversa("v1", "caso1", semana),
                conversa("v2", "caso4", fora),
                conversa("v3", "caso5", semana),
            )

        fun minutos(n: Long) = listOf(TrechoAtivo(0, n * 60_000))
        val tempos =
            mapOf(
                "a1" to minutos(15),
                "a2" to minutos(10),
                "a3" to listOf(TrechoAtivo(0, 599_000)), // 9:59: fora da faixa
                "a4" to minutos(15),
                "v1" to minutos(20),
                "v2" to minutos(15), // v2 e a4 são de domingo, fora da semana
                // v3 não tem trecho medido: não conta
            )
        val m = metricasD9(emptyList(), analises, conversas, emptyList(), agora, zone, tempos)
        assertEquals(3, m.sessoesNaSemana) // a1, a2 e v1
        assertEquals(3, m.metaSemanal)
        assertNull(m.ciclo)
    }

    @Test fun mapeadorDescartaIdsInvalidosENaoEnviaRespostaDaIa() =
        runBlocking {
            val falso =
                ProvedorFalso(
                    """{"pontos":[{"id":"ciclo_caixa","situacao":"investigado","observado":"Prazo médio perguntado","inferencia":"","evidenciaGerente":"Qual o prazo médio?"},{"id":"inventado","situacao":"esquecido","observado":"x","inferencia":"","evidenciaGerente":""}],"riscosDoCaso":["Prazo de recebimento pode pressionar o caixa."]}""",
                )
            val sessao =
                sessao(
                    "c1",
                    "s1",
                ).copy(
                    perguntas =
                        listOf(
                            Pergunta("p", "Qual o prazo médio?", "SEGREDO_DA_IA", emptyList(), 1),
                        ),
                )
            val mapa = MapeadorPontosCegosIa(falso) { 42 }.mapear(caso("c1"), sessao)
            assertEquals(listOf("ciclo_caixa"), mapa.cobertos)
            assertTrue(mapa.esquecidos.isEmpty())
            assertEquals(CATALOGO_PONTOS.map { it.id }, mapa.pontos.map { it.id })
            assertFalse(falso.prompt.contains("SEGREDO_DA_IA"))
            assertTrue(falso.prompt.contains("Qual o prazo médio?"))
            assertEquals(Papel.AVALIADOR, falso.papel)
            validarSchemaEstritoCompartilhado(Json.parseToJsonElement(falso.schema))
        }

    @Test fun mapeadorRejeitaSchemaComCampoExtra() =
        runBlocking {
            val falso =
                ProvedorFalso("""{"pontos":[],"riscosDoCaso":["Risco específico"],"extra":true}""")
            try {
                MapeadorPontosCegosIa(falso).mapear(caso("c"), sessao("c", "s"))
                fail("schema extra aceito")
            } catch (
                _: contraprova.ia.ErroIa,
            ) {
            }
        }

    @Test fun registroIlegivelEhIgnoradoNaLeituraMasPreservado() =
        runBlocking {
            val dao =
                DaoFalso().apply {
                    mapas["s-ruim"] = MapaEntidade("s-ruim", "c", 1, "{corrompido")
                }
            val arquivo = ArquivoProgressoRoom(dao)
            assertTrue(arquivo.mapas().isEmpty())
            arquivo.salvarMapa(mapa("bom", listOf("ciclo_caixa"), 2))
            assertEquals(listOf("sbom"), arquivo.mapas().map { it.sessaoId })
            assertEquals("{corrompido", dao.mapas["s-ruim"]?.dados)
        }

    @Test fun salvarRevisoesEDiarioNuncaApagamRegistrosIlegiveis() =
        runBlocking {
            val dao =
                DaoFalso().apply {
                    revisoes["ruim"] = RevisaoEntidade("ruim", 1, false, "[]")
                    diario["ruim"] = DiarioEntidade("ruim", 1, "nada")
                }
            val arquivo = ArquivoProgressoRoom(dao)
            arquivo.salvarRevisoes(
                listOf(ItemRevisao("r1", OrigemRevisao.PONTO_CEGO, "ciclo_caixa", "texto", 0, 5)),
            )
            arquivo.salvarDiario(listOf(EntradaDiario("d1", "anotação", null, 7)))
            assertEquals(listOf("r1"), arquivo.revisoes().map { it.id })
            assertEquals(listOf("d1"), arquivo.diario().map { it.id })
            assertEquals(setOf("ruim", "r1"), dao.revisoes.keys)
            assertEquals(setOf("ruim", "d1"), dao.diario.keys)
        }

    @Test fun registrosIndividuaisIdaEVoltaESubstituemPorIdentificador() =
        runBlocking {
            val arquivo = ArquivoProgressoRoom(DaoFalso())
            arquivo.salvarMapa(mapa("1", listOf("a"), 1))
            arquivo.salvarMapa(mapa("1", listOf("b"), 2))
            assertEquals(listOf(listOf("b")), arquivo.mapas().map { it.esquecidos })
            val item = ItemRevisao("r1", OrigemRevisao.CONVERSA, "m1", "t", 1, 9, concluido = true)
            arquivo.salvarRevisoes(listOf(item))
            arquivo.salvarRevisoes(listOf(item.copy(etapa = 3)))
            assertEquals(listOf(item.copy(etapa = 3)), arquivo.revisoes())
        }

    private class ProvedorFalso(
        private val resposta: String,
    ) : ProvedorIa {
        var prompt = ""
        var schema = ""
        var papel: Papel? = null

        override suspend fun gerarJson(
            papel: Papel,
            prompt: String,
            schema: String,
            timeoutSegundos: Long,
        ): String {
            this.papel = papel
            this.prompt = prompt
            this.schema = schema
            return resposta
        }
    }

    private class DaoFalso : ProgressoDao {
        val mapas = linkedMapOf<String, MapaEntidade>()
        val revisoes = linkedMapOf<String, RevisaoEntidade>()
        val diario = linkedMapOf<String, DiarioEntidade>()

        override suspend fun salvarMapas(itens: List<MapaEntidade>) {
            itens.forEach {
                mapas[it.sessaoId] =
                    it
            }
        }

        override suspend fun mapas() = mapas.values.toList()

        override suspend fun mapaPorSessao(sessaoId: String) = mapas[sessaoId]

        override suspend fun salvarRevisao(item: RevisaoEntidade) {
            revisoes[item.id] = item
        }

        override suspend fun salvarRevisoes(itens: List<RevisaoEntidade>) {
            itens.forEach {
                revisoes[it.id] =
                    it
            }
        }

        override suspend fun revisoes() = revisoes.values.toList()

        override suspend fun retencaoRevisoes() =
            ContagemRetencao(
                naoLembrei = revisoes.values.sumOf { it.naoLembrei },
                parcial = revisoes.values.sumOf { it.parcial },
                acertei = revisoes.values.sumOf { it.acertei },
                facil = revisoes.values.sumOf { it.facil },
            )

        override suspend fun chavesExistentes(
            origem: String,
            referencias: List<String>,
        ): List<ChaveRevisaoEntidade> {
            val alvo = referencias.toSet()
            return revisoes.values
                .filter { it.origem == origem && it.referencia in alvo }
                .map { ChaveRevisaoEntidade(it.origem, it.referencia) }
        }

        override suspend fun revisaoPorId(id: String) = revisoes[id]

        override suspend fun revisoesPendentes(agora: Long) =
            revisoes.values
                .filter {
                    !it.concluido && !it.suspenso && it.proximaEm <= agora
                }.sortedBy { it.proximaEm }

        override suspend fun revisoesProximas(
            agora: Long,
            ate: Long?,
        ) = revisoes.values
            .filter {
                !it.concluido && !it.suspenso && it.proximaEm > agora && (ate == null || it.proximaEm <= ate)
            }.sortedBy { it.proximaEm }

        override suspend fun revisoesSuspensas() =
            revisoes.values
                .filter { !it.concluido && it.suspenso }
                .sortedBy { it.proximaEm }

        override suspend fun excluirRevisao(id: String) {
            revisoes.remove(id)
        }

        override suspend fun contarRevisoesPendentes(agora: Long) = revisoes.values.count { !it.concluido && !it.suspenso && it.proximaEm <= agora }

        override suspend fun salvarEntradaDiario(item: DiarioEntidade) {
            diario[item.id] = item
        }

        override suspend fun salvarDiario(itens: List<DiarioEntidade>) {
            itens.forEach {
                diario[it.id] =
                    it
            }
        }

        override suspend fun diario() = diario.values.toList()

        override suspend fun diarioOrdenado() = diario.values.sortedByDescending { it.criadaEm }

        val ciclos = linkedMapOf<String, CicloEntidade>()
        val trechos = linkedMapOf<String, TrechoEntidade>()

        override suspend fun salvarCiclos(itens: List<CicloEntidade>) {
            itens.forEach {
                ciclos[it.id] =
                    it
            }
        }

        override suspend fun ciclos() = ciclos.values.sortedBy { it.inicioMs }

        override suspend fun salvarTrechos(itens: List<TrechoEntidade>) {
            itens.forEach {
                trechos[it.id] =
                    it
            }
        }

        override suspend fun trechos() = trechos.values.toList()
    }

    private fun mapa(
        caso: String,
        esquecidos: List<String>,
        em: Long,
    ) = MapaPontosCegos(caso, "s$caso", esquecidos, emptyList(), emptyList(), em)

    private fun analise(
        id: String,
        caso: String,
        em: Long,
        respondeSim: Boolean,
    ) = sessao(caso, id).copy(
        resposta =
            if (respondeSim) {
                RespostaContraprova(
                    Escolha.SUSTENTO,
                    "argumento",
                    naoTinhaPensado = true,
                    respondidaEm = em,
                )
            } else {
                null
            },
        avaliacao = avaliacao(em),
    )

    private fun sessao(
        caso: String,
        id: String,
    ) = SessaoAnalise(id, caso, criadaEm = 1, atualizadaEm = 1)

    private fun conversa(
        id: String,
        caso: String,
        em: Long,
    ) = SessaoConversa(
        id,
        caso,
        avaliacao = AvaliacaoConversa(emptyList(), 0, "", emptyList(), em),
        criadaEm = 1,
        atualizadaEm = 1,
    )

    private fun avaliacao(em: Long) = Avaliacao(emptyList(), 0, emptyList(), emptyList(), emptyList(), emptyList(), em)

    private fun caso(id: String) =
        Caso(
            id,
            Empresa(
                "Fictícia",
                "Fictícia LTDA",
                "varejo",
                "São Paulo/SP",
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

    companion object {
        private const val DIA_MS = 86_400_000L
    }
}
