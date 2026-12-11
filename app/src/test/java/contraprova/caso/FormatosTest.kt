package contraprova.caso

import org.junit.Assert.assertEquals
import org.junit.Test

class FormatosTest {
    @Test fun reaisPtBrSemCentavos() {
        assertEquals("R$ 1.234.567", formatarReais(1_234_567))
        assertEquals("R$ -1.234", formatarReais(-1_234))
    }

    @Test fun percentualComUmaCasaDecimal() {
        assertEquals("12,3%", formatarPercentual(0.123))
        assertEquals("-5,0%", formatarPercentual(-0.05))
    }

    @Test fun multiplosComUmaCasaDecimal() {
        assertEquals("1,4x", formatarVezes(1.4))
        assertEquals("0,3x", formatarVezes(0.27))
    }
}
