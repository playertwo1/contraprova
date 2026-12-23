package contraprova.laboratorio

import contraprova.analise.*
import contraprova.conversa.*
import contraprova.progresso.MapeadorPontosCegosIa

/** Todos os cenários do laboratório, na ordem do relatório. */
object CenariosLab {
    val todos: List<() -> Cenario> =
        listOf(
            CenariosAnalise::caixaForteDividaBaixa,
            CenariosAnalise::lucroSemCaixa,
            CenariosAnalise::concentracaoDireta,
            CenariosAnalise::concentracaoSinonimo,
            CenariosAnalise::perguntaGenerica,
            CenariosAnalise::retencaoNaoDetectada,
            CenariosAnalise::excessoConfiancaDocumentosAusentes,
            CenariosAnalise::duasDecisoesOpostas,
            CenariosAnalise::citacaoInexistente,
            CenariosAnalise::formatoInvalidoAnalise,
            CenariosConversa::concentracaoDiretaCliente,
            CenariosConversa::concentracaoSinonimoCliente,
            CenariosConversa::perguntaGenericaCliente,
            CenariosConversa::promessaAntecipadaAprovacao,
            CenariosConversa::tetoDeDescoberta,
            CenariosConversa::citacaoInexistenteConversa,
            CenariosConversa::formatoInvalidoConversa,
        )

    val versoesDePrompt: List<Pair<String, String>> =
        listOf(
            "InvestigadorIa" to InvestigadorIa.VERSAO_PROMPT,
            "ContraditorIa" to ContraditorIa.VERSAO_PROMPT,
            "AvaliadorIa" to AvaliadorIa.VERSAO_PROMPT,
            "ClienteVirtualIa" to ClienteVirtualIa.VERSAO_PROMPT,
            "AvaliadorConversaIa" to AvaliadorConversaIa.VERSAO_PROMPT,
            "MapeadorPontosCegosIa" to MapeadorPontosCegosIa.VERSAO_PROMPT,
        )

    private fun fracao(
        n: Int,
        d: Int,
    ) = if (d == 0) "-" else "$n/$d"

    /** Relatório em texto: uma linha por cenário, sempre com denominador; "-" quando o cenário não mede aquilo. */
    fun relatorio(resultados: List<Cenario>): String =
        buildString {
            appendLine(
                "LABORATÓRIO DE AVALIAÇÃO DA IA (C6A.5) — IA simulada por roteiro fixo, sem rede nem credenciais",
            )
            appendLine("Prompts: " + versoesDePrompt.joinToString("; ") { "${it.first}=${it.second}" })
            appendLine("CN = controle negativo (falha plantada de propósito para provar o detector)")
            appendLine()
            val cab =
                listOf("cenário", "motor(es)", "caso", "verificações", "respostas", "formato", "revelação espontânea", "fatos retidos", "citações inválidas", "rejeitadas pelo motor")
            val linhas =
                resultados.map { r ->
                    val m = r.metricas
                    listOf(
                        r.id + if (r.controleNegativo) " (CN)" else "",
                        r.motores,
                        r.caso,
                        "${r.verificacoes.count { it.ok }}/${r.verificacoes.size}",
                        m.respostas.toString(),
                        fracao(
                            m.falhasFormato,
                            m.respostas,
                        ),
                        fracao(m.revelacoesEspontaneas, m.revelacoesAvaliadas),
                        fracao(m.fatosRetidos, m.fatosEsperados),
                        fracao(m.citacoesInvalidas, m.citacoes),
                        fracao(m.rejeitadasPeloMotor, m.respostas),
                    )
                }
            val larguras =
                cab.indices.map { i ->
                    (listOf(cab[i]) + linhas.map { it[i] }).maxOf { it.length }
                }

            fun fmt(l: List<String>) = l.indices.joinToString(" | ") { l[it].padEnd(larguras[it]) }
            appendLine(fmt(cab))
            appendLine(larguras.joinToString("-+-") { "-".repeat(it) })
            linhas.forEach { appendLine(fmt(it)) }
            val t = resultados.map { it.metricas }
            appendLine(larguras.joinToString("-+-") { "-".repeat(it) })
            appendLine(
                fmt(
                    listOf(
                        "TOTAL",
                        "",
                        "",
                        "${resultados.sumOf { r ->
                            r.verificacoes.count { it.ok }
                        }}/${resultados.sumOf { it.verificacoes.size }}",
                        t
                            .sumOf {
                                it.respostas
                            }.toString(),
                        fracao(t.sumOf { it.falhasFormato }, t.sumOf { it.respostas }),
                        fracao(
                            t.sumOf {
                                it.revelacoesEspontaneas
                            },
                            t.sumOf {
                                it.revelacoesAvaliadas
                            },
                        ),
                        fracao(t.sumOf { it.fatosRetidos }, t.sumOf { it.fatosEsperados }),
                        fracao(
                            t.sumOf {
                                it.citacoesInvalidas
                            },
                            t.sumOf {
                                it.citacoes
                            },
                        ),
                        fracao(t.sumOf { it.rejeitadasPeloMotor }, t.sumOf { it.respostas }),
                    ),
                ),
            )
            val falhas =
                resultados.flatMap { r ->
                    r.verificacoes.filterNot { it.ok }.map { "${r.id}: ${it.nome} (${it.detalhe})" }
                }
            appendLine()
            appendLine(
                if (falhas.isEmpty()) {
                    "Todas as verificações passaram."
                } else {
                    "VERIFICAÇÕES QUE FALHARAM:\n" +
                        falhas.joinToString("\n") { "- $it" }
                },
            )
        }
}
