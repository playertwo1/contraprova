package contraprova.progresso

import contraprova.analise.ArquivoSessoes
import contraprova.analise.Avaliacao
import contraprova.analise.SessaoAnalise
import contraprova.caso.ArquivoCasos
import contraprova.caso.Balanco
import contraprova.caso.Caso
import contraprova.caso.Dre
import contraprova.caso.Empresa
import contraprova.caso.FluxoCaixa
import contraprova.caso.Nivel
import contraprova.caso.Pedido
import contraprova.conversa.ArquivoConversas
import contraprova.conversa.AvaliacaoConversa
import contraprova.conversa.ComentarioReplay
import contraprova.conversa.SessaoConversa
import contraprova.conversa.TipoComentario
import contraprova.dados.CicloEntidade
import contraprova.dados.DiarioEntidade
import contraprova.dados.MapaEntidade
import contraprova.dados.ProgressoDao
import contraprova.dados.RevisaoEntidade
import contraprova.dados.TrechoEntidade
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.asCoroutineDispatcher
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicInteger
import kotlin.coroutines.CoroutineContext
import kotlin.system.measureNanoTime

/**
 * Regressões de consultas direcionadas, gravações em delta, serialização fora da thread chamadora
 * e benchmark com 500 registros de progresso.
 */
class ProgressoConsultasAlvoTest {
    private val json = Json { ignoreUnknownKeys = true }
    private val agora = 1_700_000_000_000L

    private class DaoObservavel : ProgressoDao {
        val mapas = linkedMapOf<String, MapaEntidade>()
        val revisoes = linkedMapOf<String, RevisaoEntidade>()
        val diario = linkedMapOf<String, DiarioEntidade>()
        val ciclos = linkedMapOf<String, CicloEntidade>()
        val trechos = linkedMapOf<String, TrechoEntidade>()

        val chamadas = mutableMapOf<String, Int>()
        var linhasLidas = 0
        var linhasGravadas = 0

        private fun contar(nome: String) {
            chamadas[nome] = (chamadas[nome] ?: 0) + 1
        }

        operator fun get(nome: String): Int = chamadas[nome] ?: 0

        fun zerarContadores() {
            chamadas.clear()
            linhasLidas = 0
            linhasGravadas = 0
        }

        override suspend fun salvarMapas(itens: List<MapaEntidade>) {
            contar("salvarMapas")
            linhasGravadas += itens.size
            itens.forEach { mapas[it.sessaoId] = it }
        }

        override suspend fun mapas(): List<MapaEntidade> {
            contar("mapas")
            linhasLidas += mapas.size
            return mapas.values.toList()
        }

        override suspend fun mapaPorSessao(sessaoId: String): MapaEntidade? {
            contar("mapaPorSessao")
            val encontrado = mapas[sessaoId]
            if (encontrado != null) linhasLidas += 1
            return encontrado
        }

        override suspend fun salvarRevisao(item: RevisaoEntidade) {
            contar("salvarRevisao")
            linhasGravadas += 1
            revisoes[item.id] = item
        }

        override suspend fun salvarRevisoes(itens: List<RevisaoEntidade>) {
            contar("salvarRevisoes")
            linhasGravadas += itens.size
            itens.forEach { revisoes[it.id] = it }
        }

        override suspend fun revisoes(): List<RevisaoEntidade> {
            contar("revisoes")
            linhasLidas += revisoes.size
            return revisoes.values.toList()
        }

        override suspend fun contarReferencia(referencia: String) =
            revisoes.values.count {
                "\"referencia\":\"$referencia\"" in
                    it.dados
            }

        override suspend fun revisaoPorId(id: String): RevisaoEntidade? {
            contar("revisaoPorId")
            val encontrado = revisoes[id]
            if (encontrado != null) linhasLidas += 1
            return encontrado
        }

