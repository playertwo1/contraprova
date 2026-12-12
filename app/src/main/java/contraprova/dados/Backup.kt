package contraprova.dados

import contraprova.caso.Caso
import contraprova.analise.SessaoAnalise
import contraprova.conversa.SessaoConversa
import contraprova.progresso.MapaPontosCegos
import contraprova.progresso.ItemRevisao
import contraprova.progresso.EntradaDiario
import kotlinx.serialization.Serializable
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json

const val VERSAO_BACKUP = 1
@Serializable data class DadosBackup(val versao: Int = VERSAO_BACKUP, val casos: List<Caso> = emptyList(), val analises: List<SessaoAnalise> = emptyList(), val conversas: List<SessaoConversa> = emptyList(), val mapas: List<MapaPontosCegos> = emptyList(), val revisoes: List<ItemRevisao> = emptyList(), val diario: List<EntradaDiario> = emptyList(), val configuracao: ConfigApp = ConfigApp())
private val jsonBackup = Json { prettyPrint = true; ignoreUnknownKeys = true; encodeDefaults = true }
fun montarBackup(dados: DadosBackup): String = jsonBackup.encodeToString(DadosBackup.serializer(), dados.copy(versao=VERSAO_BACKUP))
fun lerBackup(texto: String): DadosBackup {
    val b = try { jsonBackup.decodeFromString(DadosBackup.serializer(), texto) } catch (e: SerializationException) { throw IllegalArgumentException("O arquivo não é um backup Contraprova válido.") }
    require(b.versao == VERSAO_BACKUP) { "Versão de backup não suportada: ${b.versao}." }
    return b
}
