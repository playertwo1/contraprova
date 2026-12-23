package contraprova.caso

import contraprova.dados.CasoEntidade
import contraprova.dados.RepositorioCasos
import contraprova.ia.ErroIa
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json

/** Parâmetros opcionais escolhidos pelo usuário na criação de um novo caso. */
data class ParametrosGeracaoCaso(
    val setorPersonalizado: String? = null,
    val incluirSetoresIncomuns: Boolean = true,
    val situacaoCredito: SituacaoCredito? = null,
    val focoConversa: String? = null,
)

/** Gera um caso novo que já passou em [validarCaso]. Lança [ErroIa] com mensagem legível em falha. */
interface GeradorCaso {
    suspend fun gerar(nivel: Nivel): Caso

    suspend fun gerar(
        nivel: Nivel,
        parametros: ParametrosGeracaoCaso,
    ): Caso = gerar(nivel)
}

/** Casos guardados no aparelho, mais recentes primeiro. */
interface ArquivoCasos {
    suspend fun salvar(caso: Caso)

    suspend fun buscar(id: String): Caso?

    suspend fun listar(): List<Caso>

    suspend fun marcarFraco(
        id: String,
        motivo: String,
        agora: Long = System.currentTimeMillis(),
    )
}

class ArquivoCasosRoom(
    private val repo: RepositorioCasos,
    private val dispatcher: CoroutineDispatcher = Dispatchers.Default,
) : ArquivoCasos {
    private val json = Json { ignoreUnknownKeys = true }

    override suspend fun salvar(caso: Caso) {
        val entidade =
            withContext(dispatcher) {
                CasoEntidade(caso.id, caso.criadoEm, json.encodeToString(Caso.serializer(), caso))
            }
        repo.salvar(entidade)
    }

    override suspend fun buscar(id: String): Caso? {
        val entidade = repo.buscar(id) ?: return null
        return withContext(dispatcher) { decodificar(entidade) }
    }

    override suspend fun listar(): List<Caso> {
        val entidades = repo.listar()
        return withContext(dispatcher) { entidades.mapNotNull(::decodificar) }
    }

    override suspend fun marcarFraco(
        id: String,
        motivo: String,
        agora: Long,
    ) {
        val caso = buscar(id) ?: return
        salvar(caso.copy(fraco = MotivoFraco(motivo, agora)))
    }

    private fun decodificar(e: CasoEntidade): Caso? = runCatching { json.decodeFromString(Caso.serializer(), e.dados) }.getOrNull()
}
