package contraprova.config

import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.ui.platform.LocalContext
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.sizeIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.selection.selectable
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.unit.dp
import contraprova.dados.ConfigApp
import contraprova.dados.RepositorioConfig
import contraprova.dados.ModoTema
import contraprova.dados.DadosBackup
import contraprova.dados.montarBackup
import contraprova.dados.lerBackup
import contraprova.caso.ArquivoCasos
import contraprova.analise.ArquivoSessoes
import contraprova.conversa.ArquivoConversas
import contraprova.progresso.ServicoProgresso
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import contraprova.ia.Papel
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch

private val MODELOS_SUGERIDOS = listOf("gpt-6.2-astra", "gpt-6.1-terra", "gpt-6-luna")
private const val OUTRO = "__outro__"

private fun rotuloPapel(papel: Papel): String = when (papel) {
    Papel.GERADOR -> "Gerador de casos"
    Papel.PERSONA -> "Personagem do cliente"
    Papel.CONTRAPROVA -> "Contraprova"
    Papel.AVALIADOR -> "Avaliador"
}

@Composable
fun TelaConfiguracoes(repo: RepositorioConfig, onVoltar: () -> Unit, configAtual: ConfigApp = ConfigApp(), aoAlterarConfig: (ConfigApp) -> Unit = {}, abrirConta: () -> Unit = {}, casos: ArquivoCasos? = null, sessoes: ArquivoSessoes? = null, conversas: ArquivoConversas? = null, progresso: ServicoProgresso? = null, testarIa: () -> Unit = {}) {
    var config by remember { mutableStateOf<ConfigApp?>(null) }
    var papelEditando by remember { mutableStateOf<Papel?>(null) }
    var erro by remember { mutableStateOf<String?>(null) }
    val scope = rememberCoroutineScope()
    val context = LocalContext.current
    var mensagemBackup by remember { mutableStateOf<String?>(null) }
    val exportar = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri ->
        if (uri != null && casos != null && sessoes != null && conversas != null && progresso != null) scope.launch {
            try {
                val texto = withContext(Dispatchers.IO) { montarBackup(DadosBackup(casos=casos.listar(), analises=sessoes.listar(), conversas=conversas.listar(), mapas=progresso.exportarMapas(), revisoes=progresso.exportarRevisoes(), diario=progresso.diario(), configuracao=repo.carregar())) }
                withContext(Dispatchers.IO) { context.contentResolver.openOutputStream(uri)?.bufferedWriter()?.use { it.write(texto) } ?: error("Não foi possível gravar o arquivo.") }
                mensagemBackup = "Backup exportado."
            } catch (e: Exception) { mensagemBackup = "Não foi possível exportar o backup: ${e.message ?: "erro de leitura/gravação"}" }
        }
    }
    val importar = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null && casos != null && sessoes != null && conversas != null && progresso != null) scope.launch {
            try {
                val texto = withContext(Dispatchers.IO) { context.contentResolver.openInputStream(uri)?.bufferedReader()?.use { it.readText() } ?: error("Não foi possível ler o arquivo.") }
                val b = withContext(Dispatchers.IO) { lerBackup(texto) }
                withContext(Dispatchers.IO) {
                    b.casos.forEach { casos.salvar(it) }; b.analises.forEach { sessoes.salvar(it) }; b.conversas.forEach { conversas.salvar(it) }
                    b.mapas.forEach { progresso.importarMapa(it) }; progresso.importarRevisoes(b.revisoes); progresso.importarDiario(b.diario); repo.salvar(b.configuracao)
                }
                val nova = repo.carregar(); config = nova; aoAlterarConfig(nova)
                mensagemBackup = "${b.casos.size} casos, ${b.analises.size + b.conversas.size} sessões e as configurações (modelos e tema) importados."
            } catch (e: Exception) { mensagemBackup = "Backup não importado: ${e.message ?: "arquivo inválido"}" }
        }
    }

    BackHandler(onBack = onVoltar)

    // Room executa suspend fora da thread principal.
    LaunchedEffect(repo) {
        try {
            config = repo.carregar()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            erro = "Não foi possível carregar as configurações."
        }
    }

    fun salvarModelo(papel: Papel, id: String) {
        val atual = config ?: return
        val nova = atual.copy(modelos = atual.modelos + (papel to id))
        scope.launch {
            try {
                repo.salvar(nova)
                config = nova
                erro = null
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                erro = "Não foi possível salvar."
            }
        }
    }

    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp)) {
        TextButton(onClick = onVoltar) { Text("Voltar") }
        Text("Configurações", style = MaterialTheme.typography.headlineMedium, modifier = Modifier.semantics { heading() })
        TextButton(onClick=abrirConta) { Text("Conta") }
        TextButton(onClick=testarIa) { Text("Testar IA") }
        Text("Aparência", style=MaterialTheme.typography.titleMedium)
        Row(horizontalArrangement=Arrangement.spacedBy(8.dp)) { ModoTema.entries.forEach { modo -> TextButton(onClick={ scope.launch { val nova=(config ?: configAtual).copy(modoTema=modo); repo.salvar(nova); config=nova; aoAlterarConfig(nova) } }) { Text(if((config ?: configAtual).modoTema==modo) "✓ ${modo.name.lowercase().replaceFirstChar { it.uppercase() }}" else modo.name.lowercase().replaceFirstChar { it.uppercase() }) } } }
        Text("Backup", style=MaterialTheme.typography.titleMedium)
        TextButton(onClick={exportar.launch("contraprova-backup.json")}) { Text("Exportar backup") }
        TextButton(onClick={importar.launch(arrayOf("application/json"))}) { Text("Importar backup") }
        mensagemBackup?.let { Text(it, color=MaterialTheme.colorScheme.onSurfaceVariant) }
        Spacer(Modifier.height(8.dp))
        Text("Modelos por papel", style = MaterialTheme.typography.titleMedium)
        Spacer(Modifier.height(8.dp))

        val c = config
        if (c == null) {
            if (erro == null) Text("Carregando…")
        } else {
            Papel.entries.forEach { papel ->
                Column(
                    Modifier
                        .fillMaxWidth()
                        .sizeIn(minHeight = 48.dp)
                        .clickable { papelEditando = papel }
                        .padding(vertical = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(2.dp),
                ) {
                    Text(rotuloPapel(papel), style = MaterialTheme.typography.bodyLarge)
                    Text(
                        c.modelos[papel].orEmpty(),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }

        erro?.let {
            Spacer(Modifier.height(8.dp))
            Text(it, color = MaterialTheme.colorScheme.error)
        }
    }

    val editando = papelEditando
    val atual = config
    if (editando != null && atual != null) {
        key(editando) {
            DialogoModelo(
                papel = editando,
                atual = atual.modelos[editando].orEmpty(),
                onConfirmar = { id ->
                    papelEditando = null
                    salvarModelo(editando, id)
                },
                onCancelar = { papelEditando = null },
            )
        }
    }
}

@Composable
private fun DialogoModelo(
    papel: Papel,
    atual: String,
    onConfirmar: (String) -> Unit,
    onCancelar: () -> Unit,
) {
    val eSugerido = atual in MODELOS_SUGERIDOS
    var selecao by remember { mutableStateOf(if (eSugerido) atual else OUTRO) }
    var outroId by remember { mutableStateOf(if (eSugerido) "" else atual) }
    val valorFinal = if (selecao == OUTRO) outroId.trim() else selecao

    AlertDialog(
        onDismissRequest = onCancelar,
        title = { Text(rotuloPapel(papel)) },
        text = {
            Column {
                (MODELOS_SUGERIDOS + OUTRO).forEach { opcao ->
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .selectable(
                                selected = selecao == opcao,
                                onClick = { selecao = opcao },
                                role = Role.RadioButton,
                            )
                            .padding(vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        RadioButton(selected = selecao == opcao, onClick = null)
                        Spacer(Modifier.width(12.dp))
                        Text(if (opcao == OUTRO) "Outro ID" else opcao)
                    }
                }
                if (selecao == OUTRO) {
                    OutlinedTextField(
                        value = outroId,
                        onValueChange = { outroId = it },
                        singleLine = true,
                        label = { Text("ID do modelo") },
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            }
        },
        confirmButton = {
            TextButton(onClick = { onConfirmar(valorFinal) }, enabled = valorFinal.isNotBlank()) {
                Text("Salvar")
            }
        },
        dismissButton = { TextButton(onClick = onCancelar) { Text("Cancelar") } },
    )
}
