package contraprova.relatorio

/** Tipo de relatório local gerado pelo Contraprova (C20). */
enum class TipoRelatorio {
    SESSAO_CONVERSA,
    SESSAO_ANALISE,
    CICLO_PROGRESSO,
}

/** Identificadores estáveis das seções selecionáveis na folha de exportação. */
object SecoesRelatorio {
    const val RESUMO_PONTUACAO = "resumo_pontuacao"
    const val ENTREGA_FALA = "entrega_fala"
    const val CRITERIOS_EVIDENCIAS = "criterios_evidencias"
    const val PONTOS_FORTES_REESCRITAS = "pontos_fortes_reescritas"
    const val PONTOS_CEGOS = "pontos_cegos"
    const val PROCEDENCIA_MODELO = "procedencia_modelo"

    const val CICLO_METAS = "ciclo_metas"
    const val CICLO_SEMANAS = "ciclo_semanas"
    const val CICLO_RECORRENTES = "ciclo_recorrentes"
    const val CICLO_NOTAS_METODO = "ciclo_notas_metodo"
}

/**
 * Bloco estruturado do relatório. Blocos de critério ([BlocoCriterio]) e meta ([BlocoMeta])
 * são tratados como unidades indivisíveis pelo paginador para não separar nota de evidência.
 */
sealed interface BlocoRelatorio {
    data class CabecalhoSecao(
        val titulo: String,
    ) : BlocoRelatorio

    data class Paragrafo(
        val texto: String,
        val destaque: Boolean = false,
        val secundario: Boolean = false,
    ) : BlocoRelatorio

    data class BlocoCriterio(
        val nome: String,
        val notaTexto: String,
        val justificativa: String,
        val ajusteApp: String? = null,
        val citacoes: List<String> = emptyList(),
        val detalhes: List<Pair<String, String>> = emptyList(),
    ) : BlocoRelatorio

    data class BlocoDestaque(
        val titulo: String,
        val subtitulo: String? = null,
        val itens: List<String> = emptyList(),
    ) : BlocoRelatorio

    data class BlocoMeta(
        val nome: String,
        val status: String,
        val detalhe: String,
    ) : BlocoRelatorio

    data class ListaItens(
        val titulo: String? = null,
        val itens: List<String>,
    ) : BlocoRelatorio
}

/** Seção opcional do relatório com estado padrão para seleção na UI. */
data class SecaoRelatorio(
    val id: String,
    val titulo: String,
    val incluidaPorPadrao: Boolean,
    val blocos: List<BlocoRelatorio>,
)

/**
 * Documento estruturado pronto para prévia textual, cópia de resumo e renderização em PDF A4.
 * Montado localmente sem chamadas de rede e sem diário, transcrição completa, áudio ou credenciais.
 */
data class RelatorioCoaching(
    val tipo: TipoRelatorio,
    val tituloDocumento: String,
    val tituloPrincipal: String,
    val subtitulo: String,
    val pontuacaoDestaque: String? = null,
    val resumoCurto: String,
    val recomendacaoCurta: String? = null,
    val nomeArquivoSugerido: String,
    val secoes: List<SecaoRelatorio>,
    val avisoPrivacidade: String = AVISO_PRIVACIDADE_RELATORIO,
    val geradoEm: Long,
) {
    fun secoesPadrao(): Set<String> = secoes.filter { it.incluidaPorPadrao }.map { it.id }.toSet()

    fun secoesAtivas(selecionadas: Set<String>): List<SecaoRelatorio> = secoes.filter { it.id in selecionadas }
}

const val AVISO_PRIVACIDADE_RELATORIO = "Sem diário, transcrição completa, áudio ou credenciais."
