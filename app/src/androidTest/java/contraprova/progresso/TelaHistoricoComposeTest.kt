package contraprova.progresso

import androidx.compose.material3.Surface
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isHeading
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.lifecycle.SavedStateHandle
import contraprova.NavegacaoViewModel
import contraprova.Rota
import contraprova.analise.ArquivoSessoes
import contraprova.analise.Avaliacao
import contraprova.analise.SessaoAnalise
import contraprova.caso.ArquivoCasos
import contraprova.caso.Balanco
import contraprova.caso.Caso
import contraprova.caso.Dre
import contraprova.caso.Empresa
import contraprova.caso.FluxoCaixa
import contraprova.caso.Nivel
import contraprova.caso.Pedido
import contraprova.caso.TelaDossie
import contraprova.conversa.ArquivoConversas
import contraprova.conversa.AvaliacaoConversa
import contraprova.conversa.SessaoConversa
import contraprova.dados.ModoTema
import contraprova.ui.ContraprovaTema
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

class TelaHistoricoComposeTest {
    @get:Rule val compose = createComposeRule()

    @Test
    fun exibeCabecalhoCasosERotulosDeEstadoSalvo() {
        val casoAnalise = casoFicticio("c-1", "Padaria Central", "Varejo")
        val casoConversa = casoFicticio("c-2", "Logística Sul", "Transporte")
        val casoAmbos = casoFicticio("c-3", "Clínica Horizonte", "Saúde")
        val casoSemPratica = casoFicticio("c-4", "Oficina Modelo", "Serviços")

        compose.setContent {
            ContraprovaTema(ModoTema.CLARO) {
                TelaHistorico(
                    arquivoCasos = CasosEmMemoria(casoAnalise, casoConversa, casoAmbos, casoSemPratica),
                    arquivoSessoes =
                        SessoesEmMemoria(
                            SessaoAnalise(
                                "a-1",
                                casoAnalise.id,
                                avaliacao = Avaliacao(emptyList(), 84, emptyList(), emptyList(), emptyList(), emptyList(), 2L),
                                criadaEm = 1L,
                                atualizadaEm = 2L,
                            ),
                            SessaoAnalise("a-3", casoAmbos.id, criadaEm = 1L, atualizadaEm = 1L),
                        ),
                    arquivoConversas =
                        ConversasEmMemoria(
                            SessaoConversa(
                                "v-2",
                                casoConversa.id,
                                avaliacao = AvaliacaoConversa(emptyList(), 72, "", emptyList(), 2L),
                                criadaEm = 1L,
                                atualizadaEm = 2L,
                            ),
                            SessaoConversa("v-3", casoAmbos.id, criadaEm = 1L, atualizadaEm = 1L),
                        ),
                    voltar = {},
                    abrir = {},
                )
            }
        }

        compose.waitUntil(5_000) {
            compose.onAllNodesWithText("Padaria Central").fetchSemanticsNodes().isNotEmpty()
        }
        compose.onNode(hasText("Casos") and isHeading()).assertIsDisplayed()
        compose.onNodeWithContentDescription("Buscar caso").assertIsDisplayed()
        compose.onNodeWithText("Setor e ordem").performClick()
        compose.onNode(hasText("Ordenar por") and isHeading()).assertIsDisplayed()
        compose.onNodeWithText("Todos").assertIsDisplayed()
        compose.onNode(hasText("Setor") and isHeading()).assertIsDisplayed()
        compose.onNodeWithText("4 casos").assertIsDisplayed()
        compose.onNodeWithText("Varejo · Iniciante", substring = true).assertIsDisplayed()
        compose.onNodeWithText("Transporte · Iniciante", substring = true).assertIsDisplayed()
        compose.onNodeWithText("Saúde · Iniciante", substring = true).assertIsDisplayed()
        compose.onNodeWithText("Serviços · Iniciante", substring = true).assertIsDisplayed()
        compose.onNodeWithText("Análise 84/100").assertIsDisplayed()
        compose.onNodeWithText("Conversa 72/100").assertIsDisplayed()
        compose.onNodeWithText("Análise em andamento · Conversa em andamento").assertIsDisplayed()
        compose.onNodeWithText("Não praticado").assertIsDisplayed()
    }

