package contraprova.conversa

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.width
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.height
import androidx.compose.ui.unit.width
import contraprova.caso.*
import kotlinx.coroutines.CompletableDeferred
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

class TelaConversaTest {
    @get:Rule val compose = createComposeRule()

    @Test fun enviaFalaEExibeRespostaDoClienteVirtualSimulado() {
        val arquivo = ArquivoEmMemoria()
        compose.setContent {
            TelaConversa(caso(), sessao(), ClienteSimulado(), arquivo, {}, {}, {})
        }
        compose.onNodeWithText("Sua fala").performTextInput("Como está o caixa?")
        compose.onNodeWithText("Enviar").performClick()
        compose.onNodeWithText("O caixa está estável.").assertIsDisplayed()
        compose.runOnIdle { assertEquals(2, arquivo.sessao?.mensagens?.size) }
    }

    @Test fun noLimiteDeFalasAAvaliacaoSoApareceDepoisDaRespostaPendente() {
        val resposta = CompletableDeferred<TurnoCliente>()
        val arquivo = ArquivoEmMemoria()
        compose.setContent {
            TelaConversa(
                caso(),
                sessao(),
                ClienteSuspenso(
                    limiteFalas = 1,
                    resposta = resposta,
                ),
                arquivo,
                {
                },
                {},
                {},
            )
        }
        compose.onNodeWithText("Sua fala").performTextInput("Como está o caixa?")
        compose.onNodeWithText("Enviar").performClick()

        compose.onNodeWithText("O cliente está respondendo…").assertIsDisplayed()
        compose.onNodeWithText("Ver avaliação").assertDoesNotExist()
        compose.onNodeWithText("Encerrar e avaliar").assertDoesNotExist()
        compose.runOnIdle { assertNull(arquivo.sessao) }

        resposta.complete(TurnoCliente("O caixa está estável.", emptyList(), "neutro"))
        compose.waitUntil(5_000) {
            compose.onAllNodesWithText("Ver avaliação").fetchSemanticsNodes().isNotEmpty()
        }
        compose.onNodeWithText("Ver avaliação").assertIsDisplayed()
        compose.runOnIdle { assertEquals(2, arquivo.sessao?.mensagens?.size) }
    }

    @Test fun cancelarDevolveOTextoEsemGravarNada() {
        val arquivo = ArquivoEmMemoria()
        compose.setContent {
            TelaConversa(
                caso(),
                sessao(),
                ClienteSuspenso(
                    limiteFalas = 12,
                    resposta = CompletableDeferred(),
                ),
                arquivo,
                {
                },
                {},
                {},
            )
        }
        compose.onNodeWithText("Sua fala").performTextInput("Como está o caixa?")
        compose.onNodeWithText("Enviar").performClick()
        compose.onNodeWithText("Cancelar").performClick()

        compose.waitUntil(5_000) {
            compose.onAllNodesWithText("Como está o caixa?").fetchSemanticsNodes().isNotEmpty()
        }
        compose.onNodeWithText("Sua fala").assertIsDisplayed()
        compose.onNodeWithText("Encerrar e avaliar").assertDoesNotExist()
        compose.runOnIdle { assertNull(arquivo.sessao) }
    }

    @Test fun conversaVaziaExibeCartaoDeAberturaSemVazarFatoOculto() {
        val casoComOculto =
            caso(
                fatosOcultos =
                    listOf(
                        FatoOculto("f1", "Segredo ainda não revelado", "gatilho", "alto"),
                    ),
            )
        compose.setContent {
            TelaConversa(casoComOculto, sessao(), ClienteSimulado(), ArquivoEmMemoria(), {}, {}, {})
        }
        compose.onNodeWithText("Abertura da reunião").assertIsDisplayed()
        compose.onNodeWithText("Fictícia").assertIsDisplayed()
        compose.onNodeWithText("caixa").assertIsDisplayed()
        compose.onNodeWithText("Segredo ainda não revelado").assertDoesNotExist()
    }

