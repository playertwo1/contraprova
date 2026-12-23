package contraprova.analise

import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.CancellationException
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
