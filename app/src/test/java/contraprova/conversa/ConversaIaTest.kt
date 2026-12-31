package contraprova.conversa

import contraprova.caso.*
import contraprova.ia.*
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import org.junit.Assert.*
import org.junit.Test

class ConversaIaTest {
    private class Falso(
        var saida: String = "",
        var falha: Throwable? = null,
    ) : ProvedorIa {
        var schema = ""
        var prompt = ""

        override suspend fun gerarJson(
            papel: Papel,
            prompt: String,
            schema: String,
            timeoutSegundos: Long,
        ): String {
            this.schema = schema
            this.prompt = prompt
            falha?.let { throw it }
            return saida
        }
    }

    @Test fun schemasSaoEstritos() {
        validarSchemaEstritoCompartilhado(Json.parseToJsonElement(GeradorPersonaIa.SCHEMA))
        validarSchemaEstritoCompartilhado(Json.parseToJsonElement(ClienteVirtualIa.SCHEMA))
        validarSchemaEstritoCompartilhado(Json.parseToJsonElement(AvaliadorConversaIa.SCHEMA))
    }

    @Test fun geradorDePersonaPreservaErroIaECancelamento() =
        runBlocking {
            listOf(TipoErroIa.SEM_INTERNET, TipoErroIa.COTA, TipoErroIa.AUTENTICACAO).forEach { tipo ->
                val original = ErroIa("falha $tipo", tipo)
                val capturado =
                    try {
                        GeradorPersonaIa(Falso(falha = original)).gerar(caso())
                        null
                    } catch (
                        e: ErroIa,
                    ) {
                        e
                    }
                assertSame(original, capturado)
                assertEquals(tipo, capturado!!.tipo)
            }
            try {
                GeradorPersonaIa(Falso(falha = CancellationException("cancelado"))).gerar(caso())
                fail("cancelamento engolido")
            } catch (
                _: CancellationException,
            ) {
            }
            try {
                GeradorPersonaIa(Falso(falha = IllegalStateException("bug"))).gerar(caso())
                fail("falha engolida")
            } catch (
                e: IllegalStateException,
            ) {
                assertEquals("bug", e.message)
            }
            try {
                GeradorPersonaIa(Falso("nao-json")).gerar(caso())
                fail("esperava formato")
            } catch (
                e: ErroIa,
            ) {
                assertEquals(TipoErroIa.OUTRO, e.tipo)
            }
        }

    @Test fun personaInvalidaViraErro() =
        runBlocking {
            try {
                GeradorPersonaIa(
                    Falso(
                        """{"nome":"","idade":17,"cargo":"","temperamento":"","estiloFala":"","prioridades":[],"irritaCom":[],"objecoes":[],"naoAceita":""}""",
                    ),
                ).gerar(caso())
                fail("esperava ErroIa")
            } catch (
                _: ErroIa,
            ) {
            }
        }

    @Test fun clienteFiltraFatosERecusaAposLimite() =
        runBlocking {
            val falso =
                Falso(
                    """{"resposta":"Entendi.","fatosRevelados":["f1","fantasma","f1","f2"],"humor":"neutro","encerrar":""}""",
                )
            val turno = ClienteVirtualIa(falso).responder(caso(), sessao(), "Como está o caixa?")
            assertEquals(listOf("f1"), turno.fatosRevelados)
            assertNull(turno.encerrar)
            try {
                ClienteVirtualIa(falso).responder(
                    caso(),
                    sessao().copy(
                        mensagens =
                            (1..12).map {
                                Mensagem("m$it", Autor.GERENTE, "oi", it.toLong())
                            },
                    ),
                    "13ª fala",
                )
                fail("esperava ErroIa")
            } catch (
                _: ErroIa,
            ) {
            }
            // A 12ª fala, já incluída pela tela como última mensagem, ainda é respondida.
            val doze =
                (1..11).map { Mensagem("m$it", Autor.GERENTE, "oi", it.toLong()) } +
                    Mensagem("m12", Autor.GERENTE, "12ª fala", 12)
            ClienteVirtualIa(falso).responder(caso(), sessao().copy(mensagens = doze), "12ª fala")
            Unit
        }

