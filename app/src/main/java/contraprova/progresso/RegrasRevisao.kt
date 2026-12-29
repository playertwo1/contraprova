package contraprova.progresso

import java.time.ZoneId

const val JANELA_RECORRENCIA = 10

/**
 * Uma única sequência de revisões por origem e referência (B12). Um item já concluído também conta:
 * reabrir uma avaliação ou um comentário antigo não recomeça a sequência de 1, 3 e 7 dias.
 */
fun agendar(
    itens: List<ItemRevisao>,
    origem: OrigemRevisao,
    referencia: String,
    texto: String,
    agora: Long,
    contexto: String? = null,
    novoId: () -> String,
): List<ItemRevisao> {
    if (itens.any { it.origem == origem && it.referencia == referencia }) return itens
    return itens + novoItemRevisao(origem, referencia, texto, agora, contexto, novoId)
}

/**
 * Cria um novo item de revisão somente se ([origem], [referencia]) ainda não estiver em [chavesExistentes],
 * registrando a chave no conjunto para evitar duplicatas no mesmo lote sem copiar listas.
 */
fun agendarSeAusente(
    chavesExistentes: MutableSet<ChaveRevisao>,
    origem: OrigemRevisao,
    referencia: String,
    texto: String,
    agora: Long,
    contexto: String? = null,
    novoId: () -> String,
): ItemRevisao? {
    if (!chavesExistentes.add(ChaveRevisao(origem, referencia))) return null
    return novoItemRevisao(origem, referencia, texto, agora, contexto, novoId)
}

private fun novoItemRevisao(
    origem: OrigemRevisao,
    referencia: String,
    texto: String,
    agora: Long,
    contexto: String?,
    novoId: () -> String,
): ItemRevisao =
    ItemRevisao(
        novoId(),
        origem,
        referencia,
        texto,
        etapa = 0,
        proximaEm = agora + DIA,
        contexto = contexto?.trim()?.takeIf(String::isNotBlank),
        atualizadoEm = agora,
    )

fun concluir(
    item: ItemRevisao,
    agora: Long,
): ItemRevisao =
    when (item.etapa) {
        0 -> item.copy(etapa = 1, proximaEm = agora + 3 * DIA, atualizadoEm = agora)
        1 -> item.copy(etapa = 2, proximaEm = agora + 7 * DIA, atualizadoEm = agora)
        else -> item.copy(etapa = 3, concluido = true, proximaEm = agora, atualizadoEm = agora)
    }

/**
 * Espera até a próxima revisão, na ordem de dificuldade, para a mesma [etapa]:
 * Não lembrei < Lembrei parcialmente < Acertei < Foi fácil.
 * Etapas seguintes alongam a base, sem inverter essa ordem.
 */
fun intervaloDaResposta(
    resposta: RespostaRevisao,
    etapa: Int,
): Long {
    val base = (1L shl etapa.coerceIn(0, 4)) * DIA
    val fator = RespostaRevisao.entries.indexOf(resposta) + 1
    return base * fator
}

/** Rótulo curto da próxima revisão ou conclusão exibido em cada botão de avaliação. */
fun textoIntervalo(
    resposta: RespostaRevisao,
    etapa: Int,
): String {
    val conclui =
        when (resposta) {
            RespostaRevisao.ACERTEI -> etapa + 1 >= 3
            RespostaRevisao.FACIL -> etapa + 2 >= 3
            RespostaRevisao.NAO_LEMBREI, RespostaRevisao.PARCIAL -> false
        }
    if (conclui) return "Conclui"
    val dias = (intervaloDaResposta(resposta, etapa) / DIA).coerceAtLeast(1L)
    return if (dias == 1L) "1 dia" else "$dias dias"
}

/**
 * Registra a resposta, guarda o histórico para a retenção e marca a próxima data pelo intervalo da dificuldade.
 * "Não lembrei" volta à etapa 0. "Acertei" avança uma etapa e "Foi fácil" avança duas; a terceira etapa conclui.
 * "Lembrei parcialmente" não avança. Item já concluído não muda.
 */
