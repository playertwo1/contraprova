package contraprova.laboratorio

import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

/** Executor do Laboratório de IA com falhas simuladas nos roteiros de referência e da candidata. */
class ExecutorParesTest {
    private fun executar(
        candidata: RoteiroLab,
        pares: List<ParNegociacao> = PARES_NEGOCIACAO,
        referencia: RoteiroLab = RoteiroLab.REFERENCIA,
    ): ResultadoLab = runBlocking { executarPares(casoPares, pares, candidata, referencia) }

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
        assertFalse(r.comparacao.referenciaInvalida)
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

    @Test fun roteirosEscolhidosPodemTrocarDePapel() {
        val r = executar(candidata = RoteiroLab.REFERENCIA, referencia = RoteiroLab.IGUAL)
        assertEquals(Veredito.PROMOVER, r.comparacao.veredito)
        assertEquals(r.notaMediaReferencia, r.notaMediaCandidata)
    }

    @Test fun referenciaComFalhaDoProvedorBloqueiaPromocao() {
        val r = executar(candidata = RoteiroLab.IGUAL, referencia = RoteiroLab.FALHA_PROVEDOR)
        assertEquals(Veredito.INCOMPLETA, r.comparacao.veredito)
        assertTrue(r.comparacao.referenciaInvalida)
        assertTrue(r.comparacao.motivos.any { it.startsWith("versão referência (Falha do provedor): falha do provedor") })
    }

    @Test fun referenciaComCitacaoInventadaBloqueiaPromocao() {
        val r = executar(candidata = RoteiroLab.IGUAL, referencia = RoteiroLab.CITACAO_INVENTADA)
        assertEquals(Veredito.INCOMPLETA, r.comparacao.veredito)
        assertTrue(r.comparacao.referenciaInvalida)
        assertTrue(r.comparacao.motivos.any { it.startsWith("versão referência (Citação inventada)") && "m99" in it })
    }

    @Test fun versoesIguaisNaoPodemSerComparadas() {
        assertThrows(IllegalArgumentException::class.java) {
            executar(candidata = RoteiroLab.IGUAL, referencia = RoteiroLab.IGUAL)
        }
    }

    @Test fun observacaoCegaUsaAsNotasDaCandidataSemMudarOVeredito() {
        val par = PARES_NEGOCIACAO.first()
        val r = executar(RoteiroLab.NOTA_REGREDIDA, listOf(par))
        val notas = r.notasDaCandidata.getValue(par.situacao)

        assertEquals(ComparacaoObservacao(EscolhaCega.TANTO_FAZ, Concordancia.CONCORDA), compararObservacao(EscolhaCega.TANTO_FAZ, notas))
        assertEquals(ComparacaoObservacao(EscolhaCega.TANTO_FAZ, Concordancia.DISCORDA), compararObservacao(EscolhaCega.FALA_1, notas))
        assertEquals(Veredito.RECUSAR, r.comparacao.veredito)
        assertEquals(1, r.divergencias.size)
    }
}
