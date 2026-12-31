package contraprova.conta

import android.content.ActivityNotFoundException
import android.content.Intent
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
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
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.disabled
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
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
import contraprova.ui.*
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
    val ocupado = estadoLogin.ocupado || operacaoChave || operacaoGemini || aplicandoProvedor
    val tintas = LocalTintas.current
    Tela(
        topo = {
            TopoTela(
                null,
                onVoltar?.let { voltar ->
                    {
                        loginVm.cancelarLogin()
                        voltar()
                    }
                },
            )
        },
        rodape =
            if (!conectada && !conectadaGemini && onVoltar != null) {
                {
                    Text(
                        "Sem conta você ainda tem os casos prontos e os exercícios de 5 minutos.",
                        Modifier.fillMaxWidth(),
                        textAlign = TextAlign.Center,
                        style = Escala.apoio,
                    )
                    BotaoTexto(
                        onClick = {
                            loginVm.cancelarLogin()
                            onVoltar()
                        },
                        modifier = Modifier.fillMaxWidth(),
                    ) { Text("Continuar sem conta") }
                }
            } else {
                null
            },
    ) {
        Column(Modifier.padding(horizontal = MARGEM_TELA), Arrangement.spacedBy(12.dp)) {
            TituloGrande("Quem faz o outro lado?")
            Text("Uma IA cria os casos, interpreta os clientes e contesta suas decisões. Escolha como conectar.")
        }
        Spacer(Modifier.height(18.dp))
        Column(Modifier.fillMaxWidth().padding(horizontal = MARGEM_TELA), Arrangement.spacedBy(12.dp)) {
            if (conectada) {
                Text(
                    if (estado == EstadoConta.CHATGPT) "Conectado com ChatGPT" else "Conectado com chave de API",
                )
            } else {
                BlocoTinta(
                    tintas.azul,
                    Modifier.clip(RoundedCornerShape(22.dp)).clickable(
                        enabled = !estadoLogin.ocupado && !operacaoChave,
                        role = Role.Button,
                        onClick = loginVm::entrar,
                    ),
                ) {
                    Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(14.dp), Alignment.CenterVertically) {
                        Column(Modifier.weight(1f), Arrangement.spacedBy(6.dp)) {
                            Text("Entrar com ChatGPT", style = Escala.titulo2)
                            ApoioNoBloco("Usa o plano que você já tem. O login abre no navegador.")
                        }
                        Icon(IconesContraprova.SetaDireita, null)
                    }
                }
            }
            LaunchedEffect(estadoLogin.concluido) {
                if (loginVm.consumirConcluido()) {
                    revisao++
                    // Consumir a conclusão muda a chave deste efeito e o cancela; a gravação precisa seguir fora dele.
                    scope.launch {
                        finalizarConexaoProvedor(
                            provedor = TipoProvedorIa.OPENAI,
                            outroProvedorConectado = contaGemini?.conectada() ?: false,
                        )
                    }
                }
            }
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
                if (ocupado) {
                    Apoio("Chave da OpenAI", Modifier.semantics { disabled() })
                } else {
                    LinhaIr(
                        if (mostrarChave) "Ocultar chave de API" else "Chave da OpenAI",
                        { mostrarChave = !mostrarChave },
                        apoio = "Cobrada por uso, na sua conta",
                        recuo =
                            androidx.compose.foundation.layout
                                .PaddingValues(vertical = 12.dp),
                    )
                }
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
                if (conectadaGemini) {
                    Secao("Google AI Studio (Gemini)")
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
                    if (ocupado) {
                        Apoio("Google AI Studio", Modifier.semantics { disabled() })
                    } else {
                        LinhaIr(
                            if (mostrarChaveGemini) "Ocultar chave do Google AI Studio" else "Google AI Studio",
                            { mostrarChaveGemini = !mostrarChaveGemini },
                            apoio = "Chave do Gemini",
                            recuo =
                                androidx.compose.foundation.layout
                                    .PaddingValues(vertical = 12.dp),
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
            Fio()
            Apoio("As chaves ficam cifradas neste aparelho e não entram no backup.")
            Spacer(Modifier.height(8.dp))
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
