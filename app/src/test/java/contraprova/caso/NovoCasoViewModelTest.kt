package contraprova.caso

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewmodel.CreationExtras
import contraprova.ia.ErroIa
import contraprova.ia.TipoErroIa
import kotlinx.coroutines.CancellationException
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
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class NovoCasoViewModelTest {
    private val dispatcher = StandardTestDispatcher()

    @Before fun configurarMain() {
        Dispatchers.setMain(dispatcher)
    }

    @After fun restaurarMain() {
        Dispatchers.resetMain()
    }

    @Test fun sucessoGuardaOCasoEMantemONivel() =
        runTest(dispatcher) {
            val caso = casoTeste()
            val arquivo = ArquivoMemoria()
            val gerador = GeradorControlado(caso)
            val modelo = NovoCasoViewModel(gerador, arquivo)
            modelo.escolherNivel(Nivel.AVANCADO)
            modelo.gerar()
            advanceUntilIdle()
            assertEquals(Nivel.AVANCADO, gerador.nivelRecebido)
            assertEquals(Nivel.AVANCADO, modelo.estado.value.nivel)
            assertEquals(caso, arquivo.buscar(caso.id))
            assertEquals(caso, modelo.consumirCasoPronto())
            assertNull(modelo.estado.value.casoPronto)
            assertNull(modelo.estado.value.erro)
            assertFalse(modelo.estado.value.gerando)
        }

    @Test fun erroIaTipadoNaoViraOutroENivelPermanece() =
        runTest(dispatcher) {
            val tipos =
                listOf(
                    TipoErroIa.SEM_INTERNET,
                    TipoErroIa.COTA,
                    TipoErroIa.AUTENTICACAO,
                    TipoErroIa.CASO_INVALIDO,
                )
            for (tipo in tipos) {
                val modelo =
                    NovoCasoViewModel(
                        GeradorControlado(casoTeste(), ErroIa("falha-$tipo", tipo)),
                        ArquivoMemoria(),
                    )
                modelo.escolherNivel(Nivel.INTERMEDIARIO)
                modelo.gerar()
                advanceUntilIdle()
                assertEquals(
                    tipo,
                    modelo.estado.value.erro
                        ?.tipo,
                )
                assertEquals(
                    "falha-$tipo",
                    modelo.estado.value.erro
                        ?.message,
                )
                assertEquals(Nivel.INTERMEDIARIO, modelo.estado.value.nivel)
                assertFalse(modelo.estado.value.gerando)
                assertNull(modelo.estado.value.casoPronto)
            }
        }

    @Test fun excecaoGenericaViraOutroSemApagarONivel() =
        runTest(dispatcher) {
            val modelo =
                NovoCasoViewModel(
                    GeradorControlado(casoTeste(), IllegalStateException("boom")),
                    ArquivoMemoria(),
                )
            modelo.escolherNivel(Nivel.AVANCADO)
            modelo.gerar("Não foi possível gerar o caso.")
            advanceUntilIdle()
            assertEquals(
                TipoErroIa.OUTRO,
                modelo.estado.value.erro
                    ?.tipo,
            )
            assertEquals(
                "Não foi possível gerar o caso.",
                modelo.estado.value.erro
                    ?.message,
            )
            assertEquals(Nivel.AVANCADO, modelo.estado.value.nivel)
        }

    @Test fun cancelamentoNaoViraErroEMantemONivel() =
        runTest(dispatcher) {
            val gate = CompletableDeferred<Caso>()
            val arquivo = ArquivoMemoria()
            val modelo = NovoCasoViewModel(GeradorSuspenso(gate), arquivo)
            modelo.escolherNivel(Nivel.AVANCADO)
            modelo.gerar()
            advanceUntilIdle()
            assertTrue(modelo.estado.value.gerando)
            modelo.cancelar()
            advanceUntilIdle()
            assertFalse(modelo.estado.value.gerando)
            assertNull(modelo.estado.value.erro)
            assertEquals(Nivel.AVANCADO, modelo.estado.value.nivel)
            assertTrue(arquivo.listar().isEmpty())
        }

    @Test fun cancellationExceptionDoGeradorNaoViraErroIa() =
        runTest(dispatcher) {
            val modelo =
                NovoCasoViewModel(
                    GeradorControlado(casoTeste(), CancellationException("giro")),
                    ArquivoMemoria(),
                )
            modelo.gerar()
            advanceUntilIdle()
            assertNull(modelo.estado.value.erro)
            assertFalse(modelo.estado.value.gerando)
            assertEquals(Nivel.INICIANTE, modelo.estado.value.nivel)
        }

    @Test fun segundoGerarEnquantoOcupadoEIgnorado() =
        runTest(dispatcher) {
            val gate = CompletableDeferred<Caso>()
            val gerador = GeradorSuspenso(gate)
            val modelo = NovoCasoViewModel(gerador, ArquivoMemoria())
            modelo.gerar()
            modelo.gerar()
            advanceUntilIdle()
            assertEquals(1, gerador.chamadas)
            modelo.cancelar()
            advanceUntilIdle()
        }

    @Test fun opcoesPersonalizadasSaoEncaminhadasAoGerador() =
        runTest(dispatcher) {
            val caso = casoTeste()
            val gerador = GeradorControlado(caso)
            val modelo = NovoCasoViewModel(gerador, ArquivoMemoria())
            modelo.escolherNivel(Nivel.INTERMEDIARIO)
            modelo.ativarOutroSetor()
            modelo.editarOutroSetor("  logística fria  ")
            modelo.alternarSetoresIncomuns(false)
            modelo.escolherSituacaoCredito(SituacaoCredito.FRAGIL)
            modelo.editarFocoConversa("  negociar garantias  ")
            modelo.gerar()
            advanceUntilIdle()

            assertEquals(Nivel.INTERMEDIARIO, gerador.nivelRecebido)
            assertEquals(
                ParametrosGeracaoCaso(
                    setorPersonalizado = "logística fria",
                    incluirSetoresIncomuns = false,
                    situacaoCredito = SituacaoCredito.FRAGIL,
                    focoConversa = "negociar garantias",
                ),
                gerador.parametrosRecebidos,
            )
        }

    @Test fun factoryCriaInstanciaERejeitaClasseIncompativel() {
        class OutroViewModel : ViewModel()

        val fabrica = NovoCasoViewModel.Factory(GeradorControlado(casoTeste()), ArquivoMemoria())
        val modelo = fabrica.create(NovoCasoViewModel::class.java, CreationExtras.Empty)
        assertEquals(Nivel.INICIANTE, modelo.estado.value.nivel)
        assertThrows(IllegalArgumentException::class.java) {
            fabrica.create(OutroViewModel::class.java, CreationExtras.Empty)
        }
    }
}
