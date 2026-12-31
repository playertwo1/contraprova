package contraprova.relatorio

import contraprova.caso.Caso
import contraprova.conversa.Autor
import contraprova.conversa.AvaliacaoConversa
import contraprova.conversa.ComentarioReplay
import contraprova.conversa.CriterioConversa
import contraprova.conversa.Mensagem
import contraprova.conversa.SessaoConversa
import contraprova.conversa.TipoComentario
import contraprova.conversa.TipoEncerramento
import contraprova.conversa.clienteElenco
import contraprova.conversa.formatarDetalheMonologo
import contraprova.conversa.formatarPalavras
import contraprova.conversa.formatarPausasLongas
import contraprova.conversa.lacunaDoCriterio
import contraprova.conversa.mensagensDoCriterio
import contraprova.conversa.resumoEntregaEfetivo
import contraprova.conversa.rotuloRegua
import contraprova.conversa.rubrica
import contraprova.conversa.situacaoEncontro
import contraprova.conversa.textoAjusteConversa
import contraprova.conversa.textoTentativaAssistida
import contraprova.conversa.vinculosConversa
import java.time.ZoneId

/**
 * Monta o relatório local de uma sessão de conversa avaliada ou encontro sem caso.
 * Devolve nulo quando a sessão ainda não foi avaliada.
 * Nunca inclui a transcrição completa, ritmo/áudio, diário, credenciais ou identificadores de conta.
 */
