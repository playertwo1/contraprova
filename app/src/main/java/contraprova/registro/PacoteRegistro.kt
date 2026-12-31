package contraprova.registro

import contraprova.analise.SessaoAnalise
import contraprova.calibracao.GrupoCalibracao
import contraprova.calibracao.resumirCalibracao
import contraprova.caso.Caso
import contraprova.conversa.SessaoConversa
import contraprova.conversa.semRitmo
import contraprova.dados.ConfigApp
import contraprova.dados.EsforcoRaciocinio
import contraprova.dados.TipoProvedorIa
import contraprova.ia.Papel
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive

const val FORMATO_REGISTRO = "contraprova-registro"
private const val VERSAO_REGISTRO = 1

/** Quantas sessões de cada modo entram no arquivo, das mais recentes para trás. */
const val SESSOES_NO_PACOTE = 20
private const val EVENTOS_NO_PACOTE = 3000

@Serializable data class AparelhoRegistro(
    val versaoApp: String,
    val build: Int,
    val android: Int,
    val modelo: String,
)

/**
 * Arquivo que o usuário envia para análise do app. Não leva conta, chaves, diário nem o ritmo das falas ditadas,
 * que o app promete manter no aparelho.
 */
@Serializable data class PacoteRegistro(
    // Sem valor padrão: o JSON omite campos iguais ao padrão, e estes identificam o arquivo.
    val formato: String,
    val versao: Int,
    val geradoEm: Long,
    val aparelho: AparelhoRegistro,
    val provedores: Map<Papel, TipoProvedorIa>,
    val modelos: Map<Papel, String>,
    val esforcos: Map<Papel, EsforcoRaciocinio>,
    val calibracao: List<GrupoCalibracao>,
    val eventos: List<EventoUso>,
    val conversas: List<SessaoConversa>,
    val analises: List<SessaoAnalise>,
    /** Casos das sessões acima; sem eles não dá para conferir a nota. */
    val casos: List<Caso>,
)

fun montarPacoteRegistro(
    aparelho: AparelhoRegistro,
    config: ConfigApp,
    eventos: List<EventoUso>,
    conversas: List<SessaoConversa>,
    analises: List<SessaoAnalise>,
    casos: List<Caso>,
    agora: Long,
): PacoteRegistro {
    val conversasRecentes = conversas.sortedByDescending { it.atualizadaEm }.take(SESSOES_NO_PACOTE)
    val analisesRecentes = analises.sortedByDescending { it.atualizadaEm }.take(SESSOES_NO_PACOTE)
    val idsCasos = (conversasRecentes.map { it.casoId } + analisesRecentes.map { it.casoId }).toSet()
    return PacoteRegistro(
        formato = FORMATO_REGISTRO,
        versao = VERSAO_REGISTRO,
        geradoEm = agora,
        aparelho = aparelho,
        provedores = config.provedores,
        modelos = config.modelos,
        esforcos = config.esforcos,
        calibracao = resumirCalibracao(analises, conversas),
        eventos = eventos.takeLast(EVENTOS_NO_PACOTE),
        conversas = conversasRecentes.map { it.semRitmo() },
        analises = analisesRecentes,
        casos = casos.filter { it.id in idsCasos },
    )
}

private val jsonPacote = Json { prettyPrint = true }

private val SEGREDOS =
    listOf(
        Regex("""\b(?:sk|xai|gsk)-[A-Za-z0-9_\-]{16,}"""),
        Regex("""\bAIza[A-Za-z0-9_\-]{20,}"""),
        Regex("""\bgh[pousr]_[A-Za-z0-9]{20,}"""),
        Regex("""\beyJ[A-Za-z0-9_\-]{10,}\.[A-Za-z0-9_\-]{10,}(?:\.[A-Za-z0-9_\-]+)?"""),
        Regex("""[\p{L}\p{N}._%+\-]+@[\p{L}\p{N}.\-]+\.\p{L}{2,}"""),
    )

/** Última barreira: cobre chave de acesso ou e-mail que alguém tenha digitado numa fala ou anotação. */
internal fun ocultarSegredos(texto: String): String = SEGREDOS.fold(texto) { atual, padrao -> padrao.replace(atual, "[oculto]") }

/** Filtra texto por texto, antes de escrever o JSON: depois, o escape de uma quebra de linha se misturaria ao segredo. */
private fun ocultarSegredos(elemento: JsonElement): JsonElement =
    when (elemento) {
        is JsonObject -> JsonObject(elemento.mapValues { ocultarSegredos(it.value) })
        is JsonArray -> JsonArray(elemento.map(::ocultarSegredos))
        is JsonPrimitive -> if (elemento.isString) JsonPrimitive(ocultarSegredos(elemento.content)) else elemento
    }

fun codificarPacote(pacote: PacoteRegistro): String = jsonPacote.encodeToString(JsonElement.serializer(), ocultarSegredos(jsonPacote.encodeToJsonElement(PacoteRegistro.serializer(), pacote)))
