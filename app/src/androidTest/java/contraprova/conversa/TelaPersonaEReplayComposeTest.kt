package contraprova.conversa

import androidx.activity.ComponentActivity
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.hasParent
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isHeading
import androidx.compose.ui.test.junit4.StateRestorationTester
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.height
import androidx.compose.ui.unit.width
import contraprova.caso.Balanco
import contraprova.caso.Caso
import contraprova.caso.Dre
import contraprova.caso.Empresa
import contraprova.caso.FluxoCaixa
import contraprova.caso.Nivel
import contraprova.caso.Pedido
import contraprova.clientes.resumoNivel
import contraprova.dados.ModoTema
import contraprova.ia.ErroIa
import contraprova.ia.TipoErroIa
import contraprova.ui.ContraprovaTema
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import java.util.concurrent.atomic.AtomicInteger

class TelaPersonaEReplayComposeTest {
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()

    @Test
    fun objecaoDigitadaContinuaDepoisDeGirarATela() {
        val restauracao = StateRestorationTester(compose)
        val gerador =
            object : GeradorPersona {
                override suspend fun gerar(caso: Caso): PersonaCliente = throw ErroIa("Sem conexão", TipoErroIa.SEM_INTERNET)
            }
        restauracao.setContent {
            ContraprovaTema(ModoTema.CLARO) {
                TelaPersona(
                    caso = casoFicticio(),
                    inicial = sessaoSemPersona(),
                    gerador = gerador,
                    arquivo = ArquivoConversasEmMemoria(),
                    onSessao = {},
                    onComecar = {},
                    onVoltar = {},
                )
            }
        }
        compose.onNode(hasSetTextAction()).performScrollTo().performTextInput("Taxa alta")

        restauracao.emulateSavedInstanceStateRestore()

        compose.onNodeWithText("Taxa alta").assertExists()
    }

    @Test
    fun cancelarCriacaoDaPersonaMostraAvisoEBotaoParaTentarDeNovo() {
        val primeiraTentativa = CompletableDeferred<PersonaCliente>()
        val tentativas = AtomicInteger(0)
        var canceladaNaPrimeira = false
        val personaPronta = personaFicticia()
        val arquivo = ArquivoConversasEmMemoria()
        val gerador =
            object : GeradorPersona {
                override suspend fun gerar(caso: Caso): PersonaCliente =
                    if (tentativas.incrementAndGet() == 1) {
                        try {
                            primeiraTentativa.await()
                        } catch (e: CancellationException) {
                            canceladaNaPrimeira = true
                            throw e
                        }
                    } else {
                        personaPronta
                    }
            }

        compose.setContent {
            ContraprovaTema(ModoTema.CLARO) {
                TelaPersona(
                    caso = casoFicticio(),
                    inicial = sessaoSemPersona(),
                    gerador = gerador,
                    arquivo = arquivo,
                    onSessao = {},
                    onComecar = {},
                    onVoltar = {},
                )
            }
        }

        compose.onNode(hasText("Conheça o cliente") and isHeading()).assertIsDisplayed()
        compose.onNodeWithText("Criando uma persona para este caso…").assertIsDisplayed()

        compose.onNodeWithText("Cancelar").performClick()
        compose.waitUntil(5_000) {
            compose
                .onAllNodesWithText(
                    "A criação da persona foi cancelada.",
                ).fetchSemanticsNodes()
                .isNotEmpty()
        }

        assertTrue(canceladaNaPrimeira)
        assertNull(arquivo.salva)
        compose.onNodeWithText("Tentar de novo").assertIsDisplayed().performClick()

        compose.waitUntil(5_000) {
            compose.onAllNodesWithText("Começar").fetchSemanticsNodes().isNotEmpty()
        }
        compose.onNodeWithText("Ana Fictícia, 42").assertIsDisplayed()
        assertEquals(2, tentativas.get())
        assertEquals(personaPronta, arquivo.salva?.persona)
    }

