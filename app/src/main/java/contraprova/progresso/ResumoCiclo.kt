package contraprova.progresso

import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

/** Resultado de uma meta D9. [AMOSTRA_INSUFICIENTE] é diferente de [NAO_ATINGIDA]: falta dado para concluir. */
enum class StatusMeta(val rotulo: String) {
    ATINGIDA("atingida"),
    NAO_ATINGIDA("não atingida"),
    AMOSTRA_INSUFICIENTE("amostra insuficiente"),
}

/** As quatro metas D9 do ciclo, na ordem da decisão: hábito, pontos cegos, contraprova e diário. */
data class ResultadoMeta(val nome: String, val status: StatusMeta, val detalhe: String)

private val PT_BR: Locale = Locale.forLanguageTag("pt-BR")
private val FORMATO_DATA: DateTimeFormatter = DateTimeFormatter.ofPattern("dd/MM/yyyy", PT_BR)

private fun percentual(valor: Double) = String.format(PT_BR, "%.0f%%", valor * 100)
private fun minutos(valor: Double) = String.format(PT_BR, "%.1f min", valor)

/**
 * Avalia as quatro metas do ciclo. Hábito exige três sessões de 10–20 minutos ativos em cada uma das quatro semanas
 * (leitura literal da D9: "≥3 por semana"). Pontos cegos compara a semana 1 com a semana 4 pela regra de 3 em 10 casos novos.
 * Contraprova exige ao menos [AMOSTRA_MINIMA_CONTRAPROVA] casos e 1 em 4 marcados. Diário exige [META_ENTRADAS_DIARIO] entrada.
 */
fun resultadoDasMetas(m: MetricasCiclo): List<ResultadoMeta> {
    val habito = ResultadoMeta(
        "Hábito", if (m.semanasComHabito == m.semanas.size) StatusMeta.ATINGIDA else StatusMeta.NAO_ATINGIDA,
        "${m.semanasComHabito} de ${m.semanas.size} semanas com pelo menos $META_SESSOES_SEMANA sessões de 10 a 20 minutos ativos",
    )
    val r = m.recorrencia
    val pontos = when (r.situacao) {
        SituacaoRecorrencia.AMOSTRA_INSUFICIENTE -> ResultadoMeta(
            "Pontos cegos", StatusMeta.AMOSTRA_INSUFICIENTE,
            "amostra insuficiente: ${r.casosNovosAteSemana1} caso(s) novo(s) com mapa na semana 1 e ${r.casosNovosAteSemana4} até a semana 4 (mínimo $AMOSTRA_MINIMA_RECORRENCIA até a semana 4)",
        )
        SituacaoRecorrencia.SEM_RECORRENCIA -> ResultadoMeta(
            "Pontos cegos", StatusMeta.ATINGIDA,
            "zero esquecimentos recorrentes na semana 4 (eram ${r.recorrentesSemana1.size} na semana 1)",
        )
        SituacaoRecorrencia.CAINDO -> ResultadoMeta(
            "Pontos cegos", StatusMeta.ATINGIDA,
            "recorrentes caíram de ${r.recorrentesSemana1.size} na semana 1 para ${r.recorrentesSemana4.size} na semana 4",
        )
        SituacaoRecorrencia.ESTAVEL -> ResultadoMeta(
            "Pontos cegos", StatusMeta.NAO_ATINGIDA,
            "recorrentes não caíram: ${r.recorrentesSemana1.size} na semana 1 e ${r.recorrentesSemana4.size} na semana 4",
        )
    }
    val c = m.contraprova
    val proporcao = c.proporcao
    val contraprova = when {
        c.casosComContraprova < AMOSTRA_MINIMA_CONTRAPROVA -> ResultadoMeta(
            "Contraprova", StatusMeta.AMOSTRA_INSUFICIENTE,
            "amostra insuficiente: ${c.casosComNaoTinhaPensado} de ${c.casosComContraprova} casos marcaram \"não tinha pensado nisso\" (mínimo $AMOSTRA_MINIMA_CONTRAPROVA casos)",
        )
        proporcao != null && proporcao >= META_CONTRAPROVA -> ResultadoMeta(
            "Contraprova", StatusMeta.ATINGIDA,
            "${c.casosComNaoTinhaPensado} de ${c.casosComContraprova} casos (${percentual(proporcao)}) marcaram \"não tinha pensado nisso\"",
        )
        else -> ResultadoMeta(
            "Contraprova", StatusMeta.NAO_ATINGIDA,
            "${c.casosComNaoTinhaPensado} de ${c.casosComContraprova} casos (${percentual(proporcao ?: 0.0)}) marcaram \"não tinha pensado nisso\"; meta 1 em 4",
        )
    }
    val diario = ResultadoMeta(
        "Diário", if (m.entradasDiario >= META_ENTRADAS_DIARIO) StatusMeta.ATINGIDA else StatusMeta.NAO_ATINGIDA,
        "${m.entradasDiario} entrada(s) \"levei para o trabalho\" no ciclo (meta: $META_ENTRADAS_DIARIO)",
    )
    return listOf(habito, pontos, contraprova, diario)
}

