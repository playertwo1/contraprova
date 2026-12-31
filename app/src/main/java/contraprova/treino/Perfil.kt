package contraprova.treino

import contraprova.analise.Criterio
import contraprova.analise.SessaoAnalise
import contraprova.conversa.SessaoConversa
import contraprova.progresso.ItemRevisao
import contraprova.progresso.MINIMO_RECORRENCIA
import contraprova.progresso.MapaPontosCegos
import contraprova.progresso.OrigemRevisao
import contraprova.progresso.pontoDoCatalogo

/** Competências do treino adaptativo (M09). Os nomes cobrem rubrica de análise, rubrica de conversa e pontos cegos. */
enum class Competencia(
    val rotulo: String,
) {
    CAPACIDADE_PAGAMENTO("Capacidade de pagamento"),
    EVIDENCIAS("Evidências"),
    INVESTIGACAO("Investigação"),
    RISCO("Risco"),
    COMUNICACAO("Comunicação"),
    NEGOCIACAO("Negociação"),
    JULGAMENTO("Julgamento"),
    INCERTEZA("Incerteza"),
}

/**
 * Leitura de uma competência a partir do que já foi salvo.
 * [prioridade] maior pede treino mais cedo. Os cinco termos do cálculo ficam expostos:
 * [frequencia] de sinais fracos, [gravidade], [diasDesdePratica], [desempenho] e [dificuldade].
 */
data class LeituraCompetencia(
    val competencia: Competencia,
    val prioridade: Double,
    val frequencia: Double,
    val gravidade: Double,
    val diasDesdePratica: Int?,
    val desempenho: Double?,
    val dificuldade: Double,
    val motivo: String,
)

data class PerfilCompetencias(
    val leituras: List<LeituraCompetencia>,
)

private const val DIA_MS = 24L * 60 * 60 * 1000
private const val JANELA = 10

/** Abaixo disto o sinal conta como fraco (nota ou esquecimento). */
private const val DESEMPENHO_FRACO = 0.6

/** Recência sobe até 21 dias sem praticar e para de crescer depois. */
private const val DIAS_RECORRENCIA_TEMPO = 21.0
private const val RECENCIA_SEM_PRATICA = 0.5

private data class Observacao(
    val competencia: Competencia,
    val em: Long,
    /** 0 = foi mal, 1 = foi bem. */
    val desempenho: Double,
    /** 0 = leve, 1 = grave. */
    val gravidade: Double,
    val chave: String,
    /** Ponto esquecido numa análise; a revisão do mesmo ponto usa a mesma chave, mas não é outra análise. */
    val esquecidoEmAnalise: Boolean = false,
)

private val PONTO_COMPETENCIA: Map<String, Competencia> =
    mapOf(
        "concentracao_clientes" to Competencia.RISCO,
        "destino_recurso" to Competencia.CAPACIDADE_PAGAMENTO,
        "endividamento_bancario" to Competencia.RISCO,
        "ciclo_caixa" to Competencia.CAPACIDADE_PAGAMENTO,
        "garantias_liquidez" to Competencia.RISCO,
        "sazonalidade" to Competencia.RISCO,
        "dependencia_socio" to Competencia.RISCO,
        "informalidade_receita" to Competencia.EVIDENCIAS,
        "capacidade_com_pedido" to Competencia.CAPACIDADE_PAGAMENTO,
        "historico_pagamento" to Competencia.CAPACIDADE_PAGAMENTO,
        "riscos_setor" to Competencia.RISCO,
        "documentos_faltantes" to Competencia.EVIDENCIAS,
        "partes_relacionadas" to Competencia.RISCO,
        "tributos_trabalhistas" to Competencia.RISCO,
    )

private val CRITERIO_ANALISE: Map<Criterio, Competencia> =
    mapOf(
        Criterio.CAPACIDADE_PAGAMENTO to Competencia.CAPACIDADE_PAGAMENTO,
        Criterio.EVIDENCIAS to Competencia.EVIDENCIAS,
        Criterio.RISCO to Competencia.RISCO,
        Criterio.JUSTIFICATIVA to Competencia.JULGAMENTO,
        Criterio.INCERTEZA to Competencia.INCERTEZA,
    )

