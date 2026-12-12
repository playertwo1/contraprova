package contraprova.progresso

import contraprova.analise.ArquivoSessoes
import contraprova.caso.Caso
import contraprova.conversa.ArquivoConversas

enum class FiltroModo { TODOS, ANALISE, CONVERSA }
fun mapaCorrespondeASessao(mapa: MapaPontosCegos, sessao: contraprova.analise.SessaoAnalise): Boolean =
    mapa.sessaoId == sessao.id && mapa.sessaoAtualizadaEm != 0L && mapa.sessaoAtualizadaEm == sessao.atualizadaEm

fun escolherCasoDoDia(casos: List<Caso>, casosComAnalise: Set<String>, casosComConversaConcluida: Set<String>): Caso? =
    casos.firstOrNull { it.id !in casosComAnalise && it.id !in casosComConversaConcluida }
fun filtrarHistorico(casos: List<Caso>, modo: FiltroModo, analise: Set<String>, conversa: Set<String>, setor: String?): List<Caso> =
    casos.filter { (setor == null || it.empresa.setor == setor) && when (modo) { FiltroModo.TODOS -> true; FiltroModo.ANALISE -> it.id in analise; FiltroModo.CONVERSA -> it.id in conversa } }
fun textoMetaSemanal(sessoes: Int, meta: Int = 3) = "$sessoes de $meta sessões"

/** Casos que já têm análise e casos que já têm conversa, para o histórico e o caso do dia. */
data class EstadoDosCasos(val comAnalise: Set<String>, val comConversa: Set<String>) {
    companion object { val VAZIO = EstadoDosCasos(emptySet(), emptySet()) }
}

/** Duas consultas no total, uma por modo, em vez de uma consulta por caso (M05). */
suspend fun carregarEstadoDosCasos(sessoes: ArquivoSessoes, conversas: ArquivoConversas): EstadoDosCasos =
    EstadoDosCasos(sessoes.listar().map { it.casoId }.toSet(), conversas.listar().map { it.casoId }.toSet())
