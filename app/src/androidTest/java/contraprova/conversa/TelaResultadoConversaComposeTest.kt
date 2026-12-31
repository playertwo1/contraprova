package contraprova.conversa

import androidx.activity.ComponentActivity
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.junit4.StateRestorationTester
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTextInput
import contraprova.caso.Balanco
import contraprova.caso.Caso
import contraprova.caso.Dre
import contraprova.caso.Empresa
import contraprova.caso.FatoOculto
import contraprova.caso.FluxoCaixa
import contraprova.caso.Nivel
import contraprova.caso.Pedido
import contraprova.dados.ModoTema
import contraprova.ia.ErroIa
import contraprova.ia.TipoErroIa
import contraprova.ui.ContraprovaTema
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

/** Seções de desfecho, ponto forte e o que melhorar na tela de resultado. Dados fictícios. */
class TelaResultadoConversaComposeTest {
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()

    @Test
    fun mostraDesfechoPontoFortePorFalaEOQueMelhorarComFalaMotivoEReescrita() {
        val sessao = sessaoComComentarios(encerramento = "Cliente pediu para encerrar.")
        exibir(sessao)

        exibidoPrimeiro("Cliente pediu para encerrar.")
        exibido("Ponto forte")
        exibidoPrimeiro("“Qual o prazo que precisa?”")
        exibido("Pergunta objetiva.")
        exibido("O que melhorar")
        exibidoPrimeiro("“Vamos enviar os documentos amanhã.”")
        exibido("Faltou data para o envio.")
        exibido("Reescrita")
        exibido("Combinamos o envio até sexta?")
        compose.onNodeWithText("Elogio ao cliente.").assertDoesNotExist()
        compose.onNodeWithText("O traço é a nota que você se deu.").assertDoesNotExist()
    }

    @Test
    fun semDesfechoExplicitoMostraEncerradaPorVoce() {
        exibir(sessaoComComentarios(encerramento = null))

        exibidoPrimeiro("Encerrada por você")
    }

    @Test
    fun semComentariosDoTipoNaoMostraASecao() {
        val mensagens = mensagensFicticias()
        val avaliacao =
            AvaliacaoConversa(
                criterios = listOf(NotaCriterioConversa("clareza", 10, "Justificativa", listOf("g1"))),
                total = 10,
                resumo = "Resumo fictício",
                comentarios = listOf(ComentarioReplay("c1", TipoComentario.NEUTRO, "Cliente concordou.", null)),
                avaliadaEm = 1,
            )
        exibir(sessao(mensagens, encerramento = null, avaliacao = avaliacao))

        compose.onNodeWithText("Ponto forte").assertDoesNotExist()
        compose.onNodeWithText("O que melhorar").assertDoesNotExist()
    }

    @Test
    fun resumoComFalasMostraBaseadoEmNaOrdemDaConversa() {
        exibir(sessaoComResumo(listOf("c1", "g1")))

        exibido("Baseado em")
        exibido("Você: “Qual o prazo que precisa?”")
        exibido("Cliente: “Uns 40 dias.”")
        assertTrue(topo("Você: “Qual o prazo que precisa?”") < topo("Cliente: “Uns 40 dias.”"))
        compose.onNodeWithText("Este resumo não cita falas da conversa.").assertDoesNotExist()
    }

    @Test
    fun resumoSemFalasMostraAvisoEOmiteORotulo() {
        exibir(sessaoComResumo(emptyList()))

        exibido("Este resumo não cita falas da conversa.")
        compose.onNodeWithText("Baseado em").assertDoesNotExist()
    }

    @Test
    fun resumoSoComIdsInexistentesMostraAvisoSemFalas() {
        exibir(sessaoComResumo(listOf("nao-existe")))

        exibido("Este resumo não cita falas da conversa.")
        compose.onNodeWithText("Baseado em").assertDoesNotExist()
    }

