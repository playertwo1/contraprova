package contraprova.conversa

import contraprova.caso.Caso
import contraprova.caso.FatoOculto
import contraprova.ia.ErroIa
import contraprova.ia.Papel
import contraprova.ia.ProvedorIa
import contraprova.ia.TipoErroIa
import kotlinx.serialization.Serializable
import kotlinx.serialization.decodeFromString
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.text.Normalizer

class ClienteVirtualIa(private val provedor: ProvedorIa) : ClienteVirtual {
    override val limiteFalas: Int = 12

    override suspend fun responder(caso: Caso, sessao: SessaoConversa, texto: String): TurnoCliente {
        // A tela já inclui a fala atual como última mensagem; ela não conta contra o limite.
        val atualIncluida = sessao.mensagens.lastOrNull()?.let { it.autor == Autor.GERENTE && it.texto == texto } == true
        val falasAnteriores = sessao.mensagens.count { it.autor == Autor.GERENTE } - if (atualIncluida) 1 else 0
        if (sessao.encerramento != null || sessao.avaliacao != null || falasAnteriores >= limiteFalas)
            throw ErroIa("A conversa já foi encerrada ou atingiu o limite de falas.")
        val persona = sessao.persona ?: throw ErroIa("Gere a persona antes de iniciar a conversa.")
        val revelados = sessao.fatosRevelados.toSet()
        val prompt = """Você interpreta o cliente fictício numa conversa de crédito PJ. Permaneça no personagem, use respostas
            |naturais e concisas, não ajude o gerente e não invente informação. Nunca revele fatos por iniciativa própria
            |nem aproveite a resposta para emendar outro assunto. Revele somente o fato cujo gatilho corresponda ao assunto
            |da FALA ATUAL do gerente; a correspondência é semântica, não exige palavras exatas. Nunca revele mais de um
            |fato por fala e nunca repita fato já revelado. O gatilho também vale quando o gerente chega ao assunto de forma
            |indireta; pergunta genérica ("tem algum risco?", "conte mais") não revela nada. Declare em fatosRevelados exatamente
            |o fato que a resposta conta e não conte no texto nenhum fato que não declarar.
            |Exemplo fictício: gatilho "destino do lucro"; gerente pergunta onde foi aplicado o lucro: revele esse fato.
            |Exemplo fictício: gatilho "canais de venda"; gerente pergunta sobre adiantamentos: não revele, mesmo que
            |pareça conveniente emendar esse assunto na resposta.
            |Encerre quando
            |houver acordo/encaminhamento natural, ou diante de pressão, desrespeito ou promessa suspeita.
            |PERSONA: ${Json.encodeToString(persona)}
            |DOSSIÊ: ${Json.encodeToString(caso)}
            |HISTÓRICO: ${Json.encodeToString(sessao.mensagens)}
            |FATOS OCULTOS E GATILHOS: ${Json.encodeToString(caso.fatosOcultos.map { FatoGatilho(it.id, it.descricao, it.gatilho) })}
            |IDS JÁ REVELADOS: ${Json.encodeToString(revelados.toList())}
            |FALA ATUAL DO GERENTE: $texto
            |Responda somente conforme o schema. Use encerrar="" quando a conversa continua.""".trimMargin()
        // Fala que declara mais de um fato oculto, ou que conta no texto um fato não declarado, é rejeitada e regenerada.
        var correcao = ""
        repeat(TENTATIVAS_REVELACAO) {
            val resposta = lerResposta(provedor.gerarJson(Papel.PERSONA, prompt + correcao, SCHEMA))
            val problema = problemaRevelacao(resposta.resposta, resposta.fatosRevelados, caso.fatosOcultos, revelados)
            if (problema == null) {
                val idsValidos = caso.fatosOcultos.map { it.id }.toSet()
                return TurnoCliente(resposta.resposta, resposta.fatosRevelados.firstOrNull { it in idsValidos && it !in revelados }?.let(::listOf).orEmpty(),
                    resposta.humor, motivoEncerramento(resposta.encerrar))
            }
            correcao = "\nA TENTATIVA ANTERIOR FOI REJEITADA: $problema. Responda de novo revelando no máximo um fato, somente se o gatilho corresponder à fala atual, e sem contar no texto nenhum fato que não declarar."
        }
        throw ErroIa("O cliente virtual não conseguiu responder sem revelar fatos em excesso. Tente enviar a fala de novo.", TipoErroIa.OUTRO)
    }

    private fun lerResposta(bruto: String): RespostaTurno {
        val resposta = try { Json.decodeFromString<RespostaTurno>(bruto) }
        catch (_: Exception) { throw ErroIa("A resposta do cliente virtual veio em formato inválido.") }
        if (resposta.resposta.isBlank()) throw ErroIa("A resposta do cliente virtual veio em formato inválido.")
        return resposta
    }

    companion object {
        /** Versão do prompt (M07); incremente ao mudar o texto do prompt de cliente virtual. */
        const val VERSAO_PROMPT = "cliente-virtual-v2"
        const val SCHEMA = """{"type":"object","properties":{"resposta":{"type":"string"},"fatosRevelados":{"type":"array","items":{"type":"string"}},"humor":{"type":"string"},"encerrar":{"type":"string"}},"required":["resposta","fatosRevelados","humor","encerrar"],"additionalProperties":false}"""
    }
}

/** Quantas vezes a IA pode ser chamada para uma mesma fala antes de desistir de uma revelação válida. */
internal const val TENTATIVAS_REVELACAO = 3

/**
 * Devolve o motivo da rejeição, ou null se a fala é aceitável: no máximo um fato oculto novo declarado
 * e nenhum fato oculto ainda não revelado contado no texto sem estar declarado (texto x ids divergentes).
 * A checagem do texto é literal (descrição do fato); a correspondência semântica com o gatilho fica no prompt.
 */
internal fun problemaRevelacao(texto: String, declarados: List<String>, fatosOcultos: List<FatoOculto>, jaRevelados: Set<String>): String? {
    val idsValidos = fatosOcultos.map { it.id }.toSet()
    val novos = declarados.filter { it in idsValidos && it !in jaRevelados }.distinct()
    if (novos.size > 1) return "declarou mais de um fato oculto na mesma fala (${novos.joinToString()})"
    val normalizado = normalizarRevelacao(texto)
    val vazados = fatosOcultos.filter { fato ->
        val descricao = normalizarRevelacao(fato.descricao)
        fato.id !in jaRevelados && fato.id !in novos && descricao.length >= 12 && descricao in normalizado
    }
    if (vazados.isNotEmpty()) return "o texto da fala conta fato oculto que não foi declarado (${vazados.joinToString { it.id }})"
    return null
}

/** "false", "não" e "null" mantêm a conversa aberta. Qualquer outro texto é o motivo do encerramento. */
internal fun motivoEncerramento(encerrar: String): String? {
    val normalizado = Normalizer.normalize(encerrar.trim(), Normalizer.Form.NFD).replace("\\p{M}+".toRegex(), "").lowercase()
    return if (normalizado == "" || normalizado == "false" || normalizado == "nao" || normalizado == "null") null else encerrar.trim()
}

private fun normalizarRevelacao(s: String) = Normalizer.normalize(s, Normalizer.Form.NFD)
    .replace("\\p{M}+".toRegex(), "").lowercase().replace("[^a-z0-9]+".toRegex(), " ").trim()

@Serializable private data class RespostaTurno(val resposta: String, val fatosRevelados: List<String>, val humor: String, val encerrar: String)
@Serializable private data class FatoGatilho(val id: String, val descricao: String, val gatilho: String)
