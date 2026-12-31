package contraprova.caso

import contraprova.dados.DocumentoDao
import contraprova.dados.DocumentoEntidade
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

/** Números que o autor circulou no dossiê de um caso, na ordem em que circulou. */
@Serializable
data class MarcasCaso(
    val casoId: String,
    val numeros: List<String> = emptyList(),
    val atualizadaEm: Long = 0,
)

/**
 * Marcas a lápis do dossiê. Ficam fora de [Caso] e da sessão de propósito: os dois vão inteiros para a IA,
 * e o cliente ou o avaliador não devem saber o que o autor circulou.
 */
interface ArquivoMarcas {
    suspend fun doCaso(casoId: String): MarcasCaso

    suspend fun listar(): List<MarcasCaso>

    /** Circula [numero] ou apaga a marca, e devolve o que ficou guardado. */
    suspend fun alternar(
        casoId: String,
        numero: String,
        agora: Long = System.currentTimeMillis(),
    ): MarcasCaso
}

const val PREFIXO_MARCAS = "marcas:"

private val jsonMarcas = Json { ignoreUnknownKeys = true }

internal fun MarcasCaso.paraDocumento() = DocumentoEntidade(PREFIXO_MARCAS + casoId, jsonMarcas.encodeToString(MarcasCaso.serializer(), this))

private fun decodificarMarcas(documento: DocumentoEntidade): MarcasCaso? = runCatching { jsonMarcas.decodeFromString(MarcasCaso.serializer(), documento.dados) }.getOrNull()

class ArquivoMarcasRoom(
    private val dao: DocumentoDao,
    private val dispatcher: CoroutineDispatcher = Dispatchers.Default,
) : ArquivoMarcas {
    private val mutex = Mutex()

    override suspend fun doCaso(casoId: String): MarcasCaso {
        val documento = dao.buscar(PREFIXO_MARCAS + casoId) ?: return MarcasCaso(casoId)
        return withContext(dispatcher) { decodificarMarcas(documento) } ?: MarcasCaso(casoId)
    }

    override suspend fun listar(): List<MarcasCaso> {
        val documentos = dao.comPrefixo(PREFIXO_MARCAS)
        return withContext(dispatcher) { documentos.mapNotNull(::decodificarMarcas) }
    }

    override suspend fun alternar(
        casoId: String,
        numero: String,
        agora: Long,
    ): MarcasCaso =
        mutex.withLock {
            val atual = doCaso(casoId)
            val numeros = if (numero in atual.numeros) atual.numeros - numero else atual.numeros + numero
            val nova = MarcasCaso(casoId, numeros, agora)
            dao.salvar(nova.paraDocumento())
            nova
        }
}
