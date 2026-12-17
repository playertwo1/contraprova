package contraprova.conversa

import contraprova.dados.RepositorioSessoes
import contraprova.dados.SessaoEntidade
import kotlinx.serialization.decodeFromString
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

class ArquivoConversasRoom(private val repo: RepositorioSessoes) : ArquivoConversas {
    override suspend fun salvar(sessao: SessaoConversa) {
        repo.salvar(SessaoEntidade(sessao.id, sessao.casoId, MODO_CONVERSA, sessao.criadaEm, Json.encodeToString(sessao)))
    }
    override suspend fun buscar(id: String): SessaoConversa? = repo.buscar(id)?.takeIf { it.modo == MODO_CONVERSA }?.let(::decodificar)
    override suspend fun listar(): List<SessaoConversa> = repo.listarPorModo(MODO_CONVERSA).mapNotNull(::decodificar)
    override suspend fun doCaso(casoId: String): SessaoConversa? =
        repo.doCaso(casoId, MODO_CONVERSA).mapNotNull(::decodificar).maxByOrNull { it.atualizadaEm }
    private fun decodificar(entidade: SessaoEntidade): SessaoConversa? = runCatching { Json.decodeFromString<SessaoConversa>(entidade.dados) }.getOrNull()
    private companion object { const val MODO_CONVERSA = "conversa" }
}
