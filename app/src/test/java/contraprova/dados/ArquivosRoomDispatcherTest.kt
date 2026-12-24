package contraprova.dados

import contraprova.analise.ArquivoSessoesRoom
import contraprova.analise.Decisao
import contraprova.analise.Etapa
import contraprova.analise.Nota
import contraprova.analise.OpcaoDecisao
import contraprova.analise.Pergunta
import contraprova.analise.SessaoAnalise
import contraprova.analise.TipoNota
import contraprova.caso.ArquivoCasosRoom
import contraprova.caso.Caso
import contraprova.caso.MotivoFraco
import contraprova.caso.carregarCasosReferencia
import contraprova.conversa.ArquivoConversasRoom
import contraprova.conversa.Autor
import contraprova.conversa.AvaliacaoConversa
import contraprova.conversa.ComentarioReplay
import contraprova.conversa.Mensagem
import contraprova.conversa.PersonaCliente
import contraprova.conversa.SessaoConversa
import contraprova.conversa.TipoComentario
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.Runnable
import kotlinx.coroutines.asCoroutineDispatcher
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withContext
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.lang.management.ManagementFactory
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicInteger
import kotlin.coroutines.CoroutineContext

class ArquivosRoomDispatcherTest {
    private val casosReferencia: List<Caso> by lazy {
        carregarCasosReferencia { caminho ->
            File("src/main/assets/$caminho").readText(Charsets.UTF_8)
        }.mapIndexed { idx, ref -> ref.caso.copy(criadoEm = 1_000L + idx) }
    }

    private class CasoDaoEmMemoria(
        private val threadProibida: String? = null,
    ) : CasoDao {
        val itens = linkedMapOf<String, CasoEntidade>()
        val threadsChamadas = mutableListOf<String>()

        private fun registrarThread() {
            val atual = Thread.currentThread().name
            threadsChamadas += atual
            if (threadProibida != null) {
                assertNotEquals(
                    "Chamada ao CasoDao não deve rodar no dispatcher de JSON",
                    threadProibida,
                    atual,
                )
            }
        }

        override suspend fun salvar(caso: CasoEntidade) {
            registrarThread()
            itens[caso.id] = caso
        }

        override suspend fun buscar(id: String): CasoEntidade? {
            registrarThread()
            return itens[id]
        }

        override suspend fun listar(): List<CasoEntidade> {
            registrarThread()
            return itens.values.sortedWith(
                compareByDescending<CasoEntidade> {
                    it.criadoEm
                }.thenBy { it.id },
            )
        }

        override suspend fun excluir(id: String) {
            registrarThread()
            itens.remove(id)
        }
    }

    private class SessaoDaoEmMemoria(
        private val threadProibida: String? = null,
    ) : SessaoDao {
        val itens = linkedMapOf<String, SessaoEntidade>()
        val threadsChamadas = mutableListOf<String>()

        private fun registrarThread() {
            val atual = Thread.currentThread().name
            threadsChamadas += atual
            if (threadProibida != null) {
                assertNotEquals(
                    "Chamada ao SessaoDao não deve rodar no dispatcher de JSON",
                    threadProibida,
                    atual,
                )
            }
        }

        override suspend fun salvar(sessao: SessaoEntidade) {
            registrarThread()
            itens[sessao.id] = sessao
        }

        override suspend fun buscar(id: String): SessaoEntidade? {
            registrarThread()
            return itens[id]
        }

        override suspend fun listar(): List<SessaoEntidade> {
            registrarThread()
            return itens.values.sortedWith(
                compareByDescending<SessaoEntidade> {
                    it.criadaEm
                }.thenBy { it.id },
            )
        }

        override suspend fun listarPorModo(modo: String): List<SessaoEntidade> {
            registrarThread()
            return itens.values
                .filter { it.modo == modo }
                .sortedWith(compareByDescending<SessaoEntidade> { it.criadaEm }.thenBy { it.id })
        }

        override suspend fun doCaso(
            casoId: String,
            modo: String,
        ): List<SessaoEntidade> {
            registrarThread()
            return itens.values
                .filter { it.casoId == casoId && it.modo == modo }
                .sortedWith(compareByDescending<SessaoEntidade> { it.criadaEm }.thenBy { it.id })
        }

        override suspend fun excluir(id: String) {
            registrarThread()
            itens.remove(id)
        }
    }

