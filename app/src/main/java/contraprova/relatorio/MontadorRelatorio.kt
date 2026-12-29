package contraprova.relatorio

import contraprova.analise.AVISO_CONFIANCA
import contraprova.analise.Criterio
import contraprova.analise.OpcaoDecisao
import contraprova.analise.SessaoAnalise
import contraprova.analise.citacoesDaAnalise
import contraprova.analise.lacunaDaNota
import contraprova.analise.textoAjusteNota
import contraprova.analise.textoMudancaConfianca
import contraprova.caso.Caso
import contraprova.conversa.Autor
import contraprova.conversa.CriterioConversa
import contraprova.conversa.SessaoConversa
import contraprova.conversa.TipoComentario
import contraprova.conversa.formatarDetalheMonologo
import contraprova.conversa.formatarPalavras
import contraprova.conversa.formatarPausasLongas
import contraprova.conversa.lacunaDoCriterio
import contraprova.conversa.mensagensDoCriterio
import contraprova.conversa.resumoEntregaEfetivo
import contraprova.conversa.textoAjusteConversa
import contraprova.conversa.textoTentativaAssistida
import contraprova.conversa.vinculosConversa
import contraprova.progresso.AMOSTRA_MINIMA_CONTRAPROVA
import contraprova.progresso.AMOSTRA_MINIMA_RECORRENCIA
import contraprova.progresso.CATALOGO_PONTOS
import contraprova.progresso.MapaPontosCegos
import contraprova.progresso.MetricasCiclo
import contraprova.progresso.StatusMeta
import contraprova.progresso.resultadoDasMetas
import contraprova.progresso.textoPeriodo
import contraprova.progresso.textoSemana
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
 * Monta o relatório local de uma sessão de conversa avaliada.
 * Devolve nulo quando a sessão ainda não foi avaliada.
 * Nunca inclui a transcrição completa, ritmo/áudio, diário, credenciais ou identificadores de conta.
 */