    @Test
    fun personaMostraCamposSemVazarNaoAceitaEMostraPrimeiraFalaQuandoExiste() {
        val comFala =
            sessaoSemPersona().copy(
                persona = personaFicticia(),
                mensagens =
                    listOf(
                        Mensagem("g1", Autor.GERENTE, "Bom dia", 1L),
                        Mensagem("c1", Autor.CLIENTE, "Preciso fechar antes de fevereiro.", 2L),
                    ),
            )
        compose.setContent {
            ContraprovaTema(ModoTema.CLARO) {
                TelaPersona(
                    caso = casoFicticio(),
                    inicial = comFala,
                    gerador =
                        object : GeradorPersona {
                            override suspend fun gerar(caso: Caso): PersonaCliente = error("Não esperado")
                        },
                    arquivo = ArquivoConversasEmMemoria(),
                    onSessao = {},
                    onComecar = {},
                    onVoltar = {},
                )
            }
        }

        compose.onNodeWithText("“Preciso fechar antes de fevereiro.”").assertIsDisplayed()
        compose.onNodeWithText("Ana Fictícia, 42").assertIsDisplayed()
        compose.onNodeWithText("Jeito").assertIsDisplayed()
        compose.onNodeWithText("prudente").assertIsDisplayed()
        compose.onNodeWithText("garantia real").assertDoesNotExist()
    }

    @Test
    fun voltarDoSistemaNaTelaPersonaCancelaNaPrimeiraEVaiParaVoltarNaSegunda() {
        val gate = CompletableDeferred<PersonaCliente>()
        var cancelada = false
        var voltas = 0
        val gerador =
            object : GeradorPersona {
                override suspend fun gerar(caso: Caso): PersonaCliente {
                    try {
                        return gate.await()
                    } catch (e: CancellationException) {
                        cancelada = true
                        throw e
                    }
                }
            }

        compose.setContent {
            ContraprovaTema(ModoTema.CLARO) {
                TelaPersona(
                    caso = casoFicticio(),
                    inicial = sessaoSemPersona(),
                    gerador = gerador,
                    arquivo = ArquivoConversasEmMemoria(),
                    onSessao = {},
                    onComecar = {},
                    onVoltar = { voltas++ },
                )
            }
        }

        compose.onNodeWithText("Criando uma persona para este caso…").assertIsDisplayed()

        compose.runOnUiThread {
            compose.activity.onBackPressedDispatcher.onBackPressed()
        }
        compose.waitUntil(5_000) {
            compose
                .onAllNodesWithText(
                    "A criação da persona foi cancelada.",
                ).fetchSemanticsNodes()
                .isNotEmpty()
        }
        assertTrue(cancelada)
        assertEquals(0, voltas)
        compose.onNodeWithText("Tentar de novo").assertIsDisplayed()

        compose.runOnUiThread {
            compose.activity.onBackPressedDispatcher.onBackPressed()
        }
        compose.waitForIdle()
        assertEquals(1, voltas)
    }

    @Test
    fun botaoVoltarDuranteCargaCancelaJobAntesDeNavegar() {
        val gate = CompletableDeferred<PersonaCliente>()
        var cancelada = false
        var voltas = 0
        val arquivo = ArquivoConversasEmMemoria()
        val gerador =
            object : GeradorPersona {
                override suspend fun gerar(caso: Caso): PersonaCliente {
                    try {
                        return gate.await()
                    } catch (e: CancellationException) {
                        cancelada = true
                        throw e
                    }
                }
            }

        compose.setContent {
            ContraprovaTema(ModoTema.CLARO) {
                TelaPersona(
                    caso = casoFicticio(),
                    inicial = sessaoSemPersona(),
                    gerador = gerador,
                    arquivo = arquivo,
                    onSessao = {},
                    onComecar = {},
                    onVoltar = { voltas++ },
                )
            }
        }

        compose.onNodeWithText("Criando uma persona para este caso…").assertIsDisplayed()
        compose.onNodeWithContentDescription("Voltar").performClick()
        compose.waitForIdle()

        assertTrue(cancelada)
        assertEquals(1, voltas)
        assertNull(arquivo.salva)
    }

