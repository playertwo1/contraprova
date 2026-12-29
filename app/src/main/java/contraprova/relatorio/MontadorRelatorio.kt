package contraprova.relatorio

import java.text.Normalizer
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

private val PT_BR: Locale = Locale.forLanguageTag("pt-BR")

private val FORMATO_DATA_BR: DateTimeFormatter = DateTimeFormatter.ofPattern("dd/MM/yyyy", PT_BR)

private val FORMATO_DATA_ARQUIVO: DateTimeFormatter = DateTimeFormatter.ofPattern("yyyy-MM-dd", Locale.US)

internal fun formatarDataRelatorio(
    ms: Long,
    zona: ZoneId,
): String = FORMATO_DATA_BR.format(Instant.ofEpochMilli(ms).atZone(zona).toLocalDate())

/** Gera nome de arquivo seguro em ASCII minúsculo terminado em `.pdf`. */
fun sanitizarNomeArquivo(
    prefixo: String,
    referencia: String,
    dataMs: Long,
    zona: ZoneId = ZoneId.systemDefault(),
): String {
    val semAcentos =
        Normalizer
            .normalize(referencia, Normalizer.Form.NFD)
            .replace(Regex("\\p{InCombiningDiacriticalMarks}+"), "")
    val slug =
        semAcentos
            .lowercase(Locale.ROOT)
            .replace(Regex("[^a-z0-9]+"), "-")
            .trim('-')
            .take(36)
            .ifBlank { "relatorio" }
    val data = FORMATO_DATA_ARQUIVO.format(Instant.ofEpochMilli(dataMs).atZone(zona).toLocalDate())
    return "contraprova-$prefixo-$slug-$data.pdf"
}

/**
 * Formata o resumo textual acessível das seções selecionadas (usado na prévia e em "Copiar resumo").
 */
fun formatarTextoResumo(
    relatorio: RelatorioCoaching,
    secoesSelecionadas: Set<String> = relatorio.secoesPadrao(),
): String =
    buildString {
        appendLine(relatorio.tituloDocumento)
        appendLine(relatorio.tituloPrincipal)
        appendLine(relatorio.subtitulo)
        relatorio.secoesAtivas(secoesSelecionadas).forEach { secao ->
            appendLine()
            secao.blocos.forEach { bloco ->
                when (bloco) {
                    is BlocoRelatorio.CabecalhoSecao -> appendLine("## ${bloco.titulo}")
                    is BlocoRelatorio.Paragrafo -> appendLine(bloco.texto)
                    is BlocoRelatorio.BlocoCriterio -> {
                        appendLine("${bloco.nome}: ${bloco.notaTexto}")
                        appendLine(bloco.justificativa)
                        bloco.ajusteApp?.let { appendLine(it) }
                        bloco.citacoes.forEach { appendLine("  - $it") }
                        bloco.detalhes.forEach { (rotulo, valor) -> appendLine("  $rotulo: $valor") }
                    }
                    is BlocoRelatorio.BlocoDestaque -> {
                        appendLine(bloco.titulo)
                        bloco.subtitulo?.let { appendLine("  $it") }
                        bloco.itens.forEach { appendLine("  - $it") }
                    }
                    is BlocoRelatorio.BlocoMeta -> {
                        appendLine("${bloco.nome} (${bloco.status}): ${bloco.detalhe}")
                    }
                    is BlocoRelatorio.ListaItens -> {
                        bloco.titulo?.let { appendLine("$it:") }
                        bloco.itens.forEach { appendLine("  • $it") }
                    }
                }
            }
        }
        appendLine()
        append(relatorio.avisoPrivacidade)
    }.trim()

internal fun montarBlocosProcedencia(
    modelo: String?,
    versaoPrompt: String?,
    casoReferenciaId: String?,
    dataGeracao: String,
    extra: List<String>,
): List<BlocoRelatorio> =
    buildList {
        add(BlocoRelatorio.CabecalhoSecao("Procedência do modelo"))
        val itens =
            buildList {
                add("Modelo de IA: ${modelo?.takeIf { it.isNotBlank() } ?: "não registrado"}")
                add("Versão do prompt: ${versaoPrompt?.takeIf { it.isNotBlank() } ?: "não registrada"}")
                casoReferenciaId?.takeIf { it.isNotBlank() }?.let {
                    add("Caso de referência: $it")
                }
                addAll(extra)
                add("Relatório montado localmente em $dataGeracao, sem reenviar dados à IA.")
            }
        add(BlocoRelatorio.ListaItens(itens = itens))
    }

/** Acrescenta a lista só quando há itens. */
internal fun MutableList<BlocoRelatorio>.listaSeHouver(
    titulo: String,
    itens: List<String>,
) {
    if (itens.isNotEmpty()) add(BlocoRelatorio.ListaItens(titulo, itens))
}
