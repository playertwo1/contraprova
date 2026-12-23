package contraprova.analise

import contraprova.REGEX_ESPACOS
import contraprova.REGEX_NAO_LETRA_DIGITO
import contraprova.caso.Caso
import contraprova.ia.ErroIa
import contraprova.ia.Papel
import contraprova.ia.ProvedorIa
import contraprova.ia.TipoErroIa
import contraprova.normalizarSemAcentos
import kotlinx.serialization.Serializable
import kotlinx.serialization.decodeFromString
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

class AvaliadorIa(
    private val provedor: ProvedorIa,
    private val agora: () -> Long,
) : Avaliador {
    override suspend fun avaliar(
        caso: Caso,
        sessao: SessaoAnalise,
    ): Avaliacao {
        val resposta =
            sessao.resposta ?: throw ErroIa("Responda à contraprova antes de receber a avaliação.")
        val textos = textosDoAutor(sessao)
        val prompt =
            buildString {
                appendLine("[PAPEL E IMPARCIALIDADE]")
                appendLine(
                    "Avalie a qualidade do raciocínio de análise de crédito PJ em português do Brasil (pt-BR), não uma resposta esperada: decisões diferentes podem receber nota alta quando bem fundamentadas.",
                )
                appendLine("Nunca fale em decisão certa ou resposta correta.")
                appendLine()
                appendLine("[RUBRICA D8 E ESCALA]")
                appendLine(
                    "Rubrica D8: Capacidade de pagamento (0–30), Evidências e consistência (0–25), Risco e mitigação (0–20), Justificativa (0–15), Incerteza e confiança (0–10).",
                )
                appendLine(
                    "Faixas de referência por critério, proporcionais ao máximo: excelente ≥ 85% do máximo, bom 65–84%, regular 40–64%, fraco < 40%. Use a escala inteira, incluindo notas baixas quando os critérios não forem atendidos.",
                )
                appendLine(
                    "A resposta à contraprova (sustento/reviso e argumento) é evidência relevante para Justificativa e Incerteza.",
                )
                appendLine()
                appendLine("[RIGOR, EVIDÊNCIAS E CLAREZA DIDÁTICA]")
                appendLine(
                    "Cada critério deve citar LITERALMENTE um trecho de pelo menos 8 caracteres extraído dos textos elegíveis do autor abaixo. Não invente citações nem atribua ao autor falas da IA.",
                )
                appendLine(
                    "Nos comentários e nas listas (observado, inferencia, desconhecido, desfechosAlternativos), traduza termos financeiros e indicadores do dossiê para linguagem clara e prática — explicando o impacto real na atividade da empresa e no pagamento do crédito sem perder rigor técnico.",
                )
                appendLine(
                    "Separe estritamente observado (fatos do dossiê/sessão), inferencia (interpretação analítica) e desconhecido (lacunas e documentos faltantes); proponha ao menos um desfecho alternativo plausível baseado no dossiê.",
                )
                appendLine()
                appendLine("[FORMATO DE SAÍDA]")
                appendLine(
                    "Responda somente o JSON do schema estrito, sem texto adicional e sem propriedades extras.",
                )
                appendLine()
                appendLine("[CONTEXTO]")
                appendLine("Dossiê: ${Json.encodeToString(caso)}")
                appendLine("Sessão: ${Json.encodeToString(sessao)}")
                appendLine(
                    "Textos elegíveis do autor para evidência literal: ${Json.encodeToString(textos)}",
                )
                appendLine("Resposta à contraprova: ${Json.encodeToString(resposta)}")
            }
        val json = provedor.gerarJson(Papel.AVALIADOR, prompt, SCHEMA)
        val dados =
            try {
                Json.decodeFromString<DadosAvaliacao>(json)
            } catch (
                _: Exception,
            ) {
                throw ErroIa("A avaliação veio em formato inválido", TipoErroIa.AVALIACAO_INVALIDA)
            }
        if (problemasAvaliacao(
                dados,
                textos,
            ).isNotEmpty()
        ) {
            throw ErroIa(
                "A avaliação veio inconsistente e não foi aceita. Tente avaliar de novo.",
                TipoErroIa.AVALIACAO_INVALIDA,
            )
        }
        val decisaoFinal =
            if (resposta.escolha ==
                Escolha.REVISO
            ) {
                resposta.novaDecisao ?: sessao.decisao
            } else {
                sessao.decisao
            }
        val aval =
            Avaliacao(
                dados.criterios,
                dados.criterios.sumOf {
                    it.pontos
                },
                dados.observado,
                dados.inferencia,
                dados.desconhecido,
                dados.desfechosAlternativos,
                agora(),
            )
        return ajustarIncerteza(aval, decisaoFinal.confianca, caso.documentosFaltantes.size)
    }

    companion object {
        /** Versão do prompt (M07); incremente ao mudar o texto do prompt de avaliador. */
        const val VERSAO_PROMPT = "avaliador-v3"
        const val SCHEMA = """{"type":"object","properties":{"criterios":{"type":"array","items":{"type":"object","properties":{"criterio":{"type":"string","enum":["CAPACIDADE_PAGAMENTO","EVIDENCIAS","RISCO","JUSTIFICATIVA","INCERTEZA"]},"pontos":{"type":"integer"},"evidencia":{"type":"string"},"comentario":{"type":"string"}},"required":["criterio","pontos","evidencia","comentario"],"additionalProperties":false}},"observado":{"type":"array","items":{"type":"string"}},"inferencia":{"type":"array","items":{"type":"string"}},"desconhecido":{"type":"array","items":{"type":"string"}},"desfechosAlternativos":{"type":"array","items":{"type":"string"}}},"required":["criterios","observado","inferencia","desconhecido","desfechosAlternativos"],"additionalProperties":false}"""
    }
}

