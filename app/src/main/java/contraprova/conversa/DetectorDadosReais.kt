package contraprova.conversa

import contraprova.normalizarEspacos
import contraprova.normalizarSemAcentos

/** Categorias de dados pessoais ou bancários reais bloqueados antes do envio e na validação da IA. */
enum class CategoriaDadoReal(
    val rotulo: String,
) {
    CPF("CPF"),
    CNPJ("CNPJ"),
    CONTA_BANCARIA("agência ou conta bancária"),
    CHAVE_PIX("chave Pix (e-mail, telefone ou chave aleatória)"),
    BANCO_REAL("nome de banco real"),
}

/** Aviso exibido acima do compositor quando a fala do gerente contém dados reais bloqueados. */
data class AvisoDadosReais(
    val categorias: List<CategoriaDadoReal>,
    val mensagem: String,
)

/** Monta a mensagem clara para o gerente substituir os dados reais detectados por dados fictícios. */
fun criarAvisoDadosReais(categorias: List<CategoriaDadoReal>): AvisoDadosReais {
    val unicas = categorias.distinct()
    val lista = formatarListaCategorias(unicas)
    val mensagem =
        "Envio bloqueado: detectamos $lista. Use apenas dados e bancos fictícios antes de enviar."
    return AvisoDadosReais(categorias = unicas, mensagem = mensagem)
}

/**
 * Detector local e determinístico (100% offline) de identificadores bancários e pessoais reais brasileiros:
 * CPF, CNPJ, agência/conta bancária, chaves Pix (e-mail, telefone, chave aleatória) e nomes de bancos reais.
 *
 * Mantém allowlist explícita de todos os bancos fictícios definidos em [ELENCO_CLIENTES] e evita falsos
 * positivos em valores de empréstimo, prazos em dias/meses e taxas de juros.
 */
fun detectarDadosBancariosReais(texto: String): List<CategoriaDadoReal> {
    if (texto.isBlank()) return emptyList()
    val normalizado = normalizarSemAcentos(texto)
    val compactado = normalizarEspacos(texto)
    val encontradas = linkedSetOf<CategoriaDadoReal>()

    // 1. CPF (formatado, rotulado ou 11 dígitos isolados que não sejam celular brasileiro inválido como CPF)
    val temCpfFormatado = REGEX_CPF_FORMATADO.containsMatchIn(normalizado)
    val temCpfRotulado = REGEX_CPF_ROTULADO.containsMatchIn(normalizado)
    var temCpfNaoFormatado = false
    var temCelularNaoFormatado = false
    for (match in REGEX_ONZE_DIGITOS.findAll(normalizado)) {
        if (precedidoPorMoeda(normalizado, match.range.first)) continue
        val digitos = match.value
        if (ehCpfValidoMod11(digitos)) {
            temCpfNaoFormatado = true
        } else if (ehCelularBrasileiro(digitos)) {
            temCelularNaoFormatado = true
        } else {
            temCpfNaoFormatado = true
        }
    }
    if (temCpfFormatado || temCpfRotulado || temCpfNaoFormatado) {
        encontradas += CategoriaDadoReal.CPF
    }

    // 2. CNPJ (formatado ou 14 dígitos isolados)
    val temCnpjFormatado = REGEX_CNPJ_FORMATADO.containsMatchIn(normalizado)
    val temCnpjNaoFormatado =
        REGEX_QUATORZE_DIGITOS.findAll(normalizado).any { match ->
            !precedidoPorMoeda(normalizado, match.range.first)
        }
    if (temCnpjFormatado || temCnpjNaoFormatado) {
        encontradas += CategoriaDadoReal.CNPJ
    }

    // 3. Agência e conta bancária
    if (REGEX_AGENCIA.containsMatchIn(normalizado) || REGEX_CONTA.containsMatchIn(normalizado)) {
        encontradas += CategoriaDadoReal.CONTA_BANCARIA
    }

    // 4. Chaves Pix: e-mail, telefone ou chave aleatória (UUID)
    if (temCelularNaoFormatado ||
        REGEX_EMAIL.containsMatchIn(normalizado) ||
        REGEX_TELEFONE_FORMATADO.containsMatchIn(normalizado) ||
        REGEX_TELEFONE_ROTULADO.containsMatchIn(normalizado) ||
        REGEX_PIX_UUID.containsMatchIn(normalizado)
    ) {
        encontradas += CategoriaDadoReal.CHAVE_PIX
    }

    // 5. Nomes de bancos reais brasileiros (respeitando allowlist dos bancos fictícios do elenco)
    val semFicticios = mascararBancosFicticios(compactado)
    if (REGEX_BANCOS_REAIS_DIRETOS.containsMatchIn(semFicticios) ||
        REGEX_BANCOS_REAIS_CONTEXTUAIS.containsMatchIn(semFicticios)
    ) {
        encontradas += CategoriaDadoReal.BANCO_REAL
    }

    return encontradas.toList()
}

