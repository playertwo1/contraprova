package contraprova.progresso

import contraprova.analise.ArquivoSessoes
import contraprova.analise.Avaliacao
import contraprova.analise.SessaoAnalise
import contraprova.caso.*
import contraprova.conversa.*
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant
import java.time.ZoneId

/** M05: com 100 casos fictícios, cada fonte é consultada uma vez; nunca uma consulta por caso. B12 pelo serviço. */
class ConsultasEmLoteTest {
    private val zona = ZoneId.of("America/Sao_Paulo")
    private val agora = Instant.parse("2026-12-10T15:00:00Z").toEpochMilli()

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

    private class Contador {
        val chamadas = mutableMapOf<String, Int>()

        fun marcar(nome: String) {
            chamadas[nome] =
                (chamadas[nome] ?: 0) + 1
        }

        operator fun get(nome: String) = chamadas[nome] ?: 0
    }

    private class CasosFalso(
        val itens: List<Caso>,
        val c: Contador,
    ) : ArquivoCasos {
        override suspend fun salvar(caso: Caso) = c.marcar("casos.salvar")

        override suspend fun buscar(id: String): Caso? {
            c.marcar("casos.buscar")
            return itens.firstOrNull {
                it.id ==
                    id
            }
        }

        override suspend fun listar(): List<Caso> {
            c.marcar("casos.listar")
            return itens
        }

        override suspend fun marcarFraco(
            id: String,
            motivo: String,
            agora: Long,
        ) = c.marcar("casos.marcarFraco")
    }

    private class SessoesFalso(
        val itens: List<SessaoAnalise>,
        val c: Contador,
    ) : ArquivoSessoes {
        override suspend fun salvar(sessao: SessaoAnalise) = c.marcar("sessoes.salvar")

        override suspend fun buscar(id: String): SessaoAnalise? {
            c.marcar("sessoes.buscar")
            return itens.firstOrNull {
                it.id ==
                    id
            }
        }

        override suspend fun listar(): List<SessaoAnalise> {
            c.marcar("sessoes.listar")
            return itens
        }

        override suspend fun doCaso(casoId: String): SessaoAnalise? {
            c.marcar("sessoes.doCaso")
            return itens.firstOrNull {
                it.casoId ==
                    casoId
            }
        }
    }

    private class ConversasFalso(
        val itens: List<SessaoConversa>,
        val c: Contador,
    ) : ArquivoConversas {
        override suspend fun salvar(sessao: SessaoConversa) = c.marcar("conversas.salvar")

        override suspend fun buscar(id: String): SessaoConversa? {
            c.marcar("conversas.buscar")
            return itens.firstOrNull {
                it.id ==
                    id
            }
        }

        override suspend fun listar(): List<SessaoConversa> {
            c.marcar("conversas.listar")
            return itens
        }

        override suspend fun doCaso(casoId: String): SessaoConversa? {
            c.marcar("conversas.doCaso")
            return itens.firstOrNull {
                it.casoId ==
                    casoId
            }
        }
    }

    private class ProgressoFalso(
        val c: Contador,
        mapas: List<MapaPontosCegos> = emptyList(),
    ) : ArquivoProgresso {
        val mapasSalvos = mapas.toMutableList()
        var revisoesSalvas = listOf<ItemRevisao>()
        val ciclosSalvos = mutableListOf<CicloProgresso>()
        val trechosSalvos = mutableMapOf<String, MutableList<TrechoAtivo>>()

        override suspend fun salvarMapa(mapa: MapaPontosCegos) {
            mapasSalvos += mapa
        }

        override suspend fun mapas(): List<MapaPontosCegos> {
            c.marcar("progresso.mapas")
            return mapasSalvos
        }

        override suspend fun revisoes(): List<ItemRevisao> {
            c.marcar("progresso.revisoes")
            return revisoesSalvas
        }

        override suspend fun salvarRevisoes(itens: List<ItemRevisao>) {
            revisoesSalvas = itens
        }

        override suspend fun diario(): List<EntradaDiario> {
            c.marcar("progresso.diario")
            return emptyList()
        }

        override suspend fun salvarDiario(entradas: List<EntradaDiario>) = Unit

        override suspend fun ciclos(): List<CicloProgresso> {
            c.marcar("progresso.ciclos")
            return ciclosSalvos.toList()
        }

        override suspend fun salvarCiclos(itens: List<CicloProgresso>) {
            ciclosSalvos.removeAll { a ->
                itens.any {
                    it.inicioMs ==
                        a.inicioMs
                }
            }
            ciclosSalvos += itens
        }

        override suspend fun trechos(): Map<String, List<TrechoAtivo>> {
            c.marcar("progresso.trechos")
            return trechosSalvos
        }

        override suspend fun salvarTrecho(
            sessaoId: String,
            trecho: TrechoAtivo,
        ) {
            trechosSalvos.getOrPut(sessaoId) { mutableListOf() } +=
                trecho
        }
    }

    private object MapeadorNaoUsado : MapeadorPontosCegos {
        override val catalogo = CATALOGO_PONTOS

