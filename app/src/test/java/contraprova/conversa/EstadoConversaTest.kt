package contraprova.conversa

import contraprova.caso.*
import org.junit.Assert.*
import org.junit.Test

class EstadoConversaTest {
    private fun sessao(vararg autores: Autor) =
        SessaoConversa(
            "s",
            "c",
            mensagens =
                autores.mapIndexed { i, a ->
                    Mensagem(i.toString(), a, "x", i.toLong())
                },
            criadaEm = 0,
            atualizadaEm = 0,
        )

    private fun casoComFatos(vararg fatos: FatoOculto) =
        Caso(
            id = "c",
            empresa =
                Empresa(
                    "Fictícia",
                    "Fictícia LTDA",
                    "serviços",
                    "Cidade/BR",
                    2000,
                    5,
                    "História",
                ),
            nivel = Nivel.INICIANTE,
            incomum = false,
            pedido = Pedido("Capital de giro", 300_000, 24, "Reforço de caixa", 3),
            dre = Dre("2025", 10_000, 0, 10_000, 5_000, 2_000, 3_000, 0, 0, 3_000),
            balanco = Balanco("2025", 1, 1, 2, 1, 0, 1, 2, 62, 20, 0),
            fluxo = FluxoCaixa("2025", 3_000, 1_000, 1_500),
            dividas = emptyList(),
            garantias = emptyList(),
            documentosFaltantes = emptyList(),
            fatosOcultos = fatos.toList(),
            criadoEm = 1,
        )

    @Test fun contaFalasEAplicaLimite() {
        val s = sessao(Autor.GERENTE, Autor.CLIENTE, Autor.GERENTE)
        assertEquals(2, falasDoGerente(s))
        assertTrue(podeEnviar(s, 3, "pergunta"))
        assertFalse(podeEnviar(s, 2, "pergunta"))
        assertFalse(podeEnviar(s, 3, " "))
    }

    @Test fun soAvaliaDepoisDeUmaFala() {
        assertFalse(podeAvaliar(sessao()))
        assertTrue(podeAvaliar(sessao(Autor.GERENTE)))
    }

    @Test fun sessaoSoPertenceAoCasoComMesmoId() {
        val atual = sessao()
        assertTrue(contraprova.sessaoConversaPertenceAoCaso("c", atual))
        assertFalse(contraprova.sessaoConversaPertenceAoCaso("outro-caso", atual))
    }

    @Test fun iniciaisPersonaExtraiIniciaisComFallback() {
        assertEquals("RA", iniciaisPersona("Roberto Almeida"))
        assertEquals("MS", iniciaisPersona("Maria Clara Souza"))
        assertEquals("AN", iniciaisPersona("Ana"))
        assertEquals("CL", iniciaisPersona(null))
        assertEquals("CL", iniciaisPersona("   "))
    }

    @Test fun formatarHumorCapitalizaCorretamente() {
        assertEquals("Desconfiado", formatarHumor("desconfiado"))
        assertEquals("Neutro", formatarHumor("  "))
        assertEquals("Receptivo", formatarHumor("Receptivo"))
    }

    @Test fun resolverFatosReveladosRetornaSomenteFatosJaDesbloqueados() {
        val f1 = FatoOculto("f1", "Atraso da Rede Regional", "atraso", "alto")
        val f2 = FatoOculto("f2", "Fato ainda oculto", "concentracao", "alto")
        val f3 = FatoOculto("f3", "Recebimento em 62 dias", "prazo", "medio")
        val caso = casoComFatos(f1, f2, f3)

        val revelados = resolverFatosRevelados(caso, listOf("f3", "desconhecido", "f1", "f3"))
        assertEquals(listOf(f3, f1), revelados)
        assertFalse(revelados.any { it.id == "f2" })
        assertTrue(resolverFatosRevelados(caso, emptyList()).isEmpty())
    }

    @Test fun ultimoIndiceRolagemConversaCalculaAlvo() {
        assertNull(ultimoIndiceRolagemConversa(0))
        assertEquals(0, ultimoIndiceRolagemConversa(1))
        assertEquals(4, ultimoIndiceRolagemConversa(5))
    }
}
