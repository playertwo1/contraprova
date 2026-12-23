package contraprova.progresso

import androidx.activity.ComponentActivity
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import contraprova.analise.SessaoAnalise
import contraprova.caso.Caso
import contraprova.conversa.SessaoConversa
import contraprova.dados.ModoTema
import contraprova.ui.ContraprovaTema
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import java.time.ZoneId

/** B3 na tela: início explícito com confirmação e ciclos anteriores sob demanda. */
class InicioCicloComposeTest {
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()

    private fun abrir(progresso: ServicoProgresso) {
        compose.setContent {
            ContraprovaTema(ModoTema.CLARO) {
                TelaProgresso(progresso = progresso, voltar = {}, abrirDiario = {})
            }
        }
        esperar("Iniciar quatro semanas")
    }

    private fun esperar(texto: String) =
        compose.waitUntil(5_000) {
            compose.onAllNodesWithText(texto, substring = true).fetchSemanticsNodes().isNotEmpty()
        }

    @Test
    fun cancelarNaoIniciaEConfirmarIniciaUmaVez() {
        val progresso = Ficticio()
        abrir(progresso)

        compose.onNodeWithText("Iniciar quatro semanas").performScrollTo().performClick()
        compose
            .onNodeWithText(
                "Sessões já concluídas hoje entram no ciclo",
                substring = true,
            ).assertIsDisplayed()
        compose.onNodeWithText("Cancelar").performClick()
        compose.waitForIdle()
        assertEquals(0, progresso.inicios)

        compose.onNodeWithText("Iniciar quatro semanas").performScrollTo().performClick()
        compose.onNodeWithText("Confirmar").performClick()
        esperar("Ciclo de 4 semanas")

        assertEquals(1, progresso.inicios)
        compose.onNodeWithText("Iniciar quatro semanas").assertDoesNotExist()
    }

    @Test
    fun erroAoGravarPermiteRepetir() {
        val progresso = Ficticio(falhas = 1)
        abrir(progresso)

        compose.onNodeWithText("Iniciar quatro semanas").performScrollTo().performClick()
        compose.onNodeWithText("Confirmar").performClick()
        esperar("Não foi possível iniciar o ciclo")
        compose.onNodeWithText("Tentar de novo").performScrollTo().performClick()
        esperar("Ciclo de 4 semanas")

        assertEquals(2, progresso.inicios)
    }

    @Test
    fun ciclosAnterioresAparecemSoQuandoPedidos() {
        val progresso = Ficticio()
        abrir(progresso)
        assertEquals(0, progresso.consultasAnteriores)

        compose.onNodeWithText("Ver ciclos anteriores").performScrollTo().performClick()
        esperar("Automático de versão anterior")

        assertEquals(1, progresso.consultasAnteriores)
        compose
            .onNodeWithText(
                "Automático de versão anterior",
                substring = true,
            ).performScrollTo()
            .assertIsDisplayed()
        compose.onNodeWithText("Ocultar ciclos anteriores").performScrollTo().performClick()
        compose
            .onNodeWithText(
                "Automático de versão anterior",
                substring = true,
            ).assertDoesNotExist()
    }

    private class Ficticio(
        private var falhas: Int = 0,
    ) : ServicoProgresso {
        private val zona = ZoneId.systemDefault()
        private var atual: CicloProgresso? = null
        var inicios = 0
        var consultasAnteriores = 0

        private fun calcular(
            ciclo: CicloProgresso,
            agora: Long,
        ) = metricasD9(
            emptyList(),
            emptyList(),
            emptyList(),
            emptyList(),
            agora,
            zona,
            emptyMap(),
            ciclo,
        ).ciclo!!

        override suspend fun metricas(agora: Long) =
            MetricasD9(
                0,
                3,
                atual?.let {
                    calcular(it, agora)
                },
            )

        override suspend fun iniciarCiclo(agora: Long): CicloProgresso {
            inicios++
            if (falhas-- > 0) error("falha fictícia de gravação")
            return novoCiclo(agora, zona).copy(iniciadoPeloUsuario = true).also { atual = it }
        }

        override suspend fun ciclosAnteriores(agora: Long): List<MetricasCiclo> {
            consultasAnteriores++
            return listOf(calcular(novoCiclo(agora - 60L * 24 * 60 * 60 * 1000, zona), agora))
        }

        override suspend fun revisoesPendentes(agora: Long): List<ItemRevisao> = emptyList()

        override suspend fun concluirRevisao(
            id: String,
            agora: Long,
        ) = Unit

        override suspend fun registrarDiario(
            texto: String,
            pontoId: String?,
            agora: Long,
        ) = Unit

        override suspend fun diario(): List<EntradaDiario> = emptyList()

        override suspend fun aposAnalise(
            caso: Caso,
            sessao: SessaoAnalise,
        ): MapaPontosCegos = error("não usado")

        override suspend fun aposConversa(sessao: SessaoConversa) = Unit

        override suspend fun mapaDaSessao(
            sessaoId: String,
            sessaoAtualizadaEm: Long?,
        ): MapaPontosCegos? = null
    }
}
