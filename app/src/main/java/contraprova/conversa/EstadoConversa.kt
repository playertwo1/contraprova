package contraprova.conversa

import contraprova.caso.Caso
import contraprova.caso.FatoOculto
import java.util.Locale

fun falasDoGerente(sessao: SessaoConversa): Int =
    sessao.mensagens.count {
        it.autor == Autor.GERENTE
    }

fun podeEnviar(
    sessao: SessaoConversa,
    limite: Int,
    texto: String,
    aguardando: Boolean = false,
): Boolean =
    !aguardando &&
        sessao.encerramento == null &&
        falasDoGerente(sessao) < limite &&
        texto.isNotBlank()

fun podeAvaliar(sessao: SessaoConversa): Boolean = falasDoGerente(sessao) > 0

private val localePtBr = Locale.forLanguageTag("pt-BR")

/** Extrai até duas iniciais em maiúsculas do nome da persona; usa "CL" como fallback. */
internal fun iniciaisPersona(nome: String?): String {
    val partes =
        nome
            .orEmpty()
            .trim()
            .split(Regex("\\s+"))
            .filter(String::isNotBlank)
    return when {
        partes.isEmpty() -> "CL"
        partes.size == 1 -> partes.first().take(2).uppercase(localePtBr)
        else -> (partes.first().take(1) + partes.last().take(1)).uppercase(localePtBr)
    }
}

/** Formata o humor atual da persona com a primeira letra em maiúscula para o subtítulo do cabeçalho. */
internal fun formatarHumor(humor: String): String {
    val limpo = humor.trim()
    if (limpo.isEmpty()) return "Neutro"
    return limpo.replaceFirstChar {
        if (it.isLowerCase()) it.titlecase(localePtBr) else it.toString()
    }
}

/** Resolve apenas os ids já revelados contra [Caso.fatosOcultos], sem expor fatos ainda ocultos. */
internal fun resolverFatosRevelados(
    caso: Caso,
    idsRevelados: List<String>,
): List<FatoOculto> {
    if (idsRevelados.isEmpty() || caso.fatosOcultos.isEmpty()) return emptyList()
    val porId = caso.fatosOcultos.associateBy { it.id }
    return idsRevelados.distinct().mapNotNull { porId[it] }
}

/** Índice alvo para rolagem automática da lista de mensagens. */
internal fun ultimoIndiceRolagemConversa(quantidadeMensagens: Int): Int? = if (quantidadeMensagens > 0) quantidadeMensagens - 1 else null