    @Test
    fun mostraProporcaoRealDeFalaECriteriosComDe() {
        val sessao = sessaoComComentarios(encerramento = null)
        exibir(sessao)

        compose.onNodeWithContentDescription("Clareza: 10 de 15 pontos").assertIsDisplayed()
        compose
            .onNodeWithContentDescription(
                "Equilíbrio de fala: você falou 77%, Cliente falou 23%.",
            ).assertIsDisplayed()
    }

    @Test
    fun fichaCegaEscondeANotaDaIaAteOGerenteNotar() {
        val inicial = sessao(mensagensFicticias(), encerramento = null)
        val arquivo = ArquivoPorId(inicial)
        exibirComFicha(inicial, arquivo)

        compose.waitUntil("avaliação gravada") { arquivo.salva?.avaliacao != null }
        compose.onAllNodesWithContentDescription("Pontuação total: 72 de 100").assertCountEquals(0)
        compose.onNodeWithText("Faltam 6 critérios").assertIsNotEnabled()

        listOf("Descoberta e perguntas", "Escuta ativa", "Clareza", "Tratamento de objeções", "Ética e compliance", "Próximo passo").forEach {
            compose.onNodeWithContentDescription("Sua nota em $it").performScrollTo().performSemanticsAction(SemanticsActions.SetProgress) { mudar -> mudar(7f) }
        }
        compose.onNodeWithText("Ver a nota da IA").performClick()

        compose.waitUntil("nota da IA") {
            compose.onAllNodesWithContentDescription("Pontuação total: 72 de 100").fetchSemanticsNodes().isNotEmpty()
        }
        compose.waitUntil("comparação") { compose.onAllNodesWithText("Sua nota e a da IA").fetchSemanticsNodes().isNotEmpty() }
        exibido("Você 7, IA 10: IA 3 acima")
        assertEquals(
            6,
            arquivo.salva
                ?.calibracao
                ?.notas
                ?.size,
        )
        assertEquals(72, arquivo.salva?.avaliacao?.total)
    }

    @Test
    fun pularAFichaMostraANotaSemGuardarNada() {
        val inicial = sessao(mensagensFicticias(), encerramento = null)
        val arquivo = ArquivoPorId(inicial)
        exibirComFicha(inicial, arquivo)

        compose.onNodeWithText("Pular desta vez").performClick()

        compose.waitUntil("nota da IA") {
            compose.onAllNodesWithContentDescription("Pontuação total: 72 de 100").fetchSemanticsNodes().isNotEmpty()
        }
        assertNull(arquivo.salva?.calibracao)
        compose.waitUntil("pendência resolvida") { arquivo.salva?.fichaPendente == false }
    }

    @Test
    fun sairEVoltarComFichaPendenteNaoRevelaANota() {
        val pendente = sessaoComComentarios(encerramento = null).copy(fichaPendente = true)
        exibirComFicha(pendente, ArquivoPorId(pendente))

        compose.onNodeWithText("Sua nota primeiro").assertIsDisplayed()
        compose.onAllNodesWithContentDescription("Pontuação total: 10 de 100").assertCountEquals(0)
    }

    @Test
    fun falhaAoGuardarANotaMantemAFichaENaoRevelaAIa() {
        val inicial = sessaoComComentarios(encerramento = null).copy(fichaPendente = true)
        val arquivo =
            object : ArquivoConversas by ArquivoPorId(inicial) {
                override suspend fun salvar(sessao: SessaoConversa) = error("sem espaço")
            }
        exibirComFicha(inicial, arquivo)

        listOf("Descoberta e perguntas", "Escuta ativa", "Clareza", "Tratamento de objeções", "Ética e compliance", "Próximo passo").forEach {
            compose.onNodeWithContentDescription("Sua nota em $it").performScrollTo().performSemanticsAction(SemanticsActions.SetProgress) { mudar -> mudar(7f) }
        }
        compose.onNodeWithText("Ver a nota da IA").performClick()

        compose.waitUntil("aviso") { compose.onAllNodesWithText("Não foi possível guardar a sua nota.").fetchSemanticsNodes().isNotEmpty() }
        compose.onNodeWithText("Ver a nota da IA").assertIsDisplayed()
        compose.onAllNodesWithContentDescription("Pontuação total: 10 de 100").assertCountEquals(0)
    }

