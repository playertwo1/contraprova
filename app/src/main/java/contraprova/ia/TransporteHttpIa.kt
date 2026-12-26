package contraprova.ia

import io.ktor.client.HttpClient
import io.ktor.client.engine.cio.CIO
import io.ktor.client.request.header
import io.ktor.client.request.post
import io.ktor.client.request.setBody
import io.ktor.client.statement.bodyAsText
import io.ktor.http.ContentType
import io.ktor.http.contentType
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import java.net.ConnectException
import java.net.NoRouteToHostException
import java.net.UnknownHostException
import java.nio.channels.UnresolvedAddressException

internal data class RespostaHttpIa(
    val status: Int,
    val corpo: String,
)

// O CIO corta cada requisição em 15 s por padrão; o limite real é o withTimeout abaixo.
internal fun criarClienteHttpIa(): HttpClient = HttpClient(CIO) { engine { requestTimeout = 0 } }

internal suspend fun executarPostJsonIa(
    client: HttpClient,
    url: String,
    corpoJson: String,
    timeoutSegundos: Long,
    dispatcher: CoroutineDispatcher,
    headers: Map<String, String>,
    mensagemTimeout: String,
    classificarErro: (Throwable) -> ErroIa,
): RespostaHttpIa =
    try {
        withTimeout(timeoutSegundos.coerceAtLeast(1) * 1000) {
            val response =
                client.post(url) {
                    headers.forEach { (nome, valor) -> header(nome, valor) }
                    contentType(ContentType.Application.Json)
                    setBody(corpoJson)
                }
            val corpo = withContext(dispatcher) { response.bodyAsText() }
            RespostaHttpIa(response.status.value, corpo)
        }
    } catch (_: TimeoutCancellationException) {
        throw ErroIa(mensagemTimeout)
    } catch (cancelamento: CancellationException) {
        throw cancelamento
    } catch (e: Exception) {
        throw classificarErro(e)
    }

/** Só falha de alcance (DNS, conexão recusada, sem rota) é "sem internet"; o resto mostra a causa. */
internal fun classificarErroChamadaIa(
    e: Throwable,
    host: String,
    nomeProvedorComArtigo: String,
): ErroIa =
    when (e) {
        is UnknownHostException,
        is ConnectException,
        is NoRouteToHostException,
        is UnresolvedAddressException,
        -> erroRedeIa("Não foi possível alcançar $host (${e.javaClass.simpleName}).")
        else -> ErroIa("Falha ao chamar $nomeProvedorComArtigo (${e.javaClass.simpleName}).")
    }
