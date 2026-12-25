package contraprova.ia

import contraprova.dados.EsforcoRaciocinio
import io.ktor.client.HttpClient
import io.ktor.client.engine.cio.CIO
import io.ktor.client.request.*
import io.ktor.client.statement.bodyAsText
import io.ktor.http.*
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout

class ProvedorGemini(
    private val conta: ContaGemini,
    private val modeloDe: suspend (Papel) -> String,
    private val esforcoDe: suspend (Papel) -> EsforcoRaciocinio? = { null },
    private val dispatcher: CoroutineDispatcher = Dispatchers.Default,
    private val baseUrl: String = "https://generativelanguage.googleapis.com/v1beta/models",
) : ProvedorIa {
    // Mesmo critério do ProvedorOpenAi: o limite real é o withTimeout abaixo.
    private val client = HttpClient(CIO) { engine { requestTimeout = 0 } }

    override suspend fun gerarJson(
        papel: Papel,
        prompt: String,
        schema: String,
        timeoutSegundos: Long,
    ): String {
        val chave = conta.chaveParaUso()
        val modelo = modeloDe(papel)
        val esforco = esforcoDe(papel)
        // Montagem pode lançar ErroIa (por exemplo, schema inválido), que não é falha de rede.
        val pedido = withContext(dispatcher) { montarPedidoGemini(prompt, schema, esforco) }
        val resposta =
            try {
                withTimeout(timeoutSegundos.coerceAtLeast(1) * 1000) {
                    val response =
                        client.post("$baseUrl/$modelo:generateContent") {
                            // A chave vai só no header, nunca na URL nem na query string.
                            header("x-goog-api-key", chave)
                            contentType(ContentType.Application.Json)
                            setBody(pedido)
                        }
                    val corpo = withContext(dispatcher) { response.bodyAsText() }
                    response.status.value to corpo
                }
            } catch (
                _: TimeoutCancellationException,
            ) {
                throw ErroIa("O Google AI Studio não respondeu em ${timeoutSegundos}s. Tente de novo.")
            } catch (
                cancelamento: CancellationException,
            ) {
                throw cancelamento
            } catch (e: Exception) {
                throw erroChamadaGemini(e)
            }
        if (resposta.first !in 200..299) {
            throw withContext(dispatcher) { erroHttpGemini(resposta.first, resposta.second) }
        }
        return withContext(dispatcher) { lerRespostaGemini(resposta.second) }
    }
}

/** Só falha de alcance (DNS, conexão recusada, sem rota) é "sem internet"; o resto mostra a causa. */
internal fun erroChamadaGemini(e: Throwable): ErroIa =
    when (e) {
        is java.net.UnknownHostException, is java.net.ConnectException, is java.net.NoRouteToHostException,
        is java.nio.channels.UnresolvedAddressException,
        ->
            erroRedeIa("Não foi possível alcançar generativelanguage.googleapis.com (${e.javaClass.simpleName}).")
        else -> ErroIa("Falha ao chamar o Google AI Studio (${e.javaClass.simpleName}).")
    }
