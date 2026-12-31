package contraprova.treino

import androidx.activity.OnBackPressedDispatcher
import androidx.activity.compose.LocalOnBackPressedDispatcherOwner
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.junit4.StateRestorationTester
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import contraprova.caso.ArquivoCasos
import contraprova.caso.Balanco
import contraprova.caso.Caso
import contraprova.caso.CasoReferencia
import contraprova.caso.CriterioRubrica
import contraprova.caso.DecisaoAlternativa
import contraprova.caso.Dre
import contraprova.caso.Empresa
import contraprova.caso.FluxoCaixa
import contraprova.caso.GeradorCaso
import contraprova.caso.Nivel
import contraprova.caso.Pedido
import contraprova.caso.PerguntaEssencial
import contraprova.caso.PosturaDecisao
import contraprova.caso.ReferenciaCaso
import contraprova.caso.SituacaoReferencia
import contraprova.caso.TemaReferencia
import contraprova.dados.ModoTema
import contraprova.ia.ErroIa
import contraprova.ia.TipoErroIa
import contraprova.ui.ContraprovaTema
import kotlinx.coroutines.CompletableDeferred
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import java.util.concurrent.atomic.AtomicInteger

class TelaTreinoComposeTest {
    @get:Rule val compose = createComposeRule()

    @Test
    fun telaTreinoCancelaGeracaoAoTocarCancelarEReabilitaControles() {
        val portao = CompletableDeferred<Caso>()
        var cancelado = false
        val gerador =
            object : GeradorCaso {
                override suspend fun gerar(nivel: Nivel): Caso =
                    try {
                        portao.await()
                    } finally {
                        if (!portao.isCompleted) cancelado = true
                    }
            }

        compose.setContent {
            ContraprovaTema(ModoTema.CLARO) {
                TelaTreino(
                    recomendacao = recomendacaoExemplo(),
                    gerador = gerador,
                    arquivo = ArquivoCasosVazio,
                    onCasoGerado = {},
                    onLivre = {},
                    onExercicios = {},
                    onVoltar = {},
                    onAbrirAjustes = {},
                )
            }
        }

        compose.onNodeWithText("Gerar caso para este treino").performClick()
        compose.waitUntil(5_000) {
            compose.onAllNodesWithText("Cancelar").fetchSemanticsNodes().isNotEmpty()
        }
        compose.onNodeWithText("Escrevendo a empresa e os números").assertIsDisplayed()
        compose.onNodeWithText("Gerar caso para este treino").assertDoesNotExist()
        compose.onNodeWithText("Cancelar").performClick()

        compose.waitUntil(5_000) {
            compose.onAllNodesWithText("Cancelar").fetchSemanticsNodes().isEmpty()
        }
        assertTrue(cancelado)
        compose.onNodeWithText("Gerar caso para este treino").assertIsEnabled()
        compose.onNodeWithText("Treino livre").performScrollTo().assertIsEnabled()
    }

    @Test
    fun telaTreinoExibeBotaoAjustesNoErroDeCotaENavegaParaAjustes() {
        var abriuAjustes = 0
        val gerador =
            object : GeradorCaso {
                override suspend fun gerar(nivel: Nivel): Caso = throw ErroIa("Cota esgotada", TipoErroIa.COTA)
            }

        compose.setContent {
            ContraprovaTema(ModoTema.CLARO) {
                TelaTreino(
                    recomendacao = recomendacaoExemplo(),
                    gerador = gerador,
                    arquivo = ArquivoCasosVazio,
                    onCasoGerado = {},
                    onLivre = {},
                    onExercicios = {},
                    onVoltar = {},
                    onAbrirAjustes = { abriuAjustes++ },
                )
            }
        }

        compose.onNodeWithText("Gerar caso para este treino").performClick()
        compose.waitUntil(5_000) {
            compose.onAllNodesWithText("Ajustes").fetchSemanticsNodes().isNotEmpty()
        }
        compose.onNodeWithText("Sua cota de IA acabou por agora").performScrollTo().assertIsDisplayed()
        compose.onNodeWithText("Tentar de novo").performScrollTo().assertIsDisplayed()
        compose.onNodeWithText("Ajustes").performScrollTo().performClick()

        assertEquals(1, abriuAjustes)
    }

