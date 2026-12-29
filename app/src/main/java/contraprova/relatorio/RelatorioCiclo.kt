package contraprova.relatorio

import contraprova.progresso.AMOSTRA_MINIMA_CONTRAPROVA
import contraprova.progresso.AMOSTRA_MINIMA_RECORRENCIA
import contraprova.progresso.MetricasCiclo
import contraprova.progresso.RecorrenciaCiclo
import contraprova.progresso.ResultadoMeta
import contraprova.progresso.StatusMeta
import contraprova.progresso.resultadoDasMetas
import contraprova.progresso.textoPeriodo
import contraprova.progresso.textoSemana
import java.time.ZoneId

/**
 * Monta o relatório local de um ciclo de 4 semanas a partir de [MetricasCiclo].
 * Inclui apenas contagens e denominadores (nunca textos das entradas de diário).
 */
fun montarRelatorioCiclo(
    metricas: MetricasCiclo,
    agora: Long = System.currentTimeMillis(),
    zona: ZoneId = ZoneId.systemDefault(),
): RelatorioCoaching {
    val encerrado = agora >= metricas.ciclo.fimMs
    val situacao = if (encerrado) "Encerrado" else "Em andamento"
    val periodo = textoPeriodo(metricas, zona)
    val metas = resultadoDasMetas(metricas, agora)
    val atingidas = metas.count { it.status == StatusMeta.ATINGIDA }
    val insuficientes = metas.count { it.status == StatusMeta.AMOSTRA_INSUFICIENTE }
    val andamento = metas.count { it.status == StatusMeta.EM_ANDAMENTO }
    val totalSessoes = metricas.semanas.sumOf { it.sessoesAvaliadas }
    val r = metricas.recorrencia

    val resumoCurto =
        "Período $periodo ($situacao) · $atingidas de ${metas.size} metas atingidas · $totalSessoes sessões avaliadas."
    val recomendacaoCurta =
        when {
            r.recorrentesSemana4.isNotEmpty() -> "Ponto recorrente em foco: ${r.recorrentesSemana4.first().texto}"
            insuficientes > 0 -> "Aviso: $insuficientes meta(s) ainda com amostra insuficiente."
            else -> "Casos novos: ${metricas.casosNovos} · Repetições: ${metricas.repeticoes}."
        }

    return RelatorioCoaching(
        tipo = TipoRelatorio.CICLO_PROGRESSO,
        tituloDocumento = "Contraprova · Relatório de Ciclo",
        tituloPrincipal = "Ciclo de 4 semanas · $periodo",
        subtitulo = "$situacao · $atingidas/${metas.size} metas atingidas",
        pontuacaoDestaque = "$atingidas/${metas.size}",
        resumoCurto = resumoCurto,
        recomendacaoCurta = recomendacaoCurta,
        nomeArquivoSugerido = sanitizarNomeArquivo("ciclo", periodo, metricas.ciclo.inicioMs, zona),
        secoes =
            listOf(
                SecaoRelatorio(
                    id = SecoesRelatorio.CICLO_METAS,
                    titulo = "Metas e denominadores ($atingidas/${metas.size})",
                    incluidaPorPadrao = true,
                    blocos = blocosMetasCiclo(metricas, situacao, atingidas, metas, totalSessoes),
                ),
                SecaoRelatorio(
                    id = SecoesRelatorio.CICLO_SEMANAS,
                    titulo = "Semana a semana (${metricas.semanas.size} semanas)",
                    incluidaPorPadrao = true,
                    blocos = blocosSemanasCiclo(metricas, agora, zona),
                ),
                SecaoRelatorio(
                    id = SecoesRelatorio.CICLO_RECORRENTES,
                    titulo = "Pontos cegos recorrentes",
                    incluidaPorPadrao = true,
                    blocos = blocosRecorrentesCiclo(r),
                ),
                SecaoRelatorio(
                    id = SecoesRelatorio.CICLO_NOTAS_METODO,
                    titulo = "Notas de amostra e método",
                    incluidaPorPadrao = false,
                    blocos = blocosMetodoCiclo(metricas, insuficientes, andamento, agora, zona),
                ),
            ),
        geradoEm = agora,
    )
}

