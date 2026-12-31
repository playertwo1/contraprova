package contraprova.conversa

/** O que a nota não fechou, por que isso pesa e uma pergunta para a próxima tentativa (M14). */
data class LacunaFeedback(
    val incerto: String,
    val porqueImporta: String,
    val perguntaAlternativa: String,
)

/**
 * Deriva a lacuna do comentário do critério, sem nova chamada de IA.
 * A primeira frase é o que ficou incerto; a seguinte, por que importa; uma frase com "?" vira a pergunta alternativa.
 */
fun derivarLacuna(
    comentario: String,
    assunto: String,
): LacunaFeedback {
    val limpo =
        comentario
            .substringBefore(" (ajustado pelo app")
            .substringBefore(" (Nota ajustada pelo app")
            .trim()
    val frases = limpo.split(Regex("(?<=[.!?])\\s+")).map { it.trim() }.filter { it.isNotEmpty() }
    val pergunta = frases.firstOrNull { it.endsWith("?") && it.length >= 12 }
    val resto = frases.filter { it != pergunta }
    val incerto = resto.firstOrNull() ?: "A avaliação não explicou o que faltou em $assunto."
    val porque =
        resto.drop(1).firstOrNull()
            ?: "Esse ponto conta na nota de $assunto."
    val alternativa = pergunta ?: "O que você perguntaria ao cliente para ir melhor em $assunto?"
    return LacunaFeedback(incerto, porque, alternativa)
}

fun lacunaDoCriterio(
    nota: NotaCriterioConversa,
    criterios: List<CriterioConversa>,
): LacunaFeedback {
    val nome = criterios.firstOrNull { it.id == nota.criterioId }?.nome ?: nota.criterioId
    return derivarLacuna(nota.justificativa, nome)
}

/** Ligação entre um critério e uma fala citada. A avaliação já guarda os ids em [NotaCriterioConversa.mensagens]. */
data class VinculoCriterio(
    val criterioId: String,
    val mensagemId: String,
)

fun vinculosConversa(avaliacao: AvaliacaoConversa): List<VinculoCriterio> =
    avaliacao.criterios.flatMap { nota ->
        nota.mensagens.distinct().map { VinculoCriterio(nota.criterioId, it) }
    }

fun mensagensDoCriterio(
    vinculos: List<VinculoCriterio>,
    criterioId: String,
): List<String> = vinculos.filter { it.criterioId == criterioId }.map { it.mensagemId }.distinct()

fun criteriosDaMensagem(
    vinculos: List<VinculoCriterio>,
    mensagemId: String,
): List<String> = vinculos.filter { it.mensagemId == mensagemId }.map { it.criterioId }.distinct()

/** Nota de um critério nas duas tentativas. Nulo quando aquela tentativa não tem o critério. */
data class LinhaComparacao(
    val criterioId: String,
    val original: Int?,
    val tentativa: Int?,
)

data class ComparacaoNotas(
    val originalTotal: Int?,
    val tentativaTotal: Int?,
    val criterios: List<LinhaComparacao>,
)

/** Compara as notas da sessão original e da repetição, na ordem da rubrica. */
fun compararNotas(
    original: AvaliacaoConversa?,
    tentativa: AvaliacaoConversa?,
    ordem: List<String>,
): ComparacaoNotas {
    val ids =
        (
            ordem + original?.criterios.orEmpty().map { it.criterioId } + tentativa?.criterios.orEmpty().map { it.criterioId }
        ).distinct()
    return ComparacaoNotas(
        originalTotal = original?.total,
        tentativaTotal = tentativa?.total,
        criterios =
            ids.map { id ->
                LinhaComparacao(
                    id,
                    original?.criterios?.firstOrNull { it.criterioId == id }?.nota,
                    tentativa?.criterios?.firstOrNull { it.criterioId == id }?.nota,
                )
            },
    )
}

/**
 * Nova sessão com as mensagens até [mensagemId] (inclusive) e [SessaoConversa.tentativaDe] apontando para a original.
 * Não altera [original]. Os fatos da tentativa são os contados pelo cliente nas falas copiadas (até o corte, inclusive);
 * os contados depois do corte não entram. Conversas antigas, sem marca por fala, começam sem fatos.
 * A avaliação e o encerramento não são copiados. As falas copiadas recebem ids novos para a repetição agendar as próprias revisões.
 */
fun repetirAPartirDe(
    original: SessaoConversa,
    mensagemId: String,
    novoId: String,
    agora: Long,
): SessaoConversa? {
    val indice = original.mensagens.indexOfFirst { it.id == mensagemId }
    return if (indice < 0) null else repetirCom(original, indice + 1, novoId, agora)
}

/** Nova tentativa que para logo antes de [mensagemId], para o gerente dizer outra coisa no lugar. */
fun trocarFala(
    original: SessaoConversa,
    mensagemId: String,
    novoId: String,
    agora: Long,
): SessaoConversa? {
    val indice = original.mensagens.indexOfFirst { it.id == mensagemId }
    return if (indice < 0) null else repetirCom(original, indice, novoId, agora)
}

private fun repetirCom(
    original: SessaoConversa,
    quantas: Int,
    novoId: String,
    agora: Long,
): SessaoConversa {
    val copiadas =
        original.mensagens.take(quantas).mapIndexed { i, mensagem ->
            mensagem.copy(id = "$novoId-$i")
        }
    return SessaoConversa(
        id = novoId,
        casoId = original.casoId,
        persona = original.persona,
        mensagens = copiadas,
        fatosRevelados = copiadas.flatMap { it.fatosRevelados }.distinct(),
        humor = "neutro",
        encerramento = null,
        avaliacao = null,
        criadaEm = agora,
        atualizadaEm = agora,
        modelo = original.modelo,
        versaoPrompt = original.versaoPrompt,
        casoReferenciaId = original.casoReferenciaId,
        tentativaDe = original.id,
        dicasUsadas = 0,
    )
}