    private class WorkerObservado(
        val nomeThread: String = "worker-json-teste",
    ) : AutoCloseable {
        val despachos = AtomicInteger(0)
        private val executor = Executors.newSingleThreadExecutor { r -> Thread(r, nomeThread) }
        private val base = executor.asCoroutineDispatcher()
        val dispatcher: CoroutineDispatcher =
            object : CoroutineDispatcher() {
                override fun dispatch(
                    context: CoroutineContext,
                    block: Runnable,
                ) {
                    despachos.incrementAndGet()
                    base.dispatch(
                        context,
                        Runnable {
                            assertEquals(nomeThread, Thread.currentThread().name)
                            block.run()
                        },
                    )
                }
            }

        override fun close() {
            executor.shutdown()
        }
    }

    private val dispatcherSincrono =
        object : CoroutineDispatcher() {
            override fun dispatch(
                context: CoroutineContext,
                block: Runnable,
            ) = block.run()
        }

    private fun sessaoAnalise(
        id: String,
        casoId: String,
        criadaEm: Long,
        atualizadaEm: Long,
        turnos: Int = 6,
    ) = SessaoAnalise(
        id = id,
        casoId = casoId,
        etapa = Etapa.DECISAO,
        perguntas =
            List(turnos) { i ->
                Pergunta(
                    id = "$id-p$i",
                    texto = "Pergunta detalhada $i sobre capital de giro, prazo de recebimento e concentração de clientes.",
                    resposta = "Resposta longa $i explicando sazonalidade, renovação de contrato e composição de estoques.",
                    fatosLiberados = listOf("f$i"),
                    feitaEm = criadaEm + i * 10L,
                )
            },
        notas =
            List(turnos) { i ->
                Nota(
                    "$id-n$i",
                    TipoNota.HIPOTESE,
                    "Nota de análise $i avaliando risco de liquidez.",
                    listOf("$id-p$i"),
                    criadaEm + i * 10L + 5L,
                )
            },
        decisao =
            Decisao(
                OpcaoDecisao.APROVAR_COM_CONDICOES,
                "Justificativa completa com condicionantes de garantia e acompanhamento trimestral.",
                emptyList(),
                78,
            ),
        criadaEm = criadaEm,
        atualizadaEm = atualizadaEm,
    )

    private fun sessaoConversa(
        id: String,
        casoId: String,
        criadaEm: Long,
        atualizadaEm: Long,
        turnos: Int = 8,
    ) = SessaoConversa(
        id = id,
        casoId = casoId,
        persona =
            PersonaCliente(
                nome = "Carla Mendes",
                idade = 42,
                cargo = "Sócia-diretora",
                temperamento = "direta",
                estiloFala = "objetiva",
                prioridades = listOf("prazo de carência", "velocidade de liberação"),
                irritaCom = listOf("jargão bancário"),
                objecoes = listOf("taxa elevada", "exigência de garantia real"),
                naoAceita = "redução acima de 30% no valor solicitado",
            ),
        mensagens =
            List(turnos * 2) { i ->
                Mensagem(
                    id = "$id-m$i",
                    autor = if (i % 2 == 0) Autor.GERENTE else Autor.CLIENTE,
                    texto = "Mensagem $i da conversa comercial tratando de fluxo de caixa, garantias e prazo de pagamento.",
                    enviadaEm = criadaEm + i * 15L,
                )
            },
        fatosRevelados = List(turnos) { i -> "f$i" },
        humor = "cauteloso",
        avaliacao =
            AvaliacaoConversa(
                criterios = emptyList(),
                total = 74,
                resumo = "Boa condução da entrevista com espaço para aprofundar garantias.",
                comentarios =
                    List(turnos) { i ->
                        ComentarioReplay(
                            "$id-m${i * 2}",
                            TipoComentario.PONTO_FORTE,
                            "Boa pergunta aberta $i.",
                            null,
                        )
                    },
                avaliadaEm = atualizadaEm,
            ),
        criadaEm = criadaEm,
        atualizadaEm = atualizadaEm,
    )

