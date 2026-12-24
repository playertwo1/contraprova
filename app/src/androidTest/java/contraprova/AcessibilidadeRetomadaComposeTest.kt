package contraprova

import android.util.Log
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.StateRestorationTester
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import contraprova.analise.*
import contraprova.caso.*
import contraprova.config.TelaConfiguracoesInterna
import contraprova.conta.TelaConta
import contraprova.conversa.*
import contraprova.dados.ConfigApp
import contraprova.dados.ModoTema
import contraprova.dados.RepositorioConfig
import contraprova.ia.Conta
import contraprova.ia.CredencialIa
import contraprova.ia.EstadoConta
import contraprova.progresso.*
import contraprova.ui.ContraprovaTema
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

/** M02/C7.4: fonte a 200%, alvos de 48 dp, troca de tema e recriação de estado, com IA simulada. */
class AcessibilidadeRetomadaComposeTest {
    @get:Rule val compose = createComposeRule()

    @Test fun inicio200() = verificar { Inicio() }

    @Test fun historico200() =
        verificar {
            ConteinerPrincipalApp(Rota.CASOS, {}) { TelaHistorico(casosVazios, Analises(), Conversas, voltar = {}, novoCaso = {}) {} }
        }

    @Test fun progresso200() =
        verificar {
            ConteinerPrincipalApp(Rota.PROGRESSO, {}) { TelaProgresso(Progresso, {}) {} }
        }

    @Test fun ajustes200() =
        verificar {
            ConteinerPrincipalApp(Rota.AJUSTES, {}) { TelaConfiguracoesInterna(repo = Repo, onVoltar = {}) }
        }

    @Test fun conta200() = verificar { TelaConta(ContaFalsa, onConcluido = {}, onVoltar = {}) }

    @Test fun dossie200() = verificar { TelaDossie(caso, casosVazios, {}, onComecarAnalise = {}, onConversar = {}) }

    @Test fun contraprova200() {
        val sessao =
            SessaoAnalise(
                id = "s-cp-200",
                casoId = caso.id,
                etapa = Etapa.CONTRAPROVA,
                decisao = Decisao(opcao = OpcaoDecisao.APROVAR_COM_CONDICOES, condicoes = listOf("Aval dos sócios")),
                contraprova =
                    Contraprova(
                        teseOposta = "O capital de giro depende da carteira concentrada em dois clientes.",
                        argumentos = listOf("Concentração comercial acima de 60%"),
                        fatoNovo = "O maior cliente pediu extensão de prazo de 30 para 60 dias.",
                        geradaEm = 10L,
                    ),
                criadaEm = 1L,
                atualizadaEm = 10L,
            )
        val modelo = AnaliseViewModel(Analises(sessao), sessao)
        verificar {
            TelaContraprova(
                caso = caso,
                sessao = sessao,
                contraditor =
                    object : Contraditor {
                        override suspend fun gerar(
                            caso: Caso,
                            sessao: SessaoAnalise,
                        ): Contraprova = error("Não esperado")
                    },
                onSessao = {},
                onResposta = {},
                onInicio = {},
                modelo = modelo,
            )
        }
    }

    @Test fun resultadoAnalise200() {
        val sessao =
            SessaoAnalise(
                id = "s-res-200",
                casoId = caso.id,
                etapa = Etapa.RESULTADO,
                avaliacao =
                    Avaliacao(
                        criterios =
                            listOf(
                                NotaCriterio(
                                    Criterio.CAPACIDADE_PAGAMENTO,
                                    24,
                                    "Fluxo cobre parcela",
                                    "Boa leitura financeira.",
                                ),
                            ),
                        total = 80,
                        observado = listOf("Fato observado"),
                        inferencia = listOf("Inferência"),
                        desconhecido = listOf("Dado faltante"),
                        desfechosAlternativos = listOf("Cenário alternativo"),
                        avaliadaEm = 20L,
                    ),
                criadaEm = 1L,
                atualizadaEm = 20L,
            )
        val modelo = AnaliseViewModel(Analises(sessao), sessao)
        verificar {
            TelaResultado(
                caso = caso,
                sessao = sessao,
                avaliador =
                    object : Avaliador {
                        override suspend fun avaliar(
                            caso: Caso,
                            sessao: SessaoAnalise,
                        ): Avaliacao = error("Não esperado")
                    },
                onSessao = {},
                onConcluir = {},
                onDossie = {},
                modelo = modelo,
            )
        }
    }

