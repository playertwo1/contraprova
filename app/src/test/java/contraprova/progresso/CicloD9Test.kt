package contraprova.progresso

import contraprova.analise.Avaliacao
import contraprova.analise.Escolha
import contraprova.analise.RespostaContraprova
import contraprova.analise.SessaoAnalise
import contraprova.conversa.AvaliacaoConversa
import contraprova.conversa.SessaoConversa
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId

/**
 * Ciclo D9 simulado. Os valores esperados foram contados à mão a partir dos dados abaixo e escritos como constantes:
 * o teste não reaproveita nenhuma função de cálculo da produção para obter o resultado esperado.
 *
 * Ciclo de segunda 23/11/2026 até domingo 20/12/2026 (atravessa novembro e dezembro).
 * Semana 1: 23–29/11, 2: 30/11–06/12, 3: 07–13/12, 4: 14–20/12.
 */
class CicloD9Test {
    private val zona = ZoneId.of("America/Sao_Paulo")

    private fun em(
        data: String,
        hora: String = "12:00",
    ): Long =
        LocalDateTime
            .parse("${data}T$hora")
            .atZone(zona)
            .toInstant()
            .toEpochMilli()

    private fun minutos(n: Double) = listOf(TrechoAtivo(1_000, 1_000 + (n * 60_000).toLong()))

    private fun ms(n: Long) = listOf(TrechoAtivo(1_000, 1_000 + n))

    private fun analise(
        id: String,
        caso: String,
        avaliadaEm: Long,
        naoTinhaPensado: Boolean? = null,
    ) = SessaoAnalise(
        id,
        caso,
        criadaEm = 1,
        atualizadaEm = 1,
        avaliacao =
            Avaliacao(
                emptyList(),
                0,
                emptyList(),
                emptyList(),
                emptyList(),
                emptyList(),
                avaliadaEm,
            ),
        resposta =
            naoTinhaPensado?.let {
                RespostaContraprova(
                    Escolha.SUSTENTO,
                    "argumento",
                    naoTinhaPensado = it,
                    respondidaEm = avaliadaEm,
                )
            },
    )

    private fun conversa(
        id: String,
        caso: String,
        avaliadaEm: Long,
    ) = SessaoConversa(
        id,
        caso,
        avaliacao = AvaliacaoConversa(emptyList(), 0, "", emptyList(), avaliadaEm),
        criadaEm = 1,
        atualizadaEm = 1,
    )

    private fun mapa(
        sessao: String,
        caso: String,
        esquecidos: List<String>,
        em: Long,
    ) = MapaPontosCegos(
        caso,
        sessao,
        esquecidos,
        emptyList(),
        emptyList(),
        em,
        sessaoAtualizadaEm = 1,
    )

    /** Ciclo de 23/11 a 20/12/2026, consultado em 22/12. */
    private fun cicloConsultado(
        analises: List<SessaoAnalise>,
        mapas: List<MapaPontosCegos>,
    ) = metricasD9(
        mapas,
        analises,
        emptyList(),
        emptyList(),
        em("2026-12-22"),
        zona,
        emptyMap(),
        novoCiclo(em("2026-11-23"), zona),
    ).ciclo!!

    private fun analisadas(
        prefixo: String,
        qtd: Int,
        dia: String,
        comPonto: Int = 0,
    ) = (1..qtd).map { i ->
        val quando = em(dia, "%02d:00".format(i))
        analise("$prefixo$i", "$prefixo-c$i", quando) to
            mapa(
                "$prefixo$i",
                "$prefixo-c$i",
                if (i <=
                    comPonto
                ) {
                    listOf("sazonalidade")
                } else {
                    emptyList()
                },
                quando,
            )
    }

    @Test fun calibracaoAnteriorAoCicloNaoEntraNaRecorrenciaB1() {
        val calibracao = analisadas("cal", 10, "2026-11-01")
        val soCalibracao =
            cicloConsultado(calibracao.map { it.first }, calibracao.map { it.second })
        assertEquals(0, soCalibracao.recorrencia.casosNovosAteSemana1)
        assertEquals(0, soCalibracao.recorrencia.casosNovosAteSemana4)
        assertEquals(SituacaoRecorrencia.AMOSTRA_INSUFICIENTE, soCalibracao.recorrencia.situacao)

        // Refazer no ciclo um caso da calibração é repetição, não caso novo.
        val quando = em("2026-11-24")
        val refeito = analise("refeito", "cal-c1", quando)
        val m =
            cicloConsultado(
                calibracao.map { it.first } + refeito,
                calibracao.map { it.second } + mapa("refeito", "cal-c1", emptyList(), quando),
            )
        assertEquals(0, m.recorrencia.casosNovosAteSemana4)
    }

