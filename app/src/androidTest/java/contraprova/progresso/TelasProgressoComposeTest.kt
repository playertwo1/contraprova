package contraprova.progresso

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isHeading
import androidx.compose.ui.test.junit4.StateRestorationTester
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.unit.Density
import contraprova.analise.SessaoAnalise
import contraprova.caso.Balanco
import contraprova.caso.Caso
import contraprova.caso.Dre
import contraprova.caso.Empresa
import contraprova.caso.FluxoCaixa
import contraprova.caso.Nivel
import contraprova.caso.Pedido
import contraprova.conversa.SessaoConversa
import contraprova.dados.ModoTema
import contraprova.ui.ContraprovaTema
import kotlinx.coroutines.CompletableDeferred
import org.junit.Rule
import org.junit.Test
import java.time.DayOfWeek
import java.time.ZoneId

class TelasProgressoComposeTest {
    @get:Rule val compose = createComposeRule()

    @Test
    fun telaDiarioPreservaRascunhoNaRotacaoExibeDataERotuloRegistrando() {
        val liberacaoRegistro = CompletableDeferred<Unit>()
        val criadaEm = 1_767_225_600_000L
        val dataEsperada = dataCurta(criadaEm, ZoneId.systemDefault())
        val entradaInicial =
            EntradaDiario(
                id = "d-1",
                texto = "Conferir concentração de clientes antes da reunião.",
                criadaEm = criadaEm,
            )
        val servico =
            ServicoProgressoFicticio(
                entradasIniciais = listOf(entradaInicial),
                travaRegistroDiario = liberacaoRegistro,
            )
        val restauracao = StateRestorationTester(compose)

        restauracao.setContent {
            ContraprovaTema(ModoTema.CLARO) {
                TelaDiario(progresso = servico, voltar = {})
            }
        }

        compose.waitUntil(5_000) {
            compose.onAllNodesWithText(entradaInicial.texto).fetchSemanticsNodes().isNotEmpty()
        }
        compose.onNodeWithText(dataEsperada).assertIsDisplayed()
        compose.onNodeWithText("Levei para o trabalho").performTextInput("Validar garantia real no comitê")

        restauracao.emulateSavedInstanceStateRestore()

        compose.waitUntil(5_000) {
            compose.onAllNodesWithText("Validar garantia real no comitê").fetchSemanticsNodes().isNotEmpty()
        }
        compose.onNodeWithText("Validar garantia real no comitê").assertIsDisplayed()

        compose.onNodeWithText("Registrar").performClick()
        compose.waitUntil(5_000) {
            compose.onAllNodesWithText("Registrando…").fetchSemanticsNodes().isNotEmpty()
        }
        compose.onNodeWithText("Registrando…").assertIsDisplayed()

        liberacaoRegistro.complete(Unit)
        compose.waitUntil(5_000) {
            compose.onAllNodesWithText("Registrar").fetchSemanticsNodes().isNotEmpty()
        }
    }

    @Test
    fun telaProgressoPreservaDialogoECiclosAnterioresExpandidosNaRotacao() {
        val servico = ServicoProgressoFicticio()
        val restauracao = StateRestorationTester(compose)

        restauracao.setContent {
            ContraprovaTema(ModoTema.CLARO) {
                TelaProgresso(progresso = servico, voltar = {}, abrirDiario = {})
            }
        }

        compose.waitUntil(5_000) {
            compose.onAllNodesWithText("Iniciar quatro semanas").fetchSemanticsNodes().isNotEmpty()
        }
        compose.onNodeWithText("Ver ciclos anteriores").performScrollTo().performClick()
        compose.waitUntil(5_000) {
            compose.onAllNodesWithText("Automático de versão anterior", substring = true).fetchSemanticsNodes().isNotEmpty()
        }
        compose.onNodeWithText("Iniciar quatro semanas").performScrollTo().performClick()
        compose.onNodeWithText("Iniciar quatro semanas?").assertIsDisplayed()

        restauracao.emulateSavedInstanceStateRestore()

        compose.waitUntil(5_000) {
            compose.onAllNodesWithText("Iniciar quatro semanas?").fetchSemanticsNodes().isNotEmpty()
        }
        compose.onNodeWithText("Iniciar quatro semanas?").assertIsDisplayed()
        compose.onNodeWithText("Cancelar").performClick()
        compose.waitUntil(5_000) {
            compose.onAllNodesWithText("Ocultar ciclos anteriores").fetchSemanticsNodes().isNotEmpty()
        }
        compose.onNodeWithText("Ocultar ciclos anteriores").performScrollTo().assertIsDisplayed()
    }

