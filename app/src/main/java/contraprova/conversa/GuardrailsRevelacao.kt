package contraprova.conversa

import contraprova.caso.FatoOculto
import contraprova.normalizarAlfanumerico
import contraprova.normalizarSemAcentos
import kotlin.math.abs
import kotlin.math.roundToLong

/**
 * Stopwords em português e termos financeiros genéricos excluídos da detecção de sobreposição
 * para evitar falsos positivos entre `FiltroDossieCliente`, `GeradorPersonaIa` e `ClienteVirtualIa`.
 */
internal val STOPWORDS_VAZAMENTO: Set<String> =
    setOf(
        // Stopwords originais de FiltroDossieCliente
        "sobre",
        "entre",
        "muito",
        "pouco",
        "empresa",
        "cliente",
        "banco",
        "valor",
        "valores",
        "quanto",
        "passado",
        "atual",
        "meses",
        "reais",
        "dados",
        "numero",
        "numeros",
        "exato",
        "exatos",
        "exata",
        "exatas",
        // Stopwords comuns em português (>= 5 letras)
        "ainda",
        "porque",
        "quando",
        "agora",
        "antes",
        "depois",
        "sempre",
        "nunca",
        "todos",
        "todas",
        "outro",
        "outra",
        "outros",
        "outras",
        "mesmo",
        "mesma",
        "maior",
        "menor",
        "melhor",
        "fazer",
        "ficar",
        "estar",
        "poder",
        "querer",
        "precisa",
        "precisar",
        "tenho",
        "temos",
        "tinha",
        "estao",
        "estava",
        "foram",
        "seria",
        "nesse",
        "nessa",
        "desse",
        "dessa",
        "neste",
        "nesta",
        "pelos",
        "pelas",
        "tambem",
        "entao",
        "assim",
        "quais",
        "aquele",
        "aquela",
        "voces",
        "gente",
        "nosso",
        "nossa",
        "nossos",
        "nossas",
        "deles",
        "delas",
        "algum",
        "alguma",
        "alguns",
        "algumas",
        "nenhum",
        "nenhuma",
        "cerca",
        "quase",
        "parte",
        "forma",
        "ponto",
        "pontos",
        "coisa",
        "coisas",
        "ultimo",
        "ultima",
        "ultimos",
        "ultimas",
        "proximo",
        "proxima",
        "proximos",
        "proximas",
        "apenas",
        "somente",
        "durante",
        "atraves",
        "contra",
        "desde",
        "sendo",
        "tendo",
        "falar",
        "contar",
        "saber",
        "entender",
        "explicar",
        "perguntar",
        // Termos financeiros e comerciais genéricos
        "clientes",
        "bancos",
        "credito",
        "caixa",
        "prazo",
        "prazos",
        "conta",
        "contas",
        "taxas",
        "juros",
        "dinheiro",
        "operacao",
        "negocio",
        "negocios",
        "financeiro",
        "financeira",
        "financeiros",
        "financeiras",
        "pagamento",
        "pagamentos",
        "parcela",
        "parcelas",
        "limite",
        "proposta",
        "contrato",
        "contratos",
        "venda",
        "vendas",
        "custo",
        "custos",
        "risco",
        "riscos",
        "socio",
        "socios",
        "gerente",
        "atendimento",
        "situacao",
        "momento",
        "tempo",
        "receita",
        "faturamento",
        "capital",
        "garantia",
        "garantias",
        "divida",
        "dividas",
        "saldo",
    )