    @Test fun amostraDoCicloExigeDezCasosEAplicaARegraDeTresEmDez() {
        val calibracao = analisadas("cal", 1, "2026-11-01")

        fun metricas(pares: List<Pair<SessaoAnalise, MapaPontosCegos>>) =
            (calibracao + pares).let { todos ->
                cicloConsultado(todos.map { it.first }, todos.map { it.second })
            }

        val nove = metricas(analisadas("s", 9, "2026-11-24", comPonto = 3))
        assertEquals(9, nove.recorrencia.casosNovosAteSemana4)
        assertEquals(SituacaoRecorrencia.AMOSTRA_INSUFICIENTE, nove.recorrencia.situacao)

        val tresEmDez = metricas(analisadas("s", 10, "2026-11-24", comPonto = 3))
        assertEquals(10, tresEmDez.recorrencia.casosNovosAteSemana4)
        assertEquals(listOf("sazonalidade"), tresEmDez.recorrencia.recorrentesSemana4.map { it.id })
        assertEquals(SituacaoRecorrencia.ESTAVEL, tresEmDez.recorrencia.situacao)

        val doisEmDez = metricas(analisadas("s", 10, "2026-11-24", comPonto = 2))
        assertEquals(SituacaoRecorrencia.SEM_RECORRENCIA, doisEmDez.recorrencia.situacao)
    }

    @Test fun repeticaoComMapaNaoSubstituiAPrimeiraAnaliseSemMapaB2() {
        val primeiraEm = em("2026-11-24")
        val primeira = analise("p", "c1", primeiraEm)
        val segunda = analise("q", "c1", primeiraEm + 100)

        fun elegiveis(vararg mapas: MapaPontosCegos) =
            cicloConsultado(
                listOf(primeira, segunda),
                mapas.toList(),
            ).recorrencia.casosNovosAteSemana4
        assertEquals(0, elegiveis(mapa("q", "c1", emptyList(), primeiraEm + 100)))
        assertEquals(1, elegiveis(mapa("p", "c1", emptyList(), primeiraEm)))
        assertEquals(0, elegiveis())
    }

    @Test fun mapaTardioNaoMudaSemanaJaFechada() {
        val sessao = analise("t", "c1", em("2026-11-24"))
        val naSemana2 =
            cicloConsultado(listOf(sessao), listOf(mapa("t", "c1", emptyList(), em("2026-12-01"))))
        assertEquals(0, naSemana2.recorrencia.casosNovosAteSemana1)
        assertEquals(1, naSemana2.recorrencia.casosNovosAteSemana4)
        assertEquals(listOf(0, 0, 0, 0), naSemana2.semanas.map { it.mapasDisponiveis })
        assertEquals(0, naSemana2.casosSemMapa)

        val depoisDoCiclo =
            cicloConsultado(
                listOf(sessao),
                listOf(mapa("t", "c1", emptyList(), em("2026-12-21", "00:00"))),
            )
        assertEquals(0, depoisDoCiclo.recorrencia.casosNovosAteSemana4)
        assertEquals(1, depoisDoCiclo.casosSemMapa)
    }

    @Test fun cicloCriadoNoDiaLocalDuraVinteEOitoDiasEAtravessaMeses() {
        val ciclo = novoCiclo(em("2026-11-23", "18:45"), zona)
        assertEquals(em("2026-11-23", "00:00"), ciclo.inicioMs)
        assertEquals(em("2026-12-21", "00:00"), ciclo.fimMs)
    }

