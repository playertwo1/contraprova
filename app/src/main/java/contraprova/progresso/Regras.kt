package contraprova.progresso

import contraprova.analise.SessaoAnalise
import contraprova.conversa.SessaoConversa
import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.temporal.TemporalAdjusters

/** Metas e limites da D9 (questionário, D9 e D12). Todos os tempos em milissegundos. */
const val META_SESSOES_SEMANA = 3
const val DIAS_CICLO = 28
private const val MINUTO_MS = 60_000L
const val FAIXA_MIN_MS = 10 * MINUTO_MS
const val FAIXA_MAX_MS = 20 * MINUTO_MS

/** Pausa em segundo plano acima disto não conta como tempo ativo; até este valor (inclusive) conta. */
const val PAUSA_LONGA_MS = 5 * MINUTO_MS
const val JANELA_RECORRENCIA = 10
const val MINIMO_RECORRENCIA = 3

/** Casos novos com mapa até o fim da semana 4 para comparar recorrência; abaixo disso a amostra é insuficiente. */
const val AMOSTRA_MINIMA_RECORRENCIA = 10

/** Casos com contraprova para avaliar a meta de 1 em 4; abaixo disso a amostra é insuficiente. */
const val AMOSTRA_MINIMA_CONTRAPROVA = 4
const val META_CONTRAPROVA = 0.25

/** A D9 pede uma anotação de uso no trabalho; o plano fixa a meta em ao menos uma entrada no ciclo. */
const val META_ENTRADAS_DIARIO = 1

/** Recorrência entre os dez casos novos mais recentes. Primeiro mapa de cada casoId tem precedência. */
fun recorrentes(
    mapas: List<MapaPontosCegos>,
    casosNovos: Set<String>,
): Set<String> {
    val unicos =
        mapas
            .asSequence()
            .filter { it.casoId in casosNovos }
            .sortedBy { it.geradoEm }
            .distinctBy { it.casoId }
            .toList()
            .takeLast(JANELA_RECORRENCIA)
    return unicos
        .flatMap { it.esquecidosAplicaveis() }
        .groupingBy { it }
        .eachCount()
        .filterValues { it >= MINIMO_RECORRENCIA }
        .keys
}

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

/**
 * Ids da primeira análise avaliada de cada caso. Uma conversa com [SessaoConversa.tentativaDe]
 * é repetição e não entra, mesmo que o id coincida com o de uma análise.
 */
fun casosNovosIds(
    analises: List<SessaoAnalise>,
    conversas: List<SessaoConversa> = emptyList(),
): Set<String> {
    val repetidas = conversas.filter { !it.tentativaDe.isNullOrBlank() }.map { it.id }.toSet()
    return analises
        .mapNotNull { sessao -> sessao.avaliacao?.let { sessao to it.avaliadaEm } }
        .sortedBy { it.second }
        .map { it.first }
        .filter { it.id !in repetidas }
        .distinctBy { it.casoId }
        .map { it.id }
        .toSet()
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

/**
 * Tempo ativo de uma sessão a partir dos trechos em primeiro plano (B07).
 *
 * **Regra de pausa:** a lacuna entre dois trechos é tempo em segundo plano. Lacuna de até 5 minutos
 * ([PAUSA_LONGA_MS], inclusive) conta como ativa, porque cobre uma consulta rápida a outro app; lacuna maior
 * que 5 minutos é descontada por inteiro. Trechos sobrepostos contam uma vez. Trecho vazio ou invertido é ignorado.
 */
fun tempoAtivoMs(trechos: List<TrechoAtivo>): Long {
    val ordenados = trechos.filter { it.fimMs > it.inicioMs }.sortedBy { it.inicioMs }
    if (ordenados.isEmpty()) return 0L
    var total = 0L
    var inicioBloco = ordenados.first().inicioMs
    var fimBloco = ordenados.first().fimMs
    for (trecho in ordenados.drop(1)) {
        if (trecho.inicioMs <= fimBloco) {
            fimBloco = maxOf(fimBloco, trecho.fimMs)
            continue
        }
        total += fimBloco - inicioBloco
        val pausa = trecho.inicioMs - fimBloco
        if (pausa <= PAUSA_LONGA_MS) total += pausa
        inicioBloco = trecho.inicioMs
        fimBloco = trecho.fimMs
    }
    return total + (fimBloco - inicioBloco)
}

/** Sessão válida para o hábito: de 10:00 a 20:00 minutos ativos, os dois limites inclusive. */
fun naFaixaDeSessao(tempoAtivoMs: Long): Boolean = tempoAtivoMs in FAIXA_MIN_MS..FAIXA_MAX_MS

/** Começa um ciclo de 28 dias no início do dia local de [em]. */
fun novoCiclo(
    em: Long,
    zona: ZoneId,
): CicloProgresso {
    val dia = dataLocal(em, zona)
    return CicloProgresso(
        inicioDoDia(dia, zona),
        inicioDoDia(dia.plusDays(DIAS_CICLO.toLong()), zona),
    )
}

/** Limites `[de, ate)` da semana civil (segunda a domingo) contendo [agora] na [zona] informada. */
internal fun limitesSemanaCivil(
    agora: Long,
    zona: ZoneId = ZoneId.systemDefault(),
): Pair<Long, Long> {
    val inicioSemana =
        dataLocal(
            agora,
            zona,
        ).with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))
    return inicioDoDia(inicioSemana, zona) to inicioDoDia(inicioSemana.plusDays(7), zona)
}

