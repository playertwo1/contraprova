package contraprova.laboratorio

import contraprova.conversa.ClienteElenco
import contraprova.conversa.ELENCO_CLIENTES
import contraprova.normalizarSemAcentos
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.io.File
import kotlin.random.Random

/** Amostra bruta produzida por um cliente do elenco antes da anonimização. */
data class AmostraAtribuicaoCega(
    val clienteId: String,
    val perguntaGerente: String,
    val respostaCliente: String,
)

/** Item anonimizado exibido na planilha cega (zero nomes de persona, empresa ou pessoas em volta). */
@Serializable
data class ItemAtribuicaoCega(
    val itemId: String,
    val perguntaGerente: String,
    val falaAnonimizada: String,
    val palpiteClienteId: String = "",
)

/** Planilha cega exportável em JSON ou Markdown para o autor preencher sem pistas de nome. */
@Serializable
data class PlanilhaAtribuicaoCega(
    val versao: String,
    val totalItens: Int,
    val limiarAprovacaoCp28: Int,
    val itens: List<ItemAtribuicaoCega>,
)

/** Gabarito selado por SHA-256 mantido separado da planilha cega. */
@Serializable
data class GabaritoSelado(
    val versao: String,
    val gabarito: Map<String, String>,
    val seloSha256: String,
)

/** Pacote completo (planilha anonimizada + gabarito selado). */
data class PacoteCegoGerado(
    val planilha: PlanilhaAtribuicaoCega,
    val gabarito: GabaritoSelado,
)

/** Resultado individual por item na correção cega. */
@Serializable
data class ResultadoItemCego(
    val itemId: String,
    val esperadoClienteId: String,
    val palpiteClienteId: String,
    val acertou: Boolean,
)

/** Resultado agregado da avaliação cega (CP28: >= 9 de 12 acertos) + matriz de confusão. */
@Serializable
data class ResultadoAtribuicaoCega(
    val acertos: Int,
    val total: Int,
    val limiarCp28: Int,
    val aprovadoCp28: Boolean,
    val matrizConfusao: Map<String, Map<String, Int>>,
    val detalhes: List<ResultadoItemCego>,
)

/**
 * Exportador e corretor do teste cego de 12 falas (CP28).
 * Remove nomes de personas, empresas, IDs e pessoas em volta, embaralha 12 falas dos 6 clientes
 * (2 por cliente), exporta planilha em Markdown/JSON + gabarito selado e pontua contra o limiar de 9/12.
 */
object PacoteAtribuicaoCega {
    const val TOTAL_FALAS_CP28 = 12
    const val FALAS_POR_CLIENTE = 2
    const val LIMIAR_CP28 = 9
    private const val REDACAO = "[omitido]"
    private val JSON =
        Json {
            prettyPrint = true
            encodeDefaults = true
        }

    private val STOPWORDS =
        setOf(
            "da",
            "de",
            "do",
            "das",
            "dos",
            "dra",
            "dr",
            "dona",
            "seu",
            "sr",
            "sra",
            "ltda",
            "me",
            "mei",
            "e",
            "o",
            "a",
            "os",
            "as",
            "em",
            "no",
            "na",
        )

    /** Gera o pacote cego embaralhado a partir de 12 respostas (2 por cada um dos 6 clientes do elenco). */
    fun gerar(
        amostras: List<AmostraAtribuicaoCega>,
        versao: String,
        elenco: List<ClienteElenco> = ELENCO_CLIENTES,
        random: Random = Random.Default,
    ): PacoteCegoGerado {
        val idsEsperados = elenco.map { it.id }.toSet()
        require(amostras.size == TOTAL_FALAS_CP28) {
            "O pacote cego CP28 exige exatamente $TOTAL_FALAS_CP28 falas (recebidas=${amostras.size})."
        }
        val contagem = amostras.groupingBy { it.clienteId }.eachCount()
        idsEsperados.forEach { id ->
            val qtd = contagem[id] ?: 0
            require(qtd == FALAS_POR_CLIENTE) {
                "Cliente «$id» precisa ter exatamente $FALAS_POR_CLIENTE falas no pacote cego (atual=$qtd)."
            }
        }
        require(contagem.keys == idsEsperados) {
            "Clientes inesperados nas amostras: ${contagem.keys - idsEsperados}"
        }

        val termosSensiveis = coletarTermosSensiveis(elenco)
        val embaralhadas = amostras.shuffled(random)
        val itens = mutableListOf<ItemAtribuicaoCega>()
        val gabaritoMap = linkedMapOf<String, String>()

        embaralhadas.forEachIndexed { idx, amostra ->
            val itemId = "F%02d".format(idx + 1)
            val falaLimpa = anonimizarTexto(amostra.respostaCliente, termosSensiveis)
            val perguntaLimpa = anonimizarTexto(amostra.perguntaGerente, termosSensiveis)
            itens +=
                ItemAtribuicaoCega(
                    itemId = itemId,
                    perguntaGerente = perguntaLimpa,
                    falaAnonimizada = falaLimpa,
                    palpiteClienteId = "",
                )
            gabaritoMap[itemId] = amostra.clienteId
        }

        val planilha =
            PlanilhaAtribuicaoCega(
                versao = versao,
                totalItens = itens.size,
                limiarAprovacaoCp28 = LIMIAR_CP28,
                itens = itens,
            )
        val vazamentos = verificarSemVazamentoNomes(planilha, elenco)
        check(vazamentos.isEmpty()) {
            "Vazamento de nome detectado na planilha cega: ${vazamentos.joinToString()}"
        }

        val selo = calcularSelo(versao, gabaritoMap)
        return PacoteCegoGerado(
            planilha = planilha,
            gabarito = GabaritoSelado(versao = versao, gabarito = gabaritoMap, seloSha256 = selo),
        )
    }

