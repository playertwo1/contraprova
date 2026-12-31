package contraprova.caso

import contraprova.dados.DocumentoDao
import contraprova.dados.DocumentoEntidade
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Test

class MarcasNumerosTest {
    private class DaoFalso : DocumentoDao {
        val linhas = LinkedHashMap<String, DocumentoEntidade>()

        override suspend fun salvar(documento: DocumentoEntidade) {
            linhas[documento.chave] = documento
        }

        override suspend fun buscar(chave: String) = linhas[chave]

        override suspend fun comPrefixo(prefixo: String) = linhas.values.filter { it.chave.startsWith(prefixo) }

        override fun observar(chave: String): Flow<DocumentoEntidade?> = flowOf(linhas[chave])
    }

    private fun TestScope.arquivo(dao: DaoFalso) = ArquivoMarcasRoom(dao, StandardTestDispatcher(testScheduler))

    @Test
    fun `circular guarda na ordem e circular de novo apaga`() =
        runTest {
            val marcas = arquivo(DaoFalso())
            marcas.alternar("c1", "dre.ebitda", 1)
            marcas.alternar("c1", "pedido.valor", 2)
            assertEquals(listOf("dre.ebitda", "pedido.valor"), marcas.doCaso("c1").numeros)
            assertEquals(MarcasCaso("c1", listOf("pedido.valor"), 3), marcas.alternar("c1", "dre.ebitda", 3))
        }

    @Test
    fun `cada caso tem as suas marcas e a configuracao nao entra na lista`() =
        runTest {
            val dao = DaoFalso().apply { salvar(DocumentoEntidade("config_app", "{}")) }
            val marcas = arquivo(dao)
            marcas.alternar("c1", "dre.ebitda", 1)
            marcas.alternar("c2", "pedido.valor", 1)
            assertEquals(listOf("c1", "c2"), marcas.listar().map { it.casoId })
        }

    @Test
    fun `toques seguidos nao se perdem`() =
        runTest {
            val marcas = arquivo(DaoFalso())
            repeat(5) { n -> launch { marcas.alternar("c1", "n$n", n.toLong()) } }
            testScheduler.advanceUntilIdle()
            assertEquals(5, marcas.doCaso("c1").numeros.size)
        }

    @Test
    fun `documento ilegivel vira caso sem marcas`() =
        runTest {
            val dao = DaoFalso().apply { salvar(DocumentoEntidade(PREFIXO_MARCAS + "c1", "{quebrado")) }
            assertEquals(MarcasCaso("c1"), arquivo(dao).doCaso("c1"))
        }
}
