package contraprova.conversa

import contraprova.normalizarAlfanumerico
import contraprova.normalizarSemAcentos

private val REGEX_FIM_FRASE = Regex("[.!?\\n]+")
private val REGEX_CITACAO_ESTILO = Regex("[\"'“]([^\"'”]{12,})[\"'”]")
private const val TAMANHO_MINIMO_FRASE_REPETIDA = 18
private const val TAMANHO_MINIMO_ABERTURA_DUAS_PALAVRAS = 8

/**
 * Limita a transição de confiança a no máximo um passo de subida e [quedaMaxima] de queda por turno dentro de [CONFIANCA_MINIMA]..[CONFIANCA_MAXIMA].
 * Quando [proposta] é nula, preserva [anterior] dentro do intervalo válido.
 */
fun limitarPassoConfianca(
    anterior: Int,
    proposta: Int?,
    quedaMaxima: Int = 1,
): Int {
    val base = anterior.coerceIn(CONFIANCA_MINIMA, CONFIANCA_MAXIMA)
    if (proposta == null) return base
    return proposta
        .coerceIn(base - quedaMaxima.coerceIn(0, CONFIANCA_MAXIMA - CONFIANCA_MINIMA), base + 1)
        .coerceIn(CONFIANCA_MINIMA, CONFIANCA_MAXIMA)
}

/** Verifica se [emocao] pertence à lista fechada [EMOCOES_CLIENTE] (ignorando acentos e caixa). */
fun validarEmocaoCliente(emocao: String): Boolean = normalizarSemAcentos(emocao).trim() in EMOCOES_CLIENTE

/**
 * Confere localmente a qualidade e a naturalidade da fala do cliente virtual sem chamada extra de IA (C28.7).
 * Retorna `null` se a fala é aceitável ou o motivo da rejeição para correção na retentativa.
 */
fun problemaQualidadeFalaCliente(
    resposta: String,
    humor: String,
    historico: List<Mensagem>,
    persona: PersonaCliente,
    validarEmocaoListaFechada: Boolean = true,
): String? {
    if (validarEmocaoListaFechada && !validarEmocaoCliente(humor)) {
        return "emoção '$humor' fora da lista permitida (${EMOCOES_CLIENTE.joinToString()})"
    }

    val dadosReais = detectarDadosBancariosReais(resposta)
    if (dadosReais.isNotEmpty()) {
        return "mencionou dados pessoais ou bancários reais (${dadosReais.joinToString { it.rotulo }}) — use apenas dados e bancos fictícios"
    }

    val falasCliente = historico.filter { it.autor == Autor.CLIENTE }
    val respNorm = normalizarAlfanumerico(resposta)
    val palavrasAtual = respNorm.split(' ').filter(String::isNotBlank)

    if (respNorm.isNotEmpty() && falasCliente.any { normalizarAlfanumerico(it.texto) == respNorm }) {
        return "fala repetida integralmente de turno anterior do cliente"
    }

    val ultimaCliente = falasCliente.lastOrNull()?.texto
    if (ultimaCliente != null && palavrasAtual.isNotEmpty()) {
        val palavrasAnterior = normalizarAlfanumerico(ultimaCliente).split(' ').filter(String::isNotBlank)
        if (palavrasAtual.size >= 3 && palavrasAnterior.size >= 3 && palavrasAtual.take(3) == palavrasAnterior.take(3)) {
            return "começo repetido igual ao da fala anterior (${palavrasAtual.take(3).joinToString(" ")})"
        }
        if (palavrasAtual.size >= 2 && palavrasAnterior.size >= 2 && palavrasAtual.take(2) == palavrasAnterior.take(2)) {
            val duas = palavrasAtual.take(2).joinToString(" ")
            if (duas.length >= TAMANHO_MINIMO_ABERTURA_DUAS_PALAVRAS) {
                return "começo repetido igual ao da fala anterior ($duas)"
            }
        }
    }

    val frasesAnteriores =
        falasCliente
            .flatMap { extrairFrasesLongas(it.texto) }
            .toSet()
    val fraseRepetida = extrairFrasesLongas(resposta).firstOrNull { it in frasesAnteriores }
    if (fraseRepetida != null) {
        return "frase repetida de fala anterior do cliente"
    }

    val exemplosParaConferir =
        persona.exemplosFala.map { it.cliente } + extrairFrasesCitadasEstilo(persona.estiloFala)
    for (exemplo in exemplosParaConferir) {
        val exNorm = normalizarAlfanumerico(exemplo)
        if (exNorm.isNotEmpty() && exNorm == respNorm) {
            return "copiou literalmente um exemplo de fala da persona"
        }
        if (exNorm.length >= TAMANHO_MINIMO_FRASE_REPETIDA && exNorm in respNorm) {
            return "copiou trecho de exemplo de fala da persona"
        }
        val fraseExemplo = extrairFrasesLongas(exemplo).firstOrNull { it in respNorm }
        if (fraseExemplo != null) {
            return "copiou trecho de exemplo de fala da persona"
        }
    }

    return null
}

/**
 * Monta um lembrete curto de até 3 linhas para ir depois do histórico (C28.6):
 * (1) voz do cliente, (2) estado atual e comportamento correspondente, (3) limites do que não sabe e fato oculto.
 */
fun montarLembretePosHistorico(
    persona: PersonaCliente,
    estado: EstadoMentalCliente,
): String {
    val voz = persona.estiloFala.ifBlank { persona.temperamento }.limparLinha()
    val linha1 = "Voz de ${persona.nome.limparLinha()}: $voz."

    val confianca = estado.confianca.coerceIn(CONFIANCA_MINIMA, CONFIANCA_MAXIMA)
    val comportamento =
        when {
            confianca >= 3 && persona.quandoConfia.isNotBlank() -> persona.quandoConfia.limparLinha()
            confianca <= 1 && persona.quandoDesconfia.isNotBlank() -> persona.quandoDesconfia.limparLinha()
            else -> ""
        }
    val preocupacao =
        estado.preocupacaoAberta
            ?.trim()
            ?.takeIf(String::isNotBlank)
            ?.let { "; preocupação aberta: ${it.limparLinha()}" }
            .orEmpty()
    val comportamentoTexto = if (comportamento.isNotBlank()) " — $comportamento" else ""
    val linha2 = "Estado: confiança $confianca/$CONFIANCA_MAXIMA, emoção ${estado.emocao.limparLinha()}$preocupacao$comportamentoTexto."

    val naoSabeTexto =
        persona.naoSabe
            .map { it.limparLinha() }
            .filter(String::isNotBlank)
            .take(4)
            .takeIf { it.isNotEmpty() }
            ?.joinToString(", ")
            ?.let { "Não sabe: $it. " }
            .orEmpty()
    val linha3 = "Limites: ${naoSabeTexto}Confiança alta nunca libera fato oculto sem a pergunta certa."

    return listOf(linha1, linha2, linha3).joinToString("\n")
}

private fun extrairFrasesLongas(texto: String): List<String> =
    texto
        .split(REGEX_FIM_FRASE)
        .map(::normalizarAlfanumerico)
        .filter { it.length >= TAMANHO_MINIMO_FRASE_REPETIDA }

private fun extrairFrasesCitadasEstilo(estiloFala: String): List<String> =
    REGEX_CITACAO_ESTILO
        .findAll(estiloFala)
        .map { it.groupValues[1].trim() }
        .filter(String::isNotEmpty)
        .toList()

private fun String.limparLinha(): String =
    replace('\r', ' ')
        .replace('\n', ' ')
        .trim()
