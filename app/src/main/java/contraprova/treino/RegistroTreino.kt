package contraprova.treino

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.Json
import java.io.File

interface RegistroTreino {
    suspend fun listar(): List<RegistroExercicioRapido>
    suspend fun registrar(item: RegistroExercicioRapido)
}

/** Arquivo local, fora do Room e fora das tabelas de sessão. Leitura e escrita ficam fora da thread principal. */
class RegistroTreinoArquivo(private val arquivo: File) : RegistroTreino {
    private val json = Json { ignoreUnknownKeys = true }
    private val serializer = ListSerializer(RegistroExercicioRapido.serializer())

    override suspend fun listar(): List<RegistroExercicioRapido> = withContext(Dispatchers.IO) {
        if (!arquivo.exists()) emptyList()
        else runCatching { json.decodeFromString(serializer, arquivo.readText()) }.getOrDefault(emptyList())
    }

    override suspend fun registrar(item: RegistroExercicioRapido) = withContext(Dispatchers.IO) {
        val atuais = if (!arquivo.exists()) emptyList()
        else runCatching { json.decodeFromString(serializer, arquivo.readText()) }.getOrDefault(emptyList())
        arquivo.parentFile?.mkdirs()
        arquivo.writeText(json.encodeToString(serializer, atuais + item))
    }
}
