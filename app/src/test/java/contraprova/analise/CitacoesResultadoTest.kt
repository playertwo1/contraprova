package contraprova.analise

import contraprova.conversa.derivarLacuna
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** M14: o critério e a pergunta, hipótese ou decisão citada se encontram nos dois sentidos. */
class CitacoesResultadoTest {
    @Test fun aspasEPontuacaoNaoSeparamACitacaoDoTexto() {
        assertTrue(contemCitacao("Qual a receita líquida anual?", "“Receita líquida anual.”"))
        assertFalse(contemCitacao("Qual a receita líquida anual?", "“Receita bruta anual.”"))
    }

    @Test fun criterioEEvidenciaSeEncontramNosDoisSentidos() {
        val sessao =
            SessaoAnalise(
                id = "s1",
                casoId = "c1",
                criadaEm = 1,
                atualizadaEm = 1,
                perguntas =
                    listOf(
                        Pergunta(
                            "p1",
                            "Qual o prazo médio de recebimento dos clientes da loja?",
                            "Quarenta dias.",
                            emptyList(),
                            1,
                        ),
                    ),
                notas =
                    listOf(
                        Nota(
                            "h1",
                            TipoNota.HIPOTESE,
                            "A margem operacional cobre o parcelamento pedido",
                            criadaEm = 2,
                        ),
                    ),
                decisao =
                    Decisao(
                        OpcaoDecisao.NEGAR,
                        "Nego o crédito porque o caixa nao cobre a parcela",
                    ),
                avaliacao =
                    Avaliacao(
                        listOf(
                            NotaCriterio(
                                Criterio.EVIDENCIAS,
                                10,
                                "prazo medio de recebimento",
                                "O prazo ficou em aberto. Isso muda a capacidade. Qual o prazo por cliente?",
                            ),
                            NotaCriterio(
                                Criterio.CAPACIDADE_PAGAMENTO,
                                12,
                                "prazo medio de recebimento",
                                "Sem o prazo a parcela fica no escuro.",
                            ),
                            NotaCriterio(
                                Criterio.RISCO,
                                8,
                                "margem operacional cobre",
                                "A margem não foi conferida no fluxo.",
                            ),
                            NotaCriterio(
                                Criterio.JUSTIFICATIVA,
                                6,
                                "caixa nao cobre a parcela",
                                "A decisão não cita o documento que falta.",
                            ),
                        ),
                        36,
                        listOf("obs"),
                        listOf("inf"),
                        listOf("des"),
                        listOf("alt"),
                        3,
                    ),
            )
        val citacoes = citacoesDaAnalise(sessao)

        assertEquals(
            listOf("pergunta:p1"),
            citacoes.filter { it.criterio == Criterio.EVIDENCIAS }.map { it.alvo.id }.distinct(),
        )
        assertEquals(
            listOf("pergunta:p1"),
            citacoes
                .filter { it.criterio == Criterio.CAPACIDADE_PAGAMENTO }
                .map { it.alvo.id }
                .distinct(),
        )
        assertEquals(
            listOf(Criterio.EVIDENCIAS, Criterio.CAPACIDADE_PAGAMENTO),
            criteriosDoAlvo(citacoes, "pergunta:p1"),
        )

        assertEquals(
            listOf("nota:h1"),
            citacoes.filter { it.criterio == Criterio.RISCO }.map { it.alvo.id }.distinct(),
        )
        assertEquals(listOf(Criterio.RISCO), criteriosDoAlvo(citacoes, "nota:h1"))

        assertEquals(
            listOf("decisao:justificativa"),
            citacoes.filter { it.criterio == Criterio.JUSTIFICATIVA }.map { it.alvo.id }.distinct(),
        )
        assertEquals(
            listOf(Criterio.JUSTIFICATIVA),
            criteriosDoAlvo(citacoes, "decisao:justificativa"),
        )
    }

    @Test fun lacunaSaiDoComentarioSemChamarIaEIgnoraOAjusteDoApp() {
        val nota =
            NotaCriterio(
                Criterio.INCERTEZA,
                4,
                "documentos faltando",
                "O prazo ficou em aberto. Isso muda a capacidade. Qual o prazo por cliente? (ajustado pelo app: confiança de 95% com 3 documentos faltando)",
            )
        val lacuna = lacunaDaNota(nota)
        assertEquals("O prazo ficou em aberto.", lacuna.incerto)
        assertEquals("Isso muda a capacidade.", lacuna.porqueImporta)
        assertEquals("Qual o prazo por cliente?", lacuna.perguntaAlternativa)
        assertFalse(lacuna.incerto.contains("ajustado"))

        val semPergunta = derivarLacuna("A margem não foi conferida no fluxo.", "Risco e mitigação")
        assertEquals("A margem não foi conferida no fluxo.", semPergunta.incerto)
        assertTrue(semPergunta.perguntaAlternativa.contains("Risco e mitigação"))
    }
}
