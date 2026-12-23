package contraprova.progresso

import contraprova.analise.SessaoAnalise
import contraprova.caso.*
import contraprova.conversa.AvaliacaoConversa
import contraprova.conversa.SessaoConversa
import org.junit.Assert.*
import org.junit.Test

class EstadoProgressoTest {
    private fun caso(
        id: String,
        setor: String = "Comércio",
    ) = Caso(
        id,
        Empresa(
            "Loja",
            "Loja Ltda",
            setor,
            "SP",
            2000,
            4,
            "Fictício",
        ),
        Nivel.INICIANTE,
        false,
        Pedido(
            "Giro",
            1000,
            12,
            "Estoque",
            0,
        ),
        Dre("2026", 0, 0, 0, 0, 0, 0, 0, 0, 0),
        Balanco("2026", 0, 0, 0, 0, 0, 0, 0, 0, 0, 0),
        FluxoCaixa(
            "2026",
            0,
            0,
            0,
        ),
        emptyList(),
        emptyList(),
        emptyList(),
        emptyList(),
        0,
    )

    @Test fun `caso do dia escolhe o primeiro sem sessao`() {
        val casos = listOf(caso("a"), caso("b"), caso("c"))
        assertEquals("b", escolherCasoDoDia(casos, setOf("a"), setOf("c"))?.id)
        assertNull(escolherCasoDoDia(casos, setOf("a", "b", "c"), emptySet()))
    }

    @Test fun `historico filtra por modo e setor`() {
        val casos = listOf(caso("a", "Comércio"), caso("b", "Serviços"))
        assertEquals(
            listOf("b"),
            filtrarHistorico(casos, FiltroModo.CONVERSA, emptySet(), setOf("b"), "Serviços").map {
                it.id
            },
        )
        assertEquals(
            2,
            filtrarHistorico(casos, FiltroModo.TODOS, emptySet(), emptySet(), null).size,
        )
    }

    @Test fun `texto da meta semanal`() {
        assertEquals("2 de 3 sessões", textoMetaSemanal(2))
        assertEquals("4 de 5 sessões", textoMetaSemanal(4, 5))
    }

    @Test fun `mapa de revisão antiga ou legado não corresponde à sessão`() {
        val sessao = contraprova.analise.SessaoAnalise("s", "c", criadaEm = 1, atualizadaEm = 20)
        val atual =
            MapaPontosCegos(
                "c",
                "s",
                emptyList(),
                emptyList(),
                emptyList(),
                30,
                sessaoAtualizadaEm = 20,
            )
        val antigo = atual.copy(sessaoAtualizadaEm = 19)
        val legado = atual.copy(sessaoAtualizadaEm = 0)
        assertTrue(mapaCorrespondeASessao(atual, sessao))
        assertFalse(mapaCorrespondeASessao(antigo, sessao))
        assertFalse(mapaCorrespondeASessao(legado, sessao))
    }

    @Test fun `replay mais recente sem avaliacao mantem caso elegivel para caso do dia`() {
        val avaliacao = AvaliacaoConversa(emptyList(), 70, "", emptyList(), 15)
        val sessoes = listOf(SessaoAnalise("s3", "c3", criadaEm = 1, atualizadaEm = 10))
        val conversas =
            listOf(
                // c1: conversa antiga avaliada e replay mais recente sem avaliação -> continua elegível
                SessaoConversa(
                    "v1_antiga",
                    "c1",
                    avaliacao = avaliacao,
                    criadaEm = 1,
                    atualizadaEm = 10,
                ),
                SessaoConversa("v1_replay", "c1", avaliacao = null, criadaEm = 2, atualizadaEm = 20),
                // c2: conversa antiga sem avaliação e mais recente avaliada -> concluída
                SessaoConversa("v2_antiga", "c2", avaliacao = null, criadaEm = 1, atualizadaEm = 10),
                SessaoConversa("v2_nova", "c2", avaliacao = avaliacao, criadaEm = 2, atualizadaEm = 20),
            )

        val estado = estadoParaCasoDoDia(sessoes, conversas)

        assertEquals(setOf("c3"), estado.comAnalise)
        assertEquals(setOf("c2"), estado.comConversa)
        assertEquals(
            "c1",
            escolherCasoDoDia(
                listOf(caso("c3"), caso("c2"), caso("c1")),
                estado.comAnalise,
                estado.comConversa,
            )?.id,
        )
    }
}