    @Test
    fun voltarDoDossieRetornaParaCasosMantendoFiltrosAtivos() {
        val casoA = casoFicticio("c-1", "Padaria Central", "Varejo")
        val casoB = casoFicticio("c-2", "Metalúrgica Norte", "Indústria")
        val casos = CasosEmMemoria(casoA, casoB)
        val sessoes =
            SessoesEmMemoria(
                SessaoAnalise("a-1", casoA.id, criadaEm = 1L, atualizadaEm = 1L),
                SessaoAnalise("a-2", casoB.id, criadaEm = 1L, atualizadaEm = 1L),
            )
        val navegacao = NavegacaoViewModel(SavedStateHandle())

        compose.setContent {
            val estado by navegacao.estado.collectAsState()
            var rota by remember { mutableStateOf(Rota.CASOS) }
            var selecionado by remember { mutableStateOf<Caso?>(null) }

            ContraprovaTema(ModoTema.CLARO) {
                when (rota) {
                    Rota.CASOS ->
                        TelaHistorico(
                            arquivoCasos = casos,
                            arquivoSessoes = sessoes,
                            arquivoConversas = ConversasEmMemoria(),
                            voltar = { rota = Rota.INICIO },
                            modoSelecionado = estado.filtroModoCasos,
                            setorSelecionado = estado.filtroSetorCasos,
                            buscaAtual = estado.buscaCasos,
                            ordenacaoSelecionada = estado.ordenacaoCasos,
                            onModoSelecionado = navegacao::definirFiltroModoCasos,
                            onSetorSelecionado = navegacao::definirFiltroSetorCasos,
                            onBuscaAlterada = navegacao::definirBuscaCasos,
                            onOrdenacaoSelecionada = navegacao::definirOrdenacaoCasos,
                        ) { caso ->
                            navegacao.empilharRetorno(Rota.CASOS)
                            selecionado = caso
                            rota = Rota.DOSSIÊ
                        }
                    Rota.DOSSIÊ ->
                        selecionado?.let { caso ->
                            TelaDossie(
                                casoInicial = caso,
                                arquivo = casos,
                                onVoltar = { rota = navegacao.desempilharRetorno(padrao = Rota.INICIO) },
                                onComecarAnalise = {},
                                onConversar = {},
                            )
                        }
                    else -> Unit
                }
            }
        }

        compose.waitUntil(5_000) {
            compose.onAllNodesWithText("Padaria Central").fetchSemanticsNodes().isNotEmpty()
        }
        compose.onNodeWithContentDescription("Buscar caso").performClick()
        compose.onNodeWithText("Buscar casos").performTextInput("Padaria")
        compose.onNodeWithText("Setor e ordem").performClick()
        compose.onNodeWithText("Menor nota").performClick()
        compose.onNodeWithText("Análise").performClick()
        compose.onNodeWithText("Varejo").performClick()
        compose.onNodeWithText("Ocultar filtros de setor e ordem").performClick()
        compose.onNodeWithText("1 de 2 casos").assertIsDisplayed()
        compose.onNodeWithText("Metalúrgica Norte").assertDoesNotExist()

        compose.onNodeWithText("Padaria Central").performClick()
        compose.waitUntil(5_000) {
            compose.onAllNodesWithContentDescription("Voltar").fetchSemanticsNodes().isNotEmpty()
        }
        compose.onNodeWithContentDescription("Voltar").performClick()

        compose.waitUntil(5_000) {
            compose.onAllNodesWithText("Casos").fetchSemanticsNodes().isNotEmpty()
        }
        assertEquals(FiltroModo.ANALISE, navegacao.estado.value.filtroModoCasos)
        assertEquals("Varejo", navegacao.estado.value.filtroSetorCasos)
        assertEquals("Padaria", navegacao.estado.value.buscaCasos)
        assertEquals(OrdenacaoHistorico.MENOR_NOTA, navegacao.estado.value.ordenacaoCasos)
        compose.onNodeWithText("Setor e ordem · filtros ativos").assertIsDisplayed()
        compose.onNodeWithText("1 de 2 casos").assertIsDisplayed()
        compose.onNodeWithText("Padaria Central").assertIsDisplayed()
        compose.onNodeWithText("Metalúrgica Norte").assertDoesNotExist()
    }

