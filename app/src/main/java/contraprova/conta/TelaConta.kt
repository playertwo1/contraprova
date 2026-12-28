package contraprova.conta

import android.content.ActivityNotFoundException
import android.content.Intent
import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.viewModel
import contraprova.dados.ConfigApp
import contraprova.dados.RegistroFalhas
import contraprova.dados.RepositorioConfig
import contraprova.dados.TipoProvedorIa
import contraprova.dados.alinharPapeisAoConectar
import contraprova.dados.aplicarProvedorEmTodos
import contraprova.ia.Conta
import contraprova.ia.ContaGemini
import contraprova.ia.ErroIa
import contraprova.ia.EstadoConta
import contraprova.ui.BotaoVoltarPadrao
import contraprova.ui.Espacamento
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

internal data class EstadoLogin(
    val ocupado: Boolean = false,
    val erro: String? = null,
    val concluido: Boolean = false,
    val uriNavegadorPendente: Uri? = null,
)

internal class LoginContaViewModel(
    private val conta: Conta,
) : ViewModel() {
    var estado by mutableStateOf(EstadoLogin())
        private set

    private val emPrimeiroPlano = MutableStateFlow(false)
    private var trabalhoLogin: Job? = null
    private var tentativaAtual = 0

    fun atualizarPrimeiroPlano(ativo: Boolean) {
        emPrimeiroPlano.value = ativo
    }

    fun entrar() {
        if (estado.ocupado) return
        val tentativa = ++tentativaAtual
        estado = EstadoLogin(ocupado = true)
        trabalhoLogin =
            viewModelScope.launch {
                try {
                    conta.entrarComChatGpt(
                        aguardarRetorno = { emPrimeiroPlano.first { it } },
                        abrirNavegador = { uri ->
                            if (tentativa == tentativaAtual) {
                                estado = estado.copy(uriNavegadorPendente = uri)
                            }
                        },
                    )
                    if (tentativa == tentativaAtual) {
                        estado = EstadoLogin(concluido = true)
                    }
                } catch (e: ErroIa) {
                    if (tentativa == tentativaAtual) {
                        estado = EstadoLogin(erro = e.message ?: "Não foi possível entrar na conta.")
                    }
                } catch (e: CancellationException) {
                    throw e
                } catch (_: Exception) {
                    if (tentativa == tentativaAtual) {
                        estado = EstadoLogin(erro = "Não foi possível concluir a operação.")
                    }
                } finally {
                    if (tentativa == tentativaAtual) {
                        trabalhoLogin = null
                        if (estado.ocupado) {
                            estado = estado.copy(ocupado = false, uriNavegadorPendente = null)
                        }
                    }
                }
            }
    }

    fun registrarFalhaAoAbrirNavegador() {
        tentativaAtual++
        val job = trabalhoLogin
        trabalhoLogin = null
        estado = EstadoLogin(erro = "Nenhum navegador disponível para concluir o login.")
        job?.cancel()
    }

    fun cancelarLogin() {
        tentativaAtual++
        val job = trabalhoLogin
        trabalhoLogin = null
        estado = EstadoLogin()
        job?.cancel()
    }

    /** A tela consome a URI pendente uma única vez e abre o navegador com o Context atual. */
    fun consumirUriNavegador(): Uri? {
        val uri = estado.uriNavegadorPendente ?: return null
        estado = estado.copy(uriNavegadorPendente = null)
        return uri
    }

    /** A tela consome a conclusão uma única vez, evitando redirecionar ao reabrir a Conta. */
    fun consumirConcluido(): Boolean {
        if (!estado.concluido) return false
        estado = estado.copy(concluido = false)
        return true
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun TelaConta(
    conta: Conta,
    onConcluido: () -> Unit,
    onVoltar: (() -> Unit)? = null,
    contaGemini: ContaGemini? = null,
    repositorioConfig: RepositorioConfig? = null,
    aoAlterarConfig: (ConfigApp) -> Unit = {},
) {
    val scope = rememberCoroutineScope()
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val loginVm: LoginContaViewModel =
        viewModel(
            key = "login-conta",
            factory =
                remember(conta) {
                    object : ViewModelProvider.Factory {
                        @Suppress("UNCHECKED_CAST")
                        override fun <T : ViewModel> create(modelClass: Class<T>): T = LoginContaViewModel(conta) as T
                    }
                },
        )
    DisposableEffect(lifecycleOwner) {
        val observer =
            LifecycleEventObserver { _, event ->
                when (event) {
                    Lifecycle.Event.ON_RESUME -> loginVm.atualizarPrimeiroPlano(true)
                    Lifecycle.Event.ON_PAUSE -> loginVm.atualizarPrimeiroPlano(false)
                    else -> Unit
                }
            }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
            loginVm.atualizarPrimeiroPlano(false)
        }
    }
    val estadoLogin = loginVm.estado
    LaunchedEffect(estadoLogin.uriNavegadorPendente) {
        val uri = loginVm.consumirUriNavegador() ?: return@LaunchedEffect
        try {
            context.startActivity(Intent(Intent.ACTION_VIEW, uri))
        } catch (_: ActivityNotFoundException) {
            loginVm.registrarFalhaAoAbrirNavegador()
        }
    }
    var chave by remember { mutableStateOf("") }
    var erro by remember { mutableStateOf(false) }
    var operacaoChave by remember { mutableStateOf(false) }
    var revisao by remember { mutableIntStateOf(0) }
    var mostrarChave by remember { mutableStateOf(false) }
    var aviso by remember { mutableStateOf<String?>(null) }
    val estado = remember(revisao) { conta.estado() }
    val conectada = estado != EstadoConta.DESCONECTADA
    var chaveGemini by remember { mutableStateOf("") }
    var mostrarChaveGemini by remember { mutableStateOf(false) }
    var operacaoGemini by remember { mutableStateOf(false) }
    var erroGemini by remember { mutableStateOf<String?>(null) }
    var revisaoGemini by remember { mutableIntStateOf(0) }
    val conectadaGemini = remember(revisaoGemini) { contaGemini?.conectada() ?: false }
    var bannerSegundoProvedor by remember { mutableStateOf<TipoProvedorIa?>(null) }
    var aplicandoProvedor by remember { mutableStateOf(false) }

    suspend fun finalizarConexaoProvedor(
        provedor: TipoProvedorIa,
        outroProvedorConectado: Boolean,
    ) {
        val repo = repositorioConfig
        if (outroProvedorConectado && repo != null) {
            bannerSegundoProvedor = provedor
            return
        }
        if (!outroProvedorConectado && repo != null) {
            try {
                var mudou = false
                val alinhada =
                    repo.atualizar { atual ->
                        val nova = alinharPapeisAoConectar(atual, provedor, outroProvedorConectado = false)
                        mudou = nova != atual
                        nova
                    }
                if (mudou) {
                    aoAlterarConfig(alinhada)
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                RegistroFalhas.registrar("alinhar papéis de IA", e)
            }
        }
        onConcluido()
    }
    BackHandler(enabled = estadoLogin.ocupado || onVoltar != null) {
        loginVm.cancelarLogin()
        onVoltar?.invoke()
    }
    Column(
        Modifier
            .fillMaxSize()
            .safeDrawingPadding()
            .imePadding()
            .verticalScroll(rememberScrollState())
            .padding(Espacamento.xxl),
        verticalArrangement = Arrangement.spacedBy(Espacamento.lg),
    ) {
        Text(
            "Conta",
            style = MaterialTheme.typography.headlineMedium,
            modifier =
                Modifier.semantics {
                    heading()
                },
        )
        if (conectada) {
            Text(
                if (estado ==
                    EstadoConta.CHATGPT
                ) {
                    "Conectado com ChatGPT"
                } else {
                    "Conectado com chave de API"
                },
            )
        } else {
            Button(enabled = !estadoLogin.ocupado && !operacaoChave, onClick = {
                loginVm.entrar()
            }) { Text("Entrar com ChatGPT") }
        }
        LaunchedEffect(estadoLogin.concluido) {
            if (loginVm.consumirConcluido()) {
                revisao++
                finalizarConexaoProvedor(
                    provedor = TipoProvedorIa.OPENAI,
                    outroProvedorConectado = contaGemini?.conectada() ?: false,
                )
            }
        }
        val ocupado = estadoLogin.ocupado || operacaoChave || operacaoGemini || aplicandoProvedor
        if (estadoLogin.ocupado) {
            Card(Modifier.fillMaxWidth()) {
                Column(
                    Modifier.padding(Espacamento.xl),
                    verticalArrangement = Arrangement.spacedBy(Espacamento.md),
                ) {
                    CircularProgressIndicator()
                    Text(
                        "Aguardando login com ChatGPT…",
                        style = MaterialTheme.typography.titleMedium,
                    )
                    Text(
                        "Conclua a autorização no navegador ou cancele para voltar.",
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    OutlinedButton(onClick = { loginVm.cancelarLogin() }) {
                        Text("Cancelar login")
                    }
                }
            }
        }
        estadoLogin.erro?.let { Text(it, color = MaterialTheme.colorScheme.error) }
        if (erro) {
            Text(
                "Não foi possível concluir a operação. Confira a conexão e tente novamente.",
                color = MaterialTheme.colorScheme.error,
            )
        }
        aviso?.let { Text(it, color = MaterialTheme.colorScheme.onSurfaceVariant) }
        bannerSegundoProvedor?.let { novoProvedor ->
            val rotuloBotao =
                when (novoProvedor) {
                    TipoProvedorIa.OPENAI -> "Usar OpenAI em todos"
                    TipoProvedorIa.GEMINI -> "Usar Google AI Studio em todos"
                }
            Card(Modifier.fillMaxWidth()) {
                Column(
                    Modifier.padding(Espacamento.lg),
                    verticalArrangement = Arrangement.spacedBy(Espacamento.sm),
                ) {
                    Text(
                        "${novoProvedor.rotulo} conectado",
                        style = MaterialTheme.typography.titleMedium,
                    )
                    Text(
                        "Seus papéis atuais foram mantidos. Você pode aplicar ${novoProvedor.rotulo} em todos os papéis agora.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(Espacamento.sm),
                        verticalArrangement = Arrangement.spacedBy(Espacamento.sm),
                    ) {
                        Button(
                            enabled = !ocupado,
                            onClick = {
                                val repo = repositorioConfig ?: return@Button
                                aplicandoProvedor = true
                                scope.launch {
                                    try {
                                        val nova = repo.atualizar { it.aplicarProvedorEmTodos(novoProvedor) }
                                        aoAlterarConfig(nova)
                                        bannerSegundoProvedor = null
                                        aviso = "Todos os papéis agora usam ${novoProvedor.rotulo}."
                                    } catch (e: CancellationException) {
                                        throw e
                                    } catch (e: Exception) {
                                        RegistroFalhas.registrar("aplicar provedor em todos", e)
                                        aviso = "Não foi possível atualizar os papéis agora."
                                    } finally {
                                        aplicandoProvedor = false
                                    }
                                }
                            },
                        ) { Text(rotuloBotao) }
                        TextButton(
                            enabled = !aplicandoProvedor,
                            onClick = { bannerSegundoProvedor = null },
                        ) { Text("Manter como está") }
                    }
                }
            }
        }
        if (!conectada) {
            TextButton(enabled = !ocupado, onClick = {
                mostrarChave = !mostrarChave
            }) { Text(if (mostrarChave) "Ocultar chave de API" else "Usar chave de API") }
            if (mostrarChave) {
                OutlinedTextField(
                    value = chave,
                    onValueChange = {
                        chave = it
                        erro = false
                    },
                    label = { Text("Chave de API") },
                    visualTransformation = PasswordVisualTransformation(),
                    singleLine = true,
                    enabled = !ocupado,
                    modifier = Modifier.fillMaxWidth(),
                )
                Button(enabled = !ocupado && chave.isNotBlank(), onClick = {
                    operacaoChave = true
                    scope.launch {
                        try {
                            conta.definirChaveApi(chave)
                            chave = ""
                            revisao++
                            finalizarConexaoProvedor(
                                provedor = TipoProvedorIa.OPENAI,
                                outroProvedorConectado = contaGemini?.conectada() ?: false,
                            )
                        } catch (
                            e: kotlinx.coroutines.CancellationException,
                        ) {
                            throw e
                        } catch (_: Exception) {
                            erro =
                                true
                        } finally {
                            operacaoChave = false
                        }
                    }
                }) { Text("Salvar chave de API") }
            }
        }
        if (conectada) {
            OutlinedButton(enabled = !ocupado, onClick = {
                scope.launch {
                    operacaoChave = true
                    try {
                        val revogada = conta.sair()
                        aviso =
                            if (revogada) null else "Sessão removida deste aparelho; não foi possível confirmar a revogação na OpenAI."
                        if (bannerSegundoProvedor == TipoProvedorIa.OPENAI) {
                            bannerSegundoProvedor = null
                        }
                        revisao++
                        onConcluido()
                    } catch (
                        e: kotlinx.coroutines.CancellationException,
                    ) {
                        throw e
                    } catch (_: Exception) {
                        erro =
                            true
                    } finally {
                        operacaoChave = false
                    }
                }
            }) { Text("Sair") }
        }
        if (contaGemini != null) {
            Text(
                "Google AI Studio (Gemini)",
                style = MaterialTheme.typography.titleMedium,
                modifier =
                    Modifier.semantics {
                        heading()
                    },
            )
            if (conectadaGemini) {
                Text("Conectado com chave do Google AI Studio")
                OutlinedButton(enabled = !ocupado, onClick = {
                    scope.launch {
                        operacaoGemini = true
                        erroGemini = null
                        try {
                            contaGemini.removerChave()
                            if (bannerSegundoProvedor == TipoProvedorIa.GEMINI) {
                                bannerSegundoProvedor = null
                            }
                            revisaoGemini++
                            onConcluido()
                        } catch (
                            e: kotlinx.coroutines.CancellationException,
                        ) {
                            throw e
                        } catch (_: Exception) {
                            erroGemini = "Não foi possível remover a chave do Google AI Studio. Tente de novo."
                        } finally {
                            operacaoGemini = false
                        }
                    }
                }) { Text("Remover chave do Google AI Studio") }
            } else {
                TextButton(enabled = !ocupado, onClick = {
                    mostrarChaveGemini = !mostrarChaveGemini
                }) {
                    Text(
                        if (mostrarChaveGemini) {
                            "Ocultar chave do Google AI Studio"
                        } else {
                            "Usar chave do Google AI Studio"
                        },
                    )
                }
                if (mostrarChaveGemini) {
                    OutlinedTextField(
                        value = chaveGemini,
                        onValueChange = {
                            chaveGemini = it
                            erroGemini = null
                        },
                        label = { Text("Chave de API do Google AI Studio") },
                        visualTransformation = PasswordVisualTransformation(),
                        singleLine = true,
                        enabled = !ocupado,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    Button(enabled = !ocupado && chaveGemini.isNotBlank(), onClick = {
                        operacaoGemini = true
                        erroGemini = null
                        scope.launch {
                            try {
                                contaGemini.definirChaveApi(chaveGemini)
                                chaveGemini = ""
                                mostrarChaveGemini = false
                                revisaoGemini++
                                finalizarConexaoProvedor(
                                    provedor = TipoProvedorIa.GEMINI,
                                    outroProvedorConectado = conta.estado() != EstadoConta.DESCONECTADA,
                                )
                            } catch (
                                e: kotlinx.coroutines.CancellationException,
                            ) {
                                throw e
                            } catch (e: ErroIa) {
                                erroGemini = e.message ?: "Não foi possível salvar a chave do Google AI Studio."
                            } catch (_: Exception) {
                                erroGemini = "Não foi possível salvar a chave do Google AI Studio. Tente de novo."
                            } finally {
                                operacaoGemini = false
                            }
                        }
                    }) { Text("Salvar chave do Google AI Studio") }
                }
            }
            erroGemini?.let { Text(it, color = MaterialTheme.colorScheme.error) }
        }
        if (onVoltar != null) {
            BotaoVoltarPadrao(onClick = {
                loginVm.cancelarLogin()
                onVoltar()
            })
        }
    }
}
