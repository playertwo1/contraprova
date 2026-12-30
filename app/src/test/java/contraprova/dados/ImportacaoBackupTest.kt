package contraprova.dados

import contraprova.analise.ArquivoSessoes
import contraprova.analise.Avaliacao
import contraprova.analise.SessaoAnalise
import contraprova.caso.ArquivoCasos
import contraprova.caso.Caso
import contraprova.caso.MarcasCaso
import contraprova.conversa.ArquivoConversas
import contraprova.conversa.AvaliacaoConversa
import contraprova.conversa.SessaoConversa
import contraprova.progresso.ArquivoProgresso
import contraprova.progresso.CicloProgresso
import contraprova.progresso.EntradaDiario
import contraprova.progresso.ItemRevisao
import contraprova.progresso.MapaPontosCegos
import contraprova.progresso.MapeadorPontosCegos
import contraprova.progresso.OrigemRevisao
import contraprova.progresso.PontoChave
import contraprova.progresso.RespostaRevisao
import contraprova.progresso.ServicoProgressoPadrao
import contraprova.progresso.TrechoAtivo
import contraprova.progresso.alternarSuspensao
import contraprova.progresso.responder
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Test
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId

class ImportacaoBackupTest {
    private fun resumo(
        plano: PlanoImportacao,
        tipo: String,
    ) = plano.resumos.first { it.tipo == tipo }

    private fun recusa(
        recebido: DadosBackup,
        atual: DadosBackup = DadosBackup(),
    ): String {
        try {
            planejarImportacao(recebido, atual)
            fail("deveria recusar")
        } catch (
            e: IllegalArgumentException,
        ) {
            return e.message!!
        }
        throw AssertionError()
    }

    @Test fun registrosNovosEntramEIguaisSaoContados() {
        val atual = DadosBackup(casos = listOf(casoFicticio("c1")))
        val recebido =
            DadosBackup(
                casos = listOf(casoFicticio("c1"), casoFicticio("c2")),
                analises = listOf(analiseFicticia("a1", "c2")),
            )
        val plano = planejarImportacao(recebido, atual)
        assertEquals(
            ResumoImportacao("Caso", novos = 1, substituidos = 0, mantidos = 0, iguais = 1),
            resumo(plano, "Caso"),
        )
        assertEquals(1, resumo(plano, "Análise").novos)
        assertEquals(listOf("c1", "c2"), plano.pacote.casos.map { it.id })
        assertTrue(plano.conflitos.isEmpty())
        assertTrue(plano.temMudancas)
    }

    @Test fun emConflitoVenceASessaoMaisRecente() {
        val atual =
            DadosBackup(
                casos = listOf(casoFicticio("c1")),
                analises =
                    listOf(
                        analiseFicticia("a1", "c1", atualizadaEm = 10),
                        analiseFicticia("a2", "c1", atualizadaEm = 50),
                    ),
            )
        val recebido =
            DadosBackup(
                casos = listOf(casoFicticio("c1")),
                analises =
                    listOf(
                        analiseFicticia("a1", "c1", atualizadaEm = 20),
                        analiseFicticia("a2", "c1", atualizadaEm = 40),
                    ),
            )
        val plano = planejarImportacao(recebido, atual)
        assertEquals(
            20L,
            plano.pacote.analises
                .first { it.id == "a1" }
                .atualizadaEm,
        )
        assertEquals(
            50L,
            plano.pacote.analises
                .first { it.id == "a2" }
                .atualizadaEm,
        )
        assertEquals(ResumoImportacao("Análise", 0, 1, 1, 0), resumo(plano, "Análise"))
        assertEquals(listOf(true, false), plano.conflitos.map { it.backupSubstitui })
    }

    @Test fun marcasDoDossieEntramEAsMaisRecentesVencem() {
        val casos = listOf(casoFicticio("c1"), casoFicticio("c2"))
        val atual = DadosBackup(casos = casos, marcas = listOf(MarcasCaso("c1", listOf("dre.ebitda"), atualizadaEm = 50)))
        val recebido =
            DadosBackup(
                casos = casos,
                marcas =
                    listOf(
                        MarcasCaso("c1", listOf("dre.receitaLiquida"), atualizadaEm = 40),
                        MarcasCaso("c2", listOf("pedido.valor"), atualizadaEm = 10),
                    ),
            )

        val plano = planejarImportacao(lerBackup(montarBackup(recebido)), atual)

        assertEquals(listOf(listOf("dre.ebitda"), listOf("pedido.valor")), plano.pacote.marcas.map { it.numeros })
        assertEquals(ResumoImportacao("Marcas", 1, 0, 1, 0), resumo(plano, "Marcas"))
    }