    @Test
    fun voltarComFichaPreenchidaPedeConfirmacao() {
        val pendente = sessaoComComentarios(encerramento = null).copy(fichaPendente = true)
        exibirComFicha(pendente, ArquivoPorId(pendente))
        compose.onNodeWithContentDescription("Sua nota em Clareza").performScrollTo().performSemanticsAction(SemanticsActions.SetProgress) { it(7f) }

        compose.onNodeWithContentDescription("Voltar").performClick()
        compose.onNodeWithText("Sair sem guardar suas notas?").assertIsDisplayed()
        compose.onNodeWithText("Continuar").performClick()

        compose.onNodeWithText("Faltam 5 critérios").assertIsDisplayed()
    }

    @Test
    fun conversaJaAvaliadaNaoPedeFicha() {
        exibirComFicha(sessaoComComentarios(encerramento = null), ArquivoPorId())
        compose.onNodeWithText("Sua nota primeiro").assertDoesNotExist()
        compose.onNodeWithContentDescription("Pontuação total: 10 de 100").assertIsDisplayed()
    }

    @Test
    fun notaParaAIaGuardaValorEComentario() {
        val inicial = sessaoComComentarios(encerramento = null)
        val arquivo = ArquivoPorId(inicial)
        exibirComFicha(inicial, arquivo)

        compose.onNodeWithText("Guardar minha nota").performScrollTo().assertIsNotEnabled()
        compose.onNodeWithContentDescription("O cliente pareceu uma pessoa de verdade? Nota 4 de 5").performScrollTo().performClick()
        compose.onNodeWithText("Comentário (opcional)").performScrollTo().performTextInput("Respondeu como gente")
        compose.onNodeWithText("Guardar minha nota").performScrollTo().performClick()

        compose.waitUntil("nota guardada") { arquivo.salva?.opiniaoIa != null }
        assertEquals(mapOf("cliente_real" to 4), arquivo.salva?.opiniaoIa?.notas)
        assertEquals("Respondeu como gente", arquivo.salva?.opiniaoIa?.comentario)
        compose.waitUntil("botão confirma") { compose.onAllNodesWithText("Nota guardada").fetchSemanticsNodes().isNotEmpty() }
    }

    private fun exibirComFicha(
        inicial: SessaoConversa,
        arquivo: ArquivoConversas,
    ) = compose.setContent {
        ContraprovaTema(ModoTema.CLARO) {
            TelaResultadoConversa(
                caso = caso(),
                inicial = inicial,
                avaliador = AvaliadorFixo(avaliacaoComTotal(72)),
                arquivo = arquivo,
                onSessao = {},
                onReplay = {},
                onVoltar = {},
                notaAntesDaIa = true,
            )
        }
    }

    @Test
    fun falhaDaPrimeiraAvaliacaoMostraErroSemNotaEBotaoTentarDeNovoSalvaUmaVez() {
        val avaliador = AvaliadorQueFalhaNaPrimeira(avaliacaoComTotal(72))
        val arquivo = ArquivoContando()
        compose.setContent {
            ContraprovaTema(ModoTema.CLARO) {
                TelaResultadoConversa(
                    caso = caso(),
                    inicial = sessao(mensagensFicticias(), encerramento = null),
                    avaliador = avaliador,
                    arquivo = arquivo,
                    onSessao = {},
                    onReplay = {},
                    onVoltar = {},
                )
            }
        }

        compose.waitUntil("painel de erro da avaliação") {
            compose.onAllNodesWithText("Tentar de novo").fetchSemanticsNodes().isNotEmpty()
        }
        compose.onNodeWithText("Não foi possível concluir").assertIsDisplayed()
        compose.onAllNodesWithContentDescription("Pontuação total: 72 de 100").assertCountEquals(0)
        assertEquals(1, avaliador.chamadas)
        assertEquals(0, arquivo.salvamentos)

        compose.onNodeWithText("Tentar de novo").performClick()

        compose.waitUntil("nota após tentar de novo") {
            compose.onAllNodesWithContentDescription("Pontuação total: 72 de 100").fetchSemanticsNodes().isNotEmpty()
        }
        compose.onAllNodesWithText("Não foi possível concluir").assertCountEquals(0)
        assertEquals(2, avaliador.chamadas)
        assertEquals(1, arquivo.salvamentos)
    }

