package contraprova.ia

import kotlinx.serialization.json.*
import org.junit.Assert.*
import org.junit.Test

class OpenAiResponsesTest {
    private val schema = """{"type":"object","properties":{"answer":{"type":"string"},"nested":{"type":"object","properties":{"ok":{"type":"boolean"}},"required":["ok"],"additionalProperties":false}},"required":["answer","nested"],"additionalProperties":false}"""

    @Test fun corpoUsaResponsesSemArmazenarComSchemaEstrito() {
        val body = Json.parseToJsonElement(montarPedidoOpenAiResponses("gpt-example", "olá", schema)).jsonObject
        assertEquals(false, body["store"]!!.jsonPrimitive.boolean)
        assertEquals(true, body["stream"]!!.jsonPrimitive.boolean)
        assertEquals("gpt-example", body["model"]!!.jsonPrimitive.content)
        val format = body["text"]!!.jsonObject["format"]!!.jsonObject
        assertEquals("json_schema", format["type"]!!.jsonPrimitive.content)
        assertEquals(true, format["strict"]!!.jsonPrimitive.boolean)
        assertEquals("olá", body["input"]!!.jsonArray[0].jsonObject["content"]!!.jsonArray[0].jsonObject["text"]!!.jsonPrimitive.content)
        validarSchemaEstrito(format["schema"]!!)
    }

    @Test fun leSseAteResponseCompleted() {
        val delta = buildJsonObject { put("type", "response.output_text.delta"); put("delta", "{\"answer\":\"ok\"}") }
        val completed = buildJsonObject { put("type", "response.completed") }
        val stream = "data: $delta\n\ndata: $completed\n\n"
        assertEquals("{\"answer\":\"ok\"}", lerStreamOpenAiResponses(stream))
    }

    @Test fun streamCortadoFalha() {
        try { lerStreamOpenAiResponses("data: {\"type\":\"response.output_text.delta\",\"delta\":\"parcial\"}\n\n"); fail("esperava ErroIa") }
        catch (_: ErroIa) { }
    }

    @Test fun schemaInvalidoPermaneceErroIaAntesDaChamadaDeRede() {
        try {
            montarPedidoOpenAiResponses("gpt-example", "prompt fictício", "{")
            fail("esperava ErroIa para schema inválido")
        } catch (e: ErroIa) {
            assertEquals("schema JSON inválido", e.message)
        }
    }

    @Test fun http401E429TemMensagemLegivelSemCorpo() {
        val corpoSensivel = "api_key=segredo"
        val erro401 = erroHttpOpenAiResponses(401, corpoSensivel)
        val erro429 = erroHttpOpenAiResponses(429, corpoSensivel)
        assertTrue(erro401.message!!.contains("inválida ou expirada")); assertFalse(erro401.message!!.contains(corpoSensivel))
        assertTrue(erro429.message!!.contains("limite de uso")); assertFalse(erro429.message!!.contains(corpoSensivel))
    }

    private fun validarSchemaEstrito(element: JsonElement) {
        when (element) {
            is JsonObject -> {
                if (element["type"]?.jsonPrimitive?.contentOrNull == "object") {
                    val props = element["properties"]!!.jsonObject
                    assertEquals(false, element["additionalProperties"]!!.jsonPrimitive.boolean)
                    assertEquals(props.keys, element["required"]!!.jsonArray.map { it.jsonPrimitive.content }.toSet())
                }
                element.values.forEach(::validarSchemaEstrito)
            }
            is JsonArray -> element.forEach(::validarSchemaEstrito)
            else -> Unit
        }
    }
}
