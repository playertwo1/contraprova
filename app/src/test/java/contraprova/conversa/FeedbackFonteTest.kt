package contraprova.conversa

import contraprova.caso.*
import contraprova.ia.ErroIa
import contraprova.ia.Papel
import contraprova.ia.ProvedorIa
import contraprova.ia.TipoErroIa
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Test

/** C4 (paridade com o Arena): pontos de fonte do feedback que ainda não tinham teste próprio. */
class FeedbackFonteTest {
    private class Falso(
        private val saida: String,
    ) : ProvedorIa {
        override suspend fun gerarJson(
            papel: Papel,
            prompt: String,
            schema: String,
            timeoutSegundos: Long,
        ): String = saida
    }

    private val criterios = AvaliadorConversaIa(Falso("{}"), { 0 }).criterios
    private val mensagensValidas =
        listOf(
            Mensagem("g1", Autor.GERENTE, "Qual o prazo que precisa?", 1),
            Mensagem("c1", Autor.CLIENTE, "Uns 40 dias.", 2),
        )

    private fun notas(mensagens: List<String>) = criterios.map { NotaCriterioConversa(it.id, 1, "Justificativa", mensagens) }

    private fun brutoComentarios(comentarios: String): String {
        val notasJson =
            criterios.joinToString(",") {
                """{"criterioId":"${it.id}","nota":1,"justificativa":"Justificativa","mensagens":["g1"]}"""
            }
        return """{"criterios":[$notasJson],"resumo":"Conversa fictícia","comentarios":[$comentarios]}"""
    }

    @Test fun criteriosSaoSeisDimensoesQueSomamCem() {
        assertEquals(listOf("descoberta", "escuta", "clareza", "objecoes", "etica_compliance", "proximo_passo"), criterios.map { it.id })
        assertEquals(100, criterios.sumOf { it.maximo })
    }

    @Test fun tetoDaDescobertaNuncaPassaDeVinteENaoCaiAbaixoDeOito() {
        for (total in 1..5) {
            for (revelados in 0..total) {
                val teto = tetoDescoberta(revelados, total)
                assertTrue("$revelados/$total -> $teto", teto in 8..20)
            }
        }
        assertEquals(20, tetoDescoberta(5, 5))
    }

    @Test fun listaSoComIdDeClienteOuInexistenteNaoPassa() {
        val so = listOf(Mensagem("c1", Autor.CLIENTE, "Oi", 1))
        val problemas = problemasAvaliacaoConversa(DadosAvaliacaoConversa(notas(listOf("c1")), "Resumo", emptyList()), criterios, so)
        assertTrue(problemas.any { it.contains("não tem falas do gerente") })
    }

    @Test fun criterioSemNenhumaCitacaoNaoPassa() {
        val problemas = problemasAvaliacaoConversa(DadosAvaliacaoConversa(notas(emptyList()), "Resumo", emptyList()), criterios, mensagensValidas)
        assertTrue(problemas.any { it.startsWith("Citação inválida") })
    }

    @Test fun comentarioComIdAusenteViraErroSemNota() =
        runBlocking {
            val bruto = brutoComentarios("""{"mensagemId":"inexistente","tipo":"PONTO_FRACO","texto":"Pergunta sem fonte","reescrita":""}""")
            try {
                AvaliadorConversaIa(Falso(bruto), { 1 }).avaliar(caso(), sessao())
                fail("comentário sem fonte foi aceito")
            } catch (e: ErroIa) {
                assertEquals(TipoErroIa.AVALIACAO_INVALIDA, e.tipo)
            }
        }

    @Test fun comentarioVazioMesmoComFonteValidaNaoPassa() {
        val dados = DadosAvaliacaoConversa(notas(listOf("g1")), "Resumo", listOf(ComentarioReplay("g1", TipoComentario.NEUTRO, " ", "")))
        assertTrue(problemasAvaliacaoConversa(dados, criterios, mensagensValidas).any { it.contains("mensagem inexistente ou é vazio") })
    }

    private fun sessao() =
        SessaoConversa(
            "s",
            "c",
            persona = PersonaCliente("Ana", 40, "Sócia", "prudente", "direta", listOf("caixa"), emptyList(), listOf("garantias"), "promessa"),
            mensagens = mensagensValidas,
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