    /** Verifica que nenhum nome de persona, ID de cliente, empresa ou pessoa em volta vazou na planilha. */
    fun verificarSemVazamentoNomes(
        planilha: PlanilhaAtribuicaoCega,
        elenco: List<ClienteElenco> = ELENCO_CLIENTES,
    ): List<String> {
        val termos = coletarTermosSensiveis(elenco)
        val textoPlanilha =
            normalizarSemAcentos(
                renderizarMarkdown(planilha) + "\n" + JSON.encodeToString(planilha),
            )
        return termos
            .filter { termo ->
                val norm = normalizarSemAcentos(termo)
                norm.length >= 3 && Regex("\\b${Regex.escape(norm)}\\b").containsMatchIn(textoPlanilha)
            }.distinct()
    }

    /** Exporta planilha (`.md` e `.json`) e gabarito selado (`gabarito-selado.json`) para [pasta]. */
    fun exportarArquivos(
        pacote: PacoteCegoGerado,
        pasta: File,
    ): ArquivosPacoteCego {
        pasta.mkdirs()
        val mdFile = File(pasta, "planilha-atribuicao-cega.md")
        val jsonFile = File(pasta, "planilha-atribuicao-cega.json")
        val gabaritoFile = File(pasta, "gabarito-selado.json")

        mdFile.writeText(renderizarMarkdown(pacote.planilha), Charsets.UTF_8)
        jsonFile.writeText(JSON.encodeToString(pacote.planilha), Charsets.UTF_8)
        gabaritoFile.writeText(JSON.encodeToString(pacote.gabarito), Charsets.UTF_8)
        return ArquivosPacoteCego(mdFile, jsonFile, gabaritoFile)
    }

    fun renderizarMarkdown(planilha: PlanilhaAtribuicaoCega): String =
        buildString {
            appendLine("# Planilha de Atribuição Cega (CP28)")
            appendLine()
            appendLine("- Versão: `${planilha.versao}`")
            appendLine("- Total de falas: ${planilha.totalItens}")
            appendLine("- Limiar CP28: ${planilha.limiarAprovacaoCp28}/${planilha.totalItens}")
            appendLine("- Instrução: preencha `palpite:` em cada item com o identificador do cliente correspondente.")
            appendLine()
            planilha.itens.forEach { item ->
                appendLine("## ${item.itemId}")
                appendLine("- Pergunta: ${item.perguntaGerente}")
                appendLine("- Fala: \"${item.falaAnonimizada}\"")
                appendLine("- palpite: ${item.palpiteClienteId}")
                appendLine()
            }
        }

    /** Lê palpites preenchidos de uma planilha JSON ou Markdown. */
    fun lerPalpites(arquivoPlanilha: File): Map<String, String> {
        val conteudo = arquivoPlanilha.readText(Charsets.UTF_8)
        return if (arquivoPlanilha.extension.equals("json", ignoreCase = true)) {
            val planilha = JSON.decodeFromString<PlanilhaAtribuicaoCega>(conteudo)
            planilha.itens.associate { it.itemId to it.palpiteClienteId.trim() }
        } else {
            val mapa = linkedMapOf<String, String>()
            var itemAtual: String? = null
            conteudo.lines().forEach { linha ->
                val l = linha.trim()
                val atual = itemAtual
                if (l.startsWith("## ")) {
                    itemAtual = l.removePrefix("## ").trim()
                } else if (l.startsWith("- palpite:") && atual != null) {
                    mapa[atual] = l.removePrefix("- palpite:").trim()
                }
            }
            mapa
        }
    }

    fun lerGabarito(arquivoGabarito: File): GabaritoSelado = JSON.decodeFromString<GabaritoSelado>(arquivoGabarito.readText(Charsets.UTF_8))

