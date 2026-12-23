package contraprova.conversa

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class MedidorRitmoTest {
    @Test fun duracaoVaiDoPrimeiroTextoAteAUltimaMudancaEAsPalavrasSaoDoFinal() {
        var agora = 1_000L
        val medidor = MedidorRitmo { agora }
        medidor.parcial("Bom")
        agora = 2_000L
        medidor.parcial("Bom dia")
        // O resultado final demora a chegar: a espera não é fala nem pausa.
        agora = 6_000L

        assertEquals(RitmoFala(1_000, 4, 0), medidor.encerrar("Bom dia, tudo bem?"))
    }

    @Test fun pausaContaNoLimiteDeDoisSegundosMasNaoAbaixoDele() {
        var agora = 0L
        val medidor = MedidorRitmo { agora }
        medidor.parcial("Oi")
        // Exatamente 2000 ms desde o último texto diferente: conta como pausa.
        agora = 2_000L
        medidor.parcial("Oi tudo")
        // 1999 ms: não conta.
        agora = 3_999L
        medidor.parcial("Oi tudo bem")

        assertEquals(RitmoFala(3_999, 3, 1), medidor.encerrar("Oi tudo bem"))
    }

    @Test fun parcialRepetidoNaoContaNemComoMudancaNemComoPausa() {
        var agora = 0L
        val medidor = MedidorRitmo { agora }
        medidor.parcial("Oi")
        agora = 2_500L
        medidor.parcial("Oi")
        agora = 3_000L

        assertEquals(RitmoFala(0, 1, 0), medidor.encerrar("Oi"))
    }

    @Test fun semTextoDevolveNulo() {
        val medidor = MedidorRitmo { 0L }
        medidor.parcial("   ")

        assertNull(medidor.encerrar(""))
        assertNull("sem parciais não há duração", medidor.encerrar("Bom dia"))
    }

    @Test fun semResultadoFinalValeOUltimoParcial() {
        var agora = 0L
        val medidor = MedidorRitmo { agora }
        medidor.parcial("Bom")
        agora = 700L
        medidor.parcial("Bom dia")

        assertEquals(RitmoFala(700, 2, 0), medidor.encerrar())
    }
}
