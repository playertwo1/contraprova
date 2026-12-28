package contraprova.progresso

import contraprova.analise.ArquivoSessoes
import contraprova.analise.SessaoAnalise
import contraprova.caso.Caso
import contraprova.conversa.ArquivoConversas
import contraprova.conversa.SessaoConversa
import java.text.Normalizer
import java.util.Locale

enum class FiltroModo { TODOS, ANALISE, CONVERSA }

enum class OrdenacaoHistorico { MAIS_RECENTES, MENOR_NOTA, NAO_PRATICADOS }

private val MARCAS_DIACRITICAS = Regex("\\p{InCombiningDiacriticalMarks}+")

private fun normalizarBusca(texto: String): String =
    Normalizer
        .normalize(texto.trim(), Normalizer.Form.NFD)
        .replace(MARCAS_DIACRITICAS, "")
        .lowercase(Locale.ROOT)

/** Resumo das sessões mais recentes de um caso para exibição, busca e ordenação no histórico. */
data class ResumoHistoricoCaso(
    val notaAnalise: Int? = null,
    val notaConversa: Int? = null,
    val analiseEmAndamento: Boolean = false,
    val conversaEmAndamento: Boolean = false,
    val ultimaAtividadeEm: Long? = null,
) {
    val menorNota: Int?
        get() {
            val analise = notaAnalise
            val conversa = notaConversa
            return when {
                analise != null && conversa != null -> minOf(analise, conversa)
                analise != null -> analise
                else -> conversa
            }
        }

    val praticado: Boolean
        get() = notaAnalise != null || notaConversa != null || analiseEmAndamento || conversaEmAndamento
}

fun mapaCorrespondeASessao(
    mapa: MapaPontosCegos,
    sessao: SessaoAnalise,
): Boolean =
    mapa.sessaoId == sessao.id &&
        mapa.sessaoAtualizadaEm != 0L &&
        mapa.sessaoAtualizadaEm == sessao.atualizadaEm

fun escolherCasoDoDia(
    casos: List<Caso>,
    casosComAnalise: Set<String>,
    casosComConversaConcluida: Set<String>,
): Caso? = casos.firstOrNull { it.id !in casosComAnalise && it.id !in casosComConversaConcluida }

fun filtrarHistorico(
    casos: List<Caso>,
    modo: FiltroModo,
    analise: Set<String>,
    conversa: Set<String>,
    setor: String?,
): List<Caso> =
    casos.filter {
        (setor == null || it.empresa.setor == setor) &&
            when (modo) {
                FiltroModo.TODOS -> true
                FiltroModo.ANALISE -> it.id in analise
                FiltroModo.CONVERSA ->
                    it.id in
                        conversa
            }
    }

/** Entrada pré-processada do histórico para evitar normalização e buscas em mapa a cada tecla. */
data class CasoHistoricoIndexado(
    val caso: Caso,
    val nomeFantasia: String,
    val razaoSocial: String,
    val setor: String,
    val comAnalise: Boolean,
    val comConversa: Boolean,
    val praticado: Boolean,
    val menorNota: Int?,
    val ultimaAtividadeEm: Long,
)

private val COMPARADOR_MAIS_RECENTES =
    Comparator<CasoHistoricoIndexado> { a, b ->
        b.ultimaAtividadeEm.compareTo(a.ultimaAtividadeEm)
    }

private val COMPARADOR_MENOR_NOTA =
    Comparator<CasoHistoricoIndexado> { a, b ->
        val notaA = a.menorNota
        val notaB = b.menorNota
        val cmpNota =
            when {
                notaA == null && notaB == null -> 0
                notaA == null -> 1
                notaB == null -> -1
                else -> notaA.compareTo(notaB)
            }
        if (cmpNota != 0) cmpNota else b.ultimaAtividadeEm.compareTo(a.ultimaAtividadeEm)
    }

private val COMPARADOR_NAO_PRATICADOS =
    Comparator<CasoHistoricoIndexado> { a, b ->
        val cmpPraticado = a.praticado.compareTo(b.praticado)
        if (cmpPraticado != 0) cmpPraticado else b.ultimaAtividadeEm.compareTo(a.ultimaAtividadeEm)
    }

fun indexarHistorico(
    casos: List<Caso>,
    estado: EstadoDosCasos,
): List<CasoHistoricoIndexado> =
    casos.map { caso ->
        val resumo = estado.resumos[caso.id]
        val comAnalise = caso.id in estado.comAnalise
        val comConversa = caso.id in estado.comConversa
        CasoHistoricoIndexado(
            caso = caso,
            nomeFantasia = normalizarBusca(caso.empresa.nomeFantasia),
            razaoSocial = normalizarBusca(caso.empresa.razaoSocial),
            setor = normalizarBusca(caso.empresa.setor),
            comAnalise = comAnalise,
            comConversa = comConversa,
            praticado = comAnalise || comConversa || resumo?.praticado == true,
            menorNota = resumo?.menorNota,
            ultimaAtividadeEm = resumo?.ultimaAtividadeEm ?: caso.criadoEm,
        )
    }