    @Test fun marcaDeCasoInexistenteRecusaOBackup() {
        val erro =
            assertThrows(IllegalArgumentException::class.java) {
                planejarImportacao(DadosBackup(marcas = listOf(MarcasCaso("sumiu", listOf("pedido.valor")))), DadosBackup())
            }
        assertTrue(erro.message.orEmpty().contains("marca(s)"))
    }

    @Test fun backupSemASecaoDeMarcasContinuaValido() {
        val semMarcas = montarBackup(DadosBackup()).replace(Regex(""",\s*"marcas": \[\s*]"""), "")
        assertFalse(semMarcas.contains("marcas"))
        assertTrue(lerBackup(semMarcas).marcas.isEmpty())
    }

    @Test fun empateMantemORegistroAtual() {
        val atual =
            DadosBackup(
                casos = listOf(casoFicticio("c1")),
                analises =
                    listOf(
                        analiseFicticia("a1", "c1", 10).copy(etapa = contraprova.analise.Etapa.DECISAO),
                    ),
            )
        val recebido =
            DadosBackup(
                casos = listOf(casoFicticio("c1")),
                analises = listOf(analiseFicticia("a1", "c1", 10)),
            )
        val plano = planejarImportacao(recebido, atual)
        assertEquals(
            contraprova.analise.Etapa.DECISAO,
            plano.pacote.analises
                .single()
                .etapa,
        )
        assertEquals(1, resumo(plano, "Análise").mantidos)
    }

    @Test fun casoMarcadoComoFracoDepoisEhMaisRecente() {
        val fraco = casoFicticio("c1").copy(fraco = contraprova.caso.MotivoFraco("motivo", 99))
        val plano =
            planejarImportacao(
                DadosBackup(casos = listOf(fraco)),
                DadosBackup(casos = listOf(casoFicticio("c1"))),
            )
        assertNotNull(
            plano.pacote.casos
                .single()
                .fraco,
        )
    }

    @Test fun mapaRevisaoEDiarioSeguemARegraDoMaisRecente() {
        val atual =
            DadosBackup(
                casos = listOf(casoFicticio("c1")),
                mapas = listOf(mapaFicticio("c1", "a1", geradoEm = 5)),
                revisoes = listOf(revisaoFicticia("r1", etapa = 2, proximaEm = 100)),
                diario = listOf(diarioFicticio("d1", criadaEm = 9, texto = "atual")),
            )
        val recebido =
            DadosBackup(
                casos = listOf(casoFicticio("c1")),
                mapas = listOf(mapaFicticio("c1", "a1", geradoEm = 8)),
                revisoes = listOf(revisaoFicticia("r1", etapa = 1, proximaEm = 500)),
                diario = listOf(diarioFicticio("d1", criadaEm = 3, texto = "backup")),
            )
        val plano = planejarImportacao(recebido, atual)
        assertEquals(
            8L,
            plano.pacote.mapas
                .single()
                .geradoEm,
        )
        assertEquals(
            2,
            plano.pacote.revisoes
                .single()
                .etapa,
        )
        assertEquals(
            "atual",
            plano.pacote.diario
                .single()
                .texto,
        )
        assertEquals(3, plano.conflitos.size)
    }

    @Test fun configuracaoSempreVemDoBackup() {
        val cfg = ConfigApp(modoTema = ModoTema.ESCURO)
        assertEquals(
            cfg,
            planejarImportacao(
                DadosBackup(configuracao = cfg),
                DadosBackup(configuracao = ConfigApp(modoTema = ModoTema.CLARO)),
            ).pacote.configuracao,
        )
    }

    @Test fun sessaoApontandoParaCasoInexistenteRecusaOBackupTodo() {
        val msg =
            recusa(
                DadosBackup(
                    casos = listOf(casoFicticio("c1")),
                    analises = listOf(analiseFicticia("a1", "fantasma")),
                ),
            )
        assertTrue(msg, msg.contains("análise") && msg.contains("Nada foi importado"))
        assertTrue(
            recusa(
                DadosBackup(conversas = listOf(conversaFicticia("v1", "fantasma"))),
            ).contains("conversa"),
        )
    }

    @Test fun mapaApontandoParaCasoInexistenteRecusaOBackup() {
        assertTrue(
            recusa(DadosBackup(mapas = listOf(mapaFicticio("fantasma", "a1")))).contains("mapa"),
        )
    }

