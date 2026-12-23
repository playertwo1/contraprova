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
import contraprova.caso.Caso
import contraprova.ia.ErroIa
import contraprova.ia.TipoErroIa
import contraprova.ui.BotaoVoltarPadrao
import contraprova.ui.PainelErroIa
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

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
    val scope = rememberCoroutineScope()
    var sessao by remember(inicial.id) { mutableStateOf(inicial) }
    var carregando by remember { mutableStateOf(false) }
    var erro by remember { mutableStateOf<ErroIa?>(null) }
    var job by remember { mutableStateOf<Job?>(null) }
    var cancelada by remember(inicial.id) { mutableStateOf(false) }
    var temperamentoEscolhido by rememberSaveable(inicial.id) { mutableStateOf<String?>(null) }
    var objecaoPersonalizada by rememberSaveable(inicial.id) { mutableStateOf("") }
    val podePersonalizar = sessao.mensagens.isEmpty()

    fun gerarPersona() {
        if (carregando || job?.isActive == true) return
        val parametros =
            ParametrosPersona(
                temperamento = temperamentoEscolhido,
                objecaoPersonalizada = objecaoPersonalizada.trim().takeIf(String::isNotEmpty),
            )
        carregando = true
        erro = null
        cancelada = false
        job =
            scope.launch {
                try {
                    val p =
                        if (parametros == ParametrosPersona()) {
                            gerador.gerar(caso)
                        } else {
                            gerador.gerar(caso, parametros)
                        }
                    val atual = sessao.copy(persona = p, atualizadaEm = System.currentTimeMillis())
                    arquivo.salvar(atual)
                    sessao = atual
                    onSessao(atual)
                } catch (e: CancellationException) {
                    cancelada = true
                    throw e
                } catch (e: ErroIa) {
                    erro = e
                } catch (_: Exception) {
                    erro = ErroIa("Não foi possível criar a persona.", TipoErroIa.OUTRO)
                } finally {
                    carregando = false
                    job = null
                }
            }
    }
    BackHandler { if (carregando || job?.isActive == true) job?.cancel() else onVoltar() }
    LaunchedEffect(sessao.id) {
        if (sessao.persona == null && erro == null && !cancelada) {
            gerarPersona()
        }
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
            job?.cancel()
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
            TextButton(onClick = { job?.cancel() }) { Text("Cancelar") }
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
