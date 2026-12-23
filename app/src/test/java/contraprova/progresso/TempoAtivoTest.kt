package contraprova.progresso

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class TempoAtivoTest {
    private val min = 60_000L

    @Test fun limitesDaFaixaSao10e20MinutosInclusive() {
        assertFalse(naFaixaDeSessao(9 * min + 59_000)) // 9:59
        assertTrue(naFaixaDeSessao(10 * min)) // 10:00
        assertTrue(naFaixaDeSessao(20 * min)) // 20:00
        assertFalse(naFaixaDeSessao(20 * min + 1_000)) // 20:01
    }

    @Test fun pausaDeAteCincoMinutosContaEMaiorQueIssoEhDescontada() {
        // 10 min, pausa de exatamente 5 min (conta), 10 min = 25 min.
        assertEquals(
            25 * min,
            tempoAtivoMs(
                listOf(
                    TrechoAtivo(0, 10 * min),
                    TrechoAtivo(
                        15 * min,
                        25 * min,
                    ),
                ),
            ),
        )
        // Pausa de 5:01 é descontada: 20 min.
        assertEquals(
            20 * min,
            tempoAtivoMs(
                listOf(
                    TrechoAtivo(0, 10 * min),
                    TrechoAtivo(
                        15 * min + 1_000,
                        25 * min + 1_000,
                    ),
                ),
            ),
        )
        // Pausa de uma hora em segundo plano não infla a sessão.
        assertEquals(
            12 * min,
            tempoAtivoMs(
                listOf(
                    TrechoAtivo(0, 6 * min),
                    TrechoAtivo(
                        66 * min,
                        72 * min,
                    ),
                ),
            ),
        )
    }

    @Test fun trechosSobrepostosDesordenadosEInvalidosContamUmaVez() {
        val trechos =
            listOf(
                TrechoAtivo(5 * min, 15 * min),
                TrechoAtivo(0, 10 * min),
                TrechoAtivo(
                    20 * min,
                    20 * min,
                ),
                TrechoAtivo(30 * min, 25 * min),
            )
        assertEquals(15 * min, tempoAtivoMs(trechos))
        assertEquals(0L, tempoAtivoMs(emptyList()))
    }

    @Test fun medidorFechaTrechoAoSairDescarregaSemLacunaEIgnoraRuido() {
        var agora = 0L
        val emitidos = mutableListOf<TrechoAtivo>()
        val medidor = MedidorTempoAtivo({ agora }) { emitidos += it }
        medidor.entrarEmPrimeiroPlano()
        agora = 60_000
        medidor.descarregar()
        agora = 90_000
        medidor.sairDoPrimeiroPlano()
        assertEquals(listOf(TrechoAtivo(0, 60_000), TrechoAtivo(60_000, 90_000)), emitidos)
        // Fora do primeiro plano nada é emitido; um trecho de 500 ms é ruído.
        agora = 200_000
        medidor.descarregar()
        medidor.sairDoPrimeiroPlano()
        medidor.entrarEmPrimeiroPlano()
        agora = 200_500
        medidor.sairDoPrimeiroPlano()
        assertEquals(2, emitidos.size)
        assertEquals(30 * 1000L + 60_000, tempoAtivoMs(emitidos))
    }
}
