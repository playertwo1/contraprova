package contraprova.conta

import android.content.ActivityNotFoundException
import android.content.Intent
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.viewmodel.compose.viewModel
import contraprova.dados.ConfigApp
import contraprova.dados.RepositorioConfig
import contraprova.dados.TipoProvedorIa
import contraprova.ia.Conta
import contraprova.ia.ContaGemini
import contraprova.ia.EstadoConta
import contraprova.ui.*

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
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val vm =
        viewModel(key = "conta") {
            ContaViewModel(
                conta = conta,
                contaGemini = contaGemini,
                repositorioConfig = repositorioConfig,
            )
        }
    DisposableEffect(lifecycleOwner) {
        val observer =
            LifecycleEventObserver { _, event ->
                when (event) {
                    Lifecycle.Event.ON_RESUME -> {
                        vm.atualizarPrimeiroPlano(true)
                        vm.sincronizarEstado()
                    }
                    Lifecycle.Event.ON_PAUSE -> vm.atualizarPrimeiroPlano(false)
                    else -> Unit
                }
            }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
            vm.atualizarPrimeiroPlano(false)
        }
    }
    val estado = vm.estado
    LaunchedEffect(estado.uriNavegadorPendente) {
        val uri = vm.consumirUriNavegador() ?: return@LaunchedEffect
        try {
            context.startActivity(Intent(Intent.ACTION_VIEW, uri))
        } catch (_: ActivityNotFoundException) {
            vm.registrarFalhaAoAbrirNavegador()
        }
    }
    LaunchedEffect(estado.configAlteradaPendente, estado.conclusaoPendente) {
        val config = vm.consumirConfigAlterada()
        val concluiu = vm.consumirConclusao()
        if (config != null) aoAlterarConfig(config)
        if (concluiu) onConcluido()
    }
    BackHandler(enabled = estado.loginOcupado || onVoltar != null) {
        vm.cancelarLogin()
        onVoltar?.invoke()
    }
    val ocupado = estado.ocupado
    val tintas = LocalTintas.current
    Tela(
        topo = {
            TopoTela(
                null,
                onVoltar?.let { voltar ->
                    {
                        vm.cancelarLogin()
                        voltar()
                    }
                },
            )
        },
        rodape =
            if (!estado.conectadaOpenAi && !estado.conectadaGemini && onVoltar != null) {
                {
                    Text(
                        "Sem conta você ainda tem os casos prontos e os exercícios de 5 minutos.",
                        Modifier.fillMaxWidth(),
                        textAlign = TextAlign.Center,
                        style = Escala.apoio,
                    )
                    BotaoTexto(
                        onClick = {
                            vm.cancelarLogin()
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
            if (estado.conectadaOpenAi) {
                Text(
                    if (estado.estadoOpenAi == EstadoConta.CHATGPT) "Conectado com ChatGPT" else "Conectado com chave de API",
                )
            } else {
                BlocoTinta(
                    tintas.azul,
                    Modifier.clip(RoundedCornerShape(22.dp)).clickable(
                        enabled = !ocupado,
                        role = Role.Button,
                        onClick = vm::entrar,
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
            if (estado.loginOcupado) {
                Cartao(recuo = Espacamento.xl, espaco = Espacamento.md) {
                    Registrando()
                    Text(
                        "Aguardando login com ChatGPT…",
                        style = MaterialTheme.typography.titleMedium,
                        modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
                    )
                    Text(
                        "Conclua a autorização no navegador ou cancele para voltar.",
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    BotaoContorno(onClick = vm::cancelarLogin) {
                        Text("Cancelar login")
                    }
                }
            }
            estado.operacaoEmAndamento?.let { operacao ->
                IndicadorOperacaoConta(operacao.mensagemStatus)
            }
            estado.erroLogin?.let {
                Text(
                    it,
                    color = MaterialTheme.colorScheme.error,
                    modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
                )
            }
            estado.erroOperacao?.let {
                Text(
                    it,
                    color = MaterialTheme.colorScheme.error,
                    modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
                )
            }
            estado.aviso?.let {
                Text(
                    it,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
                )
            }
            estado.bannerSegundoProvedor?.let { novoProvedor ->
                val rotuloBotao =
                    when (novoProvedor) {
                        TipoProvedorIa.OPENAI -> "Usar OpenAI em todos"
                        TipoProvedorIa.GEMINI -> "Usar Google AI Studio em todos"
                    }
                Cartao(modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite }) {
                    Text(
                        "${novoProvedor.rotulo} conectado",
                        style = MaterialTheme.typography.titleMedium,
                    )
                    Apoio("Seus papéis atuais foram mantidos. Você pode aplicar ${novoProvedor.rotulo} em todos os papéis agora.")
                    Fileira {
                        Botao(
                            enabled = !ocupado,
                            onClick = { vm.aplicarProvedorEmTodos(novoProvedor) },
                        ) { Text(rotuloBotao) }
                        BotaoTexto(
                            enabled = !ocupado,
                            onClick = vm::dispensarBannerSegundoProvedor,
                        ) { Text("Manter como está") }
                    }
                }
            }
            if (!estado.conectadaOpenAi) {
                LinhaIr(
                    titulo = if (estado.mostrarFormularioOpenAi) "Ocultar chave de API" else "Chave da OpenAI",
                    onClick = vm::alternarFormularioOpenAi,
                    apoio = "Cobrada por uso, na sua conta",
                    enabled = !ocupado,
                    recuo = PaddingValues(vertical = 12.dp),
                )
                if (estado.mostrarFormularioOpenAi) {
                    CampoChaveApi(
                        valor = estado.chaveOpenAi,
                        rotulo = "Chave de API",
                        enabled = !ocupado,
                        visivel = estado.chaveOpenAiVisivel,
                        aoAlternarVisibilidade = vm::alternarVisibilidadeChaveOpenAi,
                        aoEditar = vm::editarChaveOpenAi,
                        isError = estado.erroChaveOpenAi != null,
                        supportingText = estado.erroChaveOpenAi,
                    )
                    Botao(
                        enabled = !ocupado && estado.chaveOpenAi.isNotBlank(),
                        onClick = vm::salvarChaveOpenAi,
                    ) { Text("Salvar chave de API") }
                }
            }
            if (estado.conectadaOpenAi) {
                BotaoContorno(
                    enabled = !ocupado,
                    onClick = vm::sairOpenAi,
                ) { Text("Sair") }
            }
            if (contaGemini != null) {
                if (estado.conectadaGemini) {
                    Secao("Google AI Studio (Gemini)")
                    Text("Conectado com chave do Google AI Studio")
                    BotaoContorno(
                        enabled = !ocupado,
                        onClick = vm::removerChaveGemini,
                    ) { Text("Remover chave do Google AI Studio") }
                } else {
                    LinhaIr(
                        titulo =
                            if (estado.mostrarFormularioGemini) {
                                "Ocultar chave do Google AI Studio"
                            } else {
                                "Google AI Studio"
                            },
                        onClick = vm::alternarFormularioGemini,
                        apoio = "Chave do Gemini",
                        enabled = !ocupado,
                        recuo = PaddingValues(vertical = 12.dp),
                    )
                    if (estado.mostrarFormularioGemini) {
                        CampoChaveApi(
                            valor = estado.chaveGemini,
                            rotulo = "Chave de API do Google AI Studio",
                            enabled = !ocupado,
                            visivel = estado.chaveGeminiVisivel,
                            aoAlternarVisibilidade = vm::alternarVisibilidadeChaveGemini,
                            aoEditar = vm::editarChaveGemini,
                            isError = estado.erroChaveGemini != null,
                            supportingText = estado.erroChaveGemini,
                        )
                        Botao(
                            enabled = !ocupado && estado.chaveGemini.isNotBlank(),
                            onClick = vm::salvarChaveGemini,
                        ) { Text("Salvar chave do Google AI Studio") }
                    }
                }
            }
            Fio()
            Apoio("As chaves ficam cifradas neste aparelho e não entram no backup.")
            Spacer(Modifier.height(8.dp))
        }
    }
}

@Composable
private fun IndicadorOperacaoConta(
    mensagem: String,
    modifier: Modifier = Modifier,
) {
    val tintas = LocalTintas.current
    Row(
        modifier =
            modifier
                .fillMaxWidth()
                .padding(vertical = Espacamento.xs)
                .semantics(mergeDescendants = true) {
                    liveRegion = LiveRegionMode.Polite
                },
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(Espacamento.sm),
    ) {
        Registrando(Modifier.size(20.dp))
        Text(mensagem, color = tintas.tinta2, style = Escala.apoio)
    }
}

@Composable
private fun CampoChaveApi(
    valor: String,
    rotulo: String,
    enabled: Boolean,
    visivel: Boolean,
    aoAlternarVisibilidade: () -> Unit,
    aoEditar: (String) -> Unit,
    isError: Boolean = false,
    supportingText: String? = null,
) = OutlinedTextField(
    value = valor,
    onValueChange = aoEditar,
    label = { Text(rotulo) },
    visualTransformation = if (visivel) VisualTransformation.None else PasswordVisualTransformation(),
    trailingIcon = {
        IconButton(
            onClick = aoAlternarVisibilidade,
            enabled = enabled,
        ) {
            Icon(
                imageVector = if (visivel) IconesContraprova.OlhoFechado else IconesContraprova.Olho,
                contentDescription = if (visivel) "Ocultar $rotulo" else "Mostrar $rotulo",
            )
        }
    },
    isError = isError,
    supportingText =
        supportingText?.let { mensagem ->
            {
                Text(
                    mensagem,
                    modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
                )
            }
        },
    singleLine = true,
    enabled = enabled,
    modifier = Modifier.fillMaxWidth(),
)