    @Test fun simulacaoDeUmCicloCompletoConfereAsQuatroMetasD9() {
        val ciclo = novoCiclo(em("2026-11-23"), zona)
        // Cada linha: id, caso, data/hora da avaliação, tempo ativo, "não tinha pensado nisso".
        val a1 = analise("A1", "c1", em("2026-11-24"), true)
        val a2 = analise("A2", "c2", em("2026-11-25"), false)
        val a3 = analise("A3", "c3", em("2026-11-26"), false)
        val a4 = analise("A4", "c4", em("2026-12-01"), false)
        val a5 = analise("A5", "c5", em("2026-12-02"), true)
        val a6 = analise("A6", "c1", em("2026-12-03"), true) // repetição do caso c1
        val a7 = analise("A7", "c6", em("2026-12-08"), false)
        val a8 = analise("A8", "c7", em("2026-12-09"), false)
        val a9 = analise("A9", "c8", em("2026-12-10"), false) // sem mapa
        val a10 = analise("A10", "c9", em("2026-12-15"), false)
        val a11 = analise("A11", "c10", em("2026-12-16"), false)
        val a12 = analise("A12", "c11", em("2026-12-17"), false)
        val a13 = analise("A13", "c12", em("2026-12-19"), false)
        val v1 = conversa("V1", "c1", em("2026-12-18"))
        val tempos =
            mapOf(
                "A1" to minutos(15.0),
                "A2" to ms(600_000),
                "A3" to ms(1_200_000), // 10:00 e 20:00 contam
                "A4" to ms(599_000),
                "A5" to ms(1_201_000),
                "A6" to minutos(12.0), // 9:59 e 20:01 não contam
                "A7" to minutos(12.0),
                "A8" to minutos(12.0),
                "A9" to minutos(12.0),
                "A10" to minutos(15.0),
                "A11" to minutos(15.0),
                "A12" to minutos(15.0),
                "V1" to minutos(15.0),
                // Pausa de 6 min em segundo plano é descontada: 10 min + 15 min ativos = 25 min (fora da faixa).
                "A13" to listOf(TrechoAtivo(0, 600_000), TrechoAtivo(960_000, 1_860_000)),
            )
        val mapas =
            listOf(
                mapa(
                    "A1",
                    "c1",
                    listOf("concentracao_clientes", "ciclo_caixa"),
                    a1.avaliacao!!.avaliadaEm,
                ),
                mapa(
                    "A2",
                    "c2",
                    listOf("concentracao_clientes", "ciclo_caixa"),
                    a2.avaliacao!!.avaliadaEm,
                ),
                mapa(
                    "A3",
                    "c3",
                    listOf("concentracao_clientes", "ciclo_caixa"),
                    a3.avaliacao!!.avaliadaEm,
                ),
                mapa("A4", "c4", listOf("ciclo_caixa"), a4.avaliacao!!.avaliadaEm),
                mapa("A5", "c5", listOf("sazonalidade"), a5.avaliacao!!.avaliadaEm),
                mapa("A6", "c1", listOf("sazonalidade"), a6.avaliacao!!.avaliadaEm), // repetição: não entra na janela
                mapa("A7", "c6", listOf("ciclo_caixa"), a7.avaliacao!!.avaliadaEm),
                mapa("A8", "c7", listOf("sazonalidade"), a8.avaliacao!!.avaliadaEm),
                mapa("A10", "c9", emptyList(), a10.avaliacao!!.avaliadaEm),
                mapa("A11", "c10", listOf("ciclo_caixa"), a11.avaliacao!!.avaliadaEm),
                mapa("A12", "c11", emptyList(), a12.avaliacao!!.avaliadaEm),
                mapa("A13", "c12", emptyList(), a13.avaliacao!!.avaliadaEm),
            )
        val diario =
            listOf(
                EntradaDiario("d1", "antes do ciclo", criadaEm = em("2026-11-22", "23:59")),
                EntradaDiario("d2", "no primeiro instante", criadaEm = em("2026-11-23", "00:00")),
                EntradaDiario("d3", "no meio", criadaEm = em("2026-12-02")),
                EntradaDiario("d4", "último minuto", criadaEm = em("2026-12-20", "23:59")),
                EntradaDiario("d5", "fim exclusivo", criadaEm = em("2026-12-21", "00:00")),
            )
        val analises = listOf(a1, a2, a3, a4, a5, a6, a7, a8, a9, a10, a11, a12, a13)

        val d9 =
            metricasD9(mapas, analises, listOf(v1), diario, em("2026-12-17"), zona, tempos, ciclo)
        val m = d9.ciclo!!

        // Semana civil atual (14–20/12): A10, A11, A12 e V1 na faixa; A13 fica fora por 25 min ativos.
        assertEquals(4, d9.sessoesNaSemana)

        // Meta 1, hábito: por semana.
        val s = m.semanas
        assertEquals(listOf(1, 2, 3, 4), s.map { it.numero })
        assertEquals(listOf(3, 3, 3, 5), s.map { it.sessoesAvaliadas })
        assertEquals(listOf(3, 1, 3, 4), s.map { it.sessoesNaFaixa })
        assertEquals(listOf(0, 2, 0, 1), s.map { it.sessoesForaDaFaixa })
        assertEquals(listOf(0, 0, 0, 0), s.map { it.sessoesSemMedida })
        assertEquals(listOf(15.0, 14.0, 12.0, 17.0), s.map { it.duracaoMediaMin })
        assertEquals(3, m.semanasComHabito) // semanas 1, 3 e 4; a semana 2 só tem 1 sessão na faixa

        // Mapas por semana e casos sem mapa: A9 não tem mapa.
        assertEquals(listOf(3, 3, 3, 4), s.map { it.analisesAvaliadas })
        assertEquals(listOf(3, 3, 2, 4), s.map { it.mapasDisponiveis })
        assertEquals(1, m.casosSemMapa)

        // Casos novos e repetições: só A6 repete um caso (c1).
        assertEquals(listOf(3, 2, 3, 4), s.map { it.casosNovos })
        assertEquals(listOf(0, 1, 0, 0), s.map { it.repeticoes })
        assertEquals(12, m.casosNovos)
        assertEquals(1, m.repeticoes)

        // Meta 2, pontos cegos. Fim da semana 1: c1, c2, c3 esquecem concentracao_clientes e ciclo_caixa (3 de 3).
        // Fim da semana 4: 11 casos novos com mapa; janela dos 10 mais recentes = c2..c12 sem c8.
        // ciclo_caixa: c2, c3, c4, c6, c10 = 5; sazonalidade: c5, c7 = 2 (o mapa de A6 é repetição); concentracao_clientes: c2, c3 = 2.
        assertEquals(3, m.recorrencia.casosNovosAteSemana1)
        assertEquals(11, m.recorrencia.casosNovosAteSemana4)
        assertEquals(
            listOf("concentracao_clientes", "ciclo_caixa"),
            m.recorrencia.recorrentesSemana1.map {
                it.id
            },
        )
        assertEquals(listOf("ciclo_caixa"), m.recorrencia.recorrentesSemana4.map { it.id })
        assertEquals(SituacaoRecorrencia.CAINDO, m.recorrencia.situacao)

        // Meta 3, contraprova: 13 respostas em 12 casos; marcaram c1 (duas vezes) e c5.
        assertEquals(13, m.contraprova.contraprovasRespondidas)
        assertEquals(12, m.contraprova.casosComContraprova)
        assertEquals(2, m.contraprova.casosComNaoTinhaPensado)
        assertEquals(2.0 / 12.0, m.contraprova.proporcao!!, 1e-9)

        // Meta 4, diário: d2, d3 e d4 estão no ciclo; d1 é anterior e d5 começa no instante final exclusivo.
        assertEquals(3, m.entradasDiario)

        val metas = resultadoDasMetas(m, m.ciclo.fimMs).associate { it.nome to it.status }
        assertEquals(StatusMeta.NAO_ATINGIDA, metas["Hábito"]) // 3 de 4 semanas
        assertEquals(StatusMeta.ATINGIDA, metas["Pontos cegos"]) // recorrentes caíram de 2 para 1
        assertEquals(StatusMeta.NAO_ATINGIDA, metas["Contraprova"]) // 2 de 12 casos, abaixo de 1 em 4
        assertEquals(StatusMeta.ATINGIDA, metas["Diário"])
    }

