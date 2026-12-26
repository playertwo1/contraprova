package contraprova.ia

import contraprova.dados.EsforcoRaciocinio
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

class ProvedorGemini(
    private val conta: ContaGemini,
    private val modeloDe: suspend (Papel) -> String,
    private val esforcoDe: suspend (Papel) -> EsforcoRaciocinio? = { null },
    private val dispatcher: CoroutineDispatcher = Dispatchers.Default,
    private val baseUrl: String = "https://generativelanguage.googleapis.com/v1beta/models",
) : ProvedorIa {
    private val client = criarClienteHttpIa()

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
            executarPostJsonIa(
                client = client,
                url = "$baseUrl/$modelo:generateContent",
                corpoJson = pedido,
                timeoutSegundos = timeoutSegundos,
                dispatcher = dispatcher,
                // A chave vai só no header, nunca na URL nem na query string.
                headers = mapOf("x-goog-api-key" to chave),
                mensagemTimeout = "O Google AI Studio não respondeu em ${timeoutSegundos}s. Tente de novo.",
                classificarErro = ::erroChamadaGemini,
            )
        if (resposta.status !in 200..299) {
            throw withContext(dispatcher) { erroHttpGemini(resposta.status, resposta.corpo) }
        }
        return withContext(dispatcher) { lerRespostaGemini(resposta.corpo) }
    }
}

/** Só falha de alcance (DNS, conexão recusada, sem rota) é "sem internet"; o resto mostra a causa. */
internal fun erroChamadaGemini(e: Throwable): ErroIa =
    classificarErroChamadaIa(
        e = e,
        host = "generativelanguage.googleapis.com",
        nomeProvedorComArtigo = "o Google AI Studio",
    )