    @Test fun clienteRejeitaDoisFatosNovosNaMesmaFala() =
        runBlocking {
            val falso =
                Falso(
                    """{"resposta":"Entendi.","fatosRevelados":["f1","f2"],"humor":"neutro","encerrar":""}""",
                )
            val doisFatos =
                caso().copy(
                    fatosOcultos =
                        listOf(
                            FatoOculto("f1", "Fato um", "gatilho um", "alto"),
                            FatoOculto("f2", "Fato dois", "gatilho dois", "alto"),
                        ),
                )
            try {
                ClienteVirtualIa(falso).responder(doisFatos, sessao(), "Pergunta")
                fail("esperava rejeição")
            } catch (
                _: ErroIa,
            ) {
            }
        }

    @Test fun tetoDescobertaEAplicadoAposValidacao() =
        runBlocking {
            assertEquals(8, tetoDescoberta(0, 3))
            assertEquals(14, tetoDescoberta(1, 2))
            assertEquals(20, tetoDescoberta(2, 2))
            assertEquals(20, tetoDescoberta(0, 0))
            val avaliadorBase = AvaliadorConversaIa(Falso("{}"), { 8 })
            val notas =
                avaliadorBase.criterios.joinToString(",") {
                    val nota = if (it.id == "descoberta") 18 else 1
                    """{"criterioId":"${it.id}","nota":$nota,"justificativa":"Avaliação fictícia válida","mensagens":["g1"]}"""
                }
            val bruto = """{"criterios":[$notas],"resumo":"Conversa fictícia","comentarios":[]}"""
            val doisFatos =
                caso().copy(
                    fatosOcultos =
                        listOf(
                            FatoOculto("f1", "Fato um", "gatilho um", "alto"),
                            FatoOculto("f2", "Fato dois", "gatilho dois", "alto"),
                        ),
                )
            val resultado =
                AvaliadorConversaIa(Falso(bruto), { 8 }).avaliar(
                    doisFatos,
                    sessao().copy(mensagens = listOf(Mensagem("g1", Autor.GERENTE, "Pergunta", 1))),
                )
            assertEquals(8, resultado.criterios.single { it.criterioId == "descoberta" }.nota)
            assertEquals(13, resultado.total)
        }

    @Test fun avaliacaoCalculaTotalEAceitaCitacoesValidas() =
        runBlocking {
            val notas =
                AvaliadorConversaIa(Falso("{}"), {
                    8
                }).criterios.joinToString(",") {
                    """{"criterioId":"${it.id}","nota":${it.maximo},"justificativa":"Boa condução", "mensagens":["g1"]}"""
                }
            val fala = """{"criterios":[$notas],"resumo":"Conversa clara","comentarios":[{"mensagemId":"g1","tipo":"PONTO_FORTE","texto":"Boa pergunta","reescrita":""}]}"""
            val dados = Json.decodeFromString<DadosAvaliacaoConversa>(fala)
            val mensagens =
                listOf(
                    Mensagem("g1", Autor.GERENTE, "Como posso ajudar?", 1),
                    Mensagem("c1", Autor.CLIENTE, "Preciso de crédito", 2),
                )
            assertTrue(
                problemasAvaliacaoConversa(
                    dados,
                    AvaliadorConversaIa(Falso("{}"), {
                        8
                    }).criterios,
                    mensagens,
                ).isEmpty(),
            )
            val avaliador = AvaliadorConversaIa(Falso(fala), { 8 })
            assertEquals(
                100,
                avaliador
                    .avaliar(
                        caso(),
                        sessao().copy(mensagens = mensagens, fatosRevelados = listOf("f1")),
                    ).total,
            )
            assertEquals(
                "",
                Json
                    .decodeFromString<DadosAvaliacaoConversa>(fala)
                    .comentarios
                    .single()
                    .reescrita,
            )
            assertTrue(provedorSchema(avaliador).isNotBlank())
        }

