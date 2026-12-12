package contraprova.ia

import io.ktor.client.HttpClient
import io.ktor.client.engine.cio.CIO
import io.ktor.client.request.*
import io.ktor.client.statement.bodyAsText
import io.ktor.http.*
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.withTimeout

class ProvedorOpenAi(
    private val conta: Conta,
    private val aoFalharCota: () -> Unit = {},
    private val modeloDe: suspend (Papel) -> String,
    private val aoConcluirComSucesso: () -> Unit = {},
) : ProvedorIa {
    private val client = HttpClient(CIO)
    override suspend fun gerarJson(papel: Papel, prompt: String, schema: String, timeoutSegundos: Long): String {
        val credencial = conta.credencialParaUso()
        // Montagem pode lançar ErroIa (por exemplo, schema inválido), que não é falha de rede.
        val pedido = montarPedidoOpenAiResponses(modeloDe(papel), prompt, schema, modoPlano = credencial.chatGpt)
        val resposta = try {
            withTimeout(timeoutSegundos.coerceAtLeast(1) * 1000) {
                val response = client.post("https://api.openai.com/v1/responses") {
                    header(HttpHeaders.Authorization, "Bearer ${credencial.token}")
                    header(HttpHeaders.Accept, "text/event-stream")
                    contentType(ContentType.Application.Json)
                    setBody(pedido)
                }
                response.status.value to response.bodyAsText()
            }
        } catch (_: TimeoutCancellationException) { throw erroRedeIa("Tempo limite excedido ao chamar OpenAI") }
        catch (cancelamento: CancellationException) { throw cancelamento }
        catch (_: Exception) { throw erroRedeIa("Falha de rede ao chamar OpenAI") }
        if (resposta.first !in 200..299) {
            val erro = erroHttpOpenAiResponses(resposta.first, resposta.second)
            if (erro.tipo == TipoErroIa.COTA) aoFalharCota()
            throw erro
        }
        val saida = lerStreamOpenAiResponses(resposta.second, aoFalharCota)
        aoConcluirComSucesso()
        return saida
    }
}
