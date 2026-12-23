package contraprova.treino

import contraprova.dados.ExercicioRapidoDao
import contraprova.dados.ExercicioRapidoEntidade
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.fail
import org.junit.Test
import java.io.File

/** Decisões da cópia que não dependem do SQLite; a transação é conferida no teste instrumentado. */
class RegistroTreinoCopiaTest {
    private class Tabela : ExercicioRapidoDao() {
        val linhas = LinkedHashMap<String, ExercicioRapidoEntidade>()

        override suspend fun listar() = linhas.values.toList()

        override suspend fun inserirSeAusente(item: ExercicioRapidoEntidade) {
            linhas.putIfAbsent(item.id, item)
        }
    }

    private fun comArquivo(
        conteudo: String,
        teste: suspend (File) -> Unit,
    ) {
        val arquivo = File.createTempFile("treino-copia", ".json")
        try {
            arquivo.writeText(conteudo)
            runBlocking { teste(arquivo) }
        } finally {
            arquivo.delete()
        }
    }

    private fun json(
        id: String,
        tipo: String = "REESCRITA",
        em: Long = 10,
    ) = """{"id":"$id","tipo":"$tipo","casoReferenciaId":"ref-01","respondidoEm":$em}"""

    @Test fun itensValidosEntramInvalidosSaoIgnoradosEOArquivoNaoMuda() {
        comArquivo(
            "[${json(
                "a",
            )},${json("x", "TIPO_INVENTADO")},${json("")},${json("y", em = 0)},42,${json("b")}]",
        ) { arquivo ->
            val bytes = arquivo.readBytes()
            val tabela = Tabela()
            assertEquals(
                listOf("a", "b"),
                RegistroTreinoRoom(tabela, arquivo).listar().map {
                    it.id
                },
            )
            assertEquals(
                listOf("a", "b"),
                RegistroTreinoRoom(tabela, arquivo).listar().map {
                    it.id
                },
            )
            assertArrayEquals(bytes, arquivo.readBytes())
        }
    }

    @Test fun arquivoIlegivelNaoQuebraNemImpedeRegistrar() {
        comArquivo("{ isto nao e uma lista") { arquivo ->
            val bytes = arquivo.readBytes()
            val registro = RegistroTreinoRoom(Tabela(), arquivo)
            registro.registrar(
                RegistroExercicioRapido("n", TipoExercicioRapido.REESCRITA, "ref-01", 1),
            )
            assertEquals(listOf("n"), registro.listar().map { it.id })
            assertArrayEquals(bytes, arquivo.readBytes())
        }
    }

    @Test fun falhaNaCopiaEhTentadaDeNovoNaProximaLeitura() {
        comArquivo("[${json("a")}]") { arquivo ->
            var falhar = true
            val registro =
                RegistroTreinoRoom(Tabela(), arquivo) {
                    if (falhar) throw IllegalStateException("interrupção injetada")
                }
            try {
                registro.listar()
                fail("a interrupção deveria subir")
            } catch (
                _: IllegalStateException,
            ) {
            }
            falhar = false
            assertEquals(listOf("a"), registro.listar().map { it.id })
        }
    }

    /** Sem isto o backup sairia sem os exercícios e diria que deu certo. Uma pasta no lugar do arquivo falha ao ler. */
    @Test fun erroDeDiscoSobeEmVezDeDevolverHistoricoIncompleto() {
        val pasta =
            java.nio.file.Files
                .createTempDirectory("treino-copia")
                .toFile()
        try {
            val registro = RegistroTreinoRoom(Tabela(), pasta)
            try {
                runBlocking { registro.listar() }
                fail("o erro de leitura deveria subir")
            } catch (
                _: java.io.IOException,
            ) {
            }
        } finally {
            pasta.delete()
        }
    }
}