    @Test fun negacaoNaoDeclaraRespostaCertaMasAfirmacaoDeclara() {
        val criterios = AvaliadorConversaIa(Falso("{}"), { 0 }).criterios
        val mensagens = listOf(Mensagem("g", Autor.GERENTE, "pergunta", 1))

        fun dados(resumo: String) =
            DadosAvaliacaoConversa(
                criterios.map { NotaCriterioConversa(it.id, 1, "Justificativa neutra", listOf("g")) },
                resumo,
                emptyList(),
            )
        listOf(
            "Não há resposta certa neste caso.",
            "nao existe resposta correta",
            "Sem decisão correta.",
            "Nenhuma resposta certa.",
        ).forEach { resumo ->
            assertTrue(
                resumo,
                problemasAvaliacaoConversa(dados(resumo), criterios, mensagens).isEmpty(),
            )
        }
        listOf(
            "A resposta certa é aprovar o crédito.",
            "Não concordo. A decisão correta é recusar.",
        ).forEach { resumo ->
            assertTrue(
                resumo,
                problemasAvaliacaoConversa(dados(resumo), criterios, mensagens).isNotEmpty(),
            )
        }
    }

    @Test fun citacaoMistaMantemSoAFalaDoGerente() =
        runBlocking {
            val criterios = AvaliadorConversaIa(Falso("{}"), { 0 }).criterios
            val mensagens =
                listOf(
                    Mensagem("g", Autor.GERENTE, "pergunta", 1),
                    Mensagem("c", Autor.CLIENTE, "resposta", 2),
                )
            val notas =
                criterios.map {
                    NotaCriterioConversa(it.id, 1, "Justificativa", listOf("g", "c", "x"))
                }
            assertTrue(
                problemasAvaliacaoConversa(
                    DadosAvaliacaoConversa(notas, "Resumo", emptyList()),
                    criterios,
                    mensagens,
                ).isEmpty(),
            )
            val brutoNotas =
                criterios.joinToString(",") {
                    """{"criterioId":"${it.id}","nota":1,"justificativa":"Justificativa","mensagens":["g","c","x"]}"""
                }
            val resultado =
                AvaliadorConversaIa(
                    Falso(
                        """{"criterios":[$brutoNotas],"resumo":"Resumo","comentarios":[]}""",
                    ),
                    {
                        1
                    },
                ).avaliar(caso(), sessao().copy(mensagens = mensagens))
            assertTrue(resultado.criterios.all { it.mensagens == listOf("g") })
        }

    @Test fun validacaoRecusaCitacaoInexistenteClienteCriterioAusenteENotaForaDaFaixa() {
        val criterios = AvaliadorConversaIa(Falso("{}"), { 0 }).criterios
        val baseline =
            criterios.map {
                NotaCriterioConversa(it.id, 1, "Justificativa", listOf("g"))
            }
        val mensagens =
            listOf(
                Mensagem("g", Autor.GERENTE, "pergunta", 1),
                Mensagem("c", Autor.CLIENTE, "resposta", 2),
            )

        fun dados(n: List<NotaCriterioConversa>) = DadosAvaliacaoConversa(n, "Resumo", emptyList())
        assertTrue(
            problemasAvaliacaoConversa(
                dados(
                    baseline.map {
                        it.copy(mensagens = listOf("x"))
                    },
                ),
                criterios,
                mensagens,
            ).isNotEmpty(),
        )
        assertTrue(
            problemasAvaliacaoConversa(
                dados(
                    baseline.map {
                        it.copy(mensagens = listOf("c"))
                    },
                ),
                criterios,
                mensagens,
            ).isNotEmpty(),
        )
        assertTrue(
            problemasAvaliacaoConversa(
                dados(baseline.dropLast(1)),
                criterios,
                mensagens,
            ).isNotEmpty(),
        )
        assertTrue(
            problemasAvaliacaoConversa(
                dados(
                    baseline.mapIndexed { i, n ->
                        if (i ==
                            0
                        ) {
                            n.copy(nota = criterios[0].maximo + 1)
                        } else {
                            n
                        }
                    },
                ),
                criterios,
                mensagens,
            ).isNotEmpty(),
        )
    }

