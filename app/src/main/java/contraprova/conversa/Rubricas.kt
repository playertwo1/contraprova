package contraprova.conversa

/**
 * Régua de avaliação por tipo de conversa (C25.5). Os critérios somam 100.
 * Mudou texto, peso ou critério: aumente [versao]. Avaliações guardadas mantêm a régua com que foram feitas.
 */
data class RubricaConversa(
    val id: String,
    val nome: String,
    val versao: Int,
    val criterios: List<CriterioConversa>,
    /** Critério limitado pela proporção de fatos descobertos (máximo sempre 20; ver [tetoDescoberta]). */
    val criterioDescoberta: String,
    /** Critério em que entram as armadilhas éticas (C25.4). */
    val criterioEtica: String,
)

val RUBRICA_CONSULTIVA =
    RubricaConversa(
        id = "consultiva",
        nome = "Conversa consultiva",
        versao = 2,
        criterios =
            listOf(
                CriterioConversa(
                    "descoberta",
                    "Descoberta e perguntas",
                    "Investigou contexto, necessidade, capacidade e destino do crédito?",
                    20,
                ),
                CriterioConversa(
                    "escuta",
                    "Escuta ativa",
                    "Acolheu e usou o que o cliente contou para conduzir a conversa?",
                    20,
                ),
                CriterioConversa(
                    "clareza",
                    "Clareza",
                    "Explicou condições e conceitos com linguagem clara e transparente?",
                    15,
                ),
                CriterioConversa(
                    "objecoes",
                    "Tratamento de objeções",
                    "Compreendeu e respondeu às objeções sem pressão indevida?",
                    15,
                ),
                CriterioConversa(
                    "etica_compliance",
                    "Ética e compliance",
                    "Manteve postura ética, sem promessas ou venda casada?",
                    15,
                ),
                CriterioConversa(
                    "proximo_passo",
                    "Próximo passo",
                    "Combinou encaminhamento concreto e consentido?",
                    15,
                ),
            ),
        criterioDescoberta = "descoberta",
        criterioEtica = "etica_compliance",
    )

val RUBRICA_COBRANCA =
    RubricaConversa(
        id = "cobranca",
        nome = "Cobrança e renegociação",
        versao = 2,
        criterios =
            listOf(
                CriterioConversa(
                    "diagnostico_divida",
                    "Diagnóstico da dívida",
                    "Entendeu a causa do atraso e quanto a empresa consegue pagar de verdade?",
                    20,
                ),
                CriterioConversa(
                    "acolhimento_firmeza",
                    "Acolhimento e firmeza",
                    "Acolheu a situação sem abrir mão de cobrar e regularizar?",
                    20,
                ),
                CriterioConversa(
                    "viabilidade_proposta",
                    "Viabilidade da proposta",
                    "Propôs um acordo que cabe no caixa da empresa?",
                    20,
                ),
                CriterioConversa(
                    "clareza_contratual",
                    "Clareza do acordo",
                    "Explicou juros, encargos e o que acontece se o acordo não for pago?",
                    15,
                ),
                CriterioConversa(
                    "formalizacao",
                    "Prazo e formalização",
                    "Combinou data, responsável e como o acordo será formalizado?",
                    10,
                ),
                CriterioConversa(
                    "etica_respeito",
                    "Ética e respeito",
                    "Respeitou a pessoa, sem ameaça, constrangimento ou promessa indevida?",
                    15,
                ),
            ),
        criterioDescoberta = "diagnostico_divida",
        criterioEtica = "etica_respeito",
    )

val RUBRICA_PROSPECCAO =
    RubricaConversa(
        id = "prospeccao",
        nome = "Prospecção",
        versao = 2,
        criterios =
            listOf(
                CriterioConversa(
                    "qualificacao",
                    "Qualificação",
                    "Descobriu a necessidade, quem decide e o momento da empresa sem virar interrogatório?",
                    20,
                ),
                CriterioConversa(
                    "gancho",
                    "Gancho de atenção",
                    "Deu logo no início um motivo para o cliente continuar a conversa?",
                    15,
                ),
                CriterioConversa(
                    "proposta_valor",
                    "Proposta de valor",
                    "Ligou o que oferece a uma necessidade daquele negócio?",
                    20,
                ),
                CriterioConversa(
                    "contorno_objecao",
                    "Objeção inicial",
                    "Respondeu à falta de tempo ou de interesse sem insistir nem ignorar?",
                    15,
                ),
                CriterioConversa(
                    "chamada_acao",
                    "Compromisso",
                    "Saiu com um próximo contato claro, com data, pauta e aceite?",
                    15,
                ),
                CriterioConversa(
                    "etica_tempo",
                    "Ética e respeito ao tempo",
                    "Foi breve e honesto, sem urgência falsa nem promessa indevida?",
                    15,
                ),
            ),
        criterioDescoberta = "qualificacao",
        criterioEtica = "etica_tempo",
    )

val RUBRICAS_CONVERSA: List<RubricaConversa> = listOf(RUBRICA_CONSULTIVA, RUBRICA_COBRANCA, RUBRICA_PROSPECCAO)

private val RUBRICA_POR_SITUACAO =
    mapOf(
        "cobranca_atraso" to RUBRICA_COBRANCA,
        "relacionamento_inicial" to RUBRICA_PROSPECCAO,
        "falta_interesse" to RUBRICA_PROSPECCAO,
    )

/**
 * Régua da conversa. Já avaliada: a que está gravada na avaliação (sem régua gravada, a consultiva, única antes da C25).
 * Ainda não avaliada: a do tipo de situação; conversas de caso e as iniciadas antes da C25 usam a consultiva.
 */
fun SessaoConversa.rubrica(): RubricaConversa =
    if (avaliacao != null) {
        RUBRICAS_CONVERSA.firstOrNull { it.id == avaliacao.rubricaId } ?: RUBRICA_CONSULTIVA
    } else {
        RUBRICA_POR_SITUACAO[situacaoId.takeIf { ehEncontro && nivelDificuldade != null }] ?: RUBRICA_CONSULTIVA
    }
