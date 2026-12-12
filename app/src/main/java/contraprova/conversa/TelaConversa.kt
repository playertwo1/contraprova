package contraprova.conversa

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewmodel.compose.viewModel
import contraprova.caso.Caso
import contraprova.progresso.RegistrarTempoAtivo
import contraprova.ui.PainelErroIa

@Composable
fun TelaConversa(caso: Caso, inicial: SessaoConversa, cliente: ClienteVirtual, arquivo: ArquivoConversas, onSessao:(SessaoConversa)->Unit, onAvaliar:(SessaoConversa)->Unit, onVoltar:()->Unit, onSecundaria:(()->Unit)?=null) {
    val fabrica = remember(caso, inicial.id, cliente, arquivo) {
        object : ViewModelProvider.Factory {
            @Suppress("UNCHECKED_CAST")
            override fun <T : ViewModel> create(modelClass: Class<T>): T =
                ConversaViewModel(caso, inicial, cliente, arquivo) as T
        }
    }
    val modelo = viewModel<ConversaViewModel>(key = "conversa-${inicial.id}", factory = fabrica)
    // O ViewModel sobrevive à recriação; o callback da tela não: registra ao entrar e solta ao sair.
    DisposableEffect(modelo, onSessao) {
        modelo.definirAoSessao(onSessao)
        onDispose { modelo.definirAoSessao(null) }
    }
    val estado by modelo.estado.collectAsState()
    RegistrarTempoAtivo(inicial.id)
    BackHandler { if (estado.carregando) modelo.cancelar() else onVoltar() }

    Column(Modifier.fillMaxSize().safeDrawingPadding().imePadding().padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            TextButton(onClick = onVoltar) { Text("← Início") }
            Text("${falasDoGerente(estado.sessao)} de ${cliente.limiteFalas} falas", modifier = Modifier.padding(12.dp))
        }
        Text("Conversa com ${estado.sessao.persona?.nome ?: "o cliente"}", style = MaterialTheme.typography.titleLarge)
        Text("Humor: ${estado.sessao.humor}", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        LazyColumn(Modifier.weight(1f).fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            items(estado.sessao.mensagens, key = { it.id }) { mensagem ->
                Card(Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(12.dp)) {
                        Text(if (mensagem.autor == Autor.GERENTE) "Gerente" else "Cliente", style = MaterialTheme.typography.labelLarge)
                        Text(mensagem.texto)
                    }
                }
            }
        }
        estado.erro?.let { falha -> PainelErroIa(falha, onTentarDeNovo = modelo::enviar, onSecundaria = onSecundaria) }
        if (estado.carregando) {
            LinearProgressIndicator(Modifier.fillMaxWidth())
            Text("O cliente está respondendo…")
            TextButton(onClick = modelo::cancelar) { Text("Cancelar") }
        }
        val fechado = estado.sessao.encerramento != null || falasDoGerente(estado.sessao) >= cliente.limiteFalas
        if (!fechado) {
            OutlinedTextField(estado.texto, modelo::editar, Modifier.fillMaxWidth(), label = { Text("Sua fala") }, enabled = !estado.carregando)
            Button(onClick = modelo::enviar, enabled = podeEnviar(estado.sessao, cliente.limiteFalas, estado.texto, estado.carregando), modifier = Modifier.fillMaxWidth()) { Text("Enviar") }
        }
        estado.sessao.encerramento?.let { Text("O cliente encerrou: $it") }
        // Nunca avalia com resposta pendente, nem no limite de falas: a avaliação espera o último turno chegar.
        if (podeAvaliar(estado.sessao) && !estado.carregando) {
            OutlinedButton(onClick = { onAvaliar(estado.sessao) }, modifier = Modifier.fillMaxWidth()) {
                Text(if (fechado) "Ver avaliação" else "Encerrar e avaliar")
            }
        }
    }
}
