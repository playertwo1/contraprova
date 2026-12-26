package contraprova.ia

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.asCoroutineDispatcher
import kotlinx.coroutines.async
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test
import java.io.BufferedReader
import java.io.InputStreamReader
import java.net.InetAddress
import java.net.ServerSocket
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicInteger
import java.util.concurrent.atomic.AtomicReference
import kotlin.coroutines.CoroutineContext

class ProvedorGeminiDispatcherTest {
    private val schema =
        """{"type":"object","properties":{"ok":{"type":"boolean"}},"required":["ok"],"additionalProperties":false}"""

    private class WorkerObservado(
        val nomeThread: String = "worker-gemini-teste",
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
        object : ContaGemini {
            override fun conectada(): Boolean = true

            override suspend fun definirChaveApi(chave: String) = Unit

            override suspend fun removerChave() = Unit

            override suspend fun chaveParaUso(): String = "chave-gemini-ficticia"
        }

    private data class RequisicaoCapturada(
        val requestLine: String,
        val headers: Map<String, String>,
    )

    private fun iniciarServidorLoopback(
        status: Int,
        body: String,
        atrasoMs: Long = 0L,
        aoReceberConexao: (() -> Unit)? = null,
    ): Triple<ServerSocket, Thread, AtomicReference<RequisicaoCapturada>> {
        val server = ServerSocket(0, 1, InetAddress.getByName("127.0.0.1"))
        val capturada = AtomicReference<RequisicaoCapturada>()
        val bytes = body.toByteArray(Charsets.UTF_8)
        val thread =
            Thread {
                runCatching {
                    server.accept().use { socket ->
                        aoReceberConexao?.invoke()
                        val reader = BufferedReader(InputStreamReader(socket.getInputStream()))
                        val requestLine = reader.readLine().orEmpty()
                        val headers = mutableMapOf<String, String>()
                        var contentLength = 0
                        while (true) {
                            val line = reader.readLine() ?: break
                            if (line.isEmpty()) break
                            val idx = line.indexOf(':')
                            if (idx > 0) {
                                val nome = line.substring(0, idx).trim().lowercase()
                                val valor = line.substring(idx + 1).trim()
                                headers[nome] = valor
                                if (nome == "content-length") {
                                    contentLength = valor.toIntOrNull() ?: 0
                                }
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
                        capturada.set(RequisicaoCapturada(requestLine, headers))
                        if (atrasoMs > 0) Thread.sleep(atrasoMs)
                        val out = socket.getOutputStream()
                        val header =
                            "HTTP/1.1 $status OK\r\n" +
                                "Content-Type: application/json\r\n" +
                                "Content-Length: ${bytes.size}\r\n" +
                                "Connection: close\r\n\r\n"
                        out.write(header.toByteArray(Charsets.US_ASCII))
                        out.write(bytes)
                        out.flush()
                    }
                }
            }.apply { start() }
        return Triple(server, thread, capturada)
    }

    @Test
    fun gerarJsonDespachaNoWorkerEEnviaChaveApenasNoHeader() {
        val corpo = """{"candidates":[{"content":{"parts":[{"text":"{\"ok\":true}"}]}}]}"""
        val (server, thread, capturada) = iniciarServidorLoopback(200, corpo)
        try {
            WorkerObservado().use { worker ->
                val provedor =
                    ProvedorGemini(
                        conta = contaFalsa,
                        modeloDe = { "gemini-example" },
                        dispatcher = worker.dispatcher,
                        baseUrl = "http://127.0.0.1:${server.localPort}/v1beta/models",
                    )
                val saida =
                    runBlocking {
                        provedor.gerarJson(Papel.GERADOR, "prompt", schema, timeoutSegundos = 5)
                    }
                assertEquals("{\"ok\":true}", saida)
                assertTrue("esperava despachos no worker", worker.despachos.get() >= 3)
                val req = capturada.get()
                assertEquals("POST /v1beta/models/gemini-example:generateContent HTTP/1.1", req.requestLine)
                assertFalse(req.requestLine.contains("chave-gemini-ficticia"))
                assertEquals("chave-gemini-ficticia", req.headers["x-goog-api-key"])
                assertTrue(req.headers["content-type"].orEmpty().startsWith("application/json"))
            }
        } finally {
            server.close()
            thread.join(2_000)
        }
    }

    @Test
    fun erroHttpDespachaParseNoWorkerELancaErroIa() {
        val corpo = """{"error":{"message":"invalid key"}}"""
        val (server, thread, _) = iniciarServidorLoopback(401, corpo)
        try {
            WorkerObservado().use { worker ->
                val provedor =
                    ProvedorGemini(
                        conta = contaFalsa,
                        modeloDe = { "gemini-example" },
                        dispatcher = worker.dispatcher,
                        baseUrl = "http://127.0.0.1:${server.localPort}/v1beta/models",
                    )
                try {
                    runBlocking {
                        provedor.gerarJson(Papel.GERADOR, "prompt", schema, timeoutSegundos = 5)
                    }
                    fail("esperava ErroIa de autenticação")
                } catch (e: ErroIa) {
                    assertEquals(TipoErroIa.AUTENTICACAO, e.tipo)
                    assertTrue("esperava despachos no worker", worker.despachos.get() >= 3)
                }
            }
        } finally {
            server.close()
            thread.join(2_000)
        }
    }

    @Test
    fun timeoutLancaMensagemEspecificaDoGoogleAiStudio() {
        val (server, thread, _) = iniciarServidorLoopback(200, "{}", atrasoMs = 2_500)
        try {
            WorkerObservado().use { worker ->
                val provedor =
                    ProvedorGemini(
                        conta = contaFalsa,
                        modeloDe = { "gemini-example" },
                        dispatcher = worker.dispatcher,
                        baseUrl = "http://127.0.0.1:${server.localPort}/v1beta/models",
                    )
                try {
                    runBlocking {
                        provedor.gerarJson(Papel.GERADOR, "prompt", schema, timeoutSegundos = 1)
                    }
                    fail("esperava ErroIa de timeout")
                } catch (e: ErroIa) {
                    assertEquals("O Google AI Studio não respondeu em 1s. Tente de novo.", e.message)
                }
            }
        } finally {
            server.close()
            thread.join(3_000)
        }
    }

    @Test
    fun cancelamentoExternoPropagaCancellationException() {
        val conectou = CompletableDeferred<Unit>()
        val (server, thread, _) =
            iniciarServidorLoopback(
                status = 200,
                body = "{}",
                atrasoMs = 3_000,
                aoReceberConexao = { conectou.complete(Unit) },
            )
        try {
            WorkerObservado().use { worker ->
                val provedor =
                    ProvedorGemini(
                        conta = contaFalsa,
                        modeloDe = { "gemini-example" },
                        dispatcher = worker.dispatcher,
                        baseUrl = "http://127.0.0.1:${server.localPort}/v1beta/models",
                    )
                runBlocking {
                    val tarefa =
                        async {
                            provedor.gerarJson(Papel.GERADOR, "prompt", schema, timeoutSegundos = 10)
                        }
                    withTimeout(3_000) { conectou.await() }
                    delay(50)
                    tarefa.cancel()
                    try {
                        tarefa.await()
                        fail("esperava CancellationException")
                    } catch (_: CancellationException) {
                        // esperado
                    }
                }
            }
        } finally {
            server.close()
            thread.join(3_500)
        }
    }
}
