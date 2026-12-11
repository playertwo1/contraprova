package contraprova.conta

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import contraprova.ia.Conta
import contraprova.ia.EstadoConta
import kotlinx.coroutines.launch

@Composable
fun TelaConta(conta: Conta, onConcluido: () -> Unit, onVoltar: (() -> Unit)? = null) {
    val scope = rememberCoroutineScope()
    var chave by remember { mutableStateOf("") }
    var erro by remember { mutableStateOf(false) }
    var ocupado by remember { mutableStateOf(false) }
    val conectada = conta.estado() == EstadoConta.CHAVE_API
    if (onVoltar != null) BackHandler { onVoltar() }
    Column(Modifier.fillMaxSize().padding(24.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
        Text("Conta", style = MaterialTheme.typography.headlineMedium)
        OutlinedTextField(value = chave, onValueChange = { chave = it; erro = false }, label = { Text("Chave de API") },
            visualTransformation = PasswordVisualTransformation(), singleLine = true, enabled = !ocupado, modifier = Modifier.fillMaxWidth())
        if (erro) Text("Não foi possível salvar a chave. Confira os dados e tente novamente.", color = MaterialTheme.colorScheme.error)
        Button(enabled = !ocupado && chave.isNotBlank(), onClick = {
            scope.launch { ocupado = true; try { conta.definirChaveApi(chave); chave = ""; onConcluido() } catch (_: Exception) { erro = true } finally { ocupado = false } }
        }) { Text("Salvar") }
        if (conectada) OutlinedButton(enabled = !ocupado, onClick = {
            scope.launch { ocupado = true; try { conta.sair(); onConcluido() } catch (_: Exception) { erro = true } finally { ocupado = false } }
        }) { Text("Sair") }
        if (onVoltar != null) TextButton(onClick = onVoltar) { Text("Voltar") }
        OutlinedButton(onClick = {}, enabled = false) { Text("Entrar com ChatGPT — Em breve") }
    }
}
