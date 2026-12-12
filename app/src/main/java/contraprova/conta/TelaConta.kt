package contraprova.conta

import android.content.Intent
import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.withResumed
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import contraprova.ia.Conta
import contraprova.ia.ErroIa
import contraprova.ia.EstadoConta
import kotlinx.coroutines.launch

@Composable
fun TelaConta(conta: Conta, onConcluido: () -> Unit, onVoltar: (() -> Unit)? = null) {
    val scope = rememberCoroutineScope()
    val context = LocalContext.current
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    var chave by remember { mutableStateOf("") }
    var erro by remember { mutableStateOf(false) }
    var detalheErro by remember { mutableStateOf<String?>(null) }
    var ocupado by remember { mutableStateOf(false) }
    var revisao by remember { mutableIntStateOf(0) }
    var mostrarChave by remember { mutableStateOf(false) }
    var aviso by remember { mutableStateOf<String?>(null) }
    val estado = remember(revisao) { conta.estado() }
    val conectada = estado != EstadoConta.DESCONECTADA
    if (onVoltar != null) BackHandler { onVoltar() }
    Column(Modifier.fillMaxSize().safeDrawingPadding().padding(24.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
        Text("Conta", style = MaterialTheme.typography.headlineMedium)
        if (conectada) Text(if (estado == EstadoConta.CHATGPT) "Conectado com ChatGPT" else "Conectado com chave de API")
        else Button(enabled = !ocupado, onClick = {
            scope.launch { ocupado = true; erro = false; detalheErro = null
                try {
                    conta.entrarComChatGpt(aguardarRetorno = { lifecycle.withResumed {} }) { uri ->
                        context.startActivity(Intent(Intent.ACTION_VIEW, uri))
                    }
                    revisao++
                    onConcluido()
                }
                catch (e: ErroIa) { erro = true; detalheErro = e.message }
                catch (e: kotlinx.coroutines.CancellationException) { throw e }
                catch (_: Exception) { erro = true }
                finally { ocupado = false }
            }
        }) { Text("Entrar com ChatGPT") }
        if (ocupado) LinearProgressIndicator(Modifier.fillMaxWidth())
        if (erro) Text(detalheErro ?: "Não foi possível concluir a operação. Confira a conexão e tente novamente.", color = MaterialTheme.colorScheme.error)
        aviso?.let { Text(it, color = MaterialTheme.colorScheme.onSurfaceVariant) }
        if (!conectada) {
            TextButton(enabled = !ocupado, onClick = { mostrarChave = !mostrarChave }) { Text(if (mostrarChave) "Ocultar chave de API" else "Usar chave de API") }
            if (mostrarChave) {
                OutlinedTextField(value = chave, onValueChange = { chave = it; erro = false }, label = { Text("Chave de API") },
                    visualTransformation = PasswordVisualTransformation(), singleLine = true, enabled = !ocupado, modifier = Modifier.fillMaxWidth())
                Button(enabled = !ocupado && chave.isNotBlank(), onClick = {
                    scope.launch { ocupado = true; try { conta.definirChaveApi(chave); chave = ""; revisao++; onConcluido() } catch (_: Exception) { erro = true } finally { ocupado = false } }
                }) { Text("Salvar chave de API") }
            }
        }
        if (conectada) OutlinedButton(enabled = !ocupado, onClick = {
            scope.launch { ocupado = true; try {
                val revogada = conta.sair(); aviso = if (revogada) null else "Sessão removida deste aparelho; não foi possível confirmar a revogação na OpenAI."
                revisao++; onConcluido()
            } catch (_: Exception) { erro = true } finally { ocupado = false } }
        }) { Text("Sair") }
        if (onVoltar != null) TextButton(onClick = onVoltar) { Text("Voltar") }
    }
}