fun montarRelatorioConversa(
    caso: Caso,
    sessao: SessaoConversa,
    criterios: List<CriterioConversa>,
    zona: ZoneId = ZoneId.systemDefault(),
    agora: Long = System.currentTimeMillis(),
): RelatorioCoaching? {
    val avaliacao = sessao.avaliacao ?: return null
    val dataSessao = formatarDataRelatorio(avaliacao.avaliadaEm, zona)
    val assistida = textoTentativaAssistida(sessao.dicasUsadas)
    val subtituloPartes =
        buildList {
            add("Data: $dataSessao")
            add("Rubrica de conversa (${criterios.size.coerceAtLeast(avaliacao.criterios.size)} critérios · 100 pontos)")
            assistida?.let { add(it) }
        }

    val vinculos = vinculosConversa(avaliacao)
    val mensagensPorId = sessao.mensagens.associateBy { it.id }

    // Seção 1: Resumo e pontuação
    val falasResumo =
        avaliacao.resumoMensagens
            .distinct()
            .mapNotNull { mensagensPorId[it] }
    val blocosResumo =
        buildList {
            add(BlocoRelatorio.CabecalhoSecao("Resumo e pontuação"))
            add(BlocoRelatorio.Paragrafo("Pontuação total: ${avaliacao.total}/100", destaque = true))
            assistida?.let {
                add(BlocoRelatorio.Paragrafo("Indicador de prática: $it.", secundario = true))
            }
            add(BlocoRelatorio.Paragrafo(avaliacao.resumo))
            if (falasResumo.isNotEmpty()) {
                add(
                    BlocoRelatorio.ListaItens(
                        titulo = "Falas que sustentam o resumo",
                        itens =
                            falasResumo.map { fala ->
                                val quem = if (fala.autor == Autor.GERENTE) "Você" else "Cliente"
                                "$quem: “${fala.texto}”"
                            },
                    ),
                )
            }
            add(
                BlocoRelatorio.Paragrafo(
                    "Desfecho: ${sessao.encerramento ?: "Encerrada por você"}",
                    secundario = true,
                ),
            )
        }

    // Seção 1b: Entrega da fala (resumo descritivo calculado localmente)
    val entrega = sessao.resumoEntregaEfetivo()
    val itensEntrega =
        buildList {
            add(
                "Equilíbrio de fala: Você ${entrega.percentualGerente}% (${formatarPalavras(entrega.palavrasGerente)}) · " +
                    "Cliente ${entrega.percentualCliente}% (${formatarPalavras(entrega.palavrasCliente)}). Meta equilibrada: 40–55% você.",
            )
            if (entrega.ritmoMedioPpm != null) {
                add("Ritmo médio: ${entrega.ritmoMedioPpm} ppm · ${formatarPausasLongas(entrega.pausasLongas)}.")
            } else {
                add("Ritmo médio: indisponível (requer ditado por voz com ritmo autorizado).")
            }
            if (entrega.totalVicios > 0) {
                val topTexto = entrega.topVicios.joinToString(", ") { "${it.termo} ×${it.ocorrencias}" }
                add("Vícios de linguagem: ${entrega.totalVicios} ($topTexto).")
            } else {
                add("Vícios de linguagem: nenhum detectado.")
            }
            entrega.maiorTurno?.let { maior ->
                if (maior.alertaMonologo) {
                    add("Alerta de monólogo: turno ${maior.indiceTurno} com ${formatarDetalheMonologo(maior)}.")
                } else {
                    add("Maior turno: turno ${maior.indiceTurno} com ${formatarDetalheMonologo(maior)} (dentro do limite).")
                }
            }
        }
    val blocosEntrega =
        listOf(
            BlocoRelatorio.CabecalhoSecao("Entrega da fala"),
            BlocoRelatorio.ListaItens(itens = itensEntrega),
        )

    // Seção 2: Critérios e falas citadas (nota sempre pareada com evidência)
    val blocosCriterios =
        buildList {
            add(BlocoRelatorio.CabecalhoSecao("Critérios e falas citadas"))
            avaliacao.criterios.forEach { nota ->
                val criterio = criterios.firstOrNull { it.id == nota.criterioId }
                val nome = criterio?.nome ?: nota.criterioId
                val maximo = criterio?.maximo ?: 0
                val lacuna = lacunaDoCriterio(nota, criterios)
                val citacoes =
                    mensagensDoCriterio(vinculos, nota.criterioId).mapNotNull { id ->
                        mensagensPorId[id]?.let { fala ->
                            val quem = if (fala.autor == Autor.GERENTE) "Você" else "Cliente"
                            "$quem: “${fala.texto}”"
                        }
                    }
                add(
                    BlocoRelatorio.BlocoCriterio(
                        nome = nome,
                        notaTexto = "${nota.nota}/$maximo",
                        justificativa = nota.justificativa,
                        ajusteApp = textoAjusteConversa(nota),
                        citacoes = citacoes,
                        detalhes =
                            listOf(
                                "O que ficou incerto" to lacuna.incerto,
                                "Por que importa" to lacuna.porqueImporta,
                                "Pergunta alternativa" to lacuna.perguntaAlternativa,
                            ),
                    ),
                )
            }
        }

    // Seção 3: Pontos fortes e reescritas (apenas falas do gerente citadas em comentários)
    val gerentePorId = sessao.mensagens.filter { it.autor == Autor.GERENTE }.associateBy { it.id }
    val pontosFortes =
        avaliacao.comentarios
            .filter { it.tipo == TipoComentario.PONTO_FORTE }
            .mapNotNull { comentario -> gerentePorId[comentario.mensagemId]?.let { it to comentario } }
    val melhorias =
        avaliacao.comentarios
            .filter { it.tipo == TipoComentario.PONTO_FRACO }
            .mapNotNull { comentario -> gerentePorId[comentario.mensagemId]?.let { it to comentario } }

    val blocosDestaques =
        buildList {
            add(BlocoRelatorio.CabecalhoSecao("Pontos fortes e reescritas"))
            if (pontosFortes.isEmpty() && melhorias.isEmpty()) {
                add(
                    BlocoRelatorio.Paragrafo(
                        "Nenhum destaque ou reescrita registrada para esta conversa.",
                        secundario = true,
                    ),
                )
            }
            pontosFortes.forEach { (fala, comentario) ->
                add(
                    BlocoRelatorio.BlocoDestaque(
                        titulo = "Ponto forte",
                        subtitulo = "“${fala.texto}”",
                        itens = listOf(comentario.texto),
                    ),
                )
            }
            melhorias.forEach { (fala, comentario) ->
                val itens =
                    buildList {
                        add(comentario.texto)
                        comentario.reescrita?.takeIf { it.isNotBlank() }?.let {
                            add("Reescrita sugerida: $it")
                        }
                    }
                add(
                    BlocoRelatorio.BlocoDestaque(
                        titulo = "O que melhorar",
                        subtitulo = "“${fala.texto}”",
                        itens = itens,
                    ),
                )
            }
        }

    // Seção 4: Procedência do modelo (opcional, desmarcada por padrão conforme mockup)
    val blocosProcedencia =
        montarBlocosProcedencia(
            modelo = sessao.modelo,
            versaoPrompt = sessao.versaoPrompt,
            casoReferenciaId = sessao.casoReferenciaId,
            dataGeracao = formatarDataRelatorio(agora, zona),
            extra =
                buildList {
                    add("Rubrica: conversa (6 critérios, máximo 100 pontos).")
                    if (sessao.tentativaDe != null) {
                        add("Tipo de execução: repetição a partir de replay comentado.")
                    }
                    if (sessao.dicasUsadas > 0) {
                        add("Assistência: ${textoTentativaAssistida(sessao.dicasUsadas)}.")
                    }
                },
        )

    val recomendacao =
        melhorias
            .firstOrNull()
            ?.second
            ?.reescrita
            ?.takeIf { it.isNotBlank() }
            ?: avaliacao.criterios.minByOrNull { it.nota }?.let { menor ->
                "Foco sugerido: ${lacunaDoCriterio(menor, criterios).perguntaAlternativa}"
            }

    return RelatorioCoaching(
        tipo = TipoRelatorio.SESSAO_CONVERSA,
        tituloDocumento = "Contraprova · Relatório de Sessão",
        tituloPrincipal = caso.empresa.nomeFantasia,
        subtitulo = subtituloPartes.joinToString(" · "),
        pontuacaoDestaque = "${avaliacao.total}/100",
        resumoCurto = avaliacao.resumo,
        recomendacaoCurta = recomendacao,
        nomeArquivoSugerido = sanitizarNomeArquivo("conversa", caso.empresa.nomeFantasia, avaliacao.avaliadaEm, zona),
        secoes =
            listOf(
                SecaoRelatorio(
                    id = SecoesRelatorio.RESUMO_PONTUACAO,
                    titulo = "Resumo e pontuação (${avaliacao.total}/100)",
                    incluidaPorPadrao = true,
                    blocos = blocosResumo,
                ),
                SecaoRelatorio(
                    id = SecoesRelatorio.ENTREGA_FALA,
                    titulo = "Entrega da fala",
                    incluidaPorPadrao = true,
                    blocos = blocosEntrega,
                ),
                SecaoRelatorio(
                    id = SecoesRelatorio.CRITERIOS_EVIDENCIAS,
                    titulo = "Critérios e falas citadas",
                    incluidaPorPadrao = true,
                    blocos = blocosCriterios,
                ),
                SecaoRelatorio(
                    id = SecoesRelatorio.PONTOS_FORTES_REESCRITAS,
                    titulo = "Pontos fortes e reescritas",
                    incluidaPorPadrao = true,
                    blocos = blocosDestaques,
                ),
                SecaoRelatorio(
                    id = SecoesRelatorio.PROCEDENCIA_MODELO,
                    titulo = "Notas de procedência do modelo",
                    incluidaPorPadrao = false,
                    blocos = blocosProcedencia,
                ),
            ),
        geradoEm = agora,
    )
}