    @Test
    fun telaMapaPontosCegosExibeCarregamentoCabecalhosListaVaziaEPreservaExpansao() {
        val liberacaoMapa = CompletableDeferred<Unit>()
        val caso = casoFicticio()
        val sessao = SessaoAnalise("sessao-mapa", caso.id, criadaEm = 1L, atualizadaEm = 1L)
        val mapa =
            MapaPontosCegos(
                casoId = caso.id,
                sessaoId = sessao.id,
                esquecidos = listOf("p1"),
                cobertos = emptyList(),
                riscosDoCaso = listOf("Concentração em um único cliente"),
                geradoEm = 1L,
            )
        val servico = ServicoProgressoFicticio(mapa = mapa, travaMapa = liberacaoMapa)
        val restauracao = StateRestorationTester(compose)

        restauracao.setContent {
            ContraprovaTema(ModoTema.CLARO) {
                TelaMapaPontosCegos(
                    sessaoId = sessao.id,
                    caso = caso,
                    sessao = sessao,
                    progresso = servico,
                    voltar = {},
                    textoDoPonto = { "Pergunta sobre concentração" },
                    tipoDoPonto = { TipoPonto.PERGUNTA },
                )
            }
        }

        compose.onNodeWithText("Carregando pontos cegos…").assertIsDisplayed()
        liberacaoMapa.complete(Unit)

        compose.waitUntil(5_000) {
            compose.onAllNodesWithText("Perguntas que você não fez").fetchSemanticsNodes().isNotEmpty()
        }
        compose.onNode(hasText("Perguntas que você não fez") and isHeading()).assertIsDisplayed()
        compose.onNode(hasText("Riscos que você não citou") and isHeading()).assertIsDisplayed()
        compose.onNode(hasText("Riscos deste caso") and isHeading()).assertIsDisplayed()

        compose.onNodeWithText("Ver pontos cobertos").performScrollTo().performClick()
        compose.onNodeWithText("Nenhum ponto coberto registrado.").performScrollTo().assertIsDisplayed()

        restauracao.emulateSavedInstanceStateRestore()

        compose.waitUntil(5_000) {
            compose.onAllNodesWithText("Nenhum ponto coberto registrado.").fetchSemanticsNodes().isNotEmpty()
        }
        compose.onNodeWithText("Ocultar pontos cobertos").performScrollTo().assertIsDisplayed()
        compose.onNodeWithText("Nenhum ponto coberto registrado.").performScrollTo().assertIsDisplayed()
    }

    @Test
    fun telaProgressoExibeCartaoSequenciaFaixaSemanalEStatusDeProtecao() {
        val sequencia =
            ResumoSequencia(
                diasConsecutivos = 5,
                melhorSequenciaDias = 12,
                semanasConsecutivasNaMeta = 3,
                praticouHoje = true,
                protecaoUsadaNaSemana = true,
                diaProtecaoNaSemana = DayOfWeek.WEDNESDAY,
                diasDaSemana =
                    listOf(
                        DiaSemanaSequencia(DayOfWeek.MONDAY, EstadoDiaSequencia.PRATICADO),
                        DiaSemanaSequencia(DayOfWeek.TUESDAY, EstadoDiaSequencia.PRATICADO),
                        DiaSemanaSequencia(DayOfWeek.WEDNESDAY, EstadoDiaSequencia.PROTEGIDO),
                        DiaSemanaSequencia(DayOfWeek.THURSDAY, EstadoDiaSequencia.PRATICADO),
                        DiaSemanaSequencia(DayOfWeek.FRIDAY, EstadoDiaSequencia.PRATICADO, ehHoje = true),
                        DiaSemanaSequencia(DayOfWeek.SATURDAY, EstadoDiaSequencia.VAZIO),
                        DiaSemanaSequencia(DayOfWeek.SUNDAY, EstadoDiaSequencia.VAZIO),
                    ),
            )
        val servico =
            ServicoProgressoFicticio(
                metricasFixas = MetricasD9(sessoesNaSemana = 2, metaSemanal = 3, sequencia = sequencia),
            )

        compose.setContent {
            ContraprovaTema(ModoTema.CLARO) {
                TelaProgresso(progresso = servico, voltar = {}, abrirDiario = {})
            }
        }

        compose.waitUntil(5_000) {
            compose.onAllNodesWithText("Sequência de prática").fetchSemanticsNodes().isNotEmpty()
        }
        compose.onNodeWithText("Sequência de prática").assertIsDisplayed()
        compose.onNodeWithText("5 dias seguidos").assertIsDisplayed()
        compose.onNodeWithText("Melhor: 12 dias").assertIsDisplayed()
        compose.onNodeWithContentDescription("Quarta-feira: protegido pela proteção semanal").assertIsDisplayed()
        compose.onNodeWithText("Proteção semanal usada na quarta · Nova proteção na segunda").assertIsDisplayed()
        compose.onNodeWithText("3 semanas seguidas na meta").assertIsDisplayed()
    }

