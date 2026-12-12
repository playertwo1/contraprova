package contraprova.conversa

import org.junit.Assert.*
import org.junit.Test

class EstadoConversaTest {
    private fun sessao(vararg autores: Autor) = SessaoConversa("s", "c", mensagens=autores.mapIndexed { i, a -> Mensagem(i.toString(), a, "x", i.toLong()) }, criadaEm=0, atualizadaEm=0)
    @Test fun contaFalasEAplicaLimite() {
        val s=sessao(Autor.GERENTE,Autor.CLIENTE,Autor.GERENTE)
        assertEquals(2, falasDoGerente(s)); assertTrue(podeEnviar(s,3,"pergunta")); assertFalse(podeEnviar(s,2,"pergunta")); assertFalse(podeEnviar(s,3," "))
    }
    @Test fun soAvaliaDepoisDeUmaFala() {
        assertFalse(podeAvaliar(sessao())); assertTrue(podeAvaliar(sessao(Autor.GERENTE)))
    }
    @Test fun sessaoSoPertenceAoCasoComMesmoId() {
        val atual = sessao()
        assertTrue(contraprova.sessaoConversaPertenceAoCaso("c", atual))
        assertFalse(contraprova.sessaoConversaPertenceAoCaso("outro-caso", atual))
    }
}
