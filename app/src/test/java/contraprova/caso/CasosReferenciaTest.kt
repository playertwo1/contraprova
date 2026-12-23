package contraprova.caso

import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test
import java.io.File

class CasosReferenciaTest {
    private fun lerAsset(caminho: String) = File("src/main/assets/$caminho").readText(Charsets.UTF_8)

    private val biblioteca by lazy { carregarCasosReferencia(::lerAsset) }

    @Test fun carregaOsDozeCasosComIdsUnicosSemRede() {
        assertEquals(12, biblioteca.size)
        assertEquals(12, biblioteca.map { it.caso.id }.toSet().size)
        biblioteca.forEach { assertEquals(it.caso.id, it.referencia.id) }
    }

    @Test fun todosOsCasosPassamNaValidacaoDoApp() {
        biblioteca.forEach {
            // Os dossiês têm data-base em 31/12/2025; o ano é fixo para o teste não depender do relógio.
            val falhas = validarCaso(it.caso, anoReferencia = 2025)
            assertTrue("${it.caso.id}: $falhas", falhas.isEmpty())
        }
    }

    @Test fun distribuicaoEQuatroSaudaveisQuatroLimitrofesQuatroFrageis() {
        val porSituacao = biblioteca.groupingBy { it.referencia.situacao }.eachCount()
        assertEquals(
            mapOf(
                SituacaoReferencia.SAUDAVEL to 4,
                SituacaoReferencia.LIMITROFE to 4,
                SituacaoReferencia.FRAGIL to 4,
            ),
            porSituacao,
        )
    }

    @Test fun coberturaDeCadaCasoEstaNaFaixaDaSuaSituacao() {
        biblioteca.forEach {
            val faixa =
                when (it.referencia.situacao) {
                    SituacaoReferencia.SAUDAVEL -> SituacaoCredito.SAUDAVEL
                    SituacaoReferencia.LIMITROFE -> SituacaoCredito.LIMITROFE
                    SituacaoReferencia.FRAGIL -> SituacaoCredito.FRAGIL
                }
            val cobertura = coberturaDivida(it.caso)
            assertTrue(
                "${it.caso.id}: cobertura $cobertura",
                cobertura >= faixa.coberturaMinima && cobertura <= faixa.coberturaMaxima,
            )
            if (faixa !=
                SituacaoCredito.SAUDAVEL
            ) {
                assertTrue(
                    "${it.caso.id}: $cobertura",
                    cobertura < faixa.coberturaMaxima,
                )
            }
        }
    }

    @Test fun cobreOsOitoTemasObrigatorios() {
        assertEquals(TemaReferencia.entries.toSet(), biblioteca.map { it.referencia.tema }.toSet())
        assertEquals(8, TemaReferencia.entries.size)
    }

    @Test fun variaSetorENivel() {
        assertEquals("setores repetidos", 12, biblioteca.map { it.caso.empresa.setor }.toSet().size)
        assertEquals(Nivel.entries.toSet(), biblioteca.map { it.caso.nivel }.toSet())
        biblioteca
            .groupingBy { it.caso.nivel }
            .eachCount()
            .values
            .forEach { assertTrue(it >= 3) }
        assertTrue(biblioteca.any { it.caso.incomum } && biblioteca.any { !it.caso.incomum })
        // Cada situação aparece em mais de um nível, para o nível não denunciar a resposta.
        SituacaoReferencia.entries.forEach { s ->
            assertTrue(
                s.name,
                biblioteca
                    .filter {
                        it.referencia.situacao == s
                    }.map { it.caso.nivel }
                    .toSet()
                    .size >=
                    2,
            )
        }
    }

