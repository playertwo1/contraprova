package contraprova.analise

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.viewModel
import contraprova.caso.Caso
import contraprova.caso.FolhaDossieAnalise
import contraprova.ia.ErroIa
import contraprova.ia.TipoErroIa
import contraprova.ui.LocalCoresContraprova
import contraprova.ui.PainelErroIa
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

private data class EstadoContraprova(
    val contraprova: Contraprova? = null,
    val carregando: Boolean = false,
    val erro: ErroIa? = null,
)

private class ContraprovaViewModel(
    inicial: Contraprova?,
) : ViewModel() {
    private val _estado = MutableStateFlow(EstadoContraprova(contraprova = inicial))
    val estado: StateFlow<EstadoContraprova> = _estado.asStateFlow()
    private var job: Job? = null
    private var geracao = 0
    private var aoSessao: ((SessaoAnalise) -> Unit)? = null

    fun definirAoSessao(callback: ((SessaoAnalise) -> Unit)?) {
        aoSessao = callback
    }

    fun sincronizar(contraprova: Contraprova?) {
        if (contraprova != null && _estado.value.contraprova == null) {
            _estado.value = _estado.value.copy(contraprova = contraprova)
        }
    }

    fun gerar(
        caso: Caso,
        sessao: SessaoAnalise,
        contraditor: Contraditor,
    ) {
        if (_estado.value.carregando || job?.isActive == true) return
        val minha = ++geracao
        _estado.value = _estado.value.copy(carregando = true, erro = null)
        job =
            viewModelScope.launch {
                try {
                    val gerada = contraditor.gerar(caso, sessao)
                    if (minha != geracao) return@launch
                    _estado.value = _estado.value.copy(contraprova = gerada)
                    val atualizada =
                        sessao.copy(
                            contraprova = gerada,
                            atualizadaEm = System.currentTimeMillis(),
                        )
                    aoSessao?.invoke(atualizada)
                } catch (e: CancellationException) {
                    if (minha == geracao && _estado.value.contraprova == null) {
                        _estado.value =
                            _estado.value.copy(
                                erro = ErroIa("A contraprova foi cancelada. Tente de novo.", TipoErroIa.OUTRO),
                            )
                    }
                    throw e
                } catch (e: ErroIa) {
                    if (minha == geracao) _estado.value = _estado.value.copy(erro = e)
                } catch (_: Exception) {
                    if (minha == geracao) {
                        _estado.value =
                            _estado.value.copy(
                                erro =
                                    ErroIa(
                                        "Não foi possível preparar a contraprova. Tente novamente.",
                                        TipoErroIa.OUTRO,
                                    ),
                            )
                    }
                } finally {
                    if (minha == geracao) {
                        _estado.value = _estado.value.copy(carregando = false)
                        job = null
                    }
                }
            }
    }

    fun cancelar() {
        job?.cancel()
    }
}