/**
 * Conta sessões avaliadas de 10–20 minutos ativos na semana civil (segunda a domingo) contendo [agora].
 * Sessões sem trecho medido não entram nessa contagem.
 */
fun sessoesNaSemana(
    analises: List<SessaoAnalise>,
    conversas: List<SessaoConversa>,
    agora: Long,
    zona: ZoneId = ZoneId.systemDefault(),
    tempos: Map<String, List<TrechoAtivo>> = emptyMap(),
): Int = sessoesNaSemana(sessoesAvaliadas(analises, conversas, tempos), agora, zona)

internal fun sessoesNaSemana(
    avaliadas: List<SessaoAvaliada>,
    agora: Long,
    zona: ZoneId = ZoneId.systemDefault(),
): Int {
    val (de, ate) = limitesSemanaCivil(agora, zona)
    return avaliadas.count {
        it.avaliadaEm in de until ate &&
            it.tempoMs?.let(::naFaixaDeSessao) == true
    }
}

/**
 * Datas locais em que houve ao menos uma sessão avaliada (análise ou conversa) na [zona] informada.
 */
fun diasPraticados(
    analises: List<SessaoAnalise>,
    conversas: List<SessaoConversa>,
    zona: ZoneId = ZoneId.systemDefault(),
): Set<LocalDate> =
    buildSet {
        analises.forEach { sessao ->
            sessao.avaliacao?.let { add(dataLocal(it.avaliadaEm, zona)) }
        }
        conversas.forEach { sessao ->
            sessao.avaliacao?.let { add(dataLocal(it.avaliadaEm, zona)) }
        }
    }

/** Resultado do cálculo da sequência junto à lista atualizada de datas protegidas (ISO YYYY-MM-DD). */
data class ResultadoSequencia(
    val resumo: ResumoSequencia,
    val diasProtegidosAtualizados: List<String>,
    val houveNovaProtecao: Boolean,
)

/**
 * Calcula sequência diária atual, maior sequência histórica, semanas civis consecutivas na meta
 * e aplica automaticamente até uma proteção semanal (segunda a domingo) quando um único dia
 * interrompe uma sequência ativa.
 */
fun calcularSequencia(
    analises: List<SessaoAnalise>,
    conversas: List<SessaoConversa>,
    agora: Long,
    zona: ZoneId = ZoneId.systemDefault(),
    tempos: Map<String, List<TrechoAtivo>> = emptyMap(),
    diasProtegidosSalvos: List<String> = emptyList(),
): ResultadoSequencia =
    calcularSequencia(
        avaliadas = sessoesAvaliadas(analises, conversas, tempos),
        agora = agora,
        zona = zona,
        diasProtegidosSalvos = diasProtegidosSalvos,
    )

