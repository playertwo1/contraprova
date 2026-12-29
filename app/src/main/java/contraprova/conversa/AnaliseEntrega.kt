package contraprova.conversa

import kotlin.math.roundToInt

internal const val DURACAO_MINIMA_RITMO_MS = 3_000L
internal const val LIMITE_PALAVRAS_MONOLOGO = 120
internal const val LIMITE_DURACAO_MONOLOGO_MS = 60_000L
private const val LIMITE_TOP_VICIOS = 5

private data class RegraVicio(
    val rotulo: String,
    val padrao: Regex,
)

private val REGRAS_VICIOS_PT_BR: List<RegraVicio> =
    listOf(
        RegraVicio("é...", Regex("(?<![\\p{L}\\p{Nd}])(?:[eé]h?(?:\\.{2,}|…)|[eé]{2,}|h[aã]n?|ahn+|h+u+m+)(?![\\p{L}\\p{Nd}])", RegexOption.IGNORE_CASE)),
        RegraVicio("na verdade", Regex("(?<![\\p{L}\\p{Nd}])na\\s+verdade(?![\\p{L}\\p{Nd}])", RegexOption.IGNORE_CASE)),
        RegraVicio("ou seja", Regex("(?<![\\p{L}\\p{Nd}])ou\\s+seja(?![\\p{L}\\p{Nd}])", RegexOption.IGNORE_CASE)),
        RegraVicio("meio que", Regex("(?<![\\p{L}\\p{Nd}])meio\\s+que(?![\\p{L}\\p{Nd}])", RegexOption.IGNORE_CASE)),
        RegraVicio("né", Regex("(?<![\\p{L}\\p{Nd}])n[eé](?![\\p{L}\\p{Nd}])", RegexOption.IGNORE_CASE)),
        RegraVicio("tipo", Regex("(?<![\\p{L}\\p{Nd}])tipo(?![\\p{L}\\p{Nd}])", RegexOption.IGNORE_CASE)),
        RegraVicio("então", Regex("(?<![\\p{L}\\p{Nd}])ent[aã]o(?![\\p{L}\\p{Nd}])", RegexOption.IGNORE_CASE)),
        RegraVicio("assim", Regex("(?<![\\p{L}\\p{Nd}])assim(?![\\p{L}\\p{Nd}])", RegexOption.IGNORE_CASE)),
        RegraVicio("aí", Regex("(?<![\\p{L}\\p{Nd}])a[ií](?![\\p{L}\\p{Nd}])", RegexOption.IGNORE_CASE)),
        RegraVicio("tá", Regex("(?<![\\p{L}\\p{Nd}])t[aá](?![\\p{L}\\p{Nd}])", RegexOption.IGNORE_CASE)),
        RegraVicio("digamos", Regex("(?<![\\p{L}\\p{Nd}])digamos(?![\\p{L}\\p{Nd}])", RegexOption.IGNORE_CASE)),
        RegraVicio("enfim", Regex("(?<![\\p{L}\\p{Nd}])enfim(?![\\p{L}\\p{Nd}])", RegexOption.IGNORE_CASE)),
    )

private val REGEX_SEPARADOR_PALAVRAS = Regex("\\s+")

/** Conta palavras contendo ao menos uma letra ou dígito. */
internal fun contarPalavras(texto: String): Int {
    val limpo = texto.trim()
    if (limpo.isEmpty()) return 0
    return limpo.split(REGEX_SEPARADOR_PALAVRAS).count { token ->
        token.any { it.isLetterOrDigit() }
    }
}

/** Detecta vícios de linguagem e hesitações em pt-BR com fronteiras de palavra e regras de expressão. */
internal fun detectarViciosLinguagem(texto: String): List<ContagemVicio> {
    if (texto.isBlank()) return emptyList()
    return REGRAS_VICIOS_PT_BR
        .mapNotNull { regra ->
            val ocorrencias = regra.padrao.findAll(texto).count()
            if (ocorrencias > 0) ContagemVicio(regra.rotulo, ocorrencias) else null
        }.sortedWith(compareByDescending<ContagemVicio> { it.ocorrencias }.thenBy { it.termo })
}