private fun blocosMetasCiclo(
    metricas: MetricasCiclo,
    situacao: String,
    atingidas: Int,
    metas: List<ResultadoMeta>,
    totalSessoes: Int,
): List<BlocoRelatorio> =
    buildList {
        add(BlocoRelatorio.CabecalhoSecao("Metas do ciclo e denominadores"))
        add(BlocoRelatorio.Paragrafo("Situação: $situacao · Metas atingidas: $atingidas de ${metas.size}.", destaque = true))
        if (totalSessoes == 0) {
            add(BlocoRelatorio.Paragrafo("Nenhuma sessão avaliada neste período até o momento. Conclua análises ou conversas de 10 a 20 minutos ativos para preencher o ciclo.", secundario = true))
        }
        metas.forEach { meta ->
            add(BlocoRelatorio.BlocoMeta(nome = meta.nome, status = meta.status.rotulo, detalhe = meta.detalhe))
        }
        add(
            BlocoRelatorio.ListaItens(
                titulo = "Denominadores do período",
                itens =
                    listOf(
                        "Sessões avaliadas no ciclo: $totalSessoes.",
                        "Casos novos: ${metricas.casosNovos} · Repetições: ${metricas.repeticoes}.",
                        "Análises sem mapa de pontos cegos: ${metricas.casosSemMapa}.",
                        "Contraprovas respondidas: ${metricas.contraprova.contraprovasRespondidas} em ${metricas.contraprova.casosComContraprova} caso(s); \"não tinha pensado nisso\" em ${metricas.contraprova.casosComNaoTinhaPensado} de ${metricas.contraprova.casosComContraprova} caso(s).",
                        "Registros no diário (apenas contagem, sem textos pessoais): ${metricas.entradasDiario}.",
                    ),
            ),
        )
    }

private fun blocosSemanasCiclo(
    metricas: MetricasCiclo,
    agora: Long,
    zona: ZoneId,
): List<BlocoRelatorio> =
    buildList {
        add(BlocoRelatorio.CabecalhoSecao("Semana a semana"))
        metricas.semanas.forEach { semana ->
            val periodoSemana =
                "${formatarDataRelatorio(semana.inicioMs, zona)} a ${formatarDataRelatorio(semana.fimMs - 1, zona)}"
            val texto = textoSemana(semana, agora)
            val avisoSemDados = if (agora >= semana.inicioMs && semana.sessoesAvaliadas == 0) "Intervalo sem sessões avaliadas." else null
            add(BlocoRelatorio.BlocoDestaque(titulo = "Semana ${semana.numero} ($periodoSemana)", subtitulo = avisoSemDados, itens = listOf(texto)))
        }
    }

private fun blocosRecorrentesCiclo(r: RecorrenciaCiclo): List<BlocoRelatorio> =
    buildList {
        add(BlocoRelatorio.CabecalhoSecao("Pontos cegos recorrentes"))
        if (r.recorrentesSemana4.isNotEmpty()) {
            add(BlocoRelatorio.ListaItens(titulo = "Recorrentes na semana 4 (${r.recorrentesSemana4.size})", itens = r.recorrentesSemana4.map { it.texto }))
        } else {
            add(BlocoRelatorio.Paragrafo("Nenhum ponto cego recorrente na semana 4.", secundario = true))
        }
        listaSeHouver("Referência da semana 1 (${r.recorrentesSemana1.size})", r.recorrentesSemana1.map { it.texto })
        add(BlocoRelatorio.Paragrafo("Amostra de casos novos com mapa: ${r.casosNovosAteSemana1} na semana 1 e ${r.casosNovosAteSemana4} até a semana 4 (mínimo $AMOSTRA_MINIMA_RECORRENCIA para comparar).", secundario = true))
    }

private fun blocosMetodoCiclo(
    metricas: MetricasCiclo,
    insuficientes: Int,
    andamento: Int,
    agora: Long,
    zona: ZoneId,
): List<BlocoRelatorio> =
    buildList {
        add(BlocoRelatorio.CabecalhoSecao("Notas de amostra e método"))
        val r = metricas.recorrencia
        val avisosAmostra =
            buildList {
                if (insuficientes > 0) {
                    add("$insuficientes meta(s) com amostra insuficiente: falta volume mínimo para conclusão.")
                }
                if (andamento > 0) {
                    add("$andamento meta(s) ainda em andamento neste período.")
                }
                if (metricas.contraprova.casosComContraprova < AMOSTRA_MINIMA_CONTRAPROVA) {
                    add("Amostra curta em Contraprova: ${metricas.contraprova.casosComContraprova} de $AMOSTRA_MINIMA_CONTRAPROVA casos mínimos.")
                }
                if (r.casosNovosAteSemana4 < AMOSTRA_MINIMA_RECORRENCIA) {
                    add("Amostra curta em Pontos cegos: ${r.casosNovosAteSemana4} de $AMOSTRA_MINIMA_RECORRENCIA casos novos com mapa mínimos.")
                }
                if (metricas.casosSemMapa > 0) {
                    add("${metricas.casosSemMapa} análise(s) avaliada(s) ainda sem mapa de pontos cegos.")
                }
            }
        listaSeHouver("Avisos de amostra", avisosAmostra)
        add(BlocoRelatorio.Paragrafo("Origem do ciclo: ${if (metricas.ciclo.iniciadoPeloUsuario) "iniciado pelo usuário" else "automático de versão anterior"}.", secundario = true))
        add(BlocoRelatorio.Paragrafo("Relatório gerado localmente em ${formatarDataRelatorio(agora, zona)}. Este documento registra apenas o que o app mediu, sem enviar dados à IA.", secundario = true))
    }
