package contraprova.treino

import contraprova.analise.Avaliacao
import contraprova.analise.Criterio
import contraprova.analise.Etapa
import contraprova.analise.NotaCriterio
import contraprova.analise.SessaoAnalise
import contraprova.analise.VERSAO_PROMPT_ANALISE
import contraprova.caso.carregarCasosReferencia
import contraprova.conversa.AvaliacaoConversa
import contraprova.conversa.NotaCriterioConversa
import contraprova.conversa.SessaoConversa
import contraprova.conversa.VERSAO_PROMPT_CONVERSA
import contraprova.dados.ConfigApp
import contraprova.dados.MODELOS_PADRAO
import contraprova.ia.Papel
import contraprova.progresso.ItemRevisao
import contraprova.progresso.MapaPontosCegos
import contraprova.progresso.OrigemRevisao
import contraprova.progresso.TrechoAtivo
import contraprova.progresso.metricasD9
import contraprova.progresso.novoCiclo
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.SerializationException
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test
import java.io.File
import java.time.LocalDateTime
import java.time.ZoneId

/** C6A.7: perfil, exercício do dia, exercícios rápidos fora da D9 e procedência na criação da sessão. */
class TreinoAdaptativoTest {
    private val dia = 24L * 60 * 60 * 1000
    private val agora = 1_700_000_000_000L

    @Test fun concentracaoRecorrenteRecomendaRiscoComJustificativaESemResposta() {
        val perfil =
            calcularPerfil(
                listOf(analiseBoa()),
                listOf(conversaClara()),
                (1..3).map { mapaConcentracao(it) },
                listOf(
                    revisao(
                        "r1",
                        "sessao-9:ciclo_caixa",
                        "Compatibilidade entre ciclo de caixa e prazo do crédito",
                    ),
                ),
                agora,
            )
        val risco = perfil.leituras.single { it.competencia == Competencia.RISCO }
        assertEquals(8, perfil.leituras.size)
        assertEquals(1.0, risco.dificuldade, 0.0)
        assertEquals(1, risco.diasDesdePratica)
        assertTrue(risco.frequencia > 0.5)
        assertEquals(Competencia.RISCO, perfil.leituras.maxBy { it.prioridade }.competencia)

        val rec = recomendarTreino(perfil)
        assertEquals(Competencia.RISCO, rec.competencia)
        assertEquals(TipoExercicioRapido.RISCO_ADICIONAL, rec.tipoRapido)
        assertEquals(focoDe(Competencia.RISCO), rec.focoGeracao)
        assertTrue(rec.justificativa.contains("Concentração da receita em poucos clientes"))
        assertTrue(rec.justificativa.contains("em 3 análises"))
        assertTrue(rec.justificativa.contains("A dificuldade é recorrente."))
        assertTrue(rec.justificativa.contains("ainda não foi gerado"))
        val visivel = rec.justificativa + "\n" + rec.focoGeracao
        assertFalse(visivel.contains("R$"))
        assertFalse(
            Regex("aprovar|recusar|negar", RegexOption.IGNORE_CASE).containsMatchIn(visivel),
        )
        assertFalse(Regex("\\d").containsMatchIn(rec.focoGeracao))
        assertFalse(rec.focoGeracao.contains("ref-"))
        assertFalse(rec.justificativa.contains("Uma leitura possível"))
    }

    @Test fun duasOcorrenciasAindaNaoContamComoDificuldadeRecorrente() {
        val rec =
            recomendarTreino(
                calcularPerfil(
                    emptyList(),
                    emptyList(),
                    (1..2).map {
                        mapaConcentracao(it)
                    },
                    emptyList(),
                    agora,
                ),
            )
        assertEquals(Competencia.RISCO, rec.competencia)
        assertTrue(rec.justificativa.contains("Concentração da receita em poucos clientes"))
        assertTrue(rec.justificativa.contains("ainda não se repetiu"))
        assertFalse(rec.justificativa.contains("A dificuldade é recorrente."))
    }

    @Test fun semHistoricoRecomendaInvestigacaoSemFatosDeCaso() {
        val rec =
            recomendarTreino(
                calcularPerfil(emptyList(), emptyList(), emptyList(), emptyList(), agora),
            )
        assertEquals(Competencia.INVESTIGACAO, rec.competencia)
        assertEquals(TipoExercicioRapido.PROXIMA_PERGUNTA, rec.tipoRapido)
        assertTrue(rec.justificativa.contains("Ainda não há avaliações"))
        assertTrue(rec.justificativa.contains("ainda não foi gerado"))
        assertFalse(rec.justificativa.contains("R$"))
    }