private fun formatarListaCategorias(categorias: List<CategoriaDadoReal>): String {
    val rotulos = categorias.map(CategoriaDadoReal::rotulo)
    return when (rotulos.size) {
        0 -> "dados reais"
        1 -> rotulos.single()
        2 -> "${rotulos[0]} e ${rotulos[1]}"
        else -> "${rotulos.dropLast(1).joinToString(", ")} e ${rotulos.last()}"
    }
}

private fun mascararBancosFicticios(textoCompactado: String): String {
    var resultado = textoCompactado
    for (banco in BANCOS_FICTICIOS_ALLOWLIST) {
        if (banco in resultado) {
            resultado = resultado.replace(banco, " ")
        }
    }
    return resultado
}

private fun precedidoPorMoeda(
    texto: String,
    inicio: Int,
): Boolean {
    val prefixo = texto.substring((inicio - 8).coerceAtLeast(0), inicio)
    return REGEX_PREFIXO_MOEDA.containsMatchIn(prefixo)
}

private fun ehCelularBrasileiro(digitos: String): Boolean {
    if (digitos.length != 11) return false
    val ddd = digitos.substring(0, 2)
    return ddd in DDDS_BRASIL && digitos[2] == '9'
}

private fun ehCpfValidoMod11(digitos: String): Boolean {
    if (digitos.length != 11 || digitos.all { it == digitos[0] }) return false
    val nums = digitos.map { it - '0' }
    val soma1 = (0 until 9).sumOf { nums[it] * (10 - it) }
    val dv1 = ((soma1 * 10) % 11).let { if (it == 10) 0 else it }
    if (dv1 != nums[9]) return false
    val soma2 = (0 until 10).sumOf { nums[it] * (11 - it) }
    val dv2 = ((soma2 * 10) % 11).let { if (it == 10) 0 else it }
    return dv2 == nums[10]
}

private val BANCOS_FICTICIOS_ALLOWLIST: List<String> =
    ELENCO_CLIENTES
        .map { normalizarEspacos(it.bancoAtual) }
        .filter(String::isNotEmpty)
        .distinct()
        .sortedByDescending(String::length)

private val DDDS_BRASIL: Set<String> =
    setOf(
        "11",
        "12",
        "13",
        "14",
        "15",
        "16",
        "17",
        "18",
        "19",
        "21",
        "22",
        "24",
        "27",
        "28",
        "31",
        "32",
        "33",
        "34",
        "35",
        "37",
        "38",
        "41",
        "42",
        "43",
        "44",
        "45",
        "46",
        "47",
        "48",
        "49",
        "51",
        "53",
        "54",
        "55",
        "61",
        "62",
        "63",
        "64",
        "65",
        "66",
        "67",
        "68",
        "69",
        "71",
        "73",
        "74",
        "75",
        "77",
        "79",
        "81",
        "82",
        "83",
        "84",
        "85",
        "86",
        "87",
        "88",
        "89",
        "91",
        "92",
        "93",
        "94",
        "95",
        "96",
        "97",
        "98",
        "99",
    )