    @Test
    fun cancelarSalvarNovasMensagensEReentrarAvaliaTodasAsMensagens() {
        val portaoPrimeira = CompletableDeferred<AvaliacaoConversa>()
        val sessoesAvaliadas = mutableListOf<SessaoConversa>()
        var chamadas = 0
        val avaliador =
            object : AvaliadorConversa {
                override val criterios =
                    listOf(CriterioConversa("clareza", "Clareza", "Explicou condições com clareza?", 15))

                override suspend fun avaliar(
                    caso: Caso,
                    sessao: SessaoConversa,
                ): AvaliacaoConversa {
                    chamadas++
                    sessoesAvaliadas += sessao
                    return if (chamadas == 1) portaoPrimeira.await() else avaliacaoComTotal(84)
                }
            }
        val inicial = sessao(mensagensFicticias(), encerramento = null).copy(id = "s-reentrada")
        val arquivo = ArquivoPorId(inicial)
        var mostrar by mutableStateOf(true)
        var sessaoAtual by mutableStateOf(inicial)

        compose.setContent {
            ContraprovaTema(ModoTema.CLARO) {
                if (mostrar) {
                    TelaResultadoConversa(
                        caso = caso(),
                        inicial = sessaoAtual,
                        avaliador = avaliador,
                        arquivo = arquivo,
                        onSessao = { sessaoAtual = it },
                        onReplay = {},
                        onVoltar = {},
                    )
                }
            }
        }

        compose.waitUntil("carregando avaliação") {
            compose.onAllNodesWithText("Cancelar").fetchSemanticsNodes().isNotEmpty()
        }
        compose.onNodeWithText("Cancelar").performClick()
        compose.waitUntil("avaliação cancelada") {
            compose.onAllNodesWithText("A avaliação foi cancelada.").fetchSemanticsNodes().isNotEmpty()
        }

        compose.runOnUiThread { mostrar = false }
        compose.waitForIdle()

        val comNovasMensagens =
            inicial.copy(
                mensagens =
                    inicial.mensagens +
                        listOf(
                            Mensagem("g3", Autor.GERENTE, "Qual o faturamento mensal?", 4),
                            Mensagem("c2", Autor.CLIENTE, "Em torno de 80 mil.", 5),
                        ),
                atualizadaEm = 50L,
            )
        runBlocking { arquivo.salvar(comNovasMensagens) }
        compose.runOnUiThread {
            sessaoAtual = comNovasMensagens
            mostrar = true
        }

        compose.waitUntil("nota após reentrada") {
            compose.onAllNodesWithContentDescription("Pontuação total: 84 de 100").fetchSemanticsNodes().isNotEmpty()
        }
        assertEquals(2, chamadas)
        assertEquals(5, sessoesAvaliadas.last().mensagens.size)
        assertEquals(5, arquivo.salva?.mensagens?.size)
        assertEquals(84, arquivo.salva?.avaliacao?.total)
    }

