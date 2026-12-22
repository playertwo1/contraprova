package contraprova.conversa

import contraprova.dados.RepositorioSessoes
import contraprova.dados.SessaoEntidade
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.decodeFromString
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

class ArquivoConversasRoom(
    private val repo: RepositorioSessoes,
    private val dispatcher: CoroutineDispatcher = Dispatchers.Default,
) : ArquivoConversas {
    override suspend fun salvar(sessao: SessaoConversa) {
        val entidade =
            withContext(dispatcher) {
                SessaoEntidade(
                    sessao.id,
                    sessao.casoId,
                    MODO_CONVERSA,
                    sessao.criadaEm,
                    Json.encodeToString(sessao),
                )
            }
        repo.salvar(entidade)
    }

    override suspend fun buscar(id: String): SessaoConversa? {
        val entidade = repo.buscar(id)?.takeIf { it.modo == MODO_CONVERSA } ?: return null
        return withContext(dispatcher) { decodificar(entidade) }
    }

    override suspend fun listar(): List<SessaoConversa> {
        val entidades = repo.listarPorModo(MODO_CONVERSA)
        return withContext(dispatcher) { entidades.mapNotNull(::decodificar) }
    }

    override suspend fun doCaso(casoId: String): SessaoConversa? {
        val entidades = repo.doCaso(casoId, MODO_CONVERSA)
        return withContext(dispatcher) {
            entidades.mapNotNull(::decodificar).maxByOrNull { it.atualizadaEm }
        }
    }

    private fun decodificar(entidade: SessaoEntidade): SessaoConversa? = runCatching { Json.decodeFromString<SessaoConversa>(entidade.dados) }.getOrNull()

    private companion object {
        const val MODO_CONVERSA = "conversa"
    }
}