fun responder(
    item: ItemRevisao,
    resposta: RespostaRevisao,
    agora: Long,
): ItemRevisao {
    if (item.concluido) return item
    val espera = intervaloDaResposta(resposta, item.etapa)
    val (etapa, concluido) =
        when (resposta) {
            RespostaRevisao.NAO_LEMBREI -> 0 to false
            RespostaRevisao.PARCIAL -> item.etapa to false
            RespostaRevisao.ACERTEI -> {
                val proxima = item.etapa + 1
                if (proxima >= 3) 3 to true else proxima to false
            }
            RespostaRevisao.FACIL -> {
                val proxima = item.etapa + 2
                if (proxima >= 3) 3 to true else proxima to false
            }
        }
    return item.copy(
        etapa = etapa,
        proximaEm = agora + espera,
        concluido = concluido,
        resposta = resposta,
        respostas = item.respostas + resposta,
        atualizadoEm = agora,
    )
}

/** Pergunta mostrada antes da explicação. O [ItemRevisao.texto] fica para depois da resposta. */
fun perguntaDaRevisao(item: ItemRevisao): String =
    when (item.origem) {
        OrigemRevisao.PONTO_CEGO -> {
            val id = item.referencia.substringAfterLast(':').trim()
            val pista =
                rotuloCurtoPonto(id)
                    ?: id.replace('_', ' ').trim().ifBlank { "este ponto" }
            "O que você investigaria sobre $pista?"
        }
        OrigemRevisao.CONVERSA -> "Que outra pergunta você faria no lugar desta fala?"
    }

/** Explicação revelada só depois da resposta. Em revisões antigas é o próprio texto salvo. */
fun explicacaoDaRevisao(item: ItemRevisao): String = item.texto

fun retencaoDe(itens: List<ItemRevisao>): RetencaoRevisao {
    var naoLembrei = 0
    var parcial = 0
    var acertei = 0
    var facil = 0
    for (item in itens) {
        for (resposta in item.respostas) {
            when (resposta) {
                RespostaRevisao.NAO_LEMBREI -> naoLembrei++
                RespostaRevisao.PARCIAL -> parcial++
                RespostaRevisao.ACERTEI -> acertei++
                RespostaRevisao.FACIL -> facil++
            }
        }
    }
    return RetencaoRevisao(
        total = naoLembrei + parcial + acertei + facil,
        naoLembrei = naoLembrei,
        parcial = parcial,
        acertei = acertei,
        facil = facil,
    )
}

fun textoRetencao(retencao: RetencaoRevisao): String {
    if (retencao.total == 0) return "Ainda não há respostas para calcular a retenção."
    val partes =
        RespostaRevisao.entries.joinToString(" · ") { resposta ->
            val n = retencao.contagem(resposta)
            val pct = n * 100 / retencao.total
            "${rotuloResposta(resposta)}: $n de ${retencao.total} ($pct%)"
        }
    return "Retenção · $partes"
}

fun pendentes(
    itens: List<ItemRevisao>,
    agora: Long,
): List<ItemRevisao> = itens.filter { !it.concluido && !it.suspenso && it.proximaEm <= agora }.sortedBy { it.proximaEm }

/** Revisões agendadas para o futuro (não concluídas e não suspensas), opcionalmente limitadas até [ate]. */
fun proximas(
    itens: List<ItemRevisao>,
    agora: Long,
    ate: Long? = null,
): List<ItemRevisao> =
    itens
        .filter { !it.concluido && !it.suspenso && it.proximaEm > agora && (ate == null || it.proximaEm <= ate) }
        .sortedBy { it.proximaEm }

/** Revisões suspensas ainda não concluídas, ordenadas pela próxima data agendada. */
fun suspensas(itens: List<ItemRevisao>): List<ItemRevisao> =
    itens
        .filter { !it.concluido && it.suspenso }
        .sortedBy { it.proximaEm }

/** Adia [item] para o início do próximo dia local sem alterar etapa nem histórico de retenção. */
fun adiarParaAmanha(
    item: ItemRevisao,
    agora: Long,
    zona: ZoneId = ZoneId.systemDefault(),
): ItemRevisao {
    if (item.concluido) return item
    val amanha = inicioDoDia(dataLocal(agora, zona).plusDays(1), zona)
    return item.copy(proximaEm = maxOf(item.proximaEm, amanha), atualizadoEm = agora)
}

/** Marca ou desmarca um item como suspenso. Itens concluídos permanecem inalterados. */
fun alternarSuspensao(
    item: ItemRevisao,
    suspenso: Boolean,
    agora: Long = item.atualizadoEm,
): ItemRevisao = if (item.concluido) item else item.copy(suspenso = suspenso, atualizadoEm = agora)

const val DIAS_ESTUDAR_PROXIMAS = 3

private const val DIA = 24L * 60 * 60 * 1000

const val JANELA_ESTUDAR_PROXIMAS_MS = DIAS_ESTUDAR_PROXIMAS * DIA