/** Calcula o resumo descritivo de entrega da fala localmente a partir das falas persistidas da sessão. */
fun calcularResumoEntrega(sessao: SessaoConversa): ResumoEntrega {
    var palavrasGerente = 0
    var palavrasCliente = 0
    var totalDuracaoRitmoMs = 0L
    var totalPalavrasRitmo = 0
    var turnosDitadosComRitmo = 0
    var pausasLongas = 0
    val contagemGlobalVicios = linkedMapOf<String, Int>()
    val entregasPorTurno = mutableListOf<EntregaTurno>()
    var indiceTurnoGerente = 0

    sessao.mensagens.forEach { mensagem ->
        val palavras = contarPalavras(mensagem.texto)
        if (mensagem.autor == Autor.GERENTE) {
            indiceTurnoGerente++
            palavrasGerente += palavras
            val ritmo = mensagem.ritmo
            if (ritmo != null) {
                pausasLongas += ritmo.pausas
                if (ritmo.duracaoMs >= DURACAO_MINIMA_RITMO_MS) {
                    totalDuracaoRitmoMs += ritmo.duracaoMs
                    totalPalavrasRitmo += ritmo.palavras
                    turnosDitadosComRitmo++
                }
            }
            val viciosTurno = detectarViciosLinguagem(mensagem.texto)
            viciosTurno.forEach { vicio ->
                contagemGlobalVicios[vicio.termo] = (contagemGlobalVicios[vicio.termo] ?: 0) + vicio.ocorrencias
            }
            val duracaoMs = ritmo?.duracaoMs
            val alertaMonologo =
                palavras > LIMITE_PALAVRAS_MONOLOGO ||
                    (duracaoMs != null && duracaoMs > LIMITE_DURACAO_MONOLOGO_MS)
            entregasPorTurno +=
                EntregaTurno(
                    mensagemId = mensagem.id,
                    indiceTurno = indiceTurnoGerente,
                    palavras = palavras,
                    duracaoMs = duracaoMs,
                    totalVicios = viciosTurno.sumOf { it.ocorrencias },
                    vicios = viciosTurno,
                    alertaMonologo = alertaMonologo,
                )
        } else {
            palavrasCliente += palavras
        }
    }

    val totalPalavras = palavrasGerente + palavrasCliente
    val percentualGerente =
        if (totalPalavras == 0) {
            0
        } else {
            (palavrasGerente * 100.0 / totalPalavras).roundToInt().coerceIn(0, 100)
        }
    val percentualCliente = if (totalPalavras == 0) 0 else 100 - percentualGerente

    val ritmoMedioPpm =
        if (turnosDitadosComRitmo > 0 && totalDuracaoRitmoMs > 0L) {
            (totalPalavrasRitmo * 60_000.0 / totalDuracaoRitmoMs).roundToInt()
        } else {
            null
        }

    val todosVicios =
        contagemGlobalVicios.entries
            .map { (termo, ocorrencias) -> ContagemVicio(termo, ocorrencias) }
            .sortedWith(compareByDescending<ContagemVicio> { it.ocorrencias }.thenBy { it.termo })

    val maiorTurno =
        entregasPorTurno
            .maxWithOrNull(
                compareBy<EntregaTurno> { it.alertaMonologo }
                    .thenBy { it.palavras }
                    .thenBy { it.duracaoMs ?: 0L }
                    .thenByDescending { -it.indiceTurno },
            )?.let { turno ->
                MaiorTurnoFala(
                    mensagemId = turno.mensagemId,
                    indiceTurno = turno.indiceTurno,
                    palavras = turno.palavras,
                    duracaoMs = turno.duracaoMs,
                    alertaMonologo = turno.alertaMonologo,
                )
            }

    return ResumoEntrega(
        palavrasGerente = palavrasGerente,
        palavrasCliente = palavrasCliente,
        percentualGerente = percentualGerente,
        percentualCliente = percentualCliente,
        ritmoMedioPpm = ritmoMedioPpm,
        pausasLongas = pausasLongas,
        turnosDitadosComRitmo = turnosDitadosComRitmo,
        totalVicios = todosVicios.sumOf { it.ocorrencias },
        topVicios = todosVicios.take(LIMITE_TOP_VICIOS),
        maiorTurno = maiorTurno,
        entregasPorTurno = entregasPorTurno,
    )
}