    @Test fun avaliacaoConversaRejeitadaRecebeTipoEspecifico() =
        runBlocking {
            val mensagem = Mensagem("gerente", Autor.GERENTE, "pergunta válida", 1)
            val notas =
                AvaliadorConversaIa(Falso("{}"), {
                    1
                }).criterios.joinToString(",") {
                    """{"criterioId":"${it.id}","nota":1,"justificativa":"ok","mensagens":["inexistente"]}"""
                }
            val dados = """{"criterios":[$notas],"resumo":"ok","comentarios":[]}"""
            try {
                AvaliadorConversaIa(Falso(dados), {
                    1
                }).avaliar(caso(), sessao().copy(mensagens = listOf(mensagem)))
                fail("esperava rejeição")
            } catch (
                e: ErroIa,
            ) {
                assertEquals(TipoErroIa.AVALIACAO_INVALIDA, e.tipo)
            }
        }

    @Test fun valoresQueNaoEncerramMantemAConversaAberta() =
        runBlocking {
            listOf("false", "não", "Não", "null", "NULL", " false ").forEach { valor ->
                val bruto = """{"resposta":"Entendi.","fatosRevelados":[],"humor":"neutro","encerrar":"$valor"}"""
                val turno =
                    ClienteVirtualIa(
                        Falso(bruto),
                    ).responder(caso(), sessao(), "Como está o caixa?")
                assertNull(valor, turno.encerrar)
            }
            val fecha =
                ClienteVirtualIa(
                    Falso(
                        """{"resposta":"Encerramos.","fatosRevelados":[],"humor":"neutro","encerrar":"acordo"}""",
                    ),
                ).responder(caso(), sessao(), "Como está o caixa?")
            assertEquals("acordo", fecha.encerrar)
            assertNull(motivoEncerramento(""))
            assertEquals("Não aceito essa condição", motivoEncerramento(" Não aceito essa condição "))
        }

    @Test fun promptsDeConversaNaoLevamORitmoDaFala() =
        runBlocking {
            val comRitmo =
                sessao().copy(
                    mensagens =
                        listOf(
                            Mensagem("g1", Autor.GERENTE, "Como posso ajudar?", 1, ritmo = RitmoFala(42_000, 90, 2)),
                        ),
                )

            val clienteFalso =
                Falso("""{"resposta":"Oi.","fatosRevelados":[],"humor":"neutro","encerrar":""}""")
            ClienteVirtualIa(clienteFalso).responder(caso(), comRitmo, "Como posso ajudar?")
            assertSemRitmo(clienteFalso.prompt)

            val notas =
                AvaliadorConversaIa(Falso("{}"), { 8 }).criterios.joinToString(",") {
                    """{"criterioId":"${it.id}","nota":${it.maximo},"justificativa":"Boa condução","mensagens":["g1"]}"""
                }
            val avalFalso =
                Falso("""{"criterios":[$notas],"resumo":"Conversa clara","comentarios":[]}""")
            AvaliadorConversaIa(avalFalso, { 8 }).avaliar(caso(), comRitmo)
            assertSemRitmo(avalFalso.prompt)

            val treinadorFalso =
                Falso("""{"justificativa":"Entender o prazo.","sugestaoFala":"Quando vence?"}""")
            TreinadorConversaIa(treinadorFalso).sugerir(caso(), comRitmo)
            assertSemRitmo(treinadorFalso.prompt)
        }

    private fun assertSemRitmo(prompt: String) {
        assertTrue(prompt.contains("Como posso ajudar?"))
        assertFalse(prompt.contains("ritmo"))
        assertFalse(prompt.contains("duracaoMs"))
        assertFalse(prompt.contains("pausas"))
    }

    @Test fun sessaoSerializaEDesserializa() {
        val original = sessao().copy(mensagens = listOf(Mensagem("1", Autor.GERENTE, "Oi", 3)))
        assertEquals(original, Json.decodeFromString<SessaoConversa>(Json.encodeToString(original)))
    }