    @Test
    fun telaReplayExpoeTituloComoCabecalhoSemantica() {
        compose.setContent {
            ContraprovaTema(ModoTema.CLARO) {
                TelaReplay(
                    sessao = sessaoSemPersona(),
                    onVoltar = {},
                )
            }
        }

        compose.onNode(hasText("Replay") and isHeading()).assertIsDisplayed()
    }

    @Test
    fun replayAbreNaMensagemDestacadaENavegaPorBotoesEBlocosLaterais() {
        val sessao =
            sessaoSemPersona().copy(
                mensagens =
                    listOf(
                        Mensagem("m1", Autor.GERENTE, "Primeira fala curta", 1L),
                        Mensagem("m2", Autor.CLIENTE, "Resposta do cliente com detalhes importantes", 2L),
                        Mensagem("m3", Autor.GERENTE, "Terceira fala bem mais longa para propor próximo passo", 3L),
                    ),
            )
        compose.setContent {
            ContraprovaTema(ModoTema.CLARO) {
                TelaReplay(
                    sessao = sessao,
                    mensagemDestacadaId = "m2",
                    onVoltar = {},
                )
            }
        }

        compose.onNodeWithText("“Resposta do cliente com detalhes importantes”").assertIsDisplayed()
        compose.onNodeWithText("Próxima fala").performClick()
        compose.onNodeWithText("“Terceira fala bem mais longa para propor próximo passo”").assertIsDisplayed()
        compose.onNodeWithText("Anterior").performClick()
        compose.onNodeWithText("“Resposta do cliente com detalhes importantes”").assertIsDisplayed()
        compose.onNodeWithContentDescription("Fala 1 de 3, você, 3 palavras").performClick()
        compose.onNodeWithText("“Primeira fala curta”").assertIsDisplayed()
    }

    @Test
    fun replaySemReescritaNaoMostraRotuloVazio() {
        val sessao =
            sessaoSemPersona().copy(
                mensagens = listOf(Mensagem("m1", Autor.GERENTE, "Bom dia", 1L)),
                avaliacao =
                    AvaliacaoConversa(
                        criterios = emptyList(),
                        total = 0,
                        resumo = "",
                        avaliadaEm = 1L,
                        comentarios = listOf(ComentarioReplay("m1", TipoComentario.PONTO_FORTE, "Abertura cordial", "")),
                    ),
            )
        compose.setContent {
            ContraprovaTema(ModoTema.CLARO) { TelaReplay(sessao = sessao, onVoltar = {}) }
        }

        compose.onNodeWithText("Abertura cordial").assertIsDisplayed()
        compose.onNodeWithText("Como poderia ser:", substring = true).assertDoesNotExist()
    }

    @Test
    fun replayMostraRitmoSoNaFalaDitada() {
        val sessao =
            sessaoSemPersona().copy(
                mensagens =
                    listOf(
                        Mensagem("m1", Autor.GERENTE, "Bom dia", 1L, ritmo = RitmoFala(45_000, 96, 2)),
                        Mensagem("m2", Autor.GERENTE, "Como está o caixa?", 2L),
                    ),
            )
        compose.setContent {
            ContraprovaTema(ModoTema.CLARO) { TelaReplay(sessao = sessao, onVoltar = {}) }
        }

        compose.onNodeWithText("Ritmo:", substring = true).assertIsDisplayed()
        compose.onNodeWithText("Ritmo: 45 s · 128 palavras por minuto · 2 pausas").assertIsDisplayed()
    }

    @Test
    fun erroAoGerarPersonaNaoRepeteChamadaAposRecriacao() {
        val restauracao = StateRestorationTester(compose)
        val chamadas = AtomicInteger()
        val gerador =
            object : GeradorPersona {
                override suspend fun gerar(caso: Caso): PersonaCliente {
                    chamadas.incrementAndGet()
                    throw ErroIa("Falha de rede na persona", TipoErroIa.SEM_INTERNET)
                }
            }
        restauracao.setContent {
            ContraprovaTema(ModoTema.CLARO) {
                TelaPersona(
                    caso = casoFicticio(),
                    inicial = sessaoSemPersona().copy(id = "sessao-persona-recriacao"),
                    gerador = gerador,
                    arquivo = ArquivoConversasEmMemoria(),
                    onSessao = {},
                    onComecar = {},
                    onVoltar = {},
                )
            }
        }

        compose.waitUntil(10_000) {
            compose.onAllNodesWithText("Falha de rede na persona", substring = true).fetchSemanticsNodes().isNotEmpty()
        }
        assertEquals(1, chamadas.get())

        restauracao.emulateSavedInstanceStateRestore()
        compose.waitForIdle()
        assertEquals(1, chamadas.get())
    }