    @Test
    fun exerciciosRapidosExibePainelErroLocalERecarregaAoTentarDeNovo() {
        val chamadas = AtomicInteger(0)
        compose.setContent {
            ContraprovaTema(ModoTema.CLARO) {
                TelaExerciciosRapidos(
                    registro = RegistroVazio,
                    onVoltar = {},
                    carregar = {
                        if (chamadas.incrementAndGet() == 1) {
                            throw IllegalStateException("falha simulada")
                        }
                        listOf(casoReferenciaExemplo())
                    },
                )
            }
        }

        compose.waitUntil(5_000) {
            compose.onAllNodesWithText("Tentar de novo").fetchSemanticsNodes().isNotEmpty()
        }
        compose
            .onNodeWithText("Não foi possível abrir os casos de referência.")
            .assertIsDisplayed()
        compose.onNodeWithText("Tentar de novo").performClick()

        compose.waitUntil(5_000) {
            compose
                .onAllNodesWithText(TipoExercicioRapido.INCONSISTENCIA_FINANCEIRA.rotulo)
                .fetchSemanticsNodes()
                .isNotEmpty()
        }
        assertEquals(2, chamadas.get())
    }

    @Test
    fun exerciciosRapidosBloqueiaToquesConcorrentesAoAbrirTipo() {
        val portao = CompletableDeferred<List<RegistroExercicioRapido>>()
        val chamadasListar = AtomicInteger(0)
        val registro =
            object : RegistroTreino {
                override suspend fun listar(): List<RegistroExercicioRapido> {
                    chamadasListar.incrementAndGet()
                    return portao.await()
                }

                override suspend fun registrar(item: RegistroExercicioRapido) = Unit
            }

        compose.setContent {
            ContraprovaTema(ModoTema.CLARO) {
                TelaExerciciosRapidos(
                    registro = registro,
                    onVoltar = {},
                    carregar = { listOf(casoReferenciaExemplo()) },
                )
            }
        }

        compose.waitUntil(5_000) {
            compose
                .onAllNodesWithText(TipoExercicioRapido.INCONSISTENCIA_FINANCEIRA.rotulo)
                .fetchSemanticsNodes()
                .isNotEmpty()
        }

        compose.onNodeWithText(TipoExercicioRapido.INCONSISTENCIA_FINANCEIRA.rotulo).performClick()
        compose.onNodeWithText(TipoExercicioRapido.PROXIMA_PERGUNTA.rotulo).assertIsNotEnabled()
        assertEquals(1, chamadasListar.get())

        portao.complete(emptyList())
        compose.waitUntil(5_000) {
            compose.onAllNodesWithText("Ver uma leitura possível").fetchSemanticsNodes().isNotEmpty()
        }
        assertEquals(1, chamadasListar.get())
    }

    @Test
    fun exerciciosRapidosMostraDevolutivaMesmoQuandoRegistroFalhaERecuperaComTentarOuDispensar() {
        val chamadasRegistrar = AtomicInteger(0)
        val registro =
            object : RegistroTreino {
                override suspend fun listar(): List<RegistroExercicioRapido> = emptyList()

                override suspend fun registrar(item: RegistroExercicioRapido) {
                    if (chamadasRegistrar.incrementAndGet() == 1) {
                        throw IllegalStateException("erro ao salvar")
                    }
                }
            }

        compose.setContent {
            ContraprovaTema(ModoTema.CLARO) {
                TelaExerciciosRapidos(
                    registro = registro,
                    onVoltar = {},
                    carregar = { listOf(casoReferenciaExemplo()) },
                )
            }
        }

        compose.waitUntil(5_000) {
            compose
                .onAllNodesWithText(TipoExercicioRapido.INCONSISTENCIA_FINANCEIRA.rotulo)
                .fetchSemanticsNodes()
                .isNotEmpty()
        }
        compose.onNodeWithText(TipoExercicioRapido.INCONSISTENCIA_FINANCEIRA.rotulo).performClick()
        compose.waitUntil(5_000) {
            compose.onAllNodesWithText("Ver uma leitura possível").fetchSemanticsNodes().isNotEmpty()
        }

        compose.onNode(hasSetTextAction()).performTextInput("EBITDA informado não fecha.")
        compose.onNodeWithText("Ver uma leitura possível").performClick()

        compose.waitUntil(5_000) {
            compose.onAllNodesWithText("Tentar de novo").fetchSemanticsNodes().isNotEmpty()
        }
        compose.onNodeWithText("Uma leitura possível").performScrollTo().assertIsDisplayed()
        compose.onNodeWithText("Dispensar").performScrollTo().assertIsDisplayed()
        compose.onNodeWithText("Tentar de novo").performScrollTo().performClick()

        compose.waitUntil(5_000) {
            compose.onAllNodesWithText("Tentar de novo").fetchSemanticsNodes().isEmpty()
        }
        assertEquals(2, chamadasRegistrar.get())
        compose.onNodeWithText("Uma leitura possível").performScrollTo().assertIsDisplayed()
    }

