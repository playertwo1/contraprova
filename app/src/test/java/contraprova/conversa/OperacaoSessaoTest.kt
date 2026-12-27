package contraprova.conversa

import contraprova.ia.ErroIa
import contraprova.ia.TipoErroIa
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class OperacaoSessaoTest {
    @Test
    fun entregaSessaoPendenteEntregaImediatamenteQuandoAnexada() {
        val entrega = EntregaSessaoPendente()
        val recebidas = mutableListOf<SessaoConversa>()
        val sessao = sessaoBase(atualizadaEm = 10L)

        entrega.definirCallback { recebidas += it }
        entrega.notificar(sessao)

        assertEquals(listOf(sessao), recebidas)
    }

    @Test
    fun entregaSessaoPendenteGuardaEnquantoDesanexadaEReentregaUmaVez() {
        val entrega = EntregaSessaoPendente()
        val recebidas = mutableListOf<SessaoConversa>()
        val primeira = sessaoBase(atualizadaEm = 10L)
        val segunda = sessaoBase(atualizadaEm = 20L, humor = "cauteloso")

        entrega.notificar(primeira)
        entrega.notificar(segunda)
        assertTrue(recebidas.isEmpty())

        entrega.definirCallback { recebidas += it }
        assertEquals(listOf(segunda), recebidas)

        entrega.definirCallback { recebidas += it }
        assertEquals(1, recebidas.size)
    }

    @Test
    fun entregaSessaoPendenteDescartaPendenteObsoletaMasPreservaMaisRecente() {
        val entrega = EntregaSessaoPendente()
        val recebidas = mutableListOf<SessaoConversa>()
        val antiga = sessaoBase(atualizadaEm = 10L)
        val pendente = sessaoBase(atualizadaEm = 20L, humor = "cauteloso")
        val maisRecente = sessaoBase(atualizadaEm = 30L, humor = "impaciente")

        entrega.notificar(pendente)
        entrega.descartarSeObsoleta(antiga)
        entrega.definirCallback { recebidas += it }
        assertEquals(listOf(pendente), recebidas)

        entrega.definirCallback(null)
        recebidas.clear()

        entrega.notificar(pendente)
        entrega.descartarSeObsoleta(pendente)
        entrega.definirCallback { recebidas += it }
        assertTrue(recebidas.isEmpty())

        entrega.definirCallback(null)
        entrega.notificar(pendente)
        entrega.descartarSeObsoleta(maisRecente)
        entrega.definirCallback { recebidas += it }
        assertTrue(recebidas.isEmpty())
    }

    @Test
    fun executorSemRecargaPreviaNaoConsultaArquivoAntesDaOperacao() =
        runTest {
            val inicial = sessaoBase(atualizadaEm = 10L)
            val maisRecenteNoBanco = inicial.copy(dicasUsadas = 2, atualizadaEm = 20L)
            val arquivo = ArquivoEspiao(maisRecenteNoBanco)
            val executor =
                ExecutorOperacaoSessao(
                    inicial = inicial,
                    arquivo = arquivo,
                    scope = this,
                    mensagemErroGenerico = "Erro generico",
                    recarregarAntesDaOperacao = false,
                )
            var buscasAntesDaOperacao = -1
            var sessaoRecebidaNaOperacao: SessaoConversa? = null

            executor.executar(
                operacao = { entrada ->
                    buscasAntesDaOperacao = arquivo.buscas
                    sessaoRecebidaNaOperacao = entrada
                    "ok"
                },
                mesclar = { base, valor -> base.copy(humor = valor) },
            )
            advanceUntilIdle()

            assertEquals(0, buscasAntesDaOperacao)
            assertEquals(inicial, sessaoRecebidaNaOperacao)
            assertEquals(1, arquivo.buscas)
            assertEquals("ok", executor.estado.value.sessao.humor)
            assertEquals(2, executor.estado.value.sessao.dicasUsadas)
            assertTrue(executor.estado.value.sessao.atualizadaEm >= maisRecenteNoBanco.atualizadaEm)
        }

    @Test
    fun executorComRecargaPreviaAtualizaEstadoAntesDaOperacaoEMesclaApos() =
        runTest {
            val inicial = sessaoBase(atualizadaEm = 10L)
            val antesDaOperacao = inicial.copy(dicasUsadas = 1, atualizadaEm = 20L)
            val duranteAOperacao = antesDaOperacao.copy(dicasUsadas = 3, atualizadaEm = 30L)
            val arquivo = ArquivoEspiao(antesDaOperacao)
            val portao = CompletableDeferred<String>()
            val executor =
                ExecutorOperacaoSessao(
                    inicial = inicial,
                    arquivo = arquivo,
                    scope = this,
                    mensagemErroGenerico = "Erro generico",
                    recarregarAntesDaOperacao = true,
                )
            var sessaoRecebidaNaOperacao: SessaoConversa? = null

            executor.executar(
                operacao = { entrada ->
                    sessaoRecebidaNaOperacao = entrada
                    portao.await()
                },
                mesclar = { base, valor -> base.copy(humor = valor) },
            )
            advanceUntilIdle()

            assertEquals(antesDaOperacao, sessaoRecebidaNaOperacao)
            assertEquals(antesDaOperacao, executor.estado.value.sessao)
            assertEquals(1, arquivo.buscas)

            arquivo.salvar(duranteAOperacao)
            portao.complete("resolvido")
            advanceUntilIdle()

            assertEquals(2, arquivo.buscas)
            assertEquals("resolvido", executor.estado.value.sessao.humor)
            assertEquals(3, executor.estado.value.sessao.dicasUsadas)
            assertFalse(executor.estado.value.carregando)
        }

    @Test
    fun executorIgnoraChamadaSimultaneaECancelaCorretamente() =
        runTest {
            val inicial = sessaoBase(atualizadaEm = 10L)
            val arquivo = ArquivoEspiao(inicial)
            val portao = CompletableDeferred<String>()
            val executor =
                ExecutorOperacaoSessao(
                    inicial = inicial,
                    arquivo = arquivo,
                    scope = this,
                    mensagemErroGenerico = "Erro generico",
                )
            var chamadas = 0

            executor.executar(
                operacao = {
                    chamadas++
                    portao.await()
                },
                mesclar = { base, valor -> base.copy(humor = valor) },
            )
            executor.executar(
                operacao = {
                    chamadas++
                    "segunda"
                },
                mesclar = { base, valor -> base.copy(humor = valor) },
            )
            advanceUntilIdle()

            assertEquals(1, chamadas)
            assertTrue(executor.estado.value.carregando)

            executor.cancelar()
            advanceUntilIdle()

            assertTrue(executor.estado.value.cancelada)
            assertFalse(executor.estado.value.carregando)
            assertNull(executor.estado.value.erro)
        }

    @Test
    fun executorPreservaErroIaEMapeiaExcecaoGenerica() =
        runTest {
            val inicial = sessaoBase(atualizadaEm = 10L)
            val arquivo = ArquivoEspiao(inicial)
            val executor =
                ExecutorOperacaoSessao(
                    inicial = inicial,
                    arquivo = arquivo,
                    scope = this,
                    mensagemErroGenerico = "Falha padrao.",
                )

            executor.executar<String>(
                operacao = { throw ErroIa("Sem internet", TipoErroIa.SEM_INTERNET) },
                mesclar = { base, _ -> base },
            )
            advanceUntilIdle()
            val erroIa = executor.estado.value.erro
            assertEquals(TipoErroIa.SEM_INTERNET, erroIa?.tipo)
            assertEquals("Sem internet", erroIa?.message)

            executor.executar<String>(
                operacao = { error("boom") },
                mesclar = { base, _ -> base },
            )
            advanceUntilIdle()
            val erroGenerico = executor.estado.value.erro
            assertEquals(TipoErroIa.OUTRO, erroGenerico?.tipo)
            assertEquals("Falha padrao.", erroGenerico?.message)
            assertFalse(executor.estado.value.carregando)
        }

    @Test
    fun executorSincronizarEntradaEExecutarInicialRespeitamFlagsEEntregaPendente() =
        runTest {
            val inicial = sessaoBase(atualizadaEm = 10L)
            val arquivo = ArquivoEspiao(inicial)
            val entrega = EntregaSessaoPendente()
            val executor =
                ExecutorOperacaoSessao(
                    inicial = inicial,
                    arquivo = arquivo,
                    scope = this,
                    mensagemErroGenerico = "Falha padrao.",
                    entregaSessao = entrega,
                )

            // Erro bloqueia execucao inicial ate reentrada com limparEstadoAnterior = true.
            executor.executar<String>(
                operacao = { throw ErroIa("Erro", TipoErroIa.OUTRO) },
                mesclar = { base, _ -> base },
            )
            advanceUntilIdle()
            assertNotNull(executor.estado.value.erro)

            var iniciou = 0
            executor.executarInicialSeNecessario({ true }) { iniciou++ }
            assertEquals(0, iniciou)

            executor.sincronizarEntrada(inicial, limparEstadoAnterior = false)
            assertNotNull(executor.estado.value.erro)

            val maisRecente = inicial.copy(dicasUsadas = 2, atualizadaEm = 25L)
            entrega.notificar(inicial.copy(dicasUsadas = 1, atualizadaEm = 15L))
            executor.sincronizarEntrada(maisRecente, limparEstadoAnterior = true)

            assertNull(executor.estado.value.erro)
            assertFalse(executor.estado.value.cancelada)
            assertEquals(maisRecente, executor.estado.value.sessao)

            val recebidas = mutableListOf<SessaoConversa>()
            executor.definirAoSessao { recebidas += it }
            assertTrue(recebidas.isEmpty())

            executor.executarInicialSeNecessario({ it.dicasUsadas == 2 }) { iniciou++ }
            assertEquals(1, iniciou)
        }

    private class ArquivoEspiao(
        inicial: SessaoConversa? = null,
    ) : ArquivoConversas {
        private val porId = linkedMapOf<String, SessaoConversa>()
        var buscas = 0

        init {
            if (inicial != null) porId[inicial.id] = inicial
        }

        override suspend fun salvar(sessao: SessaoConversa) {
            porId[sessao.id] = sessao
        }

        override suspend fun buscar(id: String): SessaoConversa? {
            buscas++
            return porId[id]
        }

        override suspend fun listar(): List<SessaoConversa> = porId.values.toList()

        override suspend fun doCaso(casoId: String): SessaoConversa? = porId.values.lastOrNull { it.casoId == casoId }
    }

    private fun sessaoBase(
        atualizadaEm: Long = 1L,
        humor: String = "neutro",
    ) = SessaoConversa(
        id = "sessao-1",
        casoId = "caso-1",
        criadaEm = 1L,
        atualizadaEm = atualizadaEm,
        humor = humor,
    )
}
