package contraprova.conta

import android.content.ActivityNotFoundException
import android.content.Intent
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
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
import contraprova.ui.Apoio
import contraprova.ui.Botao
import contraprova.ui.BotaoContorno
import contraprova.ui.BotaoTexto
import contraprova.ui.BotaoVoltarPadrao
import contraprova.ui.Cartao
import contraprova.ui.Espacamento
import contraprova.ui.Fileira
import contraprova.ui.Registrando
import contraprova.ui.Secao
import contraprova.ui.Titulo
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch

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
    val loginVm = viewModel(key = "login-conta") { LoginContaViewModel(conta) }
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
        if (repo != null) {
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
        Titulo("Conta")
        if (conectada) {
            Text(
                if (estado == EstadoConta.CHATGPT) "Conectado com ChatGPT" else "Conectado com chave de API",
            )
        } else {
            Botao(enabled = !estadoLogin.ocupado && !operacaoChave, onClick = {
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
            Cartao(recuo = Espacamento.xl, espaco = Espacamento.md) {
                Registrando()
                Text(
                    "Aguardando login com ChatGPT…",
                    style = MaterialTheme.typography.titleMedium,
                )
                Text(
                    "Conclua a autorização no navegador ou cancele para voltar.",
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                BotaoContorno(onClick = { loginVm.cancelarLogin() }) {
                    Text("Cancelar login")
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
            Cartao {
                Text(
                    "${novoProvedor.rotulo} conectado",
                    style = MaterialTheme.typography.titleMedium,
                )
                Apoio("Seus papéis atuais foram mantidos. Você pode aplicar ${novoProvedor.rotulo} em todos os papéis agora.")
                Fileira {
                    Botao(
                        enabled = !ocupado,
                        onClick = {
                            val repo = repositorioConfig ?: return@Botao
                            aplicandoProvedor = true
                            scope.executarOperacaoConta(
                                onFalha = {
                                    RegistroFalhas.registrar("aplicar provedor em todos", it)
                                    aviso = "Não foi possível atualizar os papéis agora."
                                },
                                aoFinalizar = { aplicandoProvedor = false },
                            ) {
                                val nova = repo.atualizar { it.aplicarProvedorEmTodos(novoProvedor) }
                                aoAlterarConfig(nova)
                                bannerSegundoProvedor = null
                                aviso = "Todos os papéis agora usam ${novoProvedor.rotulo}."
                            }
                        },
                    ) { Text(rotuloBotao) }
                    BotaoTexto(
                        enabled = !aplicandoProvedor,
                        onClick = { bannerSegundoProvedor = null },
                    ) { Text("Manter como está") }
                }
            }
        }
        if (!conectada) {
            BotaoTexto(enabled = !ocupado, onClick = {
                mostrarChave = !mostrarChave
            }) { Text(if (mostrarChave) "Ocultar chave de API" else "Usar chave de API") }
            if (mostrarChave) {
                CampoChaveApi(
                    valor = chave,
                    rotulo = "Chave de API",
                    enabled = !ocupado,
                    aoEditar = {
                        chave = it
                        erro = false
                    },
                )
                Botao(enabled = !ocupado && chave.isNotBlank(), onClick = {
                    operacaoChave = true
                    scope.executarOperacaoConta(
                        onFalha = { erro = true },
                        aoFinalizar = { operacaoChave = false },
                    ) {
                        conta.definirChaveApi(chave)
                        chave = ""
                        revisao++
                        finalizarConexaoProvedor(
                            provedor = TipoProvedorIa.OPENAI,
                            outroProvedorConectado = contaGemini?.conectada() ?: false,
                        )
                    }
                }) { Text("Salvar chave de API") }
            }
        }
        if (conectada) {
            BotaoContorno(enabled = !ocupado, onClick = {
                scope.executarOperacaoConta(
                    onFalha = { erro = true },
                    aoFinalizar = { operacaoChave = false },
                ) {
                    operacaoChave = true
                    val revogada = conta.sair()
                    aviso =
                        if (revogada) null else "Sessão removida deste aparelho; não foi possível confirmar a revogação na OpenAI."
                    if (bannerSegundoProvedor == TipoProvedorIa.OPENAI) {
                        bannerSegundoProvedor = null
                    }
                    revisao++
                    onConcluido()
                }
            }) { Text("Sair") }
        }
        if (contaGemini != null) {
            Secao("Google AI Studio (Gemini)")
            if (conectadaGemini) {
                Text("Conectado com chave do Google AI Studio")
                BotaoContorno(enabled = !ocupado, onClick = {
                    scope.executarOperacaoConta(
                        onFalha = { erroGemini = "Não foi possível remover a chave do Google AI Studio. Tente de novo." },
                        aoFinalizar = { operacaoGemini = false },
                    ) {
                        operacaoGemini = true
                        erroGemini = null
                        contaGemini.removerChave()
                        if (bannerSegundoProvedor == TipoProvedorIa.GEMINI) {
                            bannerSegundoProvedor = null
                        }
                        revisaoGemini++
                        onConcluido()
                    }
                }) { Text("Remover chave do Google AI Studio") }
            } else {
                BotaoTexto(enabled = !ocupado, onClick = { mostrarChaveGemini = !mostrarChaveGemini }) {
                    Text(
                        if (mostrarChaveGemini) {
                            "Ocultar chave do Google AI Studio"
                        } else {
                            "Usar chave do Google AI Studio"
                        },
                    )
                }
                if (mostrarChaveGemini) {
                    CampoChaveApi(
                        valor = chaveGemini,
                        rotulo = "Chave de API do Google AI Studio",
                        enabled = !ocupado,
                        aoEditar = {
                            chaveGemini = it
                            erroGemini = null
                        },
                    )
                    Botao(enabled = !ocupado && chaveGemini.isNotBlank(), onClick = {
                        operacaoGemini = true
                        erroGemini = null
                        scope.executarOperacaoConta(
                            onFalha = { falha ->
                                erroGemini =
                                    when (falha) {
                                        is ErroIa -> falha.message ?: "Não foi possível salvar a chave do Google AI Studio."
                                        else -> "Não foi possível salvar a chave do Google AI Studio. Tente de novo."
                                    }
                            },
                            aoFinalizar = { operacaoGemini = false },
                        ) {
                            contaGemini.definirChaveApi(chaveGemini)
                            chaveGemini = ""
                            mostrarChaveGemini = false
                            revisaoGemini++
                            finalizarConexaoProvedor(
                                provedor = TipoProvedorIa.GEMINI,
                                outroProvedorConectado = conta.estado() != EstadoConta.DESCONECTADA,
                            )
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

@Composable
private fun CampoChaveApi(
    valor: String,
    rotulo: String,
    enabled: Boolean,
    aoEditar: (String) -> Unit,
) = OutlinedTextField(
    value = valor,
    onValueChange = aoEditar,
    label = { Text(rotulo) },
    visualTransformation = PasswordVisualTransformation(),
    singleLine = true,
    enabled = enabled,
    modifier = Modifier.fillMaxWidth(),
)

private fun CoroutineScope.executarOperacaoConta(
    onFalha: (Exception) -> Unit,
    aoFinalizar: () -> Unit,
    operar: suspend () -> Unit,
) {
    launch {
        try {
            operar()
        } catch (cancelamento: CancellationException) {
            throw cancelamento
        } catch (falha: Exception) {
            onFalha(falha)
        } finally {
            aoFinalizar()
        }
    }
}