    @Test
    fun exerciciosRapidosPermiteDispensarErroDeRegistroMantendoDevolutiva() {
        val registro =
            object : RegistroTreino {
                override suspend fun listar(): List<RegistroExercicioRapido> = emptyList()

                override suspend fun registrar(item: RegistroExercicioRapido) = throw IllegalStateException("erro ao salvar")
            }

        compose.setContent {
            ContraprovaTema(ModoTema.CLARO) {
                TelaExerciciosRapidos(
                    registro = registro,
                    onVoltar = {},
                    carregar = { listOf(casoReferenciaExemplo()) },
                )
            }
        }

        compose.waitUntil(5_000) {
            compose
                .onAllNodesWithText(TipoExercicioRapido.INCONSISTENCIA_FINANCEIRA.rotulo)
                .fetchSemanticsNodes()
                .isNotEmpty()
        }
        compose.onNodeWithText(TipoExercicioRapido.INCONSISTENCIA_FINANCEIRA.rotulo).performClick()
        compose.waitUntil(5_000) {
            compose.onAllNodesWithText("Ver uma leitura possível").fetchSemanticsNodes().isNotEmpty()
        }

        compose.onNode(hasSetTextAction()).performTextInput("EBITDA informado não fecha.")
        compose.onNodeWithText("Ver uma leitura possível").performClick()

        compose.waitUntil(5_000) {
            compose.onAllNodesWithText("Dispensar").fetchSemanticsNodes().isNotEmpty()
        }
        compose.onNodeWithText("Dispensar").performScrollTo().performClick()

        compose.waitUntil(5_000) {
            compose.onAllNodesWithText("Dispensar").fetchSemanticsNodes().isEmpty()
        }
        compose.onNodeWithText("Uma leitura possível").performScrollTo().assertIsDisplayed()
    }

    @Test
    fun telaTreinoExibeChipsDeNivelEmFlowRowESelecionaOpcao() {
        compose.setContent {
            ContraprovaTema(ModoTema.CLARO) {
                TelaTreino(
                    recomendacao = recomendacaoExemplo(),
                    gerador =
                        object : GeradorCaso {
                            override suspend fun gerar(nivel: Nivel): Caso = casoReferenciaExemplo().caso
                        },
                    arquivo = ArquivoCasosVazio,
                    onCasoGerado = {},
                    onLivre = {},
                    onExercicios = {},
                    onVoltar = {},
                )
            }
        }

        val inicianteBounds = compose.onNodeWithText("Iniciante").getUnclippedBoundsInRoot()
        val intermediarioBounds = compose.onNodeWithText("Intermediário").getUnclippedBoundsInRoot()
        assertEquals(inicianteBounds.top.value, intermediarioBounds.top.value, 1f)
        assertTrue(intermediarioBounds.left > inicianteBounds.right)

        compose.onNodeWithText("Avançado").performClick()
        compose.onNodeWithText("Avançado").assertIsSelected()
    }

    @Test
    fun telaTreinoPreservaNivelEGeracaoEmAndamentoEEntregaCasoUmaVezAposRecriacao() {
        val restauracao = StateRestorationTester(compose)
        val portao = CompletableDeferred<Caso>()
        val casosRecebidos = mutableListOf<Caso>()
        val gerador =
            object : GeradorCaso {
                override suspend fun gerar(nivel: Nivel): Caso = portao.await()
            }
        val modelo = TreinoViewModel(gerador, ArquivoCasosVazio)

        restauracao.setContent {
            ContraprovaTema(ModoTema.CLARO) {
                TelaTreino(
                    recomendacao = recomendacaoExemplo(),
                    gerador = gerador,
                    arquivo = ArquivoCasosVazio,
                    onCasoGerado = { casosRecebidos += it },
                    onLivre = {},
                    onExercicios = {},
                    onVoltar = {},
                    modelo = modelo,
                )
            }
        }

        compose.onNodeWithText("Avançado").performClick()
        compose.onNodeWithText("Gerar caso para este treino").performClick()
        compose.waitUntil(5_000) {
            compose.onAllNodesWithText("Cancelar").fetchSemanticsNodes().isNotEmpty()
        }

        restauracao.emulateSavedInstanceStateRestore()
        compose.waitForIdle()

        compose.onNodeWithText("Cancelar").assertIsDisplayed()

        val gerado = casoReferenciaExemplo().caso
        portao.complete(gerado)
        compose.waitUntil(5_000) { casosRecebidos.size == 1 }
        assertEquals(listOf(gerado), casosRecebidos)
        assertEquals(Nivel.AVANCADO, modelo.estado.value.nivel)

        restauracao.emulateSavedInstanceStateRestore()
        compose.waitForIdle()
        assertEquals(1, casosRecebidos.size)
    }