fun ajustarIncerteza(
    avaliacao: Avaliacao,
    confianca: Int,
    documentosFaltantes: Int,
): Avaliacao {
    if (confianca < 90 || documentosFaltantes < 3) return avaliacao
    val criterios =
        avaliacao.criterios.map { criterio ->
            if (criterio.criterio == Criterio.INCERTEZA && criterio.pontos > 4) {
                criterio.copy(
                    pontos = 4,
                    comentario =
                        criterio.comentario +
                            " (ajustado pelo app: confiança de $confianca% com $documentosFaltantes documentos faltando)",
                    pontosOriginais = criterio.pontos,
                    teto = 4,
                    razaoAjuste = "confiança de $confianca% com $documentosFaltantes documentos faltando limita incerteza e confiança a 4 pontos",
                )
            } else {
                criterio
            }
        }
    return if (criterios ==
        avaliacao.criterios
    ) {
        avaliacao
    } else {
        avaliacao.copy(criterios = criterios, total = criterios.sumOf { it.pontos })
    }
}

@Serializable data class DadosAvaliacao(
    val criterios: List<NotaCriterio>,
    val observado: List<String>,
    val inferencia: List<String>,
    val desconhecido: List<String>,
    val desfechosAlternativos: List<String>,
)

fun problemasAvaliacao(
    dados: DadosAvaliacao,
    textosDoAutor: List<String>,
): List<String> {
    val problemas = mutableListOf<String>()
    val esperados = Criterio.entries.toSet()
    if (dados.criterios.size != esperados.size ||
        dados.criterios.map { it.criterio }.toSet() != esperados
    ) {
        problemas +=
            "Deve haver exatamente um de cada critério."
    }
    dados.criterios.forEach { n ->
        if (n.pontos !in
            0..n.criterio.maximo
        ) {
            problemas += "Pontuação fora da faixa em ${n.criterio}."
        }
        if (n.evidencia.trim().length < 8 ||
            textosDoAutor.none {
                normalizarAvaliacao(it).contains(normalizarAvaliacao(n.evidencia))
            }
        ) {
            problemas +=
                "Evidência ausente dos textos do autor em ${n.criterio}."
        }
    }
    if (dados.observado.none { it.isNotBlank() }) problemas += "Observado não pode estar vazio."
    if (dados.inferencia.none { it.isNotBlank() }) problemas += "Inferência não pode estar vazia."
    if (dados.desconhecido.none { it.isNotBlank() }) {
        problemas +=
            "Desconhecido não pode estar vazio."
    }
    if (dados.desfechosAlternativos.none { it.isNotBlank() }) {
        problemas +=
            "Inclua ao menos um desfecho alternativo."
    }
    val saidas =
        dados.criterios.flatMap { listOf(it.evidencia, it.comentario) } + dados.observado +
            dados.inferencia +
            dados.desconhecido +
            dados.desfechosAlternativos
    if (saidas.any(::afirmaFraseProibida)) {
        problemas +=
            "A avaliação não pode declarar decisão certa ou resposta correta."
    }
    return problemas
}