    @Test
    fun redefineFiltroSetorInexistenteQuandoListaRecarrega() {
        val caso = casoFicticio("c-1", "Padaria Central", "Varejo")
        val navegacao = NavegacaoViewModel(SavedStateHandle())
        navegacao.definirFiltroSetorCasos("Agronegócio")

        compose.setContent {
            val estado by navegacao.estado.collectAsState()
            ContraprovaTema(ModoTema.CLARO) {
                TelaHistorico(
                    arquivoCasos = CasosEmMemoria(caso),
                    arquivoSessoes = SessoesEmMemoria(),
                    arquivoConversas = ConversasEmMemoria(),
                    voltar = {},
                    modoSelecionado = estado.filtroModoCasos,
                    setorSelecionado = estado.filtroSetorCasos,
                    onModoSelecionado = navegacao::definirFiltroModoCasos,
                    onSetorSelecionado = navegacao::definirFiltroSetorCasos,
                    abrir = {},
                )
            }
        }

        compose.waitUntil(5_000) {
            compose.onAllNodesWithText("Padaria Central").fetchSemanticsNodes().isNotEmpty()
        }
        compose.waitForIdle()
        assertNull(navegacao.estado.value.filtroSetorCasos)
        compose.onNodeWithText("Padaria Central").assertIsDisplayed()
    }

    @Test
    fun telaHistoricoMantemLegibilidadeEAlvos48DpAFonte200() {
        val casos =
            listOf(
                casoFicticio("c-1", "Padaria Central", "Varejo alimentício"),
                casoFicticio("c-2", "Logística Sul", "Transporte rodoviário"),
                casoFicticio("c-3", "Clínica Horizonte", "Serviços de saúde"),
            )

        compose.setContent {
            CompositionLocalProvider(LocalDensity provides Density(LocalDensity.current.density, 2f)) {
                ContraprovaTema(ModoTema.CLARO) {
                    Surface {
                        TelaHistorico(
                            arquivoCasos = CasosEmMemoria(*casos.toTypedArray()),
                            arquivoSessoes =
                                SessoesEmMemoria(
                                    SessaoAnalise("a-1", "c-1", criadaEm = 1L, atualizadaEm = 1L),
                                ),
                            arquivoConversas = ConversasEmMemoria(),
                            voltar = {},
                            abrir = {},
                        )
                    }
                }
            }
        }

        compose.waitUntil(5_000) {
            compose.onAllNodesWithText("Casos").fetchSemanticsNodes().isNotEmpty()
        }
        // Antes de rolar: a lista descarta o título quando ele sai da tela.
        compose.onNode(hasText("Casos") and isHeading()).assertExists()
        val minimo = with(compose.density) { 48.dp.toPx() } - 1f
        val clicaveis = compose.onAllNodes(hasClickAction()).fetchSemanticsNodes()
        assertTrue(clicaveis.isNotEmpty())
        clicaveis.forEachIndexed { index, _ ->
            val no = compose.onAllNodes(hasClickAction())[index]
            runCatching { no.performScrollTo() }
            val alvo = no.fetchSemanticsNode().touchBoundsInRoot
            assertTrue("Alvo menor que 48dp", alvo.width >= minimo && alvo.height >= minimo)
        }
    }

    private class CasosEmMemoria(
        vararg casos: Caso,
    ) : ArquivoCasos {
        private val lista = casos.toList()

        override suspend fun salvar(caso: Caso) = Unit

        override suspend fun buscar(id: String): Caso? = lista.firstOrNull { it.id == id }

        override suspend fun listar(): List<Caso> = lista

        override suspend fun marcarFraco(
            id: String,
            motivo: String,
            agora: Long,
        ) = Unit
    }

    private class SessoesEmMemoria(
        vararg sessoes: SessaoAnalise,
    ) : ArquivoSessoes {
        private val lista = sessoes.toList()

        override suspend fun salvar(sessao: SessaoAnalise) = Unit

        override suspend fun buscar(id: String): SessaoAnalise? = lista.firstOrNull { it.id == id }

        override suspend fun listar(): List<SessaoAnalise> = lista

        override suspend fun doCaso(casoId: String): SessaoAnalise? = lista.firstOrNull { it.casoId == casoId }
    }

    private class ConversasEmMemoria(
        vararg sessoes: SessaoConversa,
    ) : ArquivoConversas {
        private val lista = sessoes.toList()

        override suspend fun salvar(sessao: SessaoConversa) = Unit

        override suspend fun buscar(id: String): SessaoConversa? = lista.firstOrNull { it.id == id }

        override suspend fun listar(): List<SessaoConversa> = lista

        override suspend fun doCaso(casoId: String): SessaoConversa? = lista.firstOrNull { it.casoId == casoId }
    }

    private fun casoFicticio(
        id: String,
        nome: String,
        setor: String,
    ) = Caso(
        id = id,
        empresa = Empresa(nome, "$nome Ltda.", setor, "SP", 2012, 8, "Empresa fictícia"),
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
