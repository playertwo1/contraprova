package contraprova.conversa

import contraprova.caso.Nivel

/**
 * Quanto a pergunta do gerente é específica (C25.2). A ordem importa: cada nível aceita a sua exigência ou qualquer uma acima.
 * O modelo classifica a fala atual; quem decide se o fato pode sair é o app, em [RegrasNivel.aceita].
 */
enum class TipoPergunta(
    val descricao: String,
) {
    NENHUMA("não pergunta nada sobre a empresa"),
    ABERTA("pergunta aberta sobre a empresa ou a operação, mesmo genérica"),
    DIRECIONADA("pergunta dirigida ao tema financeiro ou operacional do fato"),
    INVESTIGATIVA("pergunta sobre o tema do fato que usa algo que o cliente já disse nesta conversa"),
    TECNICA_COM_IMPACTO("pergunta técnica e precisa sobre o tema do fato, ligada ao efeito dele no negócio"),
}

/** O que cada nível muda no cliente (C25.1–C25.3, C25.8). Voz, história e crenças não mudam com o nível. */
data class RegrasNivel(
    val nivel: Int,
    /** Falas do gerente até o cliente encerrar por cansaço. */
    val paciencia: Int,
    val objecoesAtivas: Int,
    /** Pergunta mínima para um fato oculto sair. */
    val perguntaMinima: TipoPergunta,
    /** Se o cliente pode desistir por pressão, jargão vazio ou desrespeito. */
    val podeDesistir: Boolean,
    val confiancaInicial: Int,
    /** Quantos passos a confiança pode cair em uma fala; subir é sempre no máximo 1. */
    val quedaMaxima: Int,
    /** Confiança mínima necessária para o cliente aceitar encerrar em acordo. */
    val confiancaMinimaAcordo: Int,
    /** Confiança máxima na qual o cliente pode desistir quando [podeDesistir] está ativo. */
    val confiancaMaximaDesistencia: Int = CONFIANCA_MINIMA,
) {
    fun aceita(tipo: TipoPergunta): Boolean = tipo >= perguntaMinima
}

val REGRAS_NIVEL: List<RegrasNivel> =
    listOf(
        RegrasNivel(1, 12, 1, TipoPergunta.ABERTA, false, 3, 1, confiancaMinimaAcordo = 2),
        RegrasNivel(2, 10, 2, TipoPergunta.ABERTA, false, 2, 1, confiancaMinimaAcordo = 2),
        RegrasNivel(
            3,
            8,
            2,
            TipoPergunta.DIRECIONADA,
            true,
            2,
            1,
            confiancaMinimaAcordo = 3,
            confiancaMaximaDesistencia = CONFIANCA_MINIMA,
        ),
        RegrasNivel(
            4,
            6,
            3,
            TipoPergunta.INVESTIGATIVA,
            true,
            1,
            2,
            confiancaMinimaAcordo = 3,
            confiancaMaximaDesistencia = CONFIANCA_MINIMA,
        ),
        RegrasNivel(
            5,
            5,
            3,
            TipoPergunta.TECNICA_COM_IMPACTO,
            true,
            1,
            2,
            confiancaMinimaAcordo = 3,
            confiancaMaximaDesistencia = 1,
        ),
    )

fun regrasNivel(nivel: Int): RegrasNivel = REGRAS_NIVEL[nivel.coerceIn(1, 5) - 1]

/** Nível sugerido para conversas que nascem de um caso (C25.6); o gerente pode trocar antes de começar. */
fun nivelSugerido(nivel: Nivel): Int =
    when (nivel) {
        Nivel.INICIANTE -> 1
        Nivel.INTERMEDIARIO -> 3
        Nivel.AVANCADO -> 4
    }

/** Regras do nível desta conversa. Nulo em sessões anteriores à C25, que terminam com as regras com que começaram. */
val SessaoConversa.regras: RegrasNivel?
    get() = nivelDificuldade?.let(::regrasNivel)

/** Falas permitidas nesta conversa; [padrao] vale para sessões anteriores à C25. */
fun SessaoConversa.limiteDeFalas(padrao: Int): Int = regras?.paciencia ?: padrao

/** Confiança antes da primeira resposta do cliente. */
val SessaoConversa.confiancaDePartida: Int
    get() = regras?.confiancaInicial ?: CONFIANCA_INICIAL
