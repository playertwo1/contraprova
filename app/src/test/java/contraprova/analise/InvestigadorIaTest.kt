package contraprova.analise

import contraprova.caso.*
import contraprova.ia.Papel
import contraprova.ia.ProvedorIa
import contraprova.ia.validarSchemaEstritoCompartilhado
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.Json
import org.junit.Assert.*
import org.junit.Test

class InvestigadorIaTest {
    private class Falso(
        var json: String,
    ) : ProvedorIa {
        var papel: Papel? = null
        var prompt = ""
        var schema = ""

        override suspend fun gerarJson(
            papel: Papel,
            prompt: String,
            schema: String,
            timeoutSegundos: Long,
        ): String {
            this.papel = papel
            this.prompt = prompt
            this.schema = schema
            return json
        }
    }

    @Test fun liberaSomenteIdsExistentesAindaNaoLiberadosEIncluiContextoNoPrompt() =
        runBlocking {
            val provedor =
                Falso(
                    """{"resposta":"Vamos detalhar o assunto perguntado.","fatosLiberados":["f1","fantasma","f1","f2"]}""",
                )
            val sessao =
                sessao().copy(
                    perguntas = listOf(Pergunta("p0", "Qual o prazo?", "Sessenta dias.", listOf("f2"), 2)),
                )
            val pergunta =
                InvestigadorIa(provedor, {
                    55
                }, { "nova" }).perguntar(caso(), sessao, "Como funciona? ")
            assertEquals(listOf("f1"), pergunta.fatosLiberados)
            assertEquals("nova", pergunta.id)
            assertEquals(55L, pergunta.feitaEm)
            assertEquals(Papel.PERSONA, provedor.papel)
            assertTrue(provedor.prompt.contains("reinvestimento de dividendos"))
            assertTrue(provedor.prompt.contains("Qual o prazo?"))
            assertTrue(provedor.prompt.contains("MESMO ASSUNTO"))
            assertTrue(provedor.prompt.contains("sinônimos"))
            assertTrue(provedor.prompt.contains("tem cliente de frota fechado?"))
            assertTrue(provedor.prompt.contains("tem algum risco?"))
            assertTrue(provedor.prompt.contains("CLAREZA DIDÁTICA SOBRE A ATIVIDADE FINANCEIRA"))
            assertTrue(provedor.prompt.contains("impacto financeiro, tributário ou operacional"))
            assertTrue(provedor.prompt.contains("sem fabricar informações"))
            validarSchemaEstritoCompartilhado(Json.parseToJsonElement(provedor.schema))
        }

    @Test fun sugestoesNaoRepetemTextoJaPerguntado() {
        val base = caso()
        val primeira = InvestigadorIa(Falso("{}"), { 0 }, { "x" }).sugestoes(base, sessao())
        assertTrue(primeira.size in 4..6)
        val atual =
            InvestigadorIa(Falso("{}"), { 0 }, { "x" }).sugestoes(
                base,
                sessao().copy(
                    perguntas = listOf(Pergunta("1", primeira.first().uppercase(), "", emptyList(), 1)),
                ),
            )
        assertFalse(atual.contains(primeira.first()))
        assertTrue(atual.none { it.contains("dividendos", ignoreCase = true) })
    }

    private fun caso() =
        Caso(
            "c",
            Empresa(
                "Fictícia",
                "Fictícia LTDA",
                "serviços",
                "Cidade/BR",
                2000,
                5,
                "História",
            ),
            Nivel.INICIANTE,
            false,
            Pedido(
                "capital",
                1000,
                12,
                "caixa",
                0,
            ),
            Dre("2025", 10000, 0, 10000, 5000, 2000, 3000, 0, 0, 3000),
            Balanco("2025", 1, 1, 2, 1, 0, 1, 2, 30, 20, 0),
            FluxoCaixa(
                "2025",
                3000,
                0,
                0,
            ),
            emptyList(),
            emptyList(),
            emptyList(),
            listOf(
                FatoOculto("f1", "texto secreto", "reinvestimento de dividendos", "alto"),
                FatoOculto("f2", "Outro", "estoque", "baixo"),
            ),
            1,
        )

    private fun sessao() = SessaoAnalise("s", "c", criadaEm = 1, atualizadaEm = 1)
}
