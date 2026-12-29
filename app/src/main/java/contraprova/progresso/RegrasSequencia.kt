package contraprova.progresso

import contraprova.analise.SessaoAnalise
import contraprova.conversa.SessaoConversa
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.ZoneId
import java.time.temporal.TemporalAdjusters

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
    val diasProtegidosParaContagem = if (diaPendente != null) diasProtegidosEfetivos + diaPendente else diasProtegidosEfetivos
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
    val diaProtegidoNaSemana = diasProtegidosEfetivos.firstOrNull { inicioSemanaCivil(it) == inicioSemanaAtual }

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
    return if (dentroDaJanelaElegivel && cursor.minusDays(1) in diasPraticados) cursor else null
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
