package contraprova.ia

import kotlinx.serialization.json.*

private val json = Json

fun montarPedidoOpenAiResponses(modelo: String, prompt: String, schema: String, modoPlano: Boolean = false): String {
    val schemaJson = runCatching { json.parseToJsonElement(schema).jsonObject }
        .getOrElse { throw ErroIa("schema JSON inválido") }
    return buildJsonObject {
        put("model", modelo)
        put("input", buildJsonArray { add(buildJsonObject {
            put("role", "user")
            if (modoPlano) put("content", prompt)
            else put("content", buildJsonArray { add(buildJsonObject { put("type", "input_text"); put("text", prompt) }) })
        }) })
        put("store", false); put("stream", true)
        put("text", buildJsonObject { put("format", buildJsonObject {
            put("type", "json_schema"); put("name", "contraprova_response"); put("strict", true); put("schema", schemaJson)
        }) })
    }.toString()
}

private val codigosCota = setOf("subscription_sharing_usage_limit_exceeded", "insufficient_quota", "rate_limit_exceeded")
private val codigosAutenticacao = setOf("invalid_api_key", "invalid_token", "unauthorized", "authentication_error")

fun lerStreamOpenAiResponses(sse: String, aoFalharCota: () -> Unit = {}): String {
    val texto = StringBuilder(); var concluida = false; var erro: String? = null; var tipoErro = TipoErroIa.OUTRO
    for (bloco in sse.replace("\r\n", "\n").split("\n\n")) {
        val dados = bloco.lineSequence().filter { it.startsWith("data:") }.map { it.removePrefix("data:").trimStart() }.joinToString("\n")
        if (dados.isBlank() || dados == "[DONE]") continue
        val obj = runCatching { json.parseToJsonElement(dados).jsonObject }.getOrNull() ?: continue
        when (obj["type"]?.jsonPrimitive?.contentOrNull) {
            "response.output_text.delta" -> texto.append(obj["delta"]?.jsonPrimitive?.contentOrNull.orEmpty())
            "response.completed" -> concluida = true
            "response.failed", "response.incomplete", "error" -> {
                val e = obj["response"]?.jsonObject?.get("error")?.jsonObject ?: obj["error"]?.jsonObject
                val codigo = e?.get("code")?.jsonPrimitive?.contentOrNull
                if (codigo in codigosCota) {
                    aoFalharCota()
                    erro = "limite de uso da OpenAI atingido; aguarde ou confira sua conta"
                    tipoErro = TipoErroIa.COTA
                } else if (codigo in codigosAutenticacao) {
                    erro = "Sessão OpenAI inválida; entre novamente"
                    tipoErro = TipoErroIa.AUTENTICACAO
                } else erro = "OpenAI não concluiu a resposta."
            }
        }
    }
    if (erro != null) throw ErroIa(erro, tipoErro)
    if (!concluida) throw ErroIa("Resposta interrompida antes de response.completed")
    if (texto.isBlank()) throw ErroIa("OpenAI devolveu resposta vazia")
    return texto.toString()
}

fun erroHttpOpenAiResponses(status: Int, body: String): ErroIa = ErroIa(when (status) {
    401 -> "credencial OpenAI inválida ou expirada; entre novamente"
    429 -> "limite de uso da OpenAI atingido; aguarde ou confira sua conta"
    403 -> "Acesso OpenAI não autorizado"
    else -> "erro HTTP $status da OpenAI"
}, when(status) { 401, 403 -> TipoErroIa.AUTENTICACAO; 429 -> TipoErroIa.COTA; else -> TipoErroIa.OUTRO })
