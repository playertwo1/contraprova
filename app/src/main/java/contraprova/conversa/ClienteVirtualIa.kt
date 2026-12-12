package contraprova.conversa

import contraprova.caso.Caso
import contraprova.ia.ErroIa
import contraprova.ia.Papel
import contraprova.ia.ProvedorIa
import kotlinx.serialization.Serializable
import kotlinx.serialization.decodeFromString
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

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
            |fato por fala e nunca repita fato já revelado.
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
        val bruto = try { provedor.gerarJson(Papel.PERSONA, prompt, SCHEMA) }
        catch (e: ErroIa) { throw e }
        val resposta = try { Json.decodeFromString<RespostaTurno>(bruto) }
        catch (_: Exception) { throw ErroIa("A resposta do cliente virtual veio em formato inválido.") }
        if (resposta.resposta.isBlank()) throw ErroIa("A resposta do cliente virtual veio em formato inválido.")
        val idsValidos = caso.fatosOcultos.map { it.id }.toSet()
        return TurnoCliente(resposta.resposta, resposta.fatosRevelados.firstOrNull { it in idsValidos && it !in revelados }?.let(::listOf).orEmpty(),
            resposta.humor, resposta.encerrar.ifBlank { null })
    }

    companion object {
        const val SCHEMA = """{"type":"object","properties":{"resposta":{"type":"string"},"fatosRevelados":{"type":"array","items":{"type":"string"}},"humor":{"type":"string"},"encerrar":{"type":"string"}},"required":["resposta","fatosRevelados","humor","encerrar"],"additionalProperties":false}"""
    }
}

@Serializable private data class RespostaTurno(val resposta: String, val fatosRevelados: List<String>, val humor: String, val encerrar: String)
@Serializable private data class FatoGatilho(val id: String, val descricao: String, val gatilho: String)