    @Test fun revisaoDeConversaPrecisaDeMensagemExistente() {
        val orfa = revisaoFicticia("r1", OrigemRevisao.CONVERSA, referencia = "m-fantasma")
        assertTrue(
            recusa(
                DadosBackup(
                    casos = listOf(casoFicticio("c1")),
                    conversas = listOf(conversaFicticia("v1", "c1", mensagens = listOf("m1"))),
                    revisoes = listOf(orfa),
                ),
            ).contains("revisão"),
        )
        val boa = revisaoFicticia("r2", OrigemRevisao.CONVERSA, referencia = "m1")
        planejarImportacao(
            DadosBackup(
                casos = listOf(casoFicticio("c1")),
                conversas = listOf(conversaFicticia("v1", "c1", mensagens = listOf("m1"))),
                revisoes = listOf(boa),
            ),
            DadosBackup(),
        )
    }

    @Test fun relacaoPodeSerSatisfeitaPeloBancoAtual() {
        val atual = DadosBackup(casos = listOf(casoFicticio("c1")))
        val plano =
            planejarImportacao(DadosBackup(analises = listOf(analiseFicticia("a1", "c1"))), atual)
        assertEquals(1, plano.pacote.analises.size)
    }

    @Test fun relacaoQuebradaJaNoBancoAtualNaoBloqueiaBackupValido() {
        val atual = DadosBackup(analises = listOf(analiseFicticia("antiga", "sumiu")))
        val plano = planejarImportacao(DadosBackup(casos = listOf(casoFicticio("c1"))), atual)
        assertEquals(2, plano.pacote.analises.size + plano.pacote.casos.size)
    }

    @Test fun mensagemDeErroNaoRepeteConteudo() {
        val msg =
            recusa(DadosBackup(analises = listOf(analiseFicticia("segredo-id", "caso-segredo"))))
        assertFalse(msg.contains("segredo"))
    }

    @Test fun cicloEmConflitoMantemOFimMaisRecente() {
        val curto = cicloFicticio("1", inicioMs = 10, fimMs = 20)
        val longo = cicloFicticio("1", inicioMs = 10, fimMs = 40)
        val backupVence =
            planejarImportacao(
                DadosBackup(ciclos = listOf(longo)),
                DadosBackup(ciclos = listOf(curto)),
            )
        assertEquals(
            40L,
            backupVence.pacote.ciclos
                .single()
                .fimMs,
        )
        assertEquals(1, resumo(backupVence, "Ciclo").substituidos)
        val atualVence =
            planejarImportacao(
                DadosBackup(ciclos = listOf(curto)),
                DadosBackup(ciclos = listOf(longo)),
            )
        assertEquals(
            40L,
            atualVence.pacote.ciclos
                .single()
                .fimMs,
        )
        assertEquals(1, resumo(atualVence, "Ciclo").mantidos)
        val empate = cicloFicticio("1", inicioMs = 99, fimMs = 40)
        val plano =
            planejarImportacao(
                DadosBackup(ciclos = listOf(empate)),
                DadosBackup(ciclos = listOf(longo)),
            )
        assertEquals(
            10L,
            plano.pacote.ciclos
                .single()
                .inicioMs,
        )
    }

    @Test fun trechoIgualPorIdEhMantidoEFimMaiorVence() {
        val igual = trechoFicticio("a1", 1, 5)
        val base =
            DadosBackup(
                casos = listOf(casoFicticio("c1")),
                analises = listOf(analiseFicticia("a1", "c1")),
                trechos = listOf(igual),
            )
        val planoIgual = planejarImportacao(DadosBackup(trechos = listOf(igual)), base)
        assertEquals(ResumoImportacao("Trecho", 0, 0, 0, 1), resumo(planoIgual, "Trecho"))
        assertEquals(igual, planoIgual.pacote.trechos.single())
        assertTrue(planoIgual.conflitos.none { it.tipo == "Trecho" })
        val curto = trechoFicticio("a1", 1, 5)
        val longo = trechoFicticio("a1", 1, 9)
        val backupVence =
            planejarImportacao(
                base.copy(trechos = listOf(longo)),
                base.copy(trechos = listOf(curto)),
            )
        assertEquals(
            9L,
            backupVence.pacote.trechos
                .single()
                .fimMs,
        )
        val atualVence =
            planejarImportacao(
                base.copy(trechos = listOf(curto)),
                base.copy(trechos = listOf(longo)),
            )
        assertEquals(
            9L,
            atualVence.pacote.trechos
                .single()
                .fimMs,
        )
        assertEquals(1, resumo(atualVence, "Trecho").mantidos)
    }

    @Test fun backupSemCiclosNemTrechosMantemOsDoBanco() {
        val ciclo = cicloFicticio("1", 10, 20)
        val trecho = trechoFicticio("a1", 1, 2)
        val atual =
            DadosBackup(
                casos = listOf(casoFicticio("c1")),
                analises = listOf(analiseFicticia("a1", "c1")),
                ciclos = listOf(ciclo),
                trechos = listOf(trecho),
            )
        val plano = planejarImportacao(DadosBackup(), atual)
        assertEquals(listOf(ciclo), plano.pacote.ciclos)
        assertEquals(listOf(trecho), plano.pacote.trechos)
        assertEquals(0, resumo(plano, "Ciclo").novos + resumo(plano, "Trecho").novos)
    }

