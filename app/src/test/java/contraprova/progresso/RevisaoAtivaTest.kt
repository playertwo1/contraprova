package contraprova.progresso

import contraprova.analise.Avaliacao
import contraprova.analise.SessaoAnalise
import contraprova.conversa.Autor
import contraprova.conversa.AvaliacaoConversa
import contraprova.conversa.Mensagem
import contraprova.conversa.SessaoConversa
import contraprova.conversa.repetirAPartirDe
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDateTime
import java.time.ZoneId

/** M15 e M10: intervalo pela dificuldade, leitura de revisão antiga e repetição fora dos casos novos. */
class RevisaoAtivaTest {
    private val json = Json { ignoreUnknownKeys = true }
    private val zona = ZoneId.of("America/Sao_Paulo")

    @Test fun intervaloCresceNaOrdemDaDificuldade() {
        for (etapa in 0..4) {
            val esperas = RespostaRevisao.entries.map { intervaloDaResposta(it, etapa) }
            assertEquals(esperas.sorted(), esperas)
            assertEquals(esperas.toSet().size, esperas.size)
            assertTrue(esperas.zipWithNext().all { (menor, maior) -> menor < maior })
        }
        val agora = 1_000_000L
        val item =
            ItemRevisao(
                "r",
                OrigemRevisao.PONTO_CEGO,
                "s1:ciclo_caixa",
                "Explicação do ciclo de caixa",
                proximaEm = agora,
            )
        val pelosDeltas =
            RespostaRevisao.entries.map { resposta ->
                responder(item, resposta, agora).proximaEm -
                    agora
            }
        assertEquals(RespostaRevisao.entries.map { intervaloDaResposta(it, 0) }, pelosDeltas)
        assertTrue(
            pelosDeltas.zipWithNext().all { (naoLembrei, maisFacil) ->
                naoLembrei < maisFacil
            },
        )
    }

    @Test fun revisaoAntigaContinuaLegivelENaoEntraNaRetencao() {
        val bruto = """{"id":"r1","origem":"PONTO_CEGO","referencia":"s1:ciclo_caixa","texto":"Perguntar o ciclo de caixa antes de opinar sobre o crédito","etapa":1,"proximaEm":99}"""
        val antiga = json.decodeFromString<ItemRevisao>(bruto)
        assertEquals("Perguntar o ciclo de caixa antes de opinar sobre o crédito", antiga.texto)
        assertEquals(antiga.texto, explicacaoDaRevisao(antiga))
        assertNull(antiga.resposta)
        assertTrue(antiga.respostas.isEmpty())
        val pergunta = perguntaDaRevisao(antiga)
        assertTrue(pergunta.startsWith("O que você investigaria"))
        assertFalse(pergunta.contains("antes de opinar"))
        assertEquals(listOf(antiga), pendentes(listOf(antiga), 99))
        assertEquals(0, retencaoDe(listOf(antiga)).total)
        assertEquals(
            "Ainda não há respostas para calcular a retenção.",
            textoRetencao(retencaoDe(listOf(antiga))),
        )

        val seguida = concluir(antiga, 99)
        assertEquals(2, seguida.etapa)
        assertEquals(antiga.texto, seguida.texto)
        assertFalse(seguida.concluido)

        val respondida = responder(antiga, RespostaRevisao.NAO_LEMBREI, 99)
        val retencao = retencaoDe(listOf(antiga, respondida))
        assertEquals(1, retencao.total)
        assertEquals(1.0, retencao.taxa(RespostaRevisao.NAO_LEMBREI)!!, 0.0)
        assertEquals(0.0, retencao.taxa(RespostaRevisao.FACIL)!!, 0.0)
        assertTrue(textoRetencao(retencao).contains("Não lembrei: 1 de 1"))
        assertEquals(
            respondida,
            json.decodeFromString<ItemRevisao>(
                json.encodeToString(ItemRevisao.serializer(), respondida),
            ),
        )
    }

    @Test fun repeticaoFicaForaDosCasosNovosERespeitaAMarca() {
        val quando = em("2026-11-24")
        val original =
            SessaoConversa(
                "orig",
                "c1",
                mensagens =
                    listOf(
                        Mensagem("m0", Autor.GERENTE, "Qual o prazo?", 1),
                        Mensagem("m1", Autor.CLIENTE, "Quarenta dias.", 2),
                    ),
                criadaEm = 1,
                atualizadaEm = 2,
            )
        val foto = original.copy(mensagens = original.mensagens.toList())
        val repeticao = repetirAPartirDe(original, "m0", "rep", quando)!!
        assertEquals(foto, original)
        assertEquals("orig", repeticao.tentativaDe)

        val avaliada =
            repeticao.copy(
                avaliacao = AvaliacaoConversa(emptyList(), 50, "", emptyList(), quando),
            )
        val solta =
            SessaoConversa(
                "solta",
                "c8",
                avaliacao = AvaliacaoConversa(emptyList(), 60, "", emptyList(), quando),
                criadaEm = 1,
                atualizadaEm = 1,
            )
        val analise =
            SessaoAnalise(
                "A1",
                "c1",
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
                        quando,
                    ),
            )

        val soRepeticao = semana(emptyList(), listOf(avaliada), quando)
        assertEquals(0, soRepeticao.casosNovos)
        assertEquals(1, soRepeticao.repeticoes)
        assertFalse(avaliada.id in casosNovosIds(emptyList(), listOf(avaliada)))

        val comAnalise =
            semana(
                listOf(analise),
                listOf(
                    original.copy(
                        avaliacao = AvaliacaoConversa(emptyList(), 70, "", emptyList(), quando),
                    ),
                    avaliada,
                    solta,
                ),
                quando,
            )
        assertEquals(1, comAnalise.casosNovos)
        assertEquals(1, comAnalise.repeticoes)

        val choque =
            SessaoAnalise(
                "rep",
                "c2",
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
                        quando,
                    ),
            )
        val ids = casosNovosIds(listOf(analise, choque), listOf(avaliada))
        assertTrue("A1" in ids)
        assertFalse("rep" in ids)
    }

    private fun em(data: String): Long =
        LocalDateTime
            .parse("${data}T12:00")
            .atZone(zona)
            .toInstant()
            .toEpochMilli()

    private fun semana(
        analises: List<SessaoAnalise>,
        conversas: List<SessaoConversa>,
        quando: Long,
    ) = metricasD9(
        emptyList(),
        analises,
        conversas,
        emptyList(),
        quando + 86_400_000L,
        zona,
        emptyMap(),
        novoCiclo(em("2026-11-23"), zona),
    ).ciclo!!.semanas.first()
}