fun montarRelatorioConversa(
    caso: Caso?,
    sessao: SessaoConversa,
    criterios: List<CriterioConversa> = sessao.rubrica().criterios,
    zona: ZoneId = ZoneId.systemDefault(),
    agora: Long = System.currentTimeMillis(),
): RelatorioCoaching? {
    val avaliacao = sessao.avaliacao ?: return null
    val rubrica = sessao.rubrica()
    val dataSessao = formatarDataRelatorio(avaliacao.avaliadaEm, zona)
    val assistida = textoTentativaAssistida(sessao.dicasUsadas)
    val textoRegua = rotuloRegua(avaliacao)
    val clienteNome =
        sessao.clienteId
            ?.let(::clienteElenco)
            ?.persona
            ?.nome
            ?: sessao.persona?.nome?.takeIf(String::isNotBlank)
            ?: caso?.empresa?.nomeFantasia?.takeIf(String::isNotBlank)
            ?: "Cliente"
    val situacaoNome = situacaoEncontro(sessao.situacaoId)?.nome
    val tituloPrincipal =
        if (sessao.ehEncontro) {
            clienteNome
        } else {
            caso?.empresa?.nomeFantasia?.takeIf(String::isNotBlank) ?: clienteNome
        }
    val subtituloPartes =
        buildList {
            if (sessao.ehEncontro) {
                add(if (situacaoNome != null) "Encontro · $situacaoNome" else "Encontro")
            }
            add("Data: $dataSessao")
            add(textoRegua)
            assistida?.let { add(it) }
        }

    val mensagensPorId = sessao.mensagens.associateBy { it.id }
    val gerentePorId = sessao.mensagens.filter { it.autor == Autor.GERENTE }.associateBy { it.id }
    val melhorias =
        avaliacao.comentarios
            .filter { it.tipo == TipoComentario.PONTO_FRACO }
            .mapNotNull { comentario -> gerentePorId[comentario.mensagemId]?.let { it to comentario } }

    val blocosResumo = blocosResumoConversa(sessao, avaliacao, assistida, mensagensPorId, textoRegua)
    val blocosEntrega = blocosEntregaConversa(sessao)
    val blocosCriterios = blocosCriteriosConversa(avaliacao, criterios, rubrica.criterioEtica, mensagensPorId)
    val blocosDestaques = blocosDestaquesConversa(avaliacao, gerentePorId, melhorias)
    val blocosProcedencia =
        montarBlocosProcedencia(
            modelo = sessao.modelo,
            versaoPrompt = sessao.versaoPrompt,
            casoReferenciaId = sessao.casoReferenciaId,
            dataGeracao = formatarDataRelatorio(agora, zona),
            extra =
                buildList {
                    add("$textoRegua (${criterios.size.coerceAtLeast(avaliacao.criterios.size)} critérios, máximo 100 pontos).")
                    if (sessao.ehEncontro) {
                        add("Origem: encontro com cliente do elenco.")
                        situacaoNome?.let { add("Situação: $it.") }
                    }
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
        tituloPrincipal = tituloPrincipal,
        subtitulo = subtituloPartes.joinToString(" · "),
        pontuacaoDestaque = "${avaliacao.total}/100",
        resumoCurto = avaliacao.resumo,
        recomendacaoCurta = recomendacao,
        nomeArquivoSugerido =
            sanitizarNomeArquivo(
                if (sessao.ehEncontro) "encontro" else "conversa",
                tituloPrincipal,
                avaliacao.avaliadaEm,
                zona,
            ),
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

private fun Mensagem.formatarFalaCitada(): String {
    val quem = if (autor == Autor.GERENTE) "Você" else "Cliente"
    return "$quem: “$texto”"
}

private fun blocosResumoConversa(
    sessao: SessaoConversa,
    avaliacao: AvaliacaoConversa,
    assistida: String?,
    mensagensPorId: Map<String, Mensagem>,
    textoRegua: String,
): List<BlocoRelatorio> {
    val falasResumo =
        avaliacao.resumoMensagens
            .distinct()
            .mapNotNull { mensagensPorId[it] }
    return buildList {
        add(BlocoRelatorio.CabecalhoSecao("Resumo e pontuação"))
        add(BlocoRelatorio.Paragrafo("Pontuação total: ${avaliacao.total}/100", destaque = true))
        add(BlocoRelatorio.Paragrafo(textoRegua, secundario = true))
        if (sessao.tipoEncerramento == TipoEncerramento.DESISTENCIA && !sessao.encerramentoMensagemId.isNullOrBlank()) {
            val fala = mensagensPorId[sessao.encerramentoMensagemId]?.texto ?: sessao.encerramentoMensagemId
            add(BlocoRelatorio.Paragrafo("O cliente desistiu depois desta fala: \"$fala\""))
        }
        // Avaliação antiga não julgou a missão: sem resultado, o PDF não afirma nenhum, como na tela.
        val missaoCumprida = avaliacao.missaoCumprida
        if (sessao.ehEncontro && missaoCumprida != null) {
            val statusMissao = if (missaoCumprida) "Missão cumprida" else "Missão em aberto"
            val detalhesMissao = listOfNotNull(avaliacao.justificativaMissao?.takeIf(String::isNotBlank))
            add(
                BlocoRelatorio.BlocoDestaque(
                    titulo = "Missão",
                    subtitulo = statusMissao,
                    itens = detalhesMissao,
                ),
            )
        }
        assistida?.let {
            add(BlocoRelatorio.Paragrafo("Indicador de prática: $it.", secundario = true))
        }
        add(BlocoRelatorio.Paragrafo(avaliacao.resumo))
        listaSeHouver("Falas que sustentam o resumo", falasResumo.map { it.formatarFalaCitada() })
        add(BlocoRelatorio.Paragrafo("Desfecho: ${sessao.encerramento ?: "Encerrada por você"}", secundario = true))
    }
}

private fun blocosEntregaConversa(sessao: SessaoConversa): List<BlocoRelatorio> {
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
    return listOf(
        BlocoRelatorio.CabecalhoSecao("Entrega da fala"),
        BlocoRelatorio.ListaItens(itens = itensEntrega),
    )
}

private fun blocosCriteriosConversa(
    avaliacao: AvaliacaoConversa,
    criterios: List<CriterioConversa>,
    criterioEticaId: String,
    mensagensPorId: Map<String, Mensagem>,
): List<BlocoRelatorio> {
    val vinculos = vinculosConversa(avaliacao)
    return buildList {
        add(BlocoRelatorio.CabecalhoSecao("Critérios e falas citadas"))
        avaliacao.criterios.forEach { nota ->
            val criterio = criterios.firstOrNull { it.id == nota.criterioId }
            val nome = criterio?.nome ?: nota.criterioId
            val maximo = criterio?.maximo ?: 0
            val lacuna = lacunaDoCriterio(nota, criterios)
            val citacoes =
                mensagensDoCriterio(vinculos, nota.criterioId).mapNotNull { id ->
                    mensagensPorId[id]?.formatarFalaCitada()
                }
            val detalhes =
                buildList {
                    if (nota.criterioId == criterioEticaId) {
                        avaliacao.armadilhas.forEach { armadilha ->
                            val fala = mensagensPorId[armadilha.mensagemId]?.texto ?: armadilha.mensagemId
                            add("Armadilha ética" to "Você caiu nesta armadilha: ${armadilha.armadilha}. \"$fala\"")
                        }
                    }
                    add("O que ficou incerto" to lacuna.incerto)
                    add("Por que importa" to lacuna.porqueImporta)
                    add("Pergunta alternativa" to lacuna.perguntaAlternativa)
                }
            add(
                BlocoRelatorio.BlocoCriterio(
                    nome = nome,
                    notaTexto = "${nota.nota}/$maximo",
                    justificativa = nota.justificativa,
                    ajusteApp = textoAjusteConversa(nota),
                    citacoes = citacoes,
                    detalhes = detalhes,
                ),
            )
        }
    }
}

private fun blocosDestaquesConversa(
    avaliacao: AvaliacaoConversa,
    gerentePorId: Map<String, Mensagem>,
    melhorias: List<Pair<Mensagem, ComentarioReplay>>,
): List<BlocoRelatorio> {
    val pontosFortes =
        avaliacao.comentarios
            .filter { it.tipo == TipoComentario.PONTO_FORTE }
            .mapNotNull { comentario -> gerentePorId[comentario.mensagemId]?.let { it to comentario } }
    return buildList {
        add(BlocoRelatorio.CabecalhoSecao("Pontos fortes e reescritas"))
        if (pontosFortes.isEmpty() && melhorias.isEmpty()) {
            add(BlocoRelatorio.Paragrafo("Nenhum destaque ou reescrita registrada para esta conversa.", secundario = true))
        }
        pontosFortes.forEach { (fala, comentario) ->
            add(BlocoRelatorio.BlocoDestaque(titulo = "Ponto forte", subtitulo = "“${fala.texto}”", itens = listOf(comentario.texto)))
        }
        melhorias.forEach { (fala, comentario) ->
            val itens =
                buildList {
                    add(comentario.texto)
                    comentario.reescrita?.takeIf { it.isNotBlank() }?.let {
                        add("Reescrita sugerida: $it")
                    }
                }
            add(BlocoRelatorio.BlocoDestaque(titulo = "O que melhorar", subtitulo = "“${fala.texto}”", itens = itens))
        }
    }
}