    private val referencias = setOf("ref-01", "ref-02")

    @Test fun backupDaVersaoTresSemExerciciosPreservaOsLocais() {
        val atual = DadosBackup(exerciciosRapidos = listOf(exercicioFicticio("e1", 7)))
        val v3 = """{"formato":"contraprova-backup","versao":3,"casos":[],"analises":[],"conversas":[],"mapas":[],"revisoes":[],"diario":[],"ciclos":[],"trechos":[],"configuracao":{}}"""
        val plano = planejarImportacao(lerBackup(v3), atual, referencias)
        assertEquals(atual.exerciciosRapidos, plano.pacote.exerciciosRapidos)
        assertEquals(
            ResumoImportacao("Exercício rápido", 0, 0, 0, 0),
            resumo(plano, "Exercício rápido"),
        )
    }

    @Test fun exercicioMaisRecenteVenceEImportarDuasVezesNaoMudaNada() {
        val atual =
            DadosBackup(
                exerciciosRapidos =
                    listOf(
                        exercicioFicticio("e1", 10),
                        exercicioFicticio("e2", 50),
                    ),
            )
        val recebido =
            DadosBackup(
                exerciciosRapidos =
                    listOf(
                        exercicioFicticio("e1", 20),
                        exercicioFicticio("e2", 40),
                        exercicioFicticio("e3", 1),
                    ),
            )
        val plano = planejarImportacao(recebido, atual, referencias)
        assertEquals(
            ResumoImportacao(
                "Exercício rápido",
                novos = 1,
                substituidos = 1,
                mantidos = 1,
                iguais = 0,
            ),
            resumo(plano, "Exercício rápido"),
        )
        assertEquals(listOf(20L, 50L, 1L), plano.pacote.exerciciosRapidos.map { it.respondidoEm })
        assertEquals(
            listOf("Exercício rápido", "Exercício rápido"),
            plano.conflitos.map {
                it.tipo
            },
        )
        val segunda = planejarImportacao(plano.pacote, plano.pacote, referencias)
        assertFalse(segunda.temMudancas)
        assertEquals(plano.pacote.exerciciosRapidos, segunda.pacote.exerciciosRapidos)
        // A rotação das próximas perguntas conta registros por tipo: a contagem volta igual.
        assertEquals(
            3,
            lerBackup(montarBackup(plano.pacote)).exerciciosRapidos.count {
                it.tipo ==
                    contraprova.treino.TipoExercicioRapido.REESCRITA
            },
        )
    }

    @Test fun exercicioInvalidoRecusaOBackupInteiroSemRepetirConteudo() {
        listOf(
            exercicioFicticio(" ", 1),
            exercicioFicticio("segredo", 0),
            exercicioFicticio("segredo", 1, casoReferenciaId = "caso-segredo"),
        ).forEach { invalido ->
            try {
                planejarImportacao(
                    DadosBackup(
                        casos = listOf(casoFicticio("c1")),
                        exerciciosRapidos = listOf(invalido),
                    ),
                    DadosBackup(),
                    referencias,
                )
                fail("deveria recusar $invalido")
            } catch (e: IllegalArgumentException) {
                assertTrue(
                    e.message!!,
                    e.message!!.contains("exercício") && e.message!!.contains("Nada foi importado"),
                )
                assertFalse(e.message!!.contains("segredo"))
            }
        }
    }

    @Test fun comOMesmoFimOCicloIniciadoPeloUsuarioVenceOAutomatico() {
        val automatico = cicloFicticio("1", inicioMs = 10, fimMs = 40)
        val doUsuario = automatico.copy(iniciadoPeloUsuario = true)
        val promove =
            planejarImportacao(
                DadosBackup(ciclos = listOf(doUsuario)),
                DadosBackup(ciclos = listOf(automatico)),
            )
        assertTrue(
            promove.pacote.ciclos
                .single()
                .iniciadoPeloUsuario,
        )
        assertEquals(1, resumo(promove, "Ciclo").substituidos)
        val mantem =
            planejarImportacao(
                DadosBackup(ciclos = listOf(automatico)),
                DadosBackup(ciclos = listOf(doUsuario)),
            )
        assertTrue(
            mantem.pacote.ciclos
                .single()
                .iniciadoPeloUsuario,
        )
        assertEquals(1, resumo(mantem, "Ciclo").mantidos)
    }