    @Test
    fun erroAoAvaliarConversaNaoRepeteChamadaAposRecriacao() {
        val restauracao = StateRestorationTester(compose)
        val chamadas = AtomicInteger()
        val avaliador =
            object : AvaliadorConversa {
                override val criterios = emptyList<CriterioConversa>()

                override suspend fun avaliar(
                    caso: Caso,
                    sessao: SessaoConversa,
                ): AvaliacaoConversa {
                    chamadas.incrementAndGet()
                    throw ErroIa("Falha na avaliação da conversa", TipoErroIa.SEM_INTERNET)
                }
            }
        restauracao.setContent {
            ContraprovaTema(ModoTema.CLARO) {
                TelaResultadoConversa(
                    caso = casoFicticio(),
                    inicial =
                        sessaoSemPersona().copy(
                            id = "sessao-resultado-conversa-recriacao",
                            persona = personaFicticia(),
                            mensagens = listOf(Mensagem("m1", Autor.GERENTE, "Bom dia", 1L)),
                        ),
                    avaliador = avaliador,
                    arquivo = ArquivoConversasEmMemoria(),
                    onSessao = {},
                    onReplay = {},
                    onVoltar = {},
                )
            }
        }

        compose.waitUntil(10_000) {
            compose
                .onAllNodesWithText("Falha na avaliação da conversa", substring = true)
                .fetchSemanticsNodes()
                .isNotEmpty()
        }
        assertEquals(1, chamadas.get())

        restauracao.emulateSavedInstanceStateRestore()
        compose.waitForIdle()
        assertEquals(1, chamadas.get())
    }

    @Test
    fun reentrarNaTelaPersonaAposCancelamentoLimpaFlagESincronizaSnapshot() {
        val primeiraTentativa = CompletableDeferred<PersonaCliente>()
        val tentativas = AtomicInteger(0)
        val personaPronta = personaFicticia()
        val gerador =
            object : GeradorPersona {
                override suspend fun gerar(caso: Caso): PersonaCliente =
                    if (tentativas.incrementAndGet() == 1) {
                        primeiraTentativa.await()
                    } else {
                        personaPronta
                    }
            }
        val inicial = sessaoSemPersona().copy(id = "sessao-persona-reentrada")
        val arquivo = ArquivoConversasEmMemoria()
        var mostrar by mutableStateOf(true)
        var sessaoAtual by mutableStateOf(inicial)

        compose.setContent {
            ContraprovaTema(ModoTema.CLARO) {
                if (mostrar) {
                    TelaPersona(
                        caso = casoFicticio(),
                        inicial = sessaoAtual,
                        gerador = gerador,
                        arquivo = arquivo,
                        onSessao = { sessaoAtual = it },
                        onComecar = {},
                        onVoltar = {},
                    )
                }
            }
        }

        compose.waitUntil(5_000) {
            compose.onAllNodesWithText("Cancelar").fetchSemanticsNodes().isNotEmpty()
        }
        compose.onNodeWithText("Cancelar").performClick()
        compose.waitUntil(5_000) {
            compose
                .onAllNodesWithText("A criação da persona foi cancelada.")
                .fetchSemanticsNodes()
                .isNotEmpty()
        }

        compose.runOnUiThread { mostrar = false }
        compose.waitForIdle()

        val maisRecente = inicial.copy(dicasUsadas = 1, atualizadaEm = 20L)
        compose.runOnUiThread {
            sessaoAtual = maisRecente
            mostrar = true
        }

        compose.waitUntil(5_000) {
            compose.onAllNodesWithText("Começar").fetchSemanticsNodes().isNotEmpty()
        }
        compose.onNodeWithText("Ana Fictícia, 42").assertIsDisplayed()
        assertEquals(2, tentativas.get())
        assertEquals(personaPronta, arquivo.salva?.persona)
        assertEquals(1, arquivo.salva?.dicasUsadas)
    }

