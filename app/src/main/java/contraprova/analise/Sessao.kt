package contraprova.analise

import contraprova.caso.Caso
import kotlinx.serialization.Serializable

/** Etapas do modo Análise; Back do Android volta uma etapa (C2.4). */
@Serializable enum class Etapa { INVESTIGACAO, HIPOTESES, DECISAO, CONCLUIDA }

/** Pergunta feita ao dossiê/cliente e o que ela liberou. [fatosLiberados] são ids de [contraprova.caso.FatoOculto]. */
@Serializable data class Pergunta(
    val id: String,
    val texto: String,
    val resposta: String,
    val fatosLiberados: List<String>,
    val feitaEm: Long,
)

@Serializable enum class TipoNota { HIPOTESE, CONTRADICAO }

/** Hipótese ou contradição anotada pelo autor, citável depois (C2.2, C3). */
@Serializable data class Nota(
    val id: String,
    val tipo: TipoNota,
    val texto: String,
    val citaPerguntas: List<String> = emptyList(),
    val criadaEm: Long,
)

@Serializable enum class OpcaoDecisao { APROVAR, APROVAR_COM_CONDICOES, NEGAR, PEDIR_MAIS_INFORMACOES }

/** Rascunho da decisão; [confianca] de 0 a 100. */
@Serializable data class Decisao(
    val opcao: OpcaoDecisao? = null,
    val justificativa: String = "",
    val condicoes: List<String> = emptyList(),
    val confianca: Int = 50,
)

/** Uma análise de um caso, salva a cada passo (C2.4). */
@Serializable data class SessaoAnalise(
    val id: String,
    val casoId: String,
    val etapa: Etapa = Etapa.INVESTIGACAO,
    val perguntas: List<Pergunta> = emptyList(),
    val notas: List<Nota> = emptyList(),
    val decisao: Decisao = Decisao(),
    val criadaEm: Long,
    val atualizadaEm: Long,
)

/** Responde perguntas sobre o caso; fato oculto só é liberado pela pergunta que bate com o gatilho (C2.1). */
interface Investigador {
    suspend fun perguntar(caso: Caso, sessao: SessaoAnalise, texto: String): Pergunta
    /** Perguntas sugeridas, sem revelar fatos ocultos. */
    fun sugestoes(caso: Caso, sessao: SessaoAnalise): List<String>
}

/** Sessões guardadas no aparelho. */
interface ArquivoSessoes {
    suspend fun salvar(sessao: SessaoAnalise)
    suspend fun buscar(id: String): SessaoAnalise?
    /** Sessão de análise mais recente do caso, se houver. */
    suspend fun doCaso(casoId: String): SessaoAnalise?
}

/** Aviso de cota antes de começar (C2.5): devolve texto se a última falha de cota foi recente. */
interface AvisoCota {
    suspend fun aviso(): String?
}