    @Test fun trechoOrfaoRecusaOBackupSemRepetirConteudo() {
        val msg =
            recusa(
                DadosBackup(
                    casos = listOf(casoFicticio("c1")),
                    analises = listOf(analiseFicticia("a1", "c1")),
                    trechos = listOf(trechoFicticio("sessao-segredo", 1, 2, id = "segredo-id")),
                ),
            )
        assertTrue(msg, msg.contains("trecho") && msg.contains("Nada foi importado"))
        assertFalse(msg.contains("segredo"))
        val noBackup = trechoFicticio("a1", 1, 2)
        assertEquals(
            listOf(noBackup),
            planejarImportacao(
                DadosBackup(
                    casos = listOf(casoFicticio("c1")),
                    analises = listOf(analiseFicticia("a1", "c1")),
                    trechos = listOf(noBackup),
                ),
                DadosBackup(),
            ).pacote.trechos,
        )
        val noBanco = trechoFicticio("v1", 3, 4)
        assertEquals(
            listOf(noBanco),
            planejarImportacao(
                DadosBackup(trechos = listOf(noBanco)),
                DadosBackup(
                    casos = listOf(casoFicticio("c1")),
                    conversas = listOf(conversaFicticia("v1", "c1")),
                ),
            ).pacote.trechos,
        )
    }

    @Test fun importacaoDeBackupLegadoPreservaDiasProtegidosLocaisEUneComOsDoBackup() {
        val atual =
            DadosBackup(
                configuracao =
                    ConfigApp(
                        modoTema = ModoTema.CLARO,
                        diasProtegidosSequencia = listOf("2026-11-18", "2026-12-02"),
                    ),
            )
        // Backup v3 anterior ao campo diasProtegidosSequencia
        val v3Legado =
            """{"formato":"contraprova-backup","versao":3,"casos":[],"analises":[],"conversas":[],"mapas":[],"revisoes":[],"diario":[],"ciclos":[],"trechos":[],"configuracao":{"modoTema":"ESCURO"}}"""
        val planoLegado = planejarImportacao(lerBackup(v3Legado), atual, referencias)
        assertEquals(ModoTema.ESCURO, planoLegado.pacote.configuracao.modoTema)
        assertEquals(
            listOf("2026-11-18", "2026-12-02"),
            planoLegado.pacote.configuracao.diasProtegidosSequencia,
        )

        // Backup com proteções em semanas distintas e uma colisão na mesma semana civil (02/12 e 04/12)
        val recebidoComProtecoes =
            DadosBackup(
                configuracao =
                    ConfigApp(
                        modoTema = ModoTema.ESCURO,
                        diasProtegidosSequencia = listOf("2026-12-09", "2026-12-04", "data-invalida"),
                    ),
            )
        val planoMesclado = planejarImportacao(recebidoComProtecoes, atual, referencias)
        assertEquals(ModoTema.ESCURO, planoMesclado.pacote.configuracao.modoTema)
        assertEquals(
            listOf("2026-11-18", "2026-12-02", "2026-12-09"),
            planoMesclado.pacote.configuracao.diasProtegidosSequencia,
        )
    }

    @Test fun importacaoRemoveDiaProtegidoQueFoiPraticadoEmOutroAparelhoEMantemProtecaoValidaNaSemana() {
        val zonaSp = ZoneId.of("America/Sao_Paulo")
        val quartaEmMs =
            LocalDate
                .of(2026, 12, 9)
                .atTime(LocalTime.of(14, 0))
                .atZone(zonaSp)
                .toInstant()
                .toEpochMilli()
        val avaliacaoQuarta =
            Avaliacao(
                criterios = emptyList(),
                total = 80,
                observado = emptyList(),
                inferencia = emptyList(),
                desconhecido = emptyList(),
                desfechosAlternativos = emptyList(),
                avaliadaEm = quartaEmMs,
            )
        // Aparelho A protegeu quarta (09/12); Aparelho B praticou quarta (09/12) e protegeu sexta (11/12)
        val aparelhoA =
            DadosBackup(
                casos = listOf(casoFicticio("c1")),
                configuracao =
                    ConfigApp(
                        diasProtegidosSequencia = listOf("2026-12-09"),
                    ),
            )
        val aparelhoB =
            DadosBackup(
                casos = listOf(casoFicticio("c1")),
                analises = listOf(analiseFicticia("a1", "c1").copy(avaliacao = avaliacaoQuarta)),
                configuracao =
                    ConfigApp(
                        diasProtegidosSequencia = listOf("2026-12-11"),
                    ),
            )

        val plano = planejarImportacao(aparelhoB, aparelhoA, referencias, zona = zonaSp)
        assertEquals(
            listOf("2026-12-11"),
            plano.pacote.configuracao.diasProtegidosSequencia,
        )

        // Sessão de conversa avaliada também exclui o dia protegido; sessão sem avaliação não exclui
        val tercaEmMs =
            LocalDate
                .of(2026, 12, 15)
                .atTime(LocalTime.of(10, 0))
                .atZone(zonaSp)
                .toInstant()
                .toEpochMilli()
        val conversaAvaliadaTerca =
            conversaFicticia("v1", "c1").copy(
                avaliacao =
                    AvaliacaoConversa(
                        criterios = emptyList(),
                        total = 85,
                        resumo = "Resumo fictício",
                        comentarios = emptyList(),
                        avaliadaEm = tercaEmMs,
                    ),
            )
        val analiseSemAvaliacao = analiseFicticia("a2", "c1", atualizadaEm = tercaEmMs)
        val planoConversa =
            planejarImportacao(
                recebido =
                    DadosBackup(
                        casos = listOf(casoFicticio("c1")),
                        conversas = listOf(conversaAvaliadaTerca),
                        analises = listOf(analiseSemAvaliacao),
                        configuracao = ConfigApp(diasProtegidosSequencia = listOf("2026-12-17")),
                    ),
                atual =
                    DadosBackup(
                        casos = listOf(casoFicticio("c1")),
                        configuracao = ConfigApp(diasProtegidosSequencia = listOf("2026-12-15")),
                    ),
                idsDeReferencia = referencias,
                zona = zonaSp,
            )
        assertEquals(
            listOf("2026-12-17"),
            planoConversa.pacote.configuracao.diasProtegidosSequencia,
        )
    }

