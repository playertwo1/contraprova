package contraprova.dados

import contraprova.ia.Papel
import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.LocalDate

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

    @Test
    fun configAntigaSemVelocidadeLeituraUsaPadrao() {
        val lida = decodificarConfig("""{"modelos":{"GERADOR":"gpt-6-luna"}}""")
        assertEquals(VELOCIDADE_LEITURA_PADRAO, lida.velocidadeLeitura, 0.0001f)
    }

    @Test
    fun velocidadesDeLeituraValidasFazemIdaEVolta() {
        VELOCIDADES_LEITURA.forEach { velocidade ->
            val config = ConfigApp(velocidadeLeitura = velocidade)
            assertEquals(config, decodificarConfig(codificarConfig(config)))
        }
    }

    @Test
    fun velocidadeDeLeituraInvalidaVoltaParaPadrao() {
        listOf("0.5", "2.0", "-1.0", "0.0", "99.0").forEach { invalida ->
            val lida = decodificarConfig("""{"velocidadeLeitura":$invalida}""")
            assertEquals(VELOCIDADE_LEITURA_PADRAO, lida.velocidadeLeitura, 0.0001f)
        }
    }

    @Test
    fun proximaVelocidadeLeituraCiclaPresetsEFormataRotulos() {
        assertEquals(1.0f, proximaVelocidadeLeitura(0.75f), 0.0001f)
        assertEquals(1.25f, proximaVelocidadeLeitura(1.0f), 0.0001f)
        assertEquals(1.5f, proximaVelocidadeLeitura(1.25f), 0.0001f)
        assertEquals(0.75f, proximaVelocidadeLeitura(1.5f), 0.0001f)
        assertEquals("0,75x", formatarVelocidadeLeitura(0.75f))
        assertEquals("1x", formatarVelocidadeLeitura(1.0f))
        assertEquals("1,25x", formatarVelocidadeLeitura(1.25f))
        assertEquals("1,5x", formatarVelocidadeLeitura(1.5f))
    }

    @Test
    fun diasProtegidosFazemIdaEVoltaENormalizamDuplicatasNaMesmaSemana() {
        val config =
            ConfigApp(
                diasProtegidosSequencia = listOf("2026-12-02", "2026-12-09"),
            )
        assertEquals(config, decodificarConfig(codificarConfig(config)))

        val lida =
            decodificarConfig(
                """{"diasProtegidosSequencia":["2026-12-10","invalida","2026-12-09","2026-12-02"]}""",
            )
        assertEquals(listOf("2026-12-02", "2026-12-09"), lida.diasProtegidosSequencia)
    }

    @Test
    fun configAntigaSemDiasProtegidosUsaListaVazia() {
        val lida = decodificarConfig("""{"modelos":{"GERADOR":"gpt-6-luna"}}""")
        assertEquals(emptyList<String>(), lida.diasProtegidosSequencia)
    }

    @Test
    fun normalizarDiasProtegidosExcluiDiasPraticadosAntesDeDeduplicarSemana() {
        // 2026-12-09 (quarta) e 2026-12-11 (sexta) pertencem à mesma semana civil (segunda 07/12..domingo 13/12)
        val normalizados =
            normalizarDiasProtegidos(
                dias = listOf("2026-12-02", "2026-12-09", "2026-12-11", "invalida"),
                diasExcluidos = setOf(LocalDate.of(2026, 12, 9)),
            )
        assertEquals(listOf("2026-12-02", "2026-12-11"), normalizados)
    }
}