    @Test fun contextoAbreFolhaComDossieEPersonaEPreservaRascunho() {
        val casoComOculto =
            caso(
                fatosOcultos =
                    listOf(
                        FatoOculto("f1", "Segredo ainda não revelado", "gatilho", "alto"),
                    ),
            )
        compose.setContent {
            TelaConversa(casoComOculto, sessao(), ClienteSimulado(), ArquivoEmMemoria(), {}, {}, {})
        }
        compose.onNodeWithText("Sua fala").performTextInput("Rascunho importante")
        compose.onNodeWithText("Contexto").performClick()

        compose.onNodeWithText("Dossiê").assertIsDisplayed()
        compose.onNodeWithText("Persona").assertIsDisplayed()
        compose.onNodeWithText("Pedido").assertIsDisplayed()
        compose.onNodeWithText("Segredo ainda não revelado").assertDoesNotExist()

        compose.onNodeWithText("Persona").performClick()
        compose.onNodeWithText("40 anos · Sócia").assertIsDisplayed()
        compose.onNodeWithText("promessa").assertDoesNotExist()
    }

    @Test fun fatoReveladoApareceNaFaixaEExibeDescricaoAoTocar() {
        val fato = FatoOculto("f1", "Atraso de duas faturas da Rede Regional", "atraso", "alto")
        val sessaoComFato = sessao().copy(fatosRevelados = listOf("f1"))
        compose.setContent {
            TelaConversa(
                caso(
                    fatosOcultos = listOf(fato),
                ),
                sessaoComFato,
                ClienteSimulado(),
                ArquivoEmMemoria(),
                {
                },
                {},
                {},
            )
        }
        compose.onNodeWithText("Fatos (1)").assertIsDisplayed()
        compose.onNodeWithText("Atraso de duas faturas da Rede Regional").performClick()
        compose.onNodeWithText("Fato novo").assertIsDisplayed()
        compose.onNodeWithContentDescription("Fechar fato").performClick()
        compose.onNodeWithText("Fato novo").assertDoesNotExist()
    }

    @Test fun voltarNoCabecalhoDuranteCarregamentoCancelaSemSairDaTela() {
        var saiu = false
        compose.setContent {
            TelaConversa(
                caso(),
                sessao(),
                ClienteSuspenso(limiteFalas = 12, resposta = CompletableDeferred()),
                ArquivoEmMemoria(),
                {},
                {},
                { saiu = true },
            )
        }
        compose.onNodeWithText("Sua fala").performTextInput("Pergunta em andamento")
        compose.onNodeWithText("Enviar").performClick()
        compose.onNodeWithText("O cliente está respondendo…").assertIsDisplayed()

        compose.onNodeWithContentDescription("Voltar").performClick()
        compose.waitUntil(5_000) {
            compose.onAllNodesWithText("Pergunta em andamento").fetchSemanticsNodes().isNotEmpty()
        }
        compose.runOnIdle { assertFalse(saiu) }
    }

    @Test fun dicaAbreFolhaOfflineEPreencheSuaFalaSemEnviar() {
        val arquivo = ArquivoEmMemoria()
        val casoComOculto =
            caso(
                fatosOcultos =
                    listOf(
                        FatoOculto("f1", "Segredo trabalhista oculto", "gatilho trabalhista", "alto"),
                    ),
            )
        compose.setContent {
            TelaConversa(casoComOculto, sessao(), ClienteSimulado(), arquivo, {}, {}, {})
        }
        compose.onNodeWithText("Dica").performClick()
        compose.onNodeWithText("Dica do treinador").assertIsDisplayed()
        compose.onNodeWithText("Foco sugerido").assertIsDisplayed()
        compose.onNodeWithText("Sugestões rápidas (offline)").assertIsDisplayed()
        compose.onNodeWithText("Sugestão da IA").assertIsDisplayed()
        compose.onNodeWithText("Segredo trabalhista oculto").assertDoesNotExist()
    }