    @Test
    fun arquivoCasosRoomDespachaTodoJsonNoWorkerEMantemDaoForaDoWithContext() =
        runBlocking {
            WorkerObservado().use { worker ->
                assertNotEquals(worker.nomeThread, Thread.currentThread().name)
                val dao = CasoDaoEmMemoria(threadProibida = worker.nomeThread)
                val arquivo = ArquivoCasosRoom(RepositorioCasos(dao), worker.dispatcher)
                val caso = casosReferencia.first()

                arquivo.salvar(caso)
                assertEquals(1, worker.despachos.get())

                assertEquals(caso, arquivo.buscar(caso.id))
                assertEquals(2, worker.despachos.get())

                assertEquals(listOf(caso), arquivo.listar())
                assertEquals(3, worker.despachos.get())

                // marcarFraco lê (buscar) e grava (salvar) — ambos devem despachar JSON no worker.
                arquivo.marcarFraco(caso.id, "fatos inconsistentes", agora = 9_999L)
                assertEquals(5, worker.despachos.get())
                assertEquals(
                    MotivoFraco("fatos inconsistentes", 9_999L),
                    arquivo.buscar(caso.id)?.fraco,
                )
                assertEquals(6, worker.despachos.get())

                // Registro inexistente não despacha JSON desnecessariamente.
                assertNull(arquivo.buscar("inexistente"))
                arquivo.marcarFraco("inexistente", "motivo", agora = 10_000L)
                assertEquals(6, worker.despachos.get())
                assertTrue(dao.threadsChamadas.isNotEmpty())
            }
        }

    @Test
    fun arquivoSessoesRoomDespachaTodoJsonESelecaoDoCasoNoWorker() =
        runBlocking {
            WorkerObservado().use { worker ->
                assertNotEquals(worker.nomeThread, Thread.currentThread().name)
                val dao = SessaoDaoEmMemoria(threadProibida = worker.nomeThread)
                val arquivo = ArquivoSessoesRoom(RepositorioSessoes(dao), worker.dispatcher)

                // s1 foi criada antes mas atualizada depois: doCaso deve escolher s1 pelo maior atualizadaEm.
                val s1 = sessaoAnalise("s1", "c1", criadaEm = 100L, atualizadaEm = 500L)
                val s2 = sessaoAnalise("s2", "c1", criadaEm = 200L, atualizadaEm = 300L)

                arquivo.salvar(s1)
                assertEquals(1, worker.despachos.get())
                arquivo.salvar(s2)
                assertEquals(2, worker.despachos.get())

                assertEquals(s1, arquivo.buscar("s1"))
                assertEquals(3, worker.despachos.get())

                assertEquals(listOf(s2, s1), arquivo.listar())
                assertEquals(4, worker.despachos.get())

                assertEquals(s1, arquivo.doCaso("c1"))
                assertEquals(5, worker.despachos.get())

                assertNull(arquivo.buscar("inexistente"))
                assertEquals(5, worker.despachos.get())
                assertTrue(dao.threadsChamadas.isNotEmpty())
            }
        }

    @Test
    fun arquivoConversasRoomDespachaTodoJsonESelecaoDoCasoNoWorker() =
        runBlocking {
            WorkerObservado().use { worker ->
                assertNotEquals(worker.nomeThread, Thread.currentThread().name)
                val dao = SessaoDaoEmMemoria(threadProibida = worker.nomeThread)
                val arquivo = ArquivoConversasRoom(RepositorioSessoes(dao), worker.dispatcher)

                // v1 foi criada antes mas atualizada depois: doCaso deve escolher v1 pelo maior atualizadaEm.
                val v1 = sessaoConversa("v1", "c1", criadaEm = 100L, atualizadaEm = 600L)
                val v2 = sessaoConversa("v2", "c1", criadaEm = 200L, atualizadaEm = 400L)

                arquivo.salvar(v1)
                assertEquals(1, worker.despachos.get())
                arquivo.salvar(v2)
                assertEquals(2, worker.despachos.get())

                assertEquals(v1, arquivo.buscar("v1"))
                assertEquals(3, worker.despachos.get())

                assertEquals(listOf(v2, v1), arquivo.listar())
                assertEquals(4, worker.despachos.get())

                assertEquals(v1, arquivo.doCaso("c1"))
                assertEquals(5, worker.despachos.get())

                // Registro de outro modo ("analise") deve devolver null sem despachar decodificação.
                dao.itens["outra"] = SessaoEntidade("outra", "c1", "analise", 300L, "{}")
                assertNull(arquivo.buscar("outra"))
                assertNull(arquivo.buscar("inexistente"))
                assertEquals(5, worker.despachos.get())
                assertTrue(dao.threadsChamadas.isNotEmpty())
            }
        }

