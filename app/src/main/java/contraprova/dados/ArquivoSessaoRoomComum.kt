package contraprova.dados

import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.KSerializer
import kotlinx.serialization.json.Json

internal class ArquivoSessaoRoomComum<T>(
    private val repo: RepositorioSessoes,
    private val modo: String,
    private val serializer: KSerializer<T>,
    private val id: (T) -> String,
    private val casoId: (T) -> String,
    private val criadaEm: (T) -> Long,
    private val atualizadaEm: (T) -> Long,
    private val filtrarModoNaBusca: Boolean,
    private val dispatcher: CoroutineDispatcher = Dispatchers.Default,
) {
    suspend fun salvar(sessao: T) {
        val entidade =
            withContext(dispatcher) {
                SessaoEntidade(
                    id(sessao),
                    casoId(sessao),
                    modo,
                    criadaEm(sessao),
                    Json.encodeToString(serializer, sessao),
                )
            }
        repo.salvar(entidade)
    }

    suspend fun buscar(id: String): T? {
        val encontrada = repo.buscar(id) ?: return null
        val entidade =
            if (filtrarModoNaBusca) {
                encontrada.takeIf { it.modo == modo } ?: return null
            } else {
                encontrada
            }
        return withContext(dispatcher) { decodificar(entidade) }
    }

    suspend fun listar(): List<T> {
        val entidades = repo.listarPorModo(modo)
        return withContext(dispatcher) { entidades.mapNotNull(::decodificar) }
    }

    suspend fun doCaso(casoId: String): T? {
        val entidades = repo.doCaso(casoId, modo)
        return withContext(dispatcher) {
            entidades.mapNotNull(::decodificar).maxByOrNull(atualizadaEm)
        }
    }

    private fun decodificar(entidade: SessaoEntidade): T? = runCatching { Json.decodeFromString(serializer, entidade.dados) }.getOrNull()
}
