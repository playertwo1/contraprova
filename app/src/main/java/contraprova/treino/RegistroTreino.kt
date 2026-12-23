package contraprova.treino

import android.content.Context
import contraprova.dados.ExercicioRapidoDao
import contraprova.dados.ExercicioRapidoEntidade
import contraprova.dados.RegistroFalhas
import contraprova.dados.abrirBanco
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonArray
import java.io.File
import java.nio.file.AtomicMoveNotSupportedException
import java.nio.file.Files
import java.nio.file.StandardCopyOption

interface RegistroTreino {
    suspend fun listar(): List<RegistroExercicioRapido>

    suspend fun registrar(item: RegistroExercicioRapido)
}

/** Nome do arquivo usado até a v0.3.7, em `filesDir`. */
private const val ARQUIVO_TREINO_ANTIGO = "treino-rapido.json"

@Volatile
private var instancia: RegistroTreino? = null

/** Uma instância por processo, para a cópia do arquivo antigo rodar antes de qualquer leitura, gravação ou backup. */
fun abrirRegistroTreino(context: Context): RegistroTreino =
    instancia ?: synchronized(RegistroTreinoRoom::class.java) {
        instancia ?: RegistroTreinoRoom(
            abrirBanco(context).exercicioRapidoDao(),
            File(context.applicationContext.filesDir, ARQUIVO_TREINO_ANTIGO),
        ).also { instancia = it }
    }

internal fun RegistroExercicioRapido.paraEntidade() = ExercicioRapidoEntidade(id, tipo.name, casoReferenciaId, respondidoEm)

/**
 * Exercícios rápidos na tabela `exercicio_rapido`, fora das tabelas de sessão.
 * Antes da primeira leitura ou gravação, copia o [arquivoAntigo] numa transação, sem sobrescrever linha existente.
 * O arquivo nunca é alterado nem apagado. [aposCopiarItem] serve para injetar interrupções em testes.
 */
class RegistroTreinoRoom(
    private val dao: ExercicioRapidoDao,
    private val arquivoAntigo: File,
    private val aposCopiarItem: () -> Unit = {},
) : RegistroTreino {
    private val json = Json { ignoreUnknownKeys = true }
    private val trava = Mutex()
    private var copiado = false

    override suspend fun listar(): List<RegistroExercicioRapido> {
        copiarArquivoAntigo()
        return dao.listar().mapNotNull { linha ->
            val tipo = TipoExercicioRapido.entries.firstOrNull { it.name == linha.tipo }
            if (tipo ==
                null
            ) {
                RegistroFalhas.registrar("ler exercício rápido", IllegalStateException())
            }
            tipo?.let {
                RegistroExercicioRapido(linha.id, it, linha.casoReferenciaId, linha.respondidoEm)
            }
        }
    }

    override suspend fun registrar(item: RegistroExercicioRapido) {
        copiarArquivoAntigo()
        dao.inserirSeAusente(item.paraEntidade())
    }

    /** Uma falha de leitura do disco ou de gravação sobe e deixa a cópia pendente para a próxima chamada. */
    private suspend fun copiarArquivoAntigo() =
        trava.withLock {
            if (!copiado) {
                val itens = withContext(Dispatchers.IO) { lerArquivoAntigo() }
                if (itens.isNotEmpty()) dao.copiar(itens, aposCopiarItem)
                copiado = true
            }
        }

    /**
     * Item por item: um registro inválido fica de fora e os válidos entram. JSON ilegível como um todo vira
     * lista vazia. Erro de disco sobe: devolver vazio faria o backup sair incompleto sem avisar.
     */
    private fun lerArquivoAntigo(): List<ExercicioRapidoEntidade> {
        if (!arquivoAntigo.exists()) return emptyList()
        val texto = arquivoAntigo.readText()
        val elementos =
            try {
                json.parseToJsonElement(texto).jsonArray
            } catch (e: Exception) {
                RegistroFalhas.registrar("ler registro de treino antigo", e)
                return emptyList()
            }
        return elementos.mapNotNull { elemento ->
            try {
                val item =
                    json.decodeFromJsonElement(
                        RegistroExercicioRapido.serializer(),
                        elemento,
                    )
                // Os mesmos limites da importação: o que entra aqui precisa caber num backup aceito.
                require(item.id.isNotBlank() && item.respondidoEm > 0)
                item.paraEntidade()
            } catch (e: Exception) {
                RegistroFalhas.registrar("copiar exercício do arquivo antigo", e)
                null
            }
        }
    }
}

/** Formato antigo, em arquivo (até a v0.3.7). O app grava em [RegistroTreinoRoom]; este continua como referência do formato. */
class RegistroTreinoArquivo(
    private val arquivo: File,
) : RegistroTreino {
    private val json = Json { ignoreUnknownKeys = true }
    private val serializer = ListSerializer(RegistroExercicioRapido.serializer())
    private val trava = Mutex()

    override suspend fun listar(): List<RegistroExercicioRapido> =
        withContext(Dispatchers.IO) {
            trava.withLock { ler() }
        }

    override suspend fun registrar(item: RegistroExercicioRapido) =
        withContext(Dispatchers.IO) {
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
            Files.move(
                origem,
                destino,
                StandardCopyOption.ATOMIC_MOVE,
                StandardCopyOption.REPLACE_EXISTING,
            )
        } catch (_: AtomicMoveNotSupportedException) {
            Files.move(origem, destino, StandardCopyOption.REPLACE_EXISTING)
        } catch (falha: java.io.IOException) {
            // No Windows, ATOMIC_MOVE às vezes recusa substituir. O arquivo original segue intacto até este move.
            if (!tmp.exists()) throw falha
            Files.move(origem, destino, StandardCopyOption.REPLACE_EXISTING)
        }
    }
}