    @Test fun revisaoComLapsoMaisRecenteSubstituiEtapaMaiorNoBackupENaImportacaoDireta() =
        runBlocking {
            val dia = 24L * 60 * 60 * 1000
            val local =
                ItemRevisao(
                    id = "r-lapso",
                    origem = OrigemRevisao.PONTO_CEGO,
                    referencia = "s1:ciclo_caixa",
                    texto = "revisar ciclo",
                    etapa = 2,
                    proximaEm = 10 * dia,
                    resposta = RespostaRevisao.ACERTEI,
                    respostas = listOf(RespostaRevisao.ACERTEI, RespostaRevisao.ACERTEI),
                    atualizadoEm = 5 * dia,
                )
            val lapso = responder(local, RespostaRevisao.NAO_LEMBREI, agora = 10 * dia)
            assertEquals(0, lapso.etapa)
            assertEquals(10 * dia, lapso.atualizadoEm)

            val plano =
                planejarImportacao(
                    DadosBackup(revisoes = listOf(lapso)),
                    DadosBackup(revisoes = listOf(local)),
                )
            val mesclada = plano.pacote.revisoes.single()
            assertEquals(0, mesclada.etapa)
            assertEquals(RespostaRevisao.NAO_LEMBREI, mesclada.resposta)
            assertEquals(
                listOf(RespostaRevisao.ACERTEI, RespostaRevisao.ACERTEI, RespostaRevisao.NAO_LEMBREI),
                mesclada.respostas,
            )
            assertEquals(1, resumo(plano, "Revisão").substituidos)
            assertEquals(listOf(true), plano.conflitos.map { it.backupSubstitui })

            val (servico, arquivo) = criarServicoProgressoMemoria(listOf(local), agora = { 10 * dia })
            servico.importarRevisoes(listOf(lapso))
            assertEquals(lapso, arquivo.revisoes().single())
        }

    @Test fun revisaoParcialAntecipadaMaisRecentePreservaRespostasMesmoComProximaEmAnterior() =
        runBlocking {
            val dia = 24L * 60 * 60 * 1000
            val local =
                ItemRevisao(
                    id = "r-parcial",
                    origem = OrigemRevisao.PONTO_CEGO,
                    referencia = "s1:ciclo_caixa",
                    texto = "revisar ciclo",
                    etapa = 2,
                    proximaEm = 20 * dia,
                    resposta = RespostaRevisao.ACERTEI,
                    respostas = listOf(RespostaRevisao.ACERTEI, RespostaRevisao.ACERTEI),
                    atualizadoEm = 5 * dia,
                )
            // Estudo antecipado no dia 6 com resposta PARCIAL: etapa permanece 2 e proximaEm recua para 6 + 8 = 14 dias.
            val parcialAntecipada = responder(local, RespostaRevisao.PARCIAL, agora = 6 * dia)
            assertEquals(2, parcialAntecipada.etapa)
            assertTrue(parcialAntecipada.proximaEm < local.proximaEm)
            assertEquals(6 * dia, parcialAntecipada.atualizadoEm)

            val plano =
                planejarImportacao(
                    DadosBackup(revisoes = listOf(parcialAntecipada)),
                    DadosBackup(revisoes = listOf(local)),
                )
            val mesclada = plano.pacote.revisoes.single()
            assertEquals(parcialAntecipada, mesclada)
            assertEquals(
                listOf(RespostaRevisao.ACERTEI, RespostaRevisao.ACERTEI, RespostaRevisao.PARCIAL),
                mesclada.respostas,
            )
            assertEquals(1, resumo(plano, "Revisão").substituidos)

            val (servico, arquivo) = criarServicoProgressoMemoria(listOf(local), agora = { 6 * dia })
            servico.importarRevisoes(listOf(parcialAntecipada))
            assertEquals(parcialAntecipada, arquivo.revisoes().single())
        }

