package contraprova.treino

import contraprova.caso.CasoReferencia
import contraprova.caso.coberturaDivida
import contraprova.caso.formatarReais
import contraprova.caso.formatarVezes
import kotlinx.serialization.Serializable

/** Exercícios de cerca de cinco minutos (M12). Ficam fora da meta de sessões e não são casos novos. */
@Serializable
enum class TipoExercicioRapido(
    val rotulo: String,
) {
    INCONSISTENCIA_FINANCEIRA("Inconsistência financeira"),
    PROXIMA_PERGUNTA("Próxima pergunta"),
    DOCUMENTO_AUSENTE("Documento ausente"),
    RISCO_ADICIONAL("Risco adicional"),
    REESCRITA("Reescrita"),
    FATO_VS_INFERENCIA("Fato versus inferência"),
    DEFESA_OPOSTA("Defesa da posição oposta"),
}

/**
 * O [enunciado] é o que a pessoa vê antes de responder. A [devolutiva] só entra na tela depois do envio:
 * é uma leitura possível, não uma decisão única.
 */
data class ExercicioPronto(
    val tipo: TipoExercicioRapido,
    val casoId: String,
    val enunciado: String,
    val devolutiva: String,
    val minutos: Int = 5,
)

/** Registro próprio do exercício rápido. Os dois flags são fixos: não há como gravar isto como sessão ou caso novo. */
@Serializable
data class RegistroExercicioRapido(
    val id: String,
    val tipo: TipoExercicioRapido,
    val casoReferenciaId: String,
    val respondidoEm: Long,
) {
    val contaComoCasoNovo: Boolean get() = false
    val entraNaMetaDeSessoes: Boolean get() = false
}

fun concluirExercicioRapido(
    tipo: TipoExercicioRapido,
    casoId: String,
    agora: Long,
    novoId: () -> String,
): RegistroExercicioRapido = RegistroExercicioRapido(novoId(), tipo, casoId, agora)

/**
 * O que a D9 pode ver. Exercícios rápidos não entram nas listas de sessão nem no conjunto de casos novos.
 */
data class FontesD9(
    val analises: List<contraprova.analise.SessaoAnalise>,
    val conversas: List<contraprova.conversa.SessaoConversa>,
    /** Ids das sessões de análise e conversa. Exercício rápido não entra neste conjunto. */
    val casosDasSessoes: Set<String>,
)

fun fontesDaD9(
    analises: List<contraprova.analise.SessaoAnalise>,
    conversas: List<contraprova.conversa.SessaoConversa>,
    registrosRapidos: List<RegistroExercicioRapido>,
): FontesD9 {
    check(registrosRapidos.none { it.contaComoCasoNovo || it.entraNaMetaDeSessoes })
    val casos = analises.map { it.casoId }.toSet() + conversas.map { it.casoId }.toSet()
    return FontesD9(analises, conversas, casos)
}

