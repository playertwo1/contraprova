package contraprova.caso

import contraprova.dados.CasoEntidade
import contraprova.dados.RepositorioCasos
import contraprova.ia.ErroIa
import kotlinx.serialization.json.Json

/** Gera um caso novo que já passou em [validarCaso]. Lança [ErroIa] com mensagem legível em falha. */
interface GeradorCaso {
    suspend fun gerar(nivel: Nivel): Caso
}

/** Casos guardados no aparelho, mais recentes primeiro. */
interface ArquivoCasos {
    suspend fun salvar(caso: Caso)
    suspend fun buscar(id: String): Caso?
    suspend fun listar(): List<Caso>
    suspend fun marcarFraco(id: String, motivo: String, agora: Long = System.currentTimeMillis())
}

/** Substituído pelo gerador por IA (C1.2). */
object GeradorCasoIndisponivel : GeradorCaso {
    override suspend fun gerar(nivel: Nivel): Caso = throw ErroIa("Gerador de casos ainda não disponível")
}

class ArquivoCasosRoom(private val repo: RepositorioCasos) : ArquivoCasos {
    private val json = Json { ignoreUnknownKeys = true }
    override suspend fun salvar(caso: Caso) =
        repo.salvar(CasoEntidade(caso.id, caso.criadoEm, json.encodeToString(Caso.serializer(), caso)))
    override suspend fun buscar(id: String): Caso? = repo.buscar(id)?.let(::decodificar)
    override suspend fun listar(): List<Caso> = repo.listar().mapNotNull(::decodificar)
    override suspend fun marcarFraco(id: String, motivo: String, agora: Long) {
        val caso = buscar(id) ?: return
        salvar(caso.copy(fraco = MotivoFraco(motivo, agora)))
    }
    private fun decodificar(e: CasoEntidade): Caso? = runCatching { json.decodeFromString(Caso.serializer(), e.dados) }.getOrNull()
}