    @Test fun resultadoConversa200() =
        verificar {
            val sessao =
                SessaoConversa(
                    id = "c-res-200",
                    casoId = caso.id,
                    persona =
                        PersonaCliente(
                            nome = "Carlos Mendes",
                            idade = 45,
                            cargo = "Sócio-diretor",
                            temperamento = "prudente",
                            estiloFala = "direto",
                            prioridades = listOf("prazo"),
                            irritaCom = listOf("vagueza"),
                            objecoes = listOf("juros"),
                            naoAceita = "garantia real",
                        ),
                    avaliacao =
                        AvaliacaoConversa(
                            criterios =
                                listOf(
                                    NotaCriterioConversa(
                                        criterioId = "objecoes",
                                        nota = 9,
                                        justificativa = "Firme e claro.",
                                        mensagens = emptyList(),
                                    ),
                                ),
                            total = 90,
                            resumo = "Conversa bem conduzida.",
                            comentarios = emptyList(),
                            avaliadaEm = 30L,
                        ),
                    criadaEm = 1L,
                    atualizadaEm = 30L,
                )
            TelaResultadoConversa(
                caso = caso,
                inicial = sessao,
                avaliador =
                    object : AvaliadorConversa {
                        override val criterios = emptyList<CriterioConversa>()

                        override suspend fun avaliar(
                            caso: Caso,
                            sessao: SessaoConversa,
                        ): AvaliacaoConversa = error("Não esperado")
                    },
                arquivo = Conversas,
                onSessao = {},
                onReplay = {},
                onVoltar = {},
            )
        }

    @Test fun persona200() =
        verificar {
            val sessao =
                SessaoConversa(
                    id = "c-per-200",
                    casoId = caso.id,
                    persona =
                        PersonaCliente(
                            nome = "Carlos Mendes",
                            idade = 45,
                            cargo = "Sócio-diretor",
                            temperamento = "prudente",
                            estiloFala = "direto",
                            prioridades = listOf("prazo", "fluxo"),
                            irritaCom = listOf("vagueza"),
                            objecoes = listOf("juros"),
                            naoAceita = "garantia real",
                        ),
                    criadaEm = 1L,
                    atualizadaEm = 10L,
                )
            TelaPersona(
                caso = caso,
                inicial = sessao,
                gerador =
                    object : GeradorPersona {
                        override suspend fun gerar(caso: Caso): PersonaCliente = error("Não esperado")
                    },
                arquivo = Conversas,
                onSessao = {},
                onComecar = {},
                onVoltar = {},
            )
        }

    @Test fun investigacao200() = verificar { Analise(Analises(sessao(Etapa.INVESTIGACAO))) }

    @Test fun hipoteses200() = verificar { Analise(Analises(sessao(Etapa.HIPOTESES))) }

    @Test fun decisao200() = verificar { Analise(Analises(sessao(Etapa.DECISAO))) }

    @Test fun conversa200() =
        verificar {
            val persona = PersonaCliente("Pessoa Fictícia", 40, "Direção", "calmo", "direto", listOf("prazo"), listOf("pressa"), listOf("taxa"), "nada")
            TelaConversa(caso, SessaoConversa("conversa-ficticia", caso.id, persona, criadaEm = 1, atualizadaEm = 1), ClienteNaoEsperado, Conversas, {}, {}, {})
        }

    @Test fun trocaDeTemaPreservaRascunhoERegistroConfirmado() {
        var modo by mutableStateOf(ModoTema.CLARO)
        val arquivo = Analises(sessao(Etapa.HIPOTESES))
        compose.setContent { Fonte200 { ContraprovaTema(modo) { Surface { Analise(arquivo) } } } }
        esperar("Hipóteses e contradições")
        compose.onNode(hasSetTextAction() and hasText("Anotação")).performScrollTo().performTextInput("Rascunho fictício")

        listOf(ModoTema.ESCURO, ModoTema.CLARO).forEach { novo ->
            compose.runOnIdle { modo = novo }
            compose.onNodeWithText("Rascunho fictício").performScrollTo().assertIsDisplayed()
            compose.onNodeWithText("Nota confirmada").performScrollTo().assertIsDisplayed()
        }
        assertEquals(sessao(Etapa.HIPOTESES), arquivo.sessao)
    }