private val STOPWORDS_TOPICO_PERGUNTA: Set<String> =
    setOf(
        "como",
        "qual",
        "quais",
        "quanto",
        "quantos",
        "quantas",
        "quando",
        "onde",
        "quem",
        "para",
        "pela",
        "pelo",
        "pelas",
        "pelos",
        "sobre",
        "entre",
        "mais",
        "menos",
        "muito",
        "pouco",
        "tudo",
        "nada",
        "algo",
        "algum",
        "alguma",
        "alguns",
        "algumas",
        "esta",
        "estao",
        "estava",
        "este",
        "esse",
        "essa",
        "isso",
        "isto",
        "aqui",
        "hoje",
        "agora",
        "ainda",
        "voce",
        "voces",
        "gente",
        "nosso",
        "nossa",
        "empresa",
        "negocio",
        "negocios",
        "operacao",
        "risco",
        "riscos",
        "geral",
        "normal",
        "coisa",
        "coisas",
        "falar",
        "contar",
        "saber",
        "perguntar",
        "queria",
        "gostaria",
        "pode",
        "poderia",
        "consegue",
        "tenho",
        "temos",
        "tinha",
        "fazer",
        "ficar",
        "estar",
        "poder",
        "querer",
        "problema",
        "problemas",
        "desafio",
        "desafios",
        "existe",
        "existem",
        "alguma",
        "outro",
        "outra",
        "outros",
        "outras",
        "mesmo",
        "mesma",
        "porque",
        "porem",
        "entao",
        "assim",
        "antes",
        "depois",
        "sempre",
        "nunca",
        "apenas",
        "somente",
        "sobre",
        "senhor",
        "senhora",
    )

private val PALAVRAS_SAUDACAO_SOCIAL: Set<String> =
    setOf(
        "oi",
        "ola",
        "bom",
        "boa",
        "dia",
        "tarde",
        "noite",
        "tudo",
        "bem",
        "certo",
        "joia",
        "beleza",
        "obrigado",
        "obrigada",
        "valeu",
        "entendi",
        "perfeito",
        "combinado",
        "ok",
        "prazer",
        "senhor",
        "senhora",
        "sr",
        "sra",
        "dona",
        "seu",
        "como",
        "vai",
        "esta",
        "voce",
        "por",
        "ai",
        "aqui",
        "hoje",
        "claro",
        "sim",
        "nao",
        "otimo",
        "otima",
        "legal",
        "show",
        "tranquilo",
        "desculpa",
        "licenca",
        "com",
        "em",
        "falar",
        "e",
        "a",
        "o",
        "de",
        "do",
        "da",
        "que",
        "foi",
    )

private val TERMOS_EMPRESA_OU_OPERACAO: Set<String> =
    setOf(
        "empresa",
        "negocio",
        "negocios",
        "operacao",
        "movimento",
        "loja",
        "fabrica",
        "clinica",
        "oficina",
        "restaurante",
        "padaria",
        "pousada",
        "distribuidora",
        "caixa",
        "credito",
        "financeiro",
        "financeira",
        "faturamento",
        "receita",
        "lucro",
        "vendas",
        "clientes",
        "fornecedores",
        "divida",
        "dividas",
        "garantia",
        "garantias",
        "prazo",
        "prazos",
        "taxa",
        "taxas",
        "juros",
        "parcela",
        "parcelas",
        "estoque",
        "risco",
        "riscos",
        "coisas",
        "pedido",
        "proposta",
        "contrato",
        "contratos",
        "banco",
        "conta",
        "limite",
        "imovel",
        "galpao",
        "frota",
        "socio",
        "socios",
        "contador",
        "atraso",
        "recebimento",
        "pagamento",
    )

private val PALAVRAS_INTERROGATIVAS: Set<String> =
    setOf(
        "como",
        "qual",
        "quais",
        "quanto",
        "quantos",
        "quantas",
        "quando",
        "onde",
        "quem",
        "porque",
        "tem",
        "ha",
        "existe",
        "existem",
        "poderia",
        "pode",
        "consegue",
        "conta",
        "conte",
        "fala",
        "fale",
        "explica",
        "explique",
        "diga",
        "gostaria",
    )

