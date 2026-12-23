package contraprova.conversa

import contraprova.caso.*
import contraprova.ia.Papel
import contraprova.ia.ProvedorIa
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** Comentários do replay: críticas só em fala do gerente, rubrica intacta e regras novas do prompt (v4). */
class AvaliadorConversaComentariosTest {
    private class Falso(
        private val saida: String,
    ) : ProvedorIa {
        var prompt = ""

        override suspend fun gerarJson(
            papel: Papel,
            prompt: String,
            schema: String,
            timeoutSegundos: Long,
        ): String {
            this.prompt = prompt
            return saida
        }
    }

    private val criterios = AvaliadorConversaIa(Falso("{}"), { 0 }).criterios

    private val mensagens =
        listOf(
            Mensagem("g1", Autor.GERENTE, "Qual o prazo que precisa?", 1),
            Mensagem("c1", Autor.CLIENTE, "Uns 40 dias.", 2),
            Mensagem("g2", Autor.GERENTE, "Vamos combinar o envio dos documentos.", 3),
            Mensagem("c2", Autor.CLIENTE, "Ok.", 4),
        )

    /** Descoberta pedida acima do teto (0 de 1 fato revelado = teto 8) para provar que o ajuste continua valendo. */
    private fun brutoComentarios(
        comentarios: String,
        resumoMensagens: String? = null,
    ): String {
        val notas =
            criterios.joinToString(",") {
                val nota = if (it.id == "descoberta") 15 else 1
                """{"criterioId":"${it.id}","nota":$nota,"justificativa":"Justificativa","mensagens":["g1"]}"""
            }
        val campoResumo = resumoMensagens?.let { ""","resumoMensagens":[$it]""" }.orEmpty()
        return """{"criterios":[$notas],"resumo":"Conversa fictícia"$campoResumo,"comentarios":[$comentarios]}"""
    }

    @Test fun listaMistaMantemCriticasDoGerenteENeutroDoCliente() =
        runBlocking {
            val bruto =
                brutoComentarios(
                    """
                    {"mensagemId":"g1","tipo":"PONTO_FORTE","texto":"Pergunta objetiva.","reescrita":""},
                    {"mensagemId":"c1","tipo":"PONTO_FRACO","texto":"Cliente falou do prazo.","reescrita":""},
                    {"mensagemId":"c2","tipo":"NEUTRO","texto":"Cliente concordou.","reescrita":""},
                    {"mensagemId":"g2","tipo":"PONTO_FRACO","texto":"Faltou data para o envio.","reescrita":"Combinamos o envio até sexta?"},
                    {"mensagemId":"c1","tipo":"PONTO_FORTE","texto":"Fala do cliente não é elogio.","reescrita":""}
                    """.trimIndent(),
                )
            val avaliacao = AvaliadorConversaIa(Falso(bruto), { 1 }).avaliar(caso(), sessao())

            assertEquals(
                listOf(
                    ComentarioReplay("g1", TipoComentario.PONTO_FORTE, "Pergunta objetiva.", ""),
                    ComentarioReplay("c2", TipoComentario.NEUTRO, "Cliente concordou.", ""),
                    ComentarioReplay(
                        "g2",
                        TipoComentario.PONTO_FRACO,
                        "Faltou data para o envio.",
                        "Combinamos o envio até sexta?",
                    ),
                ),
                avaliacao.comentarios,
            )
        }

    @Test fun comentarioSoEmFalaDoClienteNaoSobra() =
        runBlocking {
            val bruto =
                brutoComentarios(
                    """{"mensagemId":"c1","tipo":"PONTO_FORTE","texto":"Elogio ao cliente.","reescrita":""}""",
                )
            val avaliacao = AvaliadorConversaIa(Falso(bruto), { 1 }).avaliar(caso(), sessao())

            assertTrue(avaliacao.comentarios.isEmpty())
        }

    @Test fun seisDimensoesETetoDaDescobertaSeguemComComentariosFiltrados() =
        runBlocking {
            val bruto =
                brutoComentarios(
                    """{"mensagemId":"c1","tipo":"PONTO_FRACO","texto":"Cliente falou do prazo.","reescrita":""}""",
                )
            val avaliacao = AvaliadorConversaIa(Falso(bruto), { 1 }).avaliar(caso(), sessao())

            assertEquals(
                listOf("descoberta", "escuta", "clareza", "objecoes", "etica_compliance", "proximo_passo"),
                avaliacao.criterios.map { it.criterioId },
            )
            assertEquals(100, criterios.sumOf { it.maximo })
            val descoberta = avaliacao.criterios.single { it.criterioId == "descoberta" }
            assertEquals(8, descoberta.nota)
            assertEquals(15, descoberta.notaOriginal)
            assertEquals(8, descoberta.teto)
            assertEquals(8 + 5, avaliacao.total)
        }