internal fun calcularSequencia(
    avaliadas: List<SessaoAvaliada>,
    agora: Long,
    zona: ZoneId = ZoneId.systemDefault(),
    diasProtegidosSalvos: List<String> = emptyList(),
): ResultadoSequencia {
    val hoje = dataLocal(agora, zona)
    val diasPraticados =
        avaliadas
            .asSequence()
            .map { dataLocal(it.avaliadaEm, zona) }
            .filter { !it.isAfter(hoje) }
            .toSet()

    val protegidosExistentes =
        diasProtegidosSalvos
            .asSequence()
            .mapNotNull { runCatching { LocalDate.parse(it.trim()) }.getOrNull() }
            .filter { !it.isAfter(hoje) && it !in diasPraticados }
            .sorted()
            .distinctBy { inicioSemanaCivil(it) }
            .toCollection(linkedSetOf())

    val semanasComProtecao = protegidosExistentes.mapTo(HashSet()) { inicioSemanaCivil(it) }
    val praticouHoje = hoje in diasPraticados
    val diaCandidato =
        if (praticouHoje) {
            encontrarDiaParaProtecaoAutomatica(hoje, diasPraticados, protegidosExistentes)
        } else {
            null
        }
    val houveNovaProtecao =
        if (diaCandidato != null && inicioSemanaCivil(diaCandidato) !in semanasComProtecao) {
            protegidosExistentes.add(diaCandidato)
            true
        } else {
            false
        }
    val diaPendente =
        if (!praticouHoje) {
            encontrarDiaPendenteParaProtecao(hoje, diasPraticados, protegidosExistentes)
                ?.takeIf { inicioSemanaCivil(it) !in semanasComProtecao }
        } else {
            null
        }

    val diasProtegidosEfetivos: Set<LocalDate> = protegidosExistentes
    val diasProtegidosParaContagem =
        if (diaPendente != null) {
            diasProtegidosEfetivos + diaPendente
        } else {
            diasProtegidosEfetivos
        }
    val diasConsecutivos = contarSequenciaAtual(hoje, diasPraticados, diasProtegidosParaContagem)
    val melhorSequencia = calcularMelhorSequencia(diasPraticados, diasProtegidosEfetivos)
    val semanasNaMeta = contarSemanasConsecutivasNaMeta(avaliadas, hoje, zona)

    val inicioSemanaAtual = inicioSemanaCivil(hoje)
    val diasDaSemana =
        (0L..6L).map { deslocamento ->
            val dia = inicioSemanaAtual.plusDays(deslocamento)
            val estado =
                when {
                    dia in diasPraticados -> EstadoDiaSequencia.PRATICADO
                    dia in diasProtegidosEfetivos -> EstadoDiaSequencia.PROTEGIDO
                    dia == diaPendente -> EstadoDiaSequencia.PROTECAO_PENDENTE
                    else -> EstadoDiaSequencia.VAZIO
                }
            DiaSemanaSequencia(
                diaSemana = dia.dayOfWeek,
                estado = estado,
                ehHoje = dia == hoje,
            )
        }
    val diaProtegidoNaSemana =
        diasProtegidosEfetivos.firstOrNull { inicioSemanaCivil(it) == inicioSemanaAtual }

    val resumo =
        ResumoSequencia(
            diasConsecutivos = diasConsecutivos,
            melhorSequenciaDias = maxOf(melhorSequencia, diasConsecutivos),
            semanasConsecutivasNaMeta = semanasNaMeta,
            praticouHoje = praticouHoje,
            protecaoUsadaNaSemana = diaProtegidoNaSemana != null,
            diaProtecaoNaSemana = diaProtegidoNaSemana?.dayOfWeek,
            protecaoPendenteHoje = diaPendente != null,
            diaProtecaoPendente = diaPendente?.dayOfWeek,
            diasDaSemana = diasDaSemana,
        )
    return ResultadoSequencia(
        resumo = resumo,
        diasProtegidosAtualizados = diasProtegidosEfetivos.sorted().map(LocalDate::toString),
        houveNovaProtecao = houveNovaProtecao,
    )
}

private fun inicioSemanaCivil(dia: LocalDate): LocalDate = dia.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))

/**
 * Identifica um único dia sem prática que pode ser protegido automaticamente após a prática de hoje:
 * percorre para trás a partir de ontem até a primeira lacuna dentro da semana atual (ou ontem)
 * e só protege se o dia imediatamente anterior à lacuna tiver prática.
 */
private fun encontrarDiaParaProtecaoAutomatica(
    hoje: LocalDate,
    diasPraticados: Set<LocalDate>,
    protegidos: Set<LocalDate>,
): LocalDate? {
    if (diasPraticados.isEmpty() || hoje !in diasPraticados) return null
    val ontem = hoje.minusDays(1)
    var cursor = ontem
    val inicioSemanaAtual = inicioSemanaCivil(hoje)
    while (cursor in diasPraticados || cursor in protegidos) {
        cursor = cursor.minusDays(1)
    }
    val dentroDaJanelaElegivel = cursor == ontem || !cursor.isBefore(inicioSemanaAtual)
    return if (dentroDaJanelaElegivel && cursor.minusDays(1) in diasPraticados) {
        cursor
    } else {
        null
    }
}

