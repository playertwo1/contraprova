package contraprova.treino

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.Json
import java.io.File
import java.nio.file.AtomicMoveNotSupportedException
import java.nio.file.Files
import java.nio.file.StandardCopyOption

interface RegistroTreino {
    suspend fun listar(): List<RegistroExercicioRapido>
    suspend fun registrar(item: RegistroExercicioRapido)
}

/** Arquivo local, fora do Room e fora das tabelas de sessão. Leitura e escrita ficam fora da thread principal. */
class RegistroTreinoArquivo(private val arquivo: File) : RegistroTreino {
    private val json = Json { ignoreUnknownKeys = true }
    private val serializer = ListSerializer(RegistroExercicioRapido.serializer())
    private val trava = Mutex()

    override suspend fun listar(): List<RegistroExercicioRapido> = withContext(Dispatchers.IO) {
        trava.withLock { ler() }
    }

    override suspend fun registrar(item: RegistroExercicioRapido) = withContext(Dispatchers.IO) {
        trava.withLock {
            val atuais = ler()
            escrever(atuais + item)
        }
    }

    /** Parse inválido sobe: gravar em cima apagaria o histórico. */
    private fun ler(): List<RegistroExercicioRapido> {
        if (!arquivo.exists()) return emptyList()
        return json.decodeFromString(serializer, arquivo.readText())
    }

    private fun escrever(itens: List<RegistroExercicioRapido>) {
        val pasta = arquivo.absoluteFile.parentFile ?: error("O registro de treino não tem pasta.")
        pasta.mkdirs()
        val tmp = File(pasta, "${arquivo.name}.tmp")
        tmp.writeText(json.encodeToString(serializer, itens))
        val origem = tmp.toPath()
        val destino = arquivo.toPath()
        try {
            Files.move(origem, destino, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING)
        } catch (_: AtomicMoveNotSupportedException) {
            Files.move(origem, destino, StandardCopyOption.REPLACE_EXISTING)
        } catch (falha: java.io.IOException) {
            // No Windows, ATOMIC_MOVE às vezes recusa substituir. O arquivo original segue intacto até este move.
            if (!tmp.exists()) throw falha
            Files.move(origem, destino, StandardCopyOption.REPLACE_EXISTING)
        }
    }
}
