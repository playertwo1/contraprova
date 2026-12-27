package contraprova.conversa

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
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.viewModel
import contraprova.caso.Caso
import contraprova.ui.BotaoVoltarPadrao
import contraprova.ui.PainelErroIa
import kotlinx.coroutines.flow.StateFlow

internal class PersonaViewModel(
    private val caso: Caso,
    inicial: SessaoConversa,
    private val gerador: GeradorPersona,
    arquivo: ArquivoConversas,
) : ViewModel() {
    private val executor =
        ExecutorOperacaoSessao(
            inicial = inicial,
            arquivo = arquivo,
            scope = viewModelScope,
            mensagemErroGenerico = "Não foi possível criar a persona.",
            recarregarAntesDaOperacao = false,
        )
    val estado: StateFlow<EstadoOperacaoSessao> = executor.estado

    fun definirAoSessao(callback: ((SessaoConversa) -> Unit)?) {
        executor.definirAoSessao(callback)
    }

    fun sincronizarEntrada(
        inicial: SessaoConversa,
        limparEstadoAnterior: Boolean,
    ) {
        executor.sincronizarEntrada(inicial, limparEstadoAnterior)
    }

    fun gerar(parametros: ParametrosPersona = ParametrosPersona()) {
        executor.executar(
            operacao = {
                if (parametros == ParametrosPersona()) {
                    gerador.gerar(caso)
                } else {
                    gerador.gerar(caso, parametros)
                }
            },
            mesclar = { base, persona -> base.copy(persona = persona) },
        )
    }

    fun gerarInicialSeNecessario() {
        executor.executarInicialSeNecessario({ it.persona == null }) { gerar() }
    }

    fun cancelar() {
        executor.cancelar()
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun TelaPersona(
    caso: Caso,
    inicial: SessaoConversa,
    gerador: GeradorPersona,
    arquivo: ArquivoConversas,
    onSessao: (SessaoConversa) -> Unit,
    onComecar: (SessaoConversa) -> Unit,
    onVoltar: () -> Unit,
    onSecundaria: (() -> Unit)? = null,
) {
    val fabrica =
        remember(caso, inicial.id, gerador, arquivo) {
            object : ViewModelProvider.Factory {
                @Suppress("UNCHECKED_CAST")
                override fun <T : ViewModel> create(modelClass: Class<T>): T = PersonaViewModel(caso, inicial, gerador, arquivo) as T
            }
        }
    val modelo = viewModel<PersonaViewModel>(key = "persona-${inicial.id}", factory = fabrica)
    EfeitoOperacaoSessao(
        chave = modelo,
        inicial = inicial,
        onSessao = onSessao,
        definirAoSessao = modelo::definirAoSessao,
        sincronizarEntrada = modelo::sincronizarEntrada,
        iniciarSeNecessario = modelo::gerarInicialSeNecessario,
    )
    val estado by modelo.estado.collectAsState()
    val sessao = estado.sessao
    val carregando = estado.carregando
    val erro = estado.erro
    val cancelada = estado.cancelada
    var temperamentoEscolhido by rememberSaveable(inicial.id) { mutableStateOf<String?>(null) }
    var objecaoPersonalizada by rememberSaveable(inicial.id) { mutableStateOf("") }
    val podePersonalizar = sessao.mensagens.isEmpty()

    fun gerarPersona() {
        modelo.gerar(
            ParametrosPersona(
                temperamento = temperamentoEscolhido,
                objecaoPersonalizada = objecaoPersonalizada.trim().takeIf(String::isNotEmpty),
            ),
        )
    }

    BackHandler { if (carregando) modelo.cancelar() else onVoltar() }
    Column(
        Modifier
            .fillMaxSize()
            .safeDrawingPadding()
            .verticalScroll(
                rememberScrollState(),
            ).padding(24.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        BotaoVoltarPadrao(onClick = {
            modelo.cancelar()
            onVoltar()
        })
        Text(
            "Conheça o cliente",
            style = MaterialTheme.typography.headlineMedium,
            modifier =
                Modifier.semantics {
                    heading()
                },
        )
        Text(caso.empresa.nomeFantasia)
        if (carregando) {
            CircularProgressIndicator()
            Text("Criando uma persona para este caso…")
            TextButton(onClick = modelo::cancelar) { Text("Cancelar") }
        }
        erro?.let { PainelErroIa(it, onTentarDeNovo = ::gerarPersona, onSecundaria = onSecundaria) }
        if (cancelada && !carregando && sessao.persona == null && erro == null) {
            Text("A criação da persona foi cancelada.")
            Button(onClick = {
                gerarPersona()
            }, modifier = Modifier.fillMaxWidth()) { Text("Tentar de novo") }
        }
        if (podePersonalizar) {
            Card(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        "Ajustar persona (opcional)",
                        style = MaterialTheme.typography.titleMedium,
                        modifier = Modifier.semantics { heading() },
                    )
                    Text(
                        "Temperamento",
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        FilterChip(
                            selected = temperamentoEscolhido == null,
                            onClick = { temperamentoEscolhido = null },
                            label = { Text("Aleatório") },
                            enabled = !carregando,
                        )
                        TEMPERAMENTOS_PERSONA.forEach { opcao ->
                            FilterChip(
                                selected = temperamentoEscolhido == opcao,
                                onClick = { temperamentoEscolhido = opcao },
                                label = { Text(opcao) },
                                enabled = !carregando,
                            )
                        }
                    }
                    OutlinedTextField(
                        value = objecaoPersonalizada,
                        onValueChange = { objecaoPersonalizada = it },
                        label = { Text("Objeção específica (opcional)") },
                        placeholder = { Text("Ex.: resistência a oferecer garantia real") },
                        singleLine = true,
                        enabled = !carregando,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    OutlinedButton(
                        onClick = ::gerarPersona,
                        enabled = !carregando,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Text("Gerar outra persona")
                    }
                }
            }
        }
        sessao.persona?.let { p ->
            Card(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(p.nome, style = MaterialTheme.typography.titleLarge)
                    Text("${p.idade} anos · ${p.cargo}")
                    Text("Temperamento · ${p.temperamento}")
                    Text("Estilo de fala · ${p.estiloFala}")
                    listOf(
                        "Prioridades" to p.prioridades,
                        "O que irrita" to p.irritaCom,
                        "Objeções esperadas" to p.objecoes,
                    ).forEach { (t, itens) ->
                        Text(t, style = MaterialTheme.typography.titleMedium)
                        itens.forEach { Text("• $it") }
                    }
                }
            }
            Button(
                onClick = { onComecar(sessao) },
                enabled = !carregando,
                modifier = Modifier.fillMaxWidth(),
            ) { Text("Começar conversa") }
        }
    }
}
