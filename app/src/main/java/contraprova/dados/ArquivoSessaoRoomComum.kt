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
    private val origem: (T) -> String = { "CASO" },
    private val clienteId: (T) -> String? = { null },
    private val situacaoId: (T) -> String? = { null },
    private val dispatcher: CoroutineDispatcher = Dispatchers.Default,
) {
    suspend fun salvar(sessao: T) {
        val entidade =
            withContext(dispatcher) {
                SessaoEntidade(
                    id = id(sessao),
                    casoId = casoId(sessao).takeIf(String::isNotBlank),
                    modo = modo,
                    criadaEm = criadaEm(sessao),
                    dados = Json.encodeToString(serializer, sessao),
                    origem = origem(sessao),
                    clienteId = clienteId(sessao),
                    situacaoId = situacaoId(sessao),
                )
            }
        repo.salvar(entidade)
    }

    suspend fun buscar(id: String): T? {
        val encontrada = repo.buscar(id) ?: return null
        val entidade = if (filtrarModoNaBusca) encontrada.takeIf { it.modo == modo } ?: return null else encontrada
        return withContext(dispatcher) { decodificar(entidade) }
    }

    suspend fun listar(): List<T> {
        val entidades = repo.listarPorModo(modo)
        return withContext(dispatcher) { entidades.mapNotNull(::decodificar) }
    }

    suspend fun doCaso(casoId: String): T? {
        if (casoId.isBlank()) return null
        val entidades = repo.doCaso(casoId, modo)
        return withContext(dispatcher) {
            entidades.mapNotNull(::decodificar).maxByOrNull(atualizadaEm)
        }
    }

    private fun decodificar(entidade: SessaoEntidade): T? = runCatching { Json.decodeFromString(serializer, entidade.dados) }.getOrNull()
}
