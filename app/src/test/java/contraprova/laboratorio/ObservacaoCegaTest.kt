package contraprova.laboratorio

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ObservacaoCegaTest {
    @Test
    fun ordemCegaFicaFixaPorSituacaoEAlternaOPrimeiroLado() {
        val falas = PARES_NEGOCIACAO.associate { it.situacao to it.falasCegas() }
        assertEquals(falas, PARES_NEGOCIACAO.reversed().associate { it.situacao to it.falasCegas() })
        assertTrue(PARES_NEGOCIACAO.any { it.falasCegas().first == it.falaBoa })
        assertTrue(PARES_NEGOCIACAO.any { it.falasCegas().first == it.falaFraca })
        PARES_NEGOCIACAO.forEach { par ->
            val (primeira, segunda) = par.falasCegas()
            val notas = par.situacao.notasEmOrdemCega(boa = 10, fraca = 5)
            assertEquals(setOf(par.falaBoa, par.falaFraca), setOf(primeira, segunda))
            assertEquals(if (primeira == par.falaBoa) 10 else 5, notas.fala1)
            assertEquals(if (segunda == par.falaBoa) 10 else 5, notas.fala2)
        }
    }

    @Test
    fun maiorSomaPodeConcordarOuDiscordarDaEscolhaHumana() {
        assertEquals(
            ComparacaoObservacao(EscolhaCega.FALA_1, Concordancia.CONCORDA),
            compararObservacao(EscolhaCega.FALA_1, NotasDoPar(15, 10)),
        )
        assertEquals(
            ComparacaoObservacao(EscolhaCega.FALA_2, Concordancia.DISCORDA),
            compararObservacao(EscolhaCega.FALA_1, NotasDoPar(10, 15)),
        )
    }

    @Test
    fun empateConcordaComTantoFaz() {
        assertEquals(
            ComparacaoObservacao(EscolhaCega.TANTO_FAZ, Concordancia.CONCORDA),
            compararObservacao(EscolhaCega.TANTO_FAZ, NotasDoPar(12, 12)),
        )
    }

    @Test
    fun resultadoDistingueObservacaoAusenteDeNotasIncompletas() {
        assertEquals(
            ComparacaoObservacao(EscolhaCega.FALA_2, Concordancia.SEM_OBSERVACAO),
            compararObservacao(null, NotasDoPar(10, 15)),
        )
        assertEquals(
            ComparacaoObservacao(null, Concordancia.SEM_AVALIACAO),
            compararObservacao(EscolhaCega.FALA_1, NotasDoPar(null, 15)),
        )
    }
}