    @Test
    fun conclusaoDuranteRecriacaoEntregaSessaoAoReanexar() {
        val restauracao = StateRestorationTester(compose)
        val portao = CompletableDeferred<AvaliacaoConversa>()
        val avaliador =
            object : AvaliadorConversa {
                override val criterios =
                    listOf(CriterioConversa("clareza", "Clareza", "Explicou condições com clareza?", 15))

                override suspend fun avaliar(
                    caso: Caso,
                    sessao: SessaoConversa,
                ): AvaliacaoConversa = portao.await()
            }
        val inicial = sessao(mensagensFicticias(), encerramento = null).copy(id = "s-recriacao-callback")
        val arquivo = ArquivoPorId(inicial)
        val recebidas = mutableListOf<SessaoConversa>()

        restauracao.setContent {
            ContraprovaTema(ModoTema.CLARO) {
                TelaResultadoConversa(
                    caso = caso(),
                    inicial = inicial,
                    avaliador = avaliador,
                    arquivo = arquivo,
                    onSessao = { recebidas += it },
                    onReplay = {},
                    onVoltar = {},
                )
            }
        }

        compose.waitUntil("avaliacao em andamento") {
            compose.onAllNodesWithText("Avaliando a conversa…").fetchSemanticsNodes().isNotEmpty()
        }
        portao.complete(avaliacaoComTotal(90))
        restauracao.emulateSavedInstanceStateRestore()

        compose.waitUntil("nota apos recriacao") {
            compose.onAllNodesWithContentDescription("Pontuação total: 90 de 100").fetchSemanticsNodes().isNotEmpty()
        }
        compose.waitForIdle()
        assertEquals(1, recebidas.size)
        assertEquals(90, recebidas.single().avaliacao?.total)
    }

    private fun topo(texto: String): Float =
        compose
            .onNodeWithText(texto)
            .fetchSemanticsNode()
            .boundsInRoot.top

    private fun sessaoComResumo(resumoMensagens: List<String>): SessaoConversa {
        val avaliacao =
            AvaliacaoConversa(
                criterios = listOf(NotaCriterioConversa("clareza", 10, "Justificativa fictícia", listOf("g1"))),
                total = 10,
                resumo = "Resumo fictício",
                comentarios = emptyList(),
                avaliadaEm = 1,
                resumoMensagens = resumoMensagens,
            )
        return sessao(mensagensFicticias(), encerramento = null, avaliacao = avaliacao)
    }

    private fun exibido(texto: String) {
        compose.onNodeWithText(texto).performScrollTo().assertIsDisplayed()
    }

    private fun exibidoPrimeiro(texto: String) {
        val primeiro = compose.onAllNodesWithText(texto).onFirst()
        primeiro.performScrollTo()
        primeiro.assertIsDisplayed()
    }

    private fun exibir(sessao: SessaoConversa) {
        compose.setContent {
            ContraprovaTema(ModoTema.CLARO) {
                TelaResultadoConversa(
                    caso = caso(),
                    inicial = sessao,
                    avaliador = AvaliadorFixo(sessao.avaliacao!!),
                    arquivo = ArquivoEmMemoria(),
                    onSessao = {},
                    onReplay = {},
                    onVoltar = {},
                )
            }
        }
    }

    private fun sessaoComComentarios(encerramento: String?): SessaoConversa {
        val avaliacao =
            AvaliacaoConversa(
                criterios =
                    listOf(
                        NotaCriterioConversa("clareza", 10, "Justificativa fictícia", listOf("g1", "g2")),
                    ),
                total = 10,
                resumo = "Resumo fictício",
                comentarios =
                    listOf(
                        ComentarioReplay("g1", TipoComentario.PONTO_FORTE, "Pergunta objetiva.", ""),
                        ComentarioReplay("c1", TipoComentario.PONTO_FORTE, "Elogio ao cliente.", ""),
                        ComentarioReplay("g2", TipoComentario.PONTO_FRACO, "Faltou data para o envio.", "Combinamos o envio até sexta?"),
                        ComentarioReplay("c1", TipoComentario.NEUTRO, "Cliente respondeu.", ""),
                    ),
                avaliadaEm = 1,
            )
        return sessao(mensagensFicticias(), encerramento, avaliacao)
    }