    @Test fun recriacaoRestauraRascunhoENotaSemTrocarDeEmpresa() {
        val arquivo = Analises(sessao(Etapa.HIPOTESES))
        val restauracao = StateRestorationTester(compose)
        restauracao.setContent { ContraprovaTema(ModoTema.CLARO) { Analise(arquivo) } }
        esperar("Hipóteses e contradições")
        compose.onNode(hasSetTextAction() and hasText("Anotação")).performTextInput("Rascunho fictício")

        restauracao.emulateSavedInstanceStateRestore()

        esperar("Hipóteses e contradições")
        compose.onNodeWithText("Rascunho fictício").assertExists()
        compose.onNodeWithText("Nota confirmada").assertExists()
        assertEquals(caso.id, arquivo.sessao?.casoId)
    }

    private fun esperar(texto: String) = compose.waitUntil(10_000) { compose.onAllNodesWithText(texto).fetchSemanticsNodes().isNotEmpty() }

    /** shortcut: só cobre o que está composto; itens fora da janela de listas lazy ficam de fora. */
    private fun verificar(tela: @Composable () -> Unit) {
        compose.setContent { Fonte200 { ContraprovaTema(ModoTema.ESCURO) { Surface { tela() } } } }
        compose.waitForIdle()
        compose.waitUntil(10_000) { compose.onAllNodes(hasClickAction()).fetchSemanticsNodes().isNotEmpty() }
        val minimo = with(compose.density) { 48.dp.toPx() } - 1f
        val falhas = mutableListOf<String>()
        val total = compose.onAllNodes(hasClickAction()).fetchSemanticsNodes().size
        Log.i("M02", "$total ações clicáveis")
        repeat(total) { i ->
            val no = compose.onAllNodes(hasClickAction())[i]
            runCatching { no.performScrollTo() } // ações fixas não têm contêiner rolável
            val dados = no.fetchSemanticsNode()
            val nome = dados.config.toString().take(160)
            runCatching { no.assertIsDisplayed() }.onFailure { falhas += "inacessível: $nome" }
            val atual = no.fetchSemanticsNode()
            val alvo = atual.touchBoundsInRoot
            // O Compose expande o toque até 48 dp; o tamanho de layout menor fica só registrado para revisão visual.
            val layout = atual.size
            if (layout.width < minimo || layout.height < minimo) {
                Log.i("M02", "layout ${(layout.width / compose.density.density).toInt()}x${(layout.height / compose.density.density).toInt()} dp: $nome")
            }
            if (alvo.width < minimo || alvo.height < minimo) {
                val d = compose.density.density
                falhas += "alvo ${(alvo.width / d).toInt()}x${(alvo.height / d).toInt()} dp: $nome"
            }
        }
        assertTrue("$total ações verificadas\n" + falhas.joinToString("\n"), falhas.isEmpty())
    }

    /** Só a densidade da composição muda; a configuração do aparelho fica intacta. */
    @Composable
    private fun Fonte200(conteudo: @Composable () -> Unit) = CompositionLocalProvider(LocalDensity provides Density(LocalDensity.current.density, 2f), content = conteudo)

    @Composable
    private fun Inicio() = ConteinerPrincipalApp(Rota.INICIO, {}) { TelaInicio(progresso = Progresso, conectada = false) }

    @Composable
    private fun Analise(arquivo: ArquivoSessoes) =
        TelaAnalise(
            caso = caso,
            inicial = (arquivo as Analises).sessao!!,
            investigador =
                object : Investigador {
                    override suspend fun perguntar(
                        caso: Caso,
                        sessao: SessaoAnalise,
                        texto: String,
                    ) = error("Não esperado")

                    override fun sugestoes(
                        caso: Caso,
                        sessao: SessaoAnalise,
                    ) = listOf("Como está o fluxo de caixa?")
                },
            arquivo = arquivo,
            arquivoCasos = casosVazios,
            contraditor =
                object : Contraditor {
                    override suspend fun gerar(
                        caso: Caso,
                        sessao: SessaoAnalise,
                    ): Contraprova = error("Não esperado")
                },
            avaliador =
                object : Avaliador {
                    override suspend fun avaliar(
                        caso: Caso,
                        sessao: SessaoAnalise,
                    ): Avaliacao = error("Não esperado")
                },
            onDossie = {},
            onInicio = {},
        )