        override suspend fun mapear(
            caso: Caso,
            sessao: SessaoAnalise,
        ): MapaPontosCegos = error("não deve mapear")
    }

    private fun sessaoAvaliada(i: Int) =
        SessaoAnalise(
            "s$i",
            "c$i",
            criadaEm = 1,
            atualizadaEm = 5,
            avaliacao =
                Avaliacao(
                    emptyList(),
                    0,
                    emptyList(),
                    emptyList(),
                    emptyList(),
                    emptyList(),
                    agora - 1_000,
                ),
        )

    @Test fun metricasCom100CasosFazUmaConsultaPorFonteESemConsultaPorCaso() =
        runBlocking {
            val c = Contador()
            val casos = (1..100).map { caso("c$it") }
            val sessoes = (1..100).map { sessaoAvaliada(it) }
            val mapas =
                (1..100).map {
                    MapaPontosCegos(
                        "c$it",
                        "s$it",
                        listOf("ciclo_caixa"),
                        emptyList(),
                        emptyList(),
                        agora - 1_000,
                        sessaoAtualizadaEm = 5,
                    )
                }
            val servico =
                ServicoProgressoPadrao(
                    ProgressoFalso(
                        c,
                        mapas,
                    ),
                    CasosFalso(
                        casos,
                        c,
                    ),
                    SessoesFalso(sessoes, c),
                    ConversasFalso(emptyList(), c),
                    MapeadorNaoUsado,
                    {
                        agora
                    },
                    zona,
                )
            servico.iniciarCiclo(agora)
            servico.registrarTrecho("s1", TrechoAtivo(agora - 700_000, agora - 100_000)) // 10:00 ativos
            c.chamadas.clear()

            val d9 = servico.metricas(agora)

            assertEquals(1, d9.sessoesNaSemana) // só s1 tem tempo medido (10:00 exatos)
            val ciclo = d9.ciclo!!
            assertEquals(100, ciclo.semanas.sumOf { it.analisesAvaliadas })
            assertEquals(100, ciclo.semanas.sumOf { it.mapasDisponiveis })
            assertEquals(0, ciclo.casosSemMapa)
            listOf(
                "casos.listar",
                "sessoes.listar",
                "conversas.listar",
                "progresso.mapas",
                "progresso.diario",
                "progresso.ciclos",
                "progresso.trechos",
            ).forEach { assertEquals(it, 1, c[it]) }
            assertEquals(
                0,
                c["sessoes.doCaso"] + c["conversas.doCaso"] + c["sessoes.buscar"] +
                    c["conversas.buscar"] +
                    c["casos.buscar"],
            )
            assertEquals(7, c.chamadas.values.sum()) // total de consultas independente do número de casos
        }

    @Test fun resumoInicioCom100CasosFazOitoConsultasEmLoteSemConsultaPorCaso() =
        runBlocking {
            val c = Contador()
            val casos = (1..100).map { caso("c$it") }
            val sessoes = (1..98).map { sessaoAvaliada(it) }
            val avaliacaoConversa = AvaliacaoConversa(emptyList(), 70, "", emptyList(), agora - 1_000)
            val conversas =
                listOf(
                    SessaoConversa(
                        "v99",
                        "c99",
                        avaliacao = avaliacaoConversa,
                        criadaEm = 1,
                        atualizadaEm = 10,
                    ),
                    SessaoConversa("v100", "c100", avaliacao = null, criadaEm = 1, atualizadaEm = 10),
                )
            val mapas =
                (1..98).map {
                    MapaPontosCegos(
                        "c$it",
                        "s$it",
                        listOf("ciclo_caixa"),
                        emptyList(),
                        emptyList(),
                        agora - 1_000,
                        sessaoAtualizadaEm = 5,
                    )
                }
            val progresso =
                ProgressoFalso(c, mapas).apply {
                    revisoesSalvas =
                        listOf(
                            ItemRevisao(
                                "r1",
                                OrigemRevisao.PONTO_CEGO,
                                "s1:ciclo_caixa",
                                "Ciclo",
                                proximaEm =
                                    agora - 1_000,
                                concluido = false,
                            ),
                            ItemRevisao(
                                "r2",
                                OrigemRevisao.PONTO_CEGO,
                                "s2:ciclo_caixa",
                                "Ciclo",
                                proximaEm =
                                    agora + 86_400_000,
                                concluido = false,
                            ),
                            ItemRevisao(
                                "r3",
                                OrigemRevisao.PONTO_CEGO,
                                "s3:ciclo_caixa",
                                "Ciclo",
                                proximaEm =
                                    agora - 1_000,
                                concluido = true,
                            ),
                        )
                }
            val servico =
                ServicoProgressoPadrao(
                    progresso,
                    CasosFalso(
                        casos,
                        c,
                    ),
                    SessoesFalso(sessoes, c),
                    ConversasFalso(conversas, c),
                    MapeadorNaoUsado,
                    {
                        agora
                    },
                    zona,
                )
            servico.iniciarCiclo(agora)
            servico.registrarTrecho("s1", TrechoAtivo(agora - 700_000, agora - 100_000)) // 10:00 ativos
            c.chamadas.clear()

            val resumo = servico.resumoInicio(agora)

            assertEquals(100, resumo.casos.size)
            assertEquals(98, resumo.sessoes.size)
            assertEquals(2, resumo.conversas.size)
            assertEquals(98, resumo.mapas.size)
            assertEquals(3, resumo.revisoes.size)
            assertEquals(1, resumo.revisoesPendentes)
            assertEquals("c100", resumo.casoDoDia?.id)
            assertEquals(1, resumo.metricas.sessoesNaSemana)
            listOf(
                "casos.listar",
                "sessoes.listar",
                "conversas.listar",
                "progresso.mapas",
                "progresso.revisoes",
                "progresso.diario",
                "progresso.ciclos",
                "progresso.trechos",
            ).forEach { assertEquals(it, 1, c[it]) }
            assertEquals(
                0,
                c["sessoes.doCaso"] + c["conversas.doCaso"] + c["sessoes.buscar"] +
                    c["conversas.buscar"] +
                    c["casos.buscar"],
            )
            assertEquals(8, c.chamadas.values.sum())
        }

