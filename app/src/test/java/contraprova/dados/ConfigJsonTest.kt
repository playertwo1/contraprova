package contraprova.dados

import contraprova.ia.Papel
import org.junit.Assert.assertEquals
import org.junit.Test

class ConfigJsonTest {
    @Test
    fun idaEVolta() {
        val config = ConfigApp(modelos = MODELOS_PADRAO + (Papel.AVALIADOR to "gpt-6-luna"))
        assertEquals(config, decodificarConfig(codificarConfig(config)))
    }

    @Test
    fun textoAusenteDevolvePadrao() {
        assertEquals(ConfigApp(), decodificarConfig(null))
    }

    @Test
    fun papelAusenteRecebePadrao() {
        val lida = decodificarConfig("""{"modelos":{"GERADOR":"gpt-6-luna"}}""")
        assertEquals("gpt-6-luna", lida.modelos[Papel.GERADOR])
        Papel.entries.filter { it != Papel.GERADOR }.forEach {
            assertEquals(MODELOS_PADRAO[it], lida.modelos[it])
        }
    }

    @Test
    fun objetoVazioDevolvePadrao() {
        assertEquals(ConfigApp(), decodificarConfig("{}"))
    }

    @Test
    fun jsonCorrompidoDevolvePadrao() {
        assertEquals(ConfigApp(), decodificarConfig("{nao eh json"))
        assertEquals(ConfigApp(), decodificarConfig("[]"))
        assertEquals(ConfigApp(), decodificarConfig("""{"modelos":{"DESCONHECIDO":"x"}}"""))
        assertEquals(ConfigApp(), decodificarConfig(""))
    }

    @Test
    fun campoDesconhecidoEIgnorado() {
        val lida = decodificarConfig("""{"modelos":{"PERSONA":"x"},"futuro":1}""")
        assertEquals("x", lida.modelos[Papel.PERSONA])
    }

    @Test fun configAntigaUsaTemaSistema() {
        assertEquals(
            ModoTema.SISTEMA,
            decodificarConfig("""{"modelos":{"GERADOR":"x"}}""").modoTema,
        )
    }
}
