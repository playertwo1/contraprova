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
fun recorrentes(mapas: List<MapaPontosCegos>, casosNovos: Set<String>): Set<String> {
    val unicos = mapas.asSequence().filter { it.casoId in casosNovos }
        .sortedBy { it.geradoEm }
        .distinctBy { it.casoId }
        .toList()
        .takeLast(JANELA_RECORRENCIA)
    return unicos.flatMap { it.esquecidosAplicaveis() }.groupingBy { it }.eachCount()
        .filterValues { it >= MINIMO_RECORRENCIA }.keys
}

/**
 * Uma única sequência de revisões por origem e referência (B12). Um item já concluído também conta:
 * reabrir uma avaliação ou um comentário antigo não recomeça a sequência de 1, 3 e 7 dias.
 */
fun agendar(itens: List<ItemRevisao>, origem: OrigemRevisao, referencia: String, texto: String, agora: Long, novoId: () -> String): List<ItemRevisao> {
    if (itens.any { it.origem == origem && it.referencia == referencia }) return itens
    return itens + ItemRevisao(novoId(), origem, referencia, texto, etapa = 0, proximaEm = agora + DIA)
}

fun concluir(item: ItemRevisao, agora: Long): ItemRevisao = when (item.etapa) {
    0 -> item.copy(etapa = 1, proximaEm = agora + 3 * DIA)
    1 -> item.copy(etapa = 2, proximaEm = agora + 7 * DIA)
    else -> item.copy(etapa = 3, concluido = true, proximaEm = agora)
}

fun pendentes(itens: List<ItemRevisao>, agora: Long): List<ItemRevisao> =
    itens.filter { !it.concluido && it.proximaEm <= agora }.sortedBy { it.proximaEm }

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
        if (trecho.inicioMs <= fimBloco) { fimBloco = maxOf(fimBloco, trecho.fimMs); continue }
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
fun novoCiclo(em: Long, zona: ZoneId): CicloProgresso {
    val dia = dataLocal(em, zona)
    return CicloProgresso(inicioDoDia(dia, zona), inicioDoDia(dia.plusDays(DIAS_CICLO.toLong()), zona))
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
): MetricasD9 {
    val inicioSemana = dataLocal(agora, zona).with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))
    val de = inicioDoDia(inicioSemana, zona)
    val ate = inicioDoDia(inicioSemana.plusDays(7), zona)
    val naSemana = sessoesAvaliadas(analises, conversas, tempos).count { it.avaliadaEm in de until ate && it.tempoMs?.let(::naFaixaDeSessao) == true }
    return MetricasD9(naSemana, META_SESSOES_SEMANA, ciclo?.let { calcularCiclo(it, mapas, analises, diario, conversas, tempos, zona) })
}

/** Sessão com avaliação; [tempoMs] nulo quando nenhum trecho foi medido. */
private data class SessaoAvaliada(val id: String, val avaliadaEm: Long, val tempoMs: Long?)

private fun sessoesAvaliadas(analises: List<SessaoAnalise>, conversas: List<SessaoConversa>, tempos: Map<String, List<TrechoAtivo>>): List<SessaoAvaliada> {
    fun tempo(id: String): Long? = tempos[id]?.takeIf { it.isNotEmpty() }?.let { tempoAtivoMs(it) }
    return analises.mapNotNull { s -> s.avaliacao?.let { SessaoAvaliada(s.id, it.avaliadaEm, tempo(s.id)) } } +
        conversas.mapNotNull { s -> s.avaliacao?.let { SessaoAvaliada(s.id, it.avaliadaEm, tempo(s.id)) } }
}

/** Pontos recorrentes entre os casos novos com mapa gerado antes de [fimMs] e quantos casos novos existem até lá. */
private fun recorrenciaAte(mapas: List<MapaPontosCegos>, fimMs: Long): Pair<List<PontoChave>, Int> {
    val ate = mapas.filter { it.geradoEm < fimMs }
    val ids = recorrentes(ate, ate.map { it.casoId }.toSet())
    return CATALOGO_PONTOS.filter { it.id in ids } to ate.distinctBy { it.casoId }.size
}

