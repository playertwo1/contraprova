package contraprova.analise

import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.Animatable
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import contraprova.calibracao.AVISO_NOTA_NAO_GUARDADA
import contraprova.calibracao.BlocoComparacaoAutor
import contraprova.calibracao.BlocoOpiniaoIa
import contraprova.calibracao.FICHA_ANALISE
import contraprova.calibracao.FichaCega
import contraprova.calibracao.NotaAutor
import contraprova.calibracao.OpiniaoIa
import contraprova.calibracao.PERGUNTAS_IA_ANALISE
import contraprova.calibracao.TrechoReleitura
import contraprova.calibracao.comparacaoComAutor
import contraprova.caso.Caso
import contraprova.progresso.MapaPontosCegos
import contraprova.relatorio.FolhaExportarRelatorio
import contraprova.relatorio.RelatorioCoaching
import contraprova.relatorio.montarRelatorioAnalise
import contraprova.ui.Apoio
import contraprova.ui.BlocoLacunaResultado
import contraprova.ui.BlocoTinta
import contraprova.ui.Botao
import contraprova.ui.BotaoContorno
import contraprova.ui.BotaoExportarRelatorio
import contraprova.ui.BotaoIcone
import contraprova.ui.BotaoTexto
import contraprova.ui.CabecalhoCriterioResultado
import contraprova.ui.CartaoAncoradoResultado
import contraprova.ui.CartaoItemCitadoResultado
import contraprova.ui.Deslizante
import contraprova.ui.Escala
import contraprova.ui.EsperaCancelavel
import contraprova.ui.Fio
import contraprova.ui.IconesContraprova
import contraprova.ui.LocalAnimacoes
import contraprova.ui.LocalTintas
import contraprova.ui.MARGEM_TELA
import contraprova.ui.Molas
import contraprova.ui.PainelErroIa
import contraprova.ui.ParDeBotoes
import contraprova.ui.Secao
import contraprova.ui.Tela
import contraprova.ui.TopoTela
import contraprova.ui.VinculoCriterioResultado
import contraprova.ui.archivo
import contraprova.ui.formatarAjusteNota
import contraprova.ui.larguraDaConfianca
import contraprova.ui.ouDireto
import contraprova.ui.pesoDaConfianca
import contraprova.ui.rememberEstadoAncorasResultado
import contraprova.ui.riscoALapis

