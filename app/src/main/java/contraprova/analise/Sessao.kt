package contraprova.analise

import contraprova.calibracao.NotaAutor
import contraprova.calibracao.OpiniaoIa
import contraprova.caso.Caso
import kotlinx.serialization.Serializable

/** Etapas do modo Análise; Back do Android volta uma etapa (C2.4). */
@Serializable enum class Etapa { INVESTIGACAO, HIPOTESES, DECISAO, CONTRAPROVA, RESULTADO, CONCLUIDA }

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
    val contraprova: Contraprova? = null,
    val resposta: RespostaContraprova? = null,
    val avaliacao: Avaliacao? = null,
    val criadaEm: Long,
    val atualizadaEm: Long,
    /** Procedência do exercício (M07): modelo de IA, versão dos prompts e caso de referência. Nulos em sessões antigas. */
    val modelo: String? = null,
    val versaoPrompt: String? = null,
    val casoReferenciaId: String? = null,
    /** Confiança (0–100) ao concluir a decisão, antes da contraprova (M11). Nula em sessões anteriores à v0.4.0. */
    val confiancaAntes: Int? = null,
    /** Confiança (0–100) registrada depois da contraprova (M11). Indicador exploratório, não probabilidade de acerto. */
    val confiancaDepois: Int? = null,
    /** Nota do gerente por critério, dada antes de ver a da IA (C6.1). Nunca vai para o avaliador. */
    val calibracao: NotaAutor? = null,
    /** A ficha cega foi aberta e ainda não foi respondida nem pulada: a nota da IA segue escondida (C6.1). */
    val fichaPendente: Boolean = false,
    /** Nota e comentário do gerente sobre a IA. Nunca vai para o avaliador. */
    val opiniaoIa: OpiniaoIa? = null,
)

/** Versão conjunta dos prompts do modo Análise: muda quando qualquer motor muda a sua. */
const val VERSAO_PROMPT_ANALISE = "${InvestigadorIa.VERSAO_PROMPT}+${ContraditorIa.VERSAO_PROMPT}+${AvaliadorIa.VERSAO_PROMPT}"

/** Registra a procedência do exercício; [casoReferenciaId] só quando o caso é da biblioteca de referência. */
fun SessaoAnalise.comProcedencia(
    modelo: String?,
    casoReferenciaId: String? = null,
): SessaoAnalise = copy(modelo = modelo, versaoPrompt = VERSAO_PROMPT_ANALISE, casoReferenciaId = casoReferenciaId)

/** Responde perguntas sobre o caso; fato oculto só é liberado pela pergunta que bate com o gatilho (C2.1). */
interface Investigador {
    suspend fun perguntar(
        caso: Caso,
        sessao: SessaoAnalise,
        texto: String,
    ): Pergunta

    /** Perguntas sugeridas, sem revelar fatos ocultos. */
    fun sugestoes(
        caso: Caso,
        sessao: SessaoAnalise,
    ): List<String>
}

/** Sessões guardadas no aparelho. */
interface ArquivoSessoes {
    suspend fun salvar(sessao: SessaoAnalise)

    suspend fun buscar(id: String): SessaoAnalise?

    suspend fun listar(): List<SessaoAnalise>

    /** Sessão de análise mais recente do caso, se houver. */
    suspend fun doCaso(casoId: String): SessaoAnalise?
}

/** Aviso de cota antes de começar (C2.5): devolve texto se a última falha de cota foi recente. */
interface AvisoCota {
    suspend fun aviso(): String?
}

/** Tese oposta à decisão do autor, com os mesmos dados, e um fato ou desfecho não considerado (C3.1). */
@Serializable data class Contraprova(
    val teseOposta: String,
    val argumentos: List<String>,
    val fatoNovo: String,
    val geradaEm: Long,
)

@Serializable enum class Escolha { SUSTENTO, REVISO }

/** Resposta do autor à contraprova (C3.2). [novaDecisao] só quando REVISO. */
@Serializable data class RespostaContraprova(
    val escolha: Escolha,
    val argumento: String,
    val novaDecisao: Decisao? = null,
    val naoTinhaPensado: Boolean = false,
    val respondidaEm: Long,
)

/** Rubrica D8, 100 pontos. */
@Serializable enum class Criterio(
    val maximo: Int,
    val rotulo: String,
) {
    CAPACIDADE_PAGAMENTO(30, "Capacidade de pagamento"),
    EVIDENCIAS(25, "Evidências e consistência"),
    RISCO(20, "Risco e mitigação"),
    JUSTIFICATIVA(15, "Justificativa"),
    INCERTEZA(10, "Incerteza e confiança"),
}

/**
 * [evidencia] é um trecho do que o autor escreveu (pergunta, nota, justificativa, condição ou argumento).
 * Quando o app reduz os pontos da IA, [pontosOriginais], [teto] e [razaoAjuste] guardam o que foi reduzido e por quê;
 * ficam nulos se não houve ajuste (e em avaliações antigas).
 */
@Serializable data class NotaCriterio(
    val criterio: Criterio,
    val pontos: Int,
    val evidencia: String,
    val comentario: String,
    val pontosOriginais: Int? = null,
    val teto: Int? = null,
    val razaoAjuste: String? = null,
)

/** Resultado (C3.3, C3.4): nunca "a decisão certa". */
@Serializable data class Avaliacao(
    val criterios: List<NotaCriterio>,
    val total: Int,
    val observado: List<String>,
    val inferencia: List<String>,
    val desconhecido: List<String>,
    val desfechosAlternativos: List<String>,
    val avaliadaEm: Long,
)

/** Gera a contraprova depois da decisão. */
interface Contraditor {
    suspend fun gerar(
        caso: Caso,
        sessao: SessaoAnalise,
    ): Contraprova
}

/** Avalia a sessão com resposta à contraprova. Lança [contraprova.ia.ErroIa] se a avaliação não passar na validação: erro, nunca nota. */
interface Avaliador {
    suspend fun avaliar(
        caso: Caso,
        sessao: SessaoAnalise,
    ): Avaliacao
}
