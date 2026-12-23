package contraprova.ia

import kotlinx.serialization.json.*

private val json = Json

fun montarPedidoOpenAiResponses(
    modelo: String,
    prompt: String,
    schema: String,
    modoPlano: Boolean = false,
): String {
    val schemaJson =
        runCatching { json.parseToJsonElement(schema).jsonObject }
            .getOrElse { throw ErroIa("schema JSON inválido") }
    return buildJsonObject {
        put("model", modelo)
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
    var concluida = false
    var erro: String? = null
    var tipoErro = TipoErroIa.OUTRO
    for (bloco in sse.replace("\r\n", "\n").split("\n\n")) {
        val dados =
            bloco
                .lineSequence()
                .filter {
                    it.startsWith("data:")
                }.map { it.removePrefix("data:").trimStart() }
                .joinToString("\n")
        if (dados.isBlank() || dados == "[DONE]") continue
        val obj = runCatching { json.parseToJsonElement(dados).jsonObject }.getOrNull() ?: continue
        when (obj["type"]?.jsonPrimitive?.contentOrNull) {
            "response.output_text.delta" ->
                texto.append(
                    obj["delta"]?.jsonPrimitive?.contentOrNull.orEmpty(),
                )
            "response.completed" -> concluida = true
            "response.failed", "response.incomplete", "error" -> {
                val e =
                    obj["response"]?.jsonObject?.get("error")?.jsonObject
                        ?: obj["error"]?.jsonObject
                val codigo = e?.get("code")?.jsonPrimitive?.contentOrNull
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