    @Test fun historicoCom100CasosCarregaOEstadoEmDuasConsultas() =
        runBlocking {
            val c = Contador()
            val sessoes = (1..100).filter { it % 2 == 0 }.map { sessaoAvaliada(it) }
            val conversas =
                (1..100)
                    .filter {
                        it % 5 == 0
                    }.map { SessaoConversa("v$it", "c$it", criadaEm = 1, atualizadaEm = 1) }
            val estado = carregarEstadoDosCasos(SessoesFalso(sessoes, c), ConversasFalso(conversas, c))
            assertEquals(50, estado.comAnalise.size)
            assertEquals(20, estado.comConversa.size)
            assertEquals(60, estado.resumos.size)
            assertEquals(true, estado.resumos["c10"]?.conversaEmAndamento)
            assertEquals(true, estado.resumos["c10"]?.notaAnalise != null)
            assertEquals(1, c["sessoes.listar"])
            assertEquals(1, c["conversas.listar"])
            assertEquals(2, c.chamadas.values.sum())
        }

    @Test fun reabrirConversaConcluidaNaoReagendaRevisaoPeloServico() =
        runBlocking {
            val c = Contador()
            val progresso = ProgressoFalso(c)
            val servico =
                ServicoProgressoPadrao(
                    progresso,
                    CasosFalso(
                        emptyList(),
                        c,
                    ),
                    SessoesFalso(emptyList(), c),
                    ConversasFalso(emptyList(), c),
                    MapeadorNaoUsado,
                    {
                        agora
                    },
                    zona,
                )
            val avaliacao =
                AvaliacaoConversa(
                    emptyList(),
                    50,
                    "",
                    listOf(
                        ComentarioReplay(
                            "m1",
                            TipoComentario.PONTO_FRACO,
                            "Faltou perguntar o prazo",
                            "Qual o prazo médio?",
                        ),
                        ComentarioReplay("m2", TipoComentario.PONTO_FORTE, "Boa pergunta"),
                    ),
                    agora,
                )
            val sessao =
                SessaoConversa("v1", "c1", avaliacao = avaliacao, criadaEm = 1, atualizadaEm = 1)

            servico.aposConversa(sessao)
            val primeira = progresso.revisoesSalvas.single()
            assertEquals("m1", primeira.referencia)
            // Conclui toda a sequência (1, 3 e 7 dias) e reabre a conversa antiga, que reavalia e chama aposConversa de novo.
            var item = primeira
            repeat(3) { item = responder(item, RespostaRevisao.ACERTEI, agora) }
            assertTrue(item.concluido)
            progresso.revisoesSalvas = listOf(item)
            servico.aposConversa(sessao)
            servico.aposConversa(sessao.copy(atualizadaEm = 99))
            assertEquals(listOf(item), progresso.revisoesSalvas)
        }

    @Test fun trechoEhGuardadoSemComecarCiclo() =
        runBlocking {
            val c = Contador()
            val progresso = ProgressoFalso(c)
            val servico =
                ServicoProgressoPadrao(
                    progresso,
                    CasosFalso(
                        emptyList(),
                        c,
                    ),
                    SessoesFalso(emptyList(), c),
                    ConversasFalso(emptyList(), c),
                    MapeadorNaoUsado,
                    {
                        agora
                    },
                    zona,
                )
            servico.registrarTrecho("s1", TrechoAtivo(agora, agora + 60_000))
            servico.registrarTrecho("s1", TrechoAtivo(agora + 60_000, agora + 120_000))
            servico.registrarTrecho("s2", TrechoAtivo(agora, agora)) // vazio: ignorado
            assertTrue(progresso.ciclosSalvos.isEmpty())
            assertEquals(2, progresso.trechosSalvos["s1"]?.size)
            assertEquals(null, progresso.trechosSalvos["s2"])
        }
}
