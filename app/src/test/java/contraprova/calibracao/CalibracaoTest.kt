package contraprova.calibracao

import contraprova.analise.Avaliacao
import contraprova.analise.Criterio
import contraprova.analise.NotaCriterio
import contraprova.analise.SessaoAnalise
import contraprova.conversa.AvaliacaoConversa
import contraprova.conversa.NotaCriterioConversa
import contraprova.conversa.RUBRICA_COBRANCA
import contraprova.conversa.RUBRICA_CONSULTIVA
import contraprova.conversa.SessaoConversa
import contraprova.conversa.paraAvaliador
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.ZoneOffset

class CalibracaoTest {
    private val dia = 24L * 60 * 60 * 1000

    @Test
    fun toleranciaSegueOCheckpoint() {
        val analise = Criterio.entries.associate { it to toleranciaDoCriterio(it.maximo) }
        assertEquals(listOf(3, 2, 2, 1, 1), Criterio.entries.map(analise::getValue))
        assertEquals(listOf(2, 2, 1, 1, 1, 1), RUBRICA_CONSULTIVA.criterios.map { toleranciaDoCriterio(it.maximo) })
    }

    @Test
    fun fichasSomamCemPontos() {
        assertEquals(100, FICHA_ANALISE.sumOf { it.maximo })
        assertEquals(100, conversa("a").fichaDaRubrica().sumOf { it.maximo })
    }

    @Test
    fun comparacaoSoExisteComAsDuasNotas() {
        val notada = analise("a", autor = 20, ia = 25)
        assertEquals(5, notada.comparacaoComAutor().first().diferenca)
        assertTrue(notada.copy(avaliacao = null).comparacaoComAutor().isEmpty())
        assertTrue(notada.copy(calibracao = null).comparacaoComAutor().isEmpty())
    }

    @Test
    fun resumoMedeErroMedioESentidoPorCriterio() {
        val grupo =
            resumirCalibracao(
                (1..5).map { analise("a$it", autor = 20, ia = 20 + it, quando = it * dia) },
                emptyList(),
                ZoneOffset.UTC,
            ).single()
        val capacidade = grupo.criterios.single { it.nome == Criterio.CAPACIDADE_PAGAMENTO.rotulo }

        assertEquals(5, grupo.sessoes)
        assertEquals(5, grupo.dias)
        assertEquals(3.0, capacidade.erroMedio, 0.001)
        assertEquals(0.1, capacidade.erroNormalizado, 0.001)
        assertTrue("média 3 com tolerância 3", capacidade.dentroDaTolerancia)
        assertTrue(capacidade.sempreNoMesmoSentido)
        assertEquals("Perto: 3,0 de diferença, até 3 é aceitável, IA sempre acima", textoResumoCriterio(capacidade))
    }

    @Test
    fun poucasSessoesNaoAcusamSentidoFixo() {
        val grupo = resumirCalibracao((1..4).map { analise("a$it", autor = 10, ia = 20) }, emptyList()).single()
        assertFalse(grupo.criterios.first().sempreNoMesmoSentido)
        assertFalse(grupo.criterios.first().dentroDaTolerancia)
    }

    @Test
    fun reguasVersoesEModelosNaoSeMisturam() {
        val base = analise("a", autor = 20, ia = 20, quando = 1)
        val grupos =
            resumirCalibracao(
                listOf(
                    base,
                    base.copy(id = "b", calibracao = base.calibracao!!.copy(versaoAvaliador = "v2", criadaEm = 9)),
                    base.copy(id = "c", calibracao = base.calibracao!!.copy(modeloAvaliador = "outro", criadaEm = 5)),
                ),
                listOf(conversa("d").copy(calibracao = notaConversa(12, quando = 7))),
            )
        assertEquals(listOf("v2", "v1", "v1", "v1"), grupos.map { it.versaoAvaliador })
        assertEquals(listOf("Análise", RUBRICA_CONSULTIVA.nome, "Análise", "Análise"), grupos.map { it.regua })
    }

