package contraprova.ia

import contraprova.dados.EsforcoRaciocinio
import io.ktor.http.HttpHeaders
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

class ProvedorOpenAi(
    private val conta: Conta,
    private val aoFalharCota: () -> Unit = {},
    private val modeloDe: suspend (Papel) -> String,
    private val aoConcluirComSucesso: () -> Unit = {},
    private val dispatcher: CoroutineDispatcher = Dispatchers.Default,
    private val endpoint: String = "https://api.openai.com/v1/responses",
    private val esforcoDe: suspend (Papel) -> EsforcoRaciocinio? = { null },
) : ProvedorIa {
    private val client = criarClienteHttpIa()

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
            executarPostJsonIa(
                client = client,
                url = endpoint,
                corpoJson = pedido,
                timeoutSegundos = timeoutSegundos,
                dispatcher = dispatcher,
                headers =
                    mapOf(
                        HttpHeaders.Authorization to "Bearer ${credencial.token}",
                        HttpHeaders.Accept to "text/event-stream",
                    ),
                mensagemTimeout = "A OpenAI não respondeu em ${timeoutSegundos}s. Tente de novo.",
                classificarErro = ::erroChamadaOpenAi,
            )
        if (resposta.status !in 200..299) {
            val erro = withContext(dispatcher) { erroHttpOpenAiResponses(resposta.status, resposta.corpo) }
            if (erro.tipo == TipoErroIa.COTA) aoFalharCota()
            throw erro
        }
        var falhouCota = false
        val saida =
            try {
                withContext(dispatcher) {
                    lerStreamOpenAiResponses(resposta.corpo) {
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
    classificarErroChamadaIa(
        e = e,
        host = "api.openai.com",
        nomeProvedorComArtigo = "a OpenAI",
    )