private val REGEX_PREFIXO_MOEDA = Regex("""(?:r\$|reais?)\s*$""")
private val REGEX_CPF_FORMATADO = Regex("""(?<!\d)\d{3}\.\d{3}\.\d{3}-\d{2}(?!\d)""")
private val REGEX_CPF_ROTULADO = Regex("""\bcpf\b\s*[:#-]?\s*\d{11}(?!\d)""")
private val REGEX_ONZE_DIGITOS = Regex("""(?<!\d)\d{11}(?!\d)""")
private val REGEX_CNPJ_FORMATADO = Regex("""(?<!\d)\d{2}\.\d{3}\.\d{3}/\d{4}-\d{2}(?!\d)""")
private val REGEX_QUATORZE_DIGITOS = Regex("""(?<!\d)\d{14}(?!\d)""")

private val REGEX_AGENCIA =
    Regex("""\b(?:agencia|ag\.?)\s*(?:n[º°o]?\.?\s*)?[:#-]?\s*\d{3,5}(?:-[\dx])?(?!\d)""")
private val REGEX_CONTA =
    Regex("""\b(?:conta(?:\s+(?:corrente|poupanca|bancaria|pj))?|c/c|cc|cta\.?)\s*(?:n[º°o]?\.?\s*)?[:#-]?\s*\d{4,12}(?:-[\dx])?(?!\d)""")

private val REGEX_EMAIL = Regex("""\b[a-z0-9._%+-]+@[a-z0-9.-]+\.[a-z]{2,}\b""")
private val REGEX_TELEFONE_FORMATADO =
    Regex("""(?:\+?55\s*)?(?:\(\d{2}\)\s*|(?<!\d)(?:1[1-9]|2[12478]|3[1-578]|4[1-9]|5[1345]|6[1-9]|7[134579]|8[1-9]|9[1-9])\s+)9?\d{4}-\d{4}(?!\d)""")
private val REGEX_TELEFONE_ROTULADO =
    Regex("""\b(?:telefone|celular|whatsapp|whats|fone|pix)\b\s*[:#-]?\s*(?:\+?55\s*)?\(?\d{2}\)?\s*9?\d{4}[-\s]?\d{4}(?!\d)""")
private val REGEX_PIX_UUID =
    Regex("""\b[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}\b""")

private val REGEX_BANCOS_REAIS_DIRETOS =
    Regex(
        """\b(?:""" +
            listOf(
                "itau unibanco",
                "itau",
                "unibanco",
                "bradesco",
                "santander",
                "banco do brasil",
                "caixa economica federal",
                "caixa economica",
                "banco caixa",
                "conta na caixa",
                "agencia da caixa",
                "nubank",
                "nu pagamentos",
                "btg pactual",
                "btg",
                "sicredi",
                "sicoob",
                "banrisul",
                "pagbank",
                "pagseguro",
                "mercado pago",
                "picpay",
                "citibank",
                "hsbc",
                "daycoval",
                "agibank",
                "sofisa",
                "banestes",
                "unicred",
                "cresol",
                "c6 bank",
                "banco c6",
                "banco inter",
                "banco safra",
                "banco original",
                "banco pan",
                "banco bv",
                "banco votorantim",
                "banco xp",
                "xp investimentos",
                "banco do nordeste",
                "banco da amazonia",
                "banco de brasilia",
                "banco brb",
                "banco bmg",
                "banco neon",
                "banco next",
                "banco stone",
            ).joinToString("|") +
            """)\b""",
    )

private val REGEX_BANCOS_REAIS_CONTEXTUAIS =
    Regex(
        """\b(?:no|do|pelo|na|da|pela|banco)\s+(?:inter|c6|bb|xp|cef|brb|bmg|stone|neon)\b""" +
            """|\b(?:no|do|pelo|banco)\s+safra\b""",
    )