    @Test fun promptV4TemRegrasDeEvidenciaReescritaEEncerramento() =
        runBlocking {
            assertEquals("avaliador-conversa-v6", AvaliadorConversaIa.VERSAO_PROMPT)
            val falso = Falso(brutoComentarios(""))
            AvaliadorConversaIa(falso, { 1 }).avaliar(caso(), sessao())

            assertTrue(falso.prompt.contains("Não invente elogio sem evidência em fala do gerente"))
            assertTrue(falso.prompt.contains("Todo PONTO_FRACO traz motivo"))
            assertTrue(falso.prompt.contains("Recusa ou encerramento pelo cliente"))
            assertTrue(falso.prompt.contains("não é, por si, mau desempenho"))
            assertTrue(falso.prompt.contains("Em resumoMensagens, liste de 1 a 3 ids de falas da sessão"))
        }

    @Test fun resumoMensagensGuardaSoIdsExistentesSemRepeticao() =
        runBlocking {
            val bruto =
                brutoComentarios(
                    "",
                    resumoMensagens = "\"g2\",\"g1\",\"g1\",\"inexistente\",\"c1\",\"g2\"",
                )
            val avaliacao = AvaliadorConversaIa(Falso(bruto), { 1 }).avaliar(caso(), sessao())

            // Repetido e inexistente são descartados; id inválido não invalida a avaliação.
            assertEquals(listOf("g2", "g1", "c1"), avaliacao.resumoMensagens)
        }

    @Test fun resumoMensagensAceitaNoMaximoTresIds() =
        runBlocking {
            val bruto = brutoComentarios("", resumoMensagens = "\"c2\",\"g1\",\"c1\",\"g2\"")
            val avaliacao = AvaliadorConversaIa(Falso(bruto), { 1 }).avaliar(caso(), sessao())

            assertEquals(listOf("c2", "g1", "c1"), avaliacao.resumoMensagens)
        }

    @Test fun jsonSemCampoResumoMensagensResultaEmListaVazia() =
        runBlocking {
            val avaliacao = AvaliadorConversaIa(Falso(brutoComentarios("")), { 1 }).avaliar(caso(), sessao())

            assertEquals(emptyList<String>(), avaliacao.resumoMensagens)
        }

    @Test fun avaliacaoAntigaSemCampoDecodificaComListaVazia() {
        val antiga = """{"criterios":[],"total":0,"resumo":"Antigo","comentarios":[],"avaliadaEm":1}"""

        val avaliacao = Json.decodeFromString<AvaliacaoConversa>(antiga)

        assertEquals(emptyList<String>(), avaliacao.resumoMensagens)
    }

    @Test fun schemaExigeResumoMensagensComoArrayDeTexto() {
        val raiz = Json.parseToJsonElement(AvaliadorConversaIa.SCHEMA).jsonObject
        val campo = raiz["properties"]!!.jsonObject["resumoMensagens"]!!.jsonObject

        assertEquals("array", campo["type"]!!.jsonPrimitive.content)
        assertEquals("string", campo["items"]!!.jsonObject["type"]!!.jsonPrimitive.content)
        assertTrue(raiz["required"]!!.jsonArray.map { it.jsonPrimitive.content }.contains("resumoMensagens"))
    }

    private fun sessao() =
        SessaoConversa(
            "s",
            "c",
            persona = PersonaCliente("Ana", 40, "Sócia", "prudente", "direta", listOf("caixa"), emptyList(), listOf("garantias"), "promessa"),
            mensagens = mensagens,
            criadaEm = 1,
            atualizadaEm = 1,
        )

    private fun caso() =
        Caso(
            "c",
            Empresa("Fictícia", "Fictícia LTDA", "serviços", "Cidade/BR", 2000, 5, "Negócio fictício"),
            Nivel.INICIANTE,
            false,
            Pedido("capital", 1000, 12, "caixa", 0),
            Dre("2025", 10000, 0, 10000, 5000, 2000, 3000, 0, 0, 3000),
            Balanco("2025", 1, 1, 2, 1, 0, 1, 2, 30, 20, 0),
            FluxoCaixa("2025", 3000, 0, 0),
            emptyList(),
            emptyList(),
            emptyList(),
            listOf(FatoOculto("f1", "Reinvestiu dividendos", "destinação do lucro", "alto")),
            1,
        )
}