    @Test fun revisaoSuspensaEReativadaMaisRecenteSubstituiComMesmaEtapaEProximaEm() =
        runBlocking {
            val base = revisaoFicticia("r-susp", etapa = 1, proximaEm = 500L, atualizadoEm = 100L)
            val suspensa = alternarSuspensao(base, suspenso = true, agora = 200L)
            assertEquals(base.etapa, suspensa.etapa)
            assertEquals(base.proximaEm, suspensa.proximaEm)

            val planoSuspender =
                planejarImportacao(
                    DadosBackup(revisoes = listOf(suspensa)),
                    DadosBackup(revisoes = listOf(base)),
                )
            assertTrue(
                planoSuspender.pacote.revisoes
                    .single()
                    .suspenso,
            )
            assertEquals(1, resumo(planoSuspender, "Revisão").substituidos)

            val reativada = alternarSuspensao(suspensa, suspenso = false, agora = 300L)
            val planoReativar =
                planejarImportacao(
                    DadosBackup(revisoes = listOf(reativada)),
                    DadosBackup(revisoes = listOf(suspensa)),
                )
            assertFalse(
                planoReativar.pacote.revisoes
                    .single()
                    .suspenso,
            )
            assertEquals(1, resumo(planoReativar, "Revisão").substituidos)

            val (servico, arquivo) = criarServicoProgressoMemoria(listOf(suspensa), agora = { 300L })
            servico.importarRevisoes(listOf(reativada))
            assertFalse(arquivo.revisoes().single().suspenso)
        }

    @Test fun desfazerRevisaoAvancaTimestampEVenceEstadoSubstituidoNaMesclagem() =
        runBlocking {
            val dia = 24L * 60 * 60 * 1000
            var relogio = 10 * dia
            val original =
                ItemRevisao(
                    id = "r-undo",
                    origem = OrigemRevisao.PONTO_CEGO,
                    referencia = "s1:ciclo_caixa",
                    texto = "revisar ciclo",
                    etapa = 1,
                    proximaEm = 10 * dia,
                    resposta = RespostaRevisao.ACERTEI,
                    respostas = listOf(RespostaRevisao.ACERTEI),
                    atualizadoEm = 5 * dia,
                )
            val (servico, arquivo) = criarServicoProgressoMemoria(listOf(original), agora = { relogio })

            servico.responderRevisao(original.id, RespostaRevisao.ACERTEI, agora = relogio)
            val respondida = arquivo.revisoes().single()
            assertEquals(2, respondida.etapa)
            assertEquals(10 * dia, respondida.atualizadoEm)

            // Usuário desfaz pouco depois; o snapshot restaurado recebe carimbo mais recente que a resposta.
            relogio = 10 * dia + 5_000L
            servico.restaurarRevisao(original)
            val restaurada = arquivo.revisoes().single()
            assertEquals(1, restaurada.etapa)
            assertEquals(listOf(RespostaRevisao.ACERTEI), restaurada.respostas)
            assertEquals(10 * dia + 5_000L, restaurada.atualizadoEm)

            val plano =
                planejarImportacao(
                    DadosBackup(revisoes = listOf(restaurada)),
                    DadosBackup(revisoes = listOf(respondida)),
                )
            assertEquals(restaurada, plano.pacote.revisoes.single())
            assertEquals(1, resumo(plano, "Revisão").substituidos)
        }

