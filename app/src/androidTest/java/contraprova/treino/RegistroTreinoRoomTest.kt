package contraprova.treino

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import contraprova.dados.BancoContraprova
import contraprova.dados.ExercicioRapidoEntidade
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File

/** Cópia do arquivo antigo `treino-rapido.json` para o Room. Dados fictícios. */
@RunWith(AndroidJUnit4::class)
class RegistroTreinoRoomTest {
    private val context: Context = ApplicationProvider.getApplicationContext()
    private lateinit var banco: BancoContraprova
    private lateinit var arquivo: File

    private val e1 = RegistroExercicioRapido("e1", TipoExercicioRapido.REESCRITA, "ref-01", 10)
    private val e2 =
        RegistroExercicioRapido("e2", TipoExercicioRapido.PROXIMA_PERGUNTA, "ref-02", 20)

    @Before fun abrir() {
        banco = Room.inMemoryDatabaseBuilder(context, BancoContraprova::class.java).build()
        arquivo = File(context.cacheDir, "treino-rapido-teste.json").apply { delete() }
    }

    @After fun fechar() {
        banco.close()
        arquivo.delete()
    }

    private fun json(
        id: String,
        tipo: String,
        em: Long,
        caso: String = "ref-01",
    ) = """{"id":"$id","tipo":"$tipo","casoReferenciaId":"$caso","respondidoEm":$em}"""

    private fun gravarAntigo(vararg itens: String) = arquivo.writeText(itens.joinToString(",", "[", "]"))

    private fun registro(
        aposCopiarItem: () -> Unit = {
        },
    ) = RegistroTreinoRoom(banco.exercicioRapidoDao(), arquivo, aposCopiarItem)

    @Test fun copiaEhIdempotenteEOArquivoFicaIntacto() =
        runTest {
            gravarAntigo(json("e1", "REESCRITA", 10), json("e2", "PROXIMA_PERGUNTA", 20, "ref-02"))
            val bytes = arquivo.readBytes()
            assertEquals(listOf(e1, e2), registro().listar())
            assertEquals(listOf(e1, e2), registro().listar())
            assertArrayEquals(bytes, arquivo.readBytes())
        }

    @Test fun copiaNuncaSobrescreveLinhaExistente() =
        runTest {
            banco.exercicioRapidoDao().inserirSeAusente(
                ExercicioRapidoEntidade("e1", "REESCRITA", "ref-01", 99),
            )
            gravarAntigo(json("e1", "REESCRITA", 10))
            assertEquals(99L, registro().listar().single().respondidoEm)
        }

    @Test fun registrarCopiaAntesEInsereUmaLinha() =
        runTest {
            gravarAntigo(json("e1", "REESCRITA", 10))
            val servico = registro()
            servico.registrar(e2)
            assertEquals(listOf(e1, e2), servico.listar())
        }

    @Test fun registroInvalidoEhIgnoradoEOsValidosEntram() =
        runTest {
            gravarAntigo(
                json("e1", "REESCRITA", 10),
                json("x", "TIPO_INVENTADO", 11),
                json("", "REESCRITA", 12),
                json("y", "REESCRITA", 0),
                "42",
                json("e2", "PROXIMA_PERGUNTA", 20, "ref-02"),
            )
            assertEquals(listOf(e1, e2), registro().listar())
        }

    @Test fun arquivoIlegivelNaoQuebraNemApaga() =
        runTest {
            arquivo.writeText("{ isto nao e uma lista")
            val bytes = arquivo.readBytes()
            val servico = registro()
            assertTrue(servico.listar().isEmpty())
            servico.registrar(e2)
            assertEquals(listOf(e2), servico.listar())
            assertArrayEquals(bytes, arquivo.readBytes())
        }

    @Test fun interrupcaoNoMeioDesfazTudoETentaDeNovo() =
        runTest {
            gravarAntigo(json("e1", "REESCRITA", 10), json("e2", "PROXIMA_PERGUNTA", 20, "ref-02"))
            var falhar = true
            var copiados = 0
            val servico =
                registro {
                    if (falhar &&
                        ++copiados == 2
                    ) {
                        throw IllegalStateException("interrupção injetada")
                    }
                }
            try {
                servico.listar()
                fail("a interrupção deveria subir")
            } catch (
                _: IllegalStateException,
            ) {
            }
            assertTrue(banco.exercicioRapidoDao().listar().isEmpty())
            falhar = false
            assertEquals(listOf(e1, e2), servico.listar())
        }
}
