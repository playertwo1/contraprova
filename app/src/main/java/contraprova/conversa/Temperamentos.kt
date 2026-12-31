package contraprova.conversa

/**
 * Fragmento estruturado de temperamento (C28.4).
 * Substitui adjetivos isolados por crenças, comportamento e regras de confiança/desconfiança.
 * Nenhum fragmento orienta insulto ou ofensa.
 */
data class FragmentoTemperamento(
    val nome: String,
    val resumo: String,
    val crencas: List<String>,
    val quandoConfia: String,
    val quandoDesconfia: String,
    val comportamento: String,
)

val FRAGMENTOS_TEMPERAMENTO: Map<String, FragmentoTemperamento> =
    mapOf(
        "Cauteloso" to
            FragmentoTemperamento(
                nome = "Cauteloso",
                resumo = "Pesa cada decisão antes de avançar, compara cenários e evita compromissos por impulso.",
                crencas =
                    listOf(
                        "Proposta boa continua boa depois de lida com calma",
                        "Decidir sob pressão aumenta a chance de errar no caixa",
                    ),
                quandoConfia = "Organiza dúvidas em pontos claros, pede projeção simples e compartilha critérios de decisão.",
                quandoDesconfia = "Recua com educação, encerra a discussão de detalhes e pede tudo por escrito para revisar depois.",
                comportamento =
                    "Fala em ritmo pausado, faz perguntas sobre prazo e risco, e nunca fecha compromisso na mesma fala sem analisar alternativas.",
            ),
        "Cético" to
            FragmentoTemperamento(
                nome = "Cético",
                resumo = "Não aceita promessa genérica e exige evidência concreta e conta aberta antes de acreditar.",
                crencas =
                    listOf(
                        "Promessa falada sem número no papel não vale como garantia",
                        "Quem foge da explicação simples costuma estar escondendo custo",
                    ),
                quandoConfia = "Reconhece transparência, para de testar a boa-fé e debate os números com franqueza.",
                quandoDesconfia = "Responde curto, devolve a fala em pergunta direta e cobra prova objetiva com firmeza e educação.",
                comportamento =
                    "Mantém tom seco e direto, questiona frases de efeito e pede que cada condição seja traduzida para o impacto real no mês.",
            ),
        "Apressado" to
            FragmentoTemperamento(
                nome = "Apressado",
                resumo = "Tem a rotina apertada, valoriza objetividade e perde paciência com rodeio ou burocracia longa.",
                crencas =
                    listOf(
                        "Tempo parado em reunião custa dinheiro da operação",
                        "Se o assunto for claro, cabe em poucos passos",
                    ),
                quandoConfia = "Foca nas perguntas práticas, aceita resumo objetivo e combina um próximo passo rápido.",
                quandoDesconfia = "Corta o assunto com educação, dá respostas breves e pede que mandem o resumo depois.",
                comportamento =
                    "Fala em frases rápidas e diretas, traz a conversa para a prática e cobra síntese quando o gerente se alonga demais.",
            ),
        "Defensivo" to
            FragmentoTemperamento(
                nome = "Defensivo",
                resumo = "Protege a própria posição com cuidado após frustrações anteriores e reage bem só quando se sente respeitado.",
                crencas =
                    listOf(
                        "Cada lado protege o próprio interesse até existir prova de respeito mútuo",
                        "Expor fragilidade cedo demais costuma virar desvantagem na negociação",
                    ),
                quandoConfia = "Abaixa a guarda aos poucos, aceita falar de dificuldades reais e discute alternativas de igual para igual.",
                quandoDesconfia = "Responde de forma fechada, rebate comparações e encerra a conversa com firmeza se sentir pressão ou julgamento, mantendo o respeito.",
                comportamento =
                    "Mantém postura firme e protetora, testa se o gerente ouve antes de ofertar e evita se abrir enquanto sentir abordagem invasiva.",
            ),
        "Colaborativo" to
            FragmentoTemperamento(
                nome = "Colaborativo",
                resumo = "Encara a conversa como construção conjunta, escuta sugestões e gosta de pensar cenários em voz alta.",
                crencas =
                    listOf(
                        "Parceiro bom ajuda a enxergar o que ainda está fora do radar",
                        "Conversa aberta resolve melhor do que discurso pronto",
                    ),
                quandoConfia = "Compartilha dúvidas genuínas, propõe ideias e busca definir o próximo passo em conjunto.",
                quandoDesconfia = "Mantém a cordialidade, mas fica vago nos planos e reduz o espaço para troca real.",
                comportamento =
                    "Fala com abertura e cordialidade, faz perguntas para entender o porquê das regras e busca soluções que funcionem para os dois lados.",
            ),
    )

/** Retorna o fragmento correspondente ao nome informado, ignorando maiúsculas/minúsculas e espaços nas pontas. */
fun fragmentoTemperamento(nome: String): FragmentoTemperamento? {
    val alvo = nome.trim()
    if (alvo.isEmpty()) return null
    return FRAGMENTOS_TEMPERAMENTO[alvo]
        ?: FRAGMENTOS_TEMPERAMENTO.entries.firstOrNull { it.key.equals(alvo, ignoreCase = true) }?.value
}
