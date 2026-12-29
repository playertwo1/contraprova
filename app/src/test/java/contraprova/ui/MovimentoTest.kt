package contraprova.ui

import androidx.compose.animation.core.SnapSpec
import androidx.compose.animation.core.SpringSpec
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class MovimentoTest {
    @Test
    fun `tabela completa de molas confere amortecimento e rigidez`() {
        val esperadas =
            listOf(
                "registro" to (Molas.registro to Mola(0.62f, 210f)),
                "discoResposta" to (Molas.discoResposta to Mola(1f, 95f)),
                "capa" to (Molas.capa to Mola(0.82f, 300f)),
                "encaixe" to (Molas.encaixe to Mola(0.5f, 380f)),
                "balao" to (Molas.balao to Mola(0.8f, 340f)),
                "folha" to (Molas.folha to Mola(1f, 130f)),
                "letra" to (Molas.letra to Mola(0.9f, 190f)),
                "tese" to (Molas.tese to Mola(1f, 170f)),
                "fato" to (Molas.fato to Mola(0.86f, 260f)),
                "fronteira" to (Molas.fronteira to Mola(0.7f, 320f)),
                "voz" to (Molas.voz to Mola(0.85f, 140f)),
                "clientes" to (Molas.clientes to Mola(0.75f, 200f)),
                "mesa" to (Molas.mesa to Mola(0.8f, 170f)),
                "dobra" to (Molas.dobra to Mola(0.74f, 170f)),
                "erro" to (Molas.erro to Mola(0.35f, 260f)),
                "passo" to (Molas.passo to Mola(1f, 520f)),
                "sobe" to (Molas.sobe to Mola(1f, 420f)),
                "campo" to (Molas.campo to Mola(0.9f, 360f)),
                "painel" to (Molas.painel to Mola(0.86f, 380f)),
            )

        assertEquals(19, esperadas.size)
        esperadas.forEach { (nome, par) ->
            assertEquals("mola $nome", par.second, par.first)
        }
    }

    @Test
    fun `animacoesLigadas e falsa apenas para escala zero`() {
        assertFalse(animacoesLigadas(0f))
        assertTrue(animacoesLigadas(0.5f))
        assertTrue(animacoesLigadas(1f))
    }

    @Test
    fun `escolherSpec devolve SpringSpec ligado e SnapSpec desligado`() {
        val ligada = escolherSpec<Float>(Molas.encaixe, ligadas = true)
        val desligada = escolherSpec<Float>(Molas.encaixe, ligadas = false)

        assertTrue(ligada is SpringSpec<Float>)
        assertTrue(desligada is SnapSpec<Float>)
    }

    @Test
    fun `amortecimento e rigidez chegam na SpringSpec`() {
        val mola = Molas.erro
        val spec = mola.spec(limiar = 0.01f)

        assertEquals(0.35f, spec.dampingRatio, 0f)
        assertEquals(260f, spec.stiffness, 0f)
        assertEquals(0.01f, spec.visibilityThreshold)
    }

    @Test
    fun `duracao de aba esta definida como 220 ms`() {
        assertEquals(220, DURACAO_ABA_MS)
    }
}