/**
 * Identifica se ontem é uma lacuna recuperável com a proteção semanal caso o usuário pratique hoje,
 * sem consumir nem gravar a proteção antes da prática de hoje.
 */
private fun encontrarDiaPendenteParaProtecao(
    hoje: LocalDate,
    diasPraticados: Set<LocalDate>,
    protegidos: Set<LocalDate>,
): LocalDate? {
    if (diasPraticados.isEmpty() || hoje in diasPraticados) return null
    val ontem = hoje.minusDays(1)
    return if (ontem !in diasPraticados && ontem !in protegidos && hoje.minusDays(2) in diasPraticados) {
        ontem
    } else {
        null
    }
}

private fun contarSequenciaAtual(
    hoje: LocalDate,
    diasPraticados: Set<LocalDate>,
    diasProtegidos: Set<LocalDate>,
): Int {
    var cursor = if (hoje in diasPraticados) hoje else hoje.minusDays(1)
    var dias = 0
    while (cursor in diasPraticados || cursor in diasProtegidos) {
        if (cursor in diasPraticados) dias++
        cursor = cursor.minusDays(1)
    }
    return dias
}

private fun calcularMelhorSequencia(
    diasPraticados: Set<LocalDate>,
    diasProtegidos: Set<LocalDate>,
): Int {
    if (diasPraticados.isEmpty()) return 0
    val todosOrdenados = (diasPraticados + diasProtegidos).sorted()
    var melhor = 0
    var atual = 0
    var anterior: LocalDate? = null
    for (dia in todosOrdenados) {
        val consecutivo = anterior != null && dia == anterior.plusDays(1)
        atual =
            if (consecutivo) {
                if (dia in diasPraticados) atual + 1 else atual
            } else {
                if (dia in diasPraticados) 1 else 0
            }
        if (atual > melhor) melhor = atual
        anterior = dia
    }
    return melhor
}

private fun contarSemanasConsecutivasNaMeta(
    avaliadas: List<SessaoAvaliada>,
    hoje: LocalDate,
    zona: ZoneId,
): Int {
    val contagemPorSemana =
        avaliadas
            .asSequence()
            .filter { it.tempoMs?.let(::naFaixaDeSessao) == true }
            .map { dataLocal(it.avaliadaEm, zona) }
            .filter { !it.isAfter(hoje) }
            .groupingBy { inicioSemanaCivil(it) }
            .eachCount()
    val semanaAtual = inicioSemanaCivil(hoje)
    var cursor =
        if ((contagemPorSemana[semanaAtual] ?: 0) >= META_SESSOES_SEMANA) {
            semanaAtual
        } else {
            semanaAtual.minusWeeks(1)
        }
    var consecutivas = 0
    while ((contagemPorSemana[cursor] ?: 0) >= META_SESSOES_SEMANA) {
        consecutivas++
        cursor = cursor.minusWeeks(1)
    }
    return consecutivas
}

/**
 * Calcula as métricas D9 em datas locais do aparelho; os limites são inclusivos no início e exclusivos no fim.
 * [sessoesNaSemana] conta sessões avaliadas de 10–20 minutos ativos na semana civil (segunda a domingo).
 * Sessões sem trecho medido não entram nessa contagem. [ciclo] nulo significa que nenhum ciclo começou.
 */
fun metricasD9(
    mapas: List<MapaPontosCegos>,
    analises: List<SessaoAnalise>,
    conversas: List<SessaoConversa>,
    diario: List<EntradaDiario>,
    agora: Long,
    zona: ZoneId = ZoneId.systemDefault(),
    tempos: Map<String, List<TrechoAtivo>> = emptyMap(),
    ciclo: CicloProgresso? = null,
    diasProtegidos: List<String> = emptyList(),
): MetricasD9 =
    metricasD9(
        mapas = mapas,
        analises = analises,
        conversas = conversas,
        diario = diario,
        avaliadas = sessoesAvaliadas(analises, conversas, tempos),
        agora = agora,
        zona = zona,
        ciclo = ciclo,
        diasProtegidos = diasProtegidos,
    )

