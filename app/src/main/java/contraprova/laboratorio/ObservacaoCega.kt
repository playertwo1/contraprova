package contraprova.laboratorio

enum class EscolhaCega(
    val rotulo: String,
) {
    FALA_1("Fala 1"),
    FALA_2("Fala 2"),
    TANTO_FAZ("Tanto faz"),
}

enum class Concordancia(
    val rotulo: String,
) {
    CONCORDA("Concordam"),
    DISCORDA("Discordam"),
    SEM_OBSERVACAO("Sem observação"),
    SEM_AVALIACAO("Sem avaliação"),
}

data class NotasDoPar(
    val fala1: Int?,
    val fala2: Int?,
)

data class ComparacaoObservacao(
    val escolhaIa: EscolhaCega?,
    val concordancia: Concordancia,
)

/** A ordem depende apenas da situação, mesmo quando o conjunto de pares muda. */
private fun SituacaoPar.boaVemPrimeiro(): Boolean = ordinal % 2 == 0

fun ParNegociacao.falasCegas(): Pair<String, String> = if (situacao.boaVemPrimeiro()) falaBoa to falaFraca else falaFraca to falaBoa

fun SituacaoPar.notasEmOrdemCega(
    boa: Int?,
    fraca: Int?,
): NotasDoPar = if (boaVemPrimeiro()) NotasDoPar(boa, fraca) else NotasDoPar(fraca, boa)

/** Usa as somas já avaliadas pela candidata. Um empate corresponde a “Tanto faz”. */
fun compararObservacao(
    escolha: EscolhaCega?,
    notas: NotasDoPar,
): ComparacaoObservacao {
    val escolhaIa =
        when {
            notas.fala1 == null || notas.fala2 == null -> null
            notas.fala1 > notas.fala2 -> EscolhaCega.FALA_1
            notas.fala2 > notas.fala1 -> EscolhaCega.FALA_2
            else -> EscolhaCega.TANTO_FAZ
        }
    val concordancia =
        when {
            escolhaIa == null -> Concordancia.SEM_AVALIACAO
            escolha == null -> Concordancia.SEM_OBSERVACAO
            escolha == escolhaIa -> Concordancia.CONCORDA
            else -> Concordancia.DISCORDA
        }
    return ComparacaoObservacao(escolhaIa, concordancia)
}