fun filtrarEOrdenarHistoricoIndexado(
    indice: List<CasoHistoricoIndexado>,
    modo: FiltroModo,
    setor: String?,
    busca: String = "",
    ordenacao: OrdenacaoHistorico = OrdenacaoHistorico.MAIS_RECENTES,
): List<Caso> {
    val termo = normalizarBusca(busca)
    val filtrados =
        indice.filterTo(ArrayList()) { item ->
            (setor == null || item.caso.empresa.setor == setor) &&
                when (modo) {
                    FiltroModo.TODOS -> true
                    FiltroModo.ANALISE -> item.comAnalise
                    FiltroModo.CONVERSA -> item.comConversa
                } &&
                (
                    termo.isEmpty() ||
                        item.nomeFantasia.contains(termo) ||
                        item.razaoSocial.contains(termo) ||
                        item.setor.contains(termo)
                )
        }
    when (ordenacao) {
        OrdenacaoHistorico.MAIS_RECENTES -> filtrados.sortWith(COMPARADOR_MAIS_RECENTES)
        OrdenacaoHistorico.MENOR_NOTA -> filtrados.sortWith(COMPARADOR_MENOR_NOTA)
        OrdenacaoHistorico.NAO_PRATICADOS -> filtrados.sortWith(COMPARADOR_NAO_PRATICADOS)
    }
    return filtrados.map { it.caso }
}

fun filtrarEOrdenarHistorico(
    casos: List<Caso>,
    modo: FiltroModo,
    estado: EstadoDosCasos,
    setor: String?,
    busca: String = "",
    ordenacao: OrdenacaoHistorico = OrdenacaoHistorico.MAIS_RECENTES,
): List<Caso> =
    filtrarEOrdenarHistoricoIndexado(
        indice = indexarHistorico(casos, estado),
        modo = modo,
        setor = setor,
        busca = busca,
        ordenacao = ordenacao,
    )

fun textoMetaSemanal(
    sessoes: Int,
    meta: Int = 3,
) = "$sessoes de $meta sessões"

/** Casos que já têm análise e casos que já têm conversa, para o histórico e o caso do dia. */
data class EstadoDosCasos(
    val comAnalise: Set<String>,
    val comConversa: Set<String>,
    val resumos: Map<String, ResumoHistoricoCaso> = emptyMap(),
)

fun rotuloEstadoCaso(
    casoId: String,
    estado: EstadoDosCasos,
): String {
    val temAnalise = casoId in estado.comAnalise
    val temConversa = casoId in estado.comConversa
    return when {
        temAnalise && temConversa -> "Análise e Conversa"
        temAnalise -> "Análise"
        temConversa -> "Conversa"
        else -> "Sem prática"
    }
}

/**
 * Calcula em lote os conjuntos usados para escolher o caso do dia: qualquer análise marca o caso,
 * e na conversa conta apenas quando a sessão mais recente do caso já tem avaliação.
 */
fun estadoParaCasoDoDia(
    sessoes: List<SessaoAnalise>,
    conversas: List<SessaoConversa>,
): EstadoDosCasos {
    val idsAnalise = sessoes.map { it.casoId }.toSet()
    val idsConversa =
        conversas
            .groupBy { it.casoId }
            .mapNotNull { (casoId, lista) ->
                casoId.takeIf { lista.maxByOrNull { s -> s.atualizadaEm }?.avaliacao != null }
            }.toSet()
    return EstadoDosCasos(idsAnalise, idsConversa)
}

/** Duas consultas no total, uma por modo, em vez de uma consulta por caso (M05). */
suspend fun carregarEstadoDosCasos(
    sessoes: ArquivoSessoes,
    conversas: ArquivoConversas,
): EstadoDosCasos {
    val listaSessoes = sessoes.listar()
    val listaConversas = conversas.listar()
    val analisesPorCaso = listaSessoes.groupBy { it.casoId }
    val conversasPorCaso = listaConversas.groupBy { it.casoId }
    val todosIds = analisesPorCaso.keys + conversasPorCaso.keys
    val resumos =
        todosIds.associateWith { casoId ->
            val ultimaAnalise = analisesPorCaso[casoId]?.maxByOrNull { it.atualizadaEm }
            val ultimaConversa = conversasPorCaso[casoId]?.maxByOrNull { it.atualizadaEm }
            ResumoHistoricoCaso(
                notaAnalise = ultimaAnalise?.avaliacao?.total,
                notaConversa = ultimaConversa?.avaliacao?.total,
                analiseEmAndamento = ultimaAnalise != null && ultimaAnalise.avaliacao == null,
                conversaEmAndamento = ultimaConversa != null && ultimaConversa.avaliacao == null,
                ultimaAtividadeEm =
                    listOfNotNull(
                        ultimaAnalise?.atualizadaEm,
                        ultimaConversa?.atualizadaEm,
                    ).maxOrNull(),
            )
        }
    return EstadoDosCasos(
        comAnalise = analisesPorCaso.keys,
        comConversa = conversasPorCaso.keys,
        resumos = resumos,
    )
}
