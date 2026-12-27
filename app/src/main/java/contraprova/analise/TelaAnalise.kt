package contraprova.analise

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import contraprova.caso.ArquivoCasos
import contraprova.caso.Caso
import contraprova.caso.FolhaDossieAnalise
import contraprova.caso.TelaDossie
import contraprova.ia.ErroIa
import contraprova.ia.TipoErroIa
import contraprova.progresso.MapaPontosCegos
import contraprova.progresso.RegistrarTempoAtivo
import contraprova.ui.DialogoRascunhoPendente
import contraprova.ui.EstadoCarregamento
import contraprova.ui.PainelErroIa
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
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
    val modelo =
        viewModel<AnaliseViewModel>(
            key = "analise-${inicial.id}",
            factory =
                remember(arquivo, inicial.id) {
                    AnaliseViewModel.Factory(arquivo, inicial)
                },
        )
    val estado by modelo.estado.collectAsState()
    val sessao = estado.sessao
    val scope = rememberCoroutineScope()
    var pergunta by rememberSaveable { mutableStateOf("") }
    val carregando = estado.carregando
    var investigacaoPendente by remember { mutableStateOf<Job?>(null) }
    var rodadaInvestigacao by remember { mutableIntStateOf(0) }
    var erro by remember { mutableStateOf<ErroIa?>(null) }
    var textoNota by rememberSaveable { mutableStateOf("") }
    var tipoNotaNome by rememberSaveable { mutableStateOf(TipoNota.HIPOTESE.name) }
    var citadas by rememberSaveable { mutableStateOf(listOf<String>()) }
    var notaEmEdicaoId by rememberSaveable { mutableStateOf("") }
    var rascunhoCondicao by rememberSaveable(inicial.id) { mutableStateOf("") }
    var destinoPendente by rememberSaveable(inicial.id) { mutableStateOf<String?>(null) }
    var folhaDossie by remember { mutableStateOf(false) }
    var dossieCompleto by remember { mutableStateOf(false) }
    val tipoNota = TipoNota.entries.find { it.name == tipoNotaNome } ?: TipoNota.HIPOTESE
    val editandoNota = notaEmEdicaoId.ifBlank { null }
    val temRascunhoCondicao =
        sessao.etapa == Etapa.DECISAO &&
            sessao.decisao.opcao == OpcaoDecisao.APROVAR_COM_CONDICOES &&
            rascunhoCondicao.isNotBlank()
    LaunchedEffect(inicial.id) { modelo.restaurar(inicial.id, inicial) }
    RegistrarTempoAtivo(inicial.id)

    fun atualizar(
        nova: SessaoAnalise,
        debounce: Boolean = false,
    ) = modelo.atualizar(nova, if (debounce) 500 else 0)

    fun salvarNotaEmSessao(base: SessaoAnalise): SessaoAnalise {
        val nota =
            Nota(
                editandoNota ?: UUID.randomUUID().toString(),
                tipoNota,
                textoNota.trim(),
                citadas,
                System.currentTimeMillis(),
            )
        val notas =
            if (editandoNota == null) {
                base.notas + nota
            } else {
                base.notas.map { if (it.id == editandoNota) nota else it }
            }
        textoNota = ""
        citadas = emptyList()
        notaEmEdicaoId = ""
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
        return base.copy(
            decisao = base.decisao.copy(condicoes = base.decisao.condicoes + texto),
        )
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
                iaAtiva =
                    investigacaoPendente?.isActive == true,
            )
        ) {
            AcaoVoltarAnalise.FECHAR_FOLHA -> folhaDossie = false
            AcaoVoltarAnalise.CANCELAR_IA -> investigacaoPendente?.cancel()
            AcaoVoltarAnalise.ETAPA_HIPOTESES ->
                if (temRascunhoCondicao) {
                    destinoPendente = DestinoPendenteAnalise.VOLTAR_HIPOTESES.name
                } else {
                    atualizar(sessao.copy(etapa = Etapa.HIPOTESES))
                }
            AcaoVoltarAnalise.ETAPA_INVESTIGACAO ->
                if (textoNota.isNotBlank()) {
                    destinoPendente = DestinoPendenteAnalise.VOLTAR_INVESTIGACAO.name
                } else {
                    atualizar(sessao.copy(etapa = Etapa.INVESTIGACAO))
                }
            AcaoVoltarAnalise.IR_DOSSIE ->
                if (sessao.etapa == Etapa.INVESTIGACAO && pergunta.isNotBlank()) {
                    destinoPendente = DestinoPendenteAnalise.VOLTAR_DOSSIE.name
                } else {
                    onDossie()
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
                    onSessao = ::atualizar,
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
                    Text(
                        "Investigar",
                        style = MaterialTheme.typography.headlineMedium,
                        modifier =
                            Modifier.semantics {
                                heading()
                            },
                    )
                    OutlinedTextField(pergunta, {
                        pergunta = it
                    }, label = {
                        Text("Faça uma pergunta sobre o caso")
                    }, modifier = Modifier.fillMaxWidth())
                    investigador.sugestoes(caso, sessao).forEach { sugestao ->
                        SuggestionChip(onClick = {
                            pergunta =
                                sugestao
                        }, label = { Text(sugestao) })
                    }

                    fun investigar() {
                        val texto = pergunta.trim()
                        if (texto.isBlank() || investigacaoPendente?.isActive == true) return
                        val minha = ++rodadaInvestigacao
                        modelo.marcarOperacao(true)
                        erro = null
                        investigacaoPendente =
                            scope.launch {
                                try {
                                    val resposta =
                                        investigador.perguntar(
                                            caso,
                                            modelo.estado.value.sessao,
                                            texto,
                                        )
                                    if (minha != rodadaInvestigacao) return@launch
                                    val atual = modelo.estado.value.sessao
                                    atualizar(atual.copy(perguntas = atual.perguntas + resposta))
                                    if (minha != rodadaInvestigacao) return@launch
                                    pergunta = ""
                                    erro = null
                                } catch (e: CancellationException) {
                                    throw e
                                } catch (e: ErroIa) {
                                    if (minha == rodadaInvestigacao) erro = e
                                } catch (_: Exception) {
                                    if (minha ==
                                        rodadaInvestigacao
                                    ) {
                                        erro =
                                            ErroIa(
                                                "Não foi possível responder. Tente novamente.",
                                                TipoErroIa.OUTRO,
                                            )
                                    }
                                } finally {
                                    if (minha == rodadaInvestigacao) {
                                        modelo.marcarOperacao(false)
                                        investigacaoPendente = null
                                    }
                                }
                            }
                    }
                    Button(enabled = !carregando && pergunta.isNotBlank(), onClick = ::investigar) {
                        Text(if (carregando) "Investigando…" else "Perguntar")
                    }
                    if (carregando) {
                        TextButton(onClick = {
                            investigacaoPendente?.cancel()
                        }) { Text("Cancelar") }
                    }
                    erro?.let {
                        PainelErroIa(it, onTentarDeNovo = ::investigar, onSecundaria = onSecundaria)
                    }
                    sessao.perguntas.forEach { p ->
                        Card(Modifier.fillMaxWidth()) {
                            Column(
                                Modifier.padding(16.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                Text("Você perguntou", style = MaterialTheme.typography.labelLarge)
                                Text(p.texto)
                                Text("Resposta", style = MaterialTheme.typography.labelLarge)
                                Text(p.resposta)
                                p.fatosLiberados
                                    .mapNotNull { id ->
                                        caso.fatosOcultos.find {
                                            it.id ==
                                                id
                                        }
                                    }.forEach {
                                        Text(
                                            "Fato novo · ${it.descricao}",
                                            color = MaterialTheme.colorScheme.primary,
                                        )
                                    }
                            }
                        }
                    }
                    Button(onClick = {
                        if (pergunta.isNotBlank()) {
                            destinoPendente = DestinoPendenteAnalise.AVANCAR_HIPOTESES.name
                        } else {
                            atualizar(sessao.copy(etapa = Etapa.HIPOTESES))
                        }
                    }, modifier = Modifier.fillMaxWidth()) { Text("Seguir para hipóteses") }
                }
                Etapa.HIPOTESES -> {
                    Text(
                        "Hipóteses e contradições",
                        style = MaterialTheme.typography.headlineMedium,
                        modifier =
                            Modifier.semantics {
                                heading()
                            },
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FilterChip(
                            tipoNota == TipoNota.HIPOTESE,
                            {
                                tipoNotaNome = TipoNota.HIPOTESE.name
                            },
                            { Text("Hipótese") },
                        )
                        FilterChip(
                            tipoNota == TipoNota.CONTRADICAO,
                            {
                                tipoNotaNome =
                                    TipoNota.CONTRADICAO.name
                            },
                            { Text("Contradição") },
                        )
                    }
                    OutlinedTextField(textoNota, {
                        textoNota = it
                    }, label = { Text("Anotação") }, modifier = Modifier.fillMaxWidth())
                    if (sessao.perguntas.isNotEmpty()) {
                        Text("Perguntas relacionadas")
                        sessao.perguntas.forEach { p ->
                            FilterChip(p.id in citadas, {
                                citadas =
                                    if (p.id in
                                        citadas
                                    ) {
                                        citadas - p.id
                                    } else {
                                        citadas + p.id
                                    }
                            }, { Text(p.texto) })
                        }
                    }
                    Button(enabled = textoNota.isNotBlank(), onClick = {
                        val nota =
                            Nota(
                                editandoNota ?: UUID.randomUUID().toString(),
                                tipoNota,
                                textoNota.trim(),
                                citadas,
                                System.currentTimeMillis(),
                            )
                        val notas =
                            if (editandoNota ==
                                null
                            ) {
                                sessao.notas + nota
                            } else {
                                sessao.notas.map {
                                    if (it.id ==
                                        editandoNota
                                    ) {
                                        nota
                                    } else {
                                        it
                                    }
                                }
                            }
                        atualizar(sessao.copy(notas = notas))
                        textoNota = ""
                        citadas = emptyList()
                        notaEmEdicaoId =
                            ""
                    }) {
                        Text(
                            if (editandoNota ==
                                null
                            ) {
                                "Adicionar anotação"
                            } else {
                                "Salvar alteração"
                            },
                        )
                    }
                    if (editandoNota !=
                        null
                    ) {
                        TextButton(onClick = {
                            notaEmEdicaoId = ""
                            textoNota = ""
                            citadas =
                                emptyList()
                        }) { Text("Cancelar edição") }
                    }
                    sessao.notas.forEach { n ->
                        Card(Modifier.fillMaxWidth()) {
                            Column(Modifier.padding(12.dp)) {
                                Text(
                                    if (n.tipo ==
                                        TipoNota.HIPOTESE
                                    ) {
                                        "Hipótese"
                                    } else {
                                        "Contradição"
                                    },
                                    style = MaterialTheme.typography.labelLarge,
                                )
                                Text(n.texto)
                                n.citaPerguntas
                                    .mapNotNull { id ->
                                        sessao.perguntas.find {
                                            it.id ==
                                                id
                                        }
                                    }.forEach { Text("↳ ${it.texto}") }
                                Row {
                                    TextButton(onClick = {
                                        textoNota =
                                            n.texto
                                        tipoNotaNome = n.tipo.name
                                        citadas = n.citaPerguntas
                                        notaEmEdicaoId =
                                            n.id
                                    }) { Text("Editar") }
                                    TextButton(onClick = {
                                        atualizar(
                                            sessao.copy(
                                                notas =
                                                    sessao.notas - n,
                                            ),
                                        )
                                        if (editandoNota ==
                                            n.id
                                        ) {
                                            notaEmEdicaoId = ""
                                            textoNota = ""
                                            citadas =
                                                emptyList()
                                        }
                                    }) { Text("Remover") }
                                }
                            }
                        }
                    }
                    Button(onClick = {
                        if (textoNota.isNotBlank()) {
                            destinoPendente = DestinoPendenteAnalise.AVANCAR_DECISAO.name
                        } else {
                            atualizar(sessao.copy(etapa = Etapa.DECISAO))
                        }
                    }, modifier = Modifier.fillMaxWidth()) { Text("Seguir para decisão") }
                }
                Etapa.DECISAO -> {
                    Text(
                        "Decisão",
                        style = MaterialTheme.typography.headlineMedium,
                        modifier =
                            Modifier.semantics {
                                heading()
                            },
                    )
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
                    Button(enabled = podeConcluir(sessao.decisao), onClick = {
                        if (temRascunhoCondicao) {
                            destinoPendente = DestinoPendenteAnalise.CONCLUIR_DECISAO.name
                        } else {
                            atualizar(
                                sessao.copy(
                                    etapa = Etapa.CONTRAPROVA,
                                    confiancaAntes = sessao.decisao.confianca,
                                ),
                            )
                        }
                    }, modifier = Modifier.fillMaxWidth()) { Text("Concluir decisão") }
                }
                Etapa.CONTRAPROVA, Etapa.RESULTADO, Etapa.CONCLUIDA -> Unit
            }
        }
    }
    val destinoAtual = destinoPendente?.let { nome -> DestinoPendenteAnalise.entries.find { it.name == nome } }
    destinoAtual?.let { destino ->
        val ehPergunta =
            destino == DestinoPendenteAnalise.VOLTAR_DOSSIE ||
                destino == DestinoPendenteAnalise.AVANCAR_HIPOTESES
        val ehNota =
            destino == DestinoPendenteAnalise.VOLTAR_INVESTIGACAO ||
                destino == DestinoPendenteAnalise.AVANCAR_DECISAO
        val tituloDialogo =
            when {
                ehPergunta -> "Pergunta ainda não enviada"
                ehNota -> "Anotação ainda não salva"
                else -> "Condição ainda não adicionada"
            }
        val mensagemDialogo =
            when {
                destino == DestinoPendenteAnalise.VOLTAR_DOSSIE ->
                    "Você escreveu uma pergunta que ainda não foi enviada. Se sair agora, o texto será perdido."
                destino == DestinoPendenteAnalise.AVANCAR_HIPOTESES ->
                    "Você escreveu uma pergunta que ainda não foi enviada. Se continuar agora, o texto será perdido."
                ehNota ->
                    "Você escreveu uma anotação que ainda não foi adicionada à lista. Deseja salvá-la antes de continuar?"
                else ->
                    "Você digitou uma condição que ainda não foi adicionada à lista. Deseja salvá-la antes de continuar?"
            }
        val acaoSalvar: (() -> Unit)? =
            if (ehPergunta) {
                null
            } else {
                {
                    destinoPendente = null
                    when (destino) {
                        DestinoPendenteAnalise.VOLTAR_INVESTIGACAO ->
                            atualizar(salvarNotaEmSessao(sessao).copy(etapa = Etapa.INVESTIGACAO))
                        DestinoPendenteAnalise.AVANCAR_DECISAO ->
                            atualizar(salvarNotaEmSessao(sessao).copy(etapa = Etapa.DECISAO))
                        DestinoPendenteAnalise.VOLTAR_HIPOTESES ->
                            atualizar(salvarCondicaoEmSessao(sessao).copy(etapa = Etapa.HIPOTESES))
                        DestinoPendenteAnalise.CONCLUIR_DECISAO -> {
                            val comCondicao = salvarCondicaoEmSessao(sessao)
                            atualizar(
                                comCondicao.copy(
                                    etapa = Etapa.CONTRAPROVA,
                                    confiancaAntes = comCondicao.decisao.confianca,
                                ),
                            )
                        }
                        DestinoPendenteAnalise.VOLTAR_DOSSIE,
                        DestinoPendenteAnalise.AVANCAR_HIPOTESES,
                        -> Unit
                    }
                }
            }
        DialogoRascunhoPendente(
            titulo = tituloDialogo,
            mensagem = mensagemDialogo,
            onSalvarEContinuar = acaoSalvar,
            onDescartarEContinuar = {
                destinoPendente = null
                when (destino) {
                    DestinoPendenteAnalise.VOLTAR_DOSSIE -> {
                        pergunta = ""
                        onDossie()
                    }
                    DestinoPendenteAnalise.AVANCAR_HIPOTESES -> {
                        pergunta = ""
                        atualizar(sessao.copy(etapa = Etapa.HIPOTESES))
                    }
                    DestinoPendenteAnalise.VOLTAR_INVESTIGACAO -> {
                        descartarNotaRascunho()
                        atualizar(sessao.copy(etapa = Etapa.INVESTIGACAO))
                    }
                    DestinoPendenteAnalise.AVANCAR_DECISAO -> {
                        descartarNotaRascunho()
                        atualizar(sessao.copy(etapa = Etapa.DECISAO))
                    }
                    DestinoPendenteAnalise.VOLTAR_HIPOTESES -> {
                        rascunhoCondicao = ""
                        atualizar(sessao.copy(etapa = Etapa.HIPOTESES))
                    }
                    DestinoPendenteAnalise.CONCLUIR_DECISAO -> {
                        rascunhoCondicao = ""
                        atualizar(
                            sessao.copy(
                                etapa = Etapa.CONTRAPROVA,
                                confiancaAntes = sessao.decisao.confianca,
                            ),
                        )
                    }
                }
            },
            onContinuarEditando = { destinoPendente = null },
            rotuloDescartar =
                if (destino == DestinoPendenteAnalise.VOLTAR_DOSSIE) {
                    "Descartar e sair"
                } else {
                    "Descartar e continuar"
                },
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