internal fun metricasD9(
    mapas: List<MapaPontosCegos>,
    analises: List<SessaoAnalise>,
    conversas: List<SessaoConversa>,
    diario: List<EntradaDiario>,
    avaliadas: List<SessaoAvaliada>,
    agora: Long,
    zona: ZoneId = ZoneId.systemDefault(),
    ciclo: CicloProgresso? = null,
    diasProtegidos: List<String> = emptyList(),
    sequenciaCalculada: ResumoSequencia? = null,
): MetricasD9 {
    val naSemana = sessoesNaSemana(avaliadas, agora, zona)
    val sequencia = sequenciaCalculada ?: calcularSequencia(avaliadas, agora, zona, diasProtegidos).resumo
    return MetricasD9(
        naSemana,
        META_SESSOES_SEMANA,
        ciclo?.let {
            calcularCiclo(it, mapas, analises, diario, conversas, avaliadas, zona)
        },
        sequencia,
    )
}

/** Sessão com avaliação; [tempoMs] nulo quando nenhum trecho foi medido. */
internal data class SessaoAvaliada(
    val id: String,
    val avaliadaEm: Long,
    val tempoMs: Long?,
)

internal fun sessoesAvaliadas(
    analises: List<SessaoAnalise>,
    conversas: List<SessaoConversa>,
    tempos: Map<String, List<TrechoAtivo>>,
): List<SessaoAvaliada> {
    fun tempo(id: String): Long? = tempos[id]?.takeIf { it.isNotEmpty() }?.let { tempoAtivoMs(it) }
    return analises.mapNotNull { s ->
        s.avaliacao?.let { SessaoAvaliada(s.id, it.avaliadaEm, tempo(s.id)) }
    } +
        conversas.mapNotNull { s ->
            s.avaliacao?.let { SessaoAvaliada(s.id, it.avaliadaEm, tempo(s.id)) }
        }
}

/**
 * Pontos recorrentes e quantos casos novos há na amostra até [fimMs]: mapas, gerados antes de [fimMs], das sessões de
 * [sessoes] (casos novos avaliados no ciclo até lá). O filtro é por sessão: o mapa de uma repetição não vale pelo caso.
 */
private fun recorrenciaAte(
    mapas: List<MapaPontosCegos>,
    sessoes: Set<String>,
    fimMs: Long,
): Pair<List<PontoChave>, Int> {
    val ate = mapas.filter { it.sessaoId in sessoes && it.geradoEm < fimMs }
    val ids = recorrentes(ate, ate.map { it.casoId }.toSet())
    return CATALOGO_PONTOS.filter { it.id in ids } to ate.distinctBy { it.casoId }.size
}

/**
 * Métricas do ciclo. Semana n vai de início + 7·(n−1) dias (inclusive) até início + 7·n dias (exclusivo).
 * Uma sessão pertence à semana da sua avaliação; recorrência usa só os casos novos avaliados no ciclo até o fim de cada
 * semana, e um mapa gerado depois do fim de uma semana não muda essa semana.
 */
internal fun calcularCiclo(
    ciclo: CicloProgresso,
    mapas: List<MapaPontosCegos>,
    analises: List<SessaoAnalise>,
    diario: List<EntradaDiario>,
    conversas: List<SessaoConversa>,
    tempos: Map<String, List<TrechoAtivo>>,
    zona: ZoneId,
): MetricasCiclo =
    calcularCiclo(
        ciclo = ciclo,
        mapas = mapas,
        analises = analises,
        diario = diario,
        conversas = conversas,
        avaliadas = sessoesAvaliadas(analises, conversas, tempos),
        zona = zona,
    )