/** Máximos da rubrica de conversa (AvaliadorConversaIa). Critério desconhecido é ignorado. */
private val CONVERSA: Map<String, Pair<Competencia, Int>> =
    mapOf(
        "descoberta" to (Competencia.INVESTIGACAO to 20),
        "escuta" to (Competencia.COMUNICACAO to 20),
        "clareza" to (Competencia.COMUNICACAO to 15),
        "objecoes" to (Competencia.NEGOCIACAO to 15),
        "etica_compliance" to (Competencia.JULGAMENTO to 15),
        "proximo_passo" to (Competencia.NEGOCIACAO to 15),
    )

/**
 * Monta o perfil com o que já está salvo: notas por critério (análise e conversa), pontos cegos
 * esquecidos e revisões. Não lê caso novo nem fato oculto.
 *
 * Na janela das dez observações mais recentes de cada competência:
 * frequência = fração com desempenho abaixo de 60%;
 * gravidade = média da gravidade;
 * tempo = dias desde a observação mais recente, saturando em 21;
 * desempenho = média de pontos/máximo (ponto cego esquecido vale zero);
 * dificuldade = 1 quando o mesmo sinal fraco se repete pelo menos [MINIMO_RECORRENCIA] vezes.
 * Prioridade = 0,30·frequência + 0,25·gravidade + 0,20·recência + 0,15·(1−desempenho) + dificuldade recorrente (0,45).
 */
fun calcularPerfil(
    analises: List<SessaoAnalise>,
    conversas: List<SessaoConversa>,
    mapas: List<MapaPontosCegos>,
    revisoes: List<ItemRevisao>,
    agora: Long = System.currentTimeMillis(),
): PerfilCompetencias {
    val observacoes = observacoes(analises, conversas, mapas, revisoes, agora)
    val leituras =
        Competencia.entries.map { competencia ->
            val todas = observacoes.filter { it.competencia == competencia }.sortedBy { it.em }
            val janela = todas.takeLast(JANELA)
            val frequencia =
                if (janela.isEmpty()) {
                    0.0
                } else {
                    janela
                        .count {
                            it.desempenho < DESEMPENHO_FRACO
                        }.toDouble() / janela.size
                }
            val gravidade = if (janela.isEmpty()) 0.0 else janela.map { it.gravidade }.average()
            val dias = todas.lastOrNull()?.let { ((agora - it.em).coerceAtLeast(0L) / DIA_MS).toInt() }
            val recencia = if (dias == null) RECENCIA_SEM_PRATICA else (dias / DIAS_RECORRENCIA_TEMPO).coerceIn(0.0, 1.0)
            val desempenho = if (janela.isEmpty()) null else janela.map { it.desempenho }.average()
            val fracas = janela.filter { it.desempenho < DESEMPENHO_FRACO }
            val recorrente =
                fracas.groupingBy { it.chave }.eachCount().any {
                    it.value >= MINIMO_RECORRENCIA
                }
            val dificuldade = if (recorrente) 1.0 else 0.0
            val termoDificuldade = if (recorrente) 0.45 else 0.0
            val prioridade =
                0.30 * frequencia + 0.25 * gravidade + 0.20 * recencia + 0.15 * (1.0 - (desempenho ?: 0.5)) + termoDificuldade
            LeituraCompetencia(
                competencia,
                prioridade,
                frequencia,
                gravidade,
                dias,
                desempenho,
                dificuldade,
                motivo(competencia, janela),
            )
        }
    return PerfilCompetencias(leituras)
}