    @Test fun todaReferenciaTemAoMenosDuasDecisoesAlternativasEPosturasOpostas() {
        biblioteca.forEach { (caso, ref) ->
            assertTrue("${caso.id}: decisões", ref.decisoesAlternativas.size >= 2)
            val posturas = ref.decisoesAlternativas.map { it.postura }.toSet()
            assertTrue("${caso.id}: falta recusa", PosturaDecisao.RECUSAR in posturas)
            assertTrue("${caso.id}: falta aprovação", posturas.any { it != PosturaDecisao.RECUSAR })
            ref.decisoesAlternativas.forEach {
                assertTrue("${caso.id}: decisão vazia", it.decisao.isNotBlank())
                assertTrue(
                    "${caso.id}: ${it.postura} pouco sustentada",
                    it.sustentacao.size >= 2 && it.sustentacao.all { a -> a.length >= 40 },
                )
            }
        }
    }

    @Test fun referenciaTemObjetivoPerguntasRiscosERubricaCompletos() {
        biblioteca.forEach { (caso, ref) ->
            assertTrue("${caso.id}: objetivo", ref.objetivo.length >= 60)
            assertTrue(
                "${caso.id}: perguntas",
                ref.perguntasEssenciais.size >= 3 &&
                    ref.perguntasEssenciais.all {
                        it.pergunta.endsWith("?") &&
                            it.porQueImporta.isNotBlank()
                    },
            )
            assertTrue(
                "${caso.id}: riscos",
                ref.riscosAplicaveis.size >= 3 && ref.riscosAplicaveis.all { it.isNotBlank() },
            )
            assertTrue(
                "${caso.id}: rubrica",
                ref.rubrica.size >= 4 &&
                    ref.rubrica.all {
                        it.criterio.isNotBlank() &&
                            it.descricao.isNotBlank() &&
                            it.peso in 1..3
                    },
            )
            assertTrue("${caso.id}: peso total", ref.rubrica.sumOf { it.peso } >= 8)
        }
    }

    @Test fun perguntasApontamParaFatosExistentesETodoFatoTemUmaPergunta() {
        biblioteca.forEach { (caso, ref) ->
            val ids = caso.fatosOcultos.map { it.id }.toSet()
            val reveladas = ref.perguntasEssenciais.mapNotNull { it.revelaFatoId }
            assertTrue("${caso.id}: fato inexistente em $reveladas", reveladas.all { it in ids })
            assertEquals("${caso.id}: fato sem pergunta", ids, reveladas.toSet())
            assertTrue("${caso.id}: fatos ocultos", caso.fatosOcultos.size in 2..4)
        }
    }

    @Test fun textosNaoTemTokensDeTemplateNemMarcasDeEmpresaReal() {
        biblioteca.forEach { (caso, ref) ->
            val tudo =
                Json.encodeToString(Caso.serializer(), caso) +
                    Json.encodeToString(ReferenciaCaso.serializer(), ref)
            assertFalse(
                "${caso.id}: token pendente",
                tudo.contains("@COB@") || tudo.contains("@GARV@") || tudo.contains("@MARGEM@"),
            )
            assertTrue(
                "${caso.id}: credores devem ser fictícios",
                caso.dividas.all {
                    it.credor.contains("fictíci")
                },
            )
        }
    }

    @Test fun respostasDaReferenciaNaoVazamParaODossie() {
        biblioteca.forEach { (caso, ref) ->
            val dossie = Json.encodeToString(Caso.serializer(), caso)
            assertFalse(
                dossie.contains("decisoesAlternativas") ||
                    dossie.contains("rubrica") ||
                    dossie.contains("perguntasEssenciais"),
            )
            ref.decisoesAlternativas.forEach {
                assertFalse("${caso.id}: decisão no dossiê", dossie.contains(it.decisao))
            }
            assertFalse("${caso.id}: objetivo no dossiê", dossie.contains(ref.objetivo))
        }
    }

