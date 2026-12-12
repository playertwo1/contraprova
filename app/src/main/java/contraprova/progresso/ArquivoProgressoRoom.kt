package contraprova.progresso

import contraprova.dados.CicloEntidade
import contraprova.dados.DiarioEntidade
import contraprova.dados.MapaEntidade
import contraprova.dados.ProgressoDao
import contraprova.dados.RegistroFalhas
import contraprova.dados.RevisaoEntidade
import contraprova.dados.TrechoEntidade
import kotlinx.serialization.KSerializer
import kotlinx.serialization.json.Json

/**
 * Progresso em registros individuais (um por mapa, revisão e entrada de diário).
 * Salvar só insere ou substitui por identificador e nunca apaga: um registro ilegível é ignorado na leitura,
 * mas continua no banco para recuperação, em vez de ser sobrescrito por uma lista parcial.
 */
class ArquivoProgressoRoom(private val dao: ProgressoDao) : ArquivoProgresso {
    private val json = Json { ignoreUnknownKeys = true }

    override suspend fun salvarMapa(mapa: MapaPontosCegos) =
        dao.salvarMapas(listOf(MapaEntidade(mapa.sessaoId, mapa.casoId, mapa.geradoEm, json.encodeToString(MapaPontosCegos.serializer(), mapa))))

    override suspend fun mapas(): List<MapaPontosCegos> = dao.mapas().mapNotNull { decodificar("mapa", MapaPontosCegos.serializer(), it.dados) }

    override suspend fun salvarRevisoes(itens: List<ItemRevisao>) =
        dao.salvarRevisoes(itens.map { RevisaoEntidade(it.id, it.proximaEm, it.concluido, json.encodeToString(ItemRevisao.serializer(), it)) })

    override suspend fun revisoes(): List<ItemRevisao> = dao.revisoes().mapNotNull { decodificar("revisão", ItemRevisao.serializer(), it.dados) }

    override suspend fun salvarDiario(entradas: List<EntradaDiario>) =
        dao.salvarDiario(entradas.map { DiarioEntidade(it.id, it.criadaEm, json.encodeToString(EntradaDiario.serializer(), it)) })

    override suspend fun diario(): List<EntradaDiario> = dao.diario().mapNotNull { decodificar("diário", EntradaDiario.serializer(), it.dados) }

    override suspend fun ciclos(): List<CicloProgresso> = dao.ciclos().map { CicloProgresso(it.inicioMs, it.fimMs) }

    override suspend fun salvarCiclos(itens: List<CicloProgresso>) =
        dao.salvarCiclos(itens.map { CicloEntidade(it.inicioMs.toString(), it.inicioMs, it.fimMs) })

    override suspend fun trechos(): Map<String, List<TrechoAtivo>> =
        dao.trechos().groupBy({ it.sessaoId }, { TrechoAtivo(it.inicioMs, it.fimMs) })

    override suspend fun salvarTrecho(sessaoId: String, trecho: TrechoAtivo) =
        dao.salvarTrechos(listOf(TrechoEntidade("$sessaoId@${trecho.inicioMs}", sessaoId, trecho.inicioMs, trecho.fimMs)))

    private fun <T> decodificar(tipo: String, serializador: KSerializer<T>, texto: String): T? =
        try { json.decodeFromString(serializador, texto) } catch (e: Exception) { RegistroFalhas.registrar("ler registro de $tipo", e); null }
}
