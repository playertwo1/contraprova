package contraprova.conversa

import org.junit.Assert.assertEquals
import org.junit.Test

class ReplayEMaosLivresTest {
    @Test
    fun pesosBlocosReplaySaoProporcionaisAoNumeroDePalavras() {
        val mensagens =
            listOf(
                Mensagem("m1", Autor.GERENTE, "Bom dia, tudo bem?", 1L),
                Mensagem("m2", Autor.CLIENTE, "Tudo ótimo por aqui.", 2L),
                Mensagem("m3", Autor.GERENTE, "Quero entender como o prazo de trinta dias pesa no caixa semanal.", 3L),
                Mensagem("m4", Autor.CLIENTE, "...", 4L),
            )

        val pesos = pesosBlocosReplay(mensagens)

        assertEquals(listOf(4f, 4f, 12f, 1f), pesos)
        assertEquals(3f, pesos[2] / pesos[0], 0.001f)
    }

    @Test
    fun pesosBlocosReplayRetornaListaVaziaParaConversaSemFalas() {
        assertEquals(emptyList<Float>(), pesosBlocosReplay(emptyList()))
    }

    @Test
    fun textoEstadoMaosLivresAnunciaNomeDoClienteEmTexto() {
        assertEquals(
            "Carlos está falando",
            textoEstadoMaosLivres(EstadoMaosLivres.CLIENTE_FALANDO, "Carlos"),
        )
        assertEquals(
            "Carlos está pensando",
            textoEstadoMaosLivres(EstadoMaosLivres.CLIENTE_PENSANDO, "Carlos"),
        )
        assertEquals(
            "Sua vez, pode falar",
            textoEstadoMaosLivres(EstadoMaosLivres.OUVINDO, "Carlos"),
        )
        assertEquals(
            "Enviando em 2s",
            textoEstadoMaosLivres(EstadoMaosLivres.CONTAGEM_ENVIO, "Carlos", 1500L),
        )
        assertEquals(
            "Pausado",
            textoEstadoMaosLivres(EstadoMaosLivres.PAUSADO, "Carlos"),
        )
    }
}
