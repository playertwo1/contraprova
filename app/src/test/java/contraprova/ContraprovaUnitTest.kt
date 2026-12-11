package contraprova

import org.junit.Assert.assertEquals
import org.junit.Test

class ContraprovaUnitTest {
    @Test
    fun placeholderPasses() {
        assertEquals("Contraprova", "Contra" + "prova")
    }
}