internal fun calcularCiclo(
    ciclo: CicloProgresso,
    mapas: List<MapaPontosCegos>,
    analises: List<SessaoAnalise>,
    diario: List<EntradaDiario>,
    conversas: List<SessaoConversa>,
    avaliadas: List<SessaoAvaliada>,
    zona: ZoneId,
): MetricasCiclo {
    val inicio = dataLocal(ciclo.inicioMs, zona)
    val limites =
        (1..4).map { n ->
            Triple(
                n,
                inicioDoDia(inicio.plusDays(7L * (n - 1)), zona),
                inicioDoDia(
                    inicio.plusDays(
                        7L * n,
                    ),
                    zona,
                ),
            )
        }
    val analisesAvaliadas =
        analises
            .mapNotNull { s ->
                s.avaliacao?.let { s to it.avaliadaEm }
            }.sortedBy { it.second }
    // A primeira análise avaliada de cada caso é caso novo; as demais do mesmo caso são repetições.
    // Conversa com tentativaDe é repetição e não entra em casos novos (M10).
    val idsDeCasosNovos = casosNovosIds(analises, conversas)
    val repeticoesDeConversa =
        conversas.mapNotNull { sessao ->
            val em = sessao.avaliacao?.avaliadaEm ?: return@mapNotNull null
            if (sessao.tentativaDe.isNullOrBlank()) null else em
        }
    val mapaGeradoEm = mapas.associate { it.sessaoId to it.geradoEm }

    fun temMapaAntesDe(
        sessaoId: String,
        fimMs: Long,
    ) = mapaGeradoEm[sessaoId]?.let { it < fimMs } == true

    val semanas =
        limites.map { (n, de, ate) ->
            val doPeriodo = avaliadas.filter { it.avaliadaEm in de until ate }
            val medidas = doPeriodo.mapNotNull { it.tempoMs }
            val analisesDaSemana =
                analisesAvaliadas
                    .filter {
                        it.second in de until ate
                    }.map { it.first }
            SemanaCiclo(
                numero = n,
                inicioMs = de,
                fimMs = ate,
                sessoesAvaliadas = doPeriodo.size,
                sessoesNaFaixa = medidas.count { naFaixaDeSessao(it) },
                sessoesForaDaFaixa = medidas.count { !naFaixaDeSessao(it) },
                sessoesSemMedida = doPeriodo.count { it.tempoMs == null },
                duracaoMediaMin = medidas.takeIf { it.isNotEmpty() }?.let { it.average() / MINUTO_MS },
                analisesAvaliadas = analisesDaSemana.size,
                mapasDisponiveis = analisesDaSemana.count { temMapaAntesDe(it.id, ate) },
                casosNovos = analisesDaSemana.count { it.id in idsDeCasosNovos },
                repeticoes =
                    analisesDaSemana.count { it.id !in idsDeCasosNovos } +
                        repeticoesDeConversa.count { it in de until ate },
            )
        }

    val de = semanas.first().inicioMs
    val ate = semanas.last().fimMs
    val analisesDoCiclo = analisesAvaliadas.filter { it.second in de until ate }

    fun recorrenciaAteOFimDe(semana: SemanaCiclo) =
        recorrenciaAte(
            mapas,
            analisesDoCiclo
                .filter {
                    it.second < semana.fimMs && it.first.id in idsDeCasosNovos
                }.map { it.first.id }
                .toSet(),
            semana.fimMs,
        )
    val (recorrentes1, casosAte1) = recorrenciaAteOFimDe(semanas.first())
    val (recorrentes4, casosAte4) = recorrenciaAteOFimDe(semanas.last())
    val situacao =
        when {
            casosAte1 < 1 || casosAte4 < AMOSTRA_MINIMA_RECORRENCIA -> SituacaoRecorrencia.AMOSTRA_INSUFICIENTE
            recorrentes4.isEmpty() -> SituacaoRecorrencia.SEM_RECORRENCIA
            recorrentes4.size < recorrentes1.size -> SituacaoRecorrencia.CAINDO
            else -> SituacaoRecorrencia.ESTAVEL
        }

    val respostas =
        analises.mapNotNull { s ->
            s.resposta?.takeIf { it.respondidaEm in de until ate }?.let {
                s.casoId to
                    it.naoTinhaPensado
            }
        }
    val contraprova =
        ContraprovaCiclo(
            contraprovasRespondidas = respostas.size,
            casosComContraprova = respostas.map { it.first }.distinct().size,
            casosComNaoTinhaPensado =
                respostas
                    .filter { it.second }
                    .map { it.first }
                    .distinct()
                    .size,
        )

    return MetricasCiclo(
        ciclo = ciclo,
        semanas = semanas,
        semanasComHabito = semanas.count { it.sessoesNaFaixa >= META_SESSOES_SEMANA },
        recorrencia = RecorrenciaCiclo(situacao, recorrentes1, recorrentes4, casosAte1, casosAte4),
        contraprova = contraprova,
        entradasDiario = diario.count { it.criadaEm in de until ate },
        casosNovos = semanas.sumOf { it.casosNovos },
        repeticoes = semanas.sumOf { it.repeticoes },
        casosSemMapa = analisesDoCiclo.count { !temMapaAntesDe(it.first.id, ate) },
    )
}

private fun dataLocal(
    ms: Long,
    zona: ZoneId,
): LocalDate = Instant.ofEpochMilli(ms).atZone(zona).toLocalDate()

private fun inicioDoDia(
    dia: LocalDate,
    zona: ZoneId,
): Long = dia.atStartOfDay(zona).toInstant().toEpochMilli()

const val DIAS_ESTUDAR_PROXIMAS = 3
private const val DIA = 24L * 60 * 60 * 1000
const val JANELA_ESTUDAR_PROXIMAS_MS = DIAS_ESTUDAR_PROXIMAS * DIA
