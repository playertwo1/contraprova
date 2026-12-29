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
import contraprova.progresso.CATALOGO_PONTOS
import contraprova.progresso.MapaPontosCegos
import java.time.ZoneId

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
    val subtitulo = "Data: $dataSessao · Rubrica D8 (${Criterio.entries.size} critérios · 100 pontos)"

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

private fun rotuloOpcaoDecisao(opcao: OpcaoDecisao?): String? =
    when (opcao) {
        OpcaoDecisao.APROVAR -> "Aprovar"
        OpcaoDecisao.APROVAR_COM_CONDICOES -> "Aprovar com condições"
        OpcaoDecisao.NEGAR -> "Negar"
        OpcaoDecisao.PEDIR_MAIS_INFORMACOES -> "Pedir mais informações"
        null -> null
    }
