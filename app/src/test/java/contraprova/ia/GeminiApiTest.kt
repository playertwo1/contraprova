package contraprova.ia

import contraprova.dados.EsforcoRaciocinio
import kotlinx.serialization.json.*
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test

class GeminiApiTest {
    private val schema =
        """{"type":"object","additionalProperties":false,"properties":{"itens":{"type":"array","items":{"type":"object","properties":{"a":{"type":"string"}},"additionalProperties":false}},"additionalProperties":{"type":"string"}},"required":["itens"]}"""

    @Test fun sanitizarRemoveAdditionalPropertiesEmTodosOsNiveis() {
        val limpo =
            sanitizarSchemaGemini(Json.parseToJsonElement(schema).jsonObject)
        assertFalse(limpo.containsKey("additionalProperties"))
        val item =
            limpo["properties"]!!
                .jsonObject["itens"]!!
                .jsonObject["items"]!!
                .jsonObject
        assertFalse(item.containsKey("additionalProperties"))
        val campoA = item["properties"]!!.jsonObject["a"]!!.jsonObject
        assertEquals("string", campoA["type"]!!.jsonPrimitive.content)
        // Propriedade chamada "additionalProperties" é nome de campo, não palavra-chave: continua.
        assertTrue(limpo["properties"]!!.jsonObject.containsKey("additionalProperties"))
        assertEquals(
            listOf("itens"),
            limpo["required"]!!.jsonArray.map { it.jsonPrimitive.content },
        )
    }

    @Test fun montarPedidoSemEsforcoTemEstruturaEJsonSanitizado() {
        val corpo = Json.parseToJsonElement(montarPedidoGemini("prompt fictício", schema)).jsonObject
        val parte =
            corpo["contents"]!!
                .jsonArray[0]
                .jsonObject["parts"]!!
                .jsonArray[0]
                .jsonObject
        assertEquals("prompt fictício", parte["text"]!!.jsonPrimitive.content)
        assertEquals(
            "user",
            corpo["contents"]!!
                .jsonArray[0]
                .jsonObject["role"]!!
                .jsonPrimitive.content,
        )
        val config = corpo["generationConfig"]!!.jsonObject
        assertEquals("application/json", config["responseMimeType"]!!.jsonPrimitive.content)
        val responseSchema = config["responseSchema"]!!.jsonObject
        assertFalse(responseSchema.containsKey("additionalProperties"))
        assertFalse(
            responseSchema["properties"]!!
                .jsonObject["itens"]!!
                .jsonObject["items"]!!
                .jsonObject
                .containsKey("additionalProperties"),
        )
        assertFalse(config.containsKey("thinkingConfig"))
    }

    @Test fun montarPedidoComEsforcoMapeiaNivelParaThinkingLevel() {
        val esperados =
            listOf(
                EsforcoRaciocinio.BAIXO to "low",
                EsforcoRaciocinio.MEDIO to "medium",
                EsforcoRaciocinio.ALTO to "high",
                EsforcoRaciocinio.MUITO_ALTO to "high",
            )
        for ((esforco, nivel) in esperados) {
            val corpo =
                Json.parseToJsonElement(montarPedidoGemini("p", schema, esforco)).jsonObject
            assertEquals(
                nivel,
                corpo["generationConfig"]!!
                    .jsonObject["thinkingConfig"]!!
                    .jsonObject["thinkingLevel"]!!
                    .jsonPrimitive.content,
            )
        }
    }

    @Test fun schemaInvalidoLancaErroIa() {
        for (ruim in listOf("{", "[]", "não é json")) {
            try {
                montarPedidoGemini("p", ruim)
                fail("esperava ErroIa para schema $ruim")
            } catch (e: ErroIa) {
                assertEquals("schema JSON inválido", e.message)
            }
        }
    }

    @Test fun lerRespostaJuntaPartesDeTexto() {
        val corpo =
            """{"candidates":[{"content":{"parts":[{"text":"{\"a\":"},{"text":"1}"}],"role":"model"},"finishReason":"STOP"}]}"""
        assertEquals("{\"a\":1}", lerRespostaGemini(corpo))
    }

    @Test fun lerRespostaIgnoraPartesDePensamento() {
        val corpo =
            """{"candidates":[{"content":{"parts":[{"text":"raciocínio interno","thought":true},{"text":"{\"ok\":true}"}],"role":"model"},"finishReason":"STOP"}]}"""
        assertEquals("{\"ok\":true}", lerRespostaGemini(corpo))
    }

    @Test fun lerRespostaComBloqueioDoPedidoLancaErroClaro() {
        try {
            lerRespostaGemini("""{"promptFeedback":{"blockReason":"SAFETY"}}""")
            fail("esperava bloqueio")
        } catch (e: ErroIa) {
            assertTrue(e.message!!.contains("bloqueou"))
        }
    }

    @Test fun lerRespostaComFinishReasonDeSegurancaLancaMesmoComTexto() {
        val corpo =
            """{"candidates":[{"content":{"parts":[{"text":"{\"parcial\":"}],"role":"model"},"finishReason":"SAFETY"}]}"""
        try {
            lerRespostaGemini(corpo)
            fail("esperava bloqueio")
        } catch (e: ErroIa) {
            assertTrue(e.message!!.contains("política de segurança"))
        }
    }

    @Test fun lerRespostaVaziaLancaErro() {
        val semPartes = """{"candidates":[{"content":{"parts":[],"role":"model"},"finishReason":"STOP"}]}"""
        val soPensamento =
            """{"candidates":[{"content":{"parts":[{"text":"x","thought":true}],"role":"model"},"finishReason":"STOP"}]}"""
        for (corpo in listOf(semPartes, soPensamento, "{}")) {
            try {
                lerRespostaGemini(corpo)
                fail("esperava resposta vazia para $corpo")
            } catch (e: ErroIa) {
                assertEquals("Google AI Studio devolveu resposta vazia", e.message)
            }
        }
    }

    @Test fun http401E403SaoAutenticacaoSemExporCorpoNemChave() {
        val corpoSensivel = """{"error":{"message":"AIza-segredo-ficticio"}}"""
        for (status in listOf(401, 403)) {
            val erro = erroHttpGemini(status, corpoSensivel)
            assertEquals(TipoErroIa.AUTENTICACAO, erro.tipo)
            assertFalse(erro.message!!.contains("AIza"))
            assertFalse(erro.message!!.contains("segredo"))
        }
    }

    @Test fun http400ComChaveInvalidaViraAutenticacao() {
        val erro = erroHttpGemini(400, """{"error":{"status":"API_KEY_INVALID"}}""")
        assertEquals(TipoErroIa.AUTENTICACAO, erro.tipo)
        assertEquals(TipoErroIa.OUTRO, erroHttpGemini(400, """{"error":{"status":"INVALID_ARGUMENT"}}""").tipo)
    }

    @Test fun http429ETemporarioSemCotaReal() {
        val erro = erroHttpGemini(429, "{}")
        assertTrue(erro.message!!.contains("por um instante"))
        assertEquals(TipoErroIa.OUTRO, erro.tipo)
    }

    @Test fun http500TemMensagemGenericaComStatus() {
        val erro = erroHttpGemini(500, "{\"error\":{\"message\":\"interno\"}}")
        assertEquals("Erro HTTP 500 do Google AI Studio.", erro.message)
        assertEquals(TipoErroIa.OUTRO, erro.tipo)
    }
}
