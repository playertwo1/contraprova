package contraprova.calibracao

import contraprova.analise.Criterio
import contraprova.analise.SessaoAnalise
import contraprova.conversa.RUBRICAS_CONVERSA
import contraprova.conversa.SessaoConversa
import contraprova.conversa.rubrica
import kotlinx.serialization.Serializable
import java.time.Instant
import java.time.ZoneId
import kotlin.math.abs

/** Sessões notadas por régua antes de a calibração valer (C6.1). */
const val SESSOES_POR_REGUA = 5

/**
 * Nota que o gerente deu por critério antes de ver a da IA (C6.1). Fica junto da sessão e nunca vai para o avaliador.
 * [versaoAvaliador] e [modeloAvaliador] dizem com qual avaliador a nota foi comparada.
 */
@Serializable data class NotaAutor(
    val notas: Map<String, Int>,
    val comentario: String = "",
    val criadaEm: Long,
    val versaoAvaliador: String? = null,
    val modeloAvaliador: String? = null,
)

/** Critério como aparece na ficha: nome, pergunta que o orienta e máximo de pontos. */
data class CriterioFicha(
    val id: String,
    val nome: String,
    val pergunta: String,
    val maximo: Int,
)

/** Nota do autor e da IA no mesmo critério. [diferenca] positiva: a IA foi mais generosa. */
data class ComparacaoCriterio(
    val nome: String,
    val maximo: Int,
    val autor: Int,
    val ia: Int,
) {
    val diferenca: Int get() = ia - autor
    val dentroDaTolerancia: Boolean get() = abs(diferenca) <= toleranciaDoCriterio(maximo)
}

/** 10% do máximo, arredondados para baixo em pontos inteiros (CP6). */
fun toleranciaDoCriterio(maximo: Int): Int = maximo / 10

val FICHA_ANALISE: List<CriterioFicha> =
    Criterio.entries.map { criterio ->
        CriterioFicha(
            id = criterio.name,
            nome = criterio.rotulo,
            pergunta =
                when (criterio) {
                    Criterio.CAPACIDADE_PAGAMENTO -> "Você mostrou, com números, se a empresa consegue pagar?"
                    Criterio.EVIDENCIAS -> "Usou dados do dossiê e notou o que não batia?"
                    Criterio.RISCO -> "Apontou os riscos principais e como reduzir cada um?"
                    Criterio.JUSTIFICATIVA -> "A decisão decorre do que você escreveu?"
                    Criterio.INCERTEZA -> "Reconheceu o que não sabia e a confiança fez sentido?"
                },
            maximo = criterio.maximo,
        )
    }

fun SessaoConversa.fichaDaRubrica(): List<CriterioFicha> = rubrica().criterios.map { CriterioFicha(it.id, it.nome, it.pergunta, it.maximo) }

/** Vazia enquanto faltar uma das duas notas. */
fun SessaoAnalise.comparacaoComAutor(): List<ComparacaoCriterio> {
    val ia = avaliacao?.criterios?.associate { it.criterio.name to it.pontos } ?: return emptyList()
    return comparar(calibracao, FICHA_ANALISE, ia)
}

/** Vazia enquanto faltar uma das duas notas. */
fun SessaoConversa.comparacaoComAutor(): List<ComparacaoCriterio> {
    val ia = avaliacao?.criterios?.associate { it.criterioId to it.nota } ?: return emptyList()
    return comparar(calibracao, fichaDaRubrica(), ia)
}

private fun comparar(
    autor: NotaAutor?,
    ficha: List<CriterioFicha>,
    ia: Map<String, Int>,
): List<ComparacaoCriterio> =
    ficha.mapNotNull { criterio ->
        val notaAutor = autor?.notas?.get(criterio.id) ?: return@mapNotNull null
        val notaIa = ia[criterio.id] ?: return@mapNotNull null
        ComparacaoCriterio(criterio.nome, criterio.maximo, notaAutor, notaIa)
    }

/** Resultado de um critério na soma das sessões de um grupo (C6.2). */
@Serializable data class ResumoCriterio(
    val nome: String,
    val maximo: Int,
    val tolerancia: Int,
    val sessoes: Int,
    /** Média de |IA − autor|, em pontos. */
    val erroMedio: Double,
    /** Erro médio dividido pelo máximo do critério (0 a 1). */
    val erroNormalizado: Double,
    val iaAcima: Int,
    val iaAbaixo: Int,
    val dentroDaTolerancia: Boolean,
    /** A IA errou para o mesmo lado em todas as sessões, com amostra suficiente. */
    val sempreNoMesmoSentido: Boolean,
)