    @Test
    fun exerciciosRapidosPreservaExercicioRespostaDevolutivaEErroDeRegistroAposRecriacao() {
        val restauracao = StateRestorationTester(compose)
        val registro =
            object : RegistroTreino {
                override suspend fun listar(): List<RegistroExercicioRapido> = emptyList()

                override suspend fun registrar(item: RegistroExercicioRapido) = throw IllegalStateException("erro")
            }
        val modelo =
            ExerciciosRapidosViewModel(
                registro = registro,
                carregar = { listOf(casoReferenciaExemplo()) },
            )

        restauracao.setContent {
            ContraprovaTema(ModoTema.CLARO) {
                TelaExerciciosRapidos(
                    registro = registro,
                    onVoltar = {},
                    modelo = modelo,
                )
            }
        }

        compose.waitUntil(5_000) {
            compose
                .onAllNodesWithText(TipoExercicioRapido.INCONSISTENCIA_FINANCEIRA.rotulo)
                .fetchSemanticsNodes()
                .isNotEmpty()
        }
        compose.onNodeWithText(TipoExercicioRapido.INCONSISTENCIA_FINANCEIRA.rotulo).performClick()
        compose.waitUntil(5_000) {
            compose.onAllNodesWithText("Ver uma leitura possível").fetchSemanticsNodes().isNotEmpty()
        }

        val rascunho = "EBITDA informado não fecha com receita menos custos."
        compose.onNode(hasSetTextAction()).performTextInput(rascunho)

        restauracao.emulateSavedInstanceStateRestore()
        compose.waitForIdle()
        compose.onNodeWithText(rascunho).assertIsDisplayed()

        compose.onNodeWithText("Ver uma leitura possível").performClick()
        compose.waitUntil(5_000) {
            compose.onAllNodesWithText("Tentar de novo").fetchSemanticsNodes().isNotEmpty()
        }

        restauracao.emulateSavedInstanceStateRestore()
        compose.waitForIdle()
        compose.onNodeWithText("Uma leitura possível").performScrollTo().assertIsDisplayed()
        compose.onNodeWithText("Tentar de novo").performScrollTo().assertIsDisplayed()
    }

    @Test
    fun exerciciosRapidosExibeDialogoRascunhoAoVoltarComTextoNaoSalvo() {
        var despachanteVoltar: OnBackPressedDispatcher? = null
        compose.setContent {
            despachanteVoltar = LocalOnBackPressedDispatcherOwner.current?.onBackPressedDispatcher
            ContraprovaTema(ModoTema.CLARO) {
                TelaExerciciosRapidos(
                    registro = RegistroVazio,
                    onVoltar = {},
                    carregar = { listOf(casoReferenciaExemplo()) },
                )
            }
        }

        compose.waitUntil(5_000) {
            compose
                .onAllNodesWithText(TipoExercicioRapido.INCONSISTENCIA_FINANCEIRA.rotulo)
                .fetchSemanticsNodes()
                .isNotEmpty()
        }
        compose.onNodeWithText(TipoExercicioRapido.INCONSISTENCIA_FINANCEIRA.rotulo).performClick()
        compose.waitUntil(5_000) {
            compose.onAllNodesWithText("Ver uma leitura possível").fetchSemanticsNodes().isNotEmpty()
        }

        val rascunho = "O EBITDA apresentado está acima da conta."
        compose.onNode(hasSetTextAction()).performTextInput(rascunho)

        compose.onNodeWithContentDescription("Voltar").performClick()
        compose.onNodeWithText("Sair sem enviar a resposta?").assertIsDisplayed()
        compose.onNodeWithText("Continuar editando").performClick()
        compose.waitUntil(5_000) {
            compose.onAllNodesWithText("Sair sem enviar a resposta?").fetchSemanticsNodes().isEmpty()
        }
        compose.onNodeWithText(rascunho).assertIsDisplayed()

        compose.runOnIdle { despachanteVoltar?.onBackPressed() }
        compose.onNodeWithText("Sair sem enviar a resposta?").assertIsDisplayed()
        compose.onNodeWithText("Descartar e sair").performClick()
        compose.waitUntil(5_000) {
            compose
                .onAllNodesWithText(TipoExercicioRapido.PROXIMA_PERGUNTA.rotulo)
                .fetchSemanticsNodes()
                .isNotEmpty()
        }
    }