    private fun sessao(etapa: Etapa) =
        SessaoAnalise(
            "sessao-ficticia",
            caso.id,
            etapa = etapa,
            notas = listOf(Nota("nota-ficticia", TipoNota.HIPOTESE, "Nota confirmada", emptyList(), 1)),
            criadaEm = 1,
            atualizadaEm = 10,
        )

    private val caso =
        Caso(
            id = "caso-ficticio",
            empresa = Empresa("Armazém Aurora", "Aurora Comércio Ltda.", "Comércio", "SP", 2010, 5, "Caso totalmente fictício"),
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
            criadoEm = 1,
        )

    private class Analises(
        @Volatile var sessao: SessaoAnalise? = null,
    ) : ArquivoSessoes {
        override suspend fun salvar(sessao: SessaoAnalise) {
            this.sessao = sessao
        }

        override suspend fun buscar(id: String) = sessao?.takeIf { it.id == id }

        override suspend fun listar() = listOfNotNull(sessao)

        override suspend fun doCaso(casoId: String) = sessao?.takeIf { it.casoId == casoId }
    }

    private val casosVazios =
        object : ArquivoCasos {
            override suspend fun salvar(caso: Caso) = Unit

            override suspend fun buscar(id: String): Caso? = null

            override suspend fun listar(): List<Caso> = listOf(caso)

            override suspend fun marcarFraco(
                id: String,
                motivo: String,
                agora: Long,
            ) = Unit
        }

    private object Conversas : ArquivoConversas {
        override suspend fun salvar(sessao: SessaoConversa) = Unit

        override suspend fun buscar(id: String): SessaoConversa? = null

        override suspend fun listar(): List<SessaoConversa> = emptyList()

        override suspend fun doCaso(casoId: String): SessaoConversa? = null
    }

    private object ClienteNaoEsperado : ClienteVirtual {
        override val limiteFalas = 20

        override suspend fun responder(
            caso: Caso,
            sessao: SessaoConversa,
            textoGerente: String,
        ): TurnoCliente = error("Não esperado")
    }

    private object Repo : RepositorioConfig {
        override suspend fun carregar() = ConfigApp()

        override suspend fun salvar(c: ConfigApp) = Unit
    }

    private object ContaFalsa : Conta {
        override fun estado() = EstadoConta.DESCONECTADA

        override suspend fun definirChaveApi(chave: String) = Unit

        override suspend fun entrarComChatGpt(
            aguardarRetorno: suspend () -> Unit,
            abrirNavegador: (android.net.Uri) -> Unit,
        ) = Unit

        override suspend fun sair() = true

        override suspend fun credencialParaUso(): CredencialIa = error("Não esperado")
    }

    private object Progresso : ServicoProgresso {
        override suspend fun metricas(agora: Long) = MetricasD9(0, 3)

        override suspend fun revisoesPendentes(agora: Long): List<ItemRevisao> = emptyList()

        override suspend fun concluirRevisao(
            id: String,
            agora: Long,
        ) = Unit

        override suspend fun retencaoRevisoes() = RetencaoRevisao(0)

        override suspend fun registrarDiario(
            texto: String,
            pontoId: String?,
            agora: Long,
        ) = Unit

        override suspend fun diario(): List<EntradaDiario> = emptyList()

        override suspend fun aposAnalise(
            caso: Caso,
            sessao: SessaoAnalise,
        ): MapaPontosCegos = error("Não esperado")

        override suspend fun aposConversa(sessao: SessaoConversa) = Unit

        override suspend fun mapaDaSessao(
            sessaoId: String,
            sessaoAtualizadaEm: Long?,
        ): MapaPontosCegos? = null
    }
}
