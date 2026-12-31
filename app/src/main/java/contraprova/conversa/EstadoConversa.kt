package contraprova.conversa

import contraprova.caso.Caso
import contraprova.caso.FatoOculto
import java.util.Locale

fun falasDoGerente(sessao: SessaoConversa): Int = sessao.mensagens.count { it.autor == Autor.GERENTE }

/** Valida encerramentos propostos pelo cliente, reservando cansaço para o controle de falas do app. */
internal fun RegrasNivel.validarEncerramento(tipo: TipoEncerramento?): TipoEncerramento? =
    when (tipo) {
        TipoEncerramento.ACORDO -> tipo
        TipoEncerramento.DESISTENCIA -> tipo.takeIf { podeDesistir }
        else -> null
    }

/** O cliente encerrou ou o gerente gastou todas as falas. */
internal fun SessaoConversa.fechada(limiteFalas: Int): Boolean = encerramento != null || falasDoGerente(this) >= limiteFalas

fun podeEnviar(
    sessao: SessaoConversa,
    limite: Int,
    texto: String,
    aguardando: Boolean = false,
    editando: Boolean = false,
): Boolean =
    !aguardando &&
        sessao.avaliacao == null &&
        texto.isNotBlank() &&
        (editando || !sessao.fechada(limite))

fun podeAvaliar(sessao: SessaoConversa): Boolean = falasDoGerente(sessao) > 0

/** Metadados derivados da fala do gerente selecionada para edição inline e retrocesso. */
data class ContextoEdicaoMensagem(
    val mensagemId: String,
    val indice: Int,
    val numeroFala: Int,
    val turnosSeguintesDescartados: Int,
    val textoOriginal: String,
)

/** Calcula posição e impacto de retrocesso para uma fala enviada do gerente; nulo se não editável. */
fun contextoEdicaoMensagem(
    sessao: SessaoConversa,
    mensagemId: String,
): ContextoEdicaoMensagem? {
    if (sessao.avaliacao != null) return null
    val indice = sessao.mensagens.indexOfFirst { it.id == mensagemId && it.autor == Autor.GERENTE }
    if (indice < 0) return null
    val numeroFala = sessao.mensagens.take(indice + 1).count { it.autor == Autor.GERENTE }
    val turnosSeguintes = sessao.mensagens.drop(indice + 1).count { it.autor == Autor.GERENTE }
    return ContextoEdicaoMensagem(
        mensagemId = mensagemId,
        indice = indice,
        numeroFala = numeroFala,
        turnosSeguintesDescartados = turnosSeguintes,
        textoOriginal = sessao.mensagens[indice].texto,
    )
}

/**
 * Retrocede [sessao] para o estado imediatamente anterior à fala [mensagemId] do gerente:
 * trunca mensagens a partir dela, recalcula [SessaoConversa.fatosRevelados] das falas mantidas do cliente,
 * restaura o humor anterior (ou "neutro" em sessões legadas) e limpa [SessaoConversa.encerramento].
 */
fun retrocederAntesDe(
    sessao: SessaoConversa,
    mensagemId: String,
): SessaoConversa? {
    val indice = sessao.mensagens.indexOfFirst { it.id == mensagemId && it.autor == Autor.GERENTE }
    if (indice < 0) return null
    val mantidas = sessao.mensagens.take(indice)
    val idsMantidos = mantidas.map { it.id }.toSet()
    val fatosMantidos =
        mantidas
            .filter { it.autor == Autor.CLIENTE }
            .flatMap { it.fatosRevelados }
            .distinct()
    val ultimaCliente = mantidas.lastOrNull { it.autor == Autor.CLIENTE }
    val humorAnterior =
        ultimaCliente
            ?.humor
            ?.takeIf(String::isNotBlank)
            ?: "neutro"
    val mudancasMantidas =
        sessao.mudancasConfianca.filter {
            it.mensagemGerenteId in idsMantidos && it.mensagemClienteId in idsMantidos
        }
    val estadoRestaurado =
        if (sessao.regras != null || sessao.estadoMental != null || ultimaCliente?.confiancaApos != null || mudancasMantidas.isNotEmpty()) {
            EstadoMentalCliente(
                confianca = (ultimaCliente?.confiancaApos ?: sessao.confiancaDePartida).coerceIn(CONFIANCA_MINIMA, CONFIANCA_MAXIMA),
                emocao = humorAnterior,
                preocupacaoAberta = ultimaCliente?.preocupacaoApos,
            )
        } else {
            null
        }
    return sessao.copy(
        mensagens = mantidas,
        fatosRevelados = fatosMantidos,
        humor = humorAnterior,
        encerramento = null,
        tipoEncerramento = null,
        encerramentoMensagemId = null,
        estadoMental = estadoRestaurado,
        mudancasConfianca = mudancasMantidas,
    )
}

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
