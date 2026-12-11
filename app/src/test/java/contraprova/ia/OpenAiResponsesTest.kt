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

    @Test fun corpoDoPlanoUsaInputDeTextoEOMinimoSuportado() {
        val body = Json.parseToJsonElement(montarPedidoOpenAiResponses("gpt-example", "prompt fictício", schema, modoPlano = true)).jsonObject
        assertEquals(false, body["store"]!!.jsonPrimitive.boolean)
        assertEquals(true, body["stream"]!!.jsonPrimitive.boolean)
        assertEquals("prompt fictício", body["input"]!!.jsonArray[0].jsonObject["content"]!!.jsonPrimitive.content)
        assertFalse(body.containsKey("temperature")); assertFalse(body.containsKey("top_p")); assertFalse(body.containsKey("previous_response_id"))
    }

    @Test fun leSseAteResponseCompleted() {
        val delta = buildJsonObject { put("type", "response.output_text.delta"); put("delta", "{\"answer\":\"ok\"}") }
        val completed = buildJsonObject { put("type", "response.completed") }
        val stream = "data: $delta\n\ndata: $completed\n\n"
        assertEquals("{\"answer\":\"ok\"}", lerStreamOpenAiResponses(stream))
    }

    @Test fun pkceS256UsaBase64UrlSemPadding() {
        assertEquals("E9Melhoa2OwvFrEMTJguCHaoeK1t8URWbuGJSstw-cM", pkceS256("dBjftJeZ4CVP-mB92K27uhbUJU1p1r_wW1gFWFOEjXk"))
    }

    @Test fun urlAutorizacaoIncluiRegistroDinâmicoPKCEEscoposELoopback() {
        val url = urlAutorizacaoChatGpt("dynamic_agent_client", "urn:uuid:host", "http://127.0.0.1:1455/auth/callback", "state", "nonce", "verifier", true)
        assertTrue(url.startsWith("https://auth.openai.com/api/accounts/authorize?"))
        assertTrue(url.contains("client_id=dynamic_agent_client"))
        assertTrue(url.contains("redirect_uri=http%3A%2F%2F127.0.0.1%3A1455%2Fauth%2Fcallback"))
        assertTrue(url.contains("code_challenge_method=S256"))
        assertTrue(url.contains("chatgpt.tokens.use.direct"))
        assertTrue(url.contains("agent_name_hint=Contraprova"))
    }

    @Test fun callbackRejeitaStateErrado() {
        try { parseCallbackChatGpt("http://127.0.0.1/auth/callback?code=x&state=errado", "certo"); fail("esperava rejeição de state") }
        catch (e: ErroIa) { assertEquals("Resposta de login inválida", e.message) }
    }

    @Test fun callbackAceitaCodigoEClientIdEmitido() {
        val result = parseCallbackChatGpt("http://127.0.0.1/auth/callback?code=abc&state=ok&client_id=oaiapp_1", "ok")
        assertEquals("abc", result.code); assertEquals("oaiapp_1", result.clientId)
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