    @Test
    fun exerciciosRapidosFechaSemDialogoQuandoRespostaVaziaOuJaEnviada() {
        compose.setContent {
            ContraprovaTema(ModoTema.CLARO) {
                TelaExerciciosRapidos(
                    registro = RegistroVazio,
                    onVoltar = {},
                    carregar = { listOf(casoReferenciaExemplo()) },
                )
            }
        }

        compose.waitUntil(5_000) {
            compose
                .onAllNodesWithText(TipoExercicioRapido.INCONSISTENCIA_FINANCEIRA.rotulo)
                .fetchSemanticsNodes()
                .isNotEmpty()
        }
        compose.onNodeWithText(TipoExercicioRapido.INCONSISTENCIA_FINANCEIRA.rotulo).performClick()
        compose.waitUntil(5_000) {
            compose.onAllNodesWithText("Ver uma leitura possível").fetchSemanticsNodes().isNotEmpty()
        }

        compose.onNodeWithContentDescription("Voltar").performClick()
        compose.waitUntil(5_000) {
            compose
                .onAllNodesWithText(TipoExercicioRapido.PROXIMA_PERGUNTA.rotulo)
                .fetchSemanticsNodes()
                .isNotEmpty()
        }
        assertTrue(compose.onAllNodesWithText("Sair sem enviar a resposta?").fetchSemanticsNodes().isEmpty())

        compose.onNodeWithText(TipoExercicioRapido.INCONSISTENCIA_FINANCEIRA.rotulo).performClick()
        compose.waitUntil(5_000) {
            compose.onAllNodesWithText("Ver uma leitura possível").fetchSemanticsNodes().isNotEmpty()
        }
        compose.onNode(hasSetTextAction()).performTextInput("Resposta enviada.")
        compose.onNodeWithText("Ver uma leitura possível").performClick()
        compose.waitUntil(5_000) {
            compose.onAllNodesWithText("Uma leitura possível").fetchSemanticsNodes().isNotEmpty()
        }

        compose.onNodeWithContentDescription("Voltar").performClick()
        compose.waitUntil(5_000) {
            compose
                .onAllNodesWithText(TipoExercicioRapido.PROXIMA_PERGUNTA.rotulo)
                .fetchSemanticsNodes()
                .isNotEmpty()
        }
        assertTrue(compose.onAllNodesWithText("Sair sem enviar a resposta?").fetchSemanticsNodes().isEmpty())
    }

    @Test
    fun casoQueNaoFechouNoTreinoOfereceUmCasoPronto() {
        var abriu = 0
        compose.setContent {
            ContraprovaTema(ModoTema.CLARO) {
                TelaTreino(
                    recomendacao = recomendacaoExemplo(),
                    gerador =
                        object : GeradorCaso {
                            override suspend fun gerar(nivel: Nivel): Caso = throw ErroIa("Falha simulada", TipoErroIa.CASO_INVALIDO)
                        },
                    arquivo = ArquivoCasosVazio,
                    onCasoGerado = {},
                    onLivre = {},
                    onExercicios = {},
                    onVoltar = {},
                    onCasosProntos = { abriu++ },
                )
            }
        }

        compose.onNodeWithText("Gerar caso para este treino").performScrollTo().performClick()
        compose.waitUntil(5_000) {
            compose.onAllNodesWithText("Escolher um caso pronto").fetchSemanticsNodes().isNotEmpty()
        }
        compose.onNodeWithText("Escolher um caso pronto").performScrollTo().performClick()
        assertEquals(1, abriu)
    }

    private fun recomendacaoExemplo() =
        RecomendacaoDia(
            competencia = Competencia.entries.first(),
            justificativa = "Recomendado a partir do seu histórico recente.",
            focoGeracao = "liquidez",
            tipoRapido = TipoExercicioRapido.INCONSISTENCIA_FINANCEIRA,
        )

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

    private object ArquivoCasosVazio : ArquivoCasos {
        override suspend fun salvar(caso: Caso) = Unit

        override suspend fun buscar(id: String): Caso? = null

        override suspend fun listar(): List<Caso> = emptyList()

        override suspend fun marcarFraco(
            id: String,
            motivo: String,
            agora: Long,
        ) = Unit
    }

    private object RegistroVazio : RegistroTreino {
        override suspend fun listar(): List<RegistroExercicioRapido> = emptyList()

        override suspend fun registrar(item: RegistroExercicioRapido) = Unit
    }
}