fun montarExercicio(
    tipo: TipoExercicioRapido,
    biblioteca: List<CasoReferencia>,
    repeticoesDesteTipo: Int,
): ExercicioPronto {
    require(biblioteca.isNotEmpty()) { "A biblioteca de casos de referência está vazia." }
    val item = biblioteca[(tipo.ordinal + repeticoesDesteTipo).floorMod(biblioteca.size)]
    val caso = item.caso
    val referencia = item.referencia
    val resumo = resumoVisivel(item)
    val (enunciado, devolutiva) =
        when (tipo) {
            TipoExercicioRapido.INCONSISTENCIA_FINANCEIRA -> {
                val dre = caso.dre
                val ebitdaExibido = dre.ebitda + 1_000
                val fecha = dre.receitaLiquida - dre.cmv - dre.despesasOperacionais
                """
                $resumo
                Números apresentados para conferência, em reais inteiros:
                receita líquida ${dre.receitaLiquida}; CMV ${dre.cmv}; despesas operacionais ${dre.despesasOperacionais}; EBITDA $ebitdaExibido;
                depreciação ${dre.depreciacao}; resultado financeiro ${dre.resultadoFinanceiro}; lucro líquido ${dre.lucroLiquido}.
                Qual identidade não fecha? Escreva a conta.
                """.trimIndent() to
                    "Uma leitura possível: o EBITDA apresentado ($ebitdaExibido) não é receita líquida − CMV − despesas operacionais ($fecha). Outras observações sobre estes números também podem ser defendidas."
            }
            TipoExercicioRapido.PROXIMA_PERGUNTA -> {
                val pergunta = referencia.perguntasEssenciais.first()
                """
                $resumo
                Qual pergunta você faria agora, e por que ela muda a análise?
                """.trimIndent() to
                    "Uma pergunta útil neste material: ${pergunta.pergunta} ${pergunta.porQueImporta} Outras perguntas também sustentam a análise."
            }
            TipoExercicioRapido.DOCUMENTO_AUSENTE ->
                """
                $resumo
                Qual documento você pediria antes de concluir, e o que a ausência muda na leitura?
                """.trimIndent() to
                    "O dossiê marca como ausente: ${caso.documentosFaltantes.joinToString()}. Pedir um deles é uma defesa possível; outro documento pertinente também vale."
            TipoExercicioRapido.RISCO_ADICIONAL ->
                """
                $resumo
                Cite um risco que estes dados ainda não concluem por você e diga qual número ou fato visível o sustenta.
                """.trimIndent() to
                    "Riscos que este material permite sustentar, entre outros: ${referencia.riscosAplicaveis.take(
                        2,
                    ).joinToString(" ")}"
            TipoExercicioRapido.REESCRITA -> {
                val exemplo =
                    referencia.decisoesAlternativas
                        .first()
                        .sustentacao
                        .first()
                """
                $resumo
                Reescreva esta fala para o cliente, citando um número visível e sem prometer o crédito: "Pode ficar tranquilo que isso passa."
                """.trimIndent() to
                    "Uma reescrita possível cita um número do dossiê e não promete aprovação. Um trecho de sustentação deste material, só como exemplo de tom: $exemplo"
            }
            TipoExercicioRapido.FATO_VS_INFERENCIA -> {
                val frases =
                    listOf(
                        "A receita líquida informada é ${caso.dre.receitaLiquida}.",
                        "O pedido é de ${formatarReais(
                            caso.pedido.valor,
                        )} em ${caso.pedido.prazoMeses} meses.",
                        "A empresa vai quitar o pedido sem precisar de carência extra.",
                        "Se o crédito sair, o lucro do próximo ano sobe.",
                    )
                val ordem = frases.indices.sortedBy { (it * 3 + repeticoesDesteTipo) % 5 }
                val texto = ordem.mapIndexed { i, idx -> "${i + 1}. ${frases[idx]}" }.joinToString("\n")
                """
                $resumo
                Classifique cada frase: fato que está no dossiê, ou conclusão que o dossiê não afirma.
                $texto
                """.trimIndent() to
                    "Fatos tirados do dossiê: a receita líquida e o valor e o prazo do pedido. As outras duas frases são conclusões que o dossiê não afirma. Outra separação, se bem justificada, também serve."
            }
            TipoExercicioRapido.DEFESA_OPOSTA -> {
                val apresentada = referencia.decisoesAlternativas.first()
                val outra = referencia.decisoesAlternativas.first { it.postura != apresentada.postura }
                """
                $resumo
                Posição já escrita: ${apresentada.postura} — ${apresentada.decisao}
                Defenda uma postura diferente com um argumento. Não existe decisão única certa.
                """.trimIndent() to
                    "Uma defesa possível (${outra.postura}): ${outra.decisao} Um argumento deste material: ${outra.sustentacao.first()} Outras defesas também servem."
            }
        }
    return ExercicioPronto(tipo, caso.id, enunciado, devolutiva)
}

/** Só o que o dossiê já mostra na ficha. Não inclui fato oculto, documento ausente, risco da referência nem pergunta essencial. */
internal fun resumoVisivel(item: CasoReferencia): String {
    val caso = item.caso
    return "Empresa fictícia ${caso.empresa.nomeFantasia}, ${caso.empresa.setor}, ${caso.empresa.cidadeUf}. " +
        "Pedido de ${formatarReais(
            caso.pedido.valor,
        )} (${caso.pedido.linha}), prazo de ${caso.pedido.prazoMeses} meses, " +
        "finalidade: ${caso.pedido.finalidade} Cobertura informada: ${formatarVezes(
            coberturaDivida(caso),
        )}."
}

private fun Int.floorMod(n: Int): Int = ((this % n) + n) % n
