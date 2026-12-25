package contraprova.progresso

import contraprova.analise.ArquivoSessoes
import contraprova.analise.Avaliacao
import contraprova.analise.SessaoAnalise
import contraprova.caso.*
import contraprova.conversa.ArquivoConversas
import contraprova.conversa.AvaliacaoConversa
import contraprova.conversa.SessaoConversa
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Test

class EstadoProgressoTest {
    private fun caso(
        id: String,
        setor: String = "Comércio",
        nomeFantasia: String = "Loja",
        razaoSocial: String = "$nomeFantasia Ltda",
        criadoEm: Long = 0,
    ) = Caso(
        id,
        Empresa(
            nomeFantasia,
            razaoSocial,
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
        criadoEm,
    )

    private fun avaliacaoAnalise(
        total: Int,
        em: Long = 10,
    ) = Avaliacao(emptyList(), total, emptyList(), emptyList(), emptyList(), emptyList(), em)

    private fun avaliacaoConversa(
        total: Int,
        em: Long = 10,
    ) = AvaliacaoConversa(emptyList(), total, "", emptyList(), em)

    private fun arquivoSessoes(lista: List<SessaoAnalise>) =
        object : ArquivoSessoes {
            override suspend fun salvar(sessao: SessaoAnalise) = Unit

            override suspend fun buscar(id: String): SessaoAnalise? = lista.firstOrNull { it.id == id }

            override suspend fun listar(): List<SessaoAnalise> = lista

            override suspend fun doCaso(casoId: String): SessaoAnalise? = lista.filter { it.casoId == casoId }.maxByOrNull { it.atualizadaEm }
        }

    private fun arquivoConversas(lista: List<SessaoConversa>) =
        object : ArquivoConversas {
            override suspend fun salvar(sessao: SessaoConversa) = Unit

            override suspend fun buscar(id: String): SessaoConversa? = lista.firstOrNull { it.id == id }

            override suspend fun listar(): List<SessaoConversa> = lista

            override suspend fun doCaso(casoId: String): SessaoConversa? = lista.filter { it.casoId == casoId }.maxByOrNull { it.atualizadaEm }
        }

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

    @Test fun `carregarEstadoDosCasos agrega notas mais recentes e trata replay sem avaliacao`() =
        runBlocking {
            val sessoes =
                listOf(
                    // c1: duas análises; mais recente (atualizadaEm = 30) tem nota 68
                    SessaoAnalise("a1_old", "c1", avaliacao = avaliacaoAnalise(40), criadaEm = 1, atualizadaEm = 10),
                    SessaoAnalise("a1_new", "c1", avaliacao = avaliacaoAnalise(68), criadaEm = 2, atualizadaEm = 30),
                    // c2: análise antiga avaliada, mas replay mais recente sem avaliação -> em andamento sem nota
                    SessaoAnalise("a2_old", "c2", avaliacao = avaliacaoAnalise(90), criadaEm = 1, atualizadaEm = 15),
                    SessaoAnalise("a2_replay", "c2", avaliacao = null, criadaEm = 2, atualizadaEm = 25),
                )
            val conversas =
                listOf(
                    SessaoConversa("v1_new", "c1", avaliacao = avaliacaoConversa(54), criadaEm = 1, atualizadaEm = 40),
                    SessaoConversa("v2_old", "c2", avaliacao = avaliacaoConversa(80), criadaEm = 1, atualizadaEm = 10),
                    SessaoConversa("v2_replay", "c2", avaliacao = null, criadaEm = 2, atualizadaEm = 35),
                )

            val estado = carregarEstadoDosCasos(arquivoSessoes(sessoes), arquivoConversas(conversas))

            assertEquals(setOf("c1", "c2"), estado.comAnalise)
            assertEquals(setOf("c1", "c2"), estado.comConversa)

            val r1 = estado.resumos["c1"]
            assertNotNull(r1)
            assertEquals(68, r1?.notaAnalise)
            assertEquals(54, r1?.notaConversa)
            assertEquals(54, r1?.menorNota)
            assertEquals(false, r1?.analiseEmAndamento)
            assertEquals(false, r1?.conversaEmAndamento)
            assertEquals(40L, r1?.ultimaAtividadeEm)

            val r2 = estado.resumos["c2"]
            assertNotNull(r2)
            assertNull(r2?.notaAnalise)
            assertNull(r2?.notaConversa)
            assertNull(r2?.menorNota)
            assertEquals(true, r2?.analiseEmAndamento)
            assertEquals(true, r2?.conversaEmAndamento)
            assertEquals(35L, r2?.ultimaAtividadeEm)
        }

    @Test fun `filtrarEOrdenarHistorico busca sem diferenciar maiusculas ou acentos`() {
        val c1 = caso("c1", "Comércio", "Distribuidora Horizonte", "Horizonte Atacado S.A.")
        val c2 = caso("c2", "Serviços", "Clínica Vida Plena", "Vida Plena Saúde Ltda.")
        val c3 = caso("c3", "Indústria", "Metalúrgica Sul", "Sul Aços Industriais Ltda.")
        val casos = listOf(c1, c2, c3)
        val estado = EstadoDosCasos(emptySet(), emptySet())

        assertEquals(
            listOf("c2"),
            filtrarEOrdenarHistorico(casos, FiltroModo.TODOS, estado, null, busca = "clinica").map { it.id },
        )
        assertEquals(
            listOf("c3"),
            filtrarEOrdenarHistorico(casos, FiltroModo.TODOS, estado, null, busca = "AÇOS").map { it.id },
        )
        assertEquals(
            listOf("c1"),
            filtrarEOrdenarHistorico(casos, FiltroModo.TODOS, estado, null, busca = "comercio").map { it.id },
        )
    }

    @Test fun `filtrarEOrdenarHistorico ordena por mais recentes menor nota e nao praticados`() {
        val c1 = caso("c1", "Comércio", "Distribuidora Horizonte", criadoEm = 100)
        val c2 = caso("c2", "Serviços", "Clínica Vida Plena", criadoEm = 200)
        val c3 = caso("c3", "Indústria", "Metalúrgica Sul", criadoEm = 300)
        val c4 = caso("c4", "Comércio", "Padaria São Bento", criadoEm = 400)
        val casos = listOf(c1, c2, c3, c4)
        val estado =
            EstadoDosCasos(
                comAnalise = setOf("c1", "c2", "c3"),
                comConversa = setOf("c1", "c2"),
                resumos =
                    mapOf(
                        "c1" to ResumoHistoricoCaso(notaAnalise = 68, notaConversa = 54, ultimaAtividadeEm = 500),
                        "c2" to
                            ResumoHistoricoCaso(
                                notaAnalise = 58,
                                conversaEmAndamento = true,
                                ultimaAtividadeEm = 250,
                            ),
                        "c3" to ResumoHistoricoCaso(notaAnalise = 86, ultimaAtividadeEm = 600),
                    ),
            )

        assertEquals(
            listOf("c3", "c1", "c4", "c2"),
            filtrarEOrdenarHistorico(
                casos,
                FiltroModo.TODOS,
                estado,
                null,
                ordenacao = OrdenacaoHistorico.MAIS_RECENTES,
            ).map { it.id },
        )
        assertEquals(
            listOf("c1", "c2", "c3", "c4"),
            filtrarEOrdenarHistorico(
                casos,
                FiltroModo.TODOS,
                estado,
                null,
                ordenacao = OrdenacaoHistorico.MENOR_NOTA,
            ).map { it.id },
        )
        assertEquals(
            listOf("c4", "c3", "c1", "c2"),
            filtrarEOrdenarHistorico(
                casos,
                FiltroModo.TODOS,
                estado,
                null,
                ordenacao = OrdenacaoHistorico.NAO_PRATICADOS,
            ).map { it.id },
        )
    }
}
