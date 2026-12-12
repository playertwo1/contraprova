package contraprova.analise

import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextReplacement
import contraprova.caso.*
import contraprova.ia.ErroIa
import contraprova.ia.TipoErroIa
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Rule
import org.junit.Test
import java.util.concurrent.atomic.AtomicInteger
import java.util.concurrent.atomic.AtomicReference

class TelaAnaliseComposeTest {
    @get:Rule val compose = createComposeRule()

    @Test fun sessaoConcluidaSemAvaliacaoSeRecuperaEAbreMapaComUltimaVersaoSalva() {
        val salva = SessaoAnalise("sessao-ficticia", "caso-ficticio", etapa = Etapa.CONCLUIDA, criadaEm = 1, atualizadaEm = 10)
        val arquivo = ArquivoMemoria(salva)
        val recebidaNoMapa = AtomicReference<SessaoAnalise?>()
        val avaliadorFalso = object : Avaliador {
            override suspend fun avaliar(caso: Caso, sessao: SessaoAnalise) =
                Avaliacao(emptyList(), 76, listOf("Observação simulada"), listOf("Inferência simulada"), listOf("Dado desconhecido"), listOf("Desfecho alternativo"), 20)
        }

        compose.setContent {
            TelaAnalise(
                caso = casoFicticio(), inicial = salva,
                investigador = object : Investigador {
                    override suspend fun perguntar(caso: Caso, sessao: SessaoAnalise, texto: String) = error("Não esperado neste fluxo")
                    override fun sugestoes(caso: Caso, sessao: SessaoAnalise) = emptyList<String>()
                },
                arquivo = arquivo, arquivoCasos = CasosVazios,
                contraditor = object : Contraditor {
                    override suspend fun gerar(caso: Caso, sessao: SessaoAnalise): Contraprova = error("Não esperado neste fluxo")
                },
                avaliador = avaliadorFalso, onDossie = {}, onInicio = {},
                onMapaPontosCegos = { recebidaNoMapa.set(it) },
            )
        }

        compose.waitUntil(10_000) { arquivo.sessao?.avaliacao?.total == 76 }
        compose.onNodeWithText("76/100").assertIsDisplayed()
        compose.onNodeWithText("Ver pontos cegos").performClick()
        compose.waitUntil(10_000) { recebidaNoMapa.get() != null }

        val enviada = recebidaNoMapa.get()
        assertNotNull(enviada)
        assertEquals(76, enviada?.avaliacao?.total)
        assertEquals(Etapa.CONCLUIDA, enviada?.etapa)
        assertEquals(enviada, arquivo.sessao)
    }

    @Test fun falhaDaAvaliacaoNaoHabilitaConcluirEReabrirTentaDeNovo() {
        val salva = SessaoAnalise("sessao-ficticia", "caso-ficticio", etapa = Etapa.RESULTADO, criadaEm = 1, atualizadaEm = 10)
        val arquivo = ArquivoMemoria(salva)
        val chamadas = AtomicInteger()
        val voltasAoDossie = AtomicInteger()
        val aberta = mutableStateOf(true)
        val avaliadorComFalhaNaPrimeira = object : Avaliador {
            override suspend fun avaliar(caso: Caso, sessao: SessaoAnalise): Avaliacao {
                if (chamadas.incrementAndGet() == 1) throw ErroIa("Falha simulada da avaliação.", TipoErroIa.OUTRO)
                return Avaliacao(emptyList(), 76, listOf("Observação simulada"), listOf("Inferência simulada"), listOf("Dado desconhecido"), listOf("Desfecho alternativo"), 20)
            }
        }

        compose.setContent {
            if (aberta.value) TelaAnalise(
                caso = casoFicticio(), inicial = salva,
                investigador = investigadorNaoEsperado(), arquivo = arquivo, arquivoCasos = CasosVazios,
                contraditor = contraditorNaoEsperado(),
                avaliador = avaliadorComFalhaNaPrimeira,
                onDossie = { voltasAoDossie.incrementAndGet(); aberta.value = false },
                onInicio = {},
            )
        }

        compose.waitUntil(10_000) { chamadas.get() == 1 }
        compose.waitUntil(10_000) { compose.onAllNodesWithText("Falha simulada da avaliação.", substring = true).fetchSemanticsNodes().isNotEmpty() }
        compose.onNodeWithText("Concluir").assertDoesNotExist()
        compose.onNodeWithText("Ver pontos cegos").assertDoesNotExist()
        assertEquals(null, arquivo.sessao?.avaliacao)

        compose.onNodeWithText("← Voltar ao dossiê").performClick()
        assertEquals(1, voltasAoDossie.get())

        compose.runOnIdle { aberta.value = true }
        compose.waitUntil(10_000) { chamadas.get() == 2 }
        compose.waitUntil(10_000) { arquivo.sessao?.avaliacao?.total == 76 }
        compose.onNodeWithText("76/100").assertIsDisplayed()
        compose.onNodeWithText("Concluir").assertIsEnabled()
    }