    @Test fun promptsPedemFalaDePessoaEPreservamAsRegrasDeRevelacao() =
        runBlocking {
            val personaFalso =
                Falso(
                    """{"nome":"Ana","idade":42,"cargo":"Sócia","temperamento":"prudente","estiloFala":"direta","prioridades":["caixa"],"irritaCom":["pressa"],"objecoes":["garantia","prazo"],"naoAceita":"promessa vaga"}""",
                )
            GeradorPersonaIa(personaFalso).gerar(caso())
            assertTrue(personaFalso.prompt.contains("frase curta de exemplo"))

            val clienteFalso =
                Falso("""{"resposta":"Oi.","fatosRevelados":[],"humor":"neutro","encerrar":""}""")
            ClienteVirtualIa(clienteFalso).responder(caso(), sessao(), "Bom dia")
            assertTrue(clienteFalso.prompt.contains(REGRAS_FALA_HUMANA))
            assertTrue(clienteFalso.prompt.contains("[FALA DE GENTE]"))
            assertTrue(clienteFalso.prompt.contains("Nunca revele mais de um fato por fala"))
            assertTrue(clienteFalso.prompt.contains("Use SOMENTE conteúdo fictício"))
            assertEquals("cliente-virtual-v9", ClienteVirtualIa.VERSAO_PROMPT)

            val treinadorFalso =
                Falso("""{"justificativa":"Entender o prazo.","sugestaoFala":"Quando vence?"}""")
            TreinadorConversaIa(treinadorFalso).sugerir(caso(), sessao())
            assertTrue(treinadorFalso.prompt.contains(REGRAS_FALA_HUMANA))
        }

    @Test fun promptsDeConversaIncluemGuardrailsDeFidelidadeClarezaEProximoPasso() =
        runBlocking {
            val personaFalso =
                Falso(
                    """{"nome":"Ana","idade":42,"cargo":"Sócia","temperamento":"prudente","estiloFala":"direta","prioridades":["caixa"],"irritaCom":["pressa"],"objecoes":["garantia","prazo"],"naoAceita":"promessa vaga"}""",
                )
            GeradorPersonaIa(personaFalso).gerar(caso())
            assertTrue(
                personaFalso.prompt.contains("NUNCA revele nem antecipe o conteúdo dos fatos ocultos"),
            )

            val clienteFalso =
                Falso(
                    """{"resposta":"Entendi, pode detalhar a parcela?","fatosRevelados":[],"humor":"neutro","encerrar":""}""",
                )
            ClienteVirtualIa(
                clienteFalso,
            ).responder(caso(), sessao(), "Podemos estruturar com carência?")
            assertTrue(clienteFalso.prompt.contains("NUNCA invente números"))
            assertTrue(clienteFalso.prompt.contains("pergunta curta de esclarecimento"))
            assertTrue(clienteFalso.prompt.contains("próximo passo prático"))

            val notas =
                AvaliadorConversaIa(Falso("{}"), { 8 }).criterios.joinToString(",") {
                    """{"criterioId":"${it.id}","nota":${it.maximo},"justificativa":"Boa condução","mensagens":["g1"]}"""
                }
            val avalFalso =
                Falso("""{"criterios":[$notas],"resumo":"Conversa clara","comentarios":[]}""")
            AvaliadorConversaIa(avalFalso, {
                8
            }).avaliar(
                caso(),
                sessao().copy(
                    mensagens = listOf(Mensagem("g1", Autor.GERENTE, "Como posso ajudar?", 1)),
                ),
            )
            assertTrue(avalFalso.prompt.contains("traduzindo jargão técnico"))
            assertTrue(avalFalso.prompt.contains("Falas do gerente elegíveis:"))
            assertTrue(avalFalso.prompt.contains("PONTO_FRACO"))
        }

    @Test fun geradorDePersonaIncluiOpcoesDeTemperamentoEObjecaoNoPrompt() =
        runBlocking {
            val personaFalso =
                Falso(
                    """{"nome":"Carlos","idade":46,"cargo":"Diretor","temperamento":"cético","estiloFala":"objetivo","prioridades":["taxa"],"irritaCom":["enrolação"],"objecoes":["prazo de pagamento","garantia"],"naoAceita":"condições vagas"}""",
                )
            GeradorPersonaIa(personaFalso).gerar(
                caso(),
                ParametrosPersona(
                    temperamento = "Cético",
                    objecaoPersonalizada = "prazo de pagamento",
                ),
            )
            assertTrue(personaFalso.prompt.contains("Cético"))
            assertTrue(personaFalso.prompt.contains("prazo de pagamento"))
        }

    private fun provedorSchema(a: AvaliadorConversaIa) = Json.parseToJsonElement(AvaliadorConversaIa.SCHEMA).toString()

    private fun sessao() =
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
            listOf(FatoOculto("f1", "Reinvestiu dividendos", "destinação do lucro", "alto")),
            1,
        )
}