fun textoSemana(s: SemanaCiclo): String {
    val media = s.duracaoMediaMin?.let { minutos(it) } ?: "sem medida"
    val cobertura = if (s.analisesAvaliadas == 0) "sem análises" else "mapas ${s.mapasDisponiveis} de ${s.analisesAvaliadas} (${percentual(s.mapasDisponiveis.toDouble() / s.analisesAvaliadas)})"
    return "Semana ${s.numero}: ${s.sessoesNaFaixa} na faixa de 10–20 min, ${s.sessoesForaDaFaixa} fora, ${s.sessoesSemMedida} sem medida, de ${s.sessoesAvaliadas} sessões avaliadas; " +
        "duração média $media; casos novos ${s.casosNovos}, repetições ${s.repeticoes}; $cobertura"
}

fun textoPeriodo(m: MetricasCiclo, zona: ZoneId): String {
    val inicio = Instant.ofEpochMilli(m.ciclo.inicioMs).atZone(zona).toLocalDate()
    val ultimoDia = Instant.ofEpochMilli(m.ciclo.fimMs).atZone(zona).toLocalDate().minusDays(1)
    return "${FORMATO_DATA.format(inicio)} a ${FORMATO_DATA.format(ultimoDia)}"
}

/**
 * Resumo final do ciclo em texto, para o checkpoint CP8. Mostra totais, denominadores e a situação de cada meta;
 * a simulação ou o uso real é decidido por quem lê, o app só informa os números.
 */
fun resumoCiclo(m: MetricasCiclo, agora: Long, zona: ZoneId): String {
    val encerrado = agora >= m.ciclo.fimMs
    val metas = resultadoDasMetas(m)
    return buildString {
        appendLine("Resumo do ciclo de 4 semanas (${textoPeriodo(m, zona)}) — ${if (encerrado) "encerrado" else "em andamento"}")
        appendLine()
        metas.forEach { appendLine("${it.nome}: ${it.status.rotulo}. ${it.detalhe}.") }
        appendLine()
        m.semanas.forEach { appendLine(textoSemana(it)) }
        appendLine()
        appendLine("Casos novos: ${m.casosNovos}. Repetições: ${m.repeticoes}. Análises sem mapa de pontos cegos: ${m.casosSemMapa}.")
        appendLine("Contraprovas respondidas: ${m.contraprova.contraprovasRespondidas} em ${m.contraprova.casosComContraprova} caso(s); a marcação conta uma vez por caso.")
        val atingidas = metas.count { it.status == StatusMeta.ATINGIDA }
        val insuficientes = metas.count { it.status == StatusMeta.AMOSTRA_INSUFICIENTE }
        append("Metas atingidas: $atingidas de ${metas.size}; com amostra insuficiente: $insuficientes. Este resumo não fecha o CP8: ele registra o que o app mediu.")
    }
}
