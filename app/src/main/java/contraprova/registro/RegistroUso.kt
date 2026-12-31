package contraprova.registro

import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.io.File
import java.io.RandomAccessFile
import java.util.concurrent.Executor
import java.util.concurrent.FutureTask
import java.util.concurrent.TimeUnit
import java.util.concurrent.locks.ReentrantLock
import kotlin.concurrent.withLock

/** Um passo do uso: [tipo] e detalhes curtos. Só a anotação leva texto livre, escrito pelo próprio usuário. */
@Serializable data class EventoUso(
    val quando: Long,
    val tipo: TipoEventoUso,
    val detalhes: Map<String, String> = emptyMap(),
)

@Serializable enum class TipoEventoUso { APP_ABERTO, TELA, CHAMADA_IA, FALHA, QUEDA, ANOTACAO }

/** Tamanho em que o arquivo atual vira o anterior; no aparelho ficam no máximo dois. */
private const val LIMITE_ARQUIVO_BYTES = 1024L * 1024L
private const val LIMITE_ANOTACAO = 4000
private const val ESPERA_QUEDA_MS = 500L
private val jsonEvento = Json { ignoreUnknownKeys = true }

/**
 * Registro interno de uso, guardado só no aparelho até o usuário enviar.
 * Uma linha JSON por evento: uma queda no meio da escrita perde no máximo a última linha.
 * Falha ao gravar um evento automático nunca chega à tela; a de [anotar] volta para quem chamou.
 */
class RegistroUso(
    private val pasta: File,
    private val executor: Executor,
    private val agora: () -> Long = System::currentTimeMillis,
    private val limiteBytes: Long = LIMITE_ARQUIVO_BYTES,
) {
    private val atual get() = File(pasta, "uso.jsonl")
    private val anterior get() = File(pasta, "uso-anterior.jsonl")

    private val trava = ReentrantLock()

    fun registrar(
        tipo: TipoEventoUso,
        detalhes: Map<String, String> = emptyMap(),
    ) {
        val evento = EventoUso(agora(), tipo, detalhes)
        runCatching { executor.execute { trava.withLock { gravar(evento) } } }
    }

    /** Diz se a anotação foi gravada. Espera a fila de gravação: chame fora da thread principal. */
    fun anotar(
        texto: String,
        onde: String,
        sessaoId: String? = null,
    ): Boolean {
        val limpo = ocultarSegredos(texto.trim()).take(LIMITE_ANOTACAO)
        if (limpo.isEmpty()) return false
        val detalhes = listOfNotNull("texto" to limpo, "onde" to onde, sessaoId?.let { "sessao" to it }).toMap()
        return naFila { gravar(EventoUso(agora(), TipoEventoUso.ANOTACAO, detalhes)) }
    }

    /**
     * Grava na hora, porque o processo vai morrer. Guarda o tipo e os pontos do código do app, nunca a mensagem.
     * Desiste se o arquivo estiver ocupado, para não segurar o encerramento.
     */
    fun registrarQueda(causa: Throwable) {
        val raiz = generateSequence(causa) { it.cause.takeIf { interna -> interna !== it } }.take(10).last()
        val pontos = raiz.stackTrace.filter { it.className.startsWith("contraprova.") }.ifEmpty { raiz.stackTrace.toList() }
        val evento =
            EventoUso(
                agora(),
                TipoEventoUso.QUEDA,
                mapOf(
                    "tipo" to raiz::class.java.name,
                    "pontos" to pontos.take(12).joinToString("\n") { "${it.className}.${it.methodName}:${it.lineNumber}" },
                ),
            )
        if (trava.tryLock(ESPERA_QUEDA_MS, TimeUnit.MILLISECONDS)) {
            try {
                gravar(evento)
            } finally {
                trava.unlock()
            }
        }
    }

    /** Do mais antigo ao mais recente. Espera a fila de gravação: chame fora da thread principal. */
    fun listar(): List<EventoUso> =
        naFila {
            listOf(anterior, atual).filter(File::exists).flatMap { arquivo ->
                arquivo.readLines().mapNotNull { linha -> runCatching { jsonEvento.decodeFromString<EventoUso>(linha) }.getOrNull() }
            }
        }

    /** Espera a fila de gravação, para uma anotação pendente não reaparecer. Chame fora da thread principal. */
    fun apagar(): Boolean = naFila { listOf(anterior, atual).filter(File::exists).map(File::delete).all { it } }

    private fun <T> naFila(bloco: () -> T): T = FutureTask { trava.withLock(bloco) }.also(executor::execute).get()

    private fun gravar(evento: EventoUso): Boolean =
        runCatching {
            pasta.mkdirs()
            val corpo = (jsonEvento.encodeToString(EventoUso.serializer(), evento) + "\n").encodeToByteArray()
            val precisaQuebraAntes = terminaSemQuebra(atual)
            val tamanhoExtra = if (precisaQuebraAntes) 1 else 0
            if (atual.length() + tamanhoExtra + corpo.size > limiteBytes) {
                anterior.delete()
                atual.renameTo(anterior)
            }
            val linha =
                if (terminaSemQuebra(atual)) {
                    byteArrayOf('\n'.code.toByte()) + corpo
                } else {
                    corpo
                }
            atual.appendBytes(linha)
        }.isSuccess

    /** Se uma queda deixou uma linha parcial sem quebra, fecha essa linha antes de gravar o próximo evento. */
    private fun terminaSemQuebra(arquivo: File): Boolean {
        val tamanho = arquivo.length()
        if (!arquivo.exists() || tamanho <= 0L) return false
        return RandomAccessFile(arquivo, "r").use { raf ->
            raf.seek(tamanho - 1L)
            raf.read() != '\n'.code
        }
    }
}
