package contraprova.analise

import androidx.lifecycle.viewModelScope
import contraprova.caso.Balanco
import contraprova.caso.Caso
import contraprova.caso.Dre
import contraprova.caso.Empresa
import contraprova.caso.FluxoCaixa
import contraprova.caso.Nivel
import contraprova.caso.Pedido
import contraprova.ia.ErroIa
import contraprova.ia.TipoErroIa
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.job
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class AnaliseViewModelTest {
    private val dispatcher = StandardTestDispatcher()

    @Before fun configurarMain() {
        Dispatchers.setMain(dispatcher)
    }

    @After fun restaurarMain() {
        Dispatchers.resetMain()
    }

    @Test fun empateDeRelogioMantemAMemoria() {
        val memoria = sessao(10, "em memória")
        val disco = sessao(10, "no disco")
        val maisNova = sessao(11, "no disco")
        assertEquals(memoria, sessaoParaRestaurar(memoria, disco))
        assertEquals(memoria, sessaoParaRestaurar(memoria, null))
        assertEquals(maisNova, sessaoParaRestaurar(memoria, maisNova))
    }

    @Test fun restaurarMantemEdicaoMaisRecenteEGravaSemDebounce() =
        runTest(dispatcher) {
            val arquivo = ArquivoFake()
            val disco = sessao(1, "antiga")
            val memoria = sessao(10, "edição recente")
            arquivo.aoBuscar = { disco }
            val modelo = AnaliseViewModel(arquivo, memoria, dispatcher)
            modelo.restaurar(memoria.id, memoria)
            advanceUntilIdle()
            assertEquals("edição recente", modelo.estado.value.sessao.decisao.justificativa)
            assertEquals(
                "edição recente",
                arquivo.salvas
                    .single()
                    .decisao.justificativa,
            )
            assertFalse(modelo.estado.value.restaurando)
            assertNull(modelo.estado.value.erro)
        }

    @Test fun restaurarPrefereDiscoQuandoMaisRecente() =
        runTest(dispatcher) {
            val arquivo = ArquivoFake()
            val disco = sessao(20, "vinda do disco")
            arquivo.aoBuscar = { disco }
            val modelo = AnaliseViewModel(arquivo, sessao(5, "inicial"), dispatcher)
            modelo.restaurar("s", sessao(5, "inicial"))
            advanceUntilIdle()
            assertEquals("vinda do disco", modelo.estado.value.sessao.decisao.justificativa)
            assertTrue(arquivo.salvas.isEmpty())
        }

    @Test fun restaurarNaoGravaCancelamentoComoErro() =
        runTest(dispatcher) {
            val arquivo = ArquivoFake()
            arquivo.aoBuscar = { throw CancellationException("cancelado") }
            val modelo = AnaliseViewModel(arquivo, sessao(5, "inicial"), dispatcher)
            modelo.restaurar("s", sessao(5, "inicial"))
            advanceUntilIdle()
            assertNull(modelo.estado.value.erro)
            assertNull(modelo.estado.value.erroRecuperacao)
            assertFalse(modelo.estado.value.restaurando)
        }

    @Test fun falhaAoRecuperarContinuaVisivel() =
        runTest(dispatcher) {
            val arquivo = ArquivoFake()
            arquivo.aoBuscar = { throw IllegalStateException("disco cheio") }
            val modelo = AnaliseViewModel(arquivo, sessao(5, "inicial"), dispatcher)
            modelo.restaurar("s", sessao(5, "inicial"))
            advanceUntilIdle()
            assertEquals("Não foi possível recuperar a análise.", modelo.estado.value.erroRecuperacao)
            assertEquals("inicial", modelo.estado.value.sessao.decisao.justificativa)
        }

    @Test fun sairNoMeioDoDebounceGravaSemMarcarErro() =
        runTest(dispatcher) {
            val arquivo = ArquivoFake()
            val modelo = AnaliseViewModel(arquivo, sessao(1, "antiga"), dispatcher)
            modelo.atualizar(sessao(1, "texto novo"), debounceMs = 60_000)
            runCurrent()
            assertTrue(arquivo.salvas.isEmpty())
            modelo.viewModelScope.coroutineContext.job
                .cancel()
            advanceUntilIdle()
            assertEquals(
                "texto novo",
                arquivo.salvas
                    .single()
                    .decisao.justificativa,
            )
            assertNull(modelo.estado.value.erro)
        }

    @Test fun salvarAntesDeSairRelancaCancelamento() =
        runTest(dispatcher) {
            val arquivo = ArquivoFake()
            arquivo.aoSalvar = { throw CancellationException("cancelado") }
            val modelo = AnaliseViewModel(arquivo, sessao(1, "atual"), dispatcher)
            try {
                modelo.salvarAntesDeSair()
                fail("cancelamento engolido")
            } catch (_: CancellationException) {
            }
            assertNull(modelo.estado.value.erro)
        }

    @Test fun salvarAntesDeSairGuardaFalhaDeDisco() =
        runTest(dispatcher) {
            val arquivo = ArquivoFake()
            arquivo.aoSalvar = { throw IllegalStateException("disco cheio") }
            val modelo = AnaliseViewModel(arquivo, sessao(1, "atual"), dispatcher)
            assertNull(modelo.salvarAntesDeSair())
            assertEquals("Não foi possível salvar a análise.", modelo.estado.value.erro)
        }

    @Test fun salvarConfirmadoNaoPublicaAlteracaoQuandoDiscoFalha() =
        runTest(dispatcher) {
            val arquivo = ArquivoFake()
            arquivo.aoSalvar = { throw IllegalStateException("sem espaço") }
            val inicial = sessao(1, "base").copy(fichaPendente = true)
            val modelo = AnaliseViewModel(arquivo, inicial, dispatcher)
            var falhou = false

            modelo.salvarConfirmado({ falhou = true }) {
                it.copy(calibracao = contraprova.calibracao.NotaAutor(mapOf("RISCO" to 5), "", 10L), fichaPendente = false)
            }
            advanceUntilIdle()

            assertTrue(falhou)
            assertNull(modelo.estado.value.sessao.calibracao)
            assertTrue(modelo.estado.value.sessao.fichaPendente)
        }

    @Test fun atualizarFalhaAoSalvarMostraMensagemPadraoSemTextoDaExcecao() =
        runTest(dispatcher) {
            val arquivo = ArquivoFake()
            arquivo.aoSalvar = { throw IllegalStateException("SQLiteException: disk I/O error") }
            val modelo = AnaliseViewModel(arquivo, sessao(1, "antiga"), dispatcher)
            modelo.atualizar(sessao(2, "texto novo"))
            advanceUntilIdle()
            assertEquals("Não foi possível salvar a análise.", modelo.estado.value.erro)
            assertFalse(modelo.estado.value.salvando)
        }

    @Test fun gerarContraprovaPersisteResultadoENaoDuplicaEnquantoAtiva() =
        runTest(dispatcher) {
            val arquivo = ArquivoFake()
            val modelo = AnaliseViewModel(arquivo, sessao(1, "base"), dispatcher)
            val bloqueio = CompletableDeferred<Contraprova>()
            var chamadas = 0
            val contraditor =
                object : Contraditor {
                    override suspend fun gerar(
                        caso: Caso,
                        sessao: SessaoAnalise,
                    ): Contraprova {
                        chamadas++
                        return bloqueio.await()
                    }
                }

            modelo.gerarContraprova(casoTeste(), contraditor)
            modelo.gerarContraprova(casoTeste(), contraditor)
            runCurrent()
            assertEquals(1, chamadas)
            assertTrue(modelo.estado.value.carregandoContraprova)

            bloqueio.complete(
                Contraprova(
                    "Objeção central",
                    listOf("Ponto 1"),
                    "Fato novo relevante",
                    20L,
                ),
            )
            advanceUntilIdle()

            assertEquals(1, chamadas)
            assertFalse(modelo.estado.value.carregandoContraprova)
            assertNull(modelo.estado.value.erroContraprova)
            assertEquals(
                "Objeção central",
                modelo.estado.value.sessao.contraprova
                    ?.teseOposta,
            )
            assertEquals(
                "Objeção central",
                arquivo.salvas
                    .last()
                    .contraprova
                    ?.teseOposta,
            )
        }

    @Test fun cancelarContraprovaRegistraErroSemPersistir() =
        runTest(dispatcher) {
            val arquivo = ArquivoFake()
            val modelo = AnaliseViewModel(arquivo, sessao(1, "base"), dispatcher)
            val bloqueio = CompletableDeferred<Contraprova>()
            val contraditor =
                object : Contraditor {
                    override suspend fun gerar(
                        caso: Caso,
                        sessao: SessaoAnalise,
                    ): Contraprova = bloqueio.await()
                }

            modelo.gerarContraprova(casoTeste(), contraditor)
            runCurrent()
            modelo.cancelarContraprova()
            advanceUntilIdle()

            assertFalse(modelo.estado.value.carregandoContraprova)
            assertEquals(
                "A contraprova foi cancelada. Tente de novo.",
                modelo.estado.value.erroContraprova
                    ?.message,
            )
            assertTrue(arquivo.salvas.isEmpty())
        }

    @Test fun avaliarAnalisePersisteResultadoEMantemErroAoFalhar() =
        runTest(dispatcher) {
            val arquivo = ArquivoFake()
            val modelo = AnaliseViewModel(arquivo, sessao(1, "base"), dispatcher)
            var chamadas = 0
            val avaliador =
                object : Avaliador {
                    override suspend fun avaliar(
                        caso: Caso,
                        sessao: SessaoAnalise,
                    ): Avaliacao {
                        chamadas++
                        if (chamadas == 1) throw ErroIa("Sem conexão", TipoErroIa.SEM_INTERNET)
                        return Avaliacao(emptyList(), 84, emptyList(), emptyList(), emptyList(), emptyList(), 30L)
                    }
                }

            modelo.avaliarAnalise(casoTeste(), avaliador)
            advanceUntilIdle()
            assertEquals(1, chamadas)
            assertEquals(
                "Sem conexão",
                modelo.estado.value.erroAvaliacao
                    ?.message,
            )
            assertNull(modelo.estado.value.sessao.avaliacao)

            modelo.avaliarAnalise(casoTeste(), avaliador)
            advanceUntilIdle()
            assertEquals(2, chamadas)
            assertNull(modelo.estado.value.erroAvaliacao)
            assertEquals(
                84,
                modelo.estado.value.sessao.avaliacao
                    ?.total,
            )
            assertEquals(
                84,
                arquivo.salvas
                    .last()
                    .avaliacao
                    ?.total,
            )
        }

    @Test fun limparErrosIaLimpaErrosDeContraprovaEAvaliacao() =
        runTest(dispatcher) {
            val arquivo = ArquivoFake()
            val modelo = AnaliseViewModel(arquivo, sessao(1, "base"), dispatcher)
            modelo.avaliarAnalise(
                casoTeste(),
                object : Avaliador {
                    override suspend fun avaliar(
                        caso: Caso,
                        sessao: SessaoAnalise,
                    ): Avaliacao = throw ErroIa("Erro simulado", TipoErroIa.OUTRO)
                },
            )
            advanceUntilIdle()
            assertNotNull(modelo.estado.value.erroAvaliacao)

            modelo.limparErrosIa()
            assertNull(modelo.estado.value.erroAvaliacao)
            assertNull(modelo.estado.value.erroContraprova)
        }

    @Test fun avaliarAnalisePreservaAvaliacaoExistenteEmCasoDeErro() =
        runTest(dispatcher) {
            val arquivo = ArquivoFake()
            val avaliacaoExistente =
                Avaliacao(emptyList(), 78, listOf("Observado"), emptyList(), emptyList(), emptyList(), 15L)
            val inicial = sessao(1, "base").copy(avaliacao = avaliacaoExistente)
            val modelo = AnaliseViewModel(arquivo, inicial, dispatcher)

            modelo.avaliarAnalise(
                casoTeste(),
                object : Avaliador {
                    override suspend fun avaliar(
                        caso: Caso,
                        sessao: SessaoAnalise,
                    ): Avaliacao = throw ErroIa("Sem conexão", TipoErroIa.SEM_INTERNET)
                },
            )
            advanceUntilIdle()

            assertFalse(modelo.estado.value.carregandoAvaliacao)
            assertEquals(
                "Sem conexão",
                modelo.estado.value.erroAvaliacao
                    ?.message,
            )
            assertEquals(avaliacaoExistente, modelo.estado.value.sessao.avaliacao)

            modelo.avaliarAnalise(
                casoTeste(),
                object : Avaliador {
                    override suspend fun avaliar(
                        caso: Caso,
                        sessao: SessaoAnalise,
                    ): Avaliacao = throw IllegalStateException("falha inesperada")
                },
            )
            advanceUntilIdle()

            assertFalse(modelo.estado.value.carregandoAvaliacao)
            assertEquals(
                "A avaliação não pôde ser concluída. Tente novamente.",
                modelo.estado.value.erroAvaliacao
                    ?.message,
            )
            assertEquals(
                TipoErroIa.OUTRO,
                modelo.estado.value.erroAvaliacao
                    ?.tipo,
            )
            assertEquals(avaliacaoExistente, modelo.estado.value.sessao.avaliacao)
        }

    @Test fun excecaoGenericaMapeiaParaMensagensPadraoNaContraprovaEAvaliacao() =
        runTest(dispatcher) {
            val arquivo = ArquivoFake()
            val modelo = AnaliseViewModel(arquivo, sessao(1, "base"), dispatcher)

            modelo.gerarContraprova(
                casoTeste(),
                object : Contraditor {
                    override suspend fun gerar(
                        caso: Caso,
                        sessao: SessaoAnalise,
                    ): Contraprova = throw RuntimeException("erro interno")
                },
            )
            modelo.avaliarAnalise(
                casoTeste(),
                object : Avaliador {
                    override suspend fun avaliar(
                        caso: Caso,
                        sessao: SessaoAnalise,
                    ): Avaliacao = throw RuntimeException("erro interno")
                },
            )
            advanceUntilIdle()

            assertFalse(modelo.estado.value.carregandoContraprova)
            assertEquals(
                "Não foi possível preparar a contraprova. Tente novamente.",
                modelo.estado.value.erroContraprova
                    ?.message,
            )
            assertEquals(
                TipoErroIa.OUTRO,
                modelo.estado.value.erroContraprova
                    ?.tipo,
            )

            assertFalse(modelo.estado.value.carregandoAvaliacao)
            assertEquals(
                "A avaliação não pôde ser concluída. Tente novamente.",
                modelo.estado.value.erroAvaliacao
                    ?.message,
            )
            assertEquals(
                TipoErroIa.OUTRO,
                modelo.estado.value.erroAvaliacao
                    ?.tipo,
            )
        }

    @Test fun investigarPersisteRespostaENaoDuplicaEnquantoAtiva() =
        runTest(dispatcher) {
            val arquivo = ArquivoFake()
            val modelo = AnaliseViewModel(arquivo, sessao(1, "base"), dispatcher)
            val bloqueio = CompletableDeferred<Pergunta>()
            var chamadas = 0
            val investigador =
                object : Investigador {
                    override suspend fun perguntar(
                        caso: Caso,
                        sessao: SessaoAnalise,
                        texto: String,
                    ): Pergunta {
                        chamadas++
                        return bloqueio.await()
                    }

                    override fun sugestoes(
                        caso: Caso,
                        sessao: SessaoAnalise,
                    ) = emptyList<String>()
                }

            modelo.investigar(casoTeste(), investigador, "   ")
            runCurrent()
            assertEquals(0, chamadas)
            assertFalse(modelo.estado.value.carregandoInvestigacao)

            modelo.investigar(casoTeste(), investigador, "  Como está o caixa?  ")
            modelo.investigar(casoTeste(), investigador, "Outra pergunta simultânea")
            runCurrent()
            assertEquals(1, chamadas)
            assertTrue(modelo.estado.value.carregandoInvestigacao)

            bloqueio.complete(
                Pergunta(
                    id = "p1",
                    texto = "Como está o caixa?",
                    resposta = "Caixa pressionado por estoque alto.",
                    fatosLiberados = emptyList(),
                    feitaEm = 25L,
                ),
            )
            advanceUntilIdle()

            assertEquals(1, chamadas)
            assertFalse(modelo.estado.value.carregandoInvestigacao)
            assertNull(modelo.estado.value.erroInvestigacao)
            assertEquals(
                "Caixa pressionado por estoque alto.",
                modelo.estado.value.sessao.perguntas
                    .single()
                    .resposta,
            )
            assertEquals(
                "Caixa pressionado por estoque alto.",
                arquivo.salvas
                    .last()
                    .perguntas
                    .single()
                    .resposta,
            )
        }

    @Test fun cancelarInvestigacaoRegistraErroSemPersistir() =
        runTest(dispatcher) {
            val arquivo = ArquivoFake()
            val modelo = AnaliseViewModel(arquivo, sessao(1, "base"), dispatcher)
            val bloqueio = CompletableDeferred<Pergunta>()
            val investigador =
                object : Investigador {
                    override suspend fun perguntar(
                        caso: Caso,
                        sessao: SessaoAnalise,
                        texto: String,
                    ): Pergunta = bloqueio.await()

                    override fun sugestoes(
                        caso: Caso,
                        sessao: SessaoAnalise,
                    ) = emptyList<String>()
                }

            modelo.investigar(casoTeste(), investigador, "Qual a inadimplência?")
            runCurrent()
            modelo.cancelarInvestigacao()
            advanceUntilIdle()

            assertFalse(modelo.estado.value.carregandoInvestigacao)
            assertEquals(
                "A investigação foi cancelada. Tente de novo.",
                modelo.estado.value.erroInvestigacao
                    ?.message,
            )
            assertTrue(
                modelo.estado.value.sessao.perguntas
                    .isEmpty(),
            )
            assertTrue(arquivo.salvas.isEmpty())
        }

    @Test fun investigarMantemErroAoFalharELimpaAoTentarNovamente() =
        runTest(dispatcher) {
            val arquivo = ArquivoFake()
            val modelo = AnaliseViewModel(arquivo, sessao(1, "base"), dispatcher)
            var chamadas = 0
            val investigador =
                object : Investigador {
                    override suspend fun perguntar(
                        caso: Caso,
                        sessao: SessaoAnalise,
                        texto: String,
                    ): Pergunta {
                        chamadas++
                        if (chamadas == 1) throw ErroIa("Sem conexão", TipoErroIa.SEM_INTERNET)
                        if (chamadas == 2) throw RuntimeException("erro interno")
                        return Pergunta("p2", texto, "Resposta obtida.", emptyList(), 40L)
                    }

                    override fun sugestoes(
                        caso: Caso,
                        sessao: SessaoAnalise,
                    ) = emptyList<String>()
                }

            modelo.investigar(casoTeste(), investigador, "Qual o giro?")
            advanceUntilIdle()
            assertEquals(1, chamadas)
            assertEquals(
                "Sem conexão",
                modelo.estado.value.erroInvestigacao
                    ?.message,
            )
            assertEquals(
                TipoErroIa.SEM_INTERNET,
                modelo.estado.value.erroInvestigacao
                    ?.tipo,
            )
            assertTrue(
                modelo.estado.value.sessao.perguntas
                    .isEmpty(),
            )

            modelo.investigar(casoTeste(), investigador, "Qual o giro?")
            advanceUntilIdle()
            assertEquals(2, chamadas)
            assertEquals(
                "Não foi possível responder. Tente novamente.",
                modelo.estado.value.erroInvestigacao
                    ?.message,
            )
            assertEquals(
                TipoErroIa.OUTRO,
                modelo.estado.value.erroInvestigacao
                    ?.tipo,
            )

            modelo.investigar(casoTeste(), investigador, "Qual o giro?")
            advanceUntilIdle()
            assertEquals(3, chamadas)
            assertNull(modelo.estado.value.erroInvestigacao)
            assertEquals(1, modelo.estado.value.sessao.perguntas.size)
            assertEquals(
                "Resposta obtida.",
                arquivo.salvas
                    .last()
                    .perguntas
                    .single()
                    .resposta,
            )
        }

    @Test fun limparErrosIaTambemLimpaErroDeInvestigacao() =
        runTest(dispatcher) {
            val arquivo = ArquivoFake()
            val modelo = AnaliseViewModel(arquivo, sessao(1, "base"), dispatcher)
            modelo.investigar(
                casoTeste(),
                object : Investigador {
                    override suspend fun perguntar(
                        caso: Caso,
                        sessao: SessaoAnalise,
                        texto: String,
                    ): Pergunta = throw ErroIa("Erro de investigação", TipoErroIa.OUTRO)

                    override fun sugestoes(
                        caso: Caso,
                        sessao: SessaoAnalise,
                    ) = emptyList<String>()
                },
                "Pergunta teste",
            )
            advanceUntilIdle()
            assertNotNull(modelo.estado.value.erroInvestigacao)

            modelo.limparErrosIa()
            assertNull(modelo.estado.value.erroInvestigacao)
            assertNull(modelo.estado.value.erroContraprova)
            assertNull(modelo.estado.value.erroAvaliacao)
        }

    private fun casoTeste() =
        Caso(
            id = "c",
            empresa = Empresa("Aurora", "Aurora Ltda.", "Comércio", "SP", 2012, 8, "Resumo"),
            nivel = Nivel.INICIANTE,
            incomum = false,
            pedido = Pedido("Giro", 1000, 12, "Estoque", 0),
            dre = Dre("2026", 0, 0, 0, 0, 0, 0, 0, 0, 0),
            balanco = Balanco("2026", 0, 0, 0, 0, 0, 0, 0, 0, 0, 0),
            fluxo = FluxoCaixa("2026", 0, 0, 0),
            dividas = emptyList(),
            garantias = emptyList(),
            documentosFaltantes = emptyList(),
            fatosOcultos = emptyList(),
            criadoEm = 1L,
        )

    private fun sessao(
        atualizadaEm: Long,
        justificativa: String,
    ) = SessaoAnalise(
        "s",
        "c",
        decisao = Decisao(justificativa = justificativa),
        criadaEm = 1,
        atualizadaEm = atualizadaEm,
    )

    private class ArquivoFake : ArquivoSessoes {
        val salvas = mutableListOf<SessaoAnalise>()
        var aoBuscar: suspend (String) -> SessaoAnalise? = { null }
        var aoSalvar: suspend (SessaoAnalise) -> Unit = {}

        override suspend fun salvar(sessao: SessaoAnalise) {
            aoSalvar(sessao)
            salvas += sessao
        }

        override suspend fun buscar(id: String) = aoBuscar(id)

        override suspend fun listar() = salvas.toList()

        override suspend fun doCaso(casoId: String) = salvas.filter { it.casoId == casoId }.maxByOrNull { it.atualizadaEm }
    }
}
