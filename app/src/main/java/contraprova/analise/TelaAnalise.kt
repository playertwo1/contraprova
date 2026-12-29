package contraprova.analise

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import contraprova.caso.ArquivoCasos
import contraprova.caso.Caso
import contraprova.caso.FolhaDossieAnalise
import contraprova.caso.TelaDossie
import contraprova.ia.ErroIa
import contraprova.progresso.MapaPontosCegos
import contraprova.progresso.RegistrarTempoAtivo
import contraprova.ui.Botao
import contraprova.ui.BotaoTexto
import contraprova.ui.Cartao
import contraprova.ui.ChipEscolha
import contraprova.ui.DialogoRascunhoPendente
import contraprova.ui.Espacamento
import contraprova.ui.EstadoCarregamento
import contraprova.ui.Fileira
import contraprova.ui.LocalTintas
import contraprova.ui.PainelErroIa
import contraprova.ui.Secao
import contraprova.ui.Titulo
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import java.util.UUID

private enum class DestinoPendenteAnalise {
    VOLTAR_DOSSIE,
    AVANCAR_HIPOTESES,
    VOLTAR_INVESTIGACAO,
    AVANCAR_DECISAO,
    VOLTAR_HIPOTESES,
    CONCLUIR_DECISAO,
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun TelaAnalise(
    caso: Caso,
    inicial: SessaoAnalise,
    investigador: Investigador,
    arquivo: ArquivoSessoes,
    arquivoCasos: ArquivoCasos,
    contraditor: Contraditor,
    avaliador: Avaliador,
    onDossie: () -> Unit,
    onInicio: () -> Unit,
    onMapaPontosCegos: (SessaoAnalise) -> Unit = {},
    onSecundaria: (() -> Unit)? = null,
    carregarMapaPontosCegos: (suspend (SessaoAnalise) -> MapaPontosCegos?)? = null,
) {
    val modelo = viewModel(key = "analise-${inicial.id}") { AnaliseViewModel(arquivo, inicial) }
    val estado by modelo.estado.collectAsState()
    val sessao = estado.sessao
    val scope = rememberCoroutineScope()
    var pergunta by rememberSaveable { mutableStateOf("") }
    var perguntasAoEnviar by rememberSaveable(inicial.id) { mutableStateOf<Int?>(null) }
    val carregando = estado.carregandoInvestigacao
    val erroInvestigacao = estado.erroInvestigacao
    var textoNota by rememberSaveable { mutableStateOf("") }
    var tipoNotaNome by rememberSaveable { mutableStateOf(TipoNota.HIPOTESE.name) }
    var citadas by rememberSaveable { mutableStateOf(listOf<String>()) }
    var notaEmEdicaoId by rememberSaveable { mutableStateOf("") }
    var rascunhoCondicao by rememberSaveable(inicial.id) { mutableStateOf("") }
    var destinoPendente by rememberSaveable(inicial.id) { mutableStateOf<String?>(null) }
    var folhaDossie by rememberSaveable(inicial.id) { mutableStateOf(false) }
    var dossieCompleto by rememberSaveable(inicial.id) { mutableStateOf(false) }
    val tipoNota = remember(tipoNotaNome) { TipoNota.entries.find { it.name == tipoNotaNome } ?: TipoNota.HIPOTESE }
    val editandoNota = notaEmEdicaoId.ifBlank { null }
    val temRascunhoCondicao =
        sessao.etapa == Etapa.DECISAO &&
            sessao.decisao.opcao == OpcaoDecisao.APROVAR_COM_CONDICOES &&
            rascunhoCondicao.isNotBlank()
    LaunchedEffect(inicial.id) { modelo.restaurar(inicial.id, inicial) }
    LaunchedEffect(sessao.perguntas.size, carregando, perguntasAoEnviar) {
        val esperada = perguntasAoEnviar ?: return@LaunchedEffect
        if (sessao.perguntas.size > esperada) {
            pergunta = ""
            perguntasAoEnviar = null
        } else if (!carregando) {
            perguntasAoEnviar = null
        }
    }
    RegistrarTempoAtivo(inicial.id)

    fun atualizar(
        nova: SessaoAnalise,
        debounce: Boolean = false,
    ) = modelo.atualizar(nova, if (debounce) 500 else 0)

    fun sessaoComNota(base: SessaoAnalise): SessaoAnalise {
        val nota =
            Nota(
                editandoNota ?: UUID.randomUUID().toString(),
                tipoNota,
                textoNota.trim(),
                citadas,
                System.currentTimeMillis(),
            )
        val notas = if (editandoNota == null) base.notas + nota else base.notas.map { if (it.id == editandoNota) nota else it }
        return base.copy(notas = notas)
    }

    fun descartarNotaRascunho() {
        textoNota = ""
        citadas = emptyList()
        notaEmEdicaoId = ""
    }

    fun salvarCondicaoEmSessao(base: SessaoAnalise): SessaoAnalise {
        val texto = rascunhoCondicao.trim()
        rascunhoCondicao = ""
        return base.copy(decisao = base.decisao.copy(condicoes = base.decisao.condicoes + texto))
    }
    if (estado.restaurando) {
        EstadoCarregamento(
            mensagem = "Recuperando análise…",
            modifier = Modifier.fillMaxSize().safeDrawingPadding(),
        )
        return
    }

    fun voltarEtapa() {
        when (
            resolverVoltarAnalise(
                sessao.etapa,
                folhaAberta = folhaDossie,
                iaAtiva = carregando,
            )
        ) {
            AcaoVoltarAnalise.FECHAR_FOLHA -> folhaDossie = false
            AcaoVoltarAnalise.CANCELAR_IA -> modelo.cancelarInvestigacao()
            AcaoVoltarAnalise.ETAPA_HIPOTESES -> {
                if (temRascunhoCondicao) {
                    destinoPendente = DestinoPendenteAnalise.VOLTAR_HIPOTESES.name
                } else {
                    atualizar(sessao.copy(etapa = Etapa.HIPOTESES))
                }
            }

            AcaoVoltarAnalise.ETAPA_INVESTIGACAO -> {
                if (textoNota.isNotBlank()) {
                    destinoPendente = DestinoPendenteAnalise.VOLTAR_INVESTIGACAO.name
                } else {
                    atualizar(sessao.copy(etapa = Etapa.INVESTIGACAO))
                }
            }

            AcaoVoltarAnalise.IR_DOSSIE -> {
                if (sessao.etapa == Etapa.INVESTIGACAO && pergunta.isNotBlank()) {
                    destinoPendente = DestinoPendenteAnalise.VOLTAR_DOSSIE.name
                } else {
                    onDossie()
                }
            }

            AcaoVoltarAnalise.IR_INICIO -> onInicio()
        }
    }
    BackHandler { voltarEtapa() }
    if (dossieCompleto) {
        TelaDossie(caso, arquivoCasos, { dossieCompleto = false })
        return
    }
    if (sessao.etapa == Etapa.CONTRAPROVA) {
        TelaContraprova(
            caso = caso,
            sessao = sessao,
            contraditor = contraditor,
            onSessao = { atualizar(it) },
            onResposta = { atualizar(it) },
            onInicio = onInicio,
            onSecundaria = onSecundaria,
            onAbrirDossieCompleto = { dossieCompleto = true },
            modelo = modelo,
        )
        return
    }
    val mensagemErro = estado.erroRecuperacao ?: estado.erro
    val textoAcaoErro = if (estado.erroRecuperacao != null) "Tentar recuperar" else "Tentar salvar"
    val aoTentarErro = {
        if (estado.erroRecuperacao != null) {
            modelo.tentarRecuperar(inicial.id, inicial)
        } else {
            modelo.tentarSalvar()
        }
    }
    if (sessao.etapa == Etapa.RESULTADO || sessao.etapa == Etapa.CONCLUIDA) {
        ResultadoNaAnalise(
            caso,
            sessao,
            avaliador,
            modelo,
            scope,
            mensagemErro,
            textoAcaoErro,
            aoTentarErro,
            onInicio,
            onDossie,
            onMapaPontosCegos,
            onSecundaria,
            carregarMapaPontosCegos,
        )
        return
    }
    val statusSalvamento =
        statusSalvamentoAnalise(
            etapa = sessao.etapa,
            salvando = estado.salvando,
            erroRecuperacao = estado.erroRecuperacao,
            erro = estado.erro,
            temPerguntaRascunho = pergunta.isNotBlank(),
            temNotaRascunho = textoNota.isNotBlank(),
            temCondicaoRascunho = temRascunhoCondicao,
        )
    val statusComErro = estado.erro != null || estado.erroRecuperacao != null
    Column(Modifier.fillMaxSize().safeDrawingPadding().imePadding()) {
        CabecalhoEtapaAnalise(
            etapa = sessao.etapa,
            onVoltar = ::voltarEtapa,
            subtitulo = statusSalvamento,
            subtituloErro = statusComErro,
            onAbrirDossie = { folhaDossie = true },
        )
        Column(
            Modifier
                .weight(1f)
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            mensagemErro?.let { mensagem ->
                BannerErroAnalise(
                    mensagem = mensagem,
                    textoAcao = textoAcaoErro,
                    onAcao = aoTentarErro,
                )
            }
            when (sessao.etapa) {
                Etapa.INVESTIGACAO -> {
                    ConteudoInvestigacao(
                        caso = caso,
                        sessao = sessao,
                        investigador = investigador,
                        pergunta = pergunta,
                        onPergunta = { pergunta = it },
                        carregando = carregando,
                        erro = erroInvestigacao,
                        onInvestigar = {
                            val texto = pergunta.trim()
                            if (texto.isNotBlank() && !carregando) {
                                perguntasAoEnviar = sessao.perguntas.size
                                modelo.investigar(caso, investigador, texto)
                            }
                        },
                        onCancelar = modelo::cancelarInvestigacao,
                        onSecundaria = onSecundaria,
                        onAvancar = {
                            if (pergunta.isNotBlank()) {
                                destinoPendente = DestinoPendenteAnalise.AVANCAR_HIPOTESES.name
                            } else {
                                atualizar(sessao.copy(etapa = Etapa.HIPOTESES))
                            }
                        },
                    )
                }

                Etapa.HIPOTESES -> {
                    Titulo("Hipóteses e contradições")
                    Fileira(Modifier.fillMaxWidth()) {
                        val ehHipotese = tipoNota == TipoNota.HIPOTESE
                        ChipEscolha("Hipótese", ehHipotese, { tipoNotaNome = TipoNota.HIPOTESE.name })
                        val ehContradicao = tipoNota == TipoNota.CONTRADICAO
                        ChipEscolha("Contradição", ehContradicao, { tipoNotaNome = TipoNota.CONTRADICAO.name })
                    }
                    OutlinedTextField(textoNota, {
                        textoNota = it
                    }, label = { Text("Anotação") }, modifier = Modifier.fillMaxWidth())
                    if (sessao.perguntas.isNotEmpty()) {
                        Secao("Perguntas relacionadas")
                        sessao.perguntas.forEach { p ->
                            ChipEscolha(p.texto, p.id in citadas, {
                                citadas = if (p.id in citadas) citadas - p.id else citadas + p.id
                            })
                        }
                    }
                    Botao(enabled = textoNota.isNotBlank(), onClick = {
                        atualizar(sessaoComNota(sessao))
                        descartarNotaRascunho()
                    }) {
                        Text(
                            if (editandoNota == null) "Adicionar anotação" else "Salvar alteração",
                        )
                    }
                    if (editandoNota != null) {
                        BotaoTexto(onClick = ::descartarNotaRascunho) { Text("Cancelar edição") }
                    }
                    val perguntasPorId = remember(sessao.perguntas) { sessao.perguntas.asReversed().associateBy { it.id } }
                    sessao.notas.forEach { n ->
                        Cartao(recuo = 12.dp, espaco = 0.dp) {
                            Text(
                                if (n.tipo == TipoNota.HIPOTESE) "Hipótese" else "Contradição",
                                style = MaterialTheme.typography.labelLarge,
                            )
                            Text(n.texto)
                            n.citaPerguntas.mapNotNull(perguntasPorId::get).forEach { Text("↳ ${it.texto}") }
                            Row {
                                BotaoTexto(onClick = {
                                    textoNota = n.texto
                                    tipoNotaNome = n.tipo.name
                                    citadas = n.citaPerguntas
                                    notaEmEdicaoId = n.id
                                }) { Text("Editar") }
                                BotaoTexto(onClick = {
                                    atualizar(sessao.copy(notas = sessao.notas - n))
                                    if (editandoNota == n.id) descartarNotaRascunho()
                                }) { Text("Remover") }
                            }
                        }
                    }
                    Botao(onClick = {
                        if (textoNota.isNotBlank()) {
                            destinoPendente = DestinoPendenteAnalise.AVANCAR_DECISAO.name
                        } else {
                            atualizar(sessao.copy(etapa = Etapa.DECISAO))
                        }
                    }, modifier = Modifier.fillMaxWidth()) { Text("Seguir para decisão") }
                }

                Etapa.DECISAO -> {
                    Titulo("Decisão")
                    Text(
                        "Recusar-se a decidir sem dados essenciais é válido",
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    FormularioDecisao(
                        decisao = sessao.decisao,
                        onDecisao = { atualizar(sessao.copy(decisao = it), true) },
                        chaveRascunho = sessao.id,
                        rotuloConfianca = { "Confiança antes da contraprova: $it%" },
                        descricaoConfianca = { "Confiança antes da contraprova: $it por cento" },
                        avisoConfianca = alertaConfianca(caso, sessao),
                        condicaoRascunho = rascunhoCondicao,
                        onCondicaoRascunho = { rascunhoCondicao = it },
                    )
                    Botao(enabled = podeConcluir(sessao.decisao), onClick = {
                        if (temRascunhoCondicao) {
                            destinoPendente = DestinoPendenteAnalise.CONCLUIR_DECISAO.name
                        } else {
                            atualizar(sessao.avancarComDecisao(Etapa.CONTRAPROVA))
                        }
                    }, modifier = Modifier.fillMaxWidth()) { Text("Concluir decisão") }
                }

                Etapa.CONTRAPROVA, Etapa.RESULTADO, Etapa.CONCLUIDA -> Unit
            }
        }
    }
    val destinoAtual = destinoPendente?.let { nome -> DestinoPendenteAnalise.entries.find { it.name == nome } }
    destinoAtual?.let { destino ->
        val ehPergunta = destino == DestinoPendenteAnalise.VOLTAR_DOSSIE || destino == DestinoPendenteAnalise.AVANCAR_HIPOTESES
        val ehNota = destino == DestinoPendenteAnalise.VOLTAR_INVESTIGACAO || destino == DestinoPendenteAnalise.AVANCAR_DECISAO
        val tituloDialogo =
            when {
                ehPergunta -> "Pergunta ainda não enviada"
                ehNota -> "Anotação ainda não salva"
                else -> "Condição ainda não adicionada"
            }
        val mensagemDialogo =
            when {
                destino == DestinoPendenteAnalise.VOLTAR_DOSSIE -> {
                    "Você escreveu uma pergunta que ainda não foi enviada. Se sair agora, o texto será perdido."
                }

                destino == DestinoPendenteAnalise.AVANCAR_HIPOTESES -> {
                    "Você escreveu uma pergunta que ainda não foi enviada. Se continuar agora, o texto será perdido."
                }

                ehNota -> "Você escreveu uma anotação que ainda não foi adicionada à lista. Deseja salvá-la antes de continuar?"
                else -> "Você digitou uma condição que ainda não foi adicionada à lista. Deseja salvá-la antes de continuar?"
            }
        val etapaDestino =
            when (destino) {
                DestinoPendenteAnalise.VOLTAR_DOSSIE -> null
                DestinoPendenteAnalise.AVANCAR_HIPOTESES, DestinoPendenteAnalise.VOLTAR_HIPOTESES -> Etapa.HIPOTESES
                DestinoPendenteAnalise.VOLTAR_INVESTIGACAO -> Etapa.INVESTIGACAO
                DestinoPendenteAnalise.AVANCAR_DECISAO -> Etapa.DECISAO
                DestinoPendenteAnalise.CONCLUIR_DECISAO -> Etapa.CONTRAPROVA
            }
        val acaoSalvar: (() -> Unit)? =
            if (ehPergunta || etapaDestino == null) {
                null
            } else {
                {
                    destinoPendente = null
                    val base =
                        if (ehNota) {
                            sessaoComNota(sessao).also { descartarNotaRascunho() }
                        } else {
                            salvarCondicaoEmSessao(sessao)
                        }
                    atualizar(base.avancarComDecisao(etapaDestino))
                }
            }
        DialogoRascunhoPendente(
            titulo = tituloDialogo,
            mensagem = mensagemDialogo,
            onSalvarEContinuar = acaoSalvar,
            onDescartarEContinuar = {
                destinoPendente = null
                when {
                    ehPergunta -> pergunta = ""
                    ehNota -> descartarNotaRascunho()
                    else -> rascunhoCondicao = ""
                }
                if (etapaDestino == null) onDossie() else atualizar(sessao.avancarComDecisao(etapaDestino))
            },
            onContinuarEditando = { destinoPendente = null },
            rotuloDescartar = if (etapaDestino == null) "Descartar e sair" else "Descartar e continuar",
        )
    }
    if (folhaDossie) {
        FolhaDossieAnalise(
            caso = caso,
            onDispensar = { folhaDossie = false },
            onAbrirDossieCompleto = {
                folhaDossie = false
                dossieCompleto = true
            },
        )
    }
}

private fun SessaoAnalise.avancarComDecisao(etapa: Etapa): SessaoAnalise = copy(etapa = etapa, confiancaAntes = if (etapa == Etapa.CONTRAPROVA) decisao.confianca else confiancaAntes)

@Composable
private fun ResultadoNaAnalise(
    caso: Caso,
    sessao: SessaoAnalise,
    avaliador: Avaliador,
    modelo: AnaliseViewModel,
    scope: CoroutineScope,
    mensagemErro: String?,
    textoAcaoErro: String,
    aoTentarErro: () -> Unit,
    onInicio: () -> Unit,
    onDossie: () -> Unit,
    onMapaPontosCegos: (SessaoAnalise) -> Unit,
    onSecundaria: (() -> Unit)?,
    carregarMapaPontosCegos: (suspend (SessaoAnalise) -> MapaPontosCegos?)?,
) {
    Column(Modifier.fillMaxSize()) {
        mensagemErro?.let { mensagem ->
            BannerErroAnalise(
                mensagem = mensagem,
                textoAcao = textoAcaoErro,
                onAcao = aoTentarErro,
                modifier =
                    Modifier
                        .windowInsetsPadding(
                            WindowInsets.safeDrawing.only(
                                WindowInsetsSides.Top + WindowInsetsSides.Horizontal,
                            ),
                        ).padding(horizontal = 20.dp, vertical = 8.dp),
            )
        }
        Box(Modifier.weight(1f).fillMaxWidth()) {
            TelaResultado(
                caso = caso,
                sessao = sessao,
                avaliador = avaliador,
                onSessao = { modelo.atualizar(it) },
                onConcluir = {
                    if (sessao.etapa == Etapa.CONCLUIDA) {
                        onInicio()
                    } else {
                        scope.launch {
                            val concluida =
                                sessao.copy(
                                    etapa = Etapa.CONCLUIDA,
                                    atualizadaEm = System.currentTimeMillis(),
                                )
                            modelo.atualizar(concluida)
                            if (modelo.salvarAntesDeSair() != null) onInicio()
                        }
                    }
                },
                onDossie = {
                    modelo.limparErrosIa()
                    onDossie()
                },
                somenteLeitura = sessao.etapa == Etapa.CONCLUIDA && sessao.avaliacao != null,
                onMapaPontosCegos = {
                    scope.launch {
                        val salva = modelo.salvarAntesDeSair() ?: return@launch
                        onMapaPontosCegos(salva)
                    }
                },
                onSecundaria = onSecundaria,
                carregarMapaPontosCegos = carregarMapaPontosCegos,
                modelo = modelo,
            )
        }
    }
}

@Composable
private fun ConteudoInvestigacao(
    caso: Caso,
    sessao: SessaoAnalise,
    investigador: Investigador,
    pergunta: String,
    onPergunta: (String) -> Unit,
    carregando: Boolean,
    erro: ErroIa?,
    onInvestigar: () -> Unit,
    onCancelar: () -> Unit,
    onSecundaria: (() -> Unit)?,
    onAvancar: () -> Unit,
) {
    val fatosPorId = remember(caso.fatosOcultos) { caso.fatosOcultos.asReversed().associateBy { it.id } }
    val tintas = LocalTintas.current
    Titulo("Investigar")
    OutlinedTextField(
        pergunta,
        onPergunta,
        label = { Text("Faça uma pergunta sobre o caso") },
        modifier = Modifier.fillMaxWidth(),
    )
    investigador.sugestoes(caso, sessao).forEach { sugestao ->
        SuggestionChip(onClick = { onPergunta(sugestao) }, label = { Text(sugestao, Modifier.padding(vertical = Espacamento.sm)) })
    }
    Botao(enabled = !carregando && pergunta.isNotBlank(), onClick = onInvestigar) {
        Text(if (carregando) "Investigando…" else "Perguntar")
    }
    if (carregando) BotaoTexto(onClick = onCancelar) { Text("Cancelar") }
    erro?.let { PainelErroIa(it, onTentarDeNovo = onInvestigar, onSecundaria = onSecundaria) }
    sessao.perguntas.forEach { p ->
        Cartao {
            Text("Você perguntou", style = MaterialTheme.typography.labelLarge)
            Text(p.texto)
            Text("Resposta", style = MaterialTheme.typography.labelLarge)
            Text(p.resposta)
            p.fatosLiberados.mapNotNull(fatosPorId::get).forEach {
                Text("Fato novo · ${it.descricao}", color = tintas.fato)
            }
        }
    }
    Botao(onClick = onAvancar, modifier = Modifier.fillMaxWidth()) { Text("Seguir para hipóteses") }
}