    @Test fun sessoesNosLimitesDeDuracaoContamSoDeDezAVinteMinutosInclusive() {
        val ciclo = novoCiclo(em("2026-11-23"), zona)
        val analises =
            listOf(
                analise("l1", "c1", em("2026-11-24")),
                analise("l2", "c2", em("2026-11-24", "13:00")),
                analise("l3", "c3", em("2026-11-24", "14:00")),
                analise("l4", "c4", em("2026-11-24", "15:00")),
            )
        val tempos =
            mapOf(
                "l1" to ms(9 * 60_000L + 59_000),
                "l2" to ms(10 * 60_000L),
                "l3" to ms(20 * 60_000L),
                "l4" to ms(20 * 60_000L + 1_000),
            )
        val semana1 =
            metricasD9(
                emptyList(),
                analises,
                emptyList(),
                emptyList(),
                em("2026-11-25"),
                zona,
                tempos,
                ciclo,
            ).ciclo!!.semanas.first()
        assertEquals(2, semana1.sessoesNaFaixa) // 10:00 e 20:00
        assertEquals(2, semana1.sessoesForaDaFaixa) // 9:59 e 20:01
    }

    @Test fun sessaoSemTrechoNaoEntraNaFaixaENemForaDela() {
        val ciclo = novoCiclo(em("2026-11-23"), zona)
        val semana1 =
            metricasD9(
                emptyList(),
                listOf(analise("x", "c1", em("2026-11-24"))),
                emptyList(),
                emptyList(),
                em("2026-11-25"),
                zona,
                emptyMap(),
                ciclo,
            ).ciclo!!.semanas.first()
        assertEquals(1, semana1.sessoesAvaliadas)
        assertEquals(1, semana1.sessoesSemMedida)
        assertEquals(0, semana1.sessoesNaFaixa)
        assertEquals(0, semana1.sessoesForaDaFaixa)
        assertNull(semana1.duracaoMediaMin)
    }