    /** Pontua os palpites preenchidos contra o gabarito selado e monta a matriz de confusão por cliente. */
    fun pontuar(
        palpites: Map<String, String>,
        gabarito: GabaritoSelado,
        limiarCp28: Int = LIMIAR_CP28,
    ): ResultadoAtribuicaoCega {
        val seloEsperado = calcularSelo(gabarito.versao, gabarito.gabarito)
        require(gabarito.seloSha256 == seloEsperado) {
            "Gabarito selado inválido: selo SHA-256 não confere."
        }
        val detalhes =
            gabarito.gabarito.entries.sortedBy { it.key }.map { (itemId, esperado) ->
                val palpite = palpites[itemId]?.trim().orEmpty()
                ResultadoItemCego(
                    itemId = itemId,
                    esperadoClienteId = esperado,
                    palpiteClienteId = palpite,
                    acertou = palpite == esperado,
                )
            }
        val acertos = detalhes.count { it.acertou }
        val matriz = linkedMapOf<String, MutableMap<String, Int>>()
        detalhes.forEach { d ->
            val linha = matriz.getOrPut(d.esperadoClienteId) { linkedMapOf() }
            val chavePalpite = d.palpiteClienteId.ifBlank { "(em_branco)" }
            linha[chavePalpite] = (linha[chavePalpite] ?: 0) + 1
        }
        return ResultadoAtribuicaoCega(
            acertos = acertos,
            total = detalhes.size,
            limiarCp28 = limiarCp28,
            aprovadoCp28 = acertos >= limiarCp28,
            matrizConfusao = matriz.mapValues { (_, v) -> v.toMap() },
            detalhes = detalhes,
        )
    }

    /** Formata o resultado da atribuição cega com score e matriz de confusão por cliente. */
    fun formatarRelatorioPontuacao(resultado: ResultadoAtribuicaoCega): String =
        buildString {
            appendLine("=== RESULTADO DA ATRIBUIÇÃO CEGA (CP28) ===")
            appendLine("Pontuação: ${resultado.acertos}/${resultado.total} (limiar CP28: ${resultado.limiarCp28}/${resultado.total})")
            appendLine("Veredito CP28: ${if (resultado.aprovadoCp28) "APROVADO" else "REPROVADO"}")
            appendLine()
            appendLine("Matriz de confusão (esperado -> palpites):")
            resultado.matrizConfusao.entries.sortedBy { it.key }.forEach { (esperado, palpites) ->
                val resumo = palpites.entries.sortedBy { it.key }.joinToString(", ") { "${it.key}=${it.value}" }
                appendLine("- $esperado: $resumo")
            }
        }

    internal fun anonimizarTexto(
        texto: String,
        termosSensiveis: List<String>,
    ): String {
        var resultado = texto
        termosSensiveis
            .sortedByDescending { it.length }
            .forEach { termo ->
                val regex = montarRegexSemAcento(termo)
                resultado = regex.replace(resultado, REDACAO)
            }
        return resultado
    }

    private fun coletarTermosSensiveis(elenco: List<ClienteElenco>): List<String> {
        val termos = linkedSetOf<String>()
        elenco.forEach { cliente ->
            termos += cliente.id
            termos += cliente.empresa
            termos += cliente.persona.nome
            extrairTokensSignificativos(cliente.persona.nome).forEach { termos += it }
            extrairTokensSignificativos(cliente.empresa).forEach { termos += it }
            cliente.persona.pessoasEmVolta.forEach { pessoa ->
                val primeiroTrecho = pessoa.substringBefore(",").substringBefore("(").trim()
                if (primeiroTrecho.length >= 3) {
                    termos += primeiroTrecho
                    extrairTokensSignificativos(primeiroTrecho).forEach { termos += it }
                }
            }
        }
        return termos.filter { it.isNotBlank() }.toList()
    }

    private fun extrairTokensSignificativos(frase: String): List<String> =
        frase
            .split(Regex("[^\\p{L}\\p{N}_]+"))
            .map { it.trim() }
            .filter { token ->
                val norm = normalizarSemAcentos(token)
                norm.length >= 3 && norm !in STOPWORDS
            }

    private fun montarRegexSemAcento(termo: String): Regex {
        val padrao =
            buildString {
                append("(?i)\\b")
                normalizarSemAcentos(termo).forEach { ch ->
                    when (ch) {
                        'a' -> append("[aáàâãä]")
                        'e' -> append("[eéèêë]")
                        'i' -> append("[iíìîï]")
                        'o' -> append("[oóòôõö]")
                        'u' -> append("[uúùûü]")
                        'c' -> append("[cç]")
                        else -> append(Regex.escape(ch.toString()))
                    }
                }
                append("\\b")
            }
        return Regex(padrao)
    }

    private fun calcularSelo(
        versao: String,
        gabarito: Map<String, String>,
    ): String {
        val partes =
            buildList {
                add(versao)
                gabarito.entries.sortedBy { it.key }.forEach { (k, v) ->
                    add(k)
                    add(v)
                }
            }
        return impressaoDe(*partes.toTypedArray())
    }
}

data class ArquivosPacoteCego(
    val planilhaMarkdown: File,
    val planilhaJson: File,
    val gabaritoSelado: File,
)
