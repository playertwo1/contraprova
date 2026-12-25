package contraprova.ia

import contraprova.dados.EsforcoRaciocinio
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.*

private val json = Json
private val jsonStream = Json { ignoreUnknownKeys = true }

@Serializable
private data class ErroEventoOpenAi(
    val code: String? = null,
)

@Serializable
private data class RespostaEventoOpenAi(
    val error: ErroEventoOpenAi? = null,
)

@Serializable
private data class EventoSseOpenAi(
    val type: String? = null,
    val delta: String? = null,
    val response: RespostaEventoOpenAi? = null,
    val error: ErroEventoOpenAi? = null,
)

fun montarPedidoOpenAiResponses(
    modelo: String,
    prompt: String,
    schema: String,
    modoPlano: Boolean = false,
    esforco: EsforcoRaciocinio? = null,
): String {
    val schemaJson =
        runCatching { json.parseToJsonElement(schema).jsonObject }
            .getOrElse { throw ErroIa("schema JSON inválido") }
    return buildJsonObject {
        put("model", modelo)
        if (esforco != null) {
            put("reasoning", buildJsonObject { put("effort", esforco.apiValor) })
        }
        put(
            "input",
            buildJsonArray {
                add(
                    buildJsonObject {
                        put("role", "user")
                        if (modoPlano) {
                            put("content", prompt)
                        } else {
                            put(
                                "content",
                                buildJsonArray {
                                    add(
                                        buildJsonObject {
                                            put("type", "input_text")
                                            put("text", prompt)
                                        },
                                    )
                                },
                            )
                        }
                    },
                )
            },
        )
        put("store", false)
        put("stream", true)
        put(
            "text",
            buildJsonObject {
                put(
                    "format",
                    buildJsonObject {
                        put("type", "json_schema")
                        put("name", "contraprova_response")
                        put("strict", true)
                        put("schema", schemaJson)
                    },
                )
            },
        )
    }.toString()
}

private val codigosAutenticacao =
    setOf("invalid_api_key", "invalid_token", "unauthorized", "authentication_error")

private const val MENSAGEM_SALDO = "Saldo insuficiente ou limite de cobrança atingido. Confira o faturamento da conta OpenAI."
private const val MENSAGEM_TEMPORARIO = "A OpenAI limitou as requisições por um instante. Aguarde alguns segundos e tente de novo."
private const val MENSAGEM_COTA = "limite de uso da OpenAI atingido; aguarde ou confira sua conta"

/**
 * Separa as três falhas que a OpenAI devolve como "limite":
 * saldo (não é cota, não há espera que resolva), limite temporário de taxa (passa sozinho)
 * e cota real de uso. Só a cota real vira [TipoErroIa.COTA], que dispara o aviso de 6 horas.
 */
private fun classificarCodigoOpenAi(codigo: String?): ErroIa? =
    when (codigo) {
        "insufficient_quota" -> ErroIa(MENSAGEM_SALDO, TipoErroIa.OUTRO)
        "rate_limit_exceeded" -> ErroIa(MENSAGEM_TEMPORARIO, TipoErroIa.OUTRO)
        "subscription_sharing_usage_limit_exceeded" -> ErroIa(MENSAGEM_COTA, TipoErroIa.COTA)
        else -> null
    }

fun lerStreamOpenAiResponses(
    sse: String,
    aoFalharCota: () -> Unit = {},
): String {
    val texto = StringBuilder()
    val blocoDados = StringBuilder()
    var concluida = false
    var erro: String? = null
    var tipoErro = TipoErroIa.OUTRO

    fun processarBloco() {
        if (blocoDados.isEmpty()) return
        val dados = blocoDados.toString()
        blocoDados.setLength(0)
        if (dados.isBlank() || dados == "[DONE]") return
        val evento =
            runCatching { jsonStream.decodeFromString<EventoSseOpenAi>(dados) }.getOrNull()
                ?: return
        when (evento.type) {
            "response.output_text.delta" -> texto.append(evento.delta.orEmpty())
            "response.completed" -> concluida = true
            "response.failed", "response.incomplete", "error" -> {
                val codigo = evento.response?.error?.code ?: evento.error?.code
                val porCodigo = classificarCodigoOpenAi(codigo)
                if (porCodigo != null) {
                    if (porCodigo.tipo == TipoErroIa.COTA) aoFalharCota()
                    erro = porCodigo.message.orEmpty()
                    tipoErro = porCodigo.tipo
                } else if (codigo in codigosAutenticacao) {
                    erro = "Sessão OpenAI inválida; entre novamente"
                    tipoErro = TipoErroIa.AUTENTICACAO
                } else {
                    erro = "OpenAI não concluiu a resposta."
                }
            }
        }
    }

    var inicio = 0
    val tamanho = sse.length
    while (inicio <= tamanho) {
        val fimLinha = sse.indexOf('\n', inicio).let { if (it == -1) tamanho else it }
        val fimSemCr = if (fimLinha > inicio && sse[fimLinha - 1] == '\r') fimLinha - 1 else fimLinha
        if (fimSemCr == inicio) {
            processarBloco()
        } else if (fimSemCr - inicio >= 5 && sse.regionMatches(inicio, "data:", 0, 5)) {
            var pos = inicio + 5
            while (pos < fimSemCr && sse[pos].isWhitespace()) pos++
            if (blocoDados.isNotEmpty()) blocoDados.append('\n')
            blocoDados.append(sse, pos, fimSemCr)
        }
        if (fimLinha == tamanho) break
        inicio = fimLinha + 1
    }
    processarBloco()

    if (erro != null) throw ErroIa(erro, tipoErro)
    if (!concluida) throw ErroIa("Resposta interrompida antes de response.completed")
    if (texto.isBlank()) throw ErroIa("OpenAI devolveu resposta vazia")
    return texto.toString()
}

fun erroHttpOpenAiResponses(
    status: Int,
    body: String,
): ErroIa {
    val codigo =
        runCatching {
            json
                .parseToJsonElement(
                    body,
                ).jsonObject["error"]
                ?.jsonObject
                ?.get("code")
                ?.jsonPrimitive
                ?.contentOrNull
        }.getOrNull()
    classificarCodigoOpenAi(codigo)?.let { return it }
    return when (status) {
        401 ->
            ErroIa(
                "credencial OpenAI inválida ou expirada; entre novamente",
                TipoErroIa.AUTENTICACAO,
            )
        403 -> ErroIa("Acesso OpenAI não autorizado", TipoErroIa.AUTENTICACAO)
        // 429 sem código de cota real: tratado como temporário, para não bloquear por 6 horas sem prova.
        429 -> ErroIa(MENSAGEM_TEMPORARIO, TipoErroIa.OUTRO)
        else -> ErroIa("erro HTTP $status da OpenAI", TipoErroIa.OUTRO)
    }
}
