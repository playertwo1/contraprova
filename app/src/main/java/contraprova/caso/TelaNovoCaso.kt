package contraprova.caso

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ElevatedCard
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import contraprova.ia.ErroIa
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

@Composable
fun TelaNovoCaso(
    gerador: GeradorCaso,
    arquivo: ArquivoCasos,
    onCasoGerado: (Caso) -> Unit,
    onVoltar: () -> Unit,
) {
    val scope = rememberCoroutineScope()
    var nivel by remember { mutableStateOf(Nivel.INICIANTE) }
    var gerando by remember { mutableStateOf(false) }
    var erro by remember { mutableStateOf<String?>(null) }
    var job by remember { mutableStateOf<Job?>(null) }
    BackHandler(onBack = { if (gerando) job?.cancel() else onVoltar() })

    Column(
        Modifier.fillMaxSize().safeDrawingPadding().verticalScroll(rememberScrollState()).padding(24.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        TextButton(onClick = if (gerando) ({ job?.cancel(); Unit }) else onVoltar) { Text("←  Voltar") }
        Text("Novo caso", style = MaterialTheme.typography.headlineMedium)
        Text("Nível de complexidade", color = MaterialTheme.colorScheme.onSurfaceVariant)
        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Nivel.entries.forEach { opcao ->
                FilterChip(
                    selected = nivel == opcao,
                    onClick = { nivel = opcao },
                    label = { Text(opcao.rotulo()) },
                    enabled = !gerando,
                )
            }
        }
        Button(
            enabled = !gerando,
            modifier = Modifier.fillMaxWidth(),
            onClick = {
                erro = null
                gerando = true
                job = scope.launch {
                    try {
                        val caso = gerador.gerar(nivel)
                        arquivo.salvar(caso)
                        onCasoGerado(caso)
                    } catch (cancelamento: CancellationException) {
                        throw cancelamento
                    } catch (falha: ErroIa) {
                        erro = falha.message ?: "Não foi possível gerar o caso."
                    } catch (falha: Exception) {
                        erro = falha.message ?: "Não foi possível salvar o caso. Tente novamente."
                    } finally {
                        gerando = false
                        job = null
                    }
                }
            },
        ) { Text("Gerar caso") }
        if (gerando) Card(Modifier.fillMaxWidth()) {
            Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                CircularProgressIndicator()
                Text("Gerando empresa…", style = MaterialTheme.typography.titleMedium)
                Text("Criando empresa fictícia, demonstrativos e fatos ocultos… validando se os números fecham.")
                OutlinedButton(onClick = { job?.cancel() }) { Text("Cancelar") }
            }
        }
        erro?.let { mensagem ->
            ElevatedCard(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text(mensagem, color = MaterialTheme.colorScheme.error)
                    Button(onClick = {
                        erro = null
                        gerando = true
                        job = scope.launch {
                            try {
                                val caso = gerador.gerar(nivel)
                                arquivo.salvar(caso)
                                onCasoGerado(caso)
                            } catch (cancelamento: CancellationException) { throw cancelamento }
                            catch (falha: Exception) { erro = falha.message ?: "Não foi possível gerar o caso." }
                            finally { gerando = false; job = null }
                        }
                    }) { Text("Tentar de novo") }
                }
            }
        }
    }
}

@Composable
fun TelaCasoGerado(caso: Caso, onAnalisar: () -> Unit, onVoltar: () -> Unit, onConversar: () -> Unit = {}) {
    BackHandler(onBack = onVoltar)
    Column(
        Modifier.fillMaxSize().safeDrawingPadding().verticalScroll(rememberScrollState()).padding(24.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        TextButton(onClick = onVoltar) { Text("←  Voltar") }
        Text("Caso pronto", style = MaterialTheme.typography.headlineMedium)
        Card(Modifier.fillMaxWidth()) {
            Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("Empresa gerada", color = MaterialTheme.colorScheme.primary)
                Text(caso.empresa.nomeFantasia, style = MaterialTheme.typography.titleLarge)
                Text("${caso.empresa.setor} · ${caso.empresa.cidadeUf}")
                Text("${caso.empresa.funcionarios} funcionários · fundada em ${caso.empresa.fundadaEm}")
                Text("Pede ${formatarReais(caso.pedido.valor)} para ${caso.pedido.finalidade.lowercase()} · prazo de ${caso.pedido.prazoMeses} meses")
                if (caso.incomum) Text("Setor incomum", color = MaterialTheme.colorScheme.primary)
            }
        }
        Card(Modifier.fillMaxWidth()) {
            Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text("Analisar", style = MaterialTheme.typography.titleLarge)
                Text("Examine o dossiê e avalie a solicitação de crédito.")
                Button(onClick = onAnalisar, modifier = Modifier.fillMaxWidth()) { Text("Analisar") }
            }
        }
        Card(Modifier.fillMaxWidth()) {
            Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text("Conversar com o cliente", style = MaterialTheme.typography.titleLarge)
                Text("Treine a conversa com o cliente virtual deste caso.")
                OutlinedButton(onClick = onConversar, modifier = Modifier.fillMaxWidth()) { Text("Conversar com o cliente") }
            }
        }
    }
}

internal fun Nivel.rotulo(): String = when (this) {
    Nivel.INICIANTE -> "Iniciante"
    Nivel.INTERMEDIARIO -> "Intermediário"
    Nivel.AVANCADO -> "Avançado"
}