    @Test
    fun buscarPreservaFiltroDeModoEmConversasESemFiltroEmSessoes() =
        runBlocking {
            WorkerObservado().use { worker ->
                val dao = SessaoDaoEmMemoria(threadProibida = worker.nomeThread)
                val repo = RepositorioSessoes(dao)
                val sessoes = ArquivoSessoesRoom(repo, worker.dispatcher)
                val conversas = ArquivoConversasRoom(repo, worker.dispatcher)

                val analise = sessaoAnalise("a-outro-modo", "c1", criadaEm = 10L, atualizadaEm = 20L)
                val conversa = sessaoConversa("v-outro-modo", "c1", criadaEm = 10L, atualizadaEm = 20L)

                sessoes.salvar(analise)
                conversas.salvar(conversa)
                val dadosAnalise = requireNotNull(dao.itens[analise.id]).dados
                val dadosConversa = requireNotNull(dao.itens[conversa.id]).dados

                // Troca o modo gravado mantendo o JSON válido de cada tipo.
                dao.itens[analise.id] = SessaoEntidade(analise.id, analise.casoId, MODO_SESSAO_CONVERSA, analise.criadaEm, dadosAnalise)
                dao.itens[conversa.id] = SessaoEntidade(conversa.id, conversa.casoId, MODO_SESSAO_ANALISE, conversa.criadaEm, dadosConversa)
                worker.despachos.set(0)

                // ArquivoSessoesRoom.buscar mantém busca sem filtro de modo e despacha decodificação.
                assertEquals(analise, sessoes.buscar(analise.id))
                assertEquals(1, worker.despachos.get())

                // ArquivoConversasRoom.buscar filtra por MODO_SESSAO_CONVERSA e retorna null sem despachar.
                assertNull(conversas.buscar(conversa.id))
                assertEquals(1, worker.despachos.get())
            }
        }

    @Test
    fun registrosCorrompidosSaoIgnoradosEPreservadosNosTresAdaptadores() =
        runBlocking {
            WorkerObservado().use { worker ->
                val casoDao = CasoDaoEmMemoria(threadProibida = worker.nomeThread)
                val sessaoDao = SessaoDaoEmMemoria(threadProibida = worker.nomeThread)
                val casos = ArquivoCasosRoom(RepositorioCasos(casoDao), worker.dispatcher)
                val sessoes = ArquivoSessoesRoom(RepositorioSessoes(sessaoDao), worker.dispatcher)
                val conversas = ArquivoConversasRoom(RepositorioSessoes(sessaoDao), worker.dispatcher)

                val casoValido = casosReferencia.first()
                val analiseValida =
                    sessaoAnalise("a-ok", casoValido.id, criadaEm = 10L, atualizadaEm = 20L)
                val conversaValida =
                    sessaoConversa("v-ok", casoValido.id, criadaEm = 10L, atualizadaEm = 20L)

                casos.salvar(casoValido)
                sessoes.salvar(analiseValida)
                conversas.salvar(conversaValida)

                casoDao.itens["c-corrompido"] = CasoEntidade("c-corrompido", 9_999L, "{invalido")
                sessaoDao.itens["a-corrompida"] =
                    SessaoEntidade("a-corrompida", casoValido.id, "analise", 9_999L, "{invalido")
                sessaoDao.itens["v-corrompida"] =
                    SessaoEntidade("v-corrompida", casoValido.id, "conversa", 9_999L, "{invalido")

                assertNull(casos.buscar("c-corrompido"))
                assertEquals(listOf(casoValido), casos.listar())
                casos.marcarFraco("c-corrompido", "motivo", agora = 50L)

                assertNull(sessoes.buscar("a-corrompida"))
                assertEquals(listOf(analiseValida), sessoes.listar())
                assertEquals(analiseValida, sessoes.doCaso(casoValido.id))

                assertNull(conversas.buscar("v-corrompida"))
                assertEquals(listOf(conversaValida), conversas.listar())
                assertEquals(conversaValida, conversas.doCaso(casoValido.id))

                // Nenhum registro corrompido foi apagado ou sobrescrito.
                assertEquals("{invalido", casoDao.itens["c-corrompido"]?.dados)
                assertEquals("{invalido", sessaoDao.itens["a-corrompida"]?.dados)
                assertEquals("{invalido", sessaoDao.itens["v-corrompida"]?.dados)
            }
        }

