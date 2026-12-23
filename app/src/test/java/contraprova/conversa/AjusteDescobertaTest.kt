package contraprova.conversa

import contraprova.caso.*
import contraprova.ia.ErroIa
import contraprova.ia.Papel
import contraprova.ia.ProvedorIa
import contraprova.ia.TipoErroIa
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Test

/** F01: toda redução automática da nota guarda original, teto e razão, e a justificativa não fica contraditória. */
class AjusteDescobertaTest {
    private class Falso(
        private val saida: String? = null,
        private val falha: Throwable? = null,
    ) : ProvedorIa {
        override suspend fun gerarJson(
            papel: Papel,
            prompt: String,
            schema: String,
            timeoutSegundos: Long,
        ): String {
            falha?.let { throw it }
            return saida!!
        }
    }

    private val criterios = AvaliadorConversaIa(Falso("{}"), { 0 }).criterios

    private fun avaliacao(notaDescoberta: Int): String {
        val notas =
            criterios.joinToString(",") {
                val nota = if (it.id == "descoberta") notaDescoberta else 1
                """{"criterioId":"${it.id}","nota":$nota,"justificativa":"Conduziu muito bem","mensagens":["g1"]}"""
            }
        return """{"criterios":[$notas],"resumo":"Conversa fictícia","comentarios":[]}"""
    }

    private suspend fun avaliar(
        revelados: List<String>,
        notaDescoberta: Int,
    ): AvaliacaoConversa =
        AvaliadorConversaIa(Falso(avaliacao(notaDescoberta)), {
            8
        }).avaliar(caso(), sessao(revelados))

    @Test fun reducaoGuardaNotaOriginalTetoERazaoERecalculaOTotal() =
        runBlocking {
            val a = avaliar(emptyList(), 18)
            val d = a.criterios.single { it.criterioId == "descoberta" }
            assertEquals(8, d.nota)
            assertEquals(18, d.notaOriginal)
            assertEquals(8, d.teto)
            assertTrue(d.razaoAjuste!!.contains("0 de 2 fatos ocultos"))
            assertEquals(8 + 5, a.total)
            assertEquals(a.criterios.sumOf { it.nota }, a.total)
        }

    @Test fun justificativaGanhaFraseDoAjusteEFicaCoerenteComANotaFinal() =
        runBlocking {
            val d = avaliar(listOf("f1"), 19).criterios.single { it.criterioId == "descoberta" }
            assertEquals(14, d.nota)
            assertTrue(d.justificativa.startsWith("Conduziu muito bem"))
            assertTrue(d.justificativa.contains("Nota ajustada pelo app de 19 para 14"))
            assertTrue(d.justificativa.contains("1 de 2 fatos ocultos"))
        }

    @Test fun notaDentroDoTetoNaoGeraAjusteNemFraseExtra() =
        runBlocking {
            val a = avaliar(listOf("f1", "f2"), 20)
            val d = a.criterios.single { it.criterioId == "descoberta" }
            assertEquals(20, d.nota)
            assertNull(d.notaOriginal)
            assertNull(d.teto)
            assertNull(d.razaoAjuste)
            assertEquals("Conduziu muito bem", d.justificativa)
            assertTrue(a.criterios.none { it.razaoAjuste != null })
            assertTrue(a.criterios.all { textoAjusteConversa(it) == null })
        }

    @Test fun todaReducaoAutomaticaVemExplicada() =
        runBlocking {
            for (reveladosQtd in 0..1) {
                for (nota in 9..20) {
                    val a = avaliar(listOf("f1", "f2").take(reveladosQtd), nota)
                    a.criterios.forEach { c ->
                        if (c.notaOriginal != null) {
                            assertTrue(c.nota < c.notaOriginal)
                            assertNotNull(c.teto)
                            assertFalse(c.razaoAjuste.isNullOrBlank())
                            assertNotNull(textoAjusteConversa(c))
                            assertTrue(c.justificativa.contains("ajustada pelo app", ignoreCase = true))
                        }
                    }
                }
            }
        }

    @Test fun textoDaTelaMostraOriginalTetoERazao() =
        runBlocking {
            val d = avaliar(emptyList(), 18).criterios.single { it.criterioId == "descoberta" }
            val texto = textoAjusteConversa(d)!!
            assertTrue(texto.contains("de 18 para 8"))
            assertTrue(texto.contains("teto 8"))
            assertTrue(texto.contains("0 de 2 fatos ocultos"))
        }

    @Test fun avaliacaoAntigaSemCamposDeAjusteContinuaLegivel() {
        val antiga =
            kotlinx.serialization.json.Json.decodeFromString<NotaCriterioConversa>(
                """{"criterioId":"descoberta","nota":8,"justificativa":"ok","mensagens":["g1"]}""",
            )
        assertNull(antiga.notaOriginal)
        assertNull(textoAjusteConversa(antiga))
    }

    @Test fun errosDoProvedorChegamComOTipoOriginalEFormatoInvalidoSoParaRespostaInvalida() =
        runBlocking {
            listOf(
                TipoErroIa.SEM_INTERNET,
                TipoErroIa.AUTENTICACAO,
                TipoErroIa.COTA,
            ).forEach { tipo ->
                val original = ErroIa("falha", tipo)
                try {
                    AvaliadorConversaIa(Falso(falha = original), {
                        1
                    }).avaliar(caso(), sessao(emptyList()))
                    fail("esperava ErroIa")
                } catch (
                    e: ErroIa,
                ) {
                    assertSame(original, e)
                }
            }
            try {
                AvaliadorConversaIa(Falso(falha = CancellationException("cancelado")), {
                    1
                }).avaliar(caso(), sessao(emptyList()))
                fail("cancelamento engolido")
            } catch (
                _: CancellationException,
            ) {
            }
            try {
                AvaliadorConversaIa(Falso("não é json"), { 1 }).avaliar(caso(), sessao(emptyList()))
                fail("esperava ErroIa")
            } catch (
                e: ErroIa,
            ) {
                assertEquals(TipoErroIa.AVALIACAO_INVALIDA, e.tipo)
            }
        }

    private fun sessao(revelados: List<String>) =
        SessaoConversa(
            "s",
            "c",
            persona =
                PersonaCliente(
                    "Ana",
                    40,
                    "Sócia",
                    "prudente",
                    "direta",
                    listOf(
                        "caixa",
                    ),
                    emptyList(),
                    listOf("garantias"),
                    "promessa",
                ),
            mensagens = listOf(Mensagem("g1", Autor.GERENTE, "Como está o caixa?", 1)),
            fatosRevelados = revelados,
            criadaEm = 1,
            atualizadaEm = 1,
        )

    private fun caso() =
        Caso(
            "c",
            Empresa(
                "Fictícia",
                "Fictícia LTDA",
                "serviços",
                "Cidade/BR",
                2000,
                5,
                "Negócio fictício",
            ),
            Nivel.INICIANTE,
            false,
            Pedido(
                "capital",
                1000,
                12,
                "caixa",
                0,
            ),
            Dre("2025", 10000, 0, 10000, 5000, 2000, 3000, 0, 0, 3000),
            Balanco("2025", 1, 1, 2, 1, 0, 1, 2, 30, 20, 0),
            FluxoCaixa(
                "2025",
                3000,
                0,
                0,
            ),
            emptyList(),
            emptyList(),
            emptyList(),
            listOf(
                FatoOculto("f1", "Fato um", "gatilho um", "alto"),
                FatoOculto("f2", "Fato dois", "gatilho dois", "alto"),
            ),
            1,
        )
}
