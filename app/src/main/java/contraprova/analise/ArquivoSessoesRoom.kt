package contraprova.analise

import contraprova.dados.RepositorioSessoes
import contraprova.dados.SessaoEntidade
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.decodeFromString
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

class ArquivoSessoesRoom(
    private val repo: RepositorioSessoes,
    private val dispatcher: CoroutineDispatcher = Dispatchers.Default,
) : ArquivoSessoes {
    override suspend fun salvar(sessao: SessaoAnalise) {
        val entidade =
            withContext(dispatcher) {
                SessaoEntidade(
                    sessao.id,
                    sessao.casoId,
                    MODO_ANALISE,
                    sessao.criadaEm,
                    Json.encodeToString(sessao),
                )
            }
        repo.salvar(entidade)
    }

    override suspend fun buscar(id: String): SessaoAnalise? {
        val entidade = repo.buscar(id) ?: return null
        return withContext(dispatcher) { decodificar(entidade) }
    }

    override suspend fun listar(): List<SessaoAnalise> {
        val entidades = repo.listarPorModo(MODO_ANALISE)
        return withContext(dispatcher) { entidades.mapNotNull(::decodificar) }
    }

    override suspend fun doCaso(casoId: String): SessaoAnalise? {
        val entidades = repo.doCaso(casoId, MODO_ANALISE)
        return withContext(dispatcher) {
            entidades.mapNotNull(::decodificar).maxByOrNull { it.atualizadaEm }
        }
    }

    private fun decodificar(entidade: SessaoEntidade): SessaoAnalise? = runCatching { Json.decodeFromString<SessaoAnalise>(entidade.dados) }.getOrNull()

    private companion object {
        const val MODO_ANALISE = "analise"
    }
}