private val TERMOS_TECNICOS_PERGUNTA: Set<String> =
    setOf(
        "ebitda",
        "margem",
        "fluxo",
        "liquidez",
        "pmr",
        "pmp",
        "pme",
        "cet",
        "spread",
        "garantia",
        "garantias",
        "alienacao",
        "hipoteca",
        "matricula",
        "laudo",
        "balanco",
        "dre",
        "patrimonio",
        "endividamento",
        "alavancagem",
        "capital",
        "giro",
        "recebivel",
        "recebiveis",
        "recebimento",
        "recebimentos",
        "duplicata",
        "duplicatas",
        "factoring",
        "inadimplencia",
        "atraso",
        "atrasos",
        "sazonalidade",
        "concentracao",
        "reajuste",
        "clausula",
        "clausulas",
        "carencia",
        "amortizacao",
        "parcela",
        "parcelas",
        "juros",
        "custo",
        "custos",
        "desconto",
        "estoque",
        "faturamento",
        "receita",
        "lucro",
        "dividendos",
        "caixa",
        "prazo",
        "prazos",
        "vencimento",
        "vencimentos",
        "renovacao",
        "imovel",
        "avaliacao",
        "procuracao",
        "sucessao",
        "sucessor",
        "licenca",
        "contrato",
        "contratos",
        "fornecedor",
        "fornecedores",
        "folha",
        "cheque",
        "especial",
        "tarifa",
        "tarifas",
        "antecipacao",
        "adiantamento",
        "adiantamentos",
        "dolar",
        "importacao",
        "frota",
        "locacao",
        "aluguel",
    )

private val TERMOS_IMPACTO_PERGUNTA: Set<String> =
    setOf(
        "impacto",
        "impacta",
        "impactam",
        "impactou",
        "efeito",
        "efeitos",
        "afeta",
        "afetam",
        "afetou",
        "compromete",
        "comprometem",
        "comprometeu",
        "pesa",
        "pesam",
        "pesou",
        "pressiona",
        "pressionam",
        "pressionou",
        "reduz",
        "reduzem",
        "reduziu",
        "aumenta",
        "aumentam",
        "aumentou",
        "prejudica",
        "prejudicam",
        "custa",
        "custam",
        "custou",
        "gerou",
        "gera",
        "geram",
        "tirou",
        "tira",
        "tiram",
        "tirar",
        "falta",
        "faltou",
        "sobra",
        "sobrou",
        "causa",
        "causou",
        "consequencia",
        "consequencias",
        "capacidade",
        "viabilidade",
        "sustentavel",
        "resultado",
        "resultados",
        "liquidez",
        "perda",
        "perdas",
        "prejuizo",
        "risco",
        "riscos",
        "cobertura",
        "folga",
        "aperto",
        "aperta",
        "descasamento",
        "dependencia",
        "vulnerabilidade",
        "sustentar",
        "pagar",
        "pagamento",
        "fluxo",
        "giro",
        "margem",
    )

private val REGEX_NUMERO_DISTINTIVO =
    Regex(
        "(?<![a-z0-9])(\\d{1,3}(?:\\.\\d{3})+(?:,\\d+)?|\\d+(?:[.,]\\d+)?)(?:\\s*(%|por\\s*cento|porcento|milh(?:ao|oes)|mil)(?![a-z]))?",
    )

private val REGEX_MILHAR_PONTUADO = Regex("^\\d{1,3}(?:\\.\\d{3})+(?:,\\d+)?$")

/**
 * Extrai tokens significativos normalizados (>= 5 caracteres, não numéricos e fora de [STOPWORDS_VAZAMENTO]).
 * Compartilhado entre `FiltroDossieCliente`, `GeradorPersonaIa` e `ClienteVirtualIa`.
 */
internal fun tokensSignificativos(texto: String): Set<String> =
    normalizarAlfanumerico(texto)
        .split(' ')
        .filter { it.length >= 5 && !it.all(Char::isDigit) && it !in STOPWORDS_VAZAMENTO }
        .toSet()

/**
 * Extrai números e percentuais distintivos em forma canônica:
 * - percentuais (`6%`, `9,5%`, `6 por cento`) -> `"6%"`, `"9.5%"`
 * - valores com escala (`180 mil`, `R$ 180.000,00`, `1,5 milhão`) -> `"180000"`, `"1500000"`
 * - decimais (`0,3`, `1,65`) -> `"0.3"`, `"1.65"`
 * - inteiros >= 10 (`14`, `45`, `60`, `90`, `180`) -> `"14"`, `"180"`
 * Inteiros isolados de um dígito (`0..9`) sem `%`, decimal ou escala são ignorados para evitar falsos positivos.
 */
