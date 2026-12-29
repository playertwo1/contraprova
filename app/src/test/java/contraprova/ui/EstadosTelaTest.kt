package contraprova.ui

import contraprova.dados.RegistroFalhas
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class EstadosTelaTest {
    @Test
    fun `executarEstadoTela retorna Sucesso com os dados carregados`() =
        runTest {
            val resultado = executarEstadoTela("Falha padrão") { 42 }
            assertEquals(EstadoTela.Sucesso(42), resultado)
        }

    @Test
    fun `executarEstadoTela converte excecao generica em Erro com mensagem padrao`() =
        runTest {
            val resultado =
                executarEstadoTela("Falha padrão") {
                    throw IllegalStateException("Banco local indisponível")
                }
            assertEquals(
                EstadoTela.Erro(
                    mensagem = "Falha padrão",
                    titulo = "Não foi possível carregar",
                ),
                resultado,
            )
        }

    @Test
    fun `executarEstadoTela registra so operacao e tipo da excecao sem o texto dela`() =
        runTest {
            val linhas = mutableListOf<String>()
            val anterior = RegistroFalhas.escritor
            RegistroFalhas.escritor = { linhas += it }
            try {
                executarEstadoTela("Falha padrão") {
                    throw IllegalStateException("SQLiteException: no such table")
                }
            } finally {
                RegistroFalhas.escritor = anterior
            }
            assertEquals(listOf("Falha padrão falhou: IllegalStateException"), linhas)
        }

    @Test
    fun `executarEstadoTela usa mensagem padrao quando excecao nao tem mensagem`() =
        runTest {
            val resultado =
                executarEstadoTela("Não foi possível ler o histórico.") {
                    throw RuntimeException("")
                }
            assertEquals(
                EstadoTela.Erro(
                    mensagem = "Não foi possível ler o histórico.",
                    titulo = "Não foi possível carregar",
                ),
                resultado,
            )
        }

    @Test
    fun `executarEstadoTela relanca CancellationException sem engolir cancelamento`() =
        runTest {
            var cancelada = false
            try {
                executarEstadoTela("Falha padrão") {
                    throw CancellationException("cancelado")
                }
            } catch (_: CancellationException) {
                cancelada = true
            }
            assertTrue(cancelada)
        }

    @Test
    fun `icones de navegacao principal sao distintos e tem viewport 24x24`() {
        val icones =
            listOf(
                IconesContraprova.Inicio,
                IconesContraprova.Casos,
                IconesContraprova.Progresso,
                IconesContraprova.Ajustes,
            )
        assertEquals(4, icones.map { it.name }.toSet().size)
        icones.forEach { icone ->
            assertEquals(24f, icone.viewportWidth)
            assertEquals(24f, icone.viewportHeight)
            assertTrue(icone.root.size > 0)
        }
        assertNotEquals(IconesContraprova.Inicio.name, IconesContraprova.BuscaVazia.name)
        assertTrue(IconesContraprova.BuscaVazia.root.size > 0)
    }

    @Test
    fun `icones centralizados de busca check e seta direita tem viewport 24x24`() {
        val icones =
            listOf(
                IconesContraprova.Busca,
                IconesContraprova.Check,
                IconesContraprova.SetaDireita,
            )
        assertEquals(3, icones.map { it.name }.toSet().size)
        icones.forEach { icone ->
            assertEquals(24f, icone.viewportWidth)
            assertEquals(24f, icone.viewportHeight)
            assertTrue(icone.root.size > 0)
        }
    }
}