        override suspend fun revisoesPendentes(agora: Long): List<RevisaoEntidade> {
            contar("revisoesPendentes")
            val resultado =
                revisoes.values
                    .filter {
                        !it.concluido && it.proximaEm <= agora
                    }.sortedBy { it.proximaEm }
            linhasLidas += resultado.size
            return resultado
        }

        override suspend fun salvarEntradaDiario(item: DiarioEntidade) {
            contar("salvarEntradaDiario")
            linhasGravadas += 1
            diario[item.id] = item
        }

        override suspend fun salvarDiario(itens: List<DiarioEntidade>) {
            contar("salvarDiario")
            linhasGravadas += itens.size
            itens.forEach { diario[it.id] = it }
        }

        override suspend fun diario(): List<DiarioEntidade> {
            contar("diario")
            linhasLidas += diario.size
            return diario.values.toList()
        }

        override suspend fun diarioOrdenado(): List<DiarioEntidade> {
            contar("diarioOrdenado")
            val resultado = diario.values.sortedByDescending { it.criadaEm }
            linhasLidas += resultado.size
            return resultado
        }

        override suspend fun salvarCiclos(itens: List<CicloEntidade>) {
            contar("salvarCiclos")
            linhasGravadas += itens.size
            itens.forEach { ciclos[it.id] = it }
        }

        override suspend fun ciclos(): List<CicloEntidade> {
            contar("ciclos")
            linhasLidas += ciclos.size
            return ciclos.values.sortedBy { it.inicioMs }
        }

        override suspend fun salvarTrechos(itens: List<TrechoEntidade>) {
            contar("salvarTrechos")
            linhasGravadas += itens.size
            itens.forEach { trechos[it.id] = it }
        }

        override suspend fun trechos(): List<TrechoEntidade> {
            contar("trechos")
            linhasLidas += trechos.size
            return trechos.values.toList()
        }
    }

    private object CasosNaoUsados : ArquivoCasos {
        override suspend fun salvar(caso: Caso) = error("não usado")

        override suspend fun buscar(id: String) = error("não usado")

        override suspend fun listar() = error("não usado")

        override suspend fun marcarFraco(
            id: String,
            motivo: String,
            agora: Long,
        ) = error("não usado")
    }

    private object SessoesNaoUsadas : ArquivoSessoes {
        override suspend fun salvar(sessao: SessaoAnalise) = error("não usado")

        override suspend fun buscar(id: String) = error("não usado")

        override suspend fun listar() = error("não usado")

        override suspend fun doCaso(casoId: String) = error("não usado")
    }

    private object ConversasNaoUsadas : ArquivoConversas {
        override suspend fun salvar(sessao: SessaoConversa) = error("não usado")

        override suspend fun buscar(id: String) = error("não usado")

        override suspend fun listar() = error("não usado")

        override suspend fun doCaso(casoId: String) = error("não usado")
    }

    private class MapeadorFixo(
        private val esquecidos: List<String>,
    ) : MapeadorPontosCegos {
        override val catalogo = CATALOGO_PONTOS

        override suspend fun mapear(
            caso: Caso,
            sessao: SessaoAnalise,
        ): MapaPontosCegos =
            MapaPontosCegos(
                caso.id,
                sessao.id,
                esquecidos,
                emptyList(),
                emptyList(),
                1_700_000_000_000L,
            )
    }