/**
 * Monta o relatório local de uma sessão de análise de crédito avaliada.
 * Devolve nulo quando a sessão ainda não possui avaliação.
 * Nunca inclui diário, perguntas/notas não citadas em bloco bruto, credenciais ou identificadores de conta.
 */
fun montarRelatorioAnalise(
    caso: Caso,
    sessao: SessaoAnalise,
    mapaPontosCegos: MapaPontosCegos? = null,
    zona: ZoneId = ZoneId.systemDefault(),
    agora: Long = System.currentTimeMillis(),
): RelatorioCoaching? {
    val avaliacao = sessao.avaliacao ?: return null
    val dataSessao = formatarDataRelatorio(avaliacao.avaliadaEm, zona)
    val subtitulo =
        "Data: $dataSessao · Rubrica D8 (${Criterio.entries.size} critérios · 100 pontos)"

    val textoConfianca = textoMudancaConfianca(sessao.confiancaAntes, sessao.confiancaDepois)
    val decisaoRotulo = rotuloOpcaoDecisao(sessao.decisao.opcao)

    // Seção 1: Resumo e pontuação
    val blocosResumo =
        buildList {
            add(BlocoRelatorio.CabecalhoSecao("Resumo e pontuação"))
            add(BlocoRelatorio.Paragrafo("Pontuação total: ${avaliacao.total}/100", destaque = true))
            decisaoRotulo?.let {
                add(BlocoRelatorio.Paragrafo("Decisão registrada: $it."))
            }
            add(BlocoRelatorio.Paragrafo(textoConfianca))
            add(BlocoRelatorio.Paragrafo(AVISO_CONFIANCA, secundario = true))
        }

    // Seção 2: Critérios e citações (nota sempre pareada com evidência)
    val citacoes = citacoesDaAnalise(sessao)
    val blocosCriterios =
        buildList {
            add(BlocoRelatorio.CabecalhoSecao("Critérios e citações"))
            avaliacao.criterios.forEach { nota ->
                val lacuna = lacunaDaNota(nota)
                val alvos =
                    citacoes
                        .filter { it.criterio == nota.criterio }
                        .map { it.alvo }
                        .distinctBy { it.id }
                val linhasEvidencia =
                    buildList {
                        add("Evidência citada: “${nota.evidencia}”")
                        alvos.forEach { alvo ->
                            if (alvo.texto.trim() != nota.evidencia.trim()) {
                                add("${alvo.rotulo}: “${alvo.texto}”")
                            }
                        }
                    }
                add(
                    BlocoRelatorio.BlocoCriterio(
                        nome = nota.criterio.rotulo,
                        notaTexto = "${nota.pontos}/${nota.criterio.maximo}",
                        justificativa = nota.comentario,
                        ajusteApp = textoAjusteNota(nota),
                        citacoes = linhasEvidencia,
                        detalhes =
                            listOf(
                                "O que ficou incerto" to lacuna.incerto,
                                "Por que importa" to lacuna.porqueImporta,
                                "Pergunta alternativa" to lacuna.perguntaAlternativa,
                            ),
                    ),
                )
            }
        }

    // Seção 3: Pontos cegos e desfechos
    val blocosPontosCegos =
        buildList {
            add(BlocoRelatorio.CabecalhoSecao("Pontos cegos e desfechos"))
            if (mapaPontosCegos != null) {
                val esquecidosTexto =
                    mapaPontosCegos.esquecidosAplicaveis().map { id ->
                        CATALOGO_PONTOS.firstOrNull { it.id == id }?.texto ?: id
                    }
                if (esquecidosTexto.isNotEmpty()) {
                    add(
                        BlocoRelatorio.ListaItens(
                            titulo = "Pontos cegos identificados (${esquecidosTexto.size})",
                            itens = esquecidosTexto,
                        ),
                    )
                } else {
                    add(
                        BlocoRelatorio.Paragrafo(
                            "Nenhum ponto cego aplicável ficou sem cobertura no mapa desta análise.",
                            secundario = true,
                        ),
                    )
                }
                if (mapaPontosCegos.riscosDoCaso.isNotEmpty()) {
                    add(
                        BlocoRelatorio.ListaItens(
                            titulo = "Riscos próprios do caso",
                            itens = mapaPontosCegos.riscosDoCaso,
                        ),
                    )
                }
            } else {
                add(
                    BlocoRelatorio.Paragrafo(
                        "Mapa de pontos cegos ainda não foi gerado localmente para esta análise.",
                        secundario = true,
                    ),
                )
            }
            if (avaliacao.observado.isNotEmpty()) {
                add(BlocoRelatorio.ListaItens(titulo = "Observado", itens = avaliacao.observado))
            }
            if (avaliacao.inferencia.isNotEmpty()) {
                add(BlocoRelatorio.ListaItens(titulo = "Inferência", itens = avaliacao.inferencia))
            }
            if (avaliacao.desconhecido.isNotEmpty()) {
                add(BlocoRelatorio.ListaItens(titulo = "Desconhecido", itens = avaliacao.desconhecido))
            }
            if (avaliacao.desfechosAlternativos.isNotEmpty()) {
                add(
                    BlocoRelatorio.ListaItens(
                        titulo = "Outros desfechos possíveis",
                        itens = avaliacao.desfechosAlternativos,
                    ),
                )
            }
        }

    // Seção 4: Procedência do modelo
    val blocosProcedencia =
        montarBlocosProcedencia(
            modelo = sessao.modelo,
            versaoPrompt = sessao.versaoPrompt,
            casoReferenciaId = sessao.casoReferenciaId,
            dataGeracao = formatarDataRelatorio(agora, zona),
            extra = listOf("Rubrica: D8 de análise de crédito (5 critérios, máximo 100 pontos)."),
        )

    val resumoCurto =
        avaliacao.observado.firstOrNull()
            ?: textoConfianca
    val recomendacaoCurta =
        avaliacao.desconhecido.firstOrNull()?.let { "Ponto em aberto: $it" }
            ?: avaliacao.criterios.minByOrNull { it.pontos }?.let { menor ->
                "Foco sugerido: ${lacunaDaNota(menor).perguntaAlternativa}"
            }

    return RelatorioCoaching(
        tipo = TipoRelatorio.SESSAO_ANALISE,
        tituloDocumento = "Contraprova · Relatório de Análise",
        tituloPrincipal = caso.empresa.nomeFantasia,
        subtitulo = subtitulo,
        pontuacaoDestaque = "${avaliacao.total}/100",
        resumoCurto = resumoCurto,
        recomendacaoCurta = recomendacaoCurta,
        nomeArquivoSugerido = sanitizarNomeArquivo("analise", caso.empresa.nomeFantasia, avaliacao.avaliadaEm, zona),
        secoes =
            listOf(
                SecaoRelatorio(
                    id = SecoesRelatorio.RESUMO_PONTUACAO,
                    titulo = "Resumo e pontuação (${avaliacao.total}/100)",
                    incluidaPorPadrao = true,
                    blocos = blocosResumo,
                ),
                SecaoRelatorio(
                    id = SecoesRelatorio.CRITERIOS_EVIDENCIAS,
                    titulo = "Critérios e citações",
                    incluidaPorPadrao = true,
                    blocos = blocosCriterios,
                ),
                SecaoRelatorio(
                    id = SecoesRelatorio.PONTOS_CEGOS,
                    titulo = "Pontos cegos",
                    incluidaPorPadrao = true,
                    blocos = blocosPontosCegos,
                ),
                SecaoRelatorio(
                    id = SecoesRelatorio.PROCEDENCIA_MODELO,
                    titulo = "Notas de procedência do modelo",
                    incluidaPorPadrao = false,
                    blocos = blocosProcedencia,
                ),
            ),
        geradoEm = agora,
    )
}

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

    // Seção 1: Metas e denominadores
    val blocosMetas =
        buildList {
            add(BlocoRelatorio.CabecalhoSecao("Metas do ciclo e denominadores"))
            add(
                BlocoRelatorio.Paragrafo(
                    "Situação: $situacao · Metas atingidas: $atingidas de ${metas.size}.",
                    destaque = true,
                ),
            )
            if (totalSessoes == 0) {
                add(
                    BlocoRelatorio.Paragrafo(
                        "Nenhuma sessão avaliada neste período até o momento. Conclua análises ou conversas de 10 a 20 minutos ativos para preencher o ciclo.",
                        secundario = true,
                    ),
                )
            }
            metas.forEach { meta ->
                add(
                    BlocoRelatorio.BlocoMeta(
                        nome = meta.nome,
                        status = meta.status.rotulo,
                        detalhe = meta.detalhe,
                    ),
                )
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

    // Seção 2: Semana a semana
    val blocosSemanas =
        buildList {
            add(BlocoRelatorio.CabecalhoSecao("Semana a semana"))
            metricas.semanas.forEach { semana ->
                val periodoSemana =
                    "${formatarDataRelatorio(semana.inicioMs, zona)} a ${formatarDataRelatorio(semana.fimMs - 1, zona)}"
                val texto = textoSemana(semana, agora)
                val avisoSemDados =
                    if (agora >= semana.inicioMs && semana.sessoesAvaliadas == 0) {
                        "Intervalo sem sessões avaliadas."
                    } else {
                        null
                    }
                add(
                    BlocoRelatorio.BlocoDestaque(
                        titulo = "Semana ${semana.numero} ($periodoSemana)",
                        subtitulo = avisoSemDados,
                        itens = listOf(texto),
                    ),
                )
            }
        }

    // Seção 3: Pontos cegos recorrentes
    val r = metricas.recorrencia
    val blocosRecorrentes =
        buildList {
            add(BlocoRelatorio.CabecalhoSecao("Pontos cegos recorrentes"))
            if (r.recorrentesSemana4.isNotEmpty()) {
                add(
                    BlocoRelatorio.ListaItens(
                        titulo = "Recorrentes na semana 4 (${r.recorrentesSemana4.size})",
                        itens = r.recorrentesSemana4.map { it.texto },
                    ),
                )
            } else {
                add(
                    BlocoRelatorio.Paragrafo(
                        "Nenhum ponto cego recorrente na semana 4.",
                        secundario = true,
                    ),
                )
            }
            if (r.recorrentesSemana1.isNotEmpty()) {
                add(
                    BlocoRelatorio.ListaItens(
                        titulo = "Referência da semana 1 (${r.recorrentesSemana1.size})",
                        itens = r.recorrentesSemana1.map { it.texto },
                    ),
                )
            }
            add(
                BlocoRelatorio.Paragrafo(
                    "Amostra de casos novos com mapa: ${r.casosNovosAteSemana1} na semana 1 e ${r.casosNovosAteSemana4} até a semana 4 (mínimo $AMOSTRA_MINIMA_RECORRENCIA para comparar).",
                    secundario = true,
                ),
            )
        }

    // Seção 4: Notas de amostra e método
    val blocosMetodo =
        buildList {
            add(BlocoRelatorio.CabecalhoSecao("Notas de amostra e método"))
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
            if (avisosAmostra.isNotEmpty()) {
                add(BlocoRelatorio.ListaItens(titulo = "Avisos de amostra", itens = avisosAmostra))
            }
            add(
                BlocoRelatorio.Paragrafo(
                    "Origem do ciclo: ${if (metricas.ciclo.iniciadoPeloUsuario) "iniciado pelo usuário" else "automático de versão anterior"}.",
                    secundario = true,
                ),
            )
            add(
                BlocoRelatorio.Paragrafo(
                    "Relatório gerado localmente em ${formatarDataRelatorio(agora, zona)}. Este documento registra apenas o que o app mediu, sem enviar dados à IA.",
                    secundario = true,
                ),
            )
        }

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
                    blocos = blocosMetas,
                ),
                SecaoRelatorio(
                    id = SecoesRelatorio.CICLO_SEMANAS,
                    titulo = "Semana a semana (${metricas.semanas.size} semanas)",
                    incluidaPorPadrao = true,
                    blocos = blocosSemanas,
                ),
                SecaoRelatorio(
                    id = SecoesRelatorio.CICLO_RECORRENTES,
                    titulo = "Pontos cegos recorrentes",
                    incluidaPorPadrao = true,
                    blocos = blocosRecorrentes,
                ),
                SecaoRelatorio(
                    id = SecoesRelatorio.CICLO_NOTAS_METODO,
                    titulo = "Notas de amostra e método",
                    incluidaPorPadrao = false,
                    blocos = blocosMetodo,
                ),
            ),
        geradoEm = agora,
    )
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

private fun montarBlocosProcedencia(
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

private fun rotuloOpcaoDecisao(opcao: OpcaoDecisao?): String? =
    when (opcao) {
        OpcaoDecisao.APROVAR -> "Aprovar"
        OpcaoDecisao.APROVAR_COM_CONDICOES -> "Aprovar com condições"
        OpcaoDecisao.NEGAR -> "Negar"
        OpcaoDecisao.PEDIR_MAIS_INFORMACOES -> "Pedir mais informações"
        null -> null
    }
