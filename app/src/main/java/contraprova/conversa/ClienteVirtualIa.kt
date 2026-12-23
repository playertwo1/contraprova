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

class ClienteVirtualIa(
    private val provedor: ProvedorIa,
) : ClienteVirtual {
    override val limiteFalas: Int = 12

    override suspend fun responder(
        caso: Caso,
        sessao: SessaoConversa,
        texto: String,
    ): TurnoCliente {
        // A tela já inclui a fala atual como última mensagem; ela não conta contra o limite.
        val atualIncluida =
            sessao.mensagens.lastOrNull()?.let { it.autor == Autor.GERENTE && it.texto == texto } ==
                true
        val falasAnteriores =
            sessao.mensagens.count { it.autor == Autor.GERENTE } - if (atualIncluida) 1 else 0
        if (sessao.encerramento != null ||
            sessao.avaliacao != null ||
            falasAnteriores >= limiteFalas
        ) {
            throw ErroIa("A conversa já foi encerrada ou atingiu o limite de falas.")
        }
        val persona = sessao.persona ?: throw ErroIa("Gere a persona antes de iniciar a conversa.")
        val revelados = sessao.fatosRevelados.toSet()
        val prompt =
            """
            |[PAPEL E POSTURA]
            |Você interpreta o(a) cliente fictício(a) descrito(a) em PERSONA em uma conversa de crédito PJ com um gerente de relacionamento, em português do Brasil (pt-BR).
            |Permaneça integralmente no personagem: aja como um(a) empresário(a) ou gestor(a) real defendendo os interesses do negócio, sem agir como assistente, professor(a) ou avaliador(a) do gerente.
            |
            |[FALA DE GENTE]
            |Estas regras mudam só o jeito de falar. As regras de fidelidade e de revelação abaixo prevalecem.
            |$REGRAS_FALA_HUMANA
            |- Siga o estiloFala da PERSONA. Se houver frase de exemplo entre aspas, ela serve só para o tom: não a copie nem trate o conteúdo dela como fato.
            |- O tamanho acompanha o momento: cumprimento, confirmação ou pergunta simples pede uma frase curta. Só passe de três frases quando o assunto exigir explicação.
            |- Conversa fiada recebe conversa fiada: reaja com uma frase leve, sem número nem fato novo sobre a empresa. "Não tenho esse número" só cabe quando pediram um número.
            |- Responda ao que foi perguntado e pare. Não recite o dossiê nem emende justificativa que ninguém pediu.
            |- Diga números como quem lembra de cabeça ("quase dez mil", "uns 45 dias"), sem mudar a ordem de grandeza. Dê o valor exato quando o gerente pedir o valor exato.
            |- Nem toda fala termina em pergunta. Pergunte só quando a dúvida nascer da FALA ATUAL e não repita pergunta ou objeção já feita no HISTÓRICO, a menos que o gerente a tenha ignorado.
            |- Quando couber, hesite, corrija-se no meio, brinque ou mostre pressa, mas não em toda fala. Demonstre o humor pelo jeito de falar, sem descrevê-lo ("fico mais tranquilo porque você explicou").
            |
            |[REAÇÃO AO GERENTE]
            |- Reaja de modo coerente ao tom do gerente: demonstre abertura quando o gerente escuta com empatia e explica com clareza; demonstre cautela ou resistência realista diante de pressa, jargão bancário confuso, pressão ou promessas vagas.
            |- Quando o gerente usar termo técnico sem explicar ou fizer proposta pouco clara, faça uma pergunta curta de esclarecimento no papel de cliente (ex.: impacto na parcela, carência, garantia ou prazo).
            |
            |[FIDELIDADE AO CONTEXTO E ANTI-ALUCINAÇÃO]
            |- Use SOMENTE informações sustentadas pelo DOSSIÊ, pela PERSONA, pelo HISTÓRICO e pelos fatos ocultos já revelados.
            |- NUNCA invente números, contratos, taxas, regras bancárias, saldos ou acontecimentos que não estejam no contexto fornecido.
            |- Se o gerente perguntar um dado específico que não existe no dossiê nem corresponde a um fato oculto, responda naturalmente no personagem dizendo que não tem esse número exato de cabeça ou que precisa confirmar com a contabilidade/sócio, sem fabricar dados.
            |
            |[REGRAS ESTRITAS DE REVELAÇÃO DE FATOS OCULTOS]
            |- Nunca ajude o gerente dando dicas do que perguntar, nunca revele fatos por iniciativa própria e nunca aproveite a resposta para emendar outro assunto.
            |- Revele somente o fato cujo gatilho corresponda ao assunto da FALA ATUAL do gerente; a correspondência é semântica e vale também quando o gerente chega ao assunto de forma indireta, sem exigir palavras exatas.
            |- Uma pergunta genérica ("tem algum risco?", "conte mais", "está tudo bem?") NÃO revela nenhum fato.
            |- Nunca revele mais de um fato por fala e nunca repita fato cujo id já esteja em IDS JÁ REVELADOS.
            |- Declare em fatosRevelados exatamente o id do fato que a resposta conta e NÃO conte nem insinue no texto nenhum fato oculto que não declarar em fatosRevelados.
            |- Exemplo fictício (revela): gatilho "destino do lucro"; gerente pergunta onde foi aplicado o lucro -> revele esse fato e declare seu id em fatosRevelados.
            |- Exemplo fictício (não revela): gatilho "canais de venda"; gerente pergunta sobre adiantamentos -> não revele, mesmo que pareça conveniente emendar esse assunto na resposta.
            |
            |[ENCAMINHAMENTO E ENCERRAMENTO]
            |- Quando a conversa caminhar para um desfecho construtivo, confirme ou peça clareza sobre o próximo passo prático (documentos a enviar, prazo de retorno ou condições a validar) antes de encerrar.
            |- Preencha encerrar com um motivo curto e claro quando houver acordo/encaminhamento natural concluído, ou diante de pressão indevida, desrespeito, venda casada ou promessa suspeita.
            |- Use encerrar="" enquanto a conversa continuar aberta.
            |
            |[CONTEXTO DA SESSÃO]
            |PERSONA: ${Json.encodeToString(persona)}
            |DOSSIÊ: ${Json.encodeToString(caso)}
            |HISTÓRICO: ${Json.encodeToString(sessao.mensagens)}
            |FATOS OCULTOS E GATILHOS: ${Json.encodeToString(
                caso.fatosOcultos.map {
                    FatoGatilho(it.id, it.descricao, it.gatilho)
                },
            )}
            |IDS JÁ REVELADOS: ${Json.encodeToString(revelados.toList())}
            |FALA ATUAL DO GERENTE: $texto
            |
            |[FORMATO DE SAÍDA]
            |Responda somente JSON estrito conforme o schema, sem texto adicional e sem propriedades extras.
            """.trimMargin()
        // Fala que declara mais de um fato oculto, ou que conta no texto um fato não declarado, é rejeitada e regenerada.
        var correcao = ""
        repeat(TENTATIVAS_REVELACAO) {
            val resposta = lerResposta(provedor.gerarJson(Papel.PERSONA, prompt + correcao, SCHEMA))
            val problema =
                problemaRevelacao(
                    resposta.resposta,
                    resposta.fatosRevelados,
                    caso.fatosOcultos,
                    revelados,
                )
            if (problema == null) {
                val idsValidos = caso.fatosOcultos.map { it.id }.toSet()
                return TurnoCliente(
                    resposta.resposta,
                    resposta.fatosRevelados
                        .firstOrNull {
                            it in
                                idsValidos &&
                                it !in revelados
                        }?.let(::listOf)
                        .orEmpty(),
                    resposta.humor,
                    motivoEncerramento(resposta.encerrar),
                )
            }
            correcao =
                "\nA TENTATIVA ANTERIOR FOI REJEITADA: $problema. Responda de novo revelando no máximo um fato, somente se o gatilho corresponder à fala atual, e sem contar no texto nenhum fato que não declarar."
        }
        throw ErroIa(
            "O cliente virtual não conseguiu responder sem revelar fatos em excesso. Tente enviar a fala de novo.",
            TipoErroIa.OUTRO,
        )
    }

    private fun lerResposta(bruto: String): RespostaTurno {
        val resposta =
            try {
                Json.decodeFromString<RespostaTurno>(bruto)
            } catch (
                _: Exception,
            ) {
                throw ErroIa("A resposta do cliente virtual veio em formato inválido.")
            }
        if (resposta.resposta.isBlank()) {
            throw ErroIa(
                "A resposta do cliente virtual veio em formato inválido.",
            )
        }
        return resposta
    }

    companion object {
        /** Versão do prompt (M07); incremente ao mudar o texto do prompt de cliente virtual. */
        const val VERSAO_PROMPT = "cliente-virtual-v4"
        const val SCHEMA = """{"type":"object","properties":{"resposta":{"type":"string"},"fatosRevelados":{"type":"array","items":{"type":"string"}},"humor":{"type":"string"},"encerrar":{"type":"string"}},"required":["resposta","fatosRevelados","humor","encerrar"],"additionalProperties":false}"""
    }
}