    @Test fun amostraInsuficienteNaoSeConfundeComZeroEsquecimentos() {
        val ciclo = novoCiclo(em("2026-11-23"), zona)

        fun analisesECasos(qtd: Int) =
            (1..qtd).map { i ->
                val quando = em("2026-11-24", "%02d:00".format(i))
                analise("s$i", "c$i", quando) to mapa("s$i", "c$i", emptyList(), quando)
            }

        val poucos = analisesECasos(3)
        val insuficiente =
            metricasD9(
                poucos.map {
                    it.second
                },
                poucos.map {
                    it.first
                },
                emptyList(),
                emptyList(),
                em("2026-12-01"),
                zona,
                emptyMap(),
                ciclo,
            ).ciclo!!
        assertEquals(SituacaoRecorrencia.AMOSTRA_INSUFICIENTE, insuficiente.recorrencia.situacao)
        assertEquals(
            StatusMeta.AMOSTRA_INSUFICIENTE,
            resultadoDasMetas(insuficiente, insuficiente.ciclo.fimMs)
                .first {
                    it.nome ==
                        "Pontos cegos"
                }.status,
        )

        val dez = analisesECasos(10)
        val zero =
            metricasD9(
                dez.map {
                    it.second
                },
                dez.map {
                    it.first
                },
                emptyList(),
                emptyList(),
                em("2026-12-01"),
                zona,
                emptyMap(),
                ciclo,
            ).ciclo!!
        assertEquals(SituacaoRecorrencia.SEM_RECORRENCIA, zero.recorrencia.situacao)
        val metaZero = resultadoDasMetas(zero, zero.ciclo.fimMs).first { it.nome == "Pontos cegos" }
        assertEquals(StatusMeta.ATINGIDA, metaZero.status)
        assertTrue(metaZero.detalhe.contains("zero esquecimentos"))
        assertFalse(
            resultadoDasMetas(insuficiente, insuficiente.ciclo.fimMs)
                .first {
                    it.nome ==
                        "Pontos cegos"
                }.detalhe
                .contains("zero esquecimentos"),
        )
    }

    @Test fun recorrenciaQueNaoCaiEhEstavel() {
        val ciclo = novoCiclo(em("2026-11-23"), zona)
        val pares =
            (1..10).map { i ->
                val quando = em("2026-11-24", "%02d:00".format(i))
                analise("s$i", "c$i", quando) to mapa("s$i", "c$i", listOf("sazonalidade"), quando)
            }
        val m =
            metricasD9(
                pares.map {
                    it.second
                },
                pares.map {
                    it.first
                },
                emptyList(),
                emptyList(),
                em("2026-12-01"),
                zona,
                emptyMap(),
                ciclo,
            ).ciclo!!
        assertEquals(SituacaoRecorrencia.ESTAVEL, m.recorrencia.situacao)
        assertEquals(
            StatusMeta.NAO_ATINGIDA,
            resultadoDasMetas(m, m.ciclo.fimMs)
                .first {
                    it.nome ==
                        "Pontos cegos"
                }.status,
        )
    }

