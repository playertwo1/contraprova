package contraprova

import java.text.Normalizer

private val REGEX_MARCAS_DIACRITICAS = Regex("\\p{M}+")
internal val REGEX_ESPACOS = Regex("\\s+")
internal val REGEX_NAO_ALFANUMERICO_ASCII = Regex("[^a-z0-9]+")
internal val REGEX_NAO_LETRA_DIGITO = Regex("[^\\p{L}\\p{Nd}\\s]")

/** Decompõe em NFD, remove marcas diacríticas e converte para minúsculas. */
internal fun normalizarSemAcentos(texto: String): String =
    Normalizer
        .normalize(texto, Normalizer.Form.NFD)
        .replace(REGEX_MARCAS_DIACRITICAS, "")
        .lowercase()

/** Remove acentos, converte para minúsculas, troca caracteres não alfanuméricos ASCII por espaço e faz trim. */
internal fun normalizarAlfanumerico(texto: String): String =
    normalizarSemAcentos(texto)
        .replace(REGEX_NAO_ALFANUMERICO_ASCII, " ")
        .trim()

/** Remove acentos, converte para minúsculas, colapsa espaços preservando pontuação e faz trim. */
internal fun normalizarEspacos(texto: String): String =
    normalizarSemAcentos(texto)
        .replace(REGEX_ESPACOS, " ")
        .trim()
