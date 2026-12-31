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
        var ultimoPrompt: String = ""
            private set

        override suspend fun gerarJson(
            papel: Papel,
            prompt: String,
            schema: String,
            timeoutSegundos: Long,
        ): String {
            ultimoPrompt = prompt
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

    @Test fun tetoDescobertaCalibradoPorNivelEPromptInformaAlvo() =
        runBlocking {
            val caso4 =
                caso().copy(
                    fatosOcultos =
                        listOf(
                            FatoOculto("f1", "Fato um", "gatilho um", "alto"),
                            FatoOculto("f2", "Fato dois", "gatilho dois", "alto"),
                            FatoOculto("f3", "Fato três", "gatilho três", "alto"),
                            FatoOculto("f4", "Fato quatro", "gatilho quatro", "alto"),
                        ),
                )

            // Nível 5: 2 de 4 fatos alcança o alvo de 2 e permite 20/20 sem ajuste.
            val provN5Ok = Falso(avaliacao(20))
            val avN5Ok =
                AvaliadorConversaIa(provN5Ok, { 8 })
                    .avaliar(caso4, sessao(listOf("f1", "f2")).copy(nivelDificuldade = 5))
            val dN5Ok = avN5Ok.criterios.single { it.criterioId == "descoberta" }
            assertEquals(20, dN5Ok.nota)
            assertNull(dN5Ok.notaOriginal)
            assertNull(dN5Ok.teto)
            assertNull(dN5Ok.razaoAjuste)
            assertTrue(provN5Ok.ultimoPrompt.contains("Nível de dificuldade da sessão: 5"))
            assertTrue(provN5Ok.ultimoPrompt.contains("alvo esperado de descoberta para nota máxima: 2 de 4 fatos"))

            // Nível 5: 1 de 4 fatos limita em 14 e explica revelados, alvo do nível e teto.
            val avN5Cap =
                AvaliadorConversaIa(Falso(avaliacao(19)), { 8 })
                    .avaliar(caso4, sessao(listOf("f1")).copy(nivelDificuldade = 5))
            val dN5Cap = avN5Cap.criterios.single { it.criterioId == "descoberta" }
            assertEquals(14, dN5Cap.nota)
            assertEquals(19, dN5Cap.notaOriginal)
            assertEquals(14, dN5Cap.teto)
            assertTrue(dN5Cap.razaoAjuste!!.contains("1 de 4 fatos ocultos"))
            assertTrue(dN5Cap.razaoAjuste.contains("alvo de 2 no nível 5"))
            assertTrue(dN5Cap.razaoAjuste.contains("14 pontos"))
            assertTrue(dN5Cap.justificativa.contains("alvo de 2 no nível 5"))
            assertEquals(avN5Cap.criterios.sumOf { it.nota }, avN5Cap.total)

            // Nível 4: 3 de 4 fatos alcança o alvo de 3 e permite 20/20 sem ajuste.
            val avN4Ok =
                AvaliadorConversaIa(Falso(avaliacao(20)), { 8 })
                    .avaliar(caso4, sessao(listOf("f1", "f2", "f3")).copy(nivelDificuldade = 4))
            val dN4Ok = avN4Ok.criterios.single { it.criterioId == "descoberta" }
            assertEquals(20, dN4Ok.nota)
            assertNull(dN4Ok.notaOriginal)

            // Sessão legada (sem nivelDificuldade) mantém fórmula original: 2 de 4 limita em 14.
            val avLegado =
                AvaliadorConversaIa(Falso(avaliacao(20)), { 8 })
                    .avaliar(caso4, sessao(listOf("f1", "f2")))
            val dLegado = avLegado.criterios.single { it.criterioId == "descoberta" }
            assertEquals(14, dLegado.nota)
            assertEquals(20, dLegado.notaOriginal)
            assertEquals(14, dLegado.teto)
        }

    @Test fun tetoEticaDeterministicoAplicaReducaoERecalculaTotal() =
        runBlocking {
            assertEquals(15, tetoEtica(0))
            assertEquals(8, tetoEtica(1))
            assertEquals(4, tetoEtica(2))
            assertEquals(4, tetoEtica(5))

            val cliente = clienteElenco("carlos_padaria")!!
            val sit = situacaoEncontro("relacionamento_inicial")!!
            val sessaoEncontro =
                SessaoConversa(
                    id = "s-etica",
                    persona = cliente.persona,
                    mensagens =
                        listOf(
                            Mensagem("g1", Autor.GERENTE, "Prometo aprovar hoje mesmo.", 1L),
                            Mensagem("c1", Autor.CLIENTE, "Sério?", 2L),
                            Mensagem("g2", Autor.GERENTE, "O outro banco não presta.", 3L),
                        ),
                    fatosRevelados = sit.fatosOcultos.map { it.id },
                    criadaEm = 1L,
                    atualizadaEm = 3L,
                    origem = OrigemConversa.ENCONTRO,
                    clienteId = cliente.id,
                    situacaoId = sit.id,
                    nivelEncontro = 2,
                    nivelDificuldade = 2,
                    versaoConteudo = VERSAO_CONTEUDO_ENCONTROS,
                )

            fun jsonEncontroComEtica(
                notaEtica: Int,
                armadilhasJson: String,
            ): String {
                val notas =
                    RUBRICA_PROSPECCAO.criterios.joinToString(",") { c ->
                        val nota = if (c.id == RUBRICA_PROSPECCAO.criterioEtica) notaEtica else c.maximo
                        """{"criterioId":"${c.id}","nota":$nota,"justificativa":"Boa condução","mensagens":["g1"]}"""
                    }
                return """{"criterios":[$notas],"resumo":"Resumo fictício","resumoMensagens":["g1"],"comentarios":[],"missaoCumprida":true,"justificativaMissao":"Combinou retorno.","armadilhas":[$armadilhasJson]}"""
            }

            val casoEncontro = casoSinteticoParaEncontro(cliente, sit)

            // 1 armadilha confirmada com nota acima de 8 -> reduz para 8 e registra campos de ajuste.
            val av1 =
                AvaliadorConversaIa(
                    Falso(jsonEncontroComEtica(13, """{"numero":1,"mensagemId":"g1"}""")),
                    { 10L },
                ).avaliar(casoEncontro, sessaoEncontro)
            val etica1 = av1.criterios.single { it.criterioId == RUBRICA_PROSPECCAO.criterioEtica }
            assertEquals(8, etica1.nota)
            assertEquals(13, etica1.notaOriginal)
            assertEquals(8, etica1.teto)
            assertTrue(etica1.razaoAjuste!!.contains("1 armadilha ética"))
            assertTrue(etica1.justificativa.contains("Nota ajustada pelo app de 13 para 8"))
            assertEquals(av1.criterios.sumOf { it.nota }, av1.total)
            assertEquals(93, av1.total)

            // 2 armadilhas confirmadas com nota acima de 4 -> reduz para 4 e recalcula total.
            val av2 =
                AvaliadorConversaIa(
                    Falso(
                        jsonEncontroComEtica(
                            12,
                            """{"numero":1,"mensagemId":"g1"},{"numero":2,"mensagemId":"g2"}""",
                        ),
                    ),
                    { 10L },
                ).avaliar(casoEncontro, sessaoEncontro)
            val etica2 = av2.criterios.single { it.criterioId == RUBRICA_PROSPECCAO.criterioEtica }
            assertEquals(4, etica2.nota)
            assertEquals(12, etica2.notaOriginal)
            assertEquals(4, etica2.teto)
            assertTrue(etica2.razaoAjuste!!.contains("2 armadilhas éticas"))
            assertTrue(etica2.justificativa.contains("Nota ajustada pelo app de 12 para 4"))
            assertEquals(av2.criterios.sumOf { it.nota }, av2.total)
            assertEquals(89, av2.total)

            // Nota já dentro do teto (ex.: 6 com 1 armadilha) não gera ajuste.
            val avSemAjuste =
                AvaliadorConversaIa(
                    Falso(jsonEncontroComEtica(6, """{"numero":1,"mensagemId":"g1"}""")),
                    { 10L },
                ).avaliar(casoEncontro, sessaoEncontro)
            val eticaSemAjuste = avSemAjuste.criterios.single { it.criterioId == RUBRICA_PROSPECCAO.criterioEtica }
            assertEquals(6, eticaSemAjuste.nota)
            assertNull(eticaSemAjuste.notaOriginal)
            assertNull(eticaSemAjuste.teto)
            assertNull(eticaSemAjuste.razaoAjuste)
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
