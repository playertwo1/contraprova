package contraprova.analise

import contraprova.dados.RepositorioSessoes
import contraprova.dados.SessaoEntidade
import kotlinx.serialization.encodeToString
import kotlinx.serialization.decodeFromString
import kotlinx.serialization.json.Json

class ArquivoSessoesRoom(private val repo: RepositorioSessoes) : ArquivoSessoes {
    override suspend fun salvar(sessao: SessaoAnalise) {
        repo.salvar(SessaoEntidade(sessao.id, sessao.casoId, MODO_ANALISE, sessao.criadaEm, Json.encodeToString(sessao)))
    }

    override suspend fun buscar(id: String): SessaoAnalise? = repo.buscar(id)?.let(::decodificar)
    override suspend fun listar(): List<SessaoAnalise> = repo.listar().filter { it.modo == MODO_ANALISE }.mapNotNull(::decodificar)

    override suspend fun doCaso(casoId: String): SessaoAnalise? =
        repo.doCaso(casoId, MODO_ANALISE).maxByOrNull { entidade ->
            runCatching { Json.decodeFromString<SessaoAnalise>(entidade.dados).atualizadaEm }.getOrDefault(Long.MIN_VALUE)
        }?.let(::decodificar)

    private fun decodificar(entidade: SessaoEntidade): SessaoAnalise? =
        runCatching { Json.decodeFromString<SessaoAnalise>(entidade.dados) }.getOrNull()

    private companion object { const val MODO_ANALISE = "analise" }
}