    @Test fun cancelarEdicaoPreservaNotaOriginalEEditarESalvarSubstituiMesmoId() {
        val original = Nota("nota-ficticia-1", TipoNota.HIPOTESE, "Texto original", emptyList(), 1)
        val salva = SessaoAnalise("sessao-ficticia", "caso-ficticio", etapa = Etapa.HIPOTESES, notas = listOf(original), criadaEm = 1, atualizadaEm = 10)
        val arquivo = ArquivoMemoria(salva)

        compose.setContent {
            TelaAnalise(
                caso = casoFicticio(), inicial = salva,
                investigador = investigadorNaoEsperado(), arquivo = arquivo, arquivoCasos = CasosVazios,
                contraditor = contraditorNaoEsperado(),
                avaliador = avaliadorNaoEsperado(), onDossie = {}, onInicio = {},
            )
        }
        compose.waitUntil(10_000) { compose.onAllNodesWithText("Hipóteses e contradições").fetchSemanticsNodes().isNotEmpty() }

        // Cancelar: o texto original permanece e nada é gravado.
        compose.onNodeWithText("Editar").performClick()
        compose.onNodeWithText("Salvar alteração").assertIsDisplayed()
        compose.onNode(hasSetTextAction() and hasText("Texto original")).performTextReplacement("Texto descartado")
        compose.onNodeWithText("Cancelar edição").performClick()

        compose.onNodeWithText("Adicionar anotação").assertIsDisplayed()
        compose.onNodeWithText("Texto original").assertIsDisplayed()
        compose.onNodeWithText("Texto descartado").assertDoesNotExist()
        assertEquals(salva, arquivo.sessao)

        // Editar e salvar: substitui a nota mantendo o mesmo ID.
        compose.onNodeWithText("Editar").performClick()
        compose.onNode(hasSetTextAction() and hasText("Texto original")).performTextReplacement("Texto alterado")
        compose.onNodeWithText("Salvar alteração").performClick()
        compose.waitUntil(10_000) { arquivo.sessao?.notas?.firstOrNull()?.texto == "Texto alterado" }

        val notas = arquivo.sessao?.notas.orEmpty()
        assertEquals(1, notas.size)
        assertEquals("nota-ficticia-1", notas.single().id)
        assertEquals(TipoNota.HIPOTESE, notas.single().tipo)
        compose.onNodeWithText("Adicionar anotação").assertIsDisplayed()
        compose.onNodeWithText("Texto alterado").assertIsDisplayed()
    }

    private class ArquivoMemoria(inicial: SessaoAnalise) : ArquivoSessoes {
        @Volatile var sessao: SessaoAnalise? = inicial
        override suspend fun salvar(sessao: SessaoAnalise) { this.sessao = sessao }
        override suspend fun buscar(id: String): SessaoAnalise? = sessao?.takeIf { it.id == id }
        override suspend fun listar(): List<SessaoAnalise> = listOfNotNull(sessao)
        override suspend fun doCaso(casoId: String): SessaoAnalise? = sessao?.takeIf { it.casoId == casoId }
    }

    private object CasosVazios : ArquivoCasos {
        override suspend fun salvar(caso: Caso) = Unit
        override suspend fun buscar(id: String): Caso? = null
        override suspend fun listar(): List<Caso> = emptyList()
        override suspend fun marcarFraco(id: String, motivo: String, agora: Long) = Unit
    }

    private fun investigadorNaoEsperado() = object : Investigador {
        override suspend fun perguntar(caso: Caso, sessao: SessaoAnalise, texto: String) = error("Não esperado neste fluxo")
        override fun sugestoes(caso: Caso, sessao: SessaoAnalise) = emptyList<String>()
    }

    private fun contraditorNaoEsperado() = object : Contraditor {
        override suspend fun gerar(caso: Caso, sessao: SessaoAnalise): Contraprova = error("Não esperado neste fluxo")
    }

    private fun avaliadorNaoEsperado() = object : Avaliador {
        override suspend fun avaliar(caso: Caso, sessao: SessaoAnalise): Avaliacao = error("Não esperado neste fluxo")
    }

    private fun casoFicticio() = Caso(
        id = "caso-ficticio", empresa = Empresa("Armazém Aurora", "Aurora Comércio Ltda.", "Comércio", "SP", 2010, 5, "Caso totalmente fictício"),
        nivel = Nivel.INICIANTE, incomum = false, pedido = Pedido("Giro", 1000, 12, "Estoque", 0),
        dre = Dre("2026", 0, 0, 0, 0, 0, 0, 0, 0, 0),
        balanco = Balanco("2026", 0, 0, 0, 0, 0, 0, 0, 0, 0, 0),
        fluxo = FluxoCaixa("2026", 0, 0, 0), dividas = emptyList(), garantias = emptyList(),
        documentosFaltantes = emptyList(), fatosOcultos = emptyList(), criadoEm = 1,
    )
}