@Composable
fun TelaResultado(
    caso: Caso,
    sessao: SessaoAnalise,
    avaliador: Avaliador,
    onSessao: (SessaoAnalise) -> Unit,
    onConcluir: () -> Unit,
    onDossie: () -> Unit,
    somenteLeitura: Boolean = false,
    onMapaPontosCegos: () -> Unit = {},
    onSecundaria: (() -> Unit)? = null,
    carregarMapaPontosCegos: (suspend (SessaoAnalise) -> MapaPontosCegos?)? = null,
    notaAntesDaIa: Boolean = false,
    modeloAvaliador: String? = null,
    modelo: AnaliseViewModel,
) {
    val tintas = LocalTintas.current
    val estadoAncoras = rememberEstadoAncorasResultado(sessao.id)
    var exibindoDetalhes by rememberSaveable(sessao.id) { mutableStateOf(false) }
    var exibirFolhaExportacao by rememberSaveable(sessao.id) { mutableStateOf(false) }
    var relatorioExportacao by remember(sessao.id) { mutableStateOf<RelatorioCoaching?>(null) }

    val estadoAnalise by modelo.estado.collectAsState()
    val avaliacao = estadoAnalise.sessao.avaliacao ?: sessao.avaliacao
    val carregando = estadoAnalise.carregandoAvaliacao
    val erro = estadoAnalise.erroAvaliacao

    fun avaliar() = modelo.avaliarAnalise(caso, avaliador)

    LaunchedEffect(sessao.id, avaliacao, somenteLeitura) {
        if (!somenteLeitura && avaliacao == null && erro == null && !carregando) avaliar()
    }

    LaunchedEffect(exibirFolhaExportacao, sessao.id, avaliacao) {
        if (!exibirFolhaExportacao) {
            relatorioExportacao = null
            return@LaunchedEffect
        }
        val avaliacaoAtual = avaliacao ?: return@LaunchedEffect
        val sessaoAtual = sessao.copy(avaliacao = avaliacaoAtual)
        val mapa = runCatching { carregarMapaPontosCegos?.invoke(sessaoAtual) }.getOrNull()
        relatorioExportacao = montarRelatorioAnalise(caso, sessaoAtual, mapa)
    }

    fun voltarOuCancelar() {
        when {
            exibindoDetalhes -> exibindoDetalhes = false
            resolverVoltarAnalise(sessao.etapa, folhaAberta = false, iaAtiva = carregando) == AcaoVoltarAnalise.CANCELAR_IA ->
                modelo.cancelarAvaliacao()
            else -> onDossie()
        }
    }
    BackHandler(onBack = ::voltarOuCancelar)

    // Só entra na ficha quem ainda não viu a nota: ao reabrir uma análise já avaliada, ela não aparece.
    // A pendência fica na sessão para que sair e voltar não revele a nota.
    val sessaoAtualizada = estadoAnalise.sessao
    val abreFicha = rememberSaveable(sessao.id) { notaAntesDaIa && !somenteLeitura && avaliacao == null && sessao.calibracao == null }
    var fichaPulada by rememberSaveable(sessao.id) { mutableStateOf(false) }
    var avisoNota by remember(sessao.id) { mutableStateOf<String?>(null) }
    val faltaNota = sessaoAtualizada.calibracao == null && (abreFicha || sessaoAtualizada.fichaPendente)
    val fichaAberta = !somenteLeitura && !fichaPulada && faltaNota
    LaunchedEffect(sessao.id) {
        if (fichaAberta && !sessaoAtualizada.fichaPendente) {
            modelo.atualizar(
                modelo.estado.value.sessao
                    .copy(fichaPendente = true),
            )
        }
    }
    if (fichaAberta) {
        FichaCega(
            chave = sessao.id,
            subtitulo = caso.empresa.nomeFantasia,
            criterios = FICHA_ANALISE,
            releitura = trechosParaReler(sessao),
            onSalvar = { notas, comentario ->
                val nota = NotaAutor(notas, comentario, System.currentTimeMillis(), AvaliadorIa.VERSAO_PROMPT, modeloAvaliador)
                avisoNota = null
                // Só publica calibracao e limpa fichaPendente depois que a gravação confirmar.
                modelo.salvarConfirmado({ avisoNota = AVISO_NOTA_NAO_GUARDADA }) {
                    it.copy(calibracao = nota, fichaPendente = false)
                }
            },
            onPular = {
                fichaPulada = true
                modelo.atualizar(
                    modelo.estado.value.sessao
                        .copy(fichaPendente = false),
                )
            },
            onVoltar = onDossie,
            aviso = avisoNota,
        )
        return
    }

    val a = avaliacao
    if (exibindoDetalhes && a != null) {
        val citacoes = remember(sessao, a) { citacoesDaAnalise(sessao.copy(avaliacao = a)) }
        val citados = remember(citacoes) { citacoes.map { it.alvo }.distinctBy { it.id } }
        Tela(
            cor = tintas.papel,
            corTopo = tintas.papel,
            corRodape = tintas.papel,
            topo = {
                TopoTela(
                    titulo = "O que a nota leu",
                    onVoltar = { exibindoDetalhes = false },
                    acoes = {
                        BotaoIcone(IconesContraprova.Exportar, "Exportar relatório", { exibirFolhaExportacao = true })
                    },
                )
            },
            rodape = {
                Botao(onClick = onMapaPontosCegos, modifier = Modifier.fillMaxWidth()) {
                    Text("Ver pontos cegos")
                }
            },
        ) {
            BlocoTinta(cor = tintas.fato) {
                Secao("Observado")
                if (a.observado.isEmpty()) {
                    Text("Sem itens registrados.", style = Escala.corpo)
                } else {
                    a.observado.forEach { Text(it, style = Escala.corpo) }
                }
            }
            BlocoTinta(cor = tintas.azul) {
                Secao("Você inferiu")
                if (a.inferencia.isEmpty()) {
                    Text("Sem itens registrados.", style = Escala.corpo)
                } else {
                    a.inferencia.forEach { Text(it, style = Escala.corpo) }
                }
            }
            BlocoTinta(cor = tintas.papel) {
                Secao("Ninguém sabe ainda")
                if (a.desconhecido.isEmpty()) {
                    Text("Sem itens registrados.", style = Escala.corpo)
                } else {
                    a.desconhecido.forEach { Text(it, style = Escala.corpo) }
                }
            }
            Fio()
            Column(
                Modifier.fillMaxWidth().padding(horizontal = MARGEM_TELA, vertical = 18.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Text(
                    "Também dava para defender",
                    Modifier.semantics { heading() },
                    style = Escala.titulo2,
                )
                if (a.desfechosAlternativos.isEmpty()) {
                    Apoio("Sem itens registrados.")
                } else {
                    a.desfechosAlternativos.forEachIndexed { idx, texto ->
                        if (idx > 0) Fio()
                        Text(texto, style = Escala.corpo)
                    }
                }
            }
            if (a.criterios.isNotEmpty() || citados.isNotEmpty()) {
                Fio()
                Column(
                    Modifier.fillMaxWidth().padding(horizontal = MARGEM_TELA, vertical = 18.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp),
                ) {
                    if (a.criterios.isNotEmpty()) {
                        Text(
                            "Critérios",
                            Modifier.semantics { heading() },
                            style = Escala.titulo2,
                        )
                        a.criterios.forEach { n ->
                            val lacuna = lacunaDaNota(n)
                            val alvos = citacoes.filter { it.criterio == n.criterio }.map { it.alvo }.distinctBy { it.id }
                            CartaoAncoradoResultado("criterio:${n.criterio.name}", estadoAncoras) {
                                CabecalhoCriterioResultado(n.criterio.rotulo, n.pontos, n.criterio.maximo)
                                Apoio("“${n.evidencia}”")
                                Text(n.comentario)
                                textoAjusteNota(n)?.let { Apoio(it) }
                                BlocoLacunaResultado(lacuna.incerto, lacuna.porqueImporta, lacuna.perguntaAlternativa)
                                alvos.forEach { alvo ->
                                    BotaoTexto({ estadoAncoras.irPara(alvo.id) }) { Text("Ver ${alvo.rotulo.lowercase()}") }
                                }
                            }
                        }
                    }
                    if (citados.isNotEmpty()) {
                        Text(
                            "O que a nota citou",
                            Modifier.semantics { heading() },
                            style = Escala.titulo3,
                        )
                        citados.forEach { alvo ->
                            CartaoItemCitadoResultado(
                                id = alvo.id,
                                rotulo = alvo.rotulo,
                                texto = alvo.texto,
                                criteriosVinculados =
                                    criteriosDoAlvo(citacoes, alvo.id).map {
                                        VinculoCriterioResultado("criterio:${it.name}", it.rotulo)
                                    },
                                estadoAncoras = estadoAncoras,
                            )
                        }
                    }
                    BotaoExportarRelatorio(onClick = { exibirFolhaExportacao = true })
                }
            }
        }
    } else {
        Tela(
            cor = tintas.papel,
            corTopo = tintas.papel,
            corRodape = tintas.papel,
            topo = {
                TopoTela(
                    titulo = caso.empresa.nomeFantasia,
                    subtitulo = "Resultado da análise",
                    onVoltar = ::voltarOuCancelar,
                    acoes = {
                        if (a != null) {
                            BotaoIcone(IconesContraprova.Exportar, "Exportar relatório", { exibirFolhaExportacao = true })
                        }
                    },
                )
            },
            rodape =
                if (a != null) {
                    {
                        ParDeBotoes {
                            BotaoContorno(
                                onClick = { exibindoDetalhes = true },
                                modifier = Modifier.weight(0.8f),
                            ) { Text("Detalhes") }
                            Botao(
                                onClick = onMapaPontosCegos,
                                modifier = Modifier.weight(1f),
                            ) { Text("Pontos cegos") }
                        }
                    }
                } else {
                    null
                },
        ) {
            if (carregando) {
                EsperaCancelavel(
                    "Avaliando sua análise…",
                    modelo::cancelarAvaliacao,
                    Modifier.padding(horizontal = MARGEM_TELA, vertical = 12.dp),
                )
            }
            if (a == null && somenteLeitura) {
                Apoio(
                    "Não há uma avaliação salva para esta sessão. Conclua a avaliação para exportar o relatório em PDF.",
                    Modifier.padding(horizontal = MARGEM_TELA, vertical = 12.dp),
                )
            }
            if (!somenteLeitura && a == null && erro != null) {
                Box(Modifier.padding(horizontal = MARGEM_TELA, vertical = 12.dp)) {
                    PainelErroIa(erro, onTentarDeNovo = ::avaliar, onSecundaria = onSecundaria, guardado = "Sua análise inteira")
                }
            }
            a?.let { avaliacaoAtual ->
                Column(
                    Modifier.fillMaxWidth().padding(horizontal = MARGEM_TELA),
                    verticalArrangement = Arrangement.spacedBy(18.dp),
                ) {
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .semantics(mergeDescendants = true) {
                                contentDescription = "Pontuação total: ${avaliacaoAtual.total} de 100"
                            },
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        verticalAlignment = Alignment.Bottom,
                    ) {
                        Text(
                            "${avaliacaoAtual.total}",
                            Modifier.weight(1f, fill = false),
                            maxLines = 1,
                            autoSize = TextAutoSize.StepBased(minFontSize = 48.sp, maxFontSize = 124.sp),
                            style =
                                Escala.nota.copy(
                                    fontFamily = archivo(780, 80f),
                                    fontWeight = FontWeight(780),
                                    fontSize = 124.sp,
                                    lineHeight = 98.sp,
                                    letterSpacing = (-0.04).em,
                                ),
                        )
                        Text(
                            "de 100",
                            color = tintas.tinta2,
                            style = Escala.corpo,
                            modifier = Modifier.padding(bottom = 12.dp),
                        )
                    }
                    if (avaliacaoAtual.criterios.isNotEmpty()) {
                        ReguaResultado(avaliacaoAtual.criterios)
                    }
                }
                Spacer(Modifier.height(10.dp))
                Column(Modifier.fillMaxWidth().padding(horizontal = MARGEM_TELA)) {
                    avaliacaoAtual.criterios.forEachIndexed { indice, n ->
                        if (indice > 0) Fio()
                        LinhaCriterioResultado(n)
                    }
                }
                val criterioDestaque =
                    remember(avaliacaoAtual.criterios) {
                        avaliacaoAtual.criterios.firstOrNull {
                            it.evidencia.isNotBlank() && it.pontos < it.criterio.maximo
                        } ?: avaliacaoAtual.criterios.firstOrNull { it.evidencia.isNotBlank() }
                    }
                criterioDestaque?.let { destaque ->
                    CitacaoComRiscoResultado(destaque)
                }
                var confiancaMovida by rememberSaveable(sessao.id) { mutableStateOf<Int?>(null) }
                BlocoConfianca(
                    sessao = sessao,
                    editavel = !somenteLeitura && !carregando,
                    onSessao = onSessao,
                    aoMover = { confiancaMovida = it },
                )
                Column(
                    Modifier.fillMaxWidth().padding(horizontal = MARGEM_TELA, vertical = 8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    BlocoComparacaoAutor(
                        remember(estadoAnalise.sessao.calibracao, avaliacaoAtual) {
                            estadoAnalise.sessao.copy(avaliacao = avaliacaoAtual).comparacaoComAutor()
                        },
                    )
                    BlocoOpiniaoIa(
                        chave = sessao.id,
                        perguntas = PERGUNTAS_IA_ANALISE,
                        salva = estadoAnalise.sessao.opiniaoIa,
                        onSalvar = { notas, comentario ->
                            modelo.atualizar(
                                modelo.estado.value.sessao
                                    .copy(opiniaoIa = OpiniaoIa(notas, comentario, System.currentTimeMillis())),
                            )
                        },
                    )
                    if (!somenteLeitura) {
                        Botao(
                            onClick = {
                                // Concluir fecha a edição: o valor já movido e à vista vale mesmo sem o toque em registrar.
                                val movida = confiancaMovida
                                if (movida != null && sessao.confiancaDepois == null) onSessao(sessao.copy(confiancaDepois = movida))
                                onConcluir()
                            },
                            modifier = Modifier.fillMaxWidth(),
                            enabled = !carregando,
                        ) {
                            Text("Concluir")
                        }
                    }
                    BotaoTexto(onClick = onDossie, modifier = Modifier.fillMaxWidth()) {
                        Text("Ver dossiê")
                    }
                }
            }
        }
    }

    if (exibirFolhaExportacao) {
        relatorioExportacao?.let { relatorio ->
            FolhaExportarRelatorio(
                relatorio = relatorio,
                onDispensar = {
                    exibirFolhaExportacao = false
                    relatorioExportacao = null
                },
            )
        }
    }
}

private fun trechosParaReler(sessao: SessaoAnalise): List<TrechoReleitura> =
    buildList {
        sessao.notas.forEach { add(TrechoReleitura("Sua anotação", it.texto)) }
        add(TrechoReleitura("Sua justificativa, com ${sessao.decisao.confianca}% de confiança", sessao.decisao.justificativa))
        sessao.decisao.condicoes.forEach { add(TrechoReleitura("Condição", it)) }
        sessao.contraprova?.let { add(TrechoReleitura("Contraprova", it.teseOposta)) }
        sessao.resposta?.let { add(TrechoReleitura("Sua resposta", it.argumento)) }
    }.filter { it.texto.isNotBlank() }

@Composable
private fun ReguaResultado(criterios: List<NotaCriterio>) {
    val tintas = LocalTintas.current
    val animacoesLigadas = LocalAnimacoes.current
    val specTese = Molas.tese.ouDireto<Float>()
    val avanco = remember(criterios) { Animatable(if (animacoesLigadas) 0f else 1f) }
    LaunchedEffect(criterios, animacoesLigadas, specTese) {
        if (animacoesLigadas) {
            avanco.animateTo(1f, specTese)
        } else {
            avanco.snapTo(1f)
        }
    }
    Row(
        Modifier.fillMaxWidth().height(34.dp),
        horizontalArrangement = Arrangement.spacedBy(3.dp),
    ) {
        criterios.forEach { n ->
            val peso =
                n.criterio.maximo
                    .toFloat()
                    .coerceAtLeast(1f)
            val fracao = if (n.criterio.maximo > 0) (n.pontos.toFloat() / n.criterio.maximo).coerceIn(0f, 1f) else 0f
            // O avanço é lido só no desenho: a régua cresce sem recompor a tela a cada quadro.
            Box(
                Modifier.weight(peso).fillMaxHeight().background(tintas.fio).drawBehind {
                    drawRect(tintas.azul, size = size.copy(width = size.width * fracao * avanco.value))
                },
            )
        }
    }
}

@Composable
private fun LinhaCriterioResultado(n: NotaCriterio) {
    val tintas = LocalTintas.current
    val valorFormatado =
        buildAnnotatedString {
            withStyle(
                SpanStyle(
                    fontFamily = archivo(640),
                    fontWeight = FontWeight(640),
                    color = tintas.tinta,
                ),
            ) { append("${n.pontos}") }
            withStyle(SpanStyle(color = tintas.tinta2)) { append(" de ${n.criterio.maximo}") }
        }
    Row(
        Modifier
            .fillMaxWidth()
            .padding(vertical = 10.dp)
            .semantics(mergeDescendants = true) {
                contentDescription = "${n.criterio.rotulo}: ${n.pontos} de ${n.criterio.maximo} pontos"
            },
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(n.criterio.rotulo, Modifier.weight(1f), style = Escala.corpo)
        Text(valorFormatado, style = Escala.numero)
    }
}

@Composable
private fun CitacaoComRiscoResultado(criterio: NotaCriterio) {
    val tintas = LocalTintas.current
    val animacoesLigadas = LocalAnimacoes.current
    val specTese = Molas.tese.ouDireto<Float>()
    val riscoAvanco = remember(criterio.evidencia) { Animatable(if (animacoesLigadas) 0f else 1f) }
    LaunchedEffect(criterio.evidencia, animacoesLigadas, specTese) {
        if (animacoesLigadas) {
            riscoAvanco.animateTo(1f, specTese)
        } else {
            riscoAvanco.snapTo(1f)
        }
    }
    Column(Modifier.fillMaxWidth().padding(horizontal = MARGEM_TELA)) {
        Fio()
        Column(
            Modifier.fillMaxWidth().padding(vertical = 16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Text(
                "“${criterio.evidencia}”",
                Modifier.riscoALapis { riscoAvanco.value }.padding(bottom = 10.dp),
                style =
                    Escala.titulo3.copy(
                        fontFamily = archivo(520),
                        fontWeight = FontWeight(520),
                        lineHeight = 26.sp,
                    ),
            )
            Text(criterio.comentario, color = tintas.tinta2, style = Escala.corpo)
            textoAjusteNota(criterio)?.let { Apoio(it) }
        }
    }
}

/** Explica a redução automática da nota: original, teto e razão. Nulo quando o app não ajustou. */
internal fun textoAjusteNota(n: NotaCriterio): String? =
    formatarAjusteNota(
        notaFinal = n.pontos,
        notaOriginal = n.pontosOriginais,
        teto = n.teto,
        razaoAjuste = n.razaoAjuste,
        sufixoUnidade = " pontos",
    )

/** Aviso fixo junto da mudança de confiança (M11): a variação não é probabilidade de acerto. */
internal const val AVISO_CONFIANCA = "Indicador exploratório: mostra só como a sua confiança mudou depois da contraprova. Não é a probabilidade de a decisão estar certa e não mede a nota da IA."

/** Variação em pontos (depois menos antes); nula quando falta um dos dois registros. */
internal fun variacaoConfianca(
    antes: Int?,
    depois: Int?,
): Int? = if (antes == null || depois == null) null else depois - antes

internal fun textoMudancaConfianca(
    antes: Int?,
    depois: Int?,
): String {
    val antesTexto = antes?.let { "$it%" } ?: "não registrada"
    val depoisTexto = depois?.let { "$it%" } ?: "não registrada"
    val variacao =
        variacaoConfianca(antes, depois)
            ?: return "Confiança antes da contraprova: $antesTexto · depois: $depoisTexto."
    val mudanca =
        when {
            variacao > 0 -> "subiu $variacao ${if (variacao == 1) "ponto" else "pontos"}"
            variacao < 0 -> "caiu ${-variacao} ${if (variacao == -1) "ponto" else "pontos"}"
            else -> "não mudou"
        }
    return "Confiança antes da contraprova: $antesTexto · depois: $depoisTexto · $mudanca."
}

@Composable
private fun BlocoConfianca(
    sessao: SessaoAnalise,
    editavel: Boolean,
    onSessao: (SessaoAnalise) -> Unit,
    aoMover: (Int) -> Unit,
) {
    val tintas = LocalTintas.current
    var valor by rememberSaveable(sessao.id) {
        mutableFloatStateOf((sessao.confiancaDepois ?: sessao.confiancaAntes ?: sessao.decisao.confianca).toFloat())
    }
    Column(Modifier.fillMaxWidth().padding(horizontal = MARGEM_TELA)) {
        Fio()
        Column(
            Modifier.fillMaxWidth().padding(vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Text(
                "Sua confiança, antes e depois da contraprova",
                color = tintas.tinta2,
                style = Escala.apoio,
            )
            val antes = sessao.confiancaAntes
            val depois = sessao.confiancaDepois
            if (antes != null || depois != null) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(16.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    val pesoAntes = pesoDaConfianca(antes ?: 50)
                    val larguraAntes = larguraDaConfianca(antes ?: 50)
                    Text(
                        antes?.let { "$it%" } ?: "—",
                        style =
                            Escala.numero.copy(
                                fontFamily = archivo(pesoAntes, larguraAntes),
                                fontWeight = FontWeight(pesoAntes),
                                fontSize = 34.sp,
                                lineHeight = 36.sp,
                            ),
                    )
                    Icon(IconesContraprova.SetaDireita, contentDescription = "para", tint = tintas.tinta2)
                    val destino = depois ?: if (editavel) valor.toInt() else null
                    val pesoDepois = pesoDaConfianca(destino ?: 50)
                    val larguraDepois = larguraDaConfianca(destino ?: 50)
                    Text(
                        destino?.let { "$it%" } ?: "—",
                        style =
                            Escala.numero.copy(
                                fontFamily = archivo(pesoDepois, larguraDepois),
                                fontWeight = FontWeight(pesoDepois),
                                fontSize = 34.sp,
                                lineHeight = 36.sp,
                            ),
                    )
                }
            }
            Text(
                textoMudancaConfianca(sessao.confiancaAntes, sessao.confiancaDepois),
                color = tintas.tinta2,
                style = Escala.apoio,
            )
            if (editavel && sessao.confiancaDepois == null) {
                Text("Depois da contraprova, quão confiante você está na sua decisão? ${valor.toInt()}%")
                Deslizante(
                    valor,
                    {
                        valor = it
                        aoMover(it.toInt())
                    },
                    modifier =
                        Modifier.semantics {
                            contentDescription = "Confiança depois da contraprova: ${valor.toInt()} por cento"
                        },
                )
                Botao({ onSessao(sessao.copy(confiancaDepois = valor.toInt())) }, Modifier.fillMaxWidth()) {
                    Text("Registrar confiança depois")
                }
            }
            Apoio(AVISO_CONFIANCA)
        }
    }
}