/**
 * Jeito de falar comum às falas escritas pela IA (cliente e sugestão do treinador).
 * Padrões adaptados para fala em pt-BR de https://github.com/blader/humanizer (MIT, Siqi Chen).
 */
internal const val REGRAS_FALA_HUMANA =
    """- Escreva como quem fala, não como quem redige: palavras comuns e frases que alguém diria em voz alta.
- Comece pela resposta ou pela reação. Não elogie a pergunta, não repita o que o outro acabou de dizer e não anuncie o que vai falar ("a verdade é que", "vou ser sincero").
- Evite "não é só X, é Y", trio de itens para soar completo e frase de efeito ou moral no fim.
- Evite palavra de relatório ("crucial", "robusto", "viabilizar", "alinhado", "adicionalmente") e fecho de atendente ("fico à disposição", "espero ter ajudado").
- Não use travessão, negrito, lista nem emoji.
- Não force gíria, erro de português nem frase picada só para parecer informal."""

/** Quantas vezes a IA pode ser chamada para uma mesma fala antes de desistir de uma revelação válida. */
internal const val TENTATIVAS_REVELACAO = 3

/**
 * Devolve o motivo da rejeição, ou null se a fala é aceitável: no máximo um fato oculto novo declarado
 * e nenhum fato oculto ainda não revelado contado no texto sem estar declarado (texto x ids divergentes).
 * A checagem do texto é literal (descrição do fato); a correspondência semântica com o gatilho fica no prompt.
 */
