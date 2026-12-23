package contraprova.ia

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test
import java.net.InetAddress
import java.net.ServerSocket
import java.net.Socket
import java.net.SocketTimeoutException

class ContaChatGptLoopbackTest {
    private fun pedir(
        porta: Int,
        requisicao: String?,
    ) = Socket(InetAddress.getByName("127.0.0.1"), porta).also { s ->
        if (requisicao == null) {
            s.shutdownOutput()
        } else {
            s.getOutputStream().write("$requisicao\r\n\r\n".toByteArray(Charsets.US_ASCII))
            s.getOutputStream().flush()
        }
    }

    @Test
    fun cancelarEsperaFechaOSocket() =
        runBlocking {
            val servidor = ServerSocket(0, 1, InetAddress.getByName("127.0.0.1"))
            val redirect = "http://127.0.0.1:${servidor.localPort}/auth/callback"
            val espera = launch(Dispatchers.IO) { lerCallbackLoopback(servidor, redirect, "estado-x") }
            delay(200)
            withTimeout(2_000) { espera.cancelAndJoin() }
            assertTrue(servidor.isClosed)
        }

    @Test
    fun ignoraPreConexaoEOutrasRequisicoesAteOCallback() =
        runBlocking {
            ServerSocket(0, 10, InetAddress.getByName("127.0.0.1")).use { servidor ->
                val redirect = "http://127.0.0.1:${servidor.localPort}/auth/callback"
                val callback =
                    async(Dispatchers.IO) { lerCallbackLoopback(servidor, redirect, "x", 20_000L) }
                val clientes =
                    listOf(
                        null,
                        "GET /favicon.ico HTTP/1.1",
                        "POST /auth/callback HTTP/1.1",
                        "lixo",
                        "GET /auth/callback?code=abc&state=x&client_id=cli-1 HTTP/1.1",
                    ).map { pedir(servidor.localPort, it) }
                try {
                    assertEquals(
                        CallbackOAuth("abc", "x", "cli-1"),
                        withTimeout(5_000) {
                            callback.await()
                        },
                    )
                } finally {
                    clientes.forEach { runCatching { it.close() } }
                }
            }
        }

    @Test
    fun respeitaPrazoTotalUnicoEntreRequisicoesIgnoradas() =
        runBlocking {
            ServerSocket(0, 10, InetAddress.getByName("127.0.0.1")).use { servidor ->
                val redirect = "http://127.0.0.1:${servidor.localPort}/auth/callback"
                val tarefa =
                    async(Dispatchers.IO) {
                        try {
                            lerCallbackLoopback(servidor, redirect, "x", esperaMs = 300L)
                            fail("Esperava SocketTimeoutException ao estourar o prazo total")
                        } catch (_: SocketTimeoutException) {
                            // Esperado
                        }
                    }
                val clientes = mutableListOf<Socket>()
                try {
                    delay(100)
                    clientes += pedir(servidor.localPort, "GET /favicon.ico HTTP/1.1")
                    delay(100)
                    clientes += pedir(servidor.localPort, "GET /favicon.ico HTTP/1.1")
                    withTimeout(1_500) { tarefa.await() }
                } finally {
                    clientes.forEach { runCatching { it.close() } }
                }
            }
        }
}
