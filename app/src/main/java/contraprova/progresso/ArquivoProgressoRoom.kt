package contraprova.progresso

import contraprova.dados.DocumentoDao
import contraprova.dados.DocumentoEntidade
import kotlinx.serialization.decodeFromString
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

class ArquivoProgressoRoom(private val dao: DocumentoDao) : ArquivoProgresso {
    private val json = Json { ignoreUnknownKeys = true }
    override suspend fun salvarMapa(mapa: MapaPontosCegos) {
        val lista = mapas().filterNot { it.sessaoId == mapa.sessaoId } + mapa
        dao.salvar(DocumentoEntidade(CHAVE_MAPAS, json.encodeToString(lista)))
    }
    override suspend fun mapas(): List<MapaPontosCegos> = ler(CHAVE_MAPAS)
    override suspend fun revisoes(): List<ItemRevisao> = ler(CHAVE_REVISOES)
    override suspend fun salvarRevisoes(itens: List<ItemRevisao>) = dao.salvar(DocumentoEntidade(CHAVE_REVISOES, json.encodeToString(itens)))
    override suspend fun diario(): List<EntradaDiario> = ler(CHAVE_DIARIO)
    override suspend fun salvarDiario(entradas: List<EntradaDiario>) = dao.salvar(DocumentoEntidade(CHAVE_DIARIO, json.encodeToString(entradas)))
    private inline fun <reified T> decode(texto: String): List<T> = runCatching { json.decodeFromString<List<T>>(texto) }.getOrDefault(emptyList())
    private suspend inline fun <reified T> ler(chave: String): List<T> = dao.buscar(chave)?.dados?.let(::decode) ?: emptyList()

    companion object {
        const val CHAVE_MAPAS = "progresso.mapas"
        const val CHAVE_REVISOES = "progresso.revisoes"
        const val CHAVE_DIARIO = "progresso.diario"
    }
}
