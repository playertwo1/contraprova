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
        val indice = indexarHistorico(casos, EstadoDosCasos(emptySet(), setOf("b")))
        assertEquals(
            listOf("b"),
            filtrarEOrdenarHistoricoIndexado(indice, FiltroModo.CONVERSA, "Serviços").map {
                it.id
            },
        )
        assertEquals(
            2,
            filtrarEOrdenarHistoricoIndexado(indice, FiltroModo.TODOS, null).size,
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

    @Test fun `mapa continua valendo depois de concluir ou opinar e cai com nova avaliação`() {
        val avaliada = contraprova.analise.Avaliacao(emptyList(), 70, emptyList(), emptyList(), emptyList(), emptyList(), avaliadaEm = 20)
        val gravadaDepois = contraprova.analise.SessaoAnalise("s", "c", criadaEm = 1, atualizadaEm = 40, avaliacao = avaliada)
        val mapa = MapaPontosCegos("c", "s", emptyList(), emptyList(), emptyList(), 30, sessaoAtualizadaEm = 25)

        assertTrue(mapaCorrespondeASessao(mapa, gravadaDepois))
        assertFalse(mapaCorrespondeASessao(mapa.copy(sessaoAtualizadaEm = 41), gravadaDepois))
        assertFalse(mapaCorrespondeASessao(mapa, gravadaDepois.copy(avaliacao = avaliada.copy(avaliadaEm = 30))))
        assertFalse(mapaCorrespondeASessao(mapa, gravadaDepois.copy(avaliacao = null)))
    }

    @Test fun `adiar so aparece quando a data muda`() {
        val dia = 24L * 60 * 60 * 1000
        val agora = 1_700_000_000_000L
        val item = ItemRevisao("r", OrigemRevisao.PONTO_CEGO, "s:p", "texto", proximaEm = agora - dia)

        assertTrue(podeAdiar(item, agora, java.time.ZoneOffset.UTC))
        assertFalse(podeAdiar(item.copy(proximaEm = agora + 3 * dia), agora, java.time.ZoneOffset.UTC))
        assertFalse(podeAdiar(item.copy(concluido = true), agora, java.time.ZoneOffset.UTC))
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

    @Test fun `filtrarEOrdenarHistoricoIndexado busca sem diferenciar maiusculas ou acentos`() {
        val c1 = caso("c1", "Comércio", "Distribuidora Horizonte", "Horizonte Atacado S.A.")
        val c2 = caso("c2", "Serviços", "Clínica Vida Plena", "Vida Plena Saúde Ltda.")
        val c3 = caso("c3", "Indústria", "Metalúrgica Sul", "Sul Aços Industriais Ltda.")
        val indice = indexarHistorico(listOf(c1, c2, c3), EstadoDosCasos(emptySet(), emptySet()))

        assertEquals(
            listOf("c2"),
            filtrarEOrdenarHistoricoIndexado(indice, FiltroModo.TODOS, null, busca = "clinica").map { it.id },
        )
        assertEquals(
            listOf("c3"),
            filtrarEOrdenarHistoricoIndexado(indice, FiltroModo.TODOS, null, busca = "AÇOS").map { it.id },
        )
        assertEquals(
            listOf("c1"),
            filtrarEOrdenarHistoricoIndexado(indice, FiltroModo.TODOS, null, busca = "comercio").map { it.id },
        )
    }

    @Test fun `filtrarEOrdenarHistoricoIndexado ordena por mais recentes menor nota e nao praticados`() {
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
        val indice = indexarHistorico(casos, estado)

        assertEquals(
            listOf("c3", "c1", "c4", "c2"),
            filtrarEOrdenarHistoricoIndexado(
                indice,
                FiltroModo.TODOS,
                null,
                ordenacao = OrdenacaoHistorico.MAIS_RECENTES,
            ).map { it.id },
        )
        assertEquals(
            listOf("c1", "c2", "c3", "c4"),
            filtrarEOrdenarHistoricoIndexado(
                indice,
                FiltroModo.TODOS,
                null,
                ordenacao = OrdenacaoHistorico.MENOR_NOTA,
            ).map { it.id },
        )
        assertEquals(
            listOf("c4", "c3", "c1", "c2"),
            filtrarEOrdenarHistoricoIndexado(
                indice,
                FiltroModo.TODOS,
                null,
                ordenacao = OrdenacaoHistorico.NAO_PRATICADOS,
            ).map { it.id },
        )
    }

    @Test fun `menorNota cobre todas as combinacoes de notas nulas e preenchidas`() {
        assertNull(ResumoHistoricoCaso(notaAnalise = null, notaConversa = null).menorNota)
        assertEquals(72, ResumoHistoricoCaso(notaAnalise = 72, notaConversa = null).menorNota)
        assertEquals(64, ResumoHistoricoCaso(notaAnalise = null, notaConversa = 64).menorNota)
        assertEquals(54, ResumoHistoricoCaso(notaAnalise = 68, notaConversa = 54).menorNota)
        assertEquals(48, ResumoHistoricoCaso(notaAnalise = 48, notaConversa = 81).menorNota)
        assertEquals(70, ResumoHistoricoCaso(notaAnalise = 70, notaConversa = 70).menorNota)
    }

    @Test fun `filtrarEOrdenarHistoricoIndexado mantem paridade em acentos ordenacoes e empates`() {
        val casos =
            listOf(
                caso("c1", "Comércio", "Açougue São João", "São João Carnes Ltda.", criadoEm = 100),
                caso("c2", "Serviços", "Clínica Vida Plena", "Vida Plena Saúde Ltda.", criadoEm = 200),
                caso("c3", "Indústria", "Metalúrgica Sul", "Sul Aços Industriais Ltda.", criadoEm = 200),
                caso("c4", "Comércio", "Farmácia Estação", "Estação Saúde Comércio Ltda.", criadoEm = 300),
                caso("c5", "Serviços", "Logística Rápida", "Rápida Soluções Ltda.", criadoEm = 300),
                caso("c6", "Indústria", "Confecção Águia", "Águia Têxtil S.A.", criadoEm = 250),
            )
        val estado =
            EstadoDosCasos(
                comAnalise = setOf("c1", "c2", "c3", "c4"),
                comConversa = setOf("c2", "c5"),
                resumos =
                    mapOf(
                        "c1" to ResumoHistoricoCaso(notaAnalise = 60, ultimaAtividadeEm = 500),
                        "c2" to ResumoHistoricoCaso(notaAnalise = 75, notaConversa = 60, ultimaAtividadeEm = 500),
                        "c3" to ResumoHistoricoCaso(analiseEmAndamento = true, ultimaAtividadeEm = 500),
                        "c4" to ResumoHistoricoCaso(notaAnalise = 90, ultimaAtividadeEm = 450),
                        "c5" to ResumoHistoricoCaso(conversaEmAndamento = true, ultimaAtividadeEm = 450),
                    ),
            )
        val indice = indexarHistorico(casos, estado)
        val consultas = listOf("", "   ", "sao joao", "SAÚDE", "acos", "comercio", "solucoes", "inexistente")
        val setores = listOf(null, "Comércio", "Serviços", "Indústria")

        for (modo in FiltroModo.entries) {
            for (setor in setores) {
                for (consulta in consultas) {
                    for (ordenacao in OrdenacaoHistorico.entries) {
                        val esperado =
                            filtrarEOrdenarReindexando(
                                casos = casos,
                                modo = modo,
                                estado = estado,
                                setor = setor,
                                busca = consulta,
                                ordenacao = ordenacao,
                            ).map { it.id }
                        val obtido =
                            filtrarEOrdenarHistoricoIndexado(
                                indice = indice,
                                modo = modo,
                                setor = setor,
                                busca = consulta,
                                ordenacao = ordenacao,
                            ).map { it.id }
                        assertEquals(
                            "Divergencia para modo=$modo setor=$setor busca='$consulta' ordenacao=$ordenacao",
                            esperado,
                            obtido,
                        )
                    }
                }
            }
        }

        // Verifica explicitamente ordenacao por menor nota com nulos no fim e desempate estavel por ultimaAtividadeEm
        val porMenorNota =
            filtrarEOrdenarHistoricoIndexado(
                indice = indice,
                modo = FiltroModo.TODOS,
                setor = null,
                busca = "",
                ordenacao = OrdenacaoHistorico.MENOR_NOTA,
            ).map { it.id }
        assertEquals(listOf("c1", "c2", "c4", "c3", "c5", "c6"), porMenorNota)
    }

    @Test fun `benchmark filtrarEOrdenarHistoricoIndexado em mil casos com diacriticos`() {
        val setores = listOf("Comércio", "Serviços", "Indústria", "Agronegócio", "Logística", "Saúde")
        val prefixos =
            listOf(
                "Açougue",
                "Clínica",
                "Farmácia",
                "Metalúrgica",
                "Distribuidora",
                "Panificação",
                "Confecção",
                "Logística",
            )
        val sufixos =
            listOf(
                "São João",
                "Estação Central",
                "Horizonte Ágil",
                "Soluções Rápidas",
                "Aços do Sul",
                "Saúde Plena",
                "União",
                "Progresso",
            )

        val casos =
            (0 until 1_000).map { i ->
                val setor = setores[i % setores.size]
                val nome = "${prefixos[i % prefixos.size]} ${sufixos[(i / prefixos.size) % sufixos.size]} #$i"
                val razao = "$nome Participações & Comércio Ltda."
                caso(
                    id = "c-$i",
                    setor = setor,
                    nomeFantasia = nome,
                    razaoSocial = razao,
                    criadoEm = 1_000L + (i % 200),
                )
            }
        val comAnalise = casos.filterIndexed { i, _ -> i % 3 != 0 }.map { it.id }.toSet()
        val comConversa = casos.filterIndexed { i, _ -> i % 2 == 0 }.map { it.id }.toSet()
        val resumos =
            casos
                .mapIndexedNotNull { i, c ->
                    when (i % 5) {
                        0 -> null
                        1 ->
                            c.id to
                                ResumoHistoricoCaso(
                                    notaAnalise = 40 + (i % 60),
                                    notaConversa = 35 + ((i * 7) % 65),
                                    ultimaAtividadeEm = 5_000L + (i % 150),
                                )
                        2 ->
                            c.id to
                                ResumoHistoricoCaso(
                                    notaAnalise = 50 + (i % 50),
                                    conversaEmAndamento = true,
                                    ultimaAtividadeEm = 5_000L + (i % 150),
                                )
                        3 ->
                            c.id to
                                ResumoHistoricoCaso(
                                    notaConversa = 45 + (i % 55),
                                    analiseEmAndamento = true,
                                    ultimaAtividadeEm = 5_000L + (i % 150),
                                )
                        else ->
                            c.id to
                                ResumoHistoricoCaso(
                                    analiseEmAndamento = true,
                                    ultimaAtividadeEm = 5_000L + (i % 150),
                                )
                    }
                }.toMap()
        val estado = EstadoDosCasos(comAnalise = comAnalise, comConversa = comConversa, resumos = resumos)
        val indice = indexarHistorico(casos, estado)

        val consultas =
            listOf(
                "a",
                "ac",
                "aco",
                "acou",
                "acoug",
                "acougu",
                "acougue",
                "acougue ",
                "acougue s",
                "acougue sa",
                "acougue sao",
                "c",
                "cl",
                "cli",
                "clin",
                "clini",
                "clinic",
                "clinica",
                "saude",
                "solucoes",
            )

        // Warmup JVM JIT
        repeat(5) {
            for (q in consultas) {
                filtrarEOrdenarReindexando(
                    casos = casos,
                    modo = FiltroModo.TODOS,
                    estado = estado,
                    setor = null,
                    busca = q,
                    ordenacao = OrdenacaoHistorico.MENOR_NOTA,
                )
                filtrarEOrdenarHistoricoIndexado(
                    indice = indice,
                    modo = FiltroModo.TODOS,
                    setor = null,
                    busca = q,
                    ordenacao = OrdenacaoHistorico.MENOR_NOTA,
                )
            }
        }

        val temposBrutoNs = LongArray(consultas.size)
        val temposIndexadoNs = LongArray(consultas.size)

        consultas.forEachIndexed { idx, q ->
            val t0 = System.nanoTime()
            val bruto =
                filtrarEOrdenarReindexando(
                    casos = casos,
                    modo = FiltroModo.TODOS,
                    estado = estado,
                    setor = null,
                    busca = q,
                    ordenacao = OrdenacaoHistorico.MENOR_NOTA,
                )
            temposBrutoNs[idx] = System.nanoTime() - t0

            val t1 = System.nanoTime()
            val indexado =
                filtrarEOrdenarHistoricoIndexado(
                    indice = indice,
                    modo = FiltroModo.TODOS,
                    setor = null,
                    busca = q,
                    ordenacao = OrdenacaoHistorico.MENOR_NOTA,
                )
            temposIndexadoNs[idx] = System.nanoTime() - t1

            assertEquals(bruto.map { it.id }, indexado.map { it.id })
        }

        val medianaBrutoMs = medianaMs(temposBrutoNs)
        val medianaIndexadoMs = medianaMs(temposIndexadoNs)
        println(
            "BENCHMARK_HISTORICO: bruto_mediana_ms=${"%.3f".format(medianaBrutoMs)} " +
                "indexado_mediana_ms=${"%.3f".format(medianaIndexadoMs)}",
        )
        assertTrue(
            "Esperado indexado (${"%.3f".format(medianaIndexadoMs)} ms) mais rapido que bruto (${"%.3f".format(medianaBrutoMs)} ms)",
            medianaIndexadoMs < medianaBrutoMs,
        )
    }

    private fun filtrarEOrdenarReindexando(
        casos: List<Caso>,
        modo: FiltroModo,
        estado: EstadoDosCasos,
        setor: String?,
        busca: String = "",
        ordenacao: OrdenacaoHistorico = OrdenacaoHistorico.MAIS_RECENTES,
    ): List<Caso> =
        filtrarEOrdenarHistoricoIndexado(
            indice = indexarHistorico(casos, estado),
            modo = modo,
            setor = setor,
            busca = busca,
            ordenacao = ordenacao,
        )

    private fun medianaMs(temposNs: LongArray): Double {
        val ordenados = temposNs.sortedArray()
        val meio = ordenados.size / 2
        val ns =
            if (ordenados.size % 2 == 0) {
                (ordenados[meio - 1] + ordenados[meio]) / 2.0
            } else {
                ordenados[meio].toDouble()
            }
        return ns / 1_000_000.0
    }
}
