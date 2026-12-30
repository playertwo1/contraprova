package contraprova.analise

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.width
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isHeading
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.unit.dp
import contraprova.caso.ArquivoCasos
import contraprova.caso.Balanco
import contraprova.caso.Caso
import contraprova.caso.Dre
import contraprova.caso.Empresa
import contraprova.caso.FluxoCaixa
import contraprova.caso.Nivel
import contraprova.caso.Pedido
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import java.util.concurrent.atomic.AtomicReference

class FormularioDecisaoComposeTest {
    @get:Rule val compose = createComposeRule()

    private fun ehRadioButton(): SemanticsMatcher = SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.RadioButton)

    @Test fun telaAnaliseDecisaoPermiteTocarRotuloRadioExibeValidacaoInlineECondicaoLonga() {
        val salva =
            SessaoAnalise(
                id = "sessao-decisao",
                casoId = "caso-ficticio",
                etapa = Etapa.DECISAO,
                decisao = Decisao(confianca = 80),
                criadaEm = 1,
                atualizadaEm = 10,
            )
        val arquivo = ArquivoMemoria(salva)
        val caso = casoFicticio(documentosFaltantes = listOf("Extrato bancário", "Balancete"))

        compose.setContent {
            Box(Modifier.width(320.dp).fillMaxHeight().testTag("conteiner")) {
                TelaAnalise(
                    caso = caso,
                    inicial = salva,
                    investigador = investigadorNaoEsperado(),
                    arquivo = arquivo,
                    arquivoCasos = CasosVazios,
                    contraditor = contraditorNaoEsperado(),
                    avaliador = avaliadorNaoEsperado(),
                    onDossie = {},
                    onInicio = {},
                )
            }
        }

        compose.waitUntil(10_000) {
            compose.onAllNodesWithText("Decisão").fetchSemanticsNodes().isNotEmpty()
        }

        // Validação inline visível enquanto o botão de concluir está desabilitado.
        compose
            .onNodeWithText(
                "Escolha uma opção de decisão.",
            ).performScrollTo()
            .assertIsDisplayed()
        compose
            .onNodeWithText(
                "A justificativa deve ter ao menos 30 caracteres.",
            ).performScrollTo()
            .assertIsDisplayed()
        compose
            .onNodeWithText(
                "Confiança alta com 2 documentos faltando?",
            ).performScrollTo()
            .assertIsDisplayed()
        compose.onNodeWithText("Concluir decisão").performScrollTo().assertIsNotEnabled()

        // Slider de confiança expõe descrição para TalkBack.
        compose
            .onNode(hasContentDescription("Confiança, 80 por cento"))
            .performScrollTo()
            .assertIsDisplayed()

        // Tocar no rótulo seleciona a opção e expõe Role.RadioButton.
        compose
            .onNode(ehRadioButton() and hasText("Aprovar com condições"))
            .performScrollTo()
            .performClick()
            .assertIsSelected()
        compose
            .onNodeWithText(
                "Informe ao menos uma condição.",
            ).performScrollTo()
            .assertIsDisplayed()

        // Condição longa quebra linha sem empurrar o botão "Remover" para fora do contêiner.
        val condicaoLonga = "Apresentar balancete assinado e contrato de garantia real cobrindo integralmente a operação"
        compose
            .onNode(hasSetTextAction() and hasText("Condição"))
            .performScrollTo()
            .performTextInput(condicaoLonga)
        compose.onNodeWithText("Adicionar condição").performScrollTo().performClick()

        // O teclado abre depois da digitação e encolhe a tela: rola de novo até ela assentar.
        compose.waitUntil(5_000) {
            runCatching { compose.onNodeWithText("Remover").performScrollTo().assertIsDisplayed() }.isSuccess
        }
        val conteinerBounds = compose.onNodeWithTag("conteiner").getUnclippedBoundsInRoot()
        val removerNode = compose.onNodeWithText("Remover")
        val removerBounds = removerNode.getUnclippedBoundsInRoot()
        assertTrue(
            "Botão Remover deve permanecer dentro da largura do contêiner",
            removerBounds.right <= conteinerBounds.right + 1.dp,
        )

        // Remoção limpa a condição e reexibe a validação.
        removerNode.performScrollTo().performClick()
        compose.waitUntil(5_000) {
            compose.onAllNodesWithText("• $condicaoLonga").fetchSemanticsNodes().isEmpty()
        }
        compose.onNodeWithText("• $condicaoLonga").assertDoesNotExist()
        compose
            .onNodeWithText(
                "Informe ao menos uma condição.",
            ).performScrollTo()
            .assertIsDisplayed()

        // Preenchendo todos os requisitos, as mensagens de erro somem e o botão habilita.
        compose
            .onNode(hasSetTextAction() and hasText("Condição"))
            .performScrollTo()
            .performTextInput("Garantia real registrada")
        compose.onNodeWithText("Adicionar condição").performScrollTo().performClick()
        compose
            .onNode(hasSetTextAction() and hasText("Justificativa (mínimo 30 caracteres)"))
            .performScrollTo()
            .performTextInput(
                "Receita recorrente comprovada com margem suficiente para o prazo solicitado.",
            )

        compose.onNodeWithText("Escolha uma opção de decisão.").assertDoesNotExist()
        compose.onNodeWithText("Informe ao menos uma condição.").assertDoesNotExist()
        compose
            .onNodeWithText(
                "A justificativa deve ter ao menos 30 caracteres.",
            ).assertDoesNotExist()
        compose.onNodeWithText("Concluir decisão").performScrollTo().assertIsEnabled()
    }

    @Test fun telaContraprovaExibeSemanticaTalkBackPermiteTocarRotuloERemoverCondicoes() {
        val contraprova =
            Contraprova(
                teseOposta = "O capital de giro está pressionado pela concentração de clientes.",
                argumentos = listOf("Dois clientes representam metade do faturamento."),
                fatoNovo = "Um cliente relevante pediu prazo adicional de 60 dias.",
                geradaEm = 5,
            )
        val sessao =
            SessaoAnalise(
                id = "sessao-contraprova",
                casoId = "caso-ficticio",
                etapa = Etapa.CONTRAPROVA,
                decisao =
                    Decisao(
                        opcao = OpcaoDecisao.APROVAR_COM_CONDICOES,
                        justificativa = "Justificativa inicial detalhada com mais de trinta caracteres.",
                        condicoes = listOf("Garantia herdada do passo anterior"),
                        confianca = 65,
                    ),
                contraprova = contraprova,
                criadaEm = 1,
                atualizadaEm = 10,
            )
        val respostaRecebida = AtomicReference<SessaoAnalise?>()
        val modelo = AnaliseViewModel(ArquivoMemoria(sessao), sessao)

        compose.setContent {
            // Sem o recuo do teclado: a animação dele move os botões entre o toque e a soltura.
            Box(Modifier.consumeWindowInsets(WindowInsets.ime)) {
                TelaContraprova(
                    caso = casoFicticio(),
                    sessao = sessao,
                    contraditor = contraditorNaoEsperado(),
                    onSessao = {},
                    onResposta = { respostaRecebida.set(it) },
                    onInicio = {},
                    modelo = modelo,
                )
            }
        }

        // Semântica de cabeçalhos e barra de progresso para TalkBack.
        compose
            .onNode(
                hasContentDescription("Progresso da análise: 80 por cento"),
            ).assertIsDisplayed()
        compose.onNode(isHeading() and hasText(contraprova.teseOposta)).assertIsDisplayed()
        compose.onNodeWithText("Responder").performClick()
        compose
            .onNode(
                isHeading() and hasText("Como você responde?"),
            ).performScrollTo()
            .assertIsDisplayed()

        // Entra em revisão e verifica heading, slider, radio e remoção de condição herdada.
        compose.onNodeWithText("Reviso").performScrollTo().performClick()
        compose
            .onNode(
                isHeading() and hasText("Nova decisão"),
            ).performScrollTo()
            .assertIsDisplayed()
        compose
            .onNode(
                ehRadioButton() and hasText("Aprovar com condições"),
            ).performScrollTo()
            .assertIsSelected()
        compose
            .onNode(
                hasContentDescription("Confiança, 65 por cento"),
            ).performScrollTo()
            .assertIsDisplayed()

        // Remove a condição herdada e adiciona uma nova condição.
        compose
            .onNodeWithText(
                "• Garantia herdada do passo anterior",
            ).performScrollTo()
            .assertIsDisplayed()
        compose.onNodeWithText("Remover").performScrollTo().performClick()
        compose.onNodeWithText("• Garantia herdada do passo anterior").assertDoesNotExist()
        compose
            .onNodeWithText(
                "Informe ao menos uma condição.",
            ).performScrollTo()
            .assertIsDisplayed()

        compose
            .onNode(hasSetTextAction() and hasText("Nova condição"))
            .performScrollTo()
            .performTextInput("Limitar prazo para 6 meses")
        compose.onNodeWithText("Adicionar condição").performScrollTo().performClick()
        compose
            .onNodeWithText(
                "• Limitar prazo para 6 meses",
            ).assertExists("condição não foi adicionada")
        compose.onNodeWithText("• Limitar prazo para 6 meses").performScrollTo().assertIsDisplayed()

        // Também permite trocar opção tocando no rótulo do radio.
        compose
            .onNode(ehRadioButton() and hasText("Negar"))
            .performScrollTo()
            .performClick()
            .assertIsSelected()

        compose
            .onNode(hasSetTextAction() and hasText("Seu argumento (mínimo 30 caracteres)"))
            .performScrollTo()
            .performTextInput(
                "O novo atraso do cliente principal eleva demais o risco de caixa imediato.",
            )

        compose
            .onNodeWithText("Enviar resposta")
            .performScrollTo()
            .assertIsEnabled()
            .performClick()
        assertEquals(
            OpcaoDecisao.NEGAR,
            respostaRecebida
                .get()
                ?.resposta
                ?.novaDecisao
                ?.opcao,
        )
    }

    @Test fun bannerErroEmpilhaAcimaDaTelaResultadoSemSobreposicao() {
        val salva =
            SessaoAnalise(
                id = "sessao-resultado-erro",
                casoId = "caso-ficticio",
                etapa = Etapa.RESULTADO,
                avaliacao =
                    Avaliacao(
                        criterios = emptyList(),
                        total = 82,
                        observado = listOf("Observação fictícia"),
                        inferencia = listOf("Inferência fictícia"),
                        desconhecido = listOf("Dado desconhecido"),
                        desfechosAlternativos = listOf("Desfecho alternativo"),
                        avaliadaEm = 20,
                    ),
                criadaEm = 1,
                atualizadaEm = 10,
            )
        val textoTecnico = "Falha ao recuperar a análise salva no dispositivo."
        val mensagemErro = "Não foi possível recuperar a análise."
        val arquivoComErroNaLeitura =
            object : ArquivoSessoes {
                override suspend fun salvar(sessao: SessaoAnalise) = Unit

                override suspend fun buscar(id: String): SessaoAnalise? = throw IllegalStateException(textoTecnico)

                override suspend fun listar(): List<SessaoAnalise> = emptyList()

                override suspend fun doCaso(casoId: String): SessaoAnalise? = null
            }

        compose.setContent {
            // Simula ConteinerPrincipalApp hospedando TelaAnalise dentro de um Box.
            Box(Modifier.fillMaxSize()) {
                TelaAnalise(
                    caso = casoFicticio(),
                    inicial = salva,
                    investigador = investigadorNaoEsperado(),
                    arquivo = arquivoComErroNaLeitura,
                    arquivoCasos = CasosVazios,
                    contraditor = contraditorNaoEsperado(),
                    avaliador = avaliadorNaoEsperado(),
                    onDossie = {},
                    onInicio = {},
                )
            }
        }

        compose.waitUntil(10_000) {
            compose.onAllNodesWithText(mensagemErro).fetchSemanticsNodes().isNotEmpty()
        }
        assertTrue(
            "O texto técnico da exceção não pode aparecer para o usuário",
            compose.onAllNodesWithText(textoTecnico).fetchSemanticsNodes().isEmpty(),
        )

        val erroBounds =
            compose
                .onNodeWithText(
                    mensagemErro,
                ).assertIsDisplayed()
                .getUnclippedBoundsInRoot()
        val botaoErroBounds =
            compose
                .onNodeWithText(
                    "Tentar recuperar",
                ).assertIsDisplayed()
                .getUnclippedBoundsInRoot()
        val voltarResultadoBounds =
            compose
                .onNodeWithText(
                    "Resultado da análise",
                ).assertIsDisplayed()
                .getUnclippedBoundsInRoot()

        assertTrue(
            "O banner de erro deve ficar acima de TelaResultado sem sobrepor o topo",
            erroBounds.bottom <= voltarResultadoBounds.top &&
                botaoErroBounds.bottom <= voltarResultadoBounds.top,
        )
    }

    @Test fun bannerErroEmEtapaAtivaQuebraTextoSemEsconderBotaoTentarSalvar() {
        val salva =
            SessaoAnalise(
                id = "sessao-erro-salvar",
                casoId = "caso-ficticio",
                etapa = Etapa.DECISAO,
                criadaEm = 1,
                atualizadaEm = 10,
            )
        val textoTecnico = "Não foi possível salvar a sessão de análise porque o armazenamento local recusou a gravação."
        val mensagemErroLonga = "Não foi possível salvar a análise."
        val arquivoComErroAoSalvar =
            object : ArquivoSessoes {
                override suspend fun salvar(sessao: SessaoAnalise): Unit = throw IllegalStateException(textoTecnico)

                override suspend fun buscar(id: String): SessaoAnalise? = salva

                override suspend fun listar(): List<SessaoAnalise> = listOf(salva)

                override suspend fun doCaso(casoId: String): SessaoAnalise? = salva
            }

        compose.setContent {
            Box(Modifier.width(300.dp).fillMaxHeight().testTag("conteiner-estreito")) {
                TelaAnalise(
                    caso = casoFicticio(),
                    inicial = salva,
                    investigador = investigadorNaoEsperado(),
                    arquivo = arquivoComErroAoSalvar,
                    arquivoCasos = CasosVazios,
                    contraditor = contraditorNaoEsperado(),
                    avaliador = avaliadorNaoEsperado(),
                    onDossie = {},
                    onInicio = {},
                )
            }
        }

        compose.waitUntil(10_000) {
            compose.onAllNodesWithText("Decisão").fetchSemanticsNodes().isNotEmpty()
        }

        compose.onNode(ehRadioButton() and hasText("Aprovar")).performClick()
        compose.waitUntil(10_000) {
            compose.onAllNodesWithText(mensagemErroLonga).fetchSemanticsNodes().isNotEmpty()
        }

        compose.onNodeWithText(mensagemErroLonga).assertIsDisplayed()
        assertTrue(
            "O texto técnico da exceção não pode aparecer para o usuário",
            compose.onAllNodesWithText(textoTecnico).fetchSemanticsNodes().isEmpty(),
        )
        val conteinerBounds = compose.onNodeWithTag("conteiner-estreito").getUnclippedBoundsInRoot()
        val tentarSalvarBounds =
            compose
                .onNodeWithText(
                    "Tentar salvar",
                ).assertIsDisplayed()
                .getUnclippedBoundsInRoot()

        assertTrue(
            "Botão Tentar salvar deve permanecer visível dentro da largura do contêiner",
            tentarSalvarBounds.right <= conteinerBounds.right + 1.dp,
        )
    }

    private class ArquivoMemoria(
        inicial: SessaoAnalise,
    ) : ArquivoSessoes {
        @Volatile var sessao: SessaoAnalise? = inicial

        override suspend fun salvar(sessao: SessaoAnalise) {
            this.sessao = sessao
        }

        override suspend fun buscar(id: String): SessaoAnalise? = sessao?.takeIf { it.id == id }

        override suspend fun listar(): List<SessaoAnalise> = listOfNotNull(sessao)

        override suspend fun doCaso(casoId: String): SessaoAnalise? =
            sessao?.takeIf {
                it.casoId ==
                    casoId
            }
    }

    private object CasosVazios : ArquivoCasos {
        override suspend fun salvar(caso: Caso) = Unit

        override suspend fun buscar(id: String): Caso? = null

        override suspend fun listar(): List<Caso> = emptyList()

        override suspend fun marcarFraco(
            id: String,
            motivo: String,
            agora: Long,
        ) = Unit
    }

    private fun investigadorNaoEsperado() =
        object : Investigador {
            override suspend fun perguntar(
                caso: Caso,
                sessao: SessaoAnalise,
                texto: String,
            ) = error("Não esperado neste fluxo")

            override fun sugestoes(
                caso: Caso,
                sessao: SessaoAnalise,
            ) = emptyList<String>()
        }

    private fun contraditorNaoEsperado() =
        object : Contraditor {
            override suspend fun gerar(
                caso: Caso,
                sessao: SessaoAnalise,
            ): Contraprova = error("Não esperado neste fluxo")
        }

    private fun avaliadorNaoEsperado() =
        object : Avaliador {
            override suspend fun avaliar(
                caso: Caso,
                sessao: SessaoAnalise,
            ): Avaliacao = error("Não esperado neste fluxo")
        }

    private fun casoFicticio(documentosFaltantes: List<String> = emptyList()) =
        Caso(
            id = "caso-ficticio",
            empresa =
                Empresa(
                    "Armazém Aurora",
                    "Aurora Comércio Ltda.",
                    "Comércio",
                    "SP",
                    2010,
                    5,
                    "Caso totalmente fictício",
                ),
            nivel = Nivel.INICIANTE,
            incomum = false,
            pedido = Pedido("Giro", 1000, 12, "Estoque", 0),
            dre = Dre("2026", 0, 0, 0, 0, 0, 0, 0, 0, 0),
            balanco = Balanco("2026", 0, 0, 0, 0, 0, 0, 0, 0, 0, 0),
            fluxo = FluxoCaixa("2026", 0, 0, 0),
            dividas = emptyList(),
            garantias = emptyList(),
            documentosFaltantes = documentosFaltantes,
            fatosOcultos = emptyList(),
            criadoEm = 1,
        )
}