internal fun problemaRevelacao(
    texto: String,
    declarados: List<String>,
    fatosOcultos: List<FatoOculto>,
    jaRevelados: Set<String>,
): String? {
    val idsValidos = fatosOcultos.map { it.id }.toSet()
    val novos = declarados.filter { it in idsValidos && it !in jaRevelados }.distinct()
    if (novos.size >
        1
    ) {
        return "declarou mais de um fato oculto na mesma fala (${novos.joinToString()})"
    }
    val normalizado = normalizarRevelacao(texto)
    val vazados =
        fatosOcultos.filter { fato ->
            val descricao = normalizarRevelacao(fato.descricao)
            fato.id !in jaRevelados &&
                fato.id !in novos &&
                descricao.length >= 12 &&
                descricao in normalizado
        }
    if (vazados.isNotEmpty()) {
        return "o texto da fala conta fato oculto que não foi declarado (${vazados.joinToString {
            it.id
        }})"
    }
    return null
}

/** "false", "não" e "null" mantêm a conversa aberta. Qualquer outro texto é o motivo do encerramento. */
internal fun motivoEncerramento(encerrar: String): String? {
    val normalizado =
        Normalizer
            .normalize(
                encerrar.trim(),
                Normalizer.Form.NFD,
            ).replace("\\p{M}+".toRegex(), "")
            .lowercase()
    return if (normalizado == "" ||
        normalizado == "false" ||
        normalizado == "nao" ||
        normalizado == "null"
    ) {
        null
    } else {
        encerrar.trim()
    }
}

private fun normalizarRevelacao(s: String) =
    Normalizer
        .normalize(s, Normalizer.Form.NFD)
        .replace("\\p{M}+".toRegex(), "")
        .lowercase()
        .replace("[^a-z0-9]+".toRegex(), " ")
        .trim()

@Serializable private data class RespostaTurno(
    val resposta: String,
    val fatosRevelados: List<String>,
    val humor: String,
    val encerrar: String,
)

@Serializable private data class FatoGatilho(
    val id: String,
    val descricao: String,
    val gatilho: String,
)