    @Test
    fun conclusaoDaPersonaDuranteRecriacaoEntregaSessaoAoReanexar() {
        val restauracao = StateRestorationTester(compose)
        val portao = CompletableDeferred<PersonaCliente>()
        val personaPronta = personaFicticia()
        val gerador =
            object : GeradorPersona {
                override suspend fun gerar(caso: Caso): PersonaCliente = portao.await()
            }
        val inicial = sessaoSemPersona().copy(id = "sessao-persona-recriacao-callback")
        val recebidas = mutableListOf<SessaoConversa>()

        restauracao.setContent {
            ContraprovaTema(ModoTema.CLARO) {
                TelaPersona(
                    caso = casoFicticio(),
                    inicial = inicial,
                    gerador = gerador,
                    arquivo = ArquivoConversasEmMemoria(),
                    onSessao = { recebidas += it },
                    onComecar = {},
                    onVoltar = {},
                )
            }
        }

        compose.waitUntil(5_000) {
            compose
                .onAllNodesWithText("Criando uma persona para este caso…")
                .fetchSemanticsNodes()
                .isNotEmpty()
        }
        portao.complete(personaPronta)
        restauracao.emulateSavedInstanceStateRestore()

        compose.waitUntil(5_000) {
            compose.onAllNodesWithText("Começar").fetchSemanticsNodes().isNotEmpty()
        }
        compose.waitForIdle()
        assertEquals(1, recebidas.size)
        assertEquals(personaPronta, recebidas.single().persona)
    }

    @Test
    fun telaPersonaExpoeGruposSelecionaveisLiveRegionEChipsDe48dp() {
        val comPersona = sessaoSemPersona().copy(persona = personaFicticia(), nivelDificuldade = 2)
        compose.setContent {
            ContraprovaTema(ModoTema.CLARO) {
                TelaPersona(
                    caso = casoFicticio(),
                    inicial = comPersona,
                    gerador =
                        object : GeradorPersona {
                            override suspend fun gerar(caso: Caso): PersonaCliente = error("Não esperado")
                        },
                    arquivo = ArquivoConversasEmMemoria(),
                    onSessao = {},
                    onComecar = {},
                    onVoltar = {},
                )
            }
        }

        val emGrupoSelecionavel = hasParent(SemanticsMatcher.keyIsDefined(SemanticsProperties.SelectableGroup))
        val chipNivel2 =
            compose
                .onNode(hasText("Nível 2") and emGrupoSelecionavel)
                .performScrollTo()
                .assertIsDisplayed()
                .assertIsSelected()
        val boundsNivel2 = chipNivel2.getUnclippedBoundsInRoot()
        assertTrue("Chip de nível deve ter altura mínima de 48 dp", boundsNivel2.height >= 48.dp)
        assertTrue("Chip de nível deve ter largura mínima de 48 dp", boundsNivel2.width >= 48.dp)

        compose
            .onNodeWithText(resumoNivel(2))
            .performScrollTo()
            .assertIsDisplayed()
            .assert(SemanticsMatcher.expectValue(SemanticsProperties.LiveRegion, LiveRegionMode.Polite))

        compose
            .onNode(hasText("Nível 4") and emGrupoSelecionavel)
            .performScrollTo()
            .performClick()
            .assertIsSelected()

        compose
            .onNodeWithText(resumoNivel(4))
            .performScrollTo()
            .assertIsDisplayed()
            .assert(SemanticsMatcher.expectValue(SemanticsProperties.LiveRegion, LiveRegionMode.Polite))

        val chipAleatorio =
            compose
                .onNode(hasText("Aleatório") and emGrupoSelecionavel)
                .performScrollTo()
                .assertIsDisplayed()
                .assertIsSelected()
        val boundsAleatorio = chipAleatorio.getUnclippedBoundsInRoot()
        assertTrue("Chip de temperamento deve ter altura mínima de 48 dp", boundsAleatorio.height >= 48.dp)
        assertTrue("Chip de temperamento deve ter largura mínima de 48 dp", boundsAleatorio.width >= 48.dp)

        compose
            .onNode(hasText(TEMPERAMENTOS_PERSONA.first()) and emGrupoSelecionavel)
            .performScrollTo()
            .performClick()
            .assertIsSelected()
    }

