package contraprova.caso

import androidx.lifecycle.ViewModel
import contraprova.ia.ErroIa
import contraprova.ia.TipoErroIa
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class ExecutorGeracaoCasoTest {
    private data class EstadoTeste(
        val nivel: Nivel = Nivel.INICIANTE,
        val gerando: Boolean = false,
        val erro: ErroIa? = null,
        val casoPronto: Caso? = null,
    )

    private fun TestScope.criarExecutor(
        estado: MutableStateFlow<EstadoTeste> = MutableStateFlow(EstadoTeste()),
        arquivo: ArquivoCasos = ArquivoMemoria(),
    ) = ExecutorGeracaoCaso(estado, arquivo, this, EstadoTeste::casoPronto) { gerando, erro, caso ->
        copy(gerando = gerando, erro = erro, casoPronto = caso)
    }

    @Test fun sucessoPersisteCasoEEntregaConsumoUnico() =
        runTest {
            val estado = MutableStateFlow(EstadoTeste())
            val arquivo = ArquivoMemoria()
            val caso = casoTeste()
            val executor = criarExecutor(estado, arquivo)

            executor.executar(
                mensagemFalha = "Falha padrao.",
                prepararEstado = { it.copy(nivel = Nivel.AVANCADO) },
            ) { caso }

            assertTrue(estado.value.gerando)
            assertEquals(Nivel.AVANCADO, estado.value.nivel)

            advanceUntilIdle()

            assertEquals(caso, arquivo.buscar(caso.id))
            assertEquals(caso, executor.consumirCasoPronto())
            assertNull(executor.consumirCasoPronto())
            assertNull(estado.value.casoPronto)
            assertNull(estado.value.erro)
            assertFalse(estado.value.gerando)
        }

    @Test fun erroIaTipadoEPreservadoDiretamente() =
        runTest {
            val estado = MutableStateFlow(EstadoTeste(nivel = Nivel.INTERMEDIARIO))
            val executor = criarExecutor(estado)

            executor.executar(mensagemFalha = "Falha padrao.") {
                throw ErroIa("Sem internet", TipoErroIa.SEM_INTERNET)
            }
            advanceUntilIdle()

            assertEquals(TipoErroIa.SEM_INTERNET, estado.value.erro?.tipo)
            assertEquals("Sem internet", estado.value.erro?.message)
            assertEquals(Nivel.INTERMEDIARIO, estado.value.nivel)
            assertFalse(estado.value.gerando)
            assertNull(estado.value.casoPronto)
        }

    @Test fun excecaoGenericaUsaMensagemDeFallbackComoOutro() =
        runTest {
            val estado = MutableStateFlow(EstadoTeste(nivel = Nivel.AVANCADO))
            val executor = criarExecutor(estado)

            executor.executar(mensagemFalha = "Nao foi possivel gerar.") {
                error("boom")
            }
            advanceUntilIdle()

            assertEquals(TipoErroIa.OUTRO, estado.value.erro?.tipo)
            assertEquals("Nao foi possivel gerar.", estado.value.erro?.message)
            assertEquals(Nivel.AVANCADO, estado.value.nivel)
            assertFalse(estado.value.gerando)
            assertNull(estado.value.casoPronto)
        }

    @Test fun cancelarInterrompeTrabalhoSemErroESemPersistir() =
        runTest {
            val gate = CompletableDeferred<Caso>()
            val estado = MutableStateFlow(EstadoTeste(nivel = Nivel.AVANCADO))
            val arquivo = ArquivoMemoria()
            val executor = criarExecutor(estado, arquivo)

            executor.executar(mensagemFalha = "Falha padrao.") { gate.await() }
            advanceUntilIdle()
            assertTrue(estado.value.gerando)

            executor.cancelar()
            advanceUntilIdle()

            assertFalse(estado.value.gerando)
            assertNull(estado.value.erro)
            assertNull(estado.value.casoPronto)
            assertEquals(Nivel.AVANCADO, estado.value.nivel)
            assertTrue(arquivo.listar().isEmpty())
        }

    @Test fun cancellationExceptionDoGeradorERelancadaSemVirarErroIa() =
        runTest {
            val estado = MutableStateFlow(EstadoTeste())
            val executor = criarExecutor(estado)

            executor.executar(mensagemFalha = "Falha padrao.") {
                throw CancellationException("giro")
            }
            advanceUntilIdle()

            assertNull(estado.value.erro)
            assertFalse(estado.value.gerando)
        }

    @Test fun execucaoSimultaneaEnquantoJobAtivoEIgnorada() =
        runTest {
            val gate = CompletableDeferred<Caso>()
            val estado = MutableStateFlow(EstadoTeste(nivel = Nivel.INICIANTE))
            val executor = criarExecutor(estado)
            var chamadas = 0

            executor.executar(
                mensagemFalha = "Falha padrao.",
                prepararEstado = { it.copy(nivel = Nivel.INTERMEDIARIO) },
            ) {
                chamadas += 1
                gate.await()
            }
            executor.executar(
                mensagemFalha = "Falha padrao.",
                prepararEstado = { it.copy(nivel = Nivel.AVANCADO) },
            ) {
                chamadas += 1
                casoTeste()
            }
            advanceUntilIdle()

            assertEquals(1, chamadas)
            assertEquals(Nivel.INTERMEDIARIO, estado.value.nivel)
            executor.cancelar()
            advanceUntilIdle()
        }

    @Test fun fabricaViewModelCriaInstanciaERejeitaClasseIncompativel() {
        class ViewModelA : ViewModel()

        class ViewModelB : ViewModel()

        val instancia = ViewModelA()
        val fabrica = fabricaViewModel { instancia }

        assertSame(instancia, fabrica.create(ViewModelA::class.java))
        assertThrows(IllegalArgumentException::class.java) {
            fabrica.create(ViewModelB::class.java)
        }
    }
}