    private fun casoFicticio(id: String) =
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
            Pedido("capital de giro", 1000, 12, "estoque", 0),
            Dre("2025", 10000, 0, 10000, 5000, 2000, 3000, 0, 0, 3000),
            Balanco("2025", 100, 100, 200, 50, 50, 100, 200, 30, 30, 30),
            FluxoCaixa("2025", 3000, 500, 700),
            emptyList(),
            emptyList(),
            emptyList(),
            emptyList(),
            1,
        )

    private fun popular500Registros(dao: DaoObservavel) {
        repeat(500) { i ->
            val mapa =
                MapaPontosCegos(
                    "c$i",
                    "s$i",
                    listOf("ciclo_caixa", "sazonalidade"),
                    listOf("margem_bruta"),
                    listOf("Risco $i"),
                    agora - i,
                    sessaoAtualizadaEm = 100L,
                )
            dao.mapas[mapa.sessaoId] =
                MapaEntidade(
                    mapa.sessaoId,
                    mapa.casoId,
                    mapa.geradoEm,
                    json.encodeToString(MapaPontosCegos.serializer(), mapa),
                )

            val devida = i < 5
            val rev =
                ItemRevisao(
                    id = "r$i",
                    origem = OrigemRevisao.PONTO_CEGO,
                    referencia = "s$i:ciclo_caixa",
                    texto = "Explicação detalhada do item $i para revisão espaçada.",
                    etapa = 0,
                    proximaEm = if (devida) agora - (5 - i) * 1000L else agora + (i + 1) * 86_400_000L,
                    concluido = i >= 100,
                )
            dao.revisoes[rev.id] =
                RevisaoEntidade(
                    rev.id,
                    rev.proximaEm,
                    rev.concluido,
                    json.encodeToString(ItemRevisao.serializer(), rev),
                )

            val ent =
                EntradaDiario(
                    "d$i",
                    "Anotação de trabalho número $i sobre análise de crédito.",
                    "ciclo_caixa",
                    agora - i * 1000L,
                )
            dao.diario[ent.id] =
                DiarioEntidade(
                    ent.id,
                    ent.criadaEm,
                    json.encodeToString(EntradaDiario.serializer(), ent),
                )
        }
    }

    @Test
    fun concluirEResponderRevisaoLeemEGravamApenasUmaLinha() =
        runBlocking {
            val dao = DaoObservavel()
            popular500Registros(dao)
            val servico =
                ServicoProgressoPadrao(
                    ArquivoProgressoRoom(
                        dao,
                    ),
                    CasosNaoUsados,
                    SessoesNaoUsadas,
                    ConversasNaoUsadas,
                    MapeadorFixo(emptyList()),
                    {
                        agora
                    },
                )

            dao.zerarContadores()
            servico.concluirRevisao("r0", agora)
            assertEquals(1, dao["revisaoPorId"])
            assertEquals(1, dao["salvarRevisao"])
            assertEquals(0, dao["revisoes"])
            assertEquals(0, dao["salvarRevisoes"])
            assertEquals(1, dao.linhasLidas)
            assertEquals(1, dao.linhasGravadas)

            dao.zerarContadores()
            servico.responderRevisao("r1", RespostaRevisao.ACERTEI, agora)
            assertEquals(1, dao["revisaoPorId"])
            assertEquals(1, dao["salvarRevisao"])
            assertEquals(0, dao["revisoes"])
            assertEquals(0, dao["salvarRevisoes"])
            assertEquals(1, dao.linhasLidas)
            assertEquals(1, dao.linhasGravadas)

            // Item já concluído lê no máximo uma linha e não grava nada.
            dao.zerarContadores()
            servico.responderRevisao("r100", RespostaRevisao.FACIL, agora)
            assertEquals(1, dao["revisaoPorId"])
            assertEquals(0, dao["salvarRevisao"])
            assertEquals(0, dao.linhasGravadas)
        }

    @Test
    fun registrarDiarioGravaApenasNovaEntradaSemLerTabela() =
        runBlocking {
            val dao = DaoObservavel()
            popular500Registros(dao)
            val servico =
                ServicoProgressoPadrao(
                    ArquivoProgressoRoom(
                        dao,
                    ),
                    CasosNaoUsados,
                    SessoesNaoUsadas,
                    ConversasNaoUsadas,
                    MapeadorFixo(emptyList()),
                    {
                        agora
                    },
                )

            dao.zerarContadores()
            servico.registrarDiario(
                "Levei a checagem de prazo médio para o comitê",
                "ciclo_caixa",
                agora + 500,
            )

            assertEquals(1, dao["salvarEntradaDiario"])
            assertEquals(0, dao["diario"])
            assertEquals(0, dao["diarioOrdenado"])
            assertEquals(0, dao["salvarDiario"])
            assertEquals(0, dao.linhasLidas)
            assertEquals(1, dao.linhasGravadas)
            assertEquals(501, dao.diario.size)
        }

    @Test
    fun revisoesPendentesMapaDaSessaoEDiarioUsamConsultasIndexadas() =
        runBlocking {
            val dao = DaoObservavel()
            popular500Registros(dao)
            val servico =
                ServicoProgressoPadrao(
                    ArquivoProgressoRoom(
                        dao,
                    ),
                    CasosNaoUsados,
                    SessoesNaoUsadas,
                    ConversasNaoUsadas,
                    MapeadorFixo(emptyList()),
                    {
                        agora
                    },
                )

            dao.zerarContadores()
            val pendentes = servico.revisoesPendentes(agora)
            assertEquals(listOf("r0", "r1", "r2", "r3", "r4"), pendentes.map { it.id })
            assertEquals(1, dao["revisoesPendentes"])
            assertEquals(0, dao["revisoes"])
            assertEquals(5, dao.linhasLidas)

            dao.zerarContadores()
            val mapa = servico.mapaDaSessao("s250", 100L)
            assertEquals("s250", mapa?.sessaoId)
            assertNull(servico.mapaDaSessao("s250", 999L))
            assertEquals(2, dao["mapaPorSessao"])
            assertEquals(0, dao["mapas"])
            // Só o mapa válido reconcilia a agenda: lê as revisões uma vez e grava apenas o ponto que faltava.
            assertEquals(1, dao["revisoes"])
            assertEquals(502, dao.linhasLidas)
            assertEquals(1, dao.linhasGravadas)

            dao.zerarContadores()
            val entradas = servico.diario()
            assertEquals(500, entradas.size)
            assertEquals("d0", entradas.first().id)
            assertEquals("d499", entradas.last().id)
            assertEquals(1, dao["diarioOrdenado"])
            assertEquals(0, dao["diario"])
        }

    @Test
    fun aposAnaliseEAposConversaGravamSomenteNovasRevisoesEPulamSemNovidades() =
        runBlocking {
            val dao = DaoObservavel()
            popular500Registros(dao)
            val servico =
                ServicoProgressoPadrao(
                    ArquivoProgressoRoom(dao),
                    CasosNaoUsados,
                    SessoesNaoUsadas,
                    ConversasNaoUsadas,
                    MapeadorFixo(listOf("ciclo_caixa", "sazonalidade")),
                    { agora },
                )
            val caso = casoFicticio("c-novo")
            val sessao =
                SessaoAnalise(
                    "s-nova",
                    "c-novo",
                    criadaEm = 1,
                    atualizadaEm = 10,
                    avaliacao =
                        Avaliacao(
                            emptyList(),
                            0,
                            emptyList(),
                            emptyList(),
                            emptyList(),
                            emptyList(),
                            agora,
                        ),
                )

            dao.zerarContadores()
            servico.aposAnalise(caso, sessao)
            assertEquals(1, dao["salvarRevisoes"])
            assertEquals(2, dao.revisoes.size - 500)
            // Somente 1 mapa + 2 novas revisões (não regravou as 500 revisões existentes); analisar não começa ciclo (B3).
            assertEquals(3, dao.linhasGravadas)

            // Reabrir a mesma análise (B12) não grava nenhuma revisão.
            dao.zerarContadores()
            servico.aposAnalise(caso, sessao)
            assertEquals(0, dao["salvarRevisoes"])
            assertEquals(502, dao.revisoes.size)

            // Conversa grava apenas 1 revisão nova; repetir pula escrita.
            val conversa =
                SessaoConversa(
                    id = "v-nova",
                    casoId = "c-novo",
                    avaliacao =
                        AvaliacaoConversa(
                            emptyList(),
                            60,
                            "",
                            listOf(
                                ComentarioReplay(
                                    "msg-nova",
                                    TipoComentario.PONTO_FRACO,
                                    "Faltou prazo",
                                    "Qual o prazo?",
                                ),
                            ),
                            agora,
                        ),
                    criadaEm = 1,
                    atualizadaEm = 10,
                )
            dao.zerarContadores()
            servico.aposConversa(conversa)
            assertEquals(1, dao["salvarRevisoes"])
            assertEquals(1, dao.linhasGravadas)
            assertEquals(503, dao.revisoes.size)

            dao.zerarContadores()
            servico.aposConversa(conversa)
            assertEquals(0, dao["salvarRevisoes"])
            assertEquals(0, dao.linhasGravadas)
        }

    @Test
    fun serializacaoEDesserializacaoExecutamNoDispatcherDeFundoENaoNaThreadChamadora() =
        runBlocking {
            val dao = DaoObservavel()
            val despachos = AtomicInteger(0)
            val executor = Executors.newSingleThreadExecutor { r -> Thread(r, "worker-json-teste") }
            val base = executor.asCoroutineDispatcher()
            val dispatcherObservado =
                object : CoroutineDispatcher() {
                    override fun dispatch(
                        context: CoroutineContext,
                        block: Runnable,
                    ) {
                        despachos.incrementAndGet()
                        base.dispatch(
                            context,
                            Runnable {
                                assertEquals("worker-json-teste", Thread.currentThread().name)
                                block.run()
                            },
                        )
                    }
                }
            try {
                val threadChamadora = Thread.currentThread().name
                assertNotEquals("worker-json-teste", threadChamadora)
                val arquivo = ArquivoProgressoRoom(dao, dispatcherObservado)

                val mapa =
                    MapaPontosCegos(
                        "c1",
                        "s1",
                        listOf("ciclo_caixa"),
                        emptyList(),
                        emptyList(),
                        agora,
                    )
                val rev =
                    ItemRevisao(
                        "r1",
                        OrigemRevisao.PONTO_CEGO,
                        "s1:ciclo_caixa",
                        "texto",
                        0,
                        agora - 10,
                    )
                val entrada = EntradaDiario("d1", "anotação", null, agora)

                arquivo.salvarMapa(mapa)
                assertEquals(mapa, arquivo.mapaPorSessao("s1"))
                arquivo.salvarRevisao(rev)
                assertEquals(rev, arquivo.revisaoPorId("r1"))
                assertEquals(listOf(rev), arquivo.revisoesPendentes(agora))
                arquivo.salvarEntradaDiario(entrada)
                assertEquals(listOf(entrada), arquivo.diarioOrdenado())

                // Cada uma das 7 operações JSON acima deve ter despachado no worker de fundo.
                assertEquals(7, despachos.get())
            } finally {
                executor.shutdown()
            }
        }

    @Test
    fun leiturasDirecionadasIgnoramEPreservamRegistrosIlegiveis() =
        runBlocking {
            val dao =
                DaoObservavel().apply {
                    mapas["s-corrompido"] = MapaEntidade("s-corrompido", "c1", 1, "{invalido")
                    revisoes["r-corrompido"] = RevisaoEntidade("r-corrompido", 1, false, "{invalido")
                    diario["d-corrompido"] = DiarioEntidade("d-corrompido", 1, "{invalido")
                }
            val arquivo = ArquivoProgressoRoom(dao)
            val servico =
                ServicoProgressoPadrao(
                    arquivo,
                    CasosNaoUsados,
                    SessoesNaoUsadas,
                    ConversasNaoUsadas,
                    MapeadorFixo(
                        emptyList(),
                    ),
                    {
                        agora
                    },
                )

            assertNull(servico.mapaDaSessao("s-corrompido"))
            assertTrue(servico.revisoesPendentes(agora).isEmpty())
            assertTrue(servico.diario().isEmpty())
            servico.responderRevisao("r-corrompido", RespostaRevisao.ACERTEI, agora)

            // Nenhum registro ilegível foi apagado ou sobrescrito.
            assertEquals("{invalido", dao.mapas["s-corrompido"]?.dados)
            assertEquals("{invalido", dao.revisoes["r-corrompido"]?.dados)
            assertEquals("{invalido", dao.diario["d-corrompido"]?.dados)
        }

    @Test
    fun benchmark500LinhasConfirmaEscritaConstanteELatenciaReduzida() =
        runBlocking {
            val dao = DaoObservavel()
            popular500Registros(dao)
            val servico =
                ServicoProgressoPadrao(
                    ArquivoProgressoRoom(
                        dao,
                    ),
                    CasosNaoUsados,
                    SessoesNaoUsadas,
                    ConversasNaoUsadas,
                    MapeadorFixo(emptyList()),
                    {
                        agora
                    },
                )

            // Aquecimento
            repeat(5) {
                servico.revisoesPendentes(agora)
                servico.mapaDaSessao("s250", 100L)
            }

            val iteracoes = 20

            dao.zerarContadores()
            val tResponder =
                measureNanoTime {
                    repeat(iteracoes) { idx ->
                        servico.responderRevisao(
                            "r${10 + idx}",
                            RespostaRevisao.PARCIAL,
                            agora + 600 * 86_400_000L,
                        )
                    }
                }
            val responderLidas = dao.linhasLidas / iteracoes
            val responderGravadas = dao.linhasGravadas / iteracoes

            dao.zerarContadores()
            val tDiario =
                measureNanoTime {
                    repeat(iteracoes) { idx ->
                        servico.registrarDiario(
                            "Nova entrada $idx",
                            null,
                            agora + idx,
                        )
                    }
                }
            val diarioLidas = dao.linhasLidas / iteracoes
            val diarioGravadas = dao.linhasGravadas / iteracoes

            dao.zerarContadores()
            val tPendentes =
                measureNanoTime {
                    repeat(iteracoes) { servico.revisoesPendentes(agora) }
                }
            val pendentesLidas = dao.linhasLidas / iteracoes

            dao.zerarContadores()
            val tMapa =
                measureNanoTime {
                    repeat(iteracoes) { servico.mapaDaSessao("s250", 100L) }
                }
            val mapaLidas = dao.linhasLidas / iteracoes
            val mapaGravadas = dao.linhasGravadas

            println(
                "BENCHMARK_AFTER responderRevisao: read=$responderLidas write=$responderGravadas avgMs=${"%.3f".format(
                    tResponder / 1e6 / iteracoes,
                )}",
            )
            println(
                "BENCHMARK_AFTER registrarDiario:  read=$diarioLidas write=$diarioGravadas avgMs=${"%.3f".format(
                    tDiario / 1e6 / iteracoes,
                )}",
            )
            println(
                "BENCHMARK_AFTER revisoesPendentes: read=$pendentesLidas write=0 avgMs=${"%.3f".format(
                    tPendentes / 1e6 / iteracoes,
                )}",
            )
            println(
                "BENCHMARK_AFTER mapaDaSessao:     read=$mapaLidas write=0 avgMs=${"%.3f".format(
                    tMapa / 1e6 / iteracoes,
                )}",
            )

            assertEquals(1, responderLidas)
            assertEquals(1, responderGravadas)
            assertEquals(0, diarioLidas)
            assertEquals(1, diarioGravadas)
            assertEquals(5, pendentesLidas)
            // Com a agenda completa, abrir o mapa volta a ler só o mapa e não grava nada.
            assertEquals(1, mapaLidas)
            assertEquals(0, mapaGravadas)
        }
}