    private fun mensagensFicticias() =
        listOf(
            Mensagem("g1", Autor.GERENTE, "Qual o prazo que precisa?", 1),
            Mensagem("c1", Autor.CLIENTE, "Uns 40 dias.", 2),
            Mensagem("g2", Autor.GERENTE, "Vamos enviar os documentos amanhã.", 3),
        )

    private fun sessao(
        mensagens: List<Mensagem>,
        encerramento: String?,
        avaliacao: AvaliacaoConversa? = null,
    ) = SessaoConversa(
        id = "s",
        casoId = "c",
        mensagens = mensagens,
        encerramento = encerramento,
        avaliacao = avaliacao,
        criadaEm = 1,
        atualizadaEm = 1,
    )

    private class AvaliadorFixo(
        private val avaliacao: AvaliacaoConversa,
    ) : AvaliadorConversa {
        override val criterios =
            listOf(CriterioConversa("clareza", "Clareza", "Explicou condições com clareza?", 15))

        override suspend fun avaliar(
            caso: Caso,
            sessao: SessaoConversa,
        ): AvaliacaoConversa = avaliacao
    }

    private fun avaliacaoComTotal(total: Int) =
        AvaliacaoConversa(
            criterios = listOf(NotaCriterioConversa("clareza", 10, "Justificativa fictícia", listOf("g1"))),
            total = total,
            resumo = "Resumo fictício",
            comentarios = emptyList(),
            avaliadaEm = 1,
        )

    private class AvaliadorQueFalhaNaPrimeira(
        private val avaliacao: AvaliacaoConversa,
    ) : AvaliadorConversa {
        var chamadas = 0
            private set

        override val criterios =
            listOf(CriterioConversa("clareza", "Clareza", "Explicou condições com clareza?", 15))

        override suspend fun avaliar(
            caso: Caso,
            sessao: SessaoConversa,
        ): AvaliacaoConversa {
            chamadas++
            if (chamadas == 1) throw ErroIa("Falha simulada na primeira chamada.", TipoErroIa.OUTRO)
            return avaliacao
        }
    }

    private class ArquivoContando : ArquivoConversas {
        var salvamentos = 0
            private set

        override suspend fun salvar(sessao: SessaoConversa) {
            salvamentos++
        }

        override suspend fun buscar(id: String): SessaoConversa? = null

        override suspend fun listar(): List<SessaoConversa> = emptyList()

        override suspend fun doCaso(casoId: String): SessaoConversa? = null
    }

    private class ArquivoEmMemoria : ArquivoConversas {
        override suspend fun salvar(sessao: SessaoConversa) {}

        override suspend fun buscar(id: String): SessaoConversa? = null

        override suspend fun listar(): List<SessaoConversa> = emptyList()

        override suspend fun doCaso(casoId: String): SessaoConversa? = null
    }

    private class ArquivoPorId(
        inicial: SessaoConversa? = null,
    ) : ArquivoConversas {
        var salva: SessaoConversa? = inicial
            private set

        override suspend fun salvar(sessao: SessaoConversa) {
            salva = sessao
        }

        override suspend fun buscar(id: String): SessaoConversa? = salva?.takeIf { it.id == id }

        override suspend fun listar(): List<SessaoConversa> = listOfNotNull(salva)

        override suspend fun doCaso(casoId: String): SessaoConversa? = salva?.takeIf { it.casoId == casoId }
    }

    private fun caso() =
        Caso(
            "c",
            Empresa("Fictícia", "Fictícia LTDA", "serviços", "Cidade/BR", 2000, 5, "Negócio fictício"),
            Nivel.INICIANTE,
            false,
            Pedido("capital", 1000, 12, "caixa", 0),
            Dre("2025", 10000, 0, 10000, 5000, 2000, 3000, 0, 0, 3000),
            Balanco("2025", 1, 1, 2, 1, 0, 1, 2, 30, 20, 0),
            FluxoCaixa("2025", 3000, 0, 0),
            emptyList(),
            emptyList(),
            emptyList(),
            listOf(FatoOculto("f1", "Reinvestiu dividendos", "destinação do lucro", "alto")),
            1,
        )
}