private fun observacoes(
    analises: List<SessaoAnalise>,
    conversas: List<SessaoConversa>,
    mapas: List<MapaPontosCegos>,
    revisoes: List<ItemRevisao>,
    agora: Long,
): List<Observacao> =
    buildList {
        analises.forEach { sessao ->
            val avaliacao = sessao.avaliacao ?: return@forEach
            avaliacao.criterios.forEach nota@{ nota ->
                val competencia = CRITERIO_ANALISE[nota.criterio] ?: return@nota
                add(
                    porNota(
                        competencia,
                        nota.pontos,
                        nota.criterio.maximo,
                        avaliacao.avaliadaEm,
                        "analise:${nota.criterio.name}",
                    ),
                )
            }
        }
        conversas.forEach { sessao ->
            val avaliacao = sessao.avaliacao ?: return@forEach
            avaliacao.criterios.forEach nota@{ nota ->
                val (competencia, maximo) = CONVERSA[nota.criterioId] ?: return@nota
                add(
                    porNota(
                        competencia,
                        nota.nota,
                        maximo,
                        avaliacao.avaliadaEm,
                        "conversa:${nota.criterioId}",
                    ),
                )
            }
        }
        mapas.forEach { mapa ->
            mapa.esquecidosAplicaveis().forEach ponto@{ id ->
                val competencia = PONTO_COMPETENCIA[id] ?: return@ponto
                add(
                    Observacao(
                        competencia,
                        mapa.geradoEm,
                        desempenho = 0.0,
                        gravidade = 0.9,
                        chave = id,
                        esquecidoEmAnalise = true,
                    ),
                )
            }
        }
        revisoes.forEach { item ->
            // A prática foi na última resposta, não na data em que a revisão vence. Item antigo não guarda essa hora.
            val em = minOf(agora, item.atualizadoEm.takeIf { it > 0L } ?: item.proximaEm)
            when (item.origem) {
                OrigemRevisao.PONTO_CEGO -> {
                    val id =
                        item.referencia.substringAfter(':', "").takeIf {
                            item.referencia.contains(':') && it.isNotEmpty()
                        }
                            ?: return@forEach
                    val competencia = PONTO_COMPETENCIA[id] ?: return@forEach
                    if (item.concluido) {
                        add(Observacao(competencia, em, 0.85, 0.15, id))
                    } else {
                        add(Observacao(competencia, em, 0.3, 0.75, id))
                    }
                }
                OrigemRevisao.CONVERSA -> {
                    val competencia = competenciaDaRevisaoConversa(item.texto)
                    if (item.concluido) {
                        add(
                            Observacao(
                                competencia,
                                em,
                                0.8,
                                0.2,
                                "revisao-conversa:${competencia.name}",
                            ),
                        )
                    } else {
                        add(
                            Observacao(
                                competencia,
                                em,
                                0.35,
                                0.7,
                                "revisao-conversa:${competencia.name}",
                            ),
                        )
                    }
                }
            }
        }
    }

private fun porNota(
    competencia: Competencia,
    pontos: Int,
    maximo: Int,
    em: Long,
    chave: String,
): Observacao {
    val desempenho = if (maximo <= 0) 0.0 else (pontos.toDouble() / maximo).coerceIn(0.0, 1.0)
    return Observacao(
        competencia,
        em,
        desempenho,
        gravidade = (1.0 - desempenho).coerceIn(0.0, 1.0),
        chave = chave,
    )
}

internal fun competenciaDaRevisaoConversa(texto: String): Competencia {
    val t = texto.lowercase()
    return when {
        listOf("obje", "negoci", "condi").any { t.contains(it) } -> Competencia.NEGOCIACAO
        listOf("pergunt", "investig", "descob").any { t.contains(it) } -> Competencia.INVESTIGACAO
        listOf("incerte", "confian").any { t.contains(it) } -> Competencia.INCERTEZA
        listOf("risco", "concentra").any { t.contains(it) } -> Competencia.RISCO
        listOf("evid", "document", "fato").any { t.contains(it) } -> Competencia.EVIDENCIAS
        listOf("pagament", "caixa", "cobertura").any {
            t.contains(it)
        } -> Competencia.CAPACIDADE_PAGAMENTO
        listOf("julg", "etic", "étic", "decis").any { t.contains(it) } -> Competencia.JULGAMENTO
        else -> Competencia.COMUNICACAO
    }
}

private fun motivo(
    competencia: Competencia,
    todas: List<Observacao>,
): String {
    if (todas.isEmpty()) return "Ainda não há prática registrada nesta competência."
    val fracas = todas.filter { it.desempenho < DESEMPENHO_FRACO }
    val base = if (fracas.isEmpty()) todas else fracas
    val top = base.groupingBy { it.chave }.eachCount().maxBy { it.value }
    val ponto = pontoDoCatalogo(top.key)
    if (ponto != null) {
        val analises = base.count { it.chave == top.key && it.esquecidoEmAnalise }
        return when {
            analises == 0 -> "${ponto.texto} está nas suas revisões."
            analises == 1 -> "${ponto.texto} apareceu como ponto esquecido em 1 análise."
            else -> "${ponto.texto} apareceu como ponto esquecido em $analises análises."
        }
    }
    val media = (todas.map { it.desempenho }.average() * 100).toInt()
    val vezes = if (todas.size == 1) "1 registro" else "${todas.size} registros"
    return "As notas de ${competencia.rotulo.lowercase()} ficaram, em média, em $media% do máximo ($vezes)."
}