/**
 * Métricas do ciclo. Semana n vai de início + 7·(n−1) dias (inclusive) até início + 7·n dias (exclusivo).
 * Uma sessão pertence à semana da sua avaliação; recorrência usa os mapas de todo o histórico até o fim de cada semana.
 */
internal fun calcularCiclo(
    ciclo: CicloProgresso,
    mapas: List<MapaPontosCegos>,
    analises: List<SessaoAnalise>,
    diario: List<EntradaDiario>,
    conversas: List<SessaoConversa>,
    tempos: Map<String, List<TrechoAtivo>>,
    zona: ZoneId,
): MetricasCiclo {
    val inicio = dataLocal(ciclo.inicioMs, zona)
    val limites = (1..4).map { n -> Triple(n, inicioDoDia(inicio.plusDays(7L * (n - 1)), zona), inicioDoDia(inicio.plusDays(7L * n), zona)) }
    val avaliadas = sessoesAvaliadas(analises, conversas, tempos)
    val analisesAvaliadas = analises.mapNotNull { s -> s.avaliacao?.let { s to it.avaliadaEm } }.sortedBy { it.second }
    // A primeira análise avaliada de cada caso é caso novo; as demais do mesmo caso são repetições.
    val idsDeCasosNovos = analisesAvaliadas.distinctBy { it.first.casoId }.map { it.first.id }.toSet()
    val sessoesComMapa = mapas.map { it.sessaoId }.toSet()

    val semanas = limites.map { (n, de, ate) ->
        val doPeriodo = avaliadas.filter { it.avaliadaEm in de until ate }
        val medidas = doPeriodo.mapNotNull { it.tempoMs }
        val analisesDaSemana = analisesAvaliadas.filter { it.second in de until ate }.map { it.first }
        SemanaCiclo(
            numero = n, inicioMs = de, fimMs = ate,
            sessoesAvaliadas = doPeriodo.size,
            sessoesNaFaixa = medidas.count { naFaixaDeSessao(it) },
            sessoesForaDaFaixa = medidas.count { !naFaixaDeSessao(it) },
            sessoesSemMedida = doPeriodo.count { it.tempoMs == null },
            duracaoMediaMin = medidas.takeIf { it.isNotEmpty() }?.let { it.average() / MINUTO_MS },
            analisesAvaliadas = analisesDaSemana.size,
            mapasDisponiveis = analisesDaSemana.count { it.id in sessoesComMapa },
            casosNovos = analisesDaSemana.count { it.id in idsDeCasosNovos },
            repeticoes = analisesDaSemana.count { it.id !in idsDeCasosNovos },
        )
    }

    val (recorrentes1, casosAte1) = recorrenciaAte(mapas, semanas.first().fimMs)
    val (recorrentes4, casosAte4) = recorrenciaAte(mapas, semanas.last().fimMs)
    val situacao = when {
        casosAte1 < 1 || casosAte4 < AMOSTRA_MINIMA_RECORRENCIA -> SituacaoRecorrencia.AMOSTRA_INSUFICIENTE
        recorrentes4.isEmpty() -> SituacaoRecorrencia.SEM_RECORRENCIA
        recorrentes4.size < recorrentes1.size -> SituacaoRecorrencia.CAINDO
        else -> SituacaoRecorrencia.ESTAVEL
    }

    val de = semanas.first().inicioMs
    val ate = semanas.last().fimMs
    val respostas = analises.mapNotNull { s -> s.resposta?.takeIf { it.respondidaEm in de until ate }?.let { s.casoId to it.naoTinhaPensado } }
    val contraprova = ContraprovaCiclo(
        contraprovasRespondidas = respostas.size,
        casosComContraprova = respostas.map { it.first }.distinct().size,
        casosComNaoTinhaPensado = respostas.filter { it.second }.map { it.first }.distinct().size,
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
        casosSemMapa = semanas.sumOf { it.analisesAvaliadas - it.mapasDisponiveis },
    )
}

private fun dataLocal(ms: Long, zona: ZoneId): LocalDate = Instant.ofEpochMilli(ms).atZone(zona).toLocalDate()
private fun inicioDoDia(dia: LocalDate, zona: ZoneId): Long = dia.atStartOfDay(zona).toInstant().toEpochMilli()

private const val DIA = 24L * 60 * 60 * 1000