    @Test fun idsDivergentesEntreCasoEReferenciaFalham() {
        val trocado: (String) -> String = { caminho ->
            when (caminho) {
                "$PASTA_CASOS_REFERENCIA/indice.json" -> """["ref-01"]"""
                "$PASTA_CASOS_REFERENCIA/ref-01.caso.json" ->
                    lerAsset(
                        "$PASTA_CASOS_REFERENCIA/ref-02.caso.json",
                    )
                else -> lerAsset(caminho)
            }
        }
        try {
            carregarCasosReferencia(trocado)
            fail("esperava IllegalArgumentException")
        } catch (
            _: IllegalArgumentException,
        ) {
        }
    }

    @Test fun abrirCasoReferenciaSalvaUmaVezENaoSobrescreveProgresso() =
        runBlocking {
            val arquivo = ArquivoEmMemoria()
            val original = biblioteca.first().caso
            val salvo = garantirCasoReferenciaSalvo(original, arquivo) { 777L }
            assertEquals(777L, salvo.criadoEm)
            assertEquals(salvo, arquivo.buscar(original.id))
            arquivo.marcarFraco(original.id, "Números estranhos", 5L)
            val reaberto = garantirCasoReferenciaSalvo(original, arquivo) { 999L }
            assertEquals(777L, reaberto.criadoEm)
            assertNotNull(reaberto.fraco)
            assertEquals(1, arquivo.listar().size)
        }

    @Test fun carregarDossiesReferenciaLeApenasIndiceEDossiesSemReferencias() {
        val caminhosLidos = mutableListOf<String>()
        val dossies =
            carregarDossiesReferencia { caminho ->
                caminhosLidos += caminho
                lerAsset(caminho)
            }
        assertEquals(12, dossies.size)
        assertEquals(13, caminhosLidos.size)
        assertTrue(caminhosLidos.none { it.endsWith(".referencia.json") })
        assertEquals(12, dossies.map { it.id }.toSet().size)
    }

    @Test fun carregarDossiesReferenciaFalhaQuandoIdDivergeDoIndice() {
        val trocado: (String) -> String = { caminho ->
            when (caminho) {
                "$PASTA_CASOS_REFERENCIA/indice.json" -> """["ref-01"]"""
                "$PASTA_CASOS_REFERENCIA/ref-01.caso.json" ->
                    lerAsset("$PASTA_CASOS_REFERENCIA/ref-02.caso.json")
                else -> lerAsset(caminho)
            }
        }
        try {
            carregarDossiesReferencia(trocado)
            fail("esperava IllegalArgumentException")
        } catch (_: IllegalArgumentException) {
        }
    }

    @Test fun cacheDossiesReferenciaReaproveitaListaENaoCacheiaFalha() =
        runBlocking {
            CacheDossiesReferencia.limparParaTeste()
            var leituras = 0
            try {
                CacheDossiesReferencia.carregar {
                    leituras++
                    throw IllegalStateException("erro transitório")
                }
                fail("esperava falha na primeira tentativa")
            } catch (_: IllegalStateException) {
            }
            assertEquals(1, leituras)

            val primeira =
                CacheDossiesReferencia.carregar { caminho ->
                    leituras++
                    lerAsset(caminho)
                }
            assertEquals(12, primeira.size)
            assertEquals(14, leituras)

            val segunda =
                CacheDossiesReferencia.carregar { caminho ->
                    leituras++
                    lerAsset(caminho)
                }
            assertEquals(primeira, segunda)
            assertEquals(14, leituras)
            CacheDossiesReferencia.limparParaTeste()
        }

    private class ArquivoEmMemoria : ArquivoCasos {
        private val casos = linkedMapOf<String, Caso>()

        override suspend fun salvar(caso: Caso) {
            casos[caso.id] = caso
        }

        override suspend fun buscar(id: String): Caso? = casos[id]

        override suspend fun listar(): List<Caso> = casos.values.sortedByDescending { it.criadoEm }

        override suspend fun marcarFraco(
            id: String,
            motivo: String,
            agora: Long,
        ) {
            casos[id]?.let { casos[id] = it.copy(fraco = MotivoFraco(motivo, agora)) }
        }
    }
}
