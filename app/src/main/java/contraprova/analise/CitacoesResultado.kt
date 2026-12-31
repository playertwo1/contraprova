package contraprova.analise

import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import contraprova.conversa.LacunaFeedback
import contraprova.conversa.derivarLacuna

/** Trecho do autor que uma nota pode citar: pergunta, hipótese, contradição, decisão ou resposta. */
internal data class AlvoAnalise(
    val id: String,
    val rotulo: String,
    val texto: String,
)

internal data class ParCriterioAlvo(
    val criterio: Criterio,
    val alvo: AlvoAnalise,
)

internal fun alvosCitaveis(sessao: SessaoAnalise): List<AlvoAnalise> =
    buildList {
        sessao.perguntas.forEach { add(AlvoAnalise("pergunta:${it.id}", "Pergunta", it.texto)) }
        sessao.notas.forEach { nota ->
            val rotulo = if (nota.tipo == TipoNota.HIPOTESE) "Hipótese" else "Contradição"
            add(AlvoAnalise("nota:${nota.id}", rotulo, nota.texto))
        }
        if (sessao.decisao.justificativa.isNotBlank()) {
            add(
                AlvoAnalise("decisao:justificativa", "Decisão", sessao.decisao.justificativa),
            )
        }
        sessao.decisao.condicoes.forEachIndexed { indice, condicao ->
            add(AlvoAnalise("decisao:condicao:$indice", "Condição", condicao))
        }
        sessao.resposta?.let { resposta ->
            if (resposta.argumento.isNotBlank()) {
                add(
                    AlvoAnalise("resposta:argumento", "Resposta à contraprova", resposta.argumento),
                )
            }
            resposta.novaDecisao?.let { decisao ->
                if (decisao.justificativa.isNotBlank()) {
                    add(
                        AlvoAnalise("revisao:justificativa", "Decisão revista", decisao.justificativa),
                    )
                }
                decisao.condicoes.forEachIndexed { indice, condicao ->
                    add(AlvoAnalise("revisao:condicao:$indice", "Condição revista", condicao))
                }
            }
        }
    }

/** Liga cada critério à pergunta, hipótese, mensagem de decisão ou resposta cujo texto contém a evidência. */
internal fun citacoesDaAnalise(sessao: SessaoAnalise): List<ParCriterioAlvo> {
    val avaliacao = sessao.avaliacao ?: return emptyList()
    val alvos = alvosCitaveis(sessao)
    return avaliacao.criterios.flatMap { nota ->
        val encontrados = alvos.filter { contemCitacao(it.texto, nota.evidencia) }
        val usados =
            encontrados.ifEmpty {
                listOf(AlvoAnalise("citacao:${nota.criterio.name}", "Citação", nota.evidencia))
            }
        usados.map { ParCriterioAlvo(nota.criterio, it) }
    }
}

internal fun criteriosDoAlvo(
    citacoes: List<ParCriterioAlvo>,
    alvoId: String,
): List<Criterio> = citacoes.filter { it.alvo.id == alvoId }.map { it.criterio }.distinct()

internal fun lacunaDaNota(nota: NotaCriterio): LacunaFeedback = derivarLacuna(nota.comentario, nota.criterio.rotulo)

/** Mesma comparação que aceitou a evidência na avaliação: aspas e pontuação não separam a citação do texto. */
internal fun contemCitacao(
    texto: String,
    evidencia: String,
): Boolean {
    val trecho = normalizarAvaliacao(evidencia)
    return trecho.length >= 8 && normalizarAvaliacao(texto).contains(trecho)
}
