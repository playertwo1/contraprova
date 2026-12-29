package contraprova.progresso

import contraprova.analise.ArquivoSessoes
import contraprova.analise.Avaliacao
import contraprova.analise.SessaoAnalise
import contraprova.caso.ArquivoCasos
import contraprova.caso.Caso
import contraprova.conversa.ArquivoConversas
import contraprova.conversa.Autor
import contraprova.conversa.AvaliacaoConversa
import contraprova.conversa.ComentarioReplay
import contraprova.conversa.Mensagem
import contraprova.conversa.SessaoConversa
import contraprova.conversa.TipoComentario
import contraprova.conversa.repetirAPartirDe
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDateTime
import java.time.ZoneId

/** M15 e M10: intervalo pela dificuldade, leitura de revisão antiga e repetição fora dos casos novos. */
class RevisaoAtivaTest {
    private val json = Json { ignoreUnknownKeys = true }
    private val zona = ZoneId.of("America/Sao_Paulo")

    @Test fun intervaloCresceNaOrdemDaDificuldade() {
        for (etapa in 0..4) {
            val esperas = RespostaRevisao.entries.map { intervaloDaResposta(it, etapa) }
            assertEquals(esperas.sorted(), esperas)
            assertEquals(esperas.toSet().size, esperas.size)
            assertTrue(esperas.zipWithNext().all { (menor, maior) -> menor < maior })
        }
        val agora = 1_000_000L
        val item =
            ItemRevisao(
                "r",
                OrigemRevisao.PONTO_CEGO,
                "s1:ciclo_caixa",
                "Explicação do ciclo de caixa",
                proximaEm = agora,
            )
        val pelosDeltas =
            RespostaRevisao.entries.map { resposta ->
                responder(item, resposta, agora).proximaEm -
                    agora
            }
        assertEquals(RespostaRevisao.entries.map { intervaloDaResposta(it, 0) }, pelosDeltas)
        assertTrue(
            pelosDeltas.zipWithNext().all { (naoLembrei, maisFacil) ->
                naoLembrei < maisFacil
            },
        )
    }

    @Test fun revisaoAntigaContinuaLegivelENaoEntraNaRetencao() {
        val bruto = """{"id":"r1","origem":"PONTO_CEGO","referencia":"s1:ciclo_caixa","texto":"Perguntar o ciclo de caixa antes de opinar sobre o crédito","etapa":1,"proximaEm":99}"""
        val antiga = json.decodeFromString<ItemRevisao>(bruto)
        assertEquals("Perguntar o ciclo de caixa antes de opinar sobre o crédito", antiga.texto)
        assertEquals(antiga.texto, explicacaoDaRevisao(antiga))
        assertNull(antiga.resposta)
        assertTrue(antiga.respostas.isEmpty())
        val pergunta = perguntaDaRevisao(antiga)
        assertTrue(pergunta.startsWith("O que você investigaria"))
        assertFalse(pergunta.contains("antes de opinar"))
        assertEquals(listOf(antiga), pendentes(listOf(antiga), 99))
        assertEquals(0, retencaoDe(listOf(antiga)).total)
        assertEquals(
            "Ainda não há respostas para calcular a retenção.",
            textoRetencao(retencaoDe(listOf(antiga))),
        )

        val seguida = concluir(antiga, 99)
        assertEquals(2, seguida.etapa)
        assertEquals(antiga.texto, seguida.texto)
        assertFalse(seguida.concluido)

        val respondida = responder(antiga, RespostaRevisao.NAO_LEMBREI, 99)
        val retencao = retencaoDe(listOf(antiga, respondida))
        assertEquals(1, retencao.total)
        assertEquals(1.0, retencao.taxa(RespostaRevisao.NAO_LEMBREI)!!, 0.0)
        assertEquals(0.0, retencao.taxa(RespostaRevisao.FACIL)!!, 0.0)
        assertTrue(textoRetencao(retencao).contains("Não lembrei: 1 de 1"))
        assertEquals(
            respondida,
            json.decodeFromString<ItemRevisao>(
                json.encodeToString(ItemRevisao.serializer(), respondida),
            ),
        )
    }

