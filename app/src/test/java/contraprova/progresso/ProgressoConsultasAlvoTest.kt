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
import contraprova.dados.revisaoParaEntidade
import contraprova.lembretes.DestinoLembrete
import contraprova.lembretes.decidirLembreteDoDia
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.asCoroutineDispatcher
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant
import java.time.ZoneId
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

        override suspend fun retencaoRevisoes(): ContagemRetencao {
            contar("retencaoRevisoes")
            linhasLidas += 1
            var naoLembrei = 0
            var parcial = 0
            var acertei = 0
            var facil = 0
            for (rev in revisoes.values) {
                naoLembrei += rev.naoLembrei
                parcial += rev.parcial
                acertei += rev.acertei
                facil += rev.facil
            }
            return ContagemRetencao(naoLembrei, parcial, acertei, facil)
        }

        override suspend fun chavesExistentes(
            origem: String,
            referencias: List<String>,
        ): List<ChaveRevisaoEntidade> {
            contar("chavesExistentes")
            val alvo = referencias.toSet()
            val resultado =
                revisoes.values
                    .filter { it.origem == origem && it.referencia in alvo }
                    .map { ChaveRevisaoEntidade(it.origem, it.referencia) }
            linhasLidas += resultado.size
            return resultado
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
                        !it.concluido && !it.suspenso && it.proximaEm <= agora
                    }.sortedBy { it.proximaEm }
            linhasLidas += resultado.size
            return resultado
        }

        override suspend fun revisoesProximas(
            agora: Long,
            ate: Long?,
        ): List<RevisaoEntidade> {
            contar("revisoesProximas")
            val resultado =
                revisoes.values
                    .filter {
                        !it.concluido && !it.suspenso && it.proximaEm > agora && (ate == null || it.proximaEm <= ate)
                    }.sortedBy { it.proximaEm }
            linhasLidas += resultado.size
            return resultado
        }

        override suspend fun revisoesSuspensas(): List<RevisaoEntidade> {
            contar("revisoesSuspensas")
            val resultado =
                revisoes.values
                    .filter { !it.concluido && it.suspenso }
                    .sortedBy { it.proximaEm }
            linhasLidas += resultado.size
            return resultado
        }

        override suspend fun excluirRevisao(id: String) {
            contar("excluirRevisao")
            if (revisoes.remove(id) != null) linhasGravadas += 1
        }

        override suspend fun contarRevisoesPendentes(agora: Long): Int {
            contar("contarRevisoesPendentes")
            linhasLidas += 1
            return revisoes.values.count { !it.concluido && !it.suspenso && it.proximaEm <= agora }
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

    private fun popularRegistros(
        dao: DaoObservavel,
        quantidade: Int,
    ) {
        repeat(quantidade) { i ->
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
            val respostasHistoricas =
                if (i >= 100) {
                    listOf(RespostaRevisao.entries[i % RespostaRevisao.entries.size])
                } else {
                    emptyList()
                }
            val rev =
                ItemRevisao(
                    id = "r$i",
                    origem = OrigemRevisao.PONTO_CEGO,
                    referencia = "s$i:ciclo_caixa",
                    texto = "Explicação detalhada do item $i para revisão espaçada.",
                    etapa = 0,
                    proximaEm = if (devida) agora - (5 - i) * 1000L else agora + (i + 1) * 86_400_000L,
                    concluido = i >= 100,
                    resposta = respostasHistoricas.lastOrNull(),
                    respostas = respostasHistoricas,
                )
            dao.revisoes[rev.id] =
                revisaoParaEntidade(
                    rev,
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

    private fun popular500Registros(dao: DaoObservavel) = popularRegistros(dao, 500)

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
            servico.responderRevisao("r0", RespostaRevisao.ACERTEI, agora)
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
            // Só o mapa válido reconcilia a agenda usando consulta indexada pelas chaves candidatas, sem ler a tabela inteira.
            assertEquals(0, dao["revisoes"])
            assertEquals(2, dao["chavesExistentes"])
            assertEquals(4, dao.linhasLidas)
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
            assertEquals(0, dao["revisoes"])
            assertEquals(1, dao["chavesExistentes"])
            assertEquals(1, dao["salvarRevisoes"])
            assertEquals(2, dao.revisoes.size - 500)
            // Somente 1 mapa + 2 novas revisões (não regravou as 500 revisões existentes); analisar não começa ciclo (B3).
            assertEquals(3, dao.linhasGravadas)

            // Reabrir a mesma análise (B12) não grava nenhuma revisão nem lê a tabela inteira.
            dao.zerarContadores()
            servico.aposAnalise(caso, sessao)
            assertEquals(0, dao["revisoes"])
            assertEquals(1, dao["chavesExistentes"])
            assertEquals(0, dao["salvarRevisoes"])
            assertEquals(502, dao.revisoes.size)

            // Conversa grava apenas 1 revisão nova; repetir pula escrita e nunca lê a tabela inteira.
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
            assertEquals(0, dao["revisoes"])
            assertEquals(1, dao["chavesExistentes"])
            assertEquals(1, dao["salvarRevisoes"])
            assertEquals(1, dao.linhasGravadas)
            assertEquals(503, dao.revisoes.size)

            dao.zerarContadores()
            servico.aposConversa(conversa)
            assertEquals(0, dao["revisoes"])
            assertEquals(1, dao["chavesExistentes"])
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
            // Com a agenda completa, abrir o mapa lê o mapa e só as 2 chaves existentes do índice, sem gravar nada.
            assertEquals(3, mapaLidas)
            assertEquals(0, mapaGravadas)
        }

    @Test
    fun retencaoRevisoesUsaAgregacaoSemLerTabelaEConfereAposResponderEDesfazer() =
        runBlocking {
            val dao = DaoObservavel()
            popular500Registros(dao)
            dao.revisoes["r-corrompido"] = RevisaoEntidade("r-corrompido", 1, false, "{invalido")
            val arquivo = ArquivoProgressoRoom(dao)
            val servico =
                ServicoProgressoPadrao(
                    arquivo,
                    CasosNaoUsados,
                    SessoesNaoUsadas,
                    ConversasNaoUsadas,
                    MapeadorFixo(emptyList()),
                    { agora },
                )

            val esperadoInicial = retencaoDe(arquivo.revisoes())
            dao.zerarContadores()
            val inicial = servico.retencaoRevisoes()
            assertEquals(esperadoInicial, inicial)
            assertEquals(1, dao["retencaoRevisoes"])
            assertEquals(0, dao["revisoes"])
            assertEquals(1, dao.linhasLidas)

            val snapshot = arquivo.revisaoPorId("r0")!!
            dao.zerarContadores()
            servico.responderRevisao("r0", RespostaRevisao.ACERTEI, agora)
            val aposResposta = servico.retencaoRevisoes()
            assertEquals(0, dao["revisoes"])
            assertEquals(1, dao["retencaoRevisoes"])
            assertEquals(inicial.total + 1, aposResposta.total)
            assertEquals(inicial.acertei + 1, aposResposta.acertei)
            assertEquals(retencaoDe(arquivo.revisoes()), aposResposta)

            dao.zerarContadores()
            servico.restaurarRevisao(snapshot)
            val aposDesfazer = servico.retencaoRevisoes()
            assertEquals(0, dao["revisoes"])
            assertEquals(1, dao["retencaoRevisoes"])
            assertEquals(inicial, aposDesfazer)
            assertEquals(retencaoDe(arquivo.revisoes()), aposDesfazer)
        }

    @Test
    fun benchmark2000LinhasMantemContagemDeConsultasELatenciaConstantes() =
        runBlocking {
            suspend fun medir(totalLinhas: Int): Triple<Int, Int, Double> {
                val dao = DaoObservavel()
                popularRegistros(dao, totalLinhas)
                val servico =
                    ServicoProgressoPadrao(
                        ArquivoProgressoRoom(dao),
                        CasosNaoUsados,
                        SessoesNaoUsadas,
                        ConversasNaoUsadas,
                        MapeadorFixo(listOf("ciclo_caixa", "sazonalidade")),
                        { agora },
                    )
                val caso = casoFicticio("c-bench")

                // Aquecimento
                repeat(3) {
                    servico.retencaoRevisoes()
                    servico.mapaDaSessao("s0", 100L)
                }

                val iteracoes = 10
                dao.zerarContadores()
                val tempoNs =
                    measureNanoTime {
                        repeat(iteracoes) { idx ->
                            val id = "r${10 + idx}"
                            val antes = ArquivoProgressoRoom(dao).revisaoPorId(id)!!
                            servico.responderRevisao(id, RespostaRevisao.ACERTEI, agora + 5000L * 86_400_000L)
                            servico.retencaoRevisoes()
                            servico.restaurarRevisao(antes)
                            servico.retencaoRevisoes()
                            servico.aposAnalise(
                                caso,
                                SessaoAnalise("s-bench-$idx", "c-bench", criadaEm = 1, atualizadaEm = 10),
                            )
                        }
                    }
                assertEquals(0, dao["revisoes"])
                assertEquals(0, dao["revisoesPendentes"])
                return Triple(dao.linhasLidas / iteracoes, dao.linhasGravadas / iteracoes, tempoNs / 1e6 / iteracoes)
            }

            val (lidas20, gravadas20, ms20) = medir(20)
            val (lidas2000, gravadas2000, ms2000) = medir(2_000)

            println(
                "BENCHMARK_2000 20rows: read=$lidas20 write=$gravadas20 avgMs=${"%.3f".format(ms20)} | " +
                    "2000rows: read=$lidas2000 write=$gravadas2000 avgMs=${"%.3f".format(ms2000)}",
            )

            assertEquals(lidas20, lidas2000)
            assertEquals(gravadas20, gravadas2000)
        }

    @Test
    fun contarRevisoesPendentesUsaConsultaIndexadaSemLerNemDecodificarTabela() =
        runBlocking {
            val dao = DaoObservavel()
            popular500Registros(dao)
            val despachos = AtomicInteger(0)
            val executor = Executors.newSingleThreadExecutor { r -> Thread(r, "worker-contagem-teste") }
            val base = executor.asCoroutineDispatcher()
            val dispatcherObservado =
                object : CoroutineDispatcher() {
                    override fun dispatch(
                        context: CoroutineContext,
                        block: Runnable,
                    ) {
                        despachos.incrementAndGet()
                        base.dispatch(context, block)
                    }
                }
            try {
                val arquivo = ArquivoProgressoRoom(dao, dispatcherObservado)
                val servico =
                    ServicoProgressoPadrao(
                        arquivo,
                        CasosNaoUsados,
                        SessoesNaoUsadas,
                        ConversasNaoUsadas,
                        MapeadorFixo(emptyList()),
                        { agora },
                    )

                dao.zerarContadores()
                val total = servico.contarRevisoesPendentes(agora)

                assertEquals(5, total)
                assertEquals(1, dao["contarRevisoesPendentes"])
                assertEquals(0, dao["revisoesPendentes"])
                assertEquals(0, dao["revisoes"])
                assertEquals(1, dao.linhasLidas)
                assertEquals(0, despachos.get())
                assertEquals(servico.revisoesPendentes(agora).size, total)
            } finally {
                executor.shutdown()
            }
        }

    @Test
    fun sessoesNaSemanaConfereComMetricasEPulaTabelasNaoUsadas() =
        runBlocking {
            val zona = ZoneId.of("America/Sao_Paulo")
            val agoraSemana = Instant.parse("2026-12-09T15:00:00Z").toEpochMilli()
            val semanaAnterior = Instant.parse("2026-12-02T15:00:00Z").toEpochMilli()
            val avaliacaoSemana =
                Avaliacao(emptyList(), 0, emptyList(), emptyList(), emptyList(), emptyList(), agoraSemana - 60_000L)
            val avaliacaoAnterior =
                Avaliacao(emptyList(), 0, emptyList(), emptyList(), emptyList(), emptyList(), semanaAnterior)
            val analises =
                listOf(
                    SessaoAnalise("s-ok", "c1", criadaEm = 1, atualizadaEm = 10, avaliacao = avaliacaoSemana),
                    SessaoAnalise("s-curta", "c2", criadaEm = 1, atualizadaEm = 10, avaliacao = avaliacaoSemana),
                    SessaoAnalise("s-sem-trecho", "c3", criadaEm = 1, atualizadaEm = 10, avaliacao = avaliacaoSemana),
                    SessaoAnalise("s-antiga", "c4", criadaEm = 1, atualizadaEm = 10, avaliacao = avaliacaoAnterior),
                )
            val conversas =
                listOf(
                    SessaoConversa(
                        id = "v-ok",
                        casoId = "c1",
                        avaliacao = AvaliacaoConversa(emptyList(), 80, "", emptyList(), agoraSemana - 120_000L),
                        criadaEm = 1,
                        atualizadaEm = 10,
                    ),
                    SessaoConversa(id = "v-aberta", casoId = "c2", avaliacao = null, criadaEm = 1, atualizadaEm = 10),
                )

            val dao = DaoObservavel()
            popularRegistros(dao, 10)
            dao.ciclos["ciclo-1"] = CicloEntidade("ciclo-1", semanaAnterior, agoraSemana + 20 * 86_400_000L, true)
            dao.trechos["s-ok@1"] = TrechoEntidade("s-ok@1", "s-ok", 0L, 15 * 60_000L)
            dao.trechos["s-curta@1"] = TrechoEntidade("s-curta@1", "s-curta", 0L, 5 * 60_000L)
            dao.trechos["s-antiga@1"] = TrechoEntidade("s-antiga@1", "s-antiga", 0L, 15 * 60_000L)
            dao.trechos["v-ok@1"] = TrechoEntidade("v-ok@1", "v-ok", 0L, 12 * 60_000L)

            var sessoesListagens = 0
            var conversasListagens = 0
            val arquivoSessoes =
                object : ArquivoSessoes {
                    override suspend fun salvar(sessao: SessaoAnalise) = error("não usado")

                    override suspend fun buscar(id: String) = error("não usado")

                    override suspend fun listar(): List<SessaoAnalise> {
                        sessoesListagens++
                        return analises
                    }

                    override suspend fun doCaso(casoId: String) = error("não usado")
                }
            val arquivoConversas =
                object : ArquivoConversas {
                    override suspend fun salvar(sessao: SessaoConversa) = error("não usado")

                    override suspend fun buscar(id: String) = error("não usado")

                    override suspend fun listar(): List<SessaoConversa> {
                        conversasListagens++
                        return conversas
                    }

                    override suspend fun doCaso(casoId: String) = error("não usado")
                }
            val arquivoCasos =
                object : ArquivoCasos {
                    override suspend fun salvar(caso: Caso) = error("não usado")

                    override suspend fun buscar(id: String) = error("não usado")

                    override suspend fun listar(): List<Caso> = listOf(casoFicticio("c1"))

                    override suspend fun marcarFraco(
                        id: String,
                        motivo: String,
                        agora: Long,
                    ) = error("não usado")
                }

            val servicoAlvo =
                ServicoProgressoPadrao(
                    ArquivoProgressoRoom(dao),
                    CasosNaoUsados,
                    arquivoSessoes,
                    arquivoConversas,
                    MapeadorFixo(emptyList()),
                    { agoraSemana },
                    zona,
                )
            val servicoCompleto =
                ServicoProgressoPadrao(
                    ArquivoProgressoRoom(dao),
                    arquivoCasos,
                    arquivoSessoes,
                    arquivoConversas,
                    MapeadorFixo(emptyList()),
                    { agoraSemana },
                    zona,
                )

            dao.zerarContadores()
            val naSemana = servicoAlvo.sessoesNaSemana(agoraSemana)

            assertEquals(2, naSemana)
            assertEquals(1, sessoesListagens)
            assertEquals(1, conversasListagens)
            assertEquals(1, dao["trechos"])
            assertEquals(0, dao["mapas"])
            assertEquals(0, dao["diario"])
            assertEquals(0, dao["ciclos"])
            assertEquals(0, dao["revisoes"])
            assertEquals(0, dao["revisoesPendentes"])
            assertEquals(servicoCompleto.metricas(agoraSemana).sessoesNaSemana, naSemana)
        }

    @Test
    fun sessoesNaSemanaPulaTrechosQuandoNaoHaSessaoAvaliadaNaSemana() =
        runBlocking {
            val zona = ZoneId.of("America/Sao_Paulo")
            val agoraSemana = Instant.parse("2026-12-09T15:00:00Z").toEpochMilli()
            val semanaAnterior = Instant.parse("2026-12-02T15:00:00Z").toEpochMilli()
            val analises =
                listOf(
                    SessaoAnalise(
                        "s-antiga",
                        "c1",
                        criadaEm = 1,
                        atualizadaEm = 10,
                        avaliacao =
                            Avaliacao(emptyList(), 0, emptyList(), emptyList(), emptyList(), emptyList(), semanaAnterior),
                    ),
                )
            val conversas =
                listOf(
                    SessaoConversa(id = "v-aberta", casoId = "c1", avaliacao = null, criadaEm = 1, atualizadaEm = 10),
                )
            val dao = DaoObservavel()
            dao.trechos["s-antiga@1"] = TrechoEntidade("s-antiga@1", "s-antiga", 0L, 15 * 60_000L)

            var sessoesListagens = 0
            var conversasListagens = 0
            val servico =
                ServicoProgressoPadrao(
                    ArquivoProgressoRoom(dao),
                    CasosNaoUsados,
                    object : ArquivoSessoes {
                        override suspend fun salvar(sessao: SessaoAnalise) = error("não usado")

                        override suspend fun buscar(id: String) = error("não usado")

                        override suspend fun listar(): List<SessaoAnalise> {
                            sessoesListagens++
                            return analises
                        }

                        override suspend fun doCaso(casoId: String) = error("não usado")
                    },
                    object : ArquivoConversas {
                        override suspend fun salvar(sessao: SessaoConversa) = error("não usado")

                        override suspend fun buscar(id: String) = error("não usado")

                        override suspend fun listar(): List<SessaoConversa> {
                            conversasListagens++
                            return conversas
                        }

                        override suspend fun doCaso(casoId: String) = error("não usado")
                    },
                    MapeadorFixo(emptyList()),
                    { agoraSemana },
                    zona,
                )

            dao.zerarContadores()
            assertEquals(0, servico.sessoesNaSemana(agoraSemana))
            assertEquals(1, sessoesListagens)
            assertEquals(1, conversasListagens)
            assertEquals(0, dao["trechos"])
            assertEquals(0, dao["mapas"])
            assertEquals(0, dao["diario"])
            assertEquals(0, dao["ciclos"])
        }

    @Test
    fun decidirLembreteDoDiaCarregaSessoesEConversasUmaVezEPulaTrechosQuandoDesnecessario() =
        runBlocking {
            val zona = ZoneId.of("America/Sao_Paulo")
            val agoraSemana = Instant.parse("2026-12-09T15:00:00Z").toEpochMilli()
            val ontem = agoraSemana - 86_400_000L
            val anteontem = agoraSemana - 2 * 86_400_000L
            val semanaAnterior = Instant.parse("2026-12-02T15:00:00Z").toEpochMilli()
            val configLembrete =
                ConfigApp(
                    lembretesAtivos = true,
                    lembreteMinimoRevisoes = 3,
                    lembreteMetaSemanal = true,
                )

            fun avaliacaoEm(ms: Long) = Avaliacao(emptyList(), 0, emptyList(), emptyList(), emptyList(), emptyList(), ms)

            fun conversaEm(
                id: String,
                ms: Long,
            ) = SessaoConversa(
                id = id,
                casoId = "c1",
                avaliacao = AvaliacaoConversa(emptyList(), 80, "", emptyList(), ms),
                criadaEm = 1,
                atualizadaEm = 10,
            )

            class ConfigEmMemoria(
                var atual: ConfigApp = configLembrete,
            ) : RepositorioConfig {
                override suspend fun carregar(): ConfigApp = atual

                override suspend fun salvar(c: ConfigApp) {
                    atual = c
                }

                override suspend fun atualizar(transformar: (ConfigApp) -> ConfigApp): ConfigApp {
                    atual = transformar(atual)
                    return atual
                }
            }

            suspend fun executarCenario(
                analises: List<SessaoAnalise>,
                conversas: List<SessaoConversa>,
                trechos: Map<String, TrechoEntidade>,
                configRepo: ConfigEmMemoria = ConfigEmMemoria(),
            ): Pair<contraprova.lembretes.ConteudoLembrete?, Triple<Int, Int, DaoObservavel>> {
                val dao = DaoObservavel().apply { this.trechos.putAll(trechos) }
                var sessoesListagens = 0
                var conversasListagens = 0
                val servico =
                    ServicoProgressoPadrao(
                        arquivo = ArquivoProgressoRoom(dao),
                        casos = CasosNaoUsados,
                        sessoes =
                            object : ArquivoSessoes {
                                override suspend fun salvar(sessao: SessaoAnalise) = error("não usado")

                                override suspend fun buscar(id: String) = error("não usado")

                                override suspend fun listar(): List<SessaoAnalise> {
                                    sessoesListagens++
                                    return analises
                                }

                                override suspend fun doCaso(casoId: String) = error("não usado")
                            },
                        conversas =
                            object : ArquivoConversas {
                                override suspend fun salvar(sessao: SessaoConversa) = error("não usado")

                                override suspend fun buscar(id: String) = error("não usado")

                                override suspend fun listar(): List<SessaoConversa> {
                                    conversasListagens++
                                    return conversas
                                }

                                override suspend fun doCaso(casoId: String) = error("não usado")
                            },
                        mapeador = MapeadorFixo(emptyList()),
                        agora = { agoraSemana },
                        zona = zona,
                        config = configRepo,
                    )
                val conteudo = decidirLembreteDoDia(configLembrete, servico, agoraSemana)
                return conteudo to Triple(sessoesListagens, conversasListagens, dao)
            }

            // 1. Praticou hoje e falta completar a meta semanal: 1 leitura de sessões/conversas + 1 de trechos.
            val (conteudoMeta, contagensMeta) =
                executarCenario(
                    analises = listOf(SessaoAnalise("s-hoje", "c1", criadaEm = 1, atualizadaEm = 10, avaliacao = avaliacaoEm(agoraSemana - 60_000L))),
                    conversas = emptyList(),
                    trechos = mapOf("s-hoje@1" to TrechoEntidade("s-hoje@1", "s-hoje", 0L, 15 * 60_000L)),
                )
            assertNotNull(conteudoMeta)
            assertEquals(DestinoLembrete.INICIO, conteudoMeta!!.destino)
            assertTrue(conteudoMeta.mensagem.contains("Faltam 2 sessões"))
            assertEquals(1, contagensMeta.first)
            assertEquals(1, contagensMeta.second)
            assertEquals(1, contagensMeta.third["trechos"])
            assertEquals(0, contagensMeta.third["mapas"])
            assertEquals(0, contagensMeta.third["diario"])
            assertEquals(0, contagensMeta.third["ciclos"])

            // 2. Sequência em risco (praticou ontem, não hoje): 1 leitura de sessões/conversas e 0 de trechos.
            val (conteudoRisco, contagensRisco) =
                executarCenario(
                    analises = listOf(SessaoAnalise("s-ontem", "c1", criadaEm = 1, atualizadaEm = 10, avaliacao = avaliacaoEm(ontem))),
                    conversas = emptyList(),
                    trechos = mapOf("s-ontem@1" to TrechoEntidade("s-ontem@1", "s-ontem", 0L, 15 * 60_000L)),
                )
            assertNotNull(conteudoRisco)
            assertEquals("Sua sequência está em risco", conteudoRisco!!.titulo)
            assertEquals(1, contagensRisco.first)
            assertEquals(1, contagensRisco.second)
            assertEquals(0, contagensRisco.third["trechos"])

            // 3. Sem sessão avaliada na semana atual: 1 leitura de sessões/conversas e 0 de trechos.
            val (conteudoSemSemana, contagensSemSemana) =
                executarCenario(
                    analises = listOf(SessaoAnalise("s-antiga", "c1", criadaEm = 1, atualizadaEm = 10, avaliacao = avaliacaoEm(semanaAnterior))),
                    conversas = emptyList(),
                    trechos = mapOf("s-antiga@1" to TrechoEntidade("s-antiga@1", "s-antiga", 0L, 15 * 60_000L)),
                )
            assertNotNull(conteudoSemSemana)
            assertTrue(conteudoSemSemana!!.mensagem.contains("Faltam 3 sessões"))
            assertEquals(1, contagensSemSemana.first)
            assertEquals(1, contagensSemSemana.second)
            assertEquals(0, contagensSemSemana.third["trechos"])

            // 4. Proteção automática de sequência continua sendo persistida quando há lacuna de 1 dia.
            val configProtecao = ConfigEmMemoria()
            val (_, contagensProtecao) =
                executarCenario(
                    analises = listOf(SessaoAnalise("s-anteontem", "c1", criadaEm = 1, atualizadaEm = 10, avaliacao = avaliacaoEm(anteontem))),
                    conversas = listOf(conversaEm("v-hoje", agoraSemana - 60_000L)),
                    trechos = mapOf("v-hoje@1" to TrechoEntidade("v-hoje@1", "v-hoje", 0L, 15 * 60_000L)),
                    configRepo = configProtecao,
                )
            assertEquals(1, contagensProtecao.first)
            assertEquals(1, contagensProtecao.second)
            assertEquals(listOf("2026-12-08"), configProtecao.atual.diasProtegidosSequencia)
        }

    @Test
    fun metricasEResumoInicioExecutamAgregacaoNoDispatcherDeCalculo() =
        runBlocking {
            val zona = ZoneId.of("America/Sao_Paulo")
            val agoraSemana = Instant.parse("2026-12-09T15:00:00Z").toEpochMilli()
            val avaliacao = Avaliacao(emptyList(), 0, emptyList(), emptyList(), emptyList(), emptyList(), agoraSemana - 60_000L)
            val analises = listOf(SessaoAnalise("s1", "c1", criadaEm = 1, atualizadaEm = 10, avaliacao = avaliacao))
            val conversas =
                listOf(
                    SessaoConversa(
                        id = "v1",
                        casoId = "c1",
                        avaliacao = AvaliacaoConversa(emptyList(), 85, "", emptyList(), agoraSemana - 120_000L),
                        criadaEm = 1,
                        atualizadaEm = 10,
                    ),
                )
            val casos = listOf(casoFicticio("c1"))
            val dao = DaoObservavel()
            dao.ciclos["ciclo-1"] = CicloEntidade("ciclo-1", agoraSemana - 7 * 86_400_000L, agoraSemana + 21 * 86_400_000L, true)
            dao.trechos["s1@1"] = TrechoEntidade("s1@1", "s1", 0L, 15 * 60_000L)
            dao.trechos["v1@1"] = TrechoEntidade("v1@1", "v1", 0L, 12 * 60_000L)

            val despachos = AtomicInteger(0)
            val executor = Executors.newSingleThreadExecutor { r -> Thread(r, "worker-calculo-progresso") }
            val base = executor.asCoroutineDispatcher()
            val dispatcherCalculo =
                object : CoroutineDispatcher() {
                    override fun dispatch(
                        context: CoroutineContext,
                        block: Runnable,
                    ) {
                        despachos.incrementAndGet()
                        base.dispatch(
                            context,
                            Runnable {
                                assertEquals("worker-calculo-progresso", Thread.currentThread().name)
                                block.run()
                            },
                        )
                    }
                }

            try {
                assertNotEquals("worker-calculo-progresso", Thread.currentThread().name)
                val arquivo = ArquivoProgressoRoom(dao)
                val servico =
                    ServicoProgressoPadrao(
                        arquivo = arquivo,
                        casos =
                            object : ArquivoCasos {
                                override suspend fun salvar(caso: Caso) = error("não usado")

                                override suspend fun buscar(id: String) = error("não usado")

                                override suspend fun listar(): List<Caso> = casos

                                override suspend fun marcarFraco(
                                    id: String,
                                    motivo: String,
                                    agora: Long,
                                ) = error("não usado")
                            },
                        sessoes =
                            object : ArquivoSessoes {
                                override suspend fun salvar(sessao: SessaoAnalise) = error("não usado")

                                override suspend fun buscar(id: String) = error("não usado")

                                override suspend fun listar(): List<SessaoAnalise> = analises

                                override suspend fun doCaso(casoId: String) = error("não usado")
                            },
                        conversas =
                            object : ArquivoConversas {
                                override suspend fun salvar(sessao: SessaoConversa) = error("não usado")

                                override suspend fun buscar(id: String) = error("não usado")

                                override suspend fun listar(): List<SessaoConversa> = conversas

                                override suspend fun doCaso(casoId: String) = error("não usado")
                            },
                        mapeador = MapeadorFixo(emptyList()),
                        agora = { agoraSemana },
                        zona = zona,
                        dispatcherCalculo = dispatcherCalculo,
                    )

                val metricas = servico.metricas(agoraSemana)
                assertEquals(1, despachos.get())

                val esperado =
                    metricasD9(
                        mapas = emptyList(),
                        analises = analises,
                        conversas = conversas,
                        diario = emptyList(),
                        agora = agoraSemana,
                        zona = zona,
                        tempos = arquivo.trechos(),
                        ciclo = arquivo.ciclos().single(),
                    )
                assertEquals(esperado, metricas)

                val resumo = servico.resumoInicio(agoraSemana)
                assertEquals(metricas, resumo.metricas)
                assertEquals(2, despachos.get())

                servico.resumoSequencia(agoraSemana)
                assertEquals(3, despachos.get())

                assertEquals(2, servico.sessoesNaSemana(agoraSemana))
                assertTrue(despachos.get() >= 5)

                val antesLembrete = despachos.get()
                val lembrete = servico.resumoLembreteDiario(agoraSemana, incluirSessoesNaSemana = true)
                assertEquals(2, lembrete.sessoesNaSemana)
                assertTrue(despachos.get() >= antesLembrete + 2)
            } finally {
                executor.shutdown()
            }
        }

    @Test
    fun benchmark500SessoesMetricasResumoInicioELembreteDiario() =
        runBlocking {
            val zona = ZoneId.of("America/Sao_Paulo")
            val agoraBench = Instant.parse("2026-12-09T15:00:00Z").toEpochMilli()
            val diaMs = 86_400_000L
            val casos = (0 until 50).map { casoFicticio("c$it") }
            val dao = DaoObservavel()
            dao.ciclos["ciclo-ativo"] =
                CicloEntidade("ciclo-ativo", agoraBench - 14 * diaMs, agoraBench + 14 * diaMs, true)

            val analises =
                (0 until 300).map { i ->
                    val avaliadaEm = agoraBench - (i.toLong() % 180L) * diaMs - 60_000L
                    val id = "sa-$i"
                    repeat(6) { bloco ->
                        val ordem = (5 - bloco)
                        val inicio = ordem * 3 * 60_000L
                        dao.trechos["$id@$bloco"] = TrechoEntidade("$id@$bloco", id, inicio, inicio + 2 * 60_000L)
                    }
                    SessaoAnalise(
                        id = id,
                        casoId = "c${i % 50}",
                        criadaEm = avaliadaEm - 1_000_000L,
                        atualizadaEm = avaliadaEm,
                        avaliacao = Avaliacao(emptyList(), 0, emptyList(), emptyList(), emptyList(), emptyList(), avaliadaEm),
                    )
                }
            val conversas =
                (0 until 200).map { i ->
                    val avaliadaEm = agoraBench - (i.toLong() % 180L) * diaMs - 120_000L
                    val id = "sc-$i"
                    repeat(6) { bloco ->
                        val ordem = (5 - bloco)
                        val inicio = ordem * 3 * 60_000L
                        dao.trechos["$id@$bloco"] = TrechoEntidade("$id@$bloco", id, inicio, inicio + 2 * 60_000L)
                    }
                    SessaoConversa(
                        id = id,
                        casoId = "c${i % 50}",
                        avaliacao = AvaliacaoConversa(emptyList(), 80, "", emptyList(), avaliadaEm),
                        criadaEm = avaliadaEm - 1_000_000L,
                        atualizadaEm = avaliadaEm,
                    )
                }

            var sessoesListagens = 0
            var conversasListagens = 0
            val servico =
                ServicoProgressoPadrao(
                    arquivo = ArquivoProgressoRoom(dao),
                    casos =
                        object : ArquivoCasos {
                            override suspend fun salvar(caso: Caso) = error("não usado")

                            override suspend fun buscar(id: String) = error("não usado")

                            override suspend fun listar(): List<Caso> = casos

                            override suspend fun marcarFraco(
                                id: String,
                                motivo: String,
                                agora: Long,
                            ) = error("não usado")
                        },
                    sessoes =
                        object : ArquivoSessoes {
                            override suspend fun salvar(sessao: SessaoAnalise) = error("não usado")

                            override suspend fun buscar(id: String) = error("não usado")

                            override suspend fun listar(): List<SessaoAnalise> {
                                sessoesListagens++
                                return analises
                            }

                            override suspend fun doCaso(casoId: String) = error("não usado")
                        },
                    conversas =
                        object : ArquivoConversas {
                            override suspend fun salvar(sessao: SessaoConversa) = error("não usado")

                            override suspend fun buscar(id: String) = error("não usado")

                            override suspend fun listar(): List<SessaoConversa> {
                                conversasListagens++
                                return conversas
                            }

                            override suspend fun doCaso(casoId: String) = error("não usado")
                        },
                    mapeador = MapeadorFixo(emptyList()),
                    agora = { agoraBench },
                    zona = zona,
                )
            val configLembrete =
                ConfigApp(
                    lembretesAtivos = true,
                    lembreteMinimoRevisoes = 3,
                    lembreteMetaSemanal = true,
                )

            // Aquecimento
            repeat(3) {
                servico.metricas(agoraBench)
                servico.resumoInicio(agoraBench)
                decidirLembreteDoDia(configLembrete, servico, agoraBench)
            }

            val iteracoes = 10
            val tMetricas =
                measureNanoTime {
                    repeat(iteracoes) { servico.metricas(agoraBench) }
                }
            val tResumoInicio =
                measureNanoTime {
                    repeat(iteracoes) { servico.resumoInicio(agoraBench) }
                }
            sessoesListagens = 0
            conversasListagens = 0
            val tLembrete =
                measureNanoTime {
                    repeat(iteracoes) { decidirLembreteDoDia(configLembrete, servico, agoraBench) }
                }

            println(
                "BENCHMARK_PROGRESSO_AFTER 500sessoes: metricasAvgMs=${"%.3f".format(tMetricas / 1e6 / iteracoes)} " +
                    "resumoInicioAvgMs=${"%.3f".format(tResumoInicio / 1e6 / iteracoes)} " +
                    "lembreteAvgMs=${"%.3f".format(tLembrete / 1e6 / iteracoes)}",
            )

            assertEquals(iteracoes, sessoesListagens)
            assertEquals(iteracoes, conversasListagens)
        }
}