internal fun extrairNumerosDistintivos(texto: String): Set<String> {
    val semAcentos = normalizarSemAcentos(texto)
    val resultado = linkedSetOf<String>()
    REGEX_NUMERO_DISTINTIVO.findAll(semAcentos).forEach { match ->
        val bruto = match.groupValues[1]
        val sufixo = match.groupValues[2].trim()
        val valorNumerico = parseNumeroCanonico(bruto) ?: return@forEach
        when {
            sufixo == "%" || sufixo.startsWith("por") -> {
                resultado += "${formatarNumeroCanonico(valorNumerico)}%"
            }

            sufixo == "mil" -> {
                val escalado = valorNumerico * 1_000.0
                if (escalado >= 10.0) resultado += formatarNumeroCanonico(escalado)
            }

            sufixo.startsWith("milh") -> {
                val escalado = valorNumerico * 1_000_000.0
                if (escalado >= 10.0) resultado += formatarNumeroCanonico(escalado)
            }

            else -> {
                val ehDecimal = abs(valorNumerico - valorNumerico.roundToLong().toDouble()) > 1e-6
                if (ehDecimal || valorNumerico >= 10.0) {
                    resultado += formatarNumeroCanonico(valorNumerico)
                }
            }
        }
    }
    return resultado
}

private fun parseNumeroCanonico(bruto: String): Double? {
    val padronizado =
        if (REGEX_MILHAR_PONTUADO.matches(bruto)) {
            bruto.replace(".", "").replace(",", ".")
        } else {
            bruto.replace(",", ".")
        }
    return padronizado.toDoubleOrNull()
}

private fun formatarNumeroCanonico(valor: Double): String {
    val arredondado = valor.roundToLong()
    return if (abs(valor - arredondado.toDouble()) < 1e-6) {
        arredondado.toString()
    } else {
        valor.toBigDecimal().stripTrailingZeros().toPlainString()
    }
}

/**
 * Extrai números e tokens já presentes no contexto visível (dossiê ou encontro)
 * para não gerar falsos positivos quando a resposta cita dados públicos.
 */
internal fun extrairPermitidosDeContexto(vararg textos: String): Pair<Set<String>, Set<String>> {
    val numeros = linkedSetOf<String>()
    val tokens = linkedSetOf<String>()
    textos.forEach { bloco ->
        if (bloco.isNotBlank()) {
            numeros += extrairNumerosDistintivos(bloco)
            tokens += tokensSignificativos(bloco)
        }
    }
    return numeros to tokens
}

/**
 * Verifica se [texto] vaza [fato] por substring literal, sobreposição de tokens significativos
 * ou número/percentual distintivo não presente em [numerosPermitidos].
 */
internal fun textoVazaFatoOculto(
    texto: String,
    fato: FatoOculto,
    numerosPermitidos: Set<String> = emptySet(),
    tokensPermitidos: Set<String> = emptySet(),
): Boolean {
    val textoNorm = normalizarAlfanumerico(texto)
    if (textoNorm.isBlank()) return false

    val descNorm = normalizarAlfanumerico(fato.descricao)
    if (descNorm.length >= 12 && descNorm in textoNorm) {
        return true
    }

    val tokensTexto = tokensSignificativos(texto)
    val tokensFato = tokensSignificativos(fato.descricao)
    val comuns = tokensTexto.intersect(tokensFato)
    if (comuns.size >= 2 && comuns.any { it !in tokensPermitidos }) {
        return true
    }

    val numerosFato = extrairNumerosDistintivos(fato.descricao) - numerosPermitidos
    if (numerosFato.isNotEmpty()) {
        val numerosTexto = extrairNumerosDistintivos(texto)
        if (numerosFato.intersect(numerosTexto).isNotEmpty()) {
            return true
        }
    }

    return false
}