    @Test
    fun salvarDentroDeNonCancellableCompletaMesmoComPaiCancelado() =
        runBlocking {
            WorkerObservado().use { worker ->
                val dao = SessaoDaoEmMemoria(threadProibida = worker.nomeThread)
                val conversas = ArquivoConversasRoom(RepositorioSessoes(dao), worker.dispatcher)
                val sessao = sessaoConversa("v-nc", "c1", criadaEm = 1L, atualizadaEm = 2L)

                val job =
                    launch(start = CoroutineStart.UNDISPATCHED) {
                        withContext(NonCancellable) {
                            conversas.salvar(sessao)
                        }
                    }
                job.cancelAndJoin()

                assertNotNull(dao.itens["v-nc"])
                assertEquals(sessao, conversas.buscar("v-nc"))
            }
        }

    @Test
    fun construtoresPadraoFuncionamComDispatcherDefault() =
        runBlocking {
            val casoDao = CasoDaoEmMemoria()
            val sessaoDao = SessaoDaoEmMemoria()
            val casos = ArquivoCasosRoom(RepositorioCasos(casoDao))
            val sessoes = ArquivoSessoesRoom(RepositorioSessoes(sessaoDao))
            val conversas = ArquivoConversasRoom(RepositorioSessoes(sessaoDao))

            val caso = casosReferencia.first()
            val analise = sessaoAnalise("a1", caso.id, 1L, 2L)
            val conversa = sessaoConversa("v1", caso.id, 1L, 2L)

            casos.salvar(caso)
            sessoes.salvar(analise)
            conversas.salvar(conversa)

            assertEquals(caso, casos.buscar(caso.id))
            assertEquals(analise, sessoes.buscar(analise.id))
            assertEquals(conversa, conversas.buscar(conversa.id))
        }

