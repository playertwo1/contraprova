package contraprova.ia

import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.asCoroutineDispatcher
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test
import java.io.BufferedReader
import java.io.InputStreamReader
import java.lang.management.ManagementFactory
import java.net.InetAddress
import java.net.ServerSocket
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicInteger
import java.util.concurrent.atomic.AtomicReference
import kotlin.coroutines.CoroutineContext

class ProvedorOpenAiDispatcherTest {
    private val schema =
        """{"type":"object","properties":{"ok":{"type":"boolean"}},"required":["ok"],"additionalProperties":false}"""

    private class WorkerObservado(
        val nomeThread: String = "worker-openai-teste",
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

    private val contaFalsa =
        object : Conta {
            override fun estado(): EstadoConta = EstadoConta.CHAVE_API

            override suspend fun definirChaveApi(chave: String) = Unit

            override suspend fun entrarComChatGpt(
                aguardarRetorno: suspend () -> Unit,
                abrirNavegador: (android.net.Uri) -> Unit,
            ) = Unit

            override suspend fun sair(): Boolean = true

            override suspend fun credencialParaUso(): CredencialIa = CredencialIa("token-ficticio", chatGpt = false)
        }

    private fun iniciarServidorLoopback(
        status: Int,
        contentType: String,
        body: String,
    ): Pair<ServerSocket, Thread> {
        val server = ServerSocket(0, 1, InetAddress.getByName("127.0.0.1"))
        val bytes = body.toByteArray(Charsets.UTF_8)
        val thread =
            Thread {
                runCatching {
                    server.accept().use { socket ->
                        val reader = BufferedReader(InputStreamReader(socket.getInputStream()))
                        var contentLength = 0
                        while (true) {
                            val line = reader.readLine() ?: break
                            if (line.isEmpty()) break
                            if (line.startsWith("Content-Length:", ignoreCase = true)) {
                                contentLength = line.substringAfter(':').trim().toIntOrNull() ?: 0
                            }
                        }
                        if (contentLength > 0) {
                            val buf = CharArray(contentLength)
                            var lidos = 0
                            while (lidos < contentLength) {
                                val n = reader.read(buf, lidos, contentLength - lidos)
                                if (n <= 0) break
                                lidos += n
                            }
                        }
                        val out = socket.getOutputStream()
                        val header =
                            "HTTP/1.1 $status OK\r\n" +
                                "Content-Type: $contentType\r\n" +
                                "Content-Length: ${bytes.size}\r\n" +
                                "Connection: close\r\n\r\n"
                        out.write(header.toByteArray(Charsets.US_ASCII))
                        out.write(bytes)
                        out.flush()
                    }
                }
            }.apply { start() }
        return server to thread
    }

    @Test
    fun gerarJsonDespachaMontagemELeituraSseNoWorkerECallbackSucessoNoChamador() {
        val sse =
            "data: {\"type\":\"response.output_text.delta\",\"delta\":\"{\\\"ok\\\":true}\"}\n\n" +
                "data: {\"type\":\"response.completed\"}\n\n"
        val (server, thread) = iniciarServidorLoopback(200, "text/event-stream", sse)
        val threadChamador = AtomicReference<String>()
        val threadSucesso = AtomicReference<String>()
        try {
            WorkerObservado().use { worker ->
                val provedor =
                    ProvedorOpenAi(
                        conta = contaFalsa,
                        modeloDe = { "gpt-example" },
                        aoConcluirComSucesso = { threadSucesso.set(Thread.currentThread().name) },
                        dispatcher = worker.dispatcher,
                        endpoint = "http://127.0.0.1:${server.localPort}/v1/responses",
                    )
                val saida =
                    runBlocking {
                        threadChamador.set(Thread.currentThread().name)
                        provedor.gerarJson(Papel.GERADOR, "prompt", schema, timeoutSegundos = 5)
                    }
                assertEquals("{\"ok\":true}", saida)
                assertTrue("esperava despachos no worker", worker.despachos.get() >= 3)
                assertEquals(threadChamador.get(), threadSucesso.get())
            }
        } finally {
            server.close()
            thread.join(2_000)
        }
    }

    @Test
    fun erroHttpDeCotaDespachaParseNoWorkerECallbackCotaNoChamador() {
        val corpo = """{"error":{"code":"subscription_sharing_usage_limit_exceeded"}}"""
        val (server, thread) = iniciarServidorLoopback(429, "application/json", corpo)
        val threadChamador = AtomicReference<String>()
        val threadCota = AtomicReference<String>()
        try {
            WorkerObservado().use { worker ->
                val provedor =
                    ProvedorOpenAi(
                        conta = contaFalsa,
                        aoFalharCota = { threadCota.set(Thread.currentThread().name) },
                        modeloDe = { "gpt-example" },
                        dispatcher = worker.dispatcher,
                        endpoint = "http://127.0.0.1:${server.localPort}/v1/responses",
                    )
                try {
                    runBlocking {
                        threadChamador.set(Thread.currentThread().name)
                        provedor.gerarJson(Papel.GERADOR, "prompt", schema, timeoutSegundos = 5)
                    }
                    fail("esperava ErroIa de cota")
                } catch (e: ErroIa) {
                    assertEquals(TipoErroIa.COTA, e.tipo)
                    assertTrue("esperava despachos no worker", worker.despachos.get() >= 3)
                    assertEquals(threadChamador.get(), threadCota.get())
                }
            }
        } finally {
            server.close()
            thread.join(2_000)
        }
    }

    @Test
    fun erroDeCotaNoStreamDisparaCallbackNoChamador() {
        val sse =
            "data: {\"type\":\"response.failed\",\"response\":{\"error\":{\"code\":\"subscription_sharing_usage_limit_exceeded\"}}}\n\n"
        val (server, thread) = iniciarServidorLoopback(200, "text/event-stream", sse)
        val threadChamador = AtomicReference<String>()
        val threadCota = AtomicReference<String>()
        try {
            WorkerObservado().use { worker ->
                val provedor =
                    ProvedorOpenAi(
                        conta = contaFalsa,
                        aoFalharCota = { threadCota.set(Thread.currentThread().name) },
                        modeloDe = { "gpt-example" },
                        dispatcher = worker.dispatcher,
                        endpoint = "http://127.0.0.1:${server.localPort}/v1/responses",
                    )
                try {
                    runBlocking {
                        threadChamador.set(Thread.currentThread().name)
                        provedor.gerarJson(Papel.GERADOR, "prompt", schema, timeoutSegundos = 5)
                    }
                    fail("esperava ErroIa de cota no stream")
                } catch (e: ErroIa) {
                    assertEquals(TipoErroIa.COTA, e.tipo)
                    assertEquals(threadChamador.get(), threadCota.get())
                }
            }
        } finally {
            server.close()
            thread.join(2_000)
        }
    }

    @Test
    fun benchmarkSse2000TokensReduzCpuNaThreadChamadoraComWorker() {
        val sse =
            buildString {
                repeat(2_000) { i ->
                    append("data: {\"type\":\"response.output_text.delta\",\"delta\":\"tok$i \"}\r\n\r\n")
                }
                append("data: {\"type\":\"response.completed\"}\r\n\r\n")
            }
        val mx = ManagementFactory.getThreadMXBean()
        if (!mx.isCurrentThreadCpuTimeSupported) return
        if (!mx.isThreadCpuTimeEnabled) mx.isThreadCpuTimeEnabled = true

        // Aquecimento
        repeat(3) { lerStreamOpenAiResponses(sse) }

        // O relógio de CPU por thread do Windows anda em passos de 15,6 ms: acumula 500 ms para o passo não decidir o resultado.
        val inicioSincrono = mx.currentThreadCpuTime
        var repeticoes = 0
        var cpuSincrono = 0L
        while (cpuSincrono < 500_000_000L) {
            lerStreamOpenAiResponses(sse)
            repeticoes++
            cpuSincrono = mx.currentThreadCpuTime - inicioSincrono
        }

        WorkerObservado("worker-bench-sse").use { worker ->
            val inicioWorker = mx.currentThreadCpuTime
            runBlocking {
                repeat(repeticoes) {
                    kotlinx.coroutines.withContext(worker.dispatcher) {
                        lerStreamOpenAiResponses(sse)
                    }
                }
            }
            val cpuWorker = mx.currentThreadCpuTime - inicioWorker
            assertTrue(
                "esperava CPU na thread chamadora menor com worker ($cpuWorker ns vs $cpuSincrono ns)",
                cpuWorker < cpuSincrono,
            )
        }
    }
}
