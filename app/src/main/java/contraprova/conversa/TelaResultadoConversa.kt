package contraprova.conversa

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.viewmodel.compose.viewModel
import contraprova.calibracao.AVISO_NOTA_NAO_GUARDADA
import contraprova.calibracao.BlocoComparacaoAutor
import contraprova.calibracao.BlocoOpiniaoIa
import contraprova.calibracao.FichaCega
import contraprova.calibracao.NotaAutor
import contraprova.calibracao.OpiniaoIa
import contraprova.calibracao.PERGUNTAS_IA_CONVERSA
import contraprova.calibracao.TrechoReleitura
import contraprova.calibracao.comparacaoComAutor
import contraprova.calibracao.fichaDaRubrica
import contraprova.caso.Caso
import contraprova.caso.Nivel
import contraprova.ia.ErroIa
import contraprova.ia.TipoErroIa
import contraprova.relatorio.FolhaExportarRelatorio
import contraprova.relatorio.montarRelatorioConversa
import contraprova.ui.Apoio
import contraprova.ui.ApoioNoBloco
import contraprova.ui.BarraNota
import contraprova.ui.BlocoLacunaResultado
import contraprova.ui.BlocoTinta
import contraprova.ui.Botao
import contraprova.ui.BotaoContorno
import contraprova.ui.BotaoIcone
import contraprova.ui.BotaoTexto
import contraprova.ui.Cartao
import contraprova.ui.CartaoAncoradoResultado
import contraprova.ui.CartaoItemCitadoResultado
import contraprova.ui.Escala
import contraprova.ui.Espacamento
import contraprova.ui.EsperaCancelavel
import contraprova.ui.Etiqueta
import contraprova.ui.Fio
import contraprova.ui.IconesContraprova
import contraprova.ui.LocalTintas
import contraprova.ui.MARGEM_TELA
import contraprova.ui.PainelErroIa
import contraprova.ui.ParDeBotoes
import contraprova.ui.Secao
import contraprova.ui.Tela
import contraprova.ui.Titulo
import contraprova.ui.TopoTela
import contraprova.ui.VinculoCriterioResultado
import contraprova.ui.archivo
import contraprova.ui.formatarAjusteNota
import contraprova.ui.rememberEstadoAncorasResultado
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch

@Composable
fun TelaResultadoConversa(
    caso: Caso,
    inicial: SessaoConversa,
    avaliador: AvaliadorConversa,
    arquivo: ArquivoConversas,
    onSessao: (SessaoConversa) -> Unit,
    onReplay: (SessaoConversa) -> Unit,
    onVoltar: () -> Unit,
    aposAvaliar: suspend (SessaoConversa) -> Unit = {},
    onSecundaria: (() -> Unit)? = null,
    onReplayEmMensagem: ((SessaoConversa, String) -> Unit)? = null,
    notaAntesDaIa: Boolean = false,
    modeloAvaliador: String? = null,
) {
    val scope = rememberCoroutineScope()
    val modelo = viewModel(key = "resultado-conversa-${inicial.id}") { ResultadoConversaViewModel(caso, inicial, avaliador, arquivo) }
    EfeitoOperacaoSessao(
        chave = modelo,
        inicial = inicial,
        onSessao = onSessao,
        definirAoSessao = modelo::definirAoSessao,
        sincronizarEntrada = modelo::sincronizarEntrada,
        iniciarSeNecessario = modelo::avaliarInicialSeNecessario,
    )
    val estado by modelo.estado.collectAsState()
    val s = estado.sessao
    val carregando = estado.carregando
    val erro = estado.erro
    var erroAgenda by remember(inicial.id) { mutableStateOf<ErroIa?>(null) }
    var original by remember(inicial.id) { mutableStateOf<SessaoConversa?>(null) }
    var exportarEm by rememberSaveable(inicial.id) { mutableStateOf<Long?>(null) }
    val estadoAncoras = rememberEstadoAncorasResultado(inicial.id)
    val tintas = LocalTintas.current

    suspend fun agendar() {
        try {
            aposAvaliar(s)
            erroAgenda = null
        } catch (e: CancellationException) {
            throw e
        } catch (e: ErroIa) {
            erroAgenda = e
        } catch (_: Exception) {
            erroAgenda = ErroIa("Não foi possível agendar a revisão. Tente de novo.", TipoErroIa.OUTRO)
        }
    }

    fun voltarOuCancelar() = if (carregando) modelo.cancelar() else onVoltar()
    BackHandler(onBack = ::voltarOuCancelar)
    LaunchedEffect(s.id, s.avaliacao?.avaliadaEm) {
        if (s.avaliacao != null) agendar()
    }
    LaunchedEffect(s.tentativaDe) { original = s.tentativaDe?.let { arquivo.buscar(it) } }

    val situacaoEncontroSessao = remember(s.ehEncontro, s.situacaoId) { if (s.ehEncontro) situacaoEncontro(s.situacaoId) else null }
    val rubrica = remember(s.avaliacao?.rubricaId, s.ehEncontro, s.situacaoId) { s.rubrica() }
    val criteriosRubrica = rubrica.criterios
    // Só entra na ficha quem ainda não viu a nota: ao reabrir uma conversa já avaliada, ela não aparece.
    // A pendência fica na sessão para que sair e voltar não revele a nota.
    val abreFicha = rememberSaveable(inicial.id) { notaAntesDaIa && s.avaliacao == null && s.calibracao == null }
    var fichaPulada by rememberSaveable(inicial.id) { mutableStateOf(false) }
    val fichaAberta = !fichaPulada && s.calibracao == null && (abreFicha || s.fichaPendente)
    LaunchedEffect(inicial.id) {
        if (fichaAberta && !s.fichaPendente) modelo.alterar({}) { it.copy(fichaPendente = it.calibracao == null) }
    }
    var avisoNota by remember(inicial.id) { mutableStateOf<String?>(null) }
    var avisoOpiniao by remember(inicial.id) { mutableStateOf<String?>(null) }
    if (fichaAberta) {
        FichaCega(
            chave = s.id,
            subtitulo = "${s.persona?.nome ?: caso.empresa.nomeFantasia} · ${rubrica.nome}",
            criterios = s.fichaDaRubrica(),
            releitura = s.mensagens.map { TrechoReleitura(if (it.autor == Autor.GERENTE) "Você" else "Cliente", it.texto) },
            onSalvar = { notas, comentario ->
                val nota =
                    NotaAutor(notas, comentario, System.currentTimeMillis(), AvaliadorConversaIa.VERSAO_PROMPT, modeloAvaliador)
                // A ficha fecha quando a nota estiver gravada; se falhar, o preenchimento continua na tela.
                avisoNota = null
                modelo.alterar({ avisoNota = AVISO_NOTA_NAO_GUARDADA }) { it.copy(calibracao = nota, fichaPendente = false) }
            },
            onPular = {
                fichaPulada = true
                modelo.alterar({}) { it.copy(fichaPendente = false) }
            },
            aviso = avisoNota,
            onVoltar = onVoltar,
        )
        return
    }
    Tela(
        cor = tintas.papel,
        topo = {
            TopoTela(
                titulo = if (s.avaliacao != null) (s.persona?.nome ?: caso.empresa.nomeFantasia) else "Resultado da conversa",
                subtitulo =
                    if (s.avaliacao != null) {
                        if (situacaoEncontroSessao != null) {
                            "${situacaoEncontroSessao.nome}, nível ${s.nivelEncontro ?: 1}"
                        } else {
                            "${caso.pedido.linha}, ${caso.nivel.rotuloNivel()}"
                        }
                    } else {
                        null
                    },
                onVoltar = ::voltarOuCancelar,
            ) {
                if (s.avaliacao != null) {
                    BotaoIcone(
                        IconesContraprova.Exportar,
                        "Exportar em PDF",
                        onClick = { exportarEm = System.currentTimeMillis() },
                    )
                }
            }
        },
        rodape =
            if (s.avaliacao != null) {
                {
                    ParDeBotoes {
                        BotaoContorno(
                            onClick = { exportarEm = System.currentTimeMillis() },
                            modifier = Modifier.weight(1f),
                        ) { Text("Exportar PDF") }
                        Botao(
                            onClick = { onReplay(s) },
                            modifier = Modifier.weight(1f),
                        ) { Text("Ver replay") }
                    }
                }
            } else {
                null
            },
    ) {
        if (carregando || erro != null || erroAgenda != null || (estado.cancelada && s.avaliacao == null)) {
            Column(
                Modifier.fillMaxWidth().padding(horizontal = MARGEM_TELA, vertical = Espacamento.md),
                verticalArrangement = Arrangement.spacedBy(Espacamento.lg),
            ) {
                if (carregando) EsperaCancelavel("Avaliando a conversa…", modelo::cancelar)
                erro?.let { PainelErroIa(it, onTentarDeNovo = modelo::avaliar, onSecundaria = onSecundaria, guardado = "A conversa inteira") }
                erroAgenda?.let {
                    PainelErroIa(it, onTentarDeNovo = { scope.launch { agendar() } }, onSecundaria = onSecundaria, compacto = true)
                }
                if (estado.cancelada && !carregando && s.avaliacao == null && erro == null) {
                    Text("A avaliação foi cancelada.", style = Escala.corpo)
                    Apoio("Conclua a avaliação da conversa para liberar a exportação do relatório em PDF.")
                    Botao(onClick = { modelo.avaliar() }, modifier = Modifier.fillMaxWidth()) { Text("Avaliar de novo") }
                }
            }
        }

        s.avaliacao?.let { a ->
            val vinculos = remember(a) { vinculosConversa(a) }
            val criterios = criteriosRubrica.associateBy { it.id }
            val mensagens = remember(s.mensagens) { s.mensagens.associateBy { it.id } }
            val resumoEntrega = remember(s) { s.resumoEntregaEfetivo() }
            val primeiroNomeCliente =
                remember(s.persona?.nome) {
                    s.persona
                        ?.nome
                        ?.trim()
                        ?.split(Regex("\\s+"))
                        ?.firstOrNull()
                        ?.takeIf { it.isNotEmpty() }
                        ?: "Cliente"
                }
            val abrirReplayEm: (String) -> Unit = { mensagemId ->
                if (onReplayEmMensagem != null) onReplayEmMensagem(s, mensagemId) else onReplay(s)
            }

            Row(
                Modifier
                    .fillMaxWidth()
                    .padding(horizontal = MARGEM_TELA, vertical = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(16.dp),
                verticalAlignment = Alignment.Bottom,
            ) {
                Text(
                    "${a.total}",
                    Modifier.semantics { contentDescription = "Pontuação total: ${a.total} de 100" },
                    style = Escala.nota.copy(fontSize = 96.sp, lineHeight = 82.sp),
                )
                Column(Modifier.weight(1f).padding(bottom = 6.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(
                        s.encerramento ?: "Encerrada por você",
                        style = Escala.corpo.copy(fontFamily = archivo(520), fontSize = 17.sp, lineHeight = 22.sp),
                    )
                    Apoio(rotuloRegua(a))
                }
            }

            if (s.tipoEncerramento == TipoEncerramento.DESISTENCIA && !s.encerramentoMensagemId.isNullOrBlank()) {
                val falaDesistencia = mensagens[s.encerramentoMensagemId]?.texto ?: s.encerramentoMensagemId
                Text(
                    "O cliente desistiu depois desta fala: \"$falaDesistencia\"",
                    Modifier.padding(horizontal = MARGEM_TELA, vertical = Espacamento.xs),
                    style = Escala.corpo,
                )
            }

            BlocoProporcaoFala(resumoEntrega, primeiroNomeCliente)

            a.missaoCumprida?.let { cumprida ->
                BlocoMissaoResultado(
                    cumprida = cumprida,
                    missao = situacaoEncontroSessao?.missao,
                    justificativa = a.justificativaMissao,
                )
            }

            Column(Modifier.fillMaxWidth().padding(horizontal = MARGEM_TELA)) {
                a.criterios.forEach { n ->
                    val c = criterios[n.criterioId]
                    val nomeCriterio = c?.nome ?: n.criterioId
                    val maximo = c?.maximo ?: 0
                    Fio()
                    Column(
                        Modifier
                            .fillMaxWidth()
                            .clickable { estadoAncoras.irPara("criterio:${n.criterioId}") }
                            .padding(vertical = 8.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween, Alignment.CenterVertically) {
                            Text(nomeCriterio, Modifier.weight(1f), style = Escala.corpo)
                            Text(
                                buildAnnotatedString {
                                    withStyle(Escala.corpo.copy(fontFamily = archivo(680)).toSpanStyle()) {
                                        append("${n.nota}")
                                    }
                                    withStyle(Escala.corpo.copy(color = tintas.tinta2).toSpanStyle()) {
                                        append(" de $maximo")
                                    }
                                },
                                Modifier.semantics { contentDescription = "$nomeCriterio: ${n.nota} de $maximo pontos" },
                            )
                        }
                        if (maximo > 0) BarraNota(n.nota.toFloat() / maximo)
                    }
                }
            }

            Column(
                Modifier
                    .fillMaxWidth()
                    .padding(horizontal = MARGEM_TELA, vertical = Espacamento.lg),
                verticalArrangement = Arrangement.spacedBy(Espacamento.lg),
            ) {
                BlocoComparacaoAutor(remember(s.calibracao, a) { s.comparacaoComAutor() })
                textoTentativaAssistida(s.dicasUsadas)?.let { rotulo ->
                    Etiqueta(rotulo)
                }
                Text(a.resumo, style = Escala.corpo)
                val falasBase = falasDoResumo(a, s.mensagens)
                if (falasBase.isEmpty()) {
                    Apoio("Este resumo não cita falas da conversa.")
                } else {
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text("Baseado em", style = MaterialTheme.typography.labelLarge)
                        falasBase.forEach { fala ->
                            Apoio("${if (fala.autor == Autor.GERENTE) "Você" else "Cliente"}: “${fala.texto}”")
                        }
                    }
                }

                CartaoEntregaFala(resumoEntrega, abrirReplayEm)

                ComentariosDoGerente("Ponto forte", comentariosDoGerente(a, s.mensagens, TipoComentario.PONTO_FORTE), comReescrita = false)
                ComentariosDoGerente("O que melhorar", comentariosDoGerente(a, s.mensagens, TipoComentario.PONTO_FRACO), comReescrita = true)

                if (s.tentativaDe != null) {
                    ComparacaoCard(
                        comparacao = remember(original, a, criteriosRubrica) { compararNotas(original?.avaliacao, a, criteriosRubrica.map { it.id }) },
                        criterios = criteriosRubrica,
                        entrega = remember(original, resumoEntrega) { compararEntrega(original?.resumoEntregaEfetivo(), resumoEntrega) },
                    )
                }

                Fio()
                Titulo("Critérios", estilo = MaterialTheme.typography.titleLarge)
                a.criterios.forEach { n ->
                    val c = criterios[n.criterioId]
                    val lacuna = lacunaDoCriterio(n, criteriosRubrica)
                    CartaoAncoradoResultado("criterio:${n.criterioId}", estadoAncoras) {
                        Text(c?.nome ?: n.criterioId, style = MaterialTheme.typography.titleMedium)
                        Text(n.justificativa, style = Escala.corpo)
                        textoAjusteConversa(n)?.let { Apoio(it) }
                        if (n.criterioId == rubrica.criterioEtica) {
                            a.armadilhas.forEach { armadilha ->
                                val fala = mensagens[armadilha.mensagemId]?.texto ?: armadilha.mensagemId
                                Text(
                                    "Você caiu nesta armadilha: ${armadilha.armadilha}. \"$fala\"",
                                    style = Escala.corpo,
                                )
                            }
                        }
                        BlocoLacunaResultado(lacuna.incerto, lacuna.porqueImporta, lacuna.perguntaAlternativa)
                        mensagensDoCriterio(vinculos, n.criterioId).forEach { id ->
                            val mensagem = mensagens[id]
                            Apoio("“${mensagem?.texto ?: id}”")
                            if (mensagem != null) {
                                BotaoTexto(onClick = { estadoAncoras.irPara("mensagem:$id") }) { Text("Ver a fala citada") }
                            }
                        }
                    }
                }

                BlocoOpiniaoIa(
                    chave = s.id,
                    perguntas = PERGUNTAS_IA_CONVERSA,
                    salva = s.opiniaoIa,
                    onSalvar = { notas, comentario ->
                        avisoOpiniao = null
                        val opiniao = OpiniaoIa(notas, comentario, System.currentTimeMillis())
                        modelo.alterar({ avisoOpiniao = AVISO_NOTA_NAO_GUARDADA }) { it.copy(opiniaoIa = opiniao) }
                    },
                )
                avisoOpiniao?.let { Text(it, style = Escala.corpo) }

                val citadas = vinculos.map { it.mensagemId }.distinct().mapNotNull(mensagens::get)
                if (citadas.isNotEmpty()) {
                    Titulo("Falas citadas", estilo = MaterialTheme.typography.titleLarge)
                    citadas.forEach { m ->
                        CartaoItemCitadoResultado(
                            id = "mensagem:${m.id}",
                            rotulo = if (m.autor == Autor.GERENTE) "Gerente" else "Cliente",
                            texto = m.texto,
                            criteriosVinculados =
                                criteriosDaMensagem(vinculos, m.id).map { criterioId ->
                                    VinculoCriterioResultado("criterio:$criterioId", criterios[criterioId]?.nome ?: criterioId)
                                },
                            estadoAncoras = estadoAncoras,
                        )
                    }
                }
            }
        }
    }
    exportarEm?.let { quando ->
        remember(caso, s, criteriosRubrica, quando) { montarRelatorioConversa(caso, s, criteriosRubrica, agora = quando) }
            ?.let { FolhaExportarRelatorio(it, onDispensar = { exportarEm = null }) }
    }
}

@Composable
private fun BlocoProporcaoFala(
    resumo: ResumoEntrega,
    primeiroNomeCliente: String,
) {
    val tintas = LocalTintas.current
    val pGerente = resumo.percentualGerente
    val pCliente = resumo.percentualCliente
    val totalPalavras = resumo.palavrasGerente + resumo.palavrasCliente
    val descricao =
        if (totalPalavras > 0) {
            "Equilíbrio de fala: você falou $pGerente%, $primeiroNomeCliente falou $pCliente%."
        } else {
            "Sem falas registradas para calcular equilíbrio."
        }

    Column(Modifier.fillMaxWidth().padding(top = 18.dp)) {
        if (totalPalavras > 0) {
            Row(
                Modifier
                    .fillMaxWidth()
                    .height(IntrinsicSize.Min)
                    .heightIn(min = 96.dp)
                    .semantics(mergeDescendants = true) { contentDescription = descricao },
            ) {
                if (pGerente > 0) {
                    BlocoTinta(
                        cor = tintas.azul,
                        modifier = Modifier.weight(pGerente.toFloat()).fillMaxHeight(),
                        recuo = PaddingValues(start = MARGEM_TELA, end = 12.dp, top = 14.dp, bottom = 14.dp),
                        arranjo = Arrangement.spacedBy(2.dp),
                    ) {
                        if (pGerente >= 18) {
                            Text("$pGerente%", style = Escala.titulo2)
                            ApoioNoBloco("Você falou")
                        }
                    }
                }
                if (pCliente > 0) {
                    BlocoTinta(
                        cor = tintas.vermelho,
                        modifier = Modifier.weight(pCliente.toFloat()).fillMaxHeight(),
                        recuo = PaddingValues(start = 16.dp, end = MARGEM_TELA, top = 14.dp, bottom = 14.dp),
                        arranjo = Arrangement.spacedBy(2.dp),
                    ) {
                        if (pCliente >= 18) {
                            Text("$pCliente%", style = Escala.titulo2)
                            ApoioNoBloco("$primeiroNomeCliente falou")
                        }
                    }
                }
            }
        }
        val textoEquilibrio =
            when {
                totalPalavras == 0 -> "Sem falas registradas."
                pGerente == 55 -> "O equilíbrio fica entre 40% e 55% para você. Está no limite."
                pGerente in 40..54 -> "O equilíbrio fica entre 40% e 55% para você. Está dentro da faixa, com $pGerente%."
                pGerente < 40 -> "O equilíbrio fica entre 40% e 55% para você. Faltou falar mais: foram $pGerente%."
                else -> "O equilíbrio fica entre 40% e 55% para você. Sobrou fala sua: foram $pGerente%."
            }
        Text(
            textoEquilibrio,
            Modifier.padding(start = MARGEM_TELA, end = MARGEM_TELA, top = 8.dp, bottom = 12.dp),
            color = tintas.tinta2,
            style = Escala.apoio,
        )
    }
}

private fun Nivel.rotuloNivel(): String =
    when (this) {
        Nivel.INICIANTE -> "iniciante"
        Nivel.INTERMEDIARIO -> "intermediário"
        Nivel.AVANCADO -> "avançado"
    }

/** Falas que sustentam o resumo, na ordem da conversa. Ids que não existem na sessão ficam de fora. */
private fun falasDoResumo(
    avaliacao: AvaliacaoConversa,
    mensagens: List<Mensagem>,
): List<Mensagem> {
    val citadas = avaliacao.resumoMensagens.toSet()
    return mensagens.filter { it.id in citadas }
}

/** Comentários de um tipo que citam fala do gerente, com a fala citada. Falas do cliente ficam de fora. */
private fun comentariosDoGerente(
    avaliacao: AvaliacaoConversa,
    mensagens: List<Mensagem>,
    tipo: TipoComentario,
): List<Pair<Mensagem, ComentarioReplay>> {
    val gerente = mensagens.filter { it.autor == Autor.GERENTE }.associateBy { it.id }
    return avaliacao.comentarios
        .filter { it.tipo == tipo }
        .mapNotNull { c -> gerente[c.mensagemId]?.let { it to c } }
}

@Composable
private fun ComentariosDoGerente(
    titulo: String,
    comentarios: List<Pair<Mensagem, ComentarioReplay>>,
    comReescrita: Boolean,
) {
    if (comentarios.isEmpty()) return
    Fio()
    Titulo(titulo, estilo = MaterialTheme.typography.titleLarge)
    comentarios.forEach { (fala, comentario) ->
        Cartao(cor = LocalTintas.current.bandeja) {
            Apoio("“${fala.texto}”")
            Text(comentario.texto, style = Escala.corpo)
            comentario.reescrita?.takeIf { comReescrita && it.isNotBlank() }?.let {
                Text("Reescrita", style = MaterialTheme.typography.labelLarge)
                Text(it, style = Escala.corpo)
            }
        }
    }
}

@Composable
private fun ComparacaoCard(
    comparacao: ComparacaoNotas,
    criterios: List<CriterioConversa>,
    entrega: ComparacaoEntrega?,
) = Cartao(cor = LocalTintas.current.bandeja, espaco = 6.dp) {
    Secao("Comparação com a tentativa original")
    if (!comparacao.mesmaRegua) {
        Apoio("As duas tentativas usaram réguas diferentes e não são comparadas.")
    } else {
        Text("Original: ${notaOuSem(comparacao.originalTotal)} · esta tentativa: ${notaOuSem(comparacao.tentativaTotal)}")
        comparacao.criterios.forEach { linha ->
            val nome = criterios.firstOrNull { it.id == linha.criterioId }?.nome ?: linha.criterioId
            Text("$nome · original ${linha.original ?: "—"} · esta ${linha.tentativa ?: "—"}")
        }
    }
    if (entrega != null) {
        HorizontalDivider(Modifier.padding(vertical = Espacamento.xs))
        Apoio("Entrega da fala", estilo = MaterialTheme.typography.labelLarge)
        LinhaDelta("Fala você", entrega.percentualGerenteOriginal, entrega.percentualGerenteTentativa, "%", " p.p.")
        LinhaDelta("Vícios", entrega.totalViciosOriginal, entrega.totalViciosTentativa)
        LinhaDelta("Ritmo médio", entrega.ritmoOriginalPpm, entrega.ritmoTentativaPpm, sufixoFinal = " ppm", sufixoDelta = " ppm")
        LinhaDelta("Maior turno", entrega.maiorTurnoPalavrasOriginal, entrega.maiorTurnoPalavrasTentativa, sufixoFinal = " palavras")
    }
}

@Composable
private fun LinhaDelta(
    rotulo: String,
    original: Int?,
    tentativa: Int?,
    unidade: String = "",
    sufixoDelta: String = "",
    sufixoFinal: String = "",
) {
    if (original == null || tentativa == null) return
    Text(
        "$rotulo: $original$unidade → $tentativa$unidade$sufixoFinal (${formatarDeltaComSinal(tentativa - original, sufixoDelta)})",
        style = MaterialTheme.typography.bodySmall,
    )
}

private fun notaOuSem(total: Int?): String = total?.let { "$it/100" } ?: "sem nota"

/** Explica a redução automática da nota: original, teto e razão. Nulo quando o app não ajustou. */
internal fun textoAjusteConversa(n: NotaCriterioConversa): String? =
    formatarAjusteNota(
        notaFinal = n.nota,
        notaOriginal = n.notaOriginal,
        teto = n.teto,
        razaoAjuste = n.razaoAjuste,
    )

@Composable
private fun BlocoMissaoResultado(
    cumprida: Boolean,
    missao: String?,
    justificativa: String?,
) {
    val tintas = LocalTintas.current
    val corFundo = if (cumprida) tintas.azulClaro else tintas.bandeja
    val titulo = if (cumprida) "Missão cumprida" else "Missão em aberto"
    Column(
        Modifier
            .fillMaxWidth()
            .padding(horizontal = MARGEM_TELA, vertical = Espacamento.sm),
    ) {
        Cartao(cor = corFundo, espaco = 6.dp) {
            if (!cumprida) Fio()
            Secao(titulo)
            missao?.takeIf(String::isNotBlank)?.let {
                Apoio(it)
            }
            justificativa?.takeIf(String::isNotBlank)?.let {
                Text(it, style = Escala.corpo)
            }
        }
    }
}
