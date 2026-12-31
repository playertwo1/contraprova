package contraprova.conversa

import androidx.lifecycle.SavedStateHandle
import contraprova.caso.*
import contraprova.ia.ErroIa
import contraprova.ia.TipoErroIa
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import kotlinx.coroutines.withContext
import org.junit.After
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class ConversaViewModelTest {
    private val dispatcher = StandardTestDispatcher()

    @Before fun configurarMain() {
        Dispatchers.setMain(dispatcher)
    }

    @After fun restaurarMain() {
        Dispatchers.resetMain()
    }

    @Test fun cancelarRestauraSessaoETextoOriginalSemNenhumaGravacao() =
        runTest(dispatcher) {
            val cliente = ClienteFalso(CompletableDeferred())
            val arquivo = ArquivoFalso()
            val inicial = sessao()
            val modelo = ConversaViewModel(caso(), inicial, cliente, arquivo)
            modelo.editar("  Preciso entender o fluxo de caixa  ")
            modelo.enviar()
            advanceUntilIdle()
            assertTrue(modelo.estado.value.carregando)
            assertEquals(
                1,
                modelo.estado.value.sessao.mensagens
                    .count { it.autor == Autor.GERENTE },
            )

            modelo.cancelar()
            advanceUntilIdle()
            assertEquals("  Preciso entender o fluxo de caixa  ", modelo.estado.value.texto)
            assertEquals(inicial, modelo.estado.value.sessao)
            assertNull(modelo.estado.value.erro)
            assertTrue(arquivo.salvas.isEmpty())
            assertFalse(modelo.estado.value.carregando)
        }

    @Test fun falhaDaIaRestauraEstadoAnteriorSemGravarNada() =
        runTest(dispatcher) {
            val turno =
                CompletableDeferred<TurnoCliente>().apply {
                    completeExceptionally(ErroIa("sem resposta", TipoErroIa.OUTRO))
                }
            val arquivo = ArquivoFalso()
            val inicial = sessao()
            val modelo = ConversaViewModel(caso(), inicial, ClienteFalso(turno), arquivo)
            modelo.editar("Pergunta original")
            modelo.enviar()
            advanceUntilIdle()
            assertEquals(inicial, modelo.estado.value.sessao)
            assertEquals("Pergunta original", modelo.estado.value.texto)
            assertEquals(
                "sem resposta",
                modelo.estado.value.erro
                    ?.message,
            )
            assertTrue(arquivo.salvas.isEmpty())
            assertFalse(modelo.estado.value.carregando)
        }

    @Test fun falhaDeEscritaRestauraLocalmenteEnaoTentaRollbackNoArquivo() =
        runTest(dispatcher) {
            val cliente =
                ClienteFalso(CompletableDeferred(TurnoCliente("Vou explicar.", emptyList(), "neutro")))
            val arquivo = ArquivoFalso(falharAoSalvar = true)
            val inicial = sessao()
            var avisou = false
            val modelo = ConversaViewModel(caso(), inicial, cliente, arquivo)
            modelo.definirAoSessao { avisou = true }
            modelo.editar("Como está o caixa?")
            modelo.enviar()
            advanceUntilIdle()
            assertEquals(1, arquivo.tentativasDeSalvar)
            assertTrue(arquivo.salvas.isEmpty())
            assertEquals(inicial, modelo.estado.value.sessao)
            assertEquals("Como está o caixa?", modelo.estado.value.texto)
            assertNotNull(modelo.estado.value.erro)
            assertFalse(avisou)
            assertFalse(modelo.estado.value.carregando)
        }

    @Test fun cancelarDuranteAEscritaNaoInterrompeNemDesfazAConclusao() =
        runTest(dispatcher) {
            val cliente =
                ClienteFalso(CompletableDeferred(TurnoCliente("Vou explicar.", emptyList(), "neutro")))
            val portao = CompletableDeferred<Unit>()
            val arquivo = ArquivoFalso(portao = portao)
            val modelo = ConversaViewModel(caso(), sessao(), cliente, arquivo)
            modelo.editar("Como está o caixa?")
            modelo.enviar()
            advanceUntilIdle()
            assertEquals(1, arquivo.tentativasDeSalvar)

            modelo.cancelar()
            portao.complete(Unit)
            advanceUntilIdle()
            assertEquals(1, arquivo.salvas.size)
            assertEquals(arquivo.salvas.last(), modelo.estado.value.sessao)
            assertEquals(
                listOf(Autor.GERENTE, Autor.CLIENTE),
                modelo.estado.value.sessao.mensagens.map {
                    it.autor
                },
            )
            assertEquals("", modelo.estado.value.texto)
            assertFalse(modelo.estado.value.carregando)
        }

    @Test fun sucessoPersisteTurnoEAtualizaStateFlow() =
        runTest(dispatcher) {
            val cliente =
                ClienteFalso(CompletableDeferred(TurnoCliente("Vou explicar.", emptyList(), "neutro")))
            val arquivo = ArquivoFalso()
            val modelo = ConversaViewModel(caso(), sessao(), cliente, arquivo)
            modelo.editar("Como está o caixa?")
            modelo.enviar()
            advanceUntilIdle()
            assertEquals(
                listOf(Autor.GERENTE, Autor.CLIENTE),
                modelo.estado.value.sessao.mensagens.map {
                    it.autor
                },
            )
            assertEquals(modelo.estado.value.sessao, arquivo.salvas.last())
        }

    @Test fun falaDoClienteGuardaOsFatosDoTurno() =
        runTest(dispatcher) {
            val cliente =
                ClienteFalso(CompletableDeferred(TurnoCliente("Tenho um galpão.", listOf("f1"), "neutro")))
            val arquivo = ArquivoFalso()
            val modelo = ConversaViewModel(caso(), sessao(), cliente, arquivo)
            modelo.editar("Tem algum imóvel?")
            modelo.enviar()
            advanceUntilIdle()
            val mensagens = modelo.estado.value.sessao.mensagens
            val falaGerente = mensagens.first { it.autor == Autor.GERENTE }
            val falaCliente = mensagens.first { it.autor == Autor.CLIENTE }
            assertEquals(emptyList<String>(), falaGerente.fatosRevelados)
            assertEquals(listOf("f1"), falaCliente.fatosRevelados)
            val salva = arquivo.salvas.last()
            val mensagemSalva = salva.mensagens.last()
            assertEquals(listOf("f1"), mensagemSalva.fatosRevelados)
        }

    @Test fun soOCallbackMaisRecenteRecebeAConclusao() =
        runTest(dispatcher) {
            val cliente =
                ClienteFalso(CompletableDeferred(TurnoCliente("Vou explicar.", emptyList(), "neutro")))
            val modelo = ConversaViewModel(caso(), sessao(), cliente, ArquivoFalso())
            val antigas = mutableListOf<SessaoConversa>()
            val atuais = mutableListOf<SessaoConversa>()
            modelo.definirAoSessao { antigas += it }
            modelo.definirAoSessao { atuais += it } // tela recriada
            modelo.editar("Como está o caixa?")
            modelo.enviar()
            advanceUntilIdle()
            assertTrue(antigas.isEmpty())
            assertEquals(1, atuais.size)
        }

    @Test fun conclusaoSemTelaRegistradaGravaSemChamarCallback() =
        runTest(dispatcher) {
            val cliente =
                ClienteFalso(CompletableDeferred(TurnoCliente("Vou explicar.", emptyList(), "neutro")))
            val arquivo = ArquivoFalso()
            val modelo = ConversaViewModel(caso(), sessao(), cliente, arquivo)
            var chamado = false
            modelo.definirAoSessao { chamado = true }
            modelo.definirAoSessao(null) // tela saiu da composição
            modelo.editar("Como está o caixa?")
            modelo.enviar()
            advanceUntilIdle()
            assertFalse(chamado)
            assertEquals(1, arquivo.salvas.size)
        }

    @Test fun conclusaoDesanexadaReentregaSessaoAoReanexarSemDuplicar() =
        runTest(dispatcher) {
            val cliente =
                ClienteFalso(CompletableDeferred(TurnoCliente("Vou explicar.", emptyList(), "neutro")))
            val arquivo = ArquivoFalso()
            val modelo = ConversaViewModel(caso(), sessao(), cliente, arquivo)
            val recebidas = mutableListOf<SessaoConversa>()
            modelo.definirAoSessao { recebidas += it }
            modelo.definirAoSessao(null) // tela desanexada durante recriação
            modelo.editar("Como está o caixa?")
            modelo.enviar()
            advanceUntilIdle()
            assertTrue(recebidas.isEmpty())
            assertEquals(1, arquivo.salvas.size)

            modelo.definirAoSessao { recebidas += it }
            assertEquals(1, recebidas.size)
            assertEquals(arquivo.salvas.last(), recebidas.single())

            modelo.definirAoSessao { recebidas += it }
            assertEquals(1, recebidas.size)
        }

    @Test fun segundoEnvioComRespostaPendenteEhIgnorado() =
        runTest(dispatcher) {
            val cliente = ClienteFalso(CompletableDeferred())
            val modelo = ConversaViewModel(caso(), sessao(), cliente, ArquivoFalso())
            modelo.editar("Primeira")
            modelo.enviar()
            modelo.editar("Segunda")
            modelo.enviar()
            advanceUntilIdle()
            assertEquals(1, cliente.chamadas)
            assertEquals(
                1,
                modelo.estado.value.sessao.mensagens
                    .count { it.autor == Autor.GERENTE },
            )
        }

    @Test fun abrirEAplicarDicaPreencheRascunhoSemEnviarEPersisteDicasUsadas() =
        runTest(
            dispatcher,
        ) {
            val cliente = ClienteFalso(CompletableDeferred())
            val arquivo = ArquivoFalso()
            val notificadas = mutableListOf<SessaoConversa>()
            val modelo = ConversaViewModel(caso(), sessao(), cliente, arquivo)
            modelo.definirAoSessao { notificadas += it }

            modelo.abrirDica()
            assertTrue(modelo.estado.value.folhaDicaAberta)
            val local = modelo.estado.value.dicaLocal
            assertNotNull(local)
            assertTrue(local!!.sugestoes.size in 2..3)

            val escolhida = local.sugestoes.first()
            modelo.aplicarDica(escolhida)
            advanceUntilIdle()

            assertFalse(modelo.estado.value.folhaDicaAberta)
            assertEquals(escolhida, modelo.estado.value.texto)
            assertEquals(0, cliente.chamadas)
            assertTrue(
                modelo.estado.value.sessao.mensagens
                    .isEmpty(),
            )
            assertEquals(1, modelo.estado.value.sessao.dicasUsadas)
            assertEquals(1, arquivo.salvas.last().dicasUsadas)
            assertEquals(1, notificadas.last().dicasUsadas)
        }

    @Test fun dicaIaOfflineMostraFallbackEPreservaRascunhoEDicasLocais() =
        runTest(dispatcher) {
            val cliente = ClienteFalso(CompletableDeferred())
            val treinadorFalha =
                object : TreinadorConversa {
                    override suspend fun sugerir(
                        caso: Caso,
                        sessao: SessaoConversa,
                    ): DicaIaConversa = throw ErroIa("Sem internet", TipoErroIa.SEM_INTERNET)
                }
            val modelo =
                ConversaViewModel(
                    caso(),
                    sessao(),
                    cliente,
                    ArquivoFalso(),
                    treinadorIa = treinadorFalha,
                )
            modelo.editar("Rascunho do gerente")
            modelo.abrirDica()
            modelo.solicitarDicaIa()
            advanceUntilIdle()

            assertFalse(modelo.estado.value.carregandoDicaIa)
            assertNotNull(modelo.estado.value.erroDicaIa)
            assertNotNull(modelo.estado.value.dicaLocal)
            assertEquals("Rascunho do gerente", modelo.estado.value.texto)
            assertTrue(modelo.estado.value.folhaDicaAberta)
        }

    @Test fun cancelarDicaIaEmAndamentoPreservaRascunhoEDicasLocais() =
        runTest(dispatcher) {
            val cliente = ClienteFalso(CompletableDeferred())
            val pendente = CompletableDeferred<DicaIaConversa>()
            val treinadorSuspenso =
                object : TreinadorConversa {
                    override suspend fun sugerir(
                        caso: Caso,
                        sessao: SessaoConversa,
                    ): DicaIaConversa = pendente.await()
                }
            val modelo =
                ConversaViewModel(
                    caso(),
                    sessao(),
                    cliente,
                    ArquivoFalso(),
                    treinadorIa = treinadorSuspenso,
                )
            modelo.editar("Meu rascunho atual")
            modelo.abrirDica()
            modelo.solicitarDicaIa()
            advanceUntilIdle()
            assertTrue(modelo.estado.value.carregandoDicaIa)

            modelo.cancelarDicaIa()
            advanceUntilIdle()
            assertFalse(modelo.estado.value.carregandoDicaIa)
            assertNull(modelo.estado.value.erroDicaIa)
            assertNotNull(modelo.estado.value.dicaLocal)
            assertEquals("Meu rascunho atual", modelo.estado.value.texto)
            assertTrue(modelo.estado.value.folhaDicaAberta)
        }

    @Test fun sugestaoCanceladaQueTerminaDepoisNaoApagaAEsperaDaNova() =
        runTest(dispatcher) {
            val fimDaPrimeira = CompletableDeferred<Unit>()
            val segunda = CompletableDeferred<DicaIaConversa>()
            var chamadas = 0
            val treinador =
                object : TreinadorConversa {
                    override suspend fun sugerir(
                        caso: Caso,
                        sessao: SessaoConversa,
                    ): DicaIaConversa {
                        if (++chamadas == 1) withContext(NonCancellable) { fimDaPrimeira.await() }
                        return segunda.await()
                    }
                }
            val modelo = ConversaViewModel(caso(), sessao(), ClienteFalso(CompletableDeferred()), ArquivoFalso(), treinadorIa = treinador)
            modelo.abrirDica()
            modelo.solicitarDicaIa()
            advanceUntilIdle()
            modelo.cancelarDicaIa()
            modelo.solicitarDicaIa()
            advanceUntilIdle()

            fimDaPrimeira.complete(Unit)
            advanceUntilIdle()

            assertTrue(modelo.estado.value.carregandoDicaIa)
            modelo.cancelarDicaIa()
            advanceUntilIdle()
            assertFalse(modelo.estado.value.carregandoDicaIa)
        }

    @Test fun doisToquesEmUsarContamUmaDicaSo() =
        runTest(dispatcher) {
            val modelo = ConversaViewModel(caso(), sessao(), ClienteFalso(CompletableDeferred()), ArquivoFalso())
            repeat(2) { rodada ->
                modelo.abrirDica()
                repeat(2) { modelo.aplicarDica("Quando vence a parcela?") }
                advanceUntilIdle()
                assertEquals(rodada + 1, modelo.estado.value.sessao.dicasUsadas)
            }
        }

    @Test fun encontroEncerradoSemNotaNaoApareceEmAndamento() {
        assertEquals("Em andamento", sessao().situacaoSemNota())
        assertEquals("Encerrado · falta avaliar", sessao().copy(encerramento = "O cliente se cansou.").situacaoSemNota())
    }

    @Test fun dicaIaComSucessoRetornaJustificativaESugestaoEditavel() =
        runTest(dispatcher) {
            val cliente = ClienteFalso(CompletableDeferred())
            val treinadorOk =
                object : TreinadorConversa {
                    override suspend fun sugerir(
                        caso: Caso,
                        sessao: SessaoConversa,
                    ) = DicaIaConversa(
                        justificativa = "Explore o ciclo de recebimento antes de ceder na taxa.",
                        sugestaoFala = "Como estão seus prazos de recebimento hoje?",
                    )
                }
            val modelo =
                ConversaViewModel(caso(), sessao(), cliente, ArquivoFalso(), treinadorIa = treinadorOk)
            modelo.abrirDica()
            modelo.solicitarDicaIa()
            advanceUntilIdle()

            assertFalse(modelo.estado.value.carregandoDicaIa)
            assertNull(modelo.estado.value.erroDicaIa)
            assertEquals(
                "Como estão seus prazos de recebimento hoje?",
                modelo.estado.value.dicaIa
                    ?.sugestaoFala,
            )
        }

    @Test fun dicaIaPreservaTipoErroIaParaRecuperacaoDeCotaEAutenticacao() =
        runTest(dispatcher) {
            listOf(TipoErroIa.COTA, TipoErroIa.AUTENTICACAO).forEach { tipo ->
                val treinadorFalha =
                    object : TreinadorConversa {
                        override suspend fun sugerir(
                            caso: Caso,
                            sessao: SessaoConversa,
                        ): DicaIaConversa = throw ErroIa("erro $tipo", tipo)
                    }
                val modelo =
                    ConversaViewModel(
                        caso(),
                        sessao(),
                        ClienteFalso(CompletableDeferred()),
                        ArquivoFalso(),
                        treinadorIa = treinadorFalha,
                    )
                modelo.abrirDica()
                modelo.solicitarDicaIa()
                advanceUntilIdle()

                assertEquals(
                    tipo,
                    modelo.estado.value.erroDicaIa
                        ?.tipo,
                )
                assertNotNull(modelo.estado.value.dicaLocal)
            }
        }

    @Test fun aplicarDicaAtrasadaNaoSobrescreveTurnoEnviadoEmSeguida() =
        runTest(dispatcher) {
            val portaoDica = CompletableDeferred<Unit>()
            val arquivo =
                object : ArquivoConversas {
                    val salvas = mutableListOf<SessaoConversa>()
                    private var primeiro = true

                    override suspend fun salvar(sessao: SessaoConversa) {
                        if (primeiro) {
                            primeiro = false
                            portaoDica.await()
                        }
                        salvas += sessao
                    }

                    override suspend fun buscar(id: String): SessaoConversa? = salvas.lastOrNull { it.id == id }

                    override suspend fun listar() = salvas.toList()

                    override suspend fun doCaso(casoId: String): SessaoConversa? = salvas.lastOrNull { it.casoId == casoId }
                }
            val cliente =
                ClienteFalso(
                    CompletableDeferred(TurnoCliente("Resposta do cliente.", emptyList(), "neutro")),
                )
            val modelo = ConversaViewModel(caso(), sessao(), cliente, arquivo)

            modelo.abrirDica()
            val sugestao =
                modelo.estado.value.dicaLocal!!
                    .sugestoes
                    .first()
            modelo.aplicarDica(sugestao)
            modelo.enviar()
            advanceUntilIdle()

            portaoDica.complete(Unit)
            advanceUntilIdle()

            val finalPersistida = arquivo.salvas.last()
            assertEquals(1, finalPersistida.dicasUsadas)
            assertEquals(
                listOf(Autor.GERENTE, Autor.CLIENTE),
                finalPersistida.mensagens.map { it.autor },
            )
            assertEquals(finalPersistida, modelo.estado.value.sessao)
        }

    @Test fun rascunhoEditadoVoltaEmNovoViewModelComOMesmoHandle() =
        runTest(dispatcher) {
            val salvo = SavedStateHandle()
            val modelo =
                ConversaViewModel(caso(), sessao(), ClienteFalso(CompletableDeferred()), ArquivoFalso(), salvo = salvo)
            modelo.editar("Rascunho antes do processo cair")

            val recriado =
                ConversaViewModel(caso(), sessao(), ClienteFalso(CompletableDeferred()), ArquivoFalso(), salvo = salvo)
            assertEquals("Rascunho antes do processo cair", recriado.estado.value.texto)
        }

    @Test fun falaEnviadaSemRespostaVoltaComoRascunhoNaRecriacao() =
        runTest(dispatcher) {
            val salvo = SavedStateHandle()
            val arquivo = ArquivoFalso()
            val modelo =
                ConversaViewModel(caso(), sessao(), ClienteFalso(CompletableDeferred()), arquivo, salvo = salvo)
            modelo.editar("Como está o caixa?")
            modelo.enviar()
            advanceUntilIdle()
            assertTrue(modelo.estado.value.carregando)

            val recriado =
                ConversaViewModel(caso(), sessao(), ClienteFalso(CompletableDeferred()), arquivo, salvo = salvo)
            assertEquals("Como está o caixa?", recriado.estado.value.texto)
            assertEquals(sessao(), recriado.estado.value.sessao)
            assertTrue(arquivo.salvas.isEmpty())
        }

    @Test fun respostaGravadaNaoDeixaRascunhoParaARecriacao() =
        runTest(dispatcher) {
            val salvo = SavedStateHandle()
            val cliente = ClienteFalso(CompletableDeferred(TurnoCliente("Vou explicar.", emptyList(), "neutro")))
            val modelo = ConversaViewModel(caso(), sessao(), cliente, ArquivoFalso(), salvo = salvo)
            modelo.editar("Como está o caixa?")
            modelo.enviar()
            advanceUntilIdle()
            assertEquals(2, modelo.estado.value.sessao.mensagens.size)

            val recriado =
                ConversaViewModel(caso(), sessao(), ClienteFalso(CompletableDeferred()), ArquivoFalso(), salvo = salvo)
            assertEquals("", recriado.estado.value.texto)
        }

    @Test fun falaJaGravadaNaoVoltaDoEstadoSalvoAntesDaResposta() =
        runTest(dispatcher) {
            val salvo = SavedStateHandle()
            val arquivo = ArquivoFalso()
            val turno = CompletableDeferred<TurnoCliente>()
            val modelo = ConversaViewModel(caso(), sessao(), ClienteFalso(turno), arquivo, salvo = salvo)
            modelo.editar("Como está o caixa?")
            modelo.enviar()
            advanceUntilIdle()
            // O Android guarda o estado ao sair do app; a resposta chega depois e o processo é encerrado.
            val guardado = SavedStateHandle(salvo.keys().associateWith { salvo.get<Any?>(it) })
            turno.complete(TurnoCliente("Vou explicar.", emptyList(), "neutro"))
            advanceUntilIdle()

            val gravada = arquivo.salvas.last()
            val recriado =
                ConversaViewModel(caso(), gravada, ClienteFalso(CompletableDeferred()), arquivo, salvo = guardado)
            assertEquals("", recriado.estado.value.texto)

            recriado.editar("Próxima pergunta")
            val outraVez =
                ConversaViewModel(caso(), gravada, ClienteFalso(CompletableDeferred()), arquivo, salvo = guardado)
            assertEquals("Próxima pergunta", outraVez.estado.value.texto)
        }

    @Test fun ritmoDosDitadosSeguidosEntraSomadoNaFalaEnviadaELimpaAoGravar() =
        runTest(dispatcher) {
            val cliente = ClienteFalso(CompletableDeferred(TurnoCliente("Vou explicar.", emptyList(), "neutro")))
            val modelo = ConversaViewModel(caso(), sessao(), cliente, ArquivoFalso())
            modelo.editar("Como está o caixa?")
            modelo.anexarRitmo(RitmoFala(4_000, 4, 1))
            modelo.anexarRitmo(RitmoFala(2_000, 2, 0))
            modelo.enviar()
            advanceUntilIdle()
            assertEquals(
                RitmoFala(6_000, 6, 1),
                modelo.estado.value.sessao.mensagens
                    .first { it.autor == Autor.GERENTE }
                    .ritmo,
            )

            // Fala gravada: o acumulado acabou, e a próxima fala sem ditado não leva ritmo.
            modelo.editar("Outra pergunta")
            modelo.enviar()
            advanceUntilIdle()
            assertNull(
                modelo.estado.value.sessao.mensagens
                    .last { it.autor == Autor.GERENTE }
                    .ritmo,
            )
        }

    @Test fun cancelarOEnvioMantemORitmoParaOReenvio() =
        runTest(dispatcher) {
            val turno = CompletableDeferred<TurnoCliente>()
            val modelo = ConversaViewModel(caso(), sessao(), ClienteFalso(turno), ArquivoFalso())
            modelo.editar("Como está o caixa?")
            modelo.anexarRitmo(RitmoFala(4_000, 4, 0))
            modelo.enviar()
            advanceUntilIdle()
            modelo.cancelar()
            advanceUntilIdle()
            assertEquals("Como está o caixa?", modelo.estado.value.texto)

            turno.complete(TurnoCliente("Vou explicar.", emptyList(), "neutro"))
            modelo.enviar()
            advanceUntilIdle()
            assertEquals(
                RitmoFala(4_000, 4, 0),
                modelo.estado.value.sessao.mensagens
                    .first { it.autor == Autor.GERENTE }
                    .ritmo,
            )
        }

    @Test fun falhaDaIaMantemORitmoParaOReenvio() =
        runTest(dispatcher) {
            val cliente =
                object : ClienteVirtual {
                    override val limiteFalas = 12
                    var tentativas = 0

                    override suspend fun responder(
                        caso: Caso,
                        sessao: SessaoConversa,
                        texto: String,
                    ): TurnoCliente {
                        tentativas++
                        if (tentativas == 1) throw ErroIa("Sem conexão.", TipoErroIa.SEM_INTERNET)
                        return TurnoCliente("Vou explicar.", emptyList(), "neutro")
                    }
                }
            val modelo = ConversaViewModel(caso(), sessao(), cliente, ArquivoFalso())
            modelo.editar("Como está o caixa?")
            modelo.anexarRitmo(RitmoFala(4_000, 4, 0))
            modelo.enviar()
            advanceUntilIdle()
            assertNotNull(modelo.estado.value.erro)
            assertEquals("Como está o caixa?", modelo.estado.value.texto)

            modelo.enviar()
            advanceUntilIdle()
            assertEquals(
                RitmoFala(4_000, 4, 0),
                modelo.estado.value.sessao.mensagens
                    .first { it.autor == Autor.GERENTE }
                    .ritmo,
            )
        }

    @Test fun aplicarDicaELimparOTextoLimpamORitmoDaFalaEmMontagem() =
        runTest(dispatcher) {
            val cliente = ClienteFalso(CompletableDeferred(TurnoCliente("Vou explicar.", emptyList(), "neutro")))
            val modelo = ConversaViewModel(caso(), sessao(), cliente, ArquivoFalso())
            modelo.editar("Rascunho")
            modelo.anexarRitmo(RitmoFala(4_000, 4, 0))
            modelo.aplicarDica("Quando vence a parcela?")
            modelo.enviar()
            advanceUntilIdle()
            assertNull(
                modelo.estado.value.sessao.mensagens
                    .first { it.autor == Autor.GERENTE }
                    .ritmo,
            )

            modelo.anexarRitmo(RitmoFala(3_000, 3, 0))
            modelo.editar("   ")
            modelo.editar("Como está o caixa?")
            modelo.enviar()
            advanceUntilIdle()
            assertNull(
                modelo.estado.value.sessao.mensagens
                    .last { it.autor == Autor.GERENTE }
                    .ritmo,
            )
        }

    @Test fun editarUltimaFalaSubstituiTurnoERegeneraResposta() =
        runTest(dispatcher) {
            val inicial =
                sessao().copy(
                    mensagens =
                        listOf(
                            Mensagem("g1", Autor.GERENTE, "Pergunta com erro de digitação", 1),
                            Mensagem("c1", Autor.CLIENTE, "Resposta antiga", 2, fatosRevelados = listOf("f1"), humor = "cauteloso"),
                        ),
                    fatosRevelados = listOf("f1"),
                    humor = "cauteloso",
                )
            val cliente =
                ClienteFalso(CompletableDeferred(TurnoCliente("Resposta regenerada.", listOf("f2"), "receptivo")))
            val arquivo = ArquivoFalso()
            val modelo = ConversaViewModel(caso(), inicial, cliente, arquivo)

            modelo.iniciarEdicao("g1")
            assertEquals("g1", modelo.estado.value.editandoMensagemId)
            assertEquals("Pergunta com erro de digitação", modelo.estado.value.texto)

            modelo.editar("Pergunta corrigida")
            modelo.enviar()
            advanceUntilIdle()

            val final = modelo.estado.value.sessao
            assertNull(modelo.estado.value.editandoMensagemId)
            assertEquals("", modelo.estado.value.texto)
            assertEquals(2, final.mensagens.size)
            assertEquals("Pergunta corrigida", final.mensagens[0].texto)
            assertEquals("Resposta regenerada.", final.mensagens[1].texto)
            assertEquals("receptivo", final.mensagens[1].humor)
            assertEquals(listOf("f2"), final.fatosRevelados)
            assertEquals("receptivo", final.humor)
            assertEquals(1, arquivo.salvas.size)
            assertEquals(final, arquivo.salvas.single())
        }

    @Test fun retrocederFalaAnteriorTruncaTurnosRecalculaFatosRestauraHumorELimpaDicas() =
        runTest(dispatcher) {
            val inicial =
                sessao().copy(
                    mensagens =
                        listOf(
                            Mensagem("g1", Autor.GERENTE, "Fala 1", 1),
                            Mensagem("c1", Autor.CLIENTE, "Resp 1", 2, fatosRevelados = listOf("f1"), humor = "cauteloso"),
                            Mensagem("g2", Autor.GERENTE, "Fala 2 antiga", 3),
                            Mensagem("c2", Autor.CLIENTE, "Resp 2 antiga", 4, fatosRevelados = listOf("f2"), humor = "defensivo"),
                            Mensagem("g3", Autor.GERENTE, "Fala 3", 5),
                            Mensagem("c3", Autor.CLIENTE, "Resp 3", 6, fatosRevelados = listOf("f3"), humor = "irritado"),
                        ),
                    fatosRevelados = listOf("f1", "f2", "f3"),
                    humor = "irritado",
                )
            var sessaoRecebidaPelaIa: SessaoConversa? = null
            val cliente =
                object : ClienteVirtual {
                    override val limiteFalas = 12

                    override suspend fun responder(
                        caso: Caso,
                        sessao: SessaoConversa,
                        texto: String,
                    ): TurnoCliente {
                        sessaoRecebidaPelaIa = sessao
                        return TurnoCliente("Resp 2 nova", listOf("f4"), "colaborativo")
                    }
                }
            val arquivo = ArquivoFalso()
            val modelo = ConversaViewModel(caso(), inicial, cliente, arquivo)

            modelo.abrirDica()
            assertNotNull(modelo.estado.value.dicaLocal)

            modelo.iniciarEdicao("g2")
            modelo.editar("Fala 2 melhorada")
            modelo.enviar()
            advanceUntilIdle()

            val enviada = requireNotNull(sessaoRecebidaPelaIa)
            assertEquals(listOf("f1"), enviada.fatosRevelados)
            assertEquals("cauteloso", enviada.humor)
            assertEquals(3, enviada.mensagens.size)

            val final = modelo.estado.value.sessao
            assertEquals(4, final.mensagens.size)
            assertEquals(listOf("Fala 1", "Resp 1", "Fala 2 melhorada", "Resp 2 nova"), final.mensagens.map { it.texto })
            assertEquals(listOf("f1", "f4"), final.fatosRevelados)
            assertEquals("colaborativo", final.humor)
            assertNull(modelo.estado.value.dicaLocal)
            assertNull(modelo.estado.value.dicaIa)
            assertNull(modelo.estado.value.erroDicaIa)
            assertEquals(1, arquivo.salvas.size)
        }

    @Test fun cancelarEdicaoAntesDoEnvioRestauraRascunhoPrevio() =
        runTest(dispatcher) {
            val inicial =
                sessao().copy(
                    mensagens =
                        listOf(
                            Mensagem("g1", Autor.GERENTE, "Fala 1", 1),
                            Mensagem("c1", Autor.CLIENTE, "Resp 1", 2),
                        ),
                )
            val salvo = SavedStateHandle()
            val modelo =
                ConversaViewModel(caso(), inicial, ClienteFalso(CompletableDeferred()), ArquivoFalso(), salvo = salvo)
            modelo.editar("Rascunho ainda não enviado")
            modelo.iniciarEdicao("g1")
            assertEquals("Fala 1", modelo.estado.value.texto)
            assertEquals("g1", modelo.estado.value.editandoMensagemId)

            modelo.editar("Texto alterado")
            modelo.cancelarEdicao()

            assertNull(modelo.estado.value.editandoMensagemId)
            assertEquals("Rascunho ainda não enviado", modelo.estado.value.texto)
            assertEquals(inicial, modelo.estado.value.sessao)
        }

    @Test fun cancelarOuErroDuranteReenvioDeEdicaoRestauraSessaoCompletaEMantemRascunhoEditado() =
        runTest(dispatcher) {
            val inicial =
                sessao().copy(
                    mensagens =
                        listOf(
                            Mensagem("g1", Autor.GERENTE, "Fala 1", 1),
                            Mensagem("c1", Autor.CLIENTE, "Resp 1", 2, fatosRevelados = listOf("f1"), humor = "cauteloso"),
                            Mensagem("g2", Autor.GERENTE, "Fala 2", 3),
                            Mensagem("c2", Autor.CLIENTE, "Resp 2", 4, fatosRevelados = listOf("f2"), humor = "irritado"),
                        ),
                    fatosRevelados = listOf("f1", "f2"),
                    humor = "irritado",
                )
            // 1. Cancelamento em voo
            val arquivoCancelado = ArquivoFalso()
            val modeloCancel =
                ConversaViewModel(caso(), inicial, ClienteFalso(CompletableDeferred()), arquivoCancelado)
            modeloCancel.iniciarEdicao("g1")
            modeloCancel.editar("Fala 1 editada")
            modeloCancel.enviar()
            advanceUntilIdle()
            assertTrue(modeloCancel.estado.value.carregando)

            modeloCancel.cancelar()
            advanceUntilIdle()
            assertFalse(modeloCancel.estado.value.carregando)
            assertEquals(inicial, modeloCancel.estado.value.sessao)
            assertEquals("Fala 1 editada", modeloCancel.estado.value.texto)
            assertEquals("g1", modeloCancel.estado.value.editandoMensagemId)
            assertNull(modeloCancel.estado.value.erro)
            assertTrue(arquivoCancelado.salvas.isEmpty())

            // 2. ErroIa
            val turnoErro =
                CompletableDeferred<TurnoCliente>().apply {
                    completeExceptionally(ErroIa("Sem internet", TipoErroIa.SEM_INTERNET))
                }
            val arquivoErro = ArquivoFalso()
            val modeloErro = ConversaViewModel(caso(), inicial, ClienteFalso(turnoErro), arquivoErro)
            modeloErro.iniciarEdicao("g1")
            modeloErro.editar("Fala 1 com erro")
            modeloErro.enviar()
            advanceUntilIdle()
            assertFalse(modeloErro.estado.value.carregando)
            assertEquals(inicial, modeloErro.estado.value.sessao)
            assertEquals("Fala 1 com erro", modeloErro.estado.value.texto)
            assertEquals("g1", modeloErro.estado.value.editandoMensagemId)
            assertEquals(
                TipoErroIa.SEM_INTERNET,
                modeloErro.estado.value.erro
                    ?.tipo,
            )
            assertTrue(arquivoErro.salvas.isEmpty())
        }

    @Test fun editarFalaEmSessaoEncerradaReabreAConversaLimpaEncerramento() =
        runTest(dispatcher) {
            val encerrada =
                sessao().copy(
                    mensagens =
                        listOf(
                            Mensagem("g1", Autor.GERENTE, "Fala que fechou a sessão", 1),
                            Mensagem("c1", Autor.CLIENTE, "Encerramos por aqui.", 2, humor = "irritado"),
                        ),
                    humor = "irritado",
                    encerramento = "Pressão indevida",
                )
            val cliente =
                ClienteFalso(CompletableDeferred(TurnoCliente("Agora faz sentido.", emptyList(), "neutro", encerrar = null)))
            val arquivo = ArquivoFalso()
            val modelo = ConversaViewModel(caso(), encerrada, cliente, arquivo)

            modelo.iniciarEdicao("g1")
            modelo.editar("Vamos revisar juntos o fluxo de caixa?")
            modelo.enviar()
            advanceUntilIdle()

            val final = modelo.estado.value.sessao
            assertNull(final.encerramento)
            assertEquals("neutro", final.humor)
            assertEquals("Agora faz sentido.", final.mensagens.last().texto)
            assertEquals(1, arquivo.salvas.size)
        }

    @Test fun iniciarEdicaoFechaFolhaDeDicaECancelaDicaIaPendente() =
        runTest(dispatcher) {
            val inicial =
                sessao().copy(
                    mensagens =
                        listOf(
                            Mensagem("g1", Autor.GERENTE, "Fala 1", 1),
                            Mensagem("c1", Autor.CLIENTE, "Resp 1", 2),
                        ),
                )
            var cancelouDicaIa = false
            val pendente = CompletableDeferred<DicaIaConversa>()
            val treinadorSuspenso =
                object : TreinadorConversa {
                    override suspend fun sugerir(
                        caso: Caso,
                        sessao: SessaoConversa,
                    ): DicaIaConversa =
                        try {
                            pendente.await()
                        } catch (e: kotlinx.coroutines.CancellationException) {
                            cancelouDicaIa = true
                            throw e
                        }
                }
            val modelo =
                ConversaViewModel(
                    caso(),
                    inicial,
                    ClienteFalso(CompletableDeferred()),
                    ArquivoFalso(),
                    treinadorIa = treinadorSuspenso,
                )

            modelo.abrirDica()
            modelo.solicitarDicaIa()
            advanceUntilIdle()
            assertTrue(modelo.estado.value.folhaDicaAberta)
            assertTrue(modelo.estado.value.carregandoDicaIa)

            modelo.iniciarEdicao("g1")
            advanceUntilIdle()

            assertEquals("g1", modelo.estado.value.editandoMensagemId)
            assertFalse(modelo.estado.value.folhaDicaAberta)
            assertFalse(modelo.estado.value.carregandoDicaIa)
            assertTrue(cancelouDicaIa)
            assertNull(modelo.estado.value.dicaIa)
        }

    @Test fun dicasSaoRejeitadasEnquantoEdicaoInlineEstaAtiva() =
        runTest(dispatcher) {
            val inicial =
                sessao().copy(
                    mensagens =
                        listOf(
                            Mensagem("g1", Autor.GERENTE, "Fala 1", 1),
                            Mensagem("c1", Autor.CLIENTE, "Resp 1", 2),
                        ),
                )
            var chamadasIa = 0
            val treinadorIa =
                object : TreinadorConversa {
                    override suspend fun sugerir(
                        caso: Caso,
                        sessao: SessaoConversa,
                    ): DicaIaConversa {
                        chamadasIa++
                        return DicaIaConversa("Justificativa", "Sugestão da IA")
                    }
                }
            val arquivo = ArquivoFalso()
            val modelo =
                ConversaViewModel(
                    caso(),
                    inicial,
                    ClienteFalso(CompletableDeferred()),
                    arquivo,
                    treinadorIa = treinadorIa,
                )

            modelo.iniciarEdicao("g1")
            modelo.editar("Texto sendo editado")
            modelo.abrirDica()
            modelo.solicitarDicaIa()
            modelo.aplicarDica("Sugestão que não deve sobrescrever")
            advanceUntilIdle()

            assertEquals("g1", modelo.estado.value.editandoMensagemId)
            assertEquals("Texto sendo editado", modelo.estado.value.texto)
            assertFalse(modelo.estado.value.folhaDicaAberta)
            assertFalse(modelo.estado.value.carregandoDicaIa)
            assertNull(modelo.estado.value.dicaIa)
            assertNull(modelo.estado.value.erroDicaIa)
            assertEquals(0, modelo.estado.value.sessao.dicasUsadas)
            assertEquals(0, chamadasIa)
            assertTrue(arquivo.salvas.isEmpty())
        }

    @Test fun recriarViewModelComEdicaoInvalidaRestauraRascunhoPreEdicao() =
        runTest(dispatcher) {
            val inicial =
                sessao().copy(
                    mensagens =
                        listOf(
                            Mensagem("g1", Autor.GERENTE, "Fala 1", 1),
                            Mensagem("c1", Autor.CLIENTE, "Resp 1", 2),
                        ),
                )
            val salvo = SavedStateHandle()
            val modelo =
                ConversaViewModel(
                    caso(),
                    inicial,
                    ClienteFalso(CompletableDeferred()),
                    ArquivoFalso(),
                    salvo = salvo,
                )
            modelo.editar("Rascunho antes da edição")
            modelo.iniciarEdicao("g1")
            modelo.editar("Texto editado que ficou obsoleto")

            val recriado =
                ConversaViewModel(
                    caso(),
                    sessao(),
                    ClienteFalso(CompletableDeferred()),
                    ArquivoFalso(),
                    salvo = salvo,
                )

            assertNull(recriado.estado.value.editandoMensagemId)
            assertEquals("Rascunho antes da edição", recriado.estado.value.texto)
            assertEquals("Rascunho antes da edição", salvo.get<String>("conversa.rascunho"))
            assertNull(salvo.get<String>("conversa.editandoMensagemId"))
            assertNull(salvo.get<String>("conversa.rascunhoPreEdicao"))
        }

    private class ClienteFalso(
        private val turno: CompletableDeferred<TurnoCliente>,
    ) : ClienteVirtual {
        override val limiteFalas = 12
        var chamadas = 0

        override suspend fun responder(
            caso: Caso,
            sessao: SessaoConversa,
            texto: String,
        ): TurnoCliente {
            chamadas++
            return turno.await()
        }
    }

    private class ArquivoFalso(
        private val falharAoSalvar: Boolean = false,
        private val portao: CompletableDeferred<Unit>? = null,
    ) : ArquivoConversas {
        val salvas = mutableListOf<SessaoConversa>()
        var tentativasDeSalvar = 0

        override suspend fun salvar(sessao: SessaoConversa) {
            tentativasDeSalvar++
            portao?.await()
            if (falharAoSalvar) throw ErroIa("Falha ao gravar.", TipoErroIa.OUTRO)
            salvas += sessao
        }

        override suspend fun buscar(id: String): SessaoConversa? = salvas.lastOrNull { it.id == id }

        override suspend fun listar() = salvas.toList()

        override suspend fun doCaso(casoId: String): SessaoConversa? =
            salvas.lastOrNull {
                it.casoId ==
                    casoId
            }
    }

    private fun sessao() = SessaoConversa("sessao", "caso", criadaEm = 1, atualizadaEm = 1)

    private fun caso() =
        Caso(
            "caso",
            Empresa(
                "Fictícia",
                "Fictícia LTDA",
                "serviços",
                "Cidade/BR",
                2000,
                5,
                "Empresa fictícia",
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
            emptyList(),
            1,
        )
}
