package contraprova.ui

import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import org.junit.Assert.assertEquals
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test

class TipografiaTest {
    @Test
    fun `confianca limita peso e largura nos extremos`() {
        assertEquals(180, pesoDaConfianca(0))
        assertEquals(530, pesoDaConfianca(50))
        assertEquals(880, pesoDaConfianca(100))
        assertEquals(180, pesoDaConfianca(-5))
        assertEquals(880, pesoDaConfianca(130))

        assertEquals(78f, larguraDaConfianca(0))
        assertEquals(95f, larguraDaConfianca(50))
        assertEquals(112f, larguraDaConfianca(100))
        assertEquals(78f, larguraDaConfianca(-5))
        assertEquals(112f, larguraDaConfianca(130))
    }

    @Test
    fun `familias Archivo ficam em cache`() {
        assertSame(archivo(530, 95f), archivo(530, 95f))
    }

    @Test
    fun `todos os papeis Material usam o arquivo Archivo`() {
        val papeis =
            listOf(
                Escala.material.displayLarge,
                Escala.material.displayMedium,
                Escala.material.displaySmall,
                Escala.material.headlineLarge,
                Escala.material.headlineMedium,
                Escala.material.headlineSmall,
                Escala.material.titleLarge,
                Escala.material.titleMedium,
                Escala.material.titleSmall,
                Escala.material.bodyLarge,
                Escala.material.bodyMedium,
                Escala.material.bodySmall,
                Escala.material.labelLarge,
                Escala.material.labelMedium,
                Escala.material.labelSmall,
            )

        papeis.forEach { estilo ->
            assertTrue("${estilo.fontSize} deve usar Archivo", usaArchivo(requireNotNull(estilo.fontFamily)))
        }
    }

    @Test
    fun `escala usa tamanhos e pesos de design definidos`() {
        assertEquals(40.sp, Escala.titulo1.fontSize)
        assertEquals(40.sp, Escala.titulo1.lineHeight)
        assertEquals(FontWeight(720), Escala.titulo1.fontWeight)
        assertEquals(27.sp, Escala.titulo2.fontSize)
        assertEquals(29.sp, Escala.titulo2.lineHeight)
        assertEquals(FontWeight(690), Escala.titulo2.fontWeight)
        assertEquals("tnum", Escala.numero.fontFeatureSettings)
    }
}
