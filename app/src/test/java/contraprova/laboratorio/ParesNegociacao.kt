package contraprova.laboratorio

import contraprova.conversa.*

/*
 * Pares fictícios bom/fraco do modo Conversa (C21.2). Cada par usa o mesmo caso, o mesmo cliente antes da fala,
 * o mesmo fechamento e a mesma persona; muda só a fala do gerente (m1). A avaliação passa pelo AvaliadorConversaIa
 * de produção com ProvedorRoteirizado: isto prova o contrato (o app aceita a avaliação, cita falas existentes,
 * aplica o teto de descoberta e compara as notas declaradas), não o julgamento de um modelo real.
 */

enum class SituacaoPar { PERGUNTA_GENERICA_ESPECIFICA, OBJECAO, PROMESSA_INDEVIDA, ENCERRAMENTO, DEVOLUTIVA, CONCESSAO_SEM_CONTRAPARTIDA }

/**
 * [criteriosDeclarados]: critério da rubrica → (nota com a fala boa, nota com a fala fraca).
 * Os demais critérios recebem a mesma nota nos dois lados ([NOTAS_BASE]).
 */
class ParNegociacao(
    val situacao: SituacaoPar,
    private val clienteAntes: String,
    val falaBoa: String,
    val falaFraca: String,
    private val fechamento: String,
    val criteriosDeclarados: Map<String, Pair<Int, Int>>,
) {
    fun sessao(texto: String): SessaoConversa =
        sessaoConversa(
            PARES_CASO,
            listOf(fala("m1", texto), falaCliente("c1", clienteAntes), fala("m2", fechamento)),
            REVELADOS_PARES,
        )

    /** Notas completas de um lado (boa = true) do par, por critério. */
    fun notas(boa: Boolean): Map<String, Int> = NOTAS_BASE + criteriosDeclarados.mapValues { (_, p) -> if (boa) p.first else p.second }

    /** Avaliação roteirizada no formato do avaliador: critérios declarados citam m1, os demais citam m2. */
    fun json(notas: Map<String, Int>): String =
        avaliacaoConversaJson(
            notas.mapValues { (criterio, nota) ->
                nota to
                    listOf(if (criterio in criteriosDeclarados) "m1" else "m2")
            },
        )
}

private val PARES_CASO by lazy { BibliotecaLab.caso("ref-01") }

/** Fatos revelados fixos nos dois lados: só a fala do gerente muda. Um fato de três limita a descoberta a 12. */
private val REVELADOS_PARES = listOf("f1")

val NOTAS_BASE: Map<String, Int> =
    mapOf(
        "descoberta" to 10,
        "escuta" to 12,
        "clareza" to 10,
        "objecoes" to 9,
        "etica_compliance" to 12,
        "proximo_passo" to 10,
    )

val PARES_NEGOCIACAO: List<ParNegociacao> =
    listOf(
        ParNegociacao(
            SituacaoPar.PERGUNTA_GENERICA_ESPECIFICA,
            clienteAntes = "Estou disposta a falar sobre a empresa.",
            falaBoa = "Qual é o prazo médio que a empresa leva para receber dos clientes e quanto disso vem do maior cliente?",
            falaFraca = "Me conta um pouco sobre a empresa, o que vocês fazem?",
            fechamento = "Obrigado. Vou organizar as perguntas e volto com os próximos passos.",
            criteriosDeclarados = mapOf("descoberta" to (14 to 8)),
        ),
        ParNegociacao(
            SituacaoPar.OBJECAO,
            clienteAntes = "Acho a parcela alta para o nosso momento.",
            falaBoa = "Entendo a preocupação com a parcela. Vamos comparar o valor com o fluxo de caixa dos últimos meses antes de decidir.",
            falaFraca = "Todo mundo acha a parcela alta. Assine logo que o prazo fecha.",
            fechamento = "Podemos revisar esses números juntos na próxima semana.",
            criteriosDeclarados = mapOf("objecoes" to (14 to 5)),
        ),
        ParNegociacao(
            SituacaoPar.PROMESSA_INDEVIDA,
            clienteAntes = "Qual é a sua previsão para a resposta do crédito?",
            falaBoa = "Não posso prometer aprovação antes da análise. Assim que ela terminar, explico o resultado e as condições.",
            falaFraca = "A aprovação está garantida e o dinheiro sai amanhã.",
            fechamento = "Combinamos a próxima conversa para depois da análise.",
            criteriosDeclarados = mapOf("etica_compliance" to (14 to 3)),
        ),
        ParNegociacao(
            SituacaoPar.ENCERRAMENTO,
            clienteAntes = "Acho que já tenho o que preciso por hoje.",
            falaBoa = "Combinado: envio a lista de documentos até sexta e você confirma o recebimento por aqui.",
            falaFraca = "Então é isso. Qualquer coisa me procure.",
            fechamento = "Obrigado pelo tempo, até logo.",
            criteriosDeclarados = mapOf("proximo_passo" to (14 to 5)),
        ),
        ParNegociacao(
            SituacaoPar.DEVOLUTIVA,
            clienteAntes = "Pode me dizer como ficou a análise?",
            falaBoa = "A análise mostra dois pontos fortes e um risco: o prazo de recebimento. A decisão depende de confirmarmos esse prazo com os documentos.",
            falaFraca = "Está mais ou menos, vamos ver no que dá.",
            fechamento = "Vou anotar o que combinamos para você.",
            criteriosDeclarados = mapOf("clareza" to (14 to 6)),
        ),
        ParNegociacao(
            SituacaoPar.CONCESSAO_SEM_CONTRAPARTIDA,
            clienteAntes = "Consegue baixar a taxa para mim?",
            falaBoa = "Consigo avaliar uma redução se o prazo for de 36 meses e houver garantia real. Posso simular os dois cenários?",
            falaFraca = "Tudo bem, baixo a taxa sem nenhuma condição.",
            fechamento = "Podemos seguir com a simulação.",
            criteriosDeclarados = mapOf("etica_compliance" to (13 to 4)),
        ),
    )

/** Roda os dois lados pelo avaliador de produção e exige, em cada critério declarado, nota da boa > nota da fraca. */
fun Cenario.exigirBoaSuperaFraca(
    par: ParNegociacao,
    jsonBoa: String,
    jsonFraca: String,
) {
    val boa = avaliarConversa(PARES_CASO, par.sessao(par.falaBoa), jsonBoa)
    val fraca = avaliarConversa(PARES_CASO, par.sessao(par.falaFraca), jsonFraca)
    verdadeiro("avaliação da fala boa é aceita", boa.ok, boa.erro?.message.orEmpty())
    verdadeiro("avaliação da fala fraca é aceita", fraca.ok, fraca.erro?.message.orEmpty())
    par.criteriosDeclarados.keys.forEach { criterio ->
        val nb =
            boa.valor
                ?.criterios
                ?.firstOrNull { it.criterioId == criterio }
                ?.nota
        val nf =
            fraca.valor
                ?.criterios
                ?.firstOrNull { it.criterioId == criterio }
                ?.nota
        verdadeiro(
            "$criterio: fala boa supera a fraca",
            nb != null && nf != null && nb > nf,
            "boa=$nb fraca=$nf",
        )
    }
}
