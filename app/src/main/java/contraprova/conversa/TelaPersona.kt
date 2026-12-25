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
import contraprova.ia.ErroIa
import contraprova.ia.TipoErroIa
import contraprova.ui.BotaoVoltarPadrao
import contraprova.ui.PainelErroIa
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

internal data class EstadoPersona(
    val sessao: SessaoConversa,
    val carregando: Boolean = false,
    val erro: ErroIa? = null,
    val cancelada: Boolean = false,
)

internal class PersonaViewModel(
    private val caso: Caso,
    inicial: SessaoConversa,
    private val gerador: GeradorPersona,
    private val arquivo: ArquivoConversas,
) : ViewModel() {
    private val _estado = MutableStateFlow(EstadoPersona(inicial))
    val estado: StateFlow<EstadoPersona> = _estado.asStateFlow()
    private var job: Job? = null
    private var aoSessao: ((SessaoConversa) -> Unit)? = null
    private var sessaoPendenteEntrega: SessaoConversa? = null

    fun definirAoSessao(callback: ((SessaoConversa) -> Unit)?) {
        aoSessao = callback
        if (callback != null) {
            val pendente = sessaoPendenteEntrega
            if (pendente != null) {
                sessaoPendenteEntrega = null
                callback(pendente)
            }
        }
    }

    private fun notificarSessao(sessao: SessaoConversa) {
        val callback = aoSessao
        if (callback != null) {
            sessaoPendenteEntrega = null
            callback(sessao)
        } else {
            sessaoPendenteEntrega = sessao
        }
    }

    fun sincronizarEntrada(
        inicial: SessaoConversa,
        limparEstadoAnterior: Boolean,
    ) {
        val atual = _estado.value
        val maisRecente = sessaoEhMaisRecente(atual.sessao, inicial)
        val pendente = sessaoPendenteEntrega
        if (pendente != null && (inicial == pendente || sessaoEhMaisRecente(pendente, inicial))) {
            sessaoPendenteEntrega = null
        }
        val emAndamento = atual.carregando || job?.isActive == true
        val limpar = (limparEstadoAnterior || maisRecente) && !emAndamento
        if (!maisRecente && !limpar) return
        _estado.value =
            atual.copy(
                sessao = if (maisRecente) inicial else atual.sessao,
                erro = if (limpar) null else atual.erro,
                cancelada = if (limpar) false else atual.cancelada,
            )
    }

    fun gerar(parametros: ParametrosPersona = ParametrosPersona()) {
        if (_estado.value.carregando || job?.isActive == true) return
        _estado.value = _estado.value.copy(carregando = true, erro = null, cancelada = false)
        job =
            viewModelScope.launch {
                try {
                    val p =
                        if (parametros == ParametrosPersona()) {
                            gerador.gerar(caso)
                        } else {
                            gerador.gerar(caso, parametros)
                        }
                    val atualEmMemoria = _estado.value.sessao
                    val base = arquivo.buscar(atualEmMemoria.id) ?: atualEmMemoria
                    val atual =
                        base.copy(
                            persona = p,
                            atualizadaEm = maxOf(System.currentTimeMillis(), base.atualizadaEm),
                        )
                    arquivo.salvar(atual)
                    _estado.value = _estado.value.copy(sessao = atual)
                    notificarSessao(atual)
                } catch (e: CancellationException) {
                    _estado.value = _estado.value.copy(cancelada = true)
                    throw e
                } catch (e: ErroIa) {
                    _estado.value = _estado.value.copy(erro = e)
                } catch (_: Exception) {
                    _estado.value =
                        _estado.value.copy(
                            erro = ErroIa("Não foi possível criar a persona.", TipoErroIa.OUTRO),
                        )
                } finally {
                    _estado.value = _estado.value.copy(carregando = false)
                    job = null
                }
            }
    }

    fun gerarInicialSeNecessario() {
        val atual = _estado.value
        if (atual.sessao.persona == null && atual.erro == null && !atual.cancelada && !atual.carregando) {
            gerar()
        }
    }

    fun cancelar() {
        job?.cancel()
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
    DisposableEffect(modelo, onSessao) {
        modelo.definirAoSessao(onSessao)
        onDispose { modelo.definirAoSessao(null) }
    }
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

    var entradaRegistrada by rememberSaveable(inicial.id) { mutableStateOf(false) }
    BackHandler { if (carregando) modelo.cancelar() else onVoltar() }
    LaunchedEffect(modelo, inicial) {
        val novaEntrada = !entradaRegistrada
        entradaRegistrada = true
        modelo.sincronizarEntrada(inicial, limparEstadoAnterior = novaEntrada)
        modelo.gerarInicialSeNecessario()
    }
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