internal fun textosDoAutor(s: SessaoAnalise): List<String> =
    buildList {
        s.perguntas.forEach { add(it.texto) } // a resposta é da persona (IA), não do autor
        s.notas.forEach { add(it.texto) }
        add(s.decisao.justificativa)
        addAll(s.decisao.condicoes)
        s.resposta?.let {
            add(it.argumento)
            it.novaDecisao?.let { d ->
                add(d.justificativa)
                addAll(d.condicoes)
            }
        }
    }

private val frasesProibidas = listOf("decisao certa", "resposta correta")
private val negacoes = setOf("nao", "jamais", "nunca", "nem", "sem")
private val REGEX_CORTE_ORACAO = Regex("[.!?;]+")
private val REGEX_NAO_LETRA_DIGITO_OU_CORTE = Regex("[^\\p{L}\\p{Nd}\\s|]")

/** Aspas e pontuação saem para a evidência continuar sendo o mesmo trecho. */
private fun normalizarAvaliacao(s: String): String =
    normalizarSemAcentos(s)
        .replace(REGEX_NAO_LETRA_DIGITO, " ")
        .replace(REGEX_ESPACOS, " ")
        .trim()

/** Igual à normalização da evidência, mas conserva corte de frase para a negação não vazar de outra oração. */
private fun normalizarParaProibicao(s: String): String =
    normalizarSemAcentos(s)
        .replace(REGEX_CORTE_ORACAO, " | ")
        .replace(REGEX_NAO_LETRA_DIGITO_OU_CORTE, " ")
        .replace(REGEX_ESPACOS, " ")
        .trim()

private fun afirmaFraseProibida(texto: String): Boolean {
    val normalizado = normalizarParaProibicao(texto)
    return frasesProibidas.any { ocorreComoAfirmacao(normalizado, it) }
}

private fun ocorreComoAfirmacao(
    texto: String,
    frase: String,
): Boolean {
    var inicio = 0
    while (inicio < texto.length) {
        val indice = texto.indexOf(frase, inicio)
        if (indice < 0) return false
        val fim = indice + frase.length
        val palavraInteira =
            (indice == 0 || !texto[indice - 1].isLetterOrDigit()) &&
                (fim == texto.length || !texto[fim].isLetterOrDigit())
        if (palavraInteira && !temNegacaoAntes(texto, indice)) return true
        inicio = indice + frase.length
    }
    return false
}

private fun temNegacaoAntes(
    texto: String,
    indice: Int,
): Boolean {
    val clausula = texto.substring(0, indice).substringAfterLast('|')
    val palavras = clausula.trim().split(REGEX_ESPACOS).filter { it.isNotEmpty() && it != "|" }
    return palavras.takeLast(6).any { it in negacoes }
}