@Composable
fun TelaContraprova(
    caso: Caso,
    sessao: SessaoAnalise,
    contraditor: Contraditor,
    onSessao: (SessaoAnalise) -> Unit,
    onResposta: (SessaoAnalise) -> Unit,
    onInicio: () -> Unit,
    onSecundaria: (() -> Unit)? = null,
    onAbrirDossieCompleto: (() -> Unit)? = null,
    modelo: AnaliseViewModel? = null,
) {
    val foco = LocalFocusManager.current
    val modeloLocal =
        if (modelo == null) {
            viewModel<ContraprovaViewModel>(
                key = "contraprova-${sessao.id}",
                factory =
                    remember(sessao.id) {
                        object : ViewModelProvider.Factory {
                            @Suppress("UNCHECKED_CAST")
                            override fun <T : ViewModel> create(modelClass: Class<T>): T = ContraprovaViewModel(sessao.contraprova) as T
                        }
                    },
            )
        } else {
            null
        }
    DisposableEffect(modeloLocal, onSessao) {
        modeloLocal?.definirAoSessao(onSessao)
        onDispose { modeloLocal?.definirAoSessao(null) }
    }
    LaunchedEffect(modeloLocal, sessao.contraprova) {
        modeloLocal?.sincronizar(sessao.contraprova)
    }
    val estadoAnalise = modelo?.estado?.collectAsState()?.value
    val estadoLocal = modeloLocal?.estado?.collectAsState()?.value
    val contraprova =
        if (modelo != null) {
            estadoAnalise?.sessao?.contraprova ?: sessao.contraprova
        } else {
            estadoLocal?.contraprova ?: sessao.contraprova
        }
    val carregando =
        if (modelo != null) {
            estadoAnalise?.carregandoContraprova == true
        } else {
            estadoLocal?.carregando == true
        }
    val erro =
        if (modelo != null) {
            estadoAnalise?.erroContraprova
        } else {
            estadoLocal?.erro
        }
    var folhaDossie by remember { mutableStateOf(false) }
    var escolha by rememberSaveable(sessao.id) {
        mutableStateOf<Escolha?>(sessao.resposta?.escolha)
    }
    var argumento by rememberSaveable(sessao.id) {
        mutableStateOf(sessao.resposta?.argumento.orEmpty())
    }
    var naoTinhaPensado by rememberSaveable(sessao.id) {
        mutableStateOf(
            sessao.resposta?.naoTinhaPensado == true,
        )
    }
    val decisaoInicial = sessao.resposta?.novaDecisao ?: sessao.decisao
    var opcaoDecisaoNome by rememberSaveable(sessao.id) {
        mutableStateOf(decisaoInicial.opcao?.name.orEmpty())
    }
    var justificativaNova by rememberSaveable(sessao.id) {
        mutableStateOf(decisaoInicial.justificativa)
    }
    var condicoesNovas by rememberSaveable(sessao.id) { mutableStateOf(decisaoInicial.condicoes) }
    var confiancaNova by rememberSaveable(sessao.id) { mutableIntStateOf(decisaoInicial.confianca) }
    var rascunhoCondicao by rememberSaveable(sessao.id) { mutableStateOf("") }
    var confirmarRascunhoCondicao by rememberSaveable(sessao.id) { mutableStateOf(false) }
    var confirmarSaida by rememberSaveable(sessao.id) { mutableStateOf(false) }
    val decisao =
        Decisao(
            opcaoDecisaoNome.takeIf(String::isNotEmpty)?.let(OpcaoDecisao::valueOf),
            justificativaNova,
            condicoesNovas,
            confiancaNova,
        )
    val temRascunho =
        temRascunhoContraprova(
            sessao = sessao,
            escolha = escolha,
            argumento = argumento,
            naoTinhaPensado = naoTinhaPensado,
            decisaoRevisada = decisao,
            rascunhoCondicao = rascunhoCondicao,
        )
    val statusSalvamento =
        statusSalvamentoContraprova(
            salvando = estadoAnalise?.salvando == true,
            erroRecuperacao = estadoAnalise?.erroRecuperacao,
            erro = estadoAnalise?.erro,
            temRascunho = temRascunho,
        )
    val statusComErro = estadoAnalise?.erro != null || estadoAnalise?.erroRecuperacao != null

    fun gerar() {
        if (modelo != null) {
            modelo.gerarContraprova(caso, contraditor)
        } else {
            modeloLocal?.gerar(caso, sessao, contraditor)
        }
    }

    fun cancelarGeracao() {
        if (modelo != null) {
            modelo.cancelarContraprova()
        } else {
            modeloLocal?.cancelar()
        }
    }

    fun enviarResposta(decisaoFinal: Decisao) {
        foco.clearFocus()
        val nova =
            sessao.copy(
                contraprova = contraprova ?: sessao.contraprova,
                etapa = Etapa.RESULTADO,
                resposta =
                    RespostaContraprova(
                        escolha!!,
                        argumento.trim(),
                        if (escolha == Escolha.REVISO) decisaoFinal else null,
                        naoTinhaPensado,
                        System.currentTimeMillis(),
                    ),
                atualizadaEm = System.currentTimeMillis(),
            )
        onResposta(nova)
    }

    LaunchedEffect(sessao.id, contraprova) {
        if (contraprova == null && erro == null && !carregando) {
            gerar()
        }
    }

    fun voltarOuCancelar() {
        when (
            resolverVoltarAnalise(
                Etapa.CONTRAPROVA,
                folhaAberta = folhaDossie,
                iaAtiva = carregando,
            )
        ) {
            AcaoVoltarAnalise.FECHAR_FOLHA -> folhaDossie = false
            AcaoVoltarAnalise.CANCELAR_IA -> cancelarGeracao()
            else ->
                if (temRascunho) {
                    confirmarSaida = true
                } else {
                    onInicio()
                }
        }
    }
    BackHandler { voltarOuCancelar() }

    Column(Modifier.fillMaxSize().safeDrawingPadding().imePadding()) {
        CabecalhoEtapaAnalise(
            etapa = Etapa.CONTRAPROVA,
            onVoltar = ::voltarOuCancelar,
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
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Text(
                "Contraprova",
                style = MaterialTheme.typography.headlineMedium,
                modifier =
                    Modifier.semantics {
                        heading()
                    },
            )
            Text(
                "${caso.empresa.nomeFantasia} · caso fictício",
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Card(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        "Sua posição · ${sessao.decisao.confianca}%",
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Text(
                        rotuloDecisao(sessao.decisao),
                        style = MaterialTheme.typography.titleMedium,
                    )
                }
            }
            if (carregando) {
                CircularProgressIndicator()
                Text("Preparando a contraprova…")
                TextButton(onClick = ::cancelarGeracao) { Text("Cancelar") }
            }
            erro?.let { PainelErroIa(it, onTentarDeNovo = ::gerar, onSecundaria = onSecundaria) }
            contraprova?.let { cp ->
                Card(
                    Modifier.fillMaxWidth(),
                    colors =
                        CardDefaults.cardColors(
                            containerColor = MaterialTheme.colorScheme.primaryContainer,
                        ),
                ) {
                    Column(
                        Modifier.padding(18.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Text(
                            "Tese oposta",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold,
                        )
                        Text(cp.teseOposta)
                        cp.argumentos.forEachIndexed { i, texto -> Text("${i + 1}. $texto") }
                    }
                }
                Card(
                    Modifier.fillMaxWidth(),
                    colors =
                        CardDefaults.cardColors(
                            containerColor = LocalCoresContraprova.current.successContainer,
                        ),
                ) {
                    Column(
                        Modifier.padding(18.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Text(
                            "Fato novo",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold,
                        )
                        Text(cp.fatoNovo)
                    }
                }
                OutlinedButton(
                    onClick = {
                        naoTinhaPensado = !naoTinhaPensado
                    },
                    modifier = Modifier.fillMaxWidth(),
                    colors =
                        ButtonDefaults.outlinedButtonColors(
                            containerColor = if (naoTinhaPensado) MaterialTheme.colorScheme.secondaryContainer else MaterialTheme.colorScheme.surface,
                        ),
                ) {
                    Text(
                        if (naoTinhaPensado) "✓ Não tinha pensado nisso" else "Não tinha pensado nisso",
                    )
                }
                Text(
                    "Como você responde?",
                    style = MaterialTheme.typography.titleLarge,
                    modifier =
                        Modifier.semantics {
                            heading()
                        },
                )
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(selected = escolha == Escolha.SUSTENTO, onClick = {
                        escolha =
                            Escolha.SUSTENTO
                    }, label = { Text("Sustento") })
                    FilterChip(selected = escolha == Escolha.REVISO, onClick = {
                        escolha =
                            Escolha.REVISO
                    }, label = { Text("Reviso") })
                }
                OutlinedTextField(argumento, {
                    argumento = it
                }, modifier = Modifier.fillMaxWidth(), minLines = 3, label = {
                    Text("Seu argumento (mínimo 30 caracteres)")
                })
                if (escolha == Escolha.REVISO) {
                    Text(
                        "Nova decisão",
                        style = MaterialTheme.typography.titleMedium,
                        modifier =
                            Modifier.semantics {
                                heading()
                            },
                    )
                    FormularioDecisao(
                        decisao = decisao,
                        onDecisao = { nova ->
                            opcaoDecisaoNome = nova.opcao?.name.orEmpty()
                            justificativaNova = nova.justificativa
                            condicoesNovas = nova.condicoes
                            confiancaNova = nova.confianca
                        },
                        chaveRascunho = sessao.id,
                        rotuloCondicao = "Nova condição",
                        rotuloConfianca = { "Confiança: $it%" },
                        descricaoConfianca = { "Confiança: $it por cento" },
                        condicaoRascunho = rascunhoCondicao,
                        onCondicaoRascunho = { rascunhoCondicao = it },
                    )
                }
                Button(
                    enabled = podeEnviarResposta(escolha, argumento, decisao),
                    modifier = Modifier.fillMaxWidth(),
                    onClick = {
                        val temRascunho =
                            escolha == Escolha.REVISO &&
                                decisao.opcao == OpcaoDecisao.APROVAR_COM_CONDICOES &&
                                rascunhoCondicao.isNotBlank()
                        if (temRascunho) {
                            confirmarRascunhoCondicao = true
                        } else {
                            enviarResposta(decisao)
                        }
                    },
                ) { Text("Enviar resposta") }
            }
            Spacer(Modifier.height(12.dp))
        }
    }
    if (confirmarRascunhoCondicao) {
        DialogoRascunhoPendente(
            titulo = "Condição ainda não adicionada",
            mensagem = "Você digitou uma condição que ainda não foi adicionada à lista. Deseja salvá-la antes de continuar?",
            onSalvarEContinuar = {
                confirmarRascunhoCondicao = false
                val texto = rascunhoCondicao.trim()
                val novas = condicoesNovas + texto
                condicoesNovas = novas
                rascunhoCondicao = ""
                enviarResposta(decisao.copy(condicoes = novas))
            },
            onDescartarEContinuar = {
                confirmarRascunhoCondicao = false
                rascunhoCondicao = ""
                enviarResposta(decisao)
            },
            onContinuarEditando = { confirmarRascunhoCondicao = false },
        )
    }
    if (confirmarSaida) {
        DialogoRascunhoPendente(
            titulo = "Sair sem enviar a resposta?",
            mensagem =
                "Você começou a escrever sua resposta à contraprova. Se sair agora, o rascunho será perdido.",
            onDescartarEContinuar = {
                confirmarSaida = false
                onInicio()
            },
            onContinuarEditando = { confirmarSaida = false },
            rotuloDescartar = "Descartar e sair",
        )
    }
    if (folhaDossie) {
        FolhaDossieAnalise(
            caso = caso,
            onDispensar = { folhaDossie = false },
            onAbrirDossieCompleto =
                onAbrirDossieCompleto?.let { abrir ->
                    {
                        folhaDossie = false
                        abrir()
                    }
                },
        )
    }
}