    @Test fun backupLegadoSemAtualizadoEmDecodificaComoZeroEUsaDesempateDeterministico() {
        val jsonLegado =
            """{"formato":"contraprova-backup","versao":4,"casos":[],"analises":[],"conversas":[],"mapas":[],"revisoes":[{"id":"r-leg","origem":"PONTO_CEGO","referencia":"ciclo_caixa","texto":"revisar","etapa":2,"proximaEm":900,"respostas":["ACERTEI","ACERTEI"]}],"diario":[],"ciclos":[],"trechos":[],"exerciciosRapidos":[],"configuracao":{}}"""
        val lido = lerBackup(jsonLegado)
        val legada = lido.revisoes.single()
        assertEquals(0L, legada.atualizadoEm)

        // Qualquer registro com atualizadoEm > 0 vence um registro legado, mesmo com etapa menor.
        val comCarimbo = revisaoFicticia("r-leg", etapa = 0, proximaEm = 100, atualizadoEm = 50L)
        val planoCarimboVence =
            planejarImportacao(
                DadosBackup(revisoes = listOf(comCarimbo)),
                DadosBackup(revisoes = listOf(legada)),
            )
        assertEquals(comCarimbo, planoCarimboVence.pacote.revisoes.single())
        assertEquals(1, resumo(planoCarimboVence, "Revisão").substituidos)

        val planoLocalComCarimboMantido =
            planejarImportacao(
                DadosBackup(revisoes = listOf(legada)),
                DadosBackup(revisoes = listOf(comCarimbo)),
            )
        assertEquals(comCarimbo, planoLocalComCarimboMantido.pacote.revisoes.single())
        assertEquals(1, resumo(planoLocalComCarimboMantido, "Revisão").mantidos)

        // Sem carimbo nos dois lados, desempata por respostas.size -> etapa -> proximaEm.
        val legadaMenosRespostas =
            legada.copy(
                etapa = 3,
                proximaEm = 1_500,
                respostas = listOf(RespostaRevisao.ACERTEI),
            )
        val planoPorRespostas =
            planejarImportacao(
                DadosBackup(revisoes = listOf(legada)),
                DadosBackup(revisoes = listOf(legadaMenosRespostas)),
            )
        assertEquals(legada, planoPorRespostas.pacote.revisoes.single())
        assertEquals(1, resumo(planoPorRespostas, "Revisão").substituidos)

        val legadaMesmaEtapaMaisTardia = legada.copy(proximaEm = 1_200)
        val planoPorProximaEm =
            planejarImportacao(
                DadosBackup(revisoes = listOf(legadaMesmaEtapaMaisTardia)),
                DadosBackup(revisoes = listOf(legada)),
            )
        assertEquals(legadaMesmaEtapaMaisTardia, planoPorProximaEm.pacote.revisoes.single())
        assertEquals(1, resumo(planoPorProximaEm, "Revisão").substituidos)
    }

    private fun criarServicoProgressoMemoria(
        revisoesIniciais: List<ItemRevisao>,
        agora: () -> Long,
    ): Pair<ServicoProgressoPadrao, ArquivoProgresso> {
        val arquivo =
            object : ArquivoProgresso {
                private var itens = revisoesIniciais

                override suspend fun salvarMapa(mapa: MapaPontosCegos) = Unit

                override suspend fun mapas(): List<MapaPontosCegos> = emptyList()

                override suspend fun revisoes(): List<ItemRevisao> = itens

                override suspend fun salvarRevisoes(itens: List<ItemRevisao>) {
                    this.itens = itens
                }

                override suspend fun diario(): List<EntradaDiario> = emptyList()

                override suspend fun salvarDiario(entradas: List<EntradaDiario>) = Unit

                override suspend fun ciclos(): List<CicloProgresso> = emptyList()

                override suspend fun salvarCiclos(itens: List<CicloProgresso>) = Unit

                override suspend fun trechos(): Map<String, List<TrechoAtivo>> = emptyMap()

                override suspend fun salvarTrecho(
                    sessaoId: String,
                    trecho: TrechoAtivo,
                ) = Unit
            }
        val servico =
            ServicoProgressoPadrao(
                arquivo = arquivo,
                casos =
                    object : ArquivoCasos {
                        override suspend fun salvar(caso: Caso) = Unit

                        override suspend fun buscar(id: String): Caso? = null

                        override suspend fun listar(): List<Caso> = emptyList()

                        override suspend fun marcarFraco(
                            id: String,
                            motivo: String,
                            agora: Long,
                        ) = Unit
                    },
                sessoes =
                    object : ArquivoSessoes {
                        override suspend fun salvar(sessao: SessaoAnalise) = Unit

                        override suspend fun buscar(id: String): SessaoAnalise? = null

                        override suspend fun listar(): List<SessaoAnalise> = emptyList()

                        override suspend fun doCaso(casoId: String): SessaoAnalise? = null
                    },
                conversas =
                    object : ArquivoConversas {
                        override suspend fun salvar(sessao: SessaoConversa) = Unit

                        override suspend fun buscar(id: String): SessaoConversa? = null

                        override suspend fun listar(): List<SessaoConversa> = emptyList()

                        override suspend fun doCaso(casoId: String): SessaoConversa? = null
                    },
                mapeador =
                    object : MapeadorPontosCegos {
                        override val catalogo: List<PontoChave> = emptyList()

                        override suspend fun mapear(
                            caso: Caso,
                            sessao: SessaoAnalise,
                        ): MapaPontosCegos = throw UnsupportedOperationException()
                    },
                agora = agora,
            )
        return servico to arquivo
    }
}