/** Retorna o [ResumoEntrega] persistido ou calcula sob demanda para sessões antigas. */
fun SessaoConversa.resumoEntregaEfetivo(): ResumoEntrega = resumoEntrega ?: calcularResumoEntrega(this)

/** Diferença de entrega da fala entre a tentativa original e a repetição. */
data class ComparacaoEntrega(
    val percentualGerenteOriginal: Int,
    val percentualGerenteTentativa: Int,
    val totalViciosOriginal: Int,
    val totalViciosTentativa: Int,
    val ritmoOriginalPpm: Int?,
    val ritmoTentativaPpm: Int?,
    val maiorTurnoPalavrasOriginal: Int?,
    val maiorTurnoPalavrasTentativa: Int?,
)

fun compararEntrega(
    original: ResumoEntrega?,
    tentativa: ResumoEntrega?,
): ComparacaoEntrega? {
    if (original == null || tentativa == null) return null
    return ComparacaoEntrega(
        percentualGerenteOriginal = original.percentualGerente,
        percentualGerenteTentativa = tentativa.percentualGerente,
        totalViciosOriginal = original.totalVicios,
        totalViciosTentativa = tentativa.totalVicios,
        ritmoOriginalPpm = original.ritmoMedioPpm,
        ritmoTentativaPpm = tentativa.ritmoMedioPpm,
        maiorTurnoPalavrasOriginal = original.maiorTurno?.palavras,
        maiorTurnoPalavrasTentativa = tentativa.maiorTurno?.palavras,
    )
}

internal fun formatarPalavras(quantidade: Int): String = if (quantidade == 1) "1 palavra" else "$quantidade palavras"

internal fun formatarPausasLongas(pausas: Int): String =
    when (pausas) {
        0 -> "Sem pausas longas"
        1 -> "1 pausa longa"
        else -> "$pausas pausas longas"
    }

internal fun formatarDetalheMonologo(maiorTurno: MaiorTurnoFala): String {
    val palavrasTexto = formatarPalavras(maiorTurno.palavras)
    val segundos = maiorTurno.duracaoMs?.let { (it / 1000L).toInt() }
    return if (segundos != null && segundos > 0) {
        "$palavrasTexto · $segundos s seguidos"
    } else {
        palavrasTexto
    }
}

internal fun formatarDetalheEntregaTurno(entrega: EntregaTurno): String {
    val palavrasTexto = formatarPalavras(entrega.palavras)
    val segundos = entrega.duracaoMs?.let { (it / 1000L).toInt() }
    return if (segundos != null && segundos > 0) {
        "$palavrasTexto · $segundos s"
    } else {
        palavrasTexto
    }
}

/** Resumo inline de vícios de linguagem em uma fala do gerente no replay. */
internal fun textoViciosTurno(entrega: EntregaTurno): String? {
    if (entrega.totalVicios <= 0) return null
    val rotulo = if (entrega.totalVicios == 1) "1 vício" else "${entrega.totalVicios} vícios"
    val detalhes = entrega.vicios.take(3).joinToString(" · ") { "${it.termo} ×${it.ocorrencias}" }
    return if (detalhes.isNotEmpty()) "$rotulo: $detalhes" else rotulo
}

internal fun formatarDeltaComSinal(
    delta: Int,
    sufixo: String = "",
): String =
    when {
        delta > 0 -> "+$delta$sufixo"
        delta < 0 -> "$delta$sufixo"
        else -> "sem variação"
    }
