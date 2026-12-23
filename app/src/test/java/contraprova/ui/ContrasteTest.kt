package contraprova.ui

import org.junit.Assert.assertTrue
import org.junit.Test

class ContrasteTest {
    @Test
    fun `pares principais dos temas claro e escuro atendem WCAG AA`() {
        val pares =
            listOf(
                "claro texto principal" to (0xFF0F172A to 0xFFF8FAFC),
                "claro superfície" to (0xFF0F172A to 0xFFFFFFFF),
                "claro texto secundário" to (0xFF475569 to 0xFFF1F5F9),
                "claro primário" to (0xFF2563EB to 0xFFFFFFFF),
                "claro sucesso" to (0xFF047857 to 0xFFECFDF5),
                "claro erro" to (0xFFE11D48 to 0xFFFFFFFF),
                "claro perigo" to (0xFFBE123C to 0xFFFFF1F2),
                "claro alerta" to (0xFFB45309 to 0xFFFFFBEB),
                "escuro texto principal" to (0xFFF1F5F9 to 0xFF0A0D10),
                "escuro texto secundário" to (0xFF94A3B8 to 0xFF12171E),
                "escuro primário" to (0xFF67E8F9 to 0xFF083344),
                "escuro sucesso" to (0xFFA7F3D0 to 0xFF064E3B),
                "escuro erro" to (0xFFFECDD3 to 0xFF4C0519),
                "escuro alerta" to (0xFFFDE68A to 0xFF451A03),
            )

        pares.forEach { (nome, cores) ->
            val razao = razaoContraste(cores.first, cores.second)
            assertTrue("$nome ficou em ${"%.2f".format(razao)}:1", razao >= 4.5)
        }
    }

    private fun razaoContraste(
        primeiro: Long,
        segundo: Long,
    ): Double {
        val l1 = luminancia(primeiro)
        val l2 = luminancia(segundo)
        return (maxOf(l1, l2) + 0.05) / (minOf(l1, l2) + 0.05)
    }

    private fun luminancia(cor: Long): Double {
        fun canal(deslocamento: Int): Double {
            val sRgb = ((cor shr deslocamento) and 0xFF).toDouble() / 255.0
            return if (sRgb <= 0.04045) sRgb / 12.92 else Math.pow((sRgb + 0.055) / 1.055, 2.4)
        }
        return 0.2126 * canal(16) + 0.7152 * canal(8) + 0.0722 * canal(0)
    }
}