    @Test fun repeticaoFicaForaDosCasosNovosERespeitaAMarca() {
        val quando = em("2026-11-24")
        val original =
            SessaoConversa(
                "orig",
                "c1",
                mensagens =
                    listOf(
                        Mensagem("m0", Autor.GERENTE, "Qual o prazo?", 1),
                        Mensagem("m1", Autor.CLIENTE, "Quarenta dias.", 2),
                    ),
                criadaEm = 1,
                atualizadaEm = 2,
            )
        val foto = original.copy(mensagens = original.mensagens.toList())
        val repeticao = repetirAPartirDe(original, "m0", "rep", quando)!!
        assertEquals(foto, original)
        assertEquals("orig", repeticao.tentativaDe)

        val avaliada =
            repeticao.copy(
                avaliacao = AvaliacaoConversa(emptyList(), 50, "", emptyList(), quando),
            )
        val solta =
            SessaoConversa(
                "solta",
                "c8",
                avaliacao = AvaliacaoConversa(emptyList(), 60, "", emptyList(), quando),
                criadaEm = 1,
                atualizadaEm = 1,
            )
        val analise =
            SessaoAnalise(
                "A1",
                "c1",
                criadaEm = 1,
                atualizadaEm = 1,
                avaliacao =
                    Avaliacao(
                        emptyList(),
                        0,
                        emptyList(),
                        emptyList(),
                        emptyList(),
                        emptyList(),
                        quando,
                    ),
            )

        val soRepeticao = semana(emptyList(), listOf(avaliada), quando)
        assertEquals(0, soRepeticao.casosNovos)
        assertEquals(1, soRepeticao.repeticoes)
        assertFalse(avaliada.id in casosNovosIds(emptyList(), listOf(avaliada)))

        val comAnalise =
            semana(
                listOf(analise),
                listOf(
                    original.copy(
                        avaliacao = AvaliacaoConversa(emptyList(), 70, "", emptyList(), quando),
                    ),
                    avaliada,
                    solta,
                ),
                quando,
            )
        assertEquals(1, comAnalise.casosNovos)
        assertEquals(1, comAnalise.repeticoes)

        val choque =
            SessaoAnalise(
                "rep",
                "c2",
                criadaEm = 1,
                atualizadaEm = 1,
                avaliacao =
                    Avaliacao(
                        emptyList(),
                        0,
                        emptyList(),
                        emptyList(),
                        emptyList(),
                        emptyList(),
                        quando,
                    ),
            )
        val ids = casosNovosIds(listOf(analise, choque), listOf(avaliada))
        assertTrue("A1" in ids)
        assertFalse("rep" in ids)
    }

    @Test fun textoIntervaloMostraDiasOuConcluiPorEtapa() {
        assertEquals("1 dia", textoIntervalo(RespostaRevisao.NAO_LEMBREI, 0))
        assertEquals("2 dias", textoIntervalo(RespostaRevisao.PARCIAL, 0))
        assertEquals("3 dias", textoIntervalo(RespostaRevisao.ACERTEI, 0))
        assertEquals("4 dias", textoIntervalo(RespostaRevisao.FACIL, 0))

        assertEquals("2 dias", textoIntervalo(RespostaRevisao.NAO_LEMBREI, 1))
        assertEquals("4 dias", textoIntervalo(RespostaRevisao.PARCIAL, 1))
        assertEquals("6 dias", textoIntervalo(RespostaRevisao.ACERTEI, 1))
        assertEquals("Conclui", textoIntervalo(RespostaRevisao.FACIL, 1))

        assertEquals("4 dias", textoIntervalo(RespostaRevisao.NAO_LEMBREI, 2))
        assertEquals("8 dias", textoIntervalo(RespostaRevisao.PARCIAL, 2))
        assertEquals("Conclui", textoIntervalo(RespostaRevisao.ACERTEI, 2))
        assertEquals("Conclui", textoIntervalo(RespostaRevisao.FACIL, 2))
    }