    @Test
    fun telaPersonaMostraEstadoSalvandoNoBotaoComecarEnquantoPersisteNivel() {
        val liberacaoSalvar = CompletableDeferred<Unit>()
        val comPersona = sessaoSemPersona().copy(persona = personaFicticia(), nivelDificuldade = 2)
        var iniciada: SessaoConversa? = null
        val arquivo =
            object : ArquivoConversas {
                private var salva: SessaoConversa? = comPersona

                override suspend fun salvar(sessao: SessaoConversa) {
                    liberacaoSalvar.await()
                    salva = sessao
                }

                override suspend fun buscar(id: String): SessaoConversa? = salva?.takeIf { it.id == id }

                override suspend fun listar(): List<SessaoConversa> = listOfNotNull(salva)

                override suspend fun doCaso(casoId: String): SessaoConversa? = salva?.takeIf { it.casoId == casoId }
            }

        compose.setContent {
            ContraprovaTema(ModoTema.CLARO) {
                TelaPersona(
                    caso = casoFicticio(),
                    inicial = comPersona,
                    gerador =
                        object : GeradorPersona {
                            override suspend fun gerar(caso: Caso): PersonaCliente = error("Não esperado")
                        },
                    arquivo = arquivo,
                    onSessao = {},
                    onComecar = { iniciada = it },
                    onVoltar = {},
                )
            }
        }

        compose.onNodeWithText("Nível 4").performScrollTo().performClick()
        compose.onNodeWithText("Começar").performClick()

        compose.waitUntil(5_000) {
            compose.onAllNodesWithText("Salvando…").fetchSemanticsNodes().isNotEmpty()
        }
        compose
            .onNodeWithText("Salvando…")
            .assertIsDisplayed()
            .assertIsNotEnabled()
            .assert(SemanticsMatcher.expectValue(SemanticsProperties.LiveRegion, LiveRegionMode.Polite))
            .assert(SemanticsMatcher.expectValue(SemanticsProperties.ProgressBarRangeInfo, ProgressBarRangeInfo.Indeterminate))
        assertNull(iniciada)

        liberacaoSalvar.complete(Unit)
        compose.waitUntil(5_000) { iniciada != null }
        assertEquals(4, iniciada?.nivelDificuldade)
    }

    private class ArquivoConversasEmMemoria : ArquivoConversas {
        var salva: SessaoConversa? = null

        override suspend fun salvar(sessao: SessaoConversa) {
            salva = sessao
        }

        override suspend fun buscar(id: String): SessaoConversa? = salva?.takeIf { it.id == id }

        override suspend fun listar(): List<SessaoConversa> = listOfNotNull(salva)

        override suspend fun doCaso(casoId: String): SessaoConversa? = salva?.takeIf { it.casoId == casoId }
    }

    private fun sessaoSemPersona() =
        SessaoConversa(
            id = "sessao-persona",
            casoId = "caso-persona",
            persona = null,
            criadaEm = 1L,
            atualizadaEm = 1L,
        )

    private fun personaFicticia() =
        PersonaCliente(
            nome = "Ana Fictícia",
            idade = 42,
            cargo = "Sócia-diretora",
            temperamento = "prudente",
            estiloFala = "direta",
            prioridades = listOf("capital de giro"),
            irritaCom = listOf("respostas vagas"),
            objecoes = listOf("taxa de juros"),
            naoAceita = "garantia real",
        )

    private fun casoFicticio() =
        Caso(
            id = "caso-persona",
            empresa =
                Empresa(
                    "Aurora Fictícia",
                    "Aurora Fictícia Ltda.",
                    "Comércio",
                    "SP",
                    2010,
                    5,
                    "Caso fictício",
                ),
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
}
