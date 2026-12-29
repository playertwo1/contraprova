package contraprova.relatorio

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
import java.time.ZoneId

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