    @Test fun perguntaDaRevisaoUsaRotuloLimpoDoCatalogoSemEntregarExplicacao() {
        CATALOGO_PONTOS.forEach { ponto ->
            val item =
                ItemRevisao(
                    id = "r-${ponto.id}",
                    origem = OrigemRevisao.PONTO_CEGO,
                    referencia = "s1:${ponto.id}",
                    texto = "Explicação secreta única ${ponto.id}",
                    proximaEm = 1L,
                )
            val pergunta = perguntaDaRevisao(item)
            assertTrue(pergunta.startsWith("O que você investigaria sobre "))
            assertFalse(pergunta.contains("_"))
            assertFalse(pergunta.contains("Explicação secreta"))
        }
        val concentracao =
            ItemRevisao(
                id = "r-conc",
                origem = OrigemRevisao.PONTO_CEGO,
                referencia = "s1:concentracao_clientes",
                texto = "Detalhe",
                proximaEm = 1L,
            )
        assertEquals(
            "O que você investigaria sobre concentração de clientes?",
            perguntaDaRevisao(concentracao),
        )
    }

    @Test fun aposConversaSalvaFalaNoContextoERestaurarRevisaoDesfazResposta() =
        runBlocking {
            val arquivo =
                object : ArquivoProgresso {
                    private var itens = listOf<ItemRevisao>()

                    override suspend fun salvarMapa(mapa: MapaPontosCegos) = Unit

                    override suspend fun mapas(): List<MapaPontosCegos> = emptyList()

                    override suspend fun revisoes(): List<ItemRevisao> = itens

                    override suspend fun salvarRevisoes(itens: List<ItemRevisao>) {
                        this.itens = itens
                    }

                    override suspend fun diario(): List<EntradaDiario> = emptyList()

                    override suspend fun salvarDiario(entradas: List<EntradaDiario>) = Unit

                    override suspend fun ciclos(): List<CicloProgresso> = emptyList()

                    override suspend fun salvarCiclos(itens: List<CicloProgresso>) = Unit

                    override suspend fun trechos(): Map<String, List<TrechoAtivo>> = emptyMap()

                    override suspend fun salvarTrecho(
                        sessaoId: String,
                        trecho: TrechoAtivo,
                    ) = Unit
                }
            val servico =
                ServicoProgressoPadrao(
                    arquivo = arquivo,
                    casos =
                        object : ArquivoCasos {
                            override suspend fun salvar(caso: Caso) = Unit

                            override suspend fun buscar(id: String): Caso? = null

                            override suspend fun listar(): List<Caso> = emptyList()

                            override suspend fun marcarFraco(
                                id: String,
                                motivo: String,
                                agora: Long,
                            ) = Unit
                        },
                    sessoes =
                        object : ArquivoSessoes {
                            override suspend fun salvar(sessao: SessaoAnalise) = Unit

                            override suspend fun buscar(id: String): SessaoAnalise? = null

                            override suspend fun listar(): List<SessaoAnalise> = emptyList()

                            override suspend fun doCaso(casoId: String): SessaoAnalise? = null
                        },
                    conversas =
                        object : ArquivoConversas {
                            override suspend fun salvar(sessao: SessaoConversa) = Unit

                            override suspend fun buscar(id: String): SessaoConversa? = null

                            override suspend fun listar(): List<SessaoConversa> = emptyList()

                            override suspend fun doCaso(casoId: String): SessaoConversa? = null
                        },
                    mapeador =
                        object : MapeadorPontosCegos {
                            override val catalogo = CATALOGO_PONTOS

                            override suspend fun mapear(
                                caso: Caso,
                                sessao: SessaoAnalise,
                            ): MapaPontosCegos = throw UnsupportedOperationException()
                        },
                    agora = { 1_000L },
                )
            val sessao =
                SessaoConversa(
                    id = "conv-1",
                    casoId = "caso-1",
                    mensagens =
                        listOf(
                            Mensagem("m1", Autor.GERENTE, "Qual o faturamento mensal da empresa?", 10L),
                        ),
                    avaliacao =
                        AvaliacaoConversa(
                            criterios = emptyList(),
                            total = 70,
                            resumo = "Resumo",
                            comentarios =
                                listOf(
                                    ComentarioReplay(
                                        mensagemId = "m1",
                                        tipo = TipoComentario.PONTO_FRACO,
                                        texto = "Pergunta fechada demais.",
                                        reescrita = "Como a receita se distribui ao longo do ano?",
                                    ),
                                ),
                            avaliadaEm = 20L,
                        ),
                    criadaEm = 1L,
                    atualizadaEm = 20L,
                )

            servico.aposConversa(sessao)
            val criadas = arquivo.revisoes()
            assertEquals(1, criadas.size)
            val original = criadas.single()
            assertEquals("Qual o faturamento mensal da empresa?", original.contexto)

            val vencidaEm = original.proximaEm
            servico.responderRevisao(original.id, RespostaRevisao.ACERTEI, agora = vencidaEm)
            assertEquals(1, servico.retencaoRevisoes().total)
            assertTrue(servico.revisoesPendentes(vencidaEm).isEmpty())

            servico.restaurarRevisao(original)
            assertEquals(0, servico.retencaoRevisoes().total)
            assertEquals(listOf(original), servico.revisoesPendentes(vencidaEm))
        }