/** Sessões comparáveis entre si: mesma régua, mesma versão do avaliador e mesmo modelo. */
@Serializable data class GrupoCalibracao(
    val regua: String,
    val versaoAvaliador: String?,
    val modeloAvaliador: String?,
    val sessoes: Int,
    val dias: Int,
    val criterios: List<ResumoCriterio>,
)

private data class SessaoNotada(
    val regua: String,
    val nota: NotaAutor,
    val comparacao: List<ComparacaoCriterio>,
)

/** Um grupo por régua, versão e modelo, do mais recente ao mais antigo: juntar versões esconderia o efeito de um ajuste. */
fun resumirCalibracao(
    analises: List<SessaoAnalise>,
    conversas: List<SessaoConversa>,
    fuso: ZoneId = ZoneId.systemDefault(),
): List<GrupoCalibracao> {
    val notadas =
        analises.mapNotNull { sessao -> sessao.calibracao?.let { SessaoNotada("Análise", it, sessao.comparacaoComAutor()) } } +
            conversas.mapNotNull { sessao ->
                sessao.calibracao?.let { SessaoNotada(rotuloDaRegua(sessao), it, sessao.comparacaoComAutor()) }
            }
    return notadas
        .filter { it.comparacao.isNotEmpty() }
        .groupBy { Triple(it.regua, it.nota.versaoAvaliador, it.nota.modeloAvaliador) }
        .entries
        .sortedByDescending { (_, itens) -> itens.maxOf { it.nota.criadaEm } }
        .map { (chave, itens) ->
            GrupoCalibracao(
                regua = chave.first,
                versaoAvaliador = chave.second,
                modeloAvaliador = chave.third,
                sessoes = itens.size,
                dias = itens.map { Instant.ofEpochMilli(it.nota.criadaEm).atZone(fuso).toLocalDate() }.distinct().size,
                criterios = itens.flatMap { it.comparacao }.groupBy { it.nome }.map { (nome, notas) -> resumirCriterio(nome, notas) },
            )
        }
}

private fun rotuloDaRegua(sessao: SessaoConversa): String {
    val rubrica = sessao.rubrica()
    val versao = sessao.avaliacao?.rubricaVersao ?: 1
    return if (rubrica in RUBRICAS_CONVERSA && versao == 1) rubrica.nome else "${rubrica.nome} v$versao"
}

private fun resumirCriterio(
    nome: String,
    notas: List<ComparacaoCriterio>,
): ResumoCriterio {
    val maximo = notas.first().maximo
    val erroMedio = notas.map { abs(it.diferenca) }.average()
    val acima = notas.count { it.diferenca > 0 }
    val abaixo = notas.count { it.diferenca < 0 }
    return ResumoCriterio(
        nome = nome,
        maximo = maximo,
        tolerancia = toleranciaDoCriterio(maximo),
        sessoes = notas.size,
        erroMedio = erroMedio,
        erroNormalizado = erroMedio / maximo,
        iaAcima = acima,
        iaAbaixo = abaixo,
        dentroDaTolerancia = erroMedio <= toleranciaDoCriterio(maximo),
        sempreNoMesmoSentido = notas.size >= SESSOES_POR_REGUA && (acima == notas.size || abaixo == notas.size),
    )
}

/** Pergunta de 1 a 5 sobre o que a IA fez, respondida depois de ver a avaliação. */
data class PerguntaIa(
    val id: String,
    val texto: String,
)

/** Nota de 1 a 5 e comentário do gerente sobre a IA. Nunca vai para o avaliador. */
@Serializable data class OpiniaoIa(
    val notas: Map<String, Int> = emptyMap(),
    val comentario: String = "",
    val criadaEm: Long,
)

const val NOTA_MAXIMA_IA = 5
private val AVALIACAO_JUSTA = PerguntaIa("avaliacao_justa", "A avaliação foi justa?")
val PERGUNTAS_IA_CONVERSA = listOf(PerguntaIa("cliente_real", "O cliente pareceu uma pessoa de verdade?"), AVALIACAO_JUSTA)
val PERGUNTAS_IA_ANALISE = listOf(PerguntaIa("contraprova_util", "A contraprova fez você pensar?"), AVALIACAO_JUSTA)

/** Avaliação que as telas podem mostrar: nenhuma enquanto a ficha cega espera resposta. */
val SessaoAnalise.avaliacaoVisivel get() = avaliacao.takeUnless { fichaPendente }

val SessaoConversa.avaliacaoVisivel get() = avaliacao.takeUnless { fichaPendente }
