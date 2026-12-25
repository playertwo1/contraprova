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

class ProvedorOpenAi(
    private val conta: Conta,
    private val aoFalharCota: () -> Unit = {},
    private val modeloDe: suspend (Papel) -> String,
    private val aoConcluirComSucesso: () -> Unit = {},
    private val dispatcher: CoroutineDispatcher = Dispatchers.Default,
    private val endpoint: String = "https://api.openai.com/v1/responses",
    private val esforcoDe: suspend (Papel) -> EsforcoRaciocinio? = { null },
) : ProvedorIa {
    // O CIO corta cada requisição em 15 s por padrão; o limite real é o withTimeout abaixo.
    private val client = HttpClient(CIO) { engine { requestTimeout = 0 } }

    override suspend fun gerarJson(
        papel: Papel,
        prompt: String,
        schema: String,
        timeoutSegundos: Long,
    ): String {
        val credencial = conta.credencialParaUso()
        val modelo = modeloDe(papel)
        val esforco = esforcoDe(papel)
        // Montagem pode lançar ErroIa (por exemplo, schema inválido), que não é falha de rede.
        val pedido =
            withContext(dispatcher) {
                montarPedidoOpenAiResponses(
                    modelo,
                    prompt,
                    schema,
                    modoPlano = credencial.chatGpt,
                    esforco = esforco,
                )
            }
        val resposta =
            try {
                withTimeout(timeoutSegundos.coerceAtLeast(1) * 1000) {
                    val response =
                        client.post(endpoint) {
                            header(HttpHeaders.Authorization, "Bearer ${credencial.token}")
                            header(HttpHeaders.Accept, "text/event-stream")
                            contentType(ContentType.Application.Json)
                            setBody(pedido)
                        }
                    val corpo = withContext(dispatcher) { response.bodyAsText() }
                    response.status.value to corpo
                }
            } catch (
                _: TimeoutCancellationException,
            ) {
                throw ErroIa("A OpenAI não respondeu em ${timeoutSegundos}s. Tente de novo.")
            } catch (
                cancelamento: CancellationException,
            ) {
                throw cancelamento
            } catch (e: Exception) {
                throw erroChamadaOpenAi(e)
            }
        if (resposta.first !in 200..299) {
            val erro = withContext(dispatcher) { erroHttpOpenAiResponses(resposta.first, resposta.second) }
            if (erro.tipo == TipoErroIa.COTA) aoFalharCota()
            throw erro
        }
        var falhouCota = false
        val saida =
            try {
                withContext(dispatcher) {
                    lerStreamOpenAiResponses(resposta.second) {
                        falhouCota = true
                    }
                }
            } catch (e: ErroIa) {
                if (falhouCota) aoFalharCota()
                throw e
            }
        if (falhouCota) aoFalharCota()
        aoConcluirComSucesso()
        return saida
    }
}

/** Só falha de alcance (DNS, conexão recusada, sem rota) é "sem internet"; o resto mostra a causa. */
internal fun erroChamadaOpenAi(e: Throwable): ErroIa =
    when (e) {
        is java.net.UnknownHostException, is java.net.ConnectException, is java.net.NoRouteToHostException,
        is java.nio.channels.UnresolvedAddressException,
        ->
            erroRedeIa("Não foi possível alcançar api.openai.com (${e.javaClass.simpleName}).")
        else -> ErroIa("Falha ao chamar a OpenAI (${e.javaClass.simpleName}).")
    }