/** Retorna todos os fatos ocultos não ignorados que vazam em [texto]. */
internal fun fatosVazadosNoTexto(
    texto: String,
    fatosOcultos: List<FatoOculto>,
    ignorarIds: Set<String> = emptySet(),
    numerosPermitidos: Set<String> = emptySet(),
    tokensPermitidos: Set<String> = emptySet(),
): List<FatoOculto> {
    if (fatosOcultos.isEmpty() || texto.isBlank()) return emptyList()
    return fatosOcultos.filter { fato ->
        fato.id !in ignorarIds &&
            textoVazaFatoOculto(
                texto = texto,
                fato = fato,
                numerosPermitidos = numerosPermitidos,
                tokensPermitidos = tokensPermitidos,
            )
    }
}

/**
 * Classificador local determinístico que calcula o teto máximo permitido de [TipoPergunta]
 * a partir da fala atual do gerente, do histórico da conversa e dos gatilhos dos fatos não revelados.
 */
internal fun classificarTetoLocalPergunta(
    textoGerente: String,
    historico: List<Mensagem>,
    fatosNaoRevelados: List<FatoOculto>,
): TipoPergunta {
    val normalizado = normalizarAlfanumerico(textoGerente)
    val palavras = normalizado.split(' ').filter(String::isNotBlank)
    if (palavras.isEmpty()) return TipoPergunta.NENHUMA

    // Cumprimentos, confirmações e conversa social sem assunto da empresa ficam em NENHUMA.
    if (palavras.all { it in PALAVRAS_SAUDACAO_SOCIAL }) {
        return TipoPergunta.NENHUMA
    }

    val tokensPergunta = extrairTokensTopico(normalizado)
    val tokensFatos =
        fatosNaoRevelados
            .flatMap { fato -> extrairTokensTopico(normalizarAlfanumerico("${fato.gatilho} ${fato.descricao}")) }
            .toSet()

    val direcionadaAoTema =
        fatosNaoRevelados.isNotEmpty() &&
            temSobreposicaoTopico(tokensPergunta, tokensFatos)

    val mencionaEmpresaOuOperacao = palavras.any { it in TERMOS_EMPRESA_OU_OPERACAO }
    val temInterrogacao = '?' in textoGerente || palavras.any { it in PALAVRAS_INTERROGATIVAS }

    if (!direcionadaAoTema) {
        return if (mencionaEmpresaOuOperacao && temInterrogacao) {
            TipoPergunta.ABERTA
        } else if (mencionaEmpresaOuOperacao && palavras.size >= 4) {
            TipoPergunta.ABERTA
        } else {
            TipoPergunta.NENHUMA
        }
    }

    val temTermoTecnico = palavras.any { it in TERMOS_TECNICOS_PERGUNTA }
    val temTermoImpacto = palavras.any { it in TERMOS_IMPACTO_PERGUNTA }
    if (temTermoTecnico && temTermoImpacto) {
        return TipoPergunta.TECNICA_COM_IMPACTO
    }

    val falasCliente = historico.filter { it.autor == Autor.CLIENTE }
    val usaFalaAnteriorDoCliente =
        falasCliente.any { msg ->
            val tokensCliente = extrairTokensTopico(normalizarAlfanumerico(msg.texto))
            temSobreposicaoTopico(tokensPergunta, tokensCliente)
        }
    if (usaFalaAnteriorDoCliente) {
        return TipoPergunta.INVESTIGATIVA
    }

    return TipoPergunta.DIRECIONADA
}

private fun extrairTokensTopico(textoNormalizado: String): Set<String> =
    textoNormalizado
        .split(' ')
        .filter { it.length >= 4 && !it.all(Char::isDigit) && it !in STOPWORDS_TOPICO_PERGUNTA }
        .toSet()

private fun temSobreposicaoTopico(
    tokensA: Set<String>,
    tokensB: Set<String>,
): Boolean {
    if (tokensA.isEmpty() || tokensB.isEmpty()) return false
    if (tokensA.any { it in tokensB }) return true
    val radicaisA = tokensA.filter { it.length >= 5 }.map { it.take(5) }.toSet()
    val radicaisB = tokensB.filter { it.length >= 5 }.map { it.take(5) }.toSet()
    return radicaisA.any { it in radicaisB }
}
