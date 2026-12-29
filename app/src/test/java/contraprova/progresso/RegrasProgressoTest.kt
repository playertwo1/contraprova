package contraprova.progresso

import androidx.compose.ui.graphics.Color
import contraprova.analise.*
import contraprova.caso.*
import contraprova.conversa.*
import contraprova.dados.ChaveRevisaoEntidade
import contraprova.dados.CicloEntidade
import contraprova.dados.ConfigApp
import contraprova.dados.ContagemRetencao
import contraprova.dados.DiarioEntidade
import contraprova.dados.MapaEntidade
import contraprova.dados.ProgressoDao
import contraprova.dados.RepositorioConfig
import contraprova.dados.RevisaoEntidade
import contraprova.dados.TrechoEntidade
import contraprova.ia.Papel
import contraprova.ia.ProvedorIa
import contraprova.ia.validarSchemaEstritoCompartilhado
import contraprova.lembretes.decidirLembreteDoDia
import contraprova.ui.CoresContraprova
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.Json
import org.junit.Assert.*
import org.junit.Test
import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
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

    @Test
    fun sequenciaDiariaContaDiasConsecutivosERecordeDeAnalisesEConversas() {
        val zona = ZoneId.of("America/Sao_Paulo")
        val analises =
            listOf(
                analise("a1", "c1", emDataHora(2026, 12, 1, 10, 0, zona), false),
                analise("a2", "c2", emDataHora(2026, 12, 2, 14, 0, zona), false),
                analise("a3", "c3", emDataHora(2026, 12, 3, 18, 0, zona), false),
                analise("a4", "c4", emDataHora(2026, 12, 4, 9, 0, zona), false),
                // Lacuna de 3 dias (5, 6, 7) quebra a sequência anterior
                analise("a5", "c5", emDataHora(2026, 12, 8, 11, 0, zona), false),
            )
        val conversas =
            listOf(
                conversa("v1", "c5", emDataHora(2026, 12, 9, 15, 0, zona)),
            )
        val agora = emDataHora(2026, 12, 9, 20, 0, zona)

        val resultado = calcularSequencia(analises, conversas, agora, zona)

        assertEquals(2, resultado.resumo.diasConsecutivos)
        assertEquals(4, resultado.resumo.melhorSequenciaDias)
        assertTrue(resultado.resumo.praticouHoje)
        assertFalse(resultado.resumo.protecaoUsadaNaSemana)
        assertFalse(resultado.houveNovaProtecao)
    }

    @Test
    fun protecaoSemanalAutomaticaPreservaSequenciaEmUmDiaPerdidoEMarcaFaixa() {
        val zona = ZoneId.of("America/Sao_Paulo")
        // Segunda 07/12, Terça 08/12, pula Quarta 09/12, Quinta 10/12 e Sexta 11/12
        val analises =
            listOf(
                analise("a1", "c1", emDataHora(2026, 12, 7, 10, 0, zona), false),
                analise("a2", "c2", emDataHora(2026, 12, 8, 10, 0, zona), false),
                analise("a3", "c3", emDataHora(2026, 12, 10, 10, 0, zona), false),
                analise("a4", "c4", emDataHora(2026, 12, 11, 10, 0, zona), false),
            )
        val agora = emDataHora(2026, 12, 11, 18, 0, zona)

        val resultado = calcularSequencia(analises, emptyList(), agora, zona)

        assertEquals(4, resultado.resumo.diasConsecutivos)
        assertEquals(4, resultado.resumo.melhorSequenciaDias)
        assertTrue(resultado.resumo.protecaoUsadaNaSemana)
        assertEquals(DayOfWeek.WEDNESDAY, resultado.resumo.diaProtecaoNaSemana)
        assertTrue(resultado.houveNovaProtecao)
        assertEquals(listOf("2026-12-09"), resultado.diasProtegidosAtualizados)
        assertEquals(
            EstadoDiaSequencia.PROTEGIDO,
            resultado.resumo.diasDaSemana
                .first { it.diaSemana == DayOfWeek.WEDNESDAY }
                .estado,
        )
        assertEquals(
            EstadoDiaSequencia.PRATICADO,
            resultado.resumo.diasDaSemana
                .first { it.diaSemana == DayOfWeek.MONDAY }
                .estado,
        )
        assertEquals(
            EstadoDiaSequencia.VAZIO,
            resultado.resumo.diasDaSemana
                .first { it.diaSemana == DayOfWeek.SATURDAY }
                .estado,
        )
    }

    @Test
    fun doisDiasPerdidosSemProtecaoZeramSequenciaENaoConsomemNovaProtecaoNaMesmaSemana() {
        val zona = ZoneId.of("America/Sao_Paulo")
        // Segunda 07/12, Terça 08/12; Quarta 09/12 protegida; Quinta 10/12 também perdida; hoje Sexta 11/12 sem prática
        val analises =
            listOf(
                analise("a1", "c1", emDataHora(2026, 12, 7, 10, 0, zona), false),
                analise("a2", "c2", emDataHora(2026, 12, 8, 10, 0, zona), false),
            )
        val agora = emDataHora(2026, 12, 11, 18, 0, zona)

        val resultado =
            calcularSequencia(
                analises = analises,
                conversas = emptyList(),
                agora = agora,
                zona = zona,
                diasProtegidosSalvos = listOf("2026-12-09"),
            )

        assertEquals(0, resultado.resumo.diasConsecutivos)
        assertEquals(2, resultado.resumo.melhorSequenciaDias)
        assertTrue(resultado.resumo.protecaoUsadaNaSemana)
        assertFalse(resultado.houveNovaProtecao)
        assertEquals(listOf("2026-12-09"), resultado.diasProtegidosAtualizados)
    }

    @Test
    fun semanasConsecutivasNaMetaContamApenasSessoesNaFaixaDeDezAVinteMinutos() {
        val zona = ZoneId.of("America/Sao_Paulo")
        // Semana 1: 30/11..06/12 (3 sessões de 15 min)
        // Semana 2: 07/12..13/12 (3 sessões de 12 min)
        // Semana atual (14/12..20/12): 2 sessões de 15 min + 1 sessão de 5 min (fora da faixa)
        val analises =
            listOf(
                analise("w1-1", "c1", emDataHora(2026, 11, 30, 10, 0, zona), false),
                analise("w1-2", "c2", emDataHora(2026, 12, 2, 10, 0, zona), false),
                analise("w1-3", "c3", emDataHora(2026, 12, 4, 10, 0, zona), false),
                analise("w2-1", "c4", emDataHora(2026, 12, 7, 10, 0, zona), false),
                analise("w2-2", "c5", emDataHora(2026, 12, 9, 10, 0, zona), false),
                analise("w2-3", "c6", emDataHora(2026, 12, 11, 10, 0, zona), false),
                analise("w3-1", "c7", emDataHora(2026, 12, 14, 10, 0, zona), false),
                analise("w3-2", "c8", emDataHora(2026, 12, 15, 10, 0, zona), false),
                analise("w3-curta", "c9", emDataHora(2026, 12, 16, 10, 0, zona), false),
            )
        val tempos =
            mapOf(
                "w1-1" to listOf(TrechoAtivo(0, 15 * 60_000L)),
                "w1-2" to listOf(TrechoAtivo(0, 15 * 60_000L)),
                "w1-3" to listOf(TrechoAtivo(0, 15 * 60_000L)),
                "w2-1" to listOf(TrechoAtivo(0, 12 * 60_000L)),
                "w2-2" to listOf(TrechoAtivo(0, 12 * 60_000L)),
                "w2-3" to listOf(TrechoAtivo(0, 12 * 60_000L)),
                "w3-1" to listOf(TrechoAtivo(0, 15 * 60_000L)),
                "w3-2" to listOf(TrechoAtivo(0, 15 * 60_000L)),
                "w3-curta" to listOf(TrechoAtivo(0, 5 * 60_000L)),
            )
        val agora = emDataHora(2026, 12, 16, 18, 0, zona)

        val d9 = metricasD9(emptyList(), analises, emptyList(), emptyList(), agora, zona, tempos)

        assertEquals(2, d9.sessoesNaSemana)
        assertEquals(2, d9.sequencia.semanasConsecutivasNaMeta)

        // Ao completar a 3ª sessão válida na semana atual, sobe para 3 semanas seguidas
        val comTerceira = analises + analise("w3-3", "c10", emDataHora(2026, 12, 16, 17, 0, zona), false)
        val temposAtualizados = tempos + ("w3-3" to listOf(TrechoAtivo(0, 15 * 60_000L)))
        val d9Atualizado = metricasD9(emptyList(), comTerceira, emptyList(), emptyList(), agora, zona, temposAtualizados)
        assertEquals(3, d9Atualizado.sessoesNaSemana)
        assertEquals(3, d9Atualizado.sequencia.semanasConsecutivasNaMeta)
    }

    @Test
    fun fronteiraDeMeiaNoiteEFusoHorarioRespeitaZonaLocalENaoGastaProtecaoDuplicada() =
        runBlocking {
            val zonaSp = ZoneId.of("America/Sao_Paulo")
            val zonaUtc = ZoneId.of("UTC")
            // 2026-12-09T01:30Z = 08/12 22:30 em São Paulo, mas 09/12 01:30 em UTC
            val sessaoNoiteSp = Instant.parse("2026-12-09T01:30:00Z").toEpochMilli()
            // 2026-12-10T02:00Z = 09/12 23:00 em São Paulo, mas 10/12 02:00 em UTC
            val agora = Instant.parse("2026-12-10T02:00:00Z").toEpochMilli()
            val analises = listOf(analise("a1", "c1", sessaoNoiteSp, false))

            val emSp = calcularSequencia(analises, emptyList(), agora, zonaSp)
            val emUtc = calcularSequencia(analises, emptyList(), agora, zonaUtc)

            // Em São Paulo: praticou 08/12 e agora é 09/12 -> 1 dia seguido, hoje em aberto
            assertEquals(1, emSp.resumo.diasConsecutivos)
            assertFalse(emSp.resumo.praticouHoje)
            // Em UTC: praticou 09/12 e agora é 10/12 -> também 1 dia seguido, hoje em aberto
            assertEquals(1, emUtc.resumo.diasConsecutivos)
            assertFalse(emUtc.resumo.praticouHoje)

            // Leituras antes da prática de hoje não gravam proteção; após a prática de hoje gravam uma única vez
            val segunda = emDataHora(2026, 12, 7, 10, 0, zonaSp)
            val terca = emDataHora(2026, 12, 8, 10, 0, zonaSp)
            val quinta = emDataHora(2026, 12, 10, 12, 0, zonaSp)
            var salvamentos = 0
            var atualizacoes = 0
            var configSalva = ConfigApp(lembretesAtivos = true)
            val repoConfig =
                object : RepositorioConfig {
                    override suspend fun carregar(): ConfigApp = configSalva

                    override suspend fun salvar(c: ConfigApp) {
                        salvamentos++
                        configSalva = c
                    }

                    override suspend fun atualizar(transformar: (ConfigApp) -> ConfigApp): ConfigApp {
                        atualizacoes++
                        val nova = transformar(configSalva)
                        configSalva = nova
                        return nova
                    }
                }
            val dao = DaoFalso()
            val casosArquivo =
                object : ArquivoCasos {
                    override suspend fun salvar(caso: Caso) = Unit

                    override suspend fun buscar(id: String): Caso? = null

                    override suspend fun listar(): List<Caso> = emptyList()

                    override suspend fun marcarFraco(
                        id: String,
                        motivo: String,
                        agora: Long,
                    ) = Unit
                }
            val sessoesLista =
                mutableListOf(
                    analise("s1", "c1", segunda, false),
                    analise("s2", "c2", terca, false),
                )
            val sessoesArquivo =
                object : ArquivoSessoes {
                    override suspend fun salvar(sessao: SessaoAnalise) = Unit

                    override suspend fun buscar(id: String): SessaoAnalise? = null

                    override suspend fun listar(): List<SessaoAnalise> = sessoesLista.toList()

                    override suspend fun doCaso(casoId: String): SessaoAnalise? = null
                }
            val conversasArquivo =
                object : ArquivoConversas {
                    override suspend fun salvar(sessao: SessaoConversa) = Unit

                    override suspend fun buscar(id: String): SessaoConversa? = null

                    override suspend fun listar(): List<SessaoConversa> = emptyList()

                    override suspend fun doCaso(casoId: String): SessaoConversa? = null
                }
            val mapeador =
                object : MapeadorPontosCegos {
                    override val catalogo: List<PontoChave> = emptyList()

                    override suspend fun mapear(
                        caso: Caso,
                        sessao: SessaoAnalise,
                    ): MapaPontosCegos = error("não usado")
                }
            val servico =
                ServicoProgressoPadrao(
                    arquivo = ArquivoProgressoRoom(dao),
                    casos = casosArquivo,
                    sessoes = sessoesArquivo,
                    conversas = conversasArquivo,
                    mapeador = mapeador,
                    agora = { quinta },
                    zona = zonaSp,
                    config = repoConfig,
                )

            // Sem prática hoje: resumoSequencia, resumoInicio, metricas e decidirLembreteDoDia não gravam nada
            val resumoSemPratica = servico.resumoSequencia(quinta)
            val inicioSemPratica = servico.resumoInicio(quinta)
            val metricasSemPratica = servico.metricas(quinta)
            val lembreteSemPratica = decidirLembreteDoDia(configSalva, servico, quinta)

            assertEquals(2, resumoSemPratica.diasConsecutivos)
            assertFalse(resumoSemPratica.protecaoUsadaNaSemana)
            assertTrue(resumoSemPratica.protecaoPendenteHoje)
            assertEquals(DayOfWeek.WEDNESDAY, resumoSemPratica.diaProtecaoPendente)
            assertEquals(
                EstadoDiaSequencia.PROTECAO_PENDENTE,
                resumoSemPratica.diasDaSemana.first { it.diaSemana == DayOfWeek.WEDNESDAY }.estado,
            )
            assertEquals(resumoSemPratica, inicioSemPratica.metricas.sequencia)
            assertEquals(resumoSemPratica, metricasSemPratica.sequencia)
            assertNotNull(lembreteSemPratica)
            assertTrue(lembreteSemPratica!!.mensagem.contains("proteção semanal"))
            assertEquals(0, salvamentos)
            assertEquals(0, atualizacoes)
            assertEquals(emptyList<String>(), configSalva.diasProtegidosSequencia)

            // Após completar uma sessão avaliada na quinta, grava quarta uma única vez e mantém a sequência
            sessoesLista.add(analise("s3", "c3", quinta, false))
            val primeiraCarga = servico.metricas(quinta)
            val segundaCarga = servico.metricas(quinta)

            assertEquals(3, primeiraCarga.sequencia.diasConsecutivos)
            assertTrue(primeiraCarga.sequencia.praticouHoje)
            assertTrue(primeiraCarga.sequencia.protecaoUsadaNaSemana)
            assertFalse(primeiraCarga.sequencia.protecaoPendenteHoje)
            assertNull(primeiraCarga.sequencia.diaProtecaoPendente)
            assertEquals(DayOfWeek.WEDNESDAY, primeiraCarga.sequencia.diaProtecaoNaSemana)
            assertEquals(primeiraCarga.sequencia, segundaCarga.sequencia)
            assertEquals(0, salvamentos)
            assertEquals(1, atualizacoes)
            assertEquals(listOf("2026-12-09"), configSalva.diasProtegidosSequencia)
        }

    @Test
    fun servicoProgressoSubstituiDiaProtegidoObsoletoAposMudancaDeFusoEPreservaOutrasSemanas() =
        runBlocking {
            val zonaSp = ZoneId.of("America/Sao_Paulo")
            // Cenário de mudança de fuso: 2026-12-08 (terça) estava salvo como protegido, mas no fuso atual
            // a sessão noturna caiu na terça (08/12). O aluno praticou segunda (07/12), terça (08/12) e quarta (09/12),
            // faltou na quinta (10/12) e praticou na sexta (11/12).
            val segunda = emDataHora(2026, 12, 7, 10, 0, zonaSp)
            val terca = Instant.parse("2026-12-09T01:30:00Z").toEpochMilli() // 08/12 22:30 em São Paulo
            val quarta = emDataHora(2026, 12, 9, 10, 0, zonaSp)
            val sexta = emDataHora(2026, 12, 11, 12, 0, zonaSp)

            var atualizacoes = 0
            var configSalva = ConfigApp(diasProtegidosSequencia = listOf("2026-12-08"))
            val repoConfig =
                object : RepositorioConfig {
                    override suspend fun carregar(): ConfigApp = configSalva

                    override suspend fun salvar(c: ConfigApp) {
                        configSalva = c
                    }

                    override suspend fun atualizar(transformar: (ConfigApp) -> ConfigApp): ConfigApp {
                        atualizacoes++
                        // Simula atualização concorrente de outra semana civil antes do transformar executar
                        val atualComConcorrente =
                            if (atualizacoes == 1) {
                                configSalva.copy(
                                    diasProtegidosSequencia =
                                        listOf("2026-11-25") + configSalva.diasProtegidosSequencia,
                                )
                            } else {
                                configSalva
                            }
                        val nova = transformar(atualComConcorrente)
                        configSalva = nova
                        return nova
                    }
                }
            val dao = DaoFalso()
            val casosArquivo =
                object : ArquivoCasos {
                    override suspend fun salvar(caso: Caso) = Unit

                    override suspend fun buscar(id: String): Caso? = null

                    override suspend fun listar(): List<Caso> = emptyList()

                    override suspend fun marcarFraco(
                        id: String,
                        motivo: String,
                        agora: Long,
                    ) = Unit
                }
            val sessoesArquivo =
                object : ArquivoSessoes {
                    override suspend fun salvar(sessao: SessaoAnalise) = Unit

                    override suspend fun buscar(id: String): SessaoAnalise? = null

                    override suspend fun listar(): List<SessaoAnalise> =
                        listOf(
                            analise("s1", "c1", segunda, false),
                            analise("s2", "c2", terca, false),
                            analise("s3", "c3", quarta, false),
                            analise("s4", "c4", sexta, false),
                        )

                    override suspend fun doCaso(casoId: String): SessaoAnalise? = null
                }
            val conversasArquivo =
                object : ArquivoConversas {
                    override suspend fun salvar(sessao: SessaoConversa) = Unit

                    override suspend fun buscar(id: String): SessaoConversa? = null

                    override suspend fun listar(): List<SessaoConversa> = emptyList()

                    override suspend fun doCaso(casoId: String): SessaoConversa? = null
                }
            val mapeador =
                object : MapeadorPontosCegos {
                    override val catalogo: List<PontoChave> = emptyList()

                    override suspend fun mapear(
                        caso: Caso,
                        sessao: SessaoAnalise,
                    ): MapaPontosCegos = error("não usado")
                }
            val servico =
                ServicoProgressoPadrao(
                    arquivo = ArquivoProgressoRoom(dao),
                    casos = casosArquivo,
                    sessoes = sessoesArquivo,
                    conversas = conversasArquivo,
                    mapeador = mapeador,
                    agora = { sexta },
                    zona = zonaSp,
                    config = repoConfig,
                )

            val primeiraCarga = servico.metricas(sexta)
            val segundaCarga = servico.metricas(sexta)

            assertEquals(4, primeiraCarga.sequencia.diasConsecutivos)
            assertTrue(primeiraCarga.sequencia.protecaoUsadaNaSemana)
            assertEquals(DayOfWeek.THURSDAY, primeiraCarga.sequencia.diaProtecaoNaSemana)
            assertEquals(primeiraCarga.sequencia, segundaCarga.sequencia)
            assertEquals(1, atualizacoes)
            assertEquals(
                listOf("2026-11-25", "2026-12-10"),
                configSalva.diasProtegidosSequencia,
            )
        }

    @Test
    fun faltarOntemEHojeZeraSequenciaSemConsumirProtecaoDaSemana() {
        val zona = ZoneId.of("America/Sao_Paulo")
        // Praticou segunda 07/12 e terça 08/12; faltou quarta 09/12 e quinta 10/12; hoje é sexta 11/12 sem prática
        val analises =
            listOf(
                analise("a1", "c1", emDataHora(2026, 12, 7, 10, 0, zona), false),
                analise("a2", "c2", emDataHora(2026, 12, 8, 10, 0, zona), false),
            )
        val sexta = emDataHora(2026, 12, 11, 18, 0, zona)

        val resultado = calcularSequencia(analises, emptyList(), sexta, zona)

        assertEquals(0, resultado.resumo.diasConsecutivos)
        assertEquals(2, resultado.resumo.melhorSequenciaDias)
        assertFalse(resultado.resumo.protecaoUsadaNaSemana)
        assertFalse(resultado.resumo.protecaoPendenteHoje)
        assertNull(resultado.resumo.diaProtecaoPendente)
        assertFalse(resultado.houveNovaProtecao)
        assertEquals(emptyList<String>(), resultado.diasProtegidosAtualizados)
    }

    @Test
    fun rotuloDiaSemanaBannerPendenteECoresDiaPraticadoAtendemAcessibilidade() {
        assertEquals("Seg", rotuloDiaSemana(DayOfWeek.MONDAY, 1.0f))
        assertEquals("Qui", rotuloDiaSemana(DayOfWeek.THURSDAY, 1.3f))
        assertEquals("S", rotuloDiaSemana(DayOfWeek.MONDAY, 1.5f))
        assertEquals("Q", rotuloDiaSemana(DayOfWeek.THURSDAY, 2.0f))
        assertEquals("D", rotuloDiaSemana(DayOfWeek.SUNDAY, 2.0f))

        val textoPendente =
            textoStatusProtecaoSemanal(
                ResumoSequencia(
                    diasConsecutivos = 3,
                    protecaoPendenteHoje = true,
                    diaProtecaoPendente = DayOfWeek.THURSDAY,
                ),
            )
        assertEquals(
            "Pratique hoje para ativar a proteção de quinta · Proteção ainda disponível",
            textoPendente,
        )

        val coresEscuro =
            CoresContraprova(
                success = Color(0xFF34D399),
                onSuccess = Color(0xFF022C22),
                successContainer = Color(0xFF064E3B),
                onSuccessContainer = Color(0xFFA7F3D0),
                danger = Color(0xFFFB7185),
                onDanger = Color(0xFF4C0519),
                dangerContainer = Color(0xFF4C0519),
                onDangerContainer = Color(0xFFFECDD3),
                warning = Color(0xFFFBBF24),
                onWarning = Color(0xFF451A03),
                warningContainer = Color(0xFF451A03),
                onWarningContainer = Color(0xFFFDE68A),
            )
        val coresClaro =
            CoresContraprova(
                success = Color(0xFF10B981),
                onSuccess = Color(0xFF022C22),
                successContainer = Color(0xFFECFDF5),
                onSuccessContainer = Color(0xFF047857),
                danger = Color(0xFFE11D48),
                onDanger = Color.White,
                dangerContainer = Color(0xFFFFF1F2),
                onDangerContainer = Color(0xFFBE123C),
                warning = Color(0xFFD97706),
                onWarning = Color(0xFF2A2A2A),
                warningContainer = Color(0xFFFFFBEB),
                onWarningContainer = Color(0xFFB45309),
            )

        val (fundoEscuro, iconeEscuro) = coresDiaPraticado(coresEscuro)
        val (fundoClaro, iconeClaro) = coresDiaPraticado(coresClaro)
        assertEquals(coresEscuro.success, fundoEscuro)
        assertEquals(coresEscuro.onSuccess, iconeEscuro)
        assertNotEquals(Color.White, iconeEscuro)
        assertEquals(coresClaro.success, fundoClaro)
        assertEquals(coresClaro.onSuccess, iconeClaro)
        assertNotEquals(Color.White, iconeClaro)
        assertTrue(contrasteWcag(fundoEscuro, iconeEscuro) >= 7.0)
        assertTrue(contrasteWcag(fundoClaro, iconeClaro) >= 3.0)
    }

    private fun contrasteWcag(
        corA: Color,
        corB: Color,
    ): Double {
        val lumA = luminanciaRelativa(corA)
        val lumB = luminanciaRelativa(corB)
        val maior = maxOf(lumA, lumB)
        val menor = minOf(lumA, lumB)
        return (maior + 0.05) / (menor + 0.05)
    }

    private fun luminanciaRelativa(cor: Color): Double {
        fun canal(valor: Float): Double =
            if (valor <= 0.03928f) {
                valor / 12.92
            } else {
                Math.pow((valor + 0.055) / 1.055, 2.4)
            }
        return 0.2126 * canal(cor.red) + 0.7152 * canal(cor.green) + 0.0722 * canal(cor.blue)
    }

    private fun emDataHora(
        ano: Int,
        mes: Int,
        dia: Int,
        hora: Int,
        minuto: Int,
        zona: ZoneId,
    ): Long =
        LocalDate
            .of(ano, mes, dia)
            .atTime(LocalTime.of(hora, minuto))
            .atZone(zona)
            .toInstant()
            .toEpochMilli()

    companion object {
        private const val DIA_MS = 86_400_000L
    }
}
