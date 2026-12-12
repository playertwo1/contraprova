package contraprova.ia

import contraprova.ui.textoErro
import org.junit.Assert.assertEquals
import org.junit.Test

class TipoErroIaTest {
    @Test fun falhaDeRedeRecebeTipoSemInternet() {
        assertEquals(TipoErroIa.SEM_INTERNET, erroRedeIa("falha de rede").tipo)
    }

    @Test fun cadaTipoTemTituloEAcaoProprios() {
        assertEquals("Sem conexão", textoErro(TipoErroIa.SEM_INTERNET).titulo)
        assertEquals("Tentar de novo", textoErro(TipoErroIa.SEM_INTERNET).acao)
        assertEquals("Sua cota de IA acabou por agora", textoErro(TipoErroIa.COTA).titulo)
        assertEquals("Entre de novo na sua conta", textoErro(TipoErroIa.AUTENTICACAO).titulo)
        assertEquals("Avaliar de novo", textoErro(TipoErroIa.AVALIACAO_INVALIDA).acao)
        assertEquals("Gerar outro", textoErro(TipoErroIa.CASO_INVALIDO).acao)
        assertEquals("Tentar de novo", textoErro(TipoErroIa.OUTRO).acao)
    }
}
