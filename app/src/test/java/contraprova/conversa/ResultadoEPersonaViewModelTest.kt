package contraprova.conversa

import contraprova.calibracao.NotaAutor
import contraprova.caso.Balanco
import contraprova.caso.Caso
import contraprova.caso.Dre
import contraprova.caso.Empresa
import contraprova.caso.FluxoCaixa
import contraprova.caso.Nivel
import contraprova.caso.Pedido
import contraprova.ia.ErroIa
import contraprova.ia.TipoErroIa
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class ResultadoEPersonaViewModelTest {
    private val dispatcher = StandardTestDispatcher()

    @Before
    fun configurarMain() {
        Dispatchers.setMain(dispatcher)
    }

    @After
    fun restaurarMain() {
        Dispatchers.resetMain()
    }

    @Test
    fun cancelarAvaliacaoSalvarNovasMensagensERetentarAvaliaEPersisteTodasAsMensagens() =
        runTest(dispatcher) {
            val portaoPrimeira = CompletableDeferred<AvaliacaoConversa>()
            val avaliacaoPronta = avaliacao(88)
            val sessoesAvaliadas = mutableListOf<SessaoConversa>()
            var chamadas = 0
            val avaliador =
                object : AvaliadorConversa {
                    override val criterios = listOf(CriterioConversa("clareza", "Clareza", "Claro?", 20))

                    override suspend fun avaliar(
                        caso: Caso,
                        sessao: SessaoConversa,
                    ): AvaliacaoConversa {
                        chamadas++
                        sessoesAvaliadas += sessao
                        return if (chamadas == 1) portaoPrimeira.await() else avaliacaoPronta
                    }
                }
            val inicial =
                sessaoBase().copy(
                    mensagens =
                        listOf(
                            Mensagem("g1", Autor.GERENTE, "Primeira pergunta", 1L),
                            Mensagem("c1", Autor.CLIENTE, "Primeira resposta", 2L),
                        ),
                    atualizadaEm = 10L,
                )
            val arquivo = ArquivoEmMemoria(inicial)
            val modelo = ResultadoConversaViewModel(caso(), inicial, avaliador, arquivo)

            modelo.avaliar()
            advanceUntilIdle()
            assertTrue(modelo.estado.value.carregando)

            modelo.cancelar()
            advanceUntilIdle()
            assertTrue(modelo.estado.value.cancelada)
            assertFalse(modelo.estado.value.carregando)

            val comNovasMensagens =
                inicial.copy(
                    mensagens =
                        inicial.mensagens +
                            listOf(
                                Mensagem("g2", Autor.GERENTE, "Segunda pergunta", 3L),
                                Mensagem("c2", Autor.CLIENTE, "Segunda resposta", 4L),
                            ),
                    fatosRevelados = listOf("f1", "f2"),
                    humor = "impaciente",
                    encerramento = "Encerrada pelo cliente",
                    dicasUsadas = 2,
                    atualizadaEm = 20L,
                )
            arquivo.salvar(comNovasMensagens)

            modelo.avaliar()
            advanceUntilIdle()

            assertEquals(2, chamadas)
            assertEquals(4, sessoesAvaliadas.last().mensagens.size)
            val salva = arquivo.buscar(inicial.id)!!
            assertEquals(4, salva.mensagens.size)
            assertEquals(listOf("f1", "f2"), salva.fatosRevelados)
            assertEquals("impaciente", salva.humor)
            assertEquals("Encerrada pelo cliente", salva.encerramento)
            assertEquals(2, salva.dicasUsadas)
            assertEquals(avaliacaoPronta, salva.avaliacao)
            assertNotNull(salva.resumoEntrega)
            assertEquals(4, salva.resumoEntrega!!.palavrasGerente)
            assertEquals(salva, modelo.estado.value.sessao)
        }

    @Test
    fun notaDoGerenteDuranteAAvaliacaoFicaJuntoDoResultado() =
        runTest(dispatcher) {
            val portao = CompletableDeferred<AvaliacaoConversa>()
            var chamadas = 0
            val avaliador =
                object : AvaliadorConversa {
                    override val criterios = emptyList<CriterioConversa>()

                    override suspend fun avaliar(
                        caso: Caso,
                        sessao: SessaoConversa,
                    ): AvaliacaoConversa {
                        chamadas++
                        return portao.await()
                    }
                }
            val inicial = sessaoBase()
            val arquivo = ArquivoEmMemoria(inicial)
            val modelo = ResultadoConversaViewModel(caso(), inicial, avaliador, arquivo)
            val nota = NotaAutor(mapOf("escuta" to 7), "Faltou ouvir", 1)

            modelo.avaliar()
            advanceUntilIdle()
            modelo.alterar({}) { it.copy(calibracao = nota) }
            advanceUntilIdle()
            modelo.avaliarInicialSeNecessario()
            assertTrue(modelo.estado.value.carregando)
            portao.complete(avaliacao(70))
            advanceUntilIdle()

            val salva = arquivo.buscar(inicial.id)!!
            assertEquals(nota, salva.calibracao)
            assertEquals(70, salva.avaliacao?.total)
            assertEquals(1, chamadas)
        }

    @Test
    fun avaliarMesclaApenasAvaliacaoEAtualizadaEmComRegistroMaisRecenteDoArquivo() =
        runTest(dispatcher) {
            val portao = CompletableDeferred<AvaliacaoConversa>()
            val avaliador =
                object : AvaliadorConversa {
                    override val criterios = emptyList<CriterioConversa>()

                    override suspend fun avaliar(
                        caso: Caso,
                        sessao: SessaoConversa,
                    ): AvaliacaoConversa = portao.await()
                }
            val inicial = sessaoBase().copy(atualizadaEm = 10L)
            val arquivo = ArquivoEmMemoria(inicial)
            val modelo = ResultadoConversaViewModel(caso(), inicial, avaliador, arquivo)

            modelo.avaliar()
            advanceUntilIdle()

            // Atualiza no arquivo enquanto a avaliacao esta em andamento.
            val atualizadaNoBanco =
                inicial.copy(
                    mensagens = listOf(Mensagem("g1", Autor.GERENTE, "Nova fala", 5L)),
                    fatosRevelados = listOf("f9"),
                    humor = "cauteloso",
                    encerramento = "Desfecho salvo",
                    dicasUsadas = 3,
                    atualizadaEm = 30L,
                )
            arquivo.salvar(atualizadaNoBanco)

            val nota = avaliacao(91)
            portao.complete(nota)
            advanceUntilIdle()

            val salva = arquivo.buscar(inicial.id)!!
            assertEquals(nota, salva.avaliacao)
            assertEquals(atualizadaNoBanco.mensagens, salva.mensagens)
            assertEquals(listOf("f9"), salva.fatosRevelados)
            assertEquals("cauteloso", salva.humor)
            assertEquals("Desfecho salvo", salva.encerramento)
            assertEquals(3, salva.dicasUsadas)
            assertTrue(salva.atualizadaEm >= atualizadaNoBanco.atualizadaEm)
        }

    @Test
    fun resultadoReentradaLimpaCanceladaEErroESincronizaSnapshotMaisRecente() =
        runTest(dispatcher) {
            var chamadas = 0
            val avaliador =
                object : AvaliadorConversa {
                    override val criterios = emptyList<CriterioConversa>()

                    override suspend fun avaliar(
                        caso: Caso,
                        sessao: SessaoConversa,
                    ): AvaliacaoConversa {
                        chamadas++
                        if (chamadas == 1) throw ErroIa("Sem conexao", TipoErroIa.SEM_INTERNET)
                        return avaliacao(77)
                    }
                }
            val inicial = sessaoBase().copy(atualizadaEm = 10L)
            val arquivo = ArquivoEmMemoria(inicial)
            val modelo = ResultadoConversaViewModel(caso(), inicial, avaliador, arquivo)

            modelo.avaliarInicialSeNecessario()
            advanceUntilIdle()
            assertNotNull(modelo.estado.value.erro)
            assertEquals(1, chamadas)

            // Recriacao sem sair da tela mantem o erro e nao repete chamada.
            modelo.sincronizarEntrada(inicial, limparEstadoAnterior = false)
            modelo.avaliarInicialSeNecessario()
            advanceUntilIdle()
            assertNotNull(modelo.estado.value.erro)
            assertEquals(1, chamadas)

            // Reentrada apos sair da rota limpa o erro, sincroniza snapshot mais recente e avalia.
            val maisRecente =
                inicial.copy(
                    mensagens = listOf(Mensagem("g1", Autor.GERENTE, "Fala nova", 2L)),
                    atualizadaEm = 25L,
                )
            arquivo.salvar(maisRecente)
            modelo.sincronizarEntrada(maisRecente, limparEstadoAnterior = true)
            assertNull(modelo.estado.value.erro)
            assertFalse(modelo.estado.value.cancelada)
            assertEquals(maisRecente, modelo.estado.value.sessao)

            modelo.avaliarInicialSeNecessario()
            advanceUntilIdle()
            assertEquals(2, chamadas)
            assertEquals(
                77,
                modelo.estado.value.sessao.avaliacao
                    ?.total,
            )
        }

    @Test
    fun resultadoEntregaSessaoPendenteAoReanexarSemDuplicarEIgnoraSnapshotAntigo() =
        runTest(dispatcher) {
            val portao = CompletableDeferred<AvaliacaoConversa>()
            val avaliador =
                object : AvaliadorConversa {
                    override val criterios = emptyList<CriterioConversa>()

                    override suspend fun avaliar(
                        caso: Caso,
                        sessao: SessaoConversa,
                    ): AvaliacaoConversa = portao.await()
                }
            val inicial = sessaoBase().copy(atualizadaEm = 10L)
            val arquivo = ArquivoEmMemoria(inicial)
            val modelo = ResultadoConversaViewModel(caso(), inicial, avaliador, arquivo)
            val recebidas = mutableListOf<SessaoConversa>()

            modelo.definirAoSessao { recebidas += it }
            modelo.avaliar()
            advanceUntilIdle()

            // Simula desanexacao durante recriacao da Activity.
            modelo.definirAoSessao(null)
            portao.complete(avaliacao(85))
            advanceUntilIdle()
            assertTrue(recebidas.isEmpty())
            assertEquals(
                85,
                modelo.estado.value.sessao.avaliacao
                    ?.total,
            )

            // Reanexa callback: deve entregar a atualizacao pendente uma unica vez.
            modelo.definirAoSessao { recebidas += it }
            assertEquals(1, recebidas.size)
            assertEquals(85, recebidas.single().avaliacao?.total)

            // Reanexacoes subsequentes (recomposicao) nao duplicam o callback.
            modelo.definirAoSessao { recebidas += it }
            assertEquals(1, recebidas.size)

            // Snapshot antigo vindo do pai durante recriacao nao sobrescreve a avaliacao ja concluida.
            modelo.sincronizarEntrada(inicial, limparEstadoAnterior = false)
            assertEquals(
                85,
                modelo.estado.value.sessao.avaliacao
                    ?.total,
            )
        }

    @Test
    fun resultadoReentradaNaoInterrompeJobEmAndamento() =
        runTest(dispatcher) {
            val portao = CompletableDeferred<AvaliacaoConversa>()
            val avaliador =
                object : AvaliadorConversa {
                    override val criterios = emptyList<CriterioConversa>()

                    override suspend fun avaliar(
                        caso: Caso,
                        sessao: SessaoConversa,
                    ): AvaliacaoConversa = portao.await()
                }
            val inicial = sessaoBase().copy(atualizadaEm = 10L)
            val modelo = ResultadoConversaViewModel(caso(), inicial, avaliador, ArquivoEmMemoria(inicial))

            modelo.avaliar()
            advanceUntilIdle()
            assertTrue(modelo.estado.value.carregando)

            modelo.sincronizarEntrada(inicial, limparEstadoAnterior = true)
            assertTrue(modelo.estado.value.carregando)

            portao.complete(avaliacao(70))
            advanceUntilIdle()
            assertFalse(modelo.estado.value.carregando)
            assertEquals(
                70,
                modelo.estado.value.sessao.avaliacao
                    ?.total,
            )
        }

    @Test
    fun personaSincronizaSnapshotMaisRecenteELimpaFlagsNaReentrada() =
        runTest(dispatcher) {
            val portao = CompletableDeferred<PersonaCliente>()
            var chamadas = 0
            val gerador =
                object : GeradorPersona {
                    override suspend fun gerar(caso: Caso): PersonaCliente {
                        chamadas++
                        return if (chamadas == 1) portao.await() else persona()
                    }
                }
            val inicial = sessaoBase().copy(persona = null, atualizadaEm = 10L)
            val arquivo = ArquivoEmMemoria(inicial)
            val modelo = PersonaViewModel(caso(), inicial, gerador, arquivo)

            modelo.gerarInicialSeNecessario()
            advanceUntilIdle()
            modelo.cancelar()
            advanceUntilIdle()
            assertTrue(modelo.estado.value.cancelada)
            assertEquals(1, chamadas)

            // Recriacao preserva cancelada e nao chama o gerador novamente.
            modelo.sincronizarEntrada(inicial, limparEstadoAnterior = false)
            modelo.gerarInicialSeNecessario()
            advanceUntilIdle()
            assertTrue(modelo.estado.value.cancelada)
            assertEquals(1, chamadas)

            // Reentrada com snapshot mais recente limpa cancelada e gera persona.
            val maisRecente = inicial.copy(dicasUsadas = 1, atualizadaEm = 20L)
            arquivo.salvar(maisRecente)
            modelo.sincronizarEntrada(maisRecente, limparEstadoAnterior = true)
            assertFalse(modelo.estado.value.cancelada)
            assertNull(modelo.estado.value.erro)
            assertEquals(maisRecente, modelo.estado.value.sessao)

            modelo.gerarInicialSeNecessario()
            advanceUntilIdle()
            assertEquals(2, chamadas)
            assertEquals(persona(), modelo.estado.value.sessao.persona)
        }

    @Test
    fun personaGerarBuscaRegistroMaisRecenteNoArquivoEMesclaApenasPersona() =
        runTest(dispatcher) {
            val gerador =
                object : GeradorPersona {
                    override suspend fun gerar(caso: Caso): PersonaCliente = persona()
                }
            val inicial = sessaoBase().copy(persona = null, atualizadaEm = 10L)
            val arquivo = ArquivoEmMemoria(inicial)
            val modelo = PersonaViewModel(caso(), inicial, gerador, arquivo)

            val atualizadaNoBanco =
                inicial.copy(
                    mensagens = listOf(Mensagem("g1", Autor.GERENTE, "Fala existente", 5L)),
                    fatosRevelados = listOf("f1"),
                    humor = "desconfiado",
                    encerramento = "Encerramento preservado",
                    dicasUsadas = 2,
                    atualizadaEm = 25L,
                )
            arquivo.salvar(atualizadaNoBanco)

            modelo.gerar()
            advanceUntilIdle()

            val salva = arquivo.buscar(inicial.id)!!
            assertEquals(persona(), salva.persona)
            assertEquals(atualizadaNoBanco.mensagens, salva.mensagens)
            assertEquals(listOf("f1"), salva.fatosRevelados)
            assertEquals("desconfiado", salva.humor)
            assertEquals("Encerramento preservado", salva.encerramento)
            assertEquals(2, salva.dicasUsadas)
            assertTrue(salva.atualizadaEm >= atualizadaNoBanco.atualizadaEm)
        }

    @Test
    fun personaEntregaSessaoPendenteAoReanexarSemDuplicar() =
        runTest(dispatcher) {
            val portao = CompletableDeferred<PersonaCliente>()
            val gerador =
                object : GeradorPersona {
                    override suspend fun gerar(caso: Caso): PersonaCliente = portao.await()
                }
            val inicial = sessaoBase().copy(persona = null, atualizadaEm = 10L)
            val modelo = PersonaViewModel(caso(), inicial, gerador, ArquivoEmMemoria(inicial))
            val recebidas = mutableListOf<SessaoConversa>()

            modelo.definirAoSessao { recebidas += it }
            modelo.gerar()
            advanceUntilIdle()

            modelo.definirAoSessao(null)
            portao.complete(persona())
            advanceUntilIdle()
            assertTrue(recebidas.isEmpty())

            modelo.definirAoSessao { recebidas += it }
            assertEquals(1, recebidas.size)
            assertEquals(persona(), recebidas.single().persona)

            modelo.definirAoSessao { recebidas += it }
            assertEquals(1, recebidas.size)
        }

    private class ArquivoEmMemoria(
        inicial: SessaoConversa? = null,
    ) : ArquivoConversas {
        private val porId = linkedMapOf<String, SessaoConversa>()

        init {
            if (inicial != null) porId[inicial.id] = inicial
        }

        override suspend fun salvar(sessao: SessaoConversa) {
            porId[sessao.id] = sessao
        }

        override suspend fun buscar(id: String): SessaoConversa? = porId[id]

        override suspend fun listar(): List<SessaoConversa> = porId.values.toList()

        override suspend fun doCaso(casoId: String): SessaoConversa? = porId.values.lastOrNull { it.casoId == casoId }
    }

    private fun sessaoBase() =
        SessaoConversa(
            id = "sessao-1",
            casoId = "caso-1",
            persona = persona(),
            criadaEm = 1L,
            atualizadaEm = 1L,
        )

    private fun persona() =
        PersonaCliente(
            nome = "Ana Ficticia",
            idade = 42,
            cargo = "Socia-diretora",
            temperamento = "prudente",
            estiloFala = "direta",
            prioridades = listOf("capital de giro"),
            irritaCom = listOf("respostas vagas"),
            objecoes = listOf("taxa de juros"),
            naoAceita = "garantia real",
        )

    private fun avaliacao(total: Int) =
        AvaliacaoConversa(
            criterios = listOf(NotaCriterioConversa("clareza", 10, "Justificativa", listOf("g1"))),
            total = total,
            resumo = "Resumo ficticio",
            comentarios = emptyList(),
            avaliadaEm = 100L,
        )

    private fun caso() =
        Caso(
            "caso-1",
            Empresa("Ficticia", "Ficticia LTDA", "servicos", "Cidade/BR", 2000, 5, "Empresa ficticia"),
            Nivel.INICIANTE,
            false,
            Pedido("capital", 1000, 12, "caixa", 0),
            Dre("2025", 10000, 0, 10000, 5000, 2000, 3000, 0, 0, 3000),
            Balanco("2025", 1, 1, 2, 1, 0, 1, 2, 30, 20, 0),
            FluxoCaixa("2025", 3000, 0, 0),
            emptyList(),
            emptyList(),
            emptyList(),
            emptyList(),
            1,
        )
}
