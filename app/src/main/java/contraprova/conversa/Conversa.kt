package contraprova.conversa

import contraprova.caso.Caso
import kotlinx.serialization.Serializable

/** Cliente virtual gerado a partir do caso (C4.2). Fatos ocultos são os do próprio [Caso]. */
@Serializable data class PersonaCliente(
    val nome: String,
    val idade: Int,
    val cargo: String,
    val temperamento: String,
    val estiloFala: String,
    val prioridades: List<String>,
    val irritaCom: List<String>,
    val objecoes: List<String>,
    val naoAceita: String,
)

@Serializable enum class Autor { GERENTE, CLIENTE }

@Serializable data class Mensagem(val id: String, val autor: Autor, val texto: String, val enviadaEm: Long)

/** Resposta do cliente a cada turno; [fatosRevelados] são ids de [contraprova.caso.FatoOculto]. */
@Serializable data class TurnoCliente(
    val resposta: String,
    val fatosRevelados: List<String>,
    val humor: String,
    val encerrar: String? = null,
)

/** Critério da rubrica de conversa (6 critérios, D3). */
@Serializable data class CriterioConversa(val id: String, val nome: String, val pergunta: String, val maximo: Int)

/**
 * [mensagens] são ids de [Mensagem] do gerente citadas como evidência.
 * Quando o app reduz a nota da IA, [notaOriginal], [teto] e [razaoAjuste] guardam o que foi reduzido e por quê;
 * ficam nulos se não houve ajuste (e em avaliações antigas).
 */
@Serializable data class NotaCriterioConversa(
    val criterioId: String,
    val nota: Int,
    val justificativa: String,
    val mensagens: List<String>,
    val notaOriginal: Int? = null,
    val teto: Int? = null,
    val razaoAjuste: String? = null,
)

@Serializable enum class TipoComentario { PONTO_FORTE, PONTO_FRACO, NEUTRO }

/** Comentário do replay, turno a turno (C4.4). */
@Serializable data class ComentarioReplay(
    val mensagemId: String,
    val tipo: TipoComentario,
    val texto: String,
    val reescrita: String? = null,
)

/** [total] de 0 a 100, calculado pelo app. */
@Serializable data class AvaliacaoConversa(
    val criterios: List<NotaCriterioConversa>,
    val total: Int,
    val resumo: String,
    val comentarios: List<ComentarioReplay>,
    val avaliadaEm: Long,
)

@Serializable data class SessaoConversa(
    val id: String,
    val casoId: String,
    val persona: PersonaCliente? = null,
    val mensagens: List<Mensagem> = emptyList(),
    val fatosRevelados: List<String> = emptyList(),
    val humor: String = "neutro",
    val encerramento: String? = null,
    val avaliacao: AvaliacaoConversa? = null,
    val criadaEm: Long,
    val atualizadaEm: Long,
)

interface GeradorPersona {
    suspend fun gerar(caso: Caso): PersonaCliente
}

interface ClienteVirtual {
    /** Falas do gerente permitidas por conversa. */
    val limiteFalas: Int
    suspend fun responder(caso: Caso, sessao: SessaoConversa, texto: String): TurnoCliente
}

/** Lança [contraprova.ia.ErroIa] se a avaliação citar mensagem inexistente ou sair da faixa: erro, nunca nota. */
interface AvaliadorConversa {
    val criterios: List<CriterioConversa>
    suspend fun avaliar(caso: Caso, sessao: SessaoConversa): AvaliacaoConversa
}

interface ArquivoConversas {
    suspend fun salvar(sessao: SessaoConversa)
    suspend fun buscar(id: String): SessaoConversa?
    suspend fun listar(): List<SessaoConversa>
    suspend fun doCaso(casoId: String): SessaoConversa?
}
