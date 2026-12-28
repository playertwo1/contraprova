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

    @Test fun podeEnviarEmModoEdicaoPermiteMesmoComSessaoFechadaOuNoLimite() {
        val encerrada =
            sessao(Autor.GERENTE, Autor.CLIENTE).copy(encerramento = "Objetivo alcançado")
        assertFalse(podeEnviar(encerrada, 12, "Nova fala"))
        assertTrue(podeEnviar(encerrada, 12, "Nova fala", editando = true))

        val noLimite = sessao(Autor.GERENTE, Autor.CLIENTE, Autor.GERENTE, Autor.CLIENTE)
        assertFalse(podeEnviar(noLimite, 2, "Nova fala"))
        assertTrue(podeEnviar(noLimite, 2, "Nova fala", editando = true))

        val avaliada =
            noLimite.copy(
                avaliacao = AvaliacaoConversa(emptyList(), 80, "Resumo", emptyList(), 10L),
            )
        assertFalse(podeEnviar(avaliada, 2, "Nova fala", editando = true))
    }

    @Test fun contextoEdicaoMensagemCalculaNumeroFalaETurnosSeguintes() {
        val s =
            SessaoConversa(
                "s",
                "c",
                mensagens =
                    listOf(
                        Mensagem("g1", Autor.GERENTE, "Fala 1", 1),
                        Mensagem("c1", Autor.CLIENTE, "Resp 1", 2),
                        Mensagem("g2", Autor.GERENTE, "Fala 2", 3),
                        Mensagem("c2", Autor.CLIENTE, "Resp 2", 4),
                        Mensagem("g3", Autor.GERENTE, "Fala 3", 5),
                        Mensagem("c3", Autor.CLIENTE, "Resp 3", 6),
                    ),
                criadaEm = 0,
                atualizadaEm = 6,
            )
        val ctx1 = contextoEdicaoMensagem(s, "g1")!!
        assertEquals(1, ctx1.numeroFala)
        assertEquals(2, ctx1.turnosSeguintesDescartados)
        assertEquals("Fala 1", ctx1.textoOriginal)

        val ctx3 = contextoEdicaoMensagem(s, "g3")!!
        assertEquals(3, ctx3.numeroFala)
        assertEquals(0, ctx3.turnosSeguintesDescartados)

        assertNull(contextoEdicaoMensagem(s, "c1"))
        assertNull(contextoEdicaoMensagem(s, "inexistente"))
    }

    @Test fun retrocederAntesDeTruncaRecalculaFatosRestauraHumorELimpaEncerramento() {
        val s =
            SessaoConversa(
                "s",
                "c",
                mensagens =
                    listOf(
                        Mensagem("g1", Autor.GERENTE, "Fala 1", 1),
                        Mensagem("c1", Autor.CLIENTE, "Resp 1", 2, fatosRevelados = listOf("f1"), humor = "cauteloso"),
                        Mensagem("g2", Autor.GERENTE, "Fala 2", 3),
                        Mensagem("c2", Autor.CLIENTE, "Resp 2", 4, fatosRevelados = listOf("f2"), humor = "irritado"),
                    ),
                fatosRevelados = listOf("f1", "f2"),
                humor = "irritado",
                encerramento = "Cliente encerrou",
                criadaEm = 0,
                atualizadaEm = 4,
            )
        val retrocedidaG2 = retrocederAntesDe(s, "g2")!!
        assertEquals(listOf("g1", "c1"), retrocedidaG2.mensagens.map { it.id })
        assertEquals(listOf("f1"), retrocedidaG2.fatosRevelados)
        assertEquals("cauteloso", retrocedidaG2.humor)
        assertNull(retrocedidaG2.encerramento)

        // Sessao legada sem humor na mensagem do cliente cai para "neutro".
        val legada =
            s.copy(
                mensagens =
                    listOf(
                        Mensagem("g1", Autor.GERENTE, "Fala 1", 1),
                        Mensagem("c1", Autor.CLIENTE, "Resp 1", 2, fatosRevelados = listOf("f1"), humor = null),
                        Mensagem("g2", Autor.GERENTE, "Fala 2", 3),
                    ),
            )
        val retrocedidaLegada = retrocederAntesDe(legada, "g2")!!
        assertEquals("neutro", retrocedidaLegada.humor)
    }
}