    @Test fun notaFracaDeCapacidadeDePagamentoEscolheEssaCompetencia() {
        val nota = NotaCriterio(Criterio.CAPACIDADE_PAGAMENTO, 6, "trecho", "cobertura apertada")
        val sessao =
            SessaoAnalise(
                "a",
                "c",
                criadaEm = agora,
                atualizadaEm = agora,
                avaliacao = avaliacao(listOf(nota), agora),
            )
        val rec =
            recomendarTreino(
                calcularPerfil(listOf(sessao), emptyList(), emptyList(), emptyList(), agora),
            )
        assertEquals(Competencia.CAPACIDADE_PAGAMENTO, rec.competencia)
        assertTrue(rec.justificativa.contains("ainda não foi gerado"))
        assertFalse(
            Regex(
                "aprovar|recusar|negar",
                RegexOption.IGNORE_CASE,
            ).containsMatchIn(rec.justificativa),
        )
    }

    @Test fun descobertaFracaNaConversaEscolheInvestigacao() {
        val nota = NotaCriterioConversa("descoberta", 4, "perguntou pouco", emptyList())
        val sessao =
            SessaoConversa(
                "v",
                "c",
                criadaEm = agora,
                atualizadaEm = agora,
                avaliacao = AvaliacaoConversa(listOf(nota), 4, "resumo", emptyList(), agora),
            )
        val rec =
            recomendarTreino(
                calcularPerfil(emptyList(), listOf(sessao), emptyList(), emptyList(), agora),
            )
        assertEquals(Competencia.INVESTIGACAO, rec.competencia)
    }

    @Test fun revisaoPendenteDeConcentracaoTambemAlimentaOPerfil() {
        val revisoes =
            (1..3).map {
                revisao(
                    "r$it",
                    "s$it:concentracao_clientes",
                    "Concentração da receita em poucos clientes",
                )
            }
        val rec =
            recomendarTreino(calcularPerfil(emptyList(), emptyList(), emptyList(), revisoes, agora))
        assertEquals(Competencia.RISCO, rec.competencia)
        assertTrue(rec.justificativa.contains("Concentração da receita em poucos clientes"))
        assertTrue(rec.justificativa.contains("A dificuldade é recorrente."))
    }

    @Test fun exercicioRapidoNaoEntraNaD9NemComoCasoNovo() {
        val zona = ZoneId.of("America/Sao_Paulo")
        val quando =
            LocalDateTime
                .parse("2026-12-09T15:00")
                .atZone(zona)
                .toInstant()
                .toEpochMilli()
        val primeira = sessaoAvaliada("a1", "c-novo", quando)
        val repetida = sessaoAvaliada("a2", "c-novo", quando)
        val rapidos =
            listOf(
                concluirExercicioRapido(TipoExercicioRapido.RISCO_ADICIONAL, "ref-01", quando) { "e1" },
                concluirExercicioRapido(TipoExercicioRapido.RISCO_ADICIONAL, "ref-01", quando) { "e2" },
                concluirExercicioRapido(TipoExercicioRapido.DOCUMENTO_AUSENTE, "ref-07", quando) {
                    "e3"
                },
            )
        assertTrue(rapidos.all { !it.contaComoCasoNovo && !it.entraNaMetaDeSessoes })
        assertEquals(2, rapidos.count { it.casoReferenciaId == "ref-01" })

        val fontes = fontesDaD9(listOf(primeira, repetida), emptyList(), rapidos)
        assertEquals(listOf(primeira, repetida), fontes.analises)
        assertTrue(fontes.conversas.isEmpty())
        assertEquals(setOf("c-novo"), fontes.casosDasSessoes)
        assertFalse(fontes.casosDasSessoes.contains("ref-01"))
        assertFalse(fontes.casosDasSessoes.contains("ref-07"))

        val tempos =
            mapOf(
                "a1" to listOf(TrechoAtivo(0, 15 * 60_000)),
                "a2" to listOf(TrechoAtivo(0, 15 * 60_000)),
            )
        val d9 =
            metricasD9(
                emptyList(),
                fontes.analises,
                fontes.conversas,
                emptyList(),
                quando,
                zona,
                tempos,
                novoCiclo(quando, zona),
            )
        val ciclo = checkNotNull(d9.ciclo)
        assertEquals(2, d9.sessoesNaSemana)
        assertEquals(1, ciclo.casosNovos)
        assertEquals(1, ciclo.repeticoes)
    }