    @Test fun gestaoDeFilaAdiaSuspendeReativaExcluiEEstudaAntecipado() =
        runBlocking {
            val arquivo =
                object : ArquivoProgresso {
                    private var itens = listOf<ItemRevisao>()

                    override suspend fun salvarMapa(mapa: MapaPontosCegos) = Unit

                    override suspend fun mapas(): List<MapaPontosCegos> = emptyList()

                    override suspend fun revisoes(): List<ItemRevisao> = itens

                    override suspend fun salvarRevisoes(itens: List<ItemRevisao>) {
                        this.itens = itens
                    }

                    override suspend fun diario(): List<EntradaDiario> = emptyList()

                    override suspend fun salvarDiario(entradas: List<EntradaDiario>) = Unit

                    override suspend fun ciclos(): List<CicloProgresso> = emptyList()

                    override suspend fun salvarCiclos(itens: List<CicloProgresso>) = Unit

                    override suspend fun trechos(): Map<String, List<TrechoAtivo>> = emptyMap()

                    override suspend fun salvarTrecho(
                        sessaoId: String,
                        trecho: TrechoAtivo,
                    ) = Unit
                }
            val hoje = em("2026-12-10")
            val inicioAmanha =
                LocalDateTime
                    .parse("2026-12-11T00:00")
                    .atZone(zona)
                    .toInstant()
                    .toEpochMilli()
            val dia = 24L * 60 * 60 * 1000
            val servico =
                ServicoProgressoPadrao(
                    arquivo = arquivo,
                    casos =
                        object : ArquivoCasos {
                            override suspend fun salvar(caso: Caso) = Unit

                            override suspend fun buscar(id: String): Caso? = null

                            override suspend fun listar(): List<Caso> = emptyList()

                            override suspend fun marcarFraco(
                                id: String,
                                motivo: String,
                                agora: Long,
                            ) = Unit
                        },
                    sessoes =
                        object : ArquivoSessoes {
                            override suspend fun salvar(sessao: SessaoAnalise) = Unit

                            override suspend fun buscar(id: String): SessaoAnalise? = null

                            override suspend fun listar(): List<SessaoAnalise> = emptyList()

                            override suspend fun doCaso(casoId: String): SessaoAnalise? = null
                        },
                    conversas =
                        object : ArquivoConversas {
                            override suspend fun salvar(sessao: SessaoConversa) = Unit

                            override suspend fun buscar(id: String): SessaoConversa? = null

                            override suspend fun listar(): List<SessaoConversa> = emptyList()

                            override suspend fun doCaso(casoId: String): SessaoConversa? = null
                        },
                    mapeador =
                        object : MapeadorPontosCegos {
                            override val catalogo = CATALOGO_PONTOS

                            override suspend fun mapear(
                                caso: Caso,
                                sessao: SessaoAnalise,
                            ): MapaPontosCegos = throw UnsupportedOperationException()
                        },
                    agora = { hoje },
                    zona = zona,
                )

            val devida =
                ItemRevisao(
                    id = "r-devida",
                    origem = OrigemRevisao.PONTO_CEGO,
                    referencia = "s1:ciclo_caixa",
                    texto = "Explicação 1",
                    etapa = 1,
                    proximaEm = hoje - 1_000L,
                    respostas = listOf(RespostaRevisao.ACERTEI),
                )
            val futura =
                ItemRevisao(
                    id = "r-futura",
                    origem = OrigemRevisao.CONVERSA,
                    referencia = "m2",
                    texto = "Explicação 2",
                    etapa = 0,
                    proximaEm = hoje + 2 * dia,
                )
            arquivo.salvarRevisoes(listOf(devida, futura))

            // Adiar para amanhã move proximaEm para o início do próximo dia local sem alterar etapa ou retenção.
            servico.adiarRevisaoParaAmanha(devida.id, hoje)
            val aposAdiar = arquivo.revisaoPorId(devida.id)!!
            assertEquals(inicioAmanha, aposAdiar.proximaEm)
            assertEquals(hoje, aposAdiar.atualizadoEm)
            assertEquals(1, aposAdiar.etapa)
            assertEquals(listOf(RespostaRevisao.ACERTEI), aposAdiar.respostas)
            assertTrue(servico.revisoesPendentes(hoje).isEmpty())
            assertEquals(listOf(devida.id, futura.id), servico.revisoesProximas(hoje).map { it.id })

            // Restaurar devolve para pendentes.
            servico.restaurarRevisao(devida)
            assertEquals(listOf(devida.id), servico.revisoesPendentes(hoje).map { it.id })
            assertEquals(1, servico.resumoInicio(hoje).revisoesPendentes)

            // Suspender remove das pendentes e do resumo da tela Início.
            servico.suspenderRevisao(devida.id, true, hoje + 10L)
            assertEquals(hoje + 10L, arquivo.revisaoPorId(devida.id)!!.atualizadoEm)
            assertTrue(servico.revisoesPendentes(hoje).isEmpty())
            assertEquals(0, servico.resumoInicio(hoje).revisoesPendentes)
            assertEquals(listOf(devida.id), servico.revisoesSuspensas().map { it.id })

            // Reativar devolve para pendentes.
            servico.suspenderRevisao(devida.id, false, hoje + 20L)
            assertEquals(hoje + 20L, arquivo.revisaoPorId(devida.id)!!.atualizadoEm)
            assertEquals(listOf(devida.id), servico.revisoesPendentes(hoje).map { it.id })
            assertTrue(servico.revisoesSuspensas().isEmpty())

            // Revisão antecipada só avança quando permitirAntecipada = true.
            servico.responderRevisao(futura.id, RespostaRevisao.ACERTEI, hoje, permitirAntecipada = false)
            assertEquals(0, arquivo.revisaoPorId(futura.id)!!.etapa)

            servico.responderRevisao(
                id = futura.id,
                resposta = RespostaRevisao.ACERTEI,
                agora = hoje,
                permitirAntecipada = true,
                estadoEsperado = futura.estadoEsperado(),
            )
            val futuraRespondida = arquivo.revisaoPorId(futura.id)!!
            assertEquals(1, futuraRespondida.etapa)
            assertEquals(hoje, futuraRespondida.atualizadoEm)
            assertEquals(listOf(RespostaRevisao.ACERTEI), futuraRespondida.respostas)

            // Excluir remove do banco e restaurar devolve o snapshot atualizando o carimbo de modificação.
            servico.excluirRevisao(devida.id)
            assertNull(arquivo.revisaoPorId(devida.id))
            servico.restaurarRevisao(devida)
            assertEquals(devida.copy(atualizadoEm = hoje), arquivo.revisaoPorId(devida.id))
        }

    private fun em(data: String): Long =
        LocalDateTime
            .parse("${data}T12:00")
            .atZone(zona)
            .toInstant()
            .toEpochMilli()

    private fun semana(
        analises: List<SessaoAnalise>,
        conversas: List<SessaoConversa>,
        quando: Long,
    ) = metricasD9(
        emptyList(),
        analises,
        conversas,
        emptyList(),
        quando + 86_400_000L,
        zona,
        emptyMap(),
        novoCiclo(em("2026-11-23"), zona),
    ).ciclo!!.semanas.first()
}