    @Test
    fun benchmarkDozeCasosESessoesMultiturnoReduzCpuNaThreadChamadora() =
        runBlocking {
            assertEquals(12, casosReferencia.size)
            val threadBean = ManagementFactory.getThreadMXBean()
            val cpuSuportada = threadBean.isCurrentThreadCpuTimeSupported

            val casoDao = CasoDaoEmMemoria()
            val sessaoDao = SessaoDaoEmMemoria()
            val repoCasos = RepositorioCasos(casoDao)
            val repoSessoes = RepositorioSessoes(sessaoDao)

            val casosAntes = ArquivoCasosRoom(repoCasos, dispatcherSincrono)
            val sessoesAntes = ArquivoSessoesRoom(repoSessoes, dispatcherSincrono)
            val conversasAntes = ArquivoConversasRoom(repoSessoes, dispatcherSincrono)

            // Popula 12 casos de referência + 2 sessões de análise e 2 conversas por caso.
            casosReferencia.forEachIndexed { idx, caso ->
                casosAntes.salvar(caso)
                sessoesAntes.salvar(sessaoAnalise("a-$idx-1", caso.id, 1_000L + idx, 2_000L + idx))
                sessoesAntes.salvar(sessaoAnalise("a-$idx-2", caso.id, 1_500L + idx, 3_000L + idx))
                conversasAntes.salvar(sessaoConversa("v-$idx-1", caso.id, 1_000L + idx, 2_000L + idx))
                conversasAntes.salvar(sessaoConversa("v-$idx-2", caso.id, 1_500L + idx, 3_000L + idx))
            }

            val alvoCaso = casosReferencia.first()
            val alvoAnalise = sessaoAnalise("a-0-2", alvoCaso.id, 1_500L, 3_000L)
            val alvoConversa = sessaoConversa("v-0-2", alvoCaso.id, 1_500L, 3_000L)

            suspend fun medirCpuMs(
                iteracoes: Int,
                bloco: suspend () -> Unit,
            ): Double {
                val inicio = if (cpuSuportada) threadBean.currentThreadCpuTime else System.nanoTime()
                repeat(iteracoes) { bloco() }
                val fim = if (cpuSuportada) threadBean.currentThreadCpuTime else System.nanoTime()
                return (fim - inicio) / 1e6 / iteracoes
            }

            // Aquecimento
            repeat(3) {
                casosAntes.listar()
                sessoesAntes.listar()
                conversasAntes.listar()
            }

            val iteracoes = 15
            // O relógio de CPU do Windows avança em passos de ~16 ms: com poucas leituras as duas medidas davam zero.
            val iteracoesListar = 300
            val antesListar =
                medirCpuMs(iteracoesListar) {
                    assertEquals(12, casosAntes.listar().size)
                    assertEquals(24, sessoesAntes.listar().size)
                    assertEquals(24, conversasAntes.listar().size)
                }
            val antesBuscar =
                medirCpuMs(iteracoes) {
                    assertNotNull(casosAntes.buscar(alvoCaso.id))
                    assertNotNull(sessoesAntes.buscar(alvoAnalise.id))
                    assertNotNull(conversasAntes.buscar(alvoConversa.id))
                }
            val antesDoCaso =
                medirCpuMs(iteracoes) {
                    assertEquals("a-0-2", sessoesAntes.doCaso(alvoCaso.id)?.id)
                    assertEquals("v-0-2", conversasAntes.doCaso(alvoCaso.id)?.id)
                }
            val antesSalvar =
                medirCpuMs(iteracoes) {
                    casosAntes.salvar(alvoCaso)
                    sessoesAntes.salvar(alvoAnalise)
                    conversasAntes.salvar(alvoConversa)
                }
            val antesMarcarFraco =
                medirCpuMs(iteracoes) {
                    casosAntes.marcarFraco(alvoCaso.id, "benchmark", agora = 99_999L)
                }

            WorkerObservado("worker-bench").use { worker ->
                val casosDepois = ArquivoCasosRoom(repoCasos, worker.dispatcher)
                val sessoesDepois = ArquivoSessoesRoom(repoSessoes, worker.dispatcher)
                val conversasDepois = ArquivoConversasRoom(repoSessoes, worker.dispatcher)

                // Aquecimento do worker
                repeat(3) {
                    casosDepois.listar()
                    sessoesDepois.listar()
                    conversasDepois.listar()
                }
                worker.despachos.set(0)

                val depoisListar =
                    medirCpuMs(iteracoesListar) {
                        assertEquals(12, casosDepois.listar().size)
                        assertEquals(24, sessoesDepois.listar().size)
                        assertEquals(24, conversasDepois.listar().size)
                    }
                val depoisBuscar =
                    medirCpuMs(iteracoes) {
                        assertNotNull(casosDepois.buscar(alvoCaso.id))
                        assertNotNull(sessoesDepois.buscar(alvoAnalise.id))
                        assertNotNull(conversasDepois.buscar(alvoConversa.id))
                    }
                val depoisDoCaso =
                    medirCpuMs(iteracoes) {
                        assertEquals("a-0-2", sessoesDepois.doCaso(alvoCaso.id)?.id)
                        assertEquals("v-0-2", conversasDepois.doCaso(alvoCaso.id)?.id)
                    }
                val depoisSalvar =
                    medirCpuMs(iteracoes) {
                        casosDepois.salvar(alvoCaso)
                        sessoesDepois.salvar(alvoAnalise)
                        conversasDepois.salvar(alvoConversa)
                    }
                val depoisMarcarFraco =
                    medirCpuMs(iteracoes) {
                        casosDepois.marcarFraco(alvoCaso.id, "benchmark", agora = 99_999L)
                    }

                println(
                    "BENCHMARK_CALLER_CPU listar:      before=${"%.3f".format(
                        antesListar,
                    )}ms after=${"%.3f".format(depoisListar)}ms",
                )
                println(
                    "BENCHMARK_CALLER_CPU buscar:      before=${"%.3f".format(
                        antesBuscar,
                    )}ms after=${"%.3f".format(depoisBuscar)}ms",
                )
                println(
                    "BENCHMARK_CALLER_CPU doCaso:      before=${"%.3f".format(
                        antesDoCaso,
                    )}ms after=${"%.3f".format(depoisDoCaso)}ms",
                )
                println(
                    "BENCHMARK_CALLER_CPU salvar:      before=${"%.3f".format(
                        antesSalvar,
                    )}ms after=${"%.3f".format(depoisSalvar)}ms",
                )
                println(
                    "BENCHMARK_CALLER_CPU marcarFraco: before=${"%.3f".format(
                        antesMarcarFraco,
                    )}ms after=${"%.3f".format(depoisMarcarFraco)}ms",
                )

                // Por iteração: 3 listar; 3 buscar + 2 doCaso + 3 salvar + 2 marcarFraco.
                assertEquals(iteracoesListar * 3 + iteracoes * 10, worker.despachos.get())
                if (cpuSuportada) {
                    assertTrue(
                        "CPU na thread chamadora em listar deveria cair com dispatcher de fundo (antes=$antesListar ms, depois=$depoisListar ms)",
                        depoisListar < antesListar,
                    )
                }
            }
        }
}