    @Test fun enunciadoNaoRevelaFatoOcultoNemALeituraERepetirGiraOCaso() {
        val biblioteca = carregarCasosReferencia { File("src/main/assets/$it").readText() }
        assertEquals(12, biblioteca.size)
        assertEquals(7, TipoExercicioRapido.entries.size)
        TipoExercicioRapido.entries.forEach { tipo ->
            val primeiro = montarExercicio(tipo, biblioteca, 0)
            val segundo = montarExercicio(tipo, biblioteca, 1)
            assertEquals(5, primeiro.minutos)
            assertTrue(primeiro.casoId != segundo.casoId)
            val item = biblioteca.single { it.caso.id == primeiro.casoId }
            val caso = item.caso
            val ref = item.referencia
            caso.fatosOcultos.forEach { fato ->
                assertFalse(primeiro.enunciado.contains(fato.descricao))
                assertFalse(primeiro.enunciado.contains(fato.gatilho))
                assertFalse(primeiro.enunciado.contains(fato.impacto))
            }
            assertFalse(primeiro.enunciado.contains(ref.objetivo))
            assertFalse(primeiro.enunciado.contains(primeiro.devolutiva))
            assertTrue(primeiro.devolutiva.isNotBlank())
            when (tipo) {
                TipoExercicioRapido.PROXIMA_PERGUNTA ->
                    assertFalse(
                        primeiro.enunciado.contains(ref.perguntasEssenciais.first().pergunta),
                    )
                TipoExercicioRapido.DOCUMENTO_AUSENTE ->
                    caso.documentosFaltantes.forEach {
                        assertFalse(primeiro.enunciado.contains(it))
                    }
                TipoExercicioRapido.RISCO_ADICIONAL ->
                    ref.riscosAplicaveis.forEach { assertFalse(primeiro.enunciado.contains(it)) }
                TipoExercicioRapido.REESCRITA ->
                    assertFalse(
                        primeiro.enunciado.contains(
                            ref.decisoesAlternativas
                                .first()
                                .sustentacao
                                .first(),
                        ),
                    )
                TipoExercicioRapido.DEFESA_OPOSTA -> {
                    val apresentada = ref.decisoesAlternativas.first()
                    val outra = ref.decisoesAlternativas.first { it.postura != apresentada.postura }
                    assertFalse(primeiro.enunciado.contains(outra.decisao))
                }
                TipoExercicioRapido.INCONSISTENCIA_FINANCEIRA ->
                    assertFalse(primeiro.enunciado.contains("não é receita"))
                TipoExercicioRapido.FATO_VS_INFERENCIA ->
                    assertFalse(primeiro.enunciado.contains("são conclusões"))
            }
        }
    }

    @Test fun registroEmArquivoNaoViraSessaoDeAnalise() =
        runBlocking {
            val arquivo = File.createTempFile("treino-rapido", ".json")
            arquivo.delete()
            try {
                val registro = RegistroTreinoArquivo(arquivo)
                assertTrue(registro.listar().isEmpty())
                val item =
                    concluirExercicioRapido(TipoExercicioRapido.FATO_VS_INFERENCIA, "ref-04", 50L) {
                        "id-1"
                    }
                registro.registrar(item)
                assertEquals(listOf(item), registro.listar())
                val texto = arquivo.readText()
                assertTrue(texto.contains("ref-04"))
                assertTrue(texto.contains("FATO_VS_INFERENCIA"))
                assertFalse(texto.contains("SessaoAnalise"))
                assertFalse(texto.contains("\"casoId\""))
                assertFalse(texto.contains("etapa"))
                assertFalse(File(arquivo.parentFile, "${arquivo.name}.tmp").exists())
            } finally {
                arquivo.delete()
            }
        }

    @Test fun parseFalhoNaoApagaOHistoricoEEscritasConcorrentesNaoSePerdem() =
        runBlocking {
            val arquivo = File.createTempFile("treino-corrupto", ".json")
            val original = "{ isto nao e uma lista"
            arquivo.writeText(original)
            try {
                val registro = RegistroTreinoArquivo(arquivo)
                try {
                    registro.listar()
                    fail("parse deveria falhar")
                } catch (
                    _: SerializationException,
                ) {
                }
                val item =
                    concluirExercicioRapido(TipoExercicioRapido.REESCRITA, "ref-01", 1L) { "novo" }
                try {
                    registro.registrar(item)
                    fail("não deveria sobrescrever")
                } catch (
                    _: SerializationException,
                ) {
                }
                assertEquals(original, arquivo.readText())
            } finally {
                arquivo.delete()
            }

            val limpo = File.createTempFile("treino-concorrente", ".json")
            limpo.delete()
            try {
                val registro = RegistroTreinoArquivo(limpo)
                coroutineScope {
                    listOf("a", "b", "c")
                        .map { id ->
                            async {
                                registro.registrar(
                                    concluirExercicioRapido(TipoExercicioRapido.REESCRITA, id, 1L) {
                                        id
                                    },
                                )
                            }
                        }.forEach { it.await() }
                }
                assertEquals(setOf("a", "b", "c"), registro.listar().map { it.id }.toSet())
                assertFalse(File(limpo.parentFile, "${limpo.name}.tmp").exists())
            } finally {
                limpo.delete()
            }
        }