    @Test fun cabecalhoEmTelaEstreitaPreservaIdentidadeEBotoesDe48dp() {
        val casoBase = caso()
        val casoEstreito =
            casoBase.copy(
                empresa =
                    casoBase.empresa.copy(
                        nomeFantasia = "Caixa Certa Embalagens",
                        razaoSocial = "Caixa Certa Embalagens LTDA",
                    ),
            )
        val sessaoBase = sessao()
        val sessaoEstreita =
            sessaoBase.copy(
                persona =
                    sessaoBase.persona!!.copy(
                        nome = "Marcos Silveira",
                        temperamento = "cauteloso",
                    ),
                humor = "cauteloso",
            )
        val primeiraSugestao = TreinadorConversaLocal().gerar(casoEstreito, sessaoEstreita).sugestoes.first()
        compose.setContent {
            Box(modifier = Modifier.width(360.dp).fillMaxHeight()) {
                TelaConversa(casoEstreito, sessaoEstreita, ClienteSimulado(), ArquivoEmMemoria(), {}, {}, {})
            }
        }

        val nomeBounds = compose.onNodeWithText("Marcos Silveira").assertIsDisplayed().getUnclippedBoundsInRoot()
        val subtituloBounds =
            compose
                .onNodeWithText("Caixa Certa Embalagens · Cauteloso")
                .assertIsDisplayed()
                .getUnclippedBoundsInRoot()
        val dicaBounds = compose.onNodeWithText("Dica").assertIsDisplayed().getUnclippedBoundsInRoot()
        val contextoBounds = compose.onNodeWithText("Contexto").assertIsDisplayed().getUnclippedBoundsInRoot()

        assertTrue(
            "Nome da persona precisa de largura legível em 360dp (atual: ${nomeBounds.width})",
            nomeBounds.width >= 100.dp,
        )
        assertTrue(
            "Subtítulo empresa e humor precisa de largura legível em 360dp (atual: ${subtituloBounds.width})",
            subtituloBounds.width >= 120.dp,
        )
        assertTrue(
            "Botão Dica deve ter altura mínima de 48dp (atual: ${dicaBounds.height})",
            dicaBounds.height >= 48.dp,
        )
        assertTrue(
            "Botão Contexto deve ter altura mínima de 48dp (atual: ${contextoBounds.height})",
            contextoBounds.height >= 48.dp,
        )
        assertTrue(
            "Botões de ação devem ficar na segunda linha abaixo da identidade",
            dicaBounds.top >= subtituloBounds.bottom && contextoBounds.top >= subtituloBounds.bottom,
        )

        compose.onNodeWithText("Dica").performClick()
        compose.onNodeWithText("Dica do treinador").assertIsDisplayed()
        compose.onNodeWithText(primeiraSugestao).performClick()
        compose.waitUntil(5_000) {
            compose.onAllNodesWithText("Dica do treinador").fetchSemanticsNodes().isEmpty()
        }

        compose.onNodeWithText("Contexto").performClick()
        compose.onNodeWithText("Dossiê").assertIsDisplayed()
        compose.onNodeWithText("Persona").assertIsDisplayed()
    }

    private class ClienteSimulado : ClienteVirtual {
        override val limiteFalas = 12

        override suspend fun responder(
            caso: Caso,
            sessao: SessaoConversa,
            texto: String,
        ) = TurnoCliente("O caixa está estável.", emptyList(), "neutro")
    }

    private class ClienteSuspenso(
        override val limiteFalas: Int,
        private val resposta: CompletableDeferred<TurnoCliente>,
    ) : ClienteVirtual {
        override suspend fun responder(
            caso: Caso,
            sessao: SessaoConversa,
            texto: String,
        ): TurnoCliente = resposta.await()
    }

    private class ArquivoEmMemoria : ArquivoConversas {
        var sessao: SessaoConversa? = null

        override suspend fun salvar(sessao: SessaoConversa) {
            this.sessao = sessao
        }

        override suspend fun buscar(id: String) = sessao?.takeIf { it.id == id }

        override suspend fun listar() = listOfNotNull(sessao)

        override suspend fun doCaso(casoId: String) = sessao?.takeIf { it.casoId == casoId }
    }

    private fun sessao() =
        SessaoConversa(
            "sessao",
            "caso",
            PersonaCliente("Ana", 40, "Sócia", "prudente", "direta", emptyList(), emptyList(), emptyList(), "promessa"),
            criadaEm = 1,
            atualizadaEm = 1,
        )

    private fun caso(fatosOcultos: List<FatoOculto> = emptyList()) =
        Caso(
            "caso",
            Empresa(
                "Fictícia",
                "Fictícia LTDA",
                "serviços",
                "Cidade/BR",
                2000,
                5,
                "Empresa fictícia",
            ),
            Nivel.INICIANTE,
            false,
            Pedido(
                "capital",
                1000,
                12,
                "caixa",
                0,
            ),
            Dre("2025", 10000, 0, 10000, 5000, 2000, 3000, 0, 0, 3000),
            Balanco("2025", 1, 1, 2, 1, 0, 1, 2, 30, 20, 0),
            FluxoCaixa(
                "2025",
                3000,
                0,
                0,
            ),
            emptyList(),
            emptyList(),
            emptyList(),
            fatosOcultos,
            1,
        )
}
