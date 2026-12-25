package contraprova.ia

import contraprova.dados.EsforcoRaciocinio
import kotlinx.serialization.json.*

private val jsonGemini = Json

private val motivosBloqueio =
    setOf("SAFETY", "RECITATION", "BLOCKLIST", "PROHIBITED_CONTENT", "SPII", "IMAGE_SAFETY")

private const val MENSAGEM_BLOQUEIO =
    "O Google AI Studio bloqueou o conteúdo por política de segurança ou termos de uso."

private const val MENSAGEM_VAZIA = "Google AI Studio devolveu resposta vazia"

/**
 * A API REST `v1beta` do Gemini rejeita `additionalProperties` em `responseSchema`.
 * Remove a palavra-chave em todos os níveis, sem mexer em nomes de propriedades do bloco `properties`.
 */
fun sanitizarSchemaGemini(schema: JsonObject): JsonObject =
    JsonObject(
        schema.entries
            .filter { it.key != "additionalProperties" }
            .associate { (chave, valor) ->
                chave to
                    if (chave == "properties" && valor is JsonObject) {
                        JsonObject(valor.mapValues { sanitizarElementoGemini(it.value) })
                    } else {
                        sanitizarElementoGemini(valor)
                    }
            },
    )

private fun sanitizarElementoGemini(elemento: JsonElement): JsonElement =
    when (elemento) {
        is JsonObject -> sanitizarSchemaGemini(elemento)
        is JsonArray -> JsonArray(elemento.map(::sanitizarElementoGemini))
        else -> elemento
    }

private fun thinkingLevelGemini(esforco: EsforcoRaciocinio): String =
    when (esforco) {
        EsforcoRaciocinio.BAIXO -> "low"
        EsforcoRaciocinio.MEDIO -> "medium"
        EsforcoRaciocinio.ALTO, EsforcoRaciocinio.MUITO_ALTO -> "high"
    }

fun montarPedidoGemini(
    prompt: String,
    schema: String,
    esforco: EsforcoRaciocinio? = null,
): String {
    val schemaJson =
        runCatching { jsonGemini.parseToJsonElement(schema).jsonObject }
            .getOrElse { throw ErroIa("schema JSON inválido") }
    return buildJsonObject {
        put(
            "contents",
            buildJsonArray {
                add(
                    buildJsonObject {
                        put("role", "user")
                        put(
                            "parts",
                            buildJsonArray {
                                add(buildJsonObject { put("text", prompt) })
                            },
                        )
                    },
                )
            },
        )
        put(
            "generationConfig",
            buildJsonObject {
                put("responseMimeType", "application/json")
                put("responseSchema", sanitizarSchemaGemini(schemaJson))
                if (esforco != null) {
                    put(
                        "thinkingConfig",
                        buildJsonObject { put("thinkingLevel", thinkingLevelGemini(esforco)) },
                    )
                }
            },
        )
    }.toString()
}

/**
 * Extrai o texto da primeira resposta, ignorando partes de raciocínio (`thought: true`).
 * Bloqueio de segurança/termos e resposta vazia viram [ErroIa] em português.
 */
fun lerRespostaGemini(corpo: String): String {
    val raiz =
        runCatching { jsonGemini.parseToJsonElement(corpo).jsonObject }
            .getOrElse { throw ErroIa("Google AI Studio devolveu resposta inválida") }
    val bloqueioPedido = raiz["promptFeedback"]?.jsonObject?.get("blockReason")
    if (bloqueioPedido != null && bloqueioPedido !is JsonNull) throw ErroIa(MENSAGEM_BLOQUEIO)
    val candidato = raiz["candidates"]?.jsonArray?.firstOrNull()?.jsonObject
    val motivoFim = candidato?.get("finishReason")?.jsonPrimitive?.contentOrNull
    if (motivoFim != null && motivoFim in motivosBloqueio) throw ErroIa(MENSAGEM_BLOQUEIO)
    val texto =
        candidato
            ?.get("content")
            ?.jsonObject
            ?.get("parts")
            ?.jsonArray
            ?.filter { parte -> parte.jsonObject["thought"]?.jsonPrimitive?.booleanOrNull != true }
            ?.mapNotNull { parte -> parte.jsonObject["text"]?.jsonPrimitive?.contentOrNull }
            ?.joinToString("")
            .orEmpty()
    if (texto.isBlank()) throw ErroIa(MENSAGEM_VAZIA)
    return texto
}

/** Mensagens não ecoam o corpo nem a chave; erros de credencial pedem para entrar de novo. */
fun erroHttpGemini(
    status: Int,
    body: String,
): ErroIa =
    when {
        status == 401 || status == 403 ->
            ErroIa(
                "Chave do Google AI Studio inválida ou sem permissão; entre novamente",
                TipoErroIa.AUTENTICACAO,
            )
        // O Google responde 400 com API_KEY_INVALID para chave malformada ou revogada.
        status == 400 && body.contains("API_KEY_INVALID") ->
            ErroIa(
                "Chave do Google AI Studio inválida ou sem permissão; entre novamente",
                TipoErroIa.AUTENTICACAO,
            )
        status == 429 ->
            ErroIa(
                "O Google AI Studio limitou as requisições por um instante. Aguarde alguns segundos e tente de novo.",
                TipoErroIa.OUTRO,
            )
        else -> ErroIa("Erro HTTP $status do Google AI Studio.", TipoErroIa.OUTRO)
    }