    @Test
    fun cartaoSequenciaExibeProtecaoPendenteNoTemaEscuroEAdaptaRotulosEmFontScaleAlto() {
        val sequencia =
            ResumoSequencia(
                diasConsecutivos = 3,
                melhorSequenciaDias = 12,
                semanasConsecutivasNaMeta = 2,
                praticouHoje = false,
                protecaoUsadaNaSemana = false,
                protecaoPendenteHoje = true,
                diaProtecaoPendente = DayOfWeek.THURSDAY,
                diasDaSemana =
                    listOf(
                        DiaSemanaSequencia(DayOfWeek.MONDAY, EstadoDiaSequencia.PRATICADO),
                        DiaSemanaSequencia(DayOfWeek.TUESDAY, EstadoDiaSequencia.PRATICADO),
                        DiaSemanaSequencia(DayOfWeek.WEDNESDAY, EstadoDiaSequencia.PRATICADO),
                        DiaSemanaSequencia(DayOfWeek.THURSDAY, EstadoDiaSequencia.PROTECAO_PENDENTE),
                        DiaSemanaSequencia(DayOfWeek.FRIDAY, EstadoDiaSequencia.VAZIO, ehHoje = true),
                        DiaSemanaSequencia(DayOfWeek.SATURDAY, EstadoDiaSequencia.VAZIO),
                        DiaSemanaSequencia(DayOfWeek.SUNDAY, EstadoDiaSequencia.VAZIO),
                    ),
            )

        compose.setContent {
            val densidadeBase = LocalDensity.current
            CompositionLocalProvider(
                LocalDensity provides Density(densidadeBase.density, fontScale = 2.0f),
            ) {
                ContraprovaTema(ModoTema.ESCURO) {
                    CartaoSequenciaPratica(sequencia = sequencia)
                }
            }
        }

        compose
            .onNodeWithContentDescription(
                "Quinta-feira: proteção semanal pendente — pratique hoje para proteger",
            ).assertIsDisplayed()
        compose.onNodeWithContentDescription("Segunda-feira: praticado").assertIsDisplayed()
        compose
            .onNodeWithText(
                "Pratique hoje para ativar a proteção de quinta · Proteção ainda disponível",
            ).assertIsDisplayed()
        compose.onNodeWithText("D", useUnmergedTree = true).assertIsDisplayed()
        compose.onNodeWithText("T", useUnmergedTree = true).assertIsDisplayed()
    }

    private class ServicoProgressoFicticio(
        entradasIniciais: List<EntradaDiario> = emptyList(),
        private val travaRegistroDiario: CompletableDeferred<Unit>? = null,
        private val mapa: MapaPontosCegos? = null,
        private val travaMapa: CompletableDeferred<Unit>? = null,
        private val metricasFixas: MetricasD9 = MetricasD9(1, 3, ciclo = null),
    ) : ServicoProgresso {
        private val zona = ZoneId.systemDefault()
        private val entradas = entradasIniciais.toMutableList()

        override suspend fun metricas(agora: Long): MetricasD9 = metricasFixas

        override suspend fun ciclosAnteriores(agora: Long): List<MetricasCiclo> {
            val cicloAnterior = novoCiclo(agora - 40L * 86_400_000L, zona).copy(iniciadoPeloUsuario = false)
            return listOf(
                metricasD9(
                    emptyList(),
                    emptyList(),
                    emptyList(),
                    emptyList(),
                    agora,
                    zona,
                    emptyMap(),
                    cicloAnterior,
                ).ciclo!!,
            )
        }

        override suspend fun revisoesPendentes(agora: Long): List<ItemRevisao> = emptyList()

        override suspend fun concluirRevisao(
            id: String,
            agora: Long,
        ) = Unit

        override suspend fun retencaoRevisoes(): RetencaoRevisao = RetencaoRevisao(0)

        override suspend fun registrarDiario(
            texto: String,
            pontoId: String?,
            agora: Long,
        ) {
            travaRegistroDiario?.await()
            entradas.add(0, EntradaDiario("d-${entradas.size + 1}", texto, pontoId, agora))
        }

        override suspend fun diario(): List<EntradaDiario> = entradas.toList()

        override suspend fun aposAnalise(
            caso: Caso,
            sessao: SessaoAnalise,
        ): MapaPontosCegos = mapa ?: MapaPontosCegos(caso.id, sessao.id, emptyList(), emptyList(), emptyList(), 1L)

        override suspend fun aposConversa(sessao: SessaoConversa) = Unit

        override suspend fun mapaDaSessao(
            sessaoId: String,
            sessaoAtualizadaEm: Long?,
        ): MapaPontosCegos? {
            travaMapa?.await()
            return mapa
        }
    }

    private fun casoFicticio() =
        Caso(
            id = "caso-mapa",
            empresa =
                Empresa(
                    "Aurora Fictícia",
                    "Aurora Fictícia Ltda.",
                    "Comércio",
                    "SP",
                    2012,
                    8,
                    "Empresa fictícia",
                ),
            nivel = Nivel.INICIANTE,
            incomum = false,
            pedido = Pedido("Capital de giro", 50_000, 12, "Reforço de caixa", 0),
            dre = Dre("2025", 100_000, 0, 100_000, 50_000, 20_000, 30_000, 0, 0, 30_000),
            balanco = Balanco("2025", 10, 10, 20, 10, 0, 10, 20, 30, 20, 0),
            fluxo = FluxoCaixa("2025", 30_000, 0, 0),
            dividas = emptyList(),
            garantias = emptyList(),
            documentosFaltantes = emptyList(),
            fatosOcultos = emptyList(),
            criadoEm = 1L,
        )
}
