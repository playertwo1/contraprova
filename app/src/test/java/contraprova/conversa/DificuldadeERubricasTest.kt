package contraprova.conversa

import contraprova.caso.Nivel
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class DificuldadeERubricasTest {
    private val sessao = SessaoConversa(id = "s1", criadaEm = 1, atualizadaEm = 1)

    @Test
    fun niveisSeguemATabelaDaFase() {
        assertEquals(listOf(1, 2, 3, 4, 5), REGRAS_NIVEL.map { it.nivel })
        assertEquals(listOf(12, 10, 8, 6, 5), REGRAS_NIVEL.map { it.paciencia })
        assertEquals(listOf(1, 2, 2, 3, 3), REGRAS_NIVEL.map { it.objecoesAtivas })
        assertEquals(listOf(3, 4, 5), REGRAS_NIVEL.filter { it.podeDesistir }.map { it.nivel })
        assertEquals(REGRAS_NIVEL.sortedByDescending { it.confiancaInicial }, REGRAS_NIVEL)
        assertEquals(REGRAS_NIVEL.sortedBy { it.quedaMaxima }, REGRAS_NIVEL)
        assertEquals(REGRAS_NIVEL.sortedBy { it.confiancaMinimaAcordo }, REGRAS_NIVEL)
        assertEquals(CONFIANCA_MINIMA, regrasNivel(3).confiancaMaximaDesistencia)
        assertEquals(CONFIANCA_MINIMA, regrasNivel(4).confiancaMaximaDesistencia)
        assertEquals(listOf(1, 3, 4), Nivel.entries.map(::nivelSugerido))
    }

    @Test
    fun perguntaGenericaBastaNoNivel1EFaltaNoNivel5() {
        assertTrue(regrasNivel(1).aceita(TipoPergunta.ABERTA))
        assertFalse(regrasNivel(1).aceita(TipoPergunta.NENHUMA))
        assertFalse(regrasNivel(3).aceita(TipoPergunta.ABERTA))
        assertFalse(regrasNivel(5).aceita(TipoPergunta.INVESTIGATIVA))
        assertTrue(regrasNivel(5).aceita(TipoPergunta.TECNICA_COM_IMPACTO))
    }

    @Test
    fun sessaoAntigaContinuaSemRegrasDeNivel() {
        val antiga = Json.decodeFromString<SessaoConversa>("""{"id":"a","nivelEncontro":5,"criadaEm":1,"atualizadaEm":1}""")
        assertNull(antiga.regras)
        assertEquals(12, antiga.limiteDeFalas(12))
        assertEquals(CONFIANCA_INICIAL, antiga.confiancaDePartida)
        assertEquals(5, antiga.copy(nivelDificuldade = 5).limiteDeFalas(12))
    }

    @Test
    fun cadaRubricaSomaCemETemDescobertaEEtica() {
        RUBRICAS_CONVERSA.forEach { r ->
            assertEquals(r.id, 100, r.criterios.sumOf { it.maximo })
            assertEquals(r.id, 20, r.criterios.single { it.id == r.criterioDescoberta }.maximo)
            assertTrue(r.id, r.criterios.any { it.id == r.criterioEtica })
        }
        val ids = RUBRICAS_CONVERSA.flatMap { r -> r.criterios.map { it.id } }
        assertEquals("critério repetido entre réguas misturaria médias", ids.size, ids.toSet().size)
    }

    @Test
    fun rubricaVemDaSituacaoEAvaliacaoAntigaFicaNaConsultiva() {
        fun encontro(situacao: String) = sessao.copy(origem = OrigemConversa.ENCONTRO, situacaoId = situacao, nivelDificuldade = 3)
        assertEquals(RUBRICA_CONSULTIVA, sessao.rubrica())
        assertEquals(RUBRICA_COBRANCA, encontro("cobranca_atraso").rubrica())
        assertEquals(RUBRICA_PROSPECCAO, encontro("falta_interesse").rubrica())
        assertEquals(RUBRICA_CONSULTIVA, encontro("renovacao").rubrica())
        assertEquals(
            "encontro começado antes da C25 segue na régua com que foi jogado",
            RUBRICA_CONSULTIVA,
            encontro("cobranca_atraso").copy(nivelDificuldade = null).rubrica(),
        )
        val antiga = AvaliacaoConversa(emptyList(), 70, "r", emptyList(), 1)
        assertEquals(RUBRICA_CONSULTIVA, encontro("falta_interesse").copy(avaliacao = antiga).rubrica())
    }
}