    @Test fun criarSessaoPreencheModeloDoPapelEIdDeReferencia() {
        val config =
            ConfigApp(
                modelos =
                    MODELOS_PADRAO +
                        mapOf(Papel.AVALIADOR to "modelo-avaliador", Papel.PERSONA to "modelo-persona"),
            )
        val biblioteca = carregarCasosReferencia { File("src/main/assets/$it").readText() }
        biblioteca.forEach { item ->
            assertTrue(item.caso.id.startsWith(PREFIXO_CASO_REFERENCIA))
            assertEquals(item.caso.id, idCasoReferencia(item.caso.id))
        }
        assertNull(idCasoReferencia("3f1c0a2e-7b44-4d1a-9c10-caso-gerado"))

        val analise = novaSessaoAnalise("ref-08", config, 10L) { "sa" }
        assertEquals("modelo-avaliador", analise.modelo)
        assertEquals(VERSAO_PROMPT_ANALISE, analise.versaoPrompt)
        assertEquals("ref-08", analise.casoReferenciaId)
        assertEquals(Etapa.INVESTIGACAO, analise.etapa)

        val conversa = novaSessaoConversa("ref-08", config, 10L) { "sc" }
        assertEquals("modelo-persona", conversa.modelo)
        assertEquals(VERSAO_PROMPT_CONVERSA, conversa.versaoPrompt)
        assertEquals("ref-08", conversa.casoReferenciaId)

        val gerada = novaSessaoAnalise("3f1c0a2e-7b44-4d1a-9c10-caso-gerado", config, 10L) { "sg" }
        assertEquals("modelo-avaliador", gerada.modelo)
        assertNull(gerada.casoReferenciaId)

        val padrao = novaSessaoConversa("caso-gerado", ConfigApp(modelos = emptyMap()), 1L) { "x" }
        assertEquals(MODELOS_PADRAO.getValue(Papel.PERSONA), padrao.modelo)
        assertNull(padrao.casoReferenciaId)
    }

    private fun mapaConcentracao(i: Int) =
        MapaPontosCegos(
            "caso-$i",
            "sessao-$i",
            listOf("concentracao_clientes"),
            emptyList(),
            emptyList(),
            agora - i * dia,
        )

    private fun revisao(
        id: String,
        referencia: String,
        texto: String,
    ) = ItemRevisao(id, OrigemRevisao.PONTO_CEGO, referencia, texto, proximaEm = agora - dia)

    private fun analiseBoa(): SessaoAnalise {
        val notas =
            Criterio.entries.map {
                NotaCriterio(it, (it.maximo * 9) / 10, "trecho da análise", "ok")
            }
        return SessaoAnalise(
            "a1",
            "caso-1",
            criadaEm = agora - dia,
            atualizadaEm = agora - dia,
            avaliacao =
                avaliacao(
                    notas,
                    agora - dia,
                ),
        )
    }

    private fun avaliacao(
        notas: List<NotaCriterio>,
        em: Long,
    ) = Avaliacao(
        notas,
        notas.sumOf {
            it.pontos
        },
        emptyList(),
        emptyList(),
        emptyList(),
        emptyList(),
        em,
    )

    private fun conversaClara() =
        SessaoConversa(
            "conv-1",
            "caso-1",
            criadaEm = agora - dia,
            atualizadaEm = agora - dia,
            avaliacao =
                AvaliacaoConversa(
                    listOf(NotaCriterioConversa("clareza", 12, "ok", emptyList())),
                    12,
                    "resumo",
                    emptyList(),
                    agora - dia,
                ),
        )

    private fun sessaoAvaliada(
        id: String,
        caso: String,
        em: Long,
    ) = SessaoAnalise(
        id,
        caso,
        criadaEm = em,
        atualizadaEm = em,
        avaliacao = avaliacao(emptyList(), em),
    )
}
