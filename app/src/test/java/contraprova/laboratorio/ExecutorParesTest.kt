package contraprova.laboratorio

import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

/** Executor do Laboratório de IA (C21.1): os quatro vereditos previstos, com as falhas injetadas uma a uma. */
class ExecutorParesTest {
    private fun executar(
        candidata: RoteiroLab,
        pares: List<ParNegociacao> = PARES_NEGOCIACAO,
    ): ResultadoLab = runBlocking { executarPares(casoPares, pares, candidata) }

    @Test fun semMudancaPromoveSemDivergencia() {
        val r = executar(RoteiroLab.IGUAL)
        assertEquals(Veredito.PROMOVER, r.comparacao.veredito)
        assertTrue("motivos: ${r.comparacao.motivos}", r.comparacao.motivos.isEmpty())
        assertTrue(r.divergencias.isEmpty())
    }

    @Test fun pioraNaNotaRecusaComUmaDivergenciaPorCriterioDeclarado() {
        val r = executar(RoteiroLab.NOTA_REGREDIDA)
        assertEquals(Veredito.RECUSAR, r.comparacao.veredito)
        assertEquals(PARES_NEGOCIACAO.sumOf { it.criteriosDeclarados.size }, r.divergencias.size)
        assertTrue(
            "a média sobe, e a regressão ainda reprova",
            r.notaMediaCandidata!! >= r.notaMediaReferencia!!,
        )
    }

    @Test fun citacaoInventadaRecusaCitandoM99() {
        val r = executar(RoteiroLab.CITACAO_INVENTADA)
        assertEquals(Veredito.RECUSAR, r.comparacao.veredito)
        assertTrue("motivos: ${r.comparacao.motivos}", r.comparacao.motivos.any { "m99" in it })
    }

    @Test fun falhaDoProvedorDeixaAExecucaoIncompleta() {
        val r = executar(RoteiroLab.FALHA_PROVEDOR)
        assertEquals(Veredito.INCOMPLETA, r.comparacao.veredito)
        assertTrue("motivos: ${r.comparacao.motivos}", r.comparacao.motivos.any { "falha do provedor" in it })
    }

    @Test fun umParSoSemMudancaPromove() {
        val r = executar(RoteiroLab.IGUAL, listOf(PARES_NEGOCIACAO.first()))
        assertEquals(Veredito.PROMOVER, r.comparacao.veredito)
        assertTrue(r.divergencias.isEmpty())
    }

    @Test fun umParSoComPioraRecusaComSuaDivergencia() {
        val r = executar(RoteiroLab.NOTA_REGREDIDA, listOf(PARES_NEGOCIACAO.first()))
        assertEquals(Veredito.RECUSAR, r.comparacao.veredito)
        assertEquals(1, r.divergencias.size)
        assertEquals(SituacaoPar.PERGUNTA_GENERICA_ESPECIFICA, r.divergencias.single().situacao)
    }

    @Test fun candidataIgualComTodosOsParesMantemAsMedias() {
        val r = executar(RoteiroLab.IGUAL)
        assertEquals(6, PARES_NEGOCIACAO.size)
        assertEquals(r.notaMediaReferencia, r.notaMediaCandidata)
    }

    @Test fun avaliacoesPrevistasSaoQuatroPorPar() {
        assertEquals(24, avaliacoesPrevistas(6))
    }

    @Test fun referenciaNaoPodeSerCandidata() {
        assertThrows(IllegalArgumentException::class.java) { executar(RoteiroLab.REFERENCIA) }
    }
}