    @Test fun contraprovaContaUmaVezPorCasoEExigeAmostraMinima() {
        val ciclo = novoCiclo(em("2026-11-23"), zona)

        fun metricas(analises: List<SessaoAnalise>) =
            metricasD9(
                emptyList(),
                analises,
                emptyList(),
                emptyList(),
                em("2026-12-01"),
                zona,
                emptyMap(),
                ciclo,
            ).ciclo!!
        val dia = em("2026-11-24")
        // Caso a marcado em duas sessões; b, c e d sem marca: 1 de 4 casos = 25%.
        val quatro =
            listOf(
                analise("1", "a", dia, true),
                analise("2", "a", dia, true),
                analise("3", "b", dia, false),
                analise("4", "c", dia, false),
                analise("5", "d", dia, false),
            )
        val m4 = metricas(quatro)
        assertEquals(5, m4.contraprova.contraprovasRespondidas)
        assertEquals(4, m4.contraprova.casosComContraprova)
        assertEquals(1, m4.contraprova.casosComNaoTinhaPensado)
        assertEquals(
            StatusMeta.ATINGIDA,
            resultadoDasMetas(m4, m4.ciclo.fimMs)
                .first {
                    it.nome ==
                        "Contraprova"
                }.status,
        )
        // Com um quinto caso sem marca são 1 de 5 casos (20%); contar por sessão daria 2 de 6 (33%) e erraria.
        val m5 = metricas(quatro + analise("6", "e", dia, false))
        assertEquals(
            StatusMeta.NAO_ATINGIDA,
            resultadoDasMetas(m5, m5.ciclo.fimMs)
                .first {
                    it.nome ==
                        "Contraprova"
                }.status,
        )
        // Abaixo de 4 casos a amostra é insuficiente, mesmo com marca.
        val m3 = metricas(quatro.take(3))
        assertEquals(
            StatusMeta.AMOSTRA_INSUFICIENTE,
            resultadoDasMetas(m3, m3.ciclo.fimMs)
                .first {
                    it.nome ==
                        "Contraprova"
                }.status,
        )
    }

    @Test fun semanasUsamMeiaNoiteLocalMesmoComMudancaDeHorario() {
        val ny = ZoneId.of("America/New_York") // o horário de verão termina em 1/11/2026 (dia de 25 horas)
        val inicio =
            LocalDate
                .of(2026, 10, 26)
                .atStartOfDay(ny)
                .toInstant()
                .toEpochMilli()
        val ciclo = novoCiclo(inicio, ny)
        val sessao =
            analise(
                "n1",
                "c1",
                LocalDateTime
                    .parse("2026-11-02T00:00")
                    .atZone(ny)
                    .toInstant()
                    .toEpochMilli(),
            )
        val m =
            calcularCiclo(
                ciclo,
                emptyList(),
                listOf(sessao),
                emptyList(),
                emptyList(),
                emptyMap(),
                ny,
            )
        assertEquals(
            LocalDate
                .of(2026, 11, 2)
                .atStartOfDay(ny)
                .toInstant()
                .toEpochMilli(),
            m.semanas[1].inicioMs,
        )
        assertEquals(0, m.semanas[0].sessoesAvaliadas)
        assertEquals(1, m.semanas[1].sessoesAvaliadas) // 02/11 às 00:00 já é a semana 2
    }

    @Test fun resumoFinalDoCicloTrazMetasSemanasEDenominadores() {
        val ciclo = novoCiclo(em("2026-11-23"), zona)
        val analises = (1..3).map { analise("r$it", "c$it", em("2026-11-2${3 + it}"), it == 1) }
        val m =
            metricasD9(
                emptyList(),
                analises,
                emptyList(),
                emptyList(),
                em("2026-12-25"),
                zona,
                mapOf(
                    "r1" to ms(600_000),
                ),
                ciclo,
            ).ciclo!!
        val texto = resumoCiclo(m, em("2026-12-25"), zona)
        assertTrue(texto.contains("23/11/2026 a 20/12/2026"))
        assertTrue(texto.contains("encerrado"))
        assertTrue(texto.contains("Hábito: não atingida"))
        assertTrue(texto.contains("Pontos cegos: amostra insuficiente"))
        assertTrue(texto.contains("Contraprova: amostra insuficiente"))
        assertTrue(
            texto.contains(
                "Semana 1: 1 na faixa de 10–20 min, 0 fora, 2 sem medida, de 3 sessões avaliadas",
            ),
        )
        assertTrue(texto.contains("mapas 0 de 3"))
        assertTrue(texto.contains("Análises sem mapa de pontos cegos: 3"))
        assertTrue(texto.contains("não fecha o CP8"))
    }
}
