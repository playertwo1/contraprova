package contraprova.ui

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.PI

class CapaTest {
    @Test
    fun `area do disco e do quadrado usam a mesma escala`() {
        val r = raioDaCapa(gerado = 420_774, parcelas = 259_737)
        assertEquals(259_737.0 / 420_774, PI * r * r, 1e-5)
    }

    @Test
    fun `parcela maior que o caixa faz o disco passar do quadrado`() {
        assertTrue(raioDaCapa(550_928, 648_151) > 0.5f)
        assertTrue(raioDaCapa(420_774, 259_737) < 0.5f)
    }

    @Test
    fun `sem caixa ou sem parcelas nao ha disco`() {
        assertEquals(0f, raioDaCapa(0, 10), 0f)
        assertEquals(0f, raioDaCapa(10, 0), 0f)
    }
}
