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

    @Test
    fun esforcosEProvedoresFazemIdaEVolta() {
        val config =
            ConfigApp(
                esforcos = ESFORCOS_PADRAO + (Papel.AVALIADOR to EsforcoRaciocinio.MUITO_ALTO),
                provedores = PROVEDORES_PADRAO + (Papel.PERSONA to TipoProvedorIa.GEMINI),
            )
        assertEquals(config, decodificarConfig(codificarConfig(config)))
    }

    @Test
    fun configAntigaSemEsforcosEProvedoresUsaPadroes() {
        val lida = decodificarConfig("""{"modelos":{"GERADOR":"gpt-6-luna"},"modoTema":"ESCURO"}""")
        assertEquals(ESFORCOS_PADRAO, lida.esforcos)
        assertEquals(PROVEDORES_PADRAO, lida.provedores)
        assertEquals(EsforcoRaciocinio.MEDIO, lida.esforcos[Papel.GERADOR])
        assertEquals(TipoProvedorIa.OPENAI, lida.provedores[Papel.GERADOR])
        assertEquals(ModoTema.ESCURO, lida.modoTema)
    }

    @Test
    fun esforcoEProvedorParciaisRecebemPadraoDoPapelAusente() {
        val lida =
            decodificarConfig(
                """{"esforcos":{"PERSONA":"ALTO"},"provedores":{"AVALIADOR":"GEMINI"}}""",
            )
        assertEquals(EsforcoRaciocinio.ALTO, lida.esforcos[Papel.PERSONA])
        assertEquals(EsforcoRaciocinio.MEDIO, lida.esforcos[Papel.GERADOR])
        assertEquals(TipoProvedorIa.GEMINI, lida.provedores[Papel.AVALIADOR])
        assertEquals(TipoProvedorIa.OPENAI, lida.provedores[Papel.GERADOR])
    }

    @Test fun configAntigaUsaTemaSistema() {
        assertEquals(
            ModoTema.SISTEMA,
            decodificarConfig("""{"modelos":{"GERADOR":"x"}}""").modoTema,
        )
    }

    @Test
    fun configAntigaSemCamposDeLembreteUsaPadroesSeguros() {
        val lida = decodificarConfig("""{"modelos":{"GERADOR":"gpt-6-luna"},"modoTema":"CLARO"}""")
        assertEquals(false, lida.lembretesAtivos)
        assertEquals(19, lida.lembreteHora)
        assertEquals(0, lida.lembreteMinuto)
        assertEquals(1, lida.lembreteMinimoRevisoes)
        assertEquals(true, lida.lembreteMetaSemanal)
    }

    @Test
    fun preferenciasDeLembreteFazemIdaEVolta() {
        val config =
            ConfigApp(
                lembretesAtivos = true,
                lembreteHora = 21,
                lembreteMinuto = 30,
                lembreteMinimoRevisoes = 5,
                lembreteMetaSemanal = false,
            )
        assertEquals(config, decodificarConfig(codificarConfig(config)))
    }

    @Test
    fun preferenciasDeLembreteForaDaFaixaSaoLimitadas() {
        val lida =
            decodificarConfig(
                """{"lembretesAtivos":true,"lembreteHora":30,"lembreteMinuto":-5,"lembreteMinimoRevisoes":0,"lembreteMetaSemanal":false}""",
            )
        assertEquals(true, lida.lembretesAtivos)
        assertEquals(23, lida.lembreteHora)
        assertEquals(0, lida.lembreteMinuto)
        assertEquals(1, lida.lembreteMinimoRevisoes)
        assertEquals(false, lida.lembreteMetaSemanal)
    }
}
