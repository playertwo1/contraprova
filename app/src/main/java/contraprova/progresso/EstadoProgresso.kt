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
        get() = listOfNotNull(notaAnalise, notaConversa).minOrNull()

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

fun filtrarEOrdenarHistorico(
    casos: List<Caso>,
    modo: FiltroModo,
    estado: EstadoDosCasos,
    setor: String?,
    busca: String = "",
    ordenacao: OrdenacaoHistorico = OrdenacaoHistorico.MAIS_RECENTES,
): List<Caso> {
    val termo = normalizarBusca(busca)
    val filtrados =
        filtrarHistorico(casos, modo, estado.comAnalise, estado.comConversa, setor).filter { caso ->
            termo.isEmpty() ||
                normalizarBusca(caso.empresa.nomeFantasia).contains(termo) ||
                normalizarBusca(caso.empresa.razaoSocial).contains(termo) ||
                normalizarBusca(caso.empresa.setor).contains(termo)
        }
    return when (ordenacao) {
        OrdenacaoHistorico.MAIS_RECENTES ->
            filtrados.sortedByDescending { caso ->
                estado.resumos[caso.id]?.ultimaAtividadeEm ?: caso.criadoEm
            }
        OrdenacaoHistorico.MENOR_NOTA ->
            filtrados.sortedWith(
                compareBy<Caso>(
                    { estado.resumos[it.id]?.menorNota == null },
                    { estado.resumos[it.id]?.menorNota ?: Int.MAX_VALUE },
                ).thenByDescending { caso ->
                    estado.resumos[caso.id]?.ultimaAtividadeEm ?: caso.criadoEm
                },
            )
        OrdenacaoHistorico.NAO_PRATICADOS ->
            filtrados.sortedWith(
                compareBy<Caso> { caso ->
                    caso.id in estado.comAnalise ||
                        caso.id in estado.comConversa ||
                        estado.resumos[caso.id]?.praticado == true
                }.thenByDescending { caso ->
                    estado.resumos[caso.id]?.ultimaAtividadeEm ?: caso.criadoEm
                },
            )
    }
}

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