    @Test
    fun conversaUsaAReguaDaAvaliacao() {
        val cobranca = conversa("a", RUBRICA_COBRANCA.id, RUBRICA_COBRANCA.criterioDescoberta)
        val notada = cobranca.copy(calibracao = NotaAutor(mapOf(RUBRICA_COBRANCA.criterioDescoberta to 9), criadaEm = 1))
        assertEquals("Diagnóstico da dívida", notada.comparacaoComAutor().single().nome)
        assertEquals(RUBRICA_COBRANCA.nome, resumirCalibracao(emptyList(), listOf(notada)).single().regua)
    }

    @Test
    fun avaliadorNuncaRecebeAsNotasDoGerente() {
        val limpa =
            conversa("a")
                .copy(calibracao = notaConversa(3), fichaPendente = true, opiniaoIa = OpiniaoIa(mapOf("cliente_real" to 1), "Fraco", 1))
                .paraAvaliador()
        val json = Json.encodeToString(contraprova.conversa.SessaoParaAvaliador.serializer(), limpa)
        assertFalse("calibracao" in json)
        assertFalse("opiniaoIa" in json)
        assertFalse("fichaPendente" in json)
        assertFalse("Fraco" in json)
    }

    @Test
    fun fichaPendenteEscondeANotaForaDoResultado() {
        val avaliada = conversa("a")
        assertEquals(12, avaliada.avaliacaoVisivel?.total)
        assertNull(avaliada.copy(fichaPendente = true).avaliacaoVisivel)
        assertNull(analise("a", 1, 2).copy(fichaPendente = true).avaliacaoVisivel)
    }

    @Test
    fun sessaoAntigaSemNotasContinuaLegivel() {
        val antiga = Json.encodeToString(SessaoAnalise.serializer(), SessaoAnalise("a", "c", criadaEm = 1, atualizadaEm = 1))
        assertFalse("calibracao" in antiga)
        assertNull(Json.decodeFromString(SessaoAnalise.serializer(), antiga).calibracao)
        val notada = analise("b", 10, 12)
        val texto = Json.encodeToString(SessaoAnalise.serializer(), notada)
        assertEquals(notada, Json.decodeFromString(SessaoAnalise.serializer(), texto))
    }

    @Test
    fun comparacaoEscritaDizQuemFicouAcima() {
        assertEquals("Você 10, IA 10: iguais", textoComparacao(ComparacaoCriterio("x", 20, 10, 10)))
        assertEquals("Você 10, IA 12: perto", textoComparacao(ComparacaoCriterio("x", 20, 10, 12)))
        assertEquals("Você 10, IA 15: IA 5 acima", textoComparacao(ComparacaoCriterio("x", 20, 10, 15)))
        assertEquals("Você 10, IA 5: IA 5 abaixo", textoComparacao(ComparacaoCriterio("x", 20, 10, 5)))
    }

    private fun analise(
        id: String,
        autor: Int,
        ia: Int,
        quando: Long = 1,
    ) = SessaoAnalise(
        id = id,
        casoId = "c",
        avaliacao =
            Avaliacao(
                listOf(NotaCriterio(Criterio.CAPACIDADE_PAGAMENTO, ia, "trecho", "comentário")),
                ia,
                emptyList(),
                emptyList(),
                emptyList(),
                emptyList(),
                1,
            ),
        criadaEm = 1,
        atualizadaEm = 1,
        calibracao = NotaAutor(mapOf(Criterio.CAPACIDADE_PAGAMENTO.name to autor), "", quando, "v1", "modelo"),
    )

    private fun notaConversa(
        nota: Int,
        quando: Long = 1,
    ) = NotaAutor(mapOf("descoberta" to nota), "", quando, "v1", "modelo")

    private fun conversa(
        id: String,
        reguaId: String = RUBRICA_CONSULTIVA.id,
        criterio: String = "descoberta",
    ) = SessaoConversa(
        id = id,
        avaliacao =
            AvaliacaoConversa(
                listOf(NotaCriterioConversa(criterio, 12, "Porque sim", emptyList())),
                12,
                "Resumo",
                emptyList(),
                1,
                rubricaId = reguaId,
            ),
        criadaEm = 1,
        atualizadaEm = 1,
    )
}
