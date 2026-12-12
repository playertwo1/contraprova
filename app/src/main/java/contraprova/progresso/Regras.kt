package contraprova.progresso

import contraprova.analise.SessaoAnalise
import contraprova.conversa.SessaoConversa
import java.time.Instant
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneId
import java.time.temporal.TemporalAdjusters
import java.time.DayOfWeek

/** Recorrência entre os dez casos novos mais recentes. Primeiro mapa de cada casoId tem precedência. */
fun recorrentes(mapas: List<MapaPontosCegos>, casosNovos: Set<String>): Set<String> {
    val unicos = mapas.asSequence().filter { it.casoId in casosNovos }
        .sortedBy { it.geradoEm }
        .distinctBy { it.casoId }
        .toList()
        .takeLast(10)
    return unicos.flatMap { it.esquecidosAplicaveis() }.groupingBy { it }.eachCount()
        .filterValues { it >= 3 }.keys
}

fun agendar(itens: List<ItemRevisao>, origem: OrigemRevisao, referencia: String, texto: String, agora: Long, novoId: () -> String): List<ItemRevisao> {
    if (itens.any { !it.concluido && it.origem == origem && it.referencia == referencia }) return itens
    return itens + ItemRevisao(novoId(), origem, referencia, texto, etapa = 0, proximaEm = agora + DIA)
}

fun concluir(item: ItemRevisao, agora: Long): ItemRevisao = when (item.etapa) {
    0 -> item.copy(etapa = 1, proximaEm = agora + 3 * DIA)
    1 -> item.copy(etapa = 2, proximaEm = agora + 7 * DIA)
    else -> item.copy(etapa = 3, concluido = true, proximaEm = agora)
}

fun pendentes(itens: List<ItemRevisao>, agora: Long): List<ItemRevisao> =
    itens.filter { !it.concluido && it.proximaEm <= agora }.sortedBy { it.proximaEm }

/** Calcula as métricas D9 em datas locais do aparelho; os limites são inclusivos no início e exclusivos no fim. */
fun metricasD9(
    mapas: List<MapaPontosCegos>,
    analises: List<SessaoAnalise>,
    conversas: List<SessaoConversa>,
    diario: List<EntradaDiario>,
    agora: Long,
    zona: ZoneId = ZoneId.systemDefault(),
): MetricasD9 {
    val hoje = Instant.ofEpochMilli(agora).atZone(zona).toLocalDate()
    val inicioSemana = hoje.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))
    val inicioSemanaMs = inicioSemana.atStartOfDay(zona).toInstant().toEpochMilli()
    val fimSemanaMs = inicioSemana.plusDays(7).atStartOfDay(zona).toInstant().toEpochMilli()
    val sessoesNaSemana = analises.mapNotNull { it.avaliacao?.avaliadaEm }.count { it in inicioSemanaMs until fimSemanaMs } +
        conversas.mapNotNull { it.avaliacao?.avaliadaEm }.count { it in inicioSemanaMs until fimSemanaMs }

    fun idsNoMes(mes: YearMonth): Set<String> {
        val inicio = mes.atDay(1).atStartOfDay(zona).toInstant().toEpochMilli()
        val fim = mes.plusMonths(1).atDay(1).atStartOfDay(zona).toInstant().toEpochMilli()
        return mapas.filter { it.geradoEm in inicio until fim }.map { it.casoId }.toSet()
    }
    val mesAtual = YearMonth.from(hoje)
    val recorrentesAtuaisIds = recorrentes(mapas.filter { it.geradoEm >= mesAtual.atDay(1).atStartOfDay(zona).toInstant().toEpochMilli() }, idsNoMes(mesAtual))
    val recorrentesMesAnterior = recorrentes(mapas.filter {
        val mes = Instant.ofEpochMilli(it.geradoEm).atZone(zona).toLocalDate().let(YearMonth::from)
        mes == mesAtual.minusMonths(1)
    }, idsNoMes(mesAtual.minusMonths(1))).size

    val respostasPorCaso = analises.mapNotNull { s -> s.resposta?.let { s.casoId to it.naoTinhaPensado } }.groupBy({ it.first }, { it.second })
    val casosComContraprova = respostasPorCaso.keys.size
    val casosComNaoPensado = respostasPorCaso.filterValues { flags -> flags.any { it } }.keys.size
    val inicioDiario = hoje.minusDays(29).atStartOfDay(zona).toInstant().toEpochMilli()
    return MetricasD9(
        sessoesNaSemana = sessoesNaSemana,
        metaSemanal = 3,
        recorrentesAtuais = CATALOGO_PONTOS.filter { it.id in recorrentesAtuaisIds },
        recorrentesMesAnterior = recorrentesMesAnterior,
        casosComNaoTinhaPensado = casosComNaoPensado,
        casosComContraprova = casosComContraprova,
        entradasDiarioNoMes = diario.count { it.criadaEm in inicioDiario..agora },
    )
}

private const val DIA = 24L * 60 * 60 * 1000
