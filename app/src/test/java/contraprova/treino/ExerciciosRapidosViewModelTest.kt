package contraprova.treino

import contraprova.caso.Balanco
import contraprova.caso.Caso
import contraprova.caso.CasoReferencia
import contraprova.caso.CriterioRubrica
import contraprova.caso.DecisaoAlternativa
import contraprova.caso.Dre
import contraprova.caso.Empresa
import contraprova.caso.FluxoCaixa
import contraprova.caso.Nivel
import contraprova.caso.Pedido
import contraprova.caso.PerguntaEssencial
import contraprova.caso.PosturaDecisao
import contraprova.caso.ReferenciaCaso
import contraprova.caso.SituacaoReferencia
import contraprova.caso.TemaReferencia
import contraprova.ui.EstadoTela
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
class ExerciciosRapidosViewModelTest {
    private val dispatcher = StandardTestDispatcher()

    @Before fun configurarMain() {
        Dispatchers.setMain(dispatcher)
    }

    @After fun restaurarMain() {
        Dispatchers.resetMain()
    }

    @Test fun carregaBibliotecaNoInitERecarregaAposErro() =
        runTest(dispatcher) {
            var tentativas = 0
            val modelo =
                ExerciciosRapidosViewModel(
                    registro = RegistroMemoria(),
                    carregar = {
                        tentativas++
                        if (tentativas == 1) throw IllegalStateException("falha simulada")
                        listOf(casoReferenciaExemplo())
                    },
                )

            advanceUntilIdle()
            assertTrue(modelo.estado.value.estadoBiblioteca is EstadoTela.Erro)

            modelo.recarregarBiblioteca()
            advanceUntilIdle()
            val sucesso = modelo.estado.value.estadoBiblioteca as EstadoTela.Sucesso
            assertEquals(1, sucesso.dados.size)
            assertEquals(2, tentativas)
        }

    @Test fun abrirExercicioBloqueiaToquesConcorrentesEMontaPrompt() =
        runTest(dispatcher) {
            val portao = CompletableDeferred<List<RegistroExercicioRapido>>()
            var chamadasListar = 0
            val registro =
                object : RegistroTreino {
                    override suspend fun listar(): List<RegistroExercicioRapido> {
                        chamadasListar++
                        return portao.await()
                    }

                    override suspend fun registrar(item: RegistroExercicioRapido) = Unit
                }
            val modelo =
                ExerciciosRapidosViewModel(
                    registro = registro,
                    carregar = { listOf(casoReferenciaExemplo()) },
                )
            advanceUntilIdle()

            modelo.abrirExercicio(TipoExercicioRapido.INCONSISTENCIA_FINANCEIRA)
            modelo.abrirExercicio(TipoExercicioRapido.PROXIMA_PERGUNTA)
            advanceUntilIdle()

            assertTrue(modelo.estado.value.abrindoExercicio)
            assertEquals(1, chamadasListar)

            portao.complete(emptyList())
            advanceUntilIdle()

            assertFalse(modelo.estado.value.abrindoExercicio)
            assertEquals(TipoExercicioRapido.INCONSISTENCIA_FINANCEIRA, modelo.estado.value.tipoAberto)
            assertNotNull(modelo.estado.value.exercicio)
        }

    @Test fun temRascunhoPendenteSoFicaAtivoComRespostaNaoVaziaAntesDoEnvio() =
        runTest(dispatcher) {
            val registro = RegistroMemoria()
            val modelo =
                ExerciciosRapidosViewModel(
                    registro = registro,
                    carregar = { listOf(casoReferenciaExemplo()) },
                    relogio = { 1_000L },
                    novoId = { "reg-1" },
                )
            advanceUntilIdle()
            assertFalse(modelo.estado.value.temRascunhoPendente)

            modelo.abrirExercicio(TipoExercicioRapido.INCONSISTENCIA_FINANCEIRA)
            advanceUntilIdle()
            assertFalse(modelo.estado.value.temRascunhoPendente)

            modelo.editarResposta("   ")
            assertFalse(modelo.estado.value.temRascunhoPendente)

            modelo.editarResposta("EBITDA não fecha.")
            assertTrue(modelo.estado.value.temRascunhoPendente)

            modelo.enviarResposta()
            advanceUntilIdle()
            assertTrue(modelo.estado.value.enviado)
            assertFalse(modelo.estado.value.temRascunhoPendente)
            assertEquals(1, registro.itens.size)
        }

    @Test fun falhaAoSalvarMantemDevolutivaERecuperaAoTentarNovamente() =
        runTest(dispatcher) {
            var tentativas = 0
            val registro =
                object : RegistroTreino {
                    override suspend fun listar(): List<RegistroExercicioRapido> = emptyList()

                    override suspend fun registrar(item: RegistroExercicioRapido) {
                        tentativas++
                        if (tentativas == 1) throw IllegalStateException("erro ao salvar")
                    }
                }
            val modelo =
                ExerciciosRapidosViewModel(
                    registro = registro,
                    carregar = { listOf(casoReferenciaExemplo()) },
                    relogio = { 2_000L },
                    novoId = { "reg-2" },
                )
            advanceUntilIdle()

            modelo.abrirExercicio(TipoExercicioRapido.INCONSISTENCIA_FINANCEIRA)
            advanceUntilIdle()
            modelo.editarResposta("EBITDA informado diverge.")
            modelo.enviarResposta()
            advanceUntilIdle()

            assertTrue(modelo.estado.value.enviado)
            assertTrue(modelo.estado.value.erroRegistro)
            assertNotNull(modelo.estado.value.itemPendenteRegistro)

            modelo.tentarSalvarNovamente()
            advanceUntilIdle()

            assertFalse(modelo.estado.value.erroRegistro)
            assertNull(modelo.estado.value.itemPendenteRegistro)
            assertTrue(modelo.estado.value.enviado)
            assertEquals(2, tentativas)
        }

    @Test fun dispensarErroRegistroLimpaPendenciaMantendoDevolutiva() =
        runTest(dispatcher) {
            val registro =
                object : RegistroTreino {
                    override suspend fun listar(): List<RegistroExercicioRapido> = emptyList()

                    override suspend fun registrar(item: RegistroExercicioRapido) = throw IllegalStateException("erro")
                }
            val modelo =
                ExerciciosRapidosViewModel(
                    registro = registro,
                    carregar = { listOf(casoReferenciaExemplo()) },
                    relogio = { 3_000L },
                    novoId = { "reg-3" },
                )
            advanceUntilIdle()

            modelo.abrirExercicio(TipoExercicioRapido.INCONSISTENCIA_FINANCEIRA)
            advanceUntilIdle()
            modelo.editarResposta("EBITDA diverge.")
            modelo.enviarResposta()
            advanceUntilIdle()

            assertTrue(modelo.estado.value.erroRegistro)
            modelo.dispensarErroRegistro()

            assertFalse(modelo.estado.value.erroRegistro)
            assertNull(modelo.estado.value.itemPendenteRegistro)
            assertTrue(modelo.estado.value.enviado)
            assertNotNull(modelo.estado.value.exercicio)
        }

    @Test fun fecharExercicioLimpaEstadoDeExercicioMantendoBiblioteca() =
        runTest(dispatcher) {
            val modelo =
                ExerciciosRapidosViewModel
                    .Factory(
                        registro = RegistroMemoria(),
                        carregar = { listOf(casoReferenciaExemplo()) },
                    ).create(ExerciciosRapidosViewModel::class.java)
            advanceUntilIdle()

            modelo.abrirExercicio(TipoExercicioRapido.INCONSISTENCIA_FINANCEIRA)
            advanceUntilIdle()
            modelo.editarResposta("Rascunho em andamento")
            modelo.fecharExercicio()

            assertNull(modelo.estado.value.tipoAberto)
            assertNull(modelo.estado.value.exercicio)
            assertEquals("", modelo.estado.value.resposta)
            assertFalse(modelo.estado.value.enviado)
            assertFalse(modelo.estado.value.erroRegistro)
            assertNull(modelo.estado.value.itemPendenteRegistro)
            assertTrue(modelo.estado.value.estadoBiblioteca is EstadoTela.Sucesso)
        }

    private class RegistroMemoria : RegistroTreino {
        val itens = mutableListOf<RegistroExercicioRapido>()

        override suspend fun listar(): List<RegistroExercicioRapido> = itens.toList()

        override suspend fun registrar(item: RegistroExercicioRapido) {
            itens += item
        }
    }

    private fun casoReferenciaExemplo(): CasoReferencia {
        val caso =
            Caso(
                id = "ref-01",
                empresa =
                    Empresa(
                        "Padaria Aurora",
                        "Padaria Aurora Ltda.",
                        "alimentação",
                        "Belo Horizonte/MG",
                        2015,
                        14,
                        "Empresa fictícia.",
                    ),
                nivel = Nivel.INICIANTE,
                incomum = false,
                pedido = Pedido("Capital de giro", 120_000, 24, "Reposição de estoque", 0),
                dre = Dre("2025", 1_000_000, 100_000, 900_000, 400_000, 300_000, 200_000, 20_000, -30_000, 150_000),
                balanco = Balanco("31/12/2025", 300_000, 500_000, 800_000, 200_000, 250_000, 350_000, 800_000, 25, 30, 40),
                fluxo = FluxoCaixa("2025", 180_000, 24_000, 96_000),
                dividas = emptyList(),
                garantias = emptyList(),
                documentosFaltantes = listOf("Extrato bancário"),
                fatosOcultos = emptyList(),
                criadoEm = 1L,
            )
        val referencia =
            ReferenciaCaso(
                id = "ref-01",
                situacao = SituacaoReferencia.LIMITROFE,
                tema = TemaReferencia.CAPITAL_DE_GIRO,
                objetivo = "Avaliar liquidez.",
                perguntasEssenciais =
                    listOf(
                        PerguntaEssencial(
                            pergunta = "Qual o prazo médio de recebimento?",
                            porQueImporta = "Define a necessidade de capital de giro.",
                        ),
                    ),
                riscosAplicaveis = listOf("Descasamento de caixa."),
                rubrica = listOf(CriterioRubrica("Caixa", "Analisa liquidez", 1)),
                decisoesAlternativas =
                    listOf(
                        DecisaoAlternativa(
                            PosturaDecisao.APROVAR_COM_CONDICOES,
                            "Aprovar com garantia",
                            listOf("Receita recorrente."),
                        ),
                        DecisaoAlternativa(
                            PosturaDecisao.RECUSAR,
                            "Recusar até regularizar",
                            listOf("Caixa apertado."),
                        ),
                    ),
            )
        return CasoReferencia(caso, referencia)
    }
}
