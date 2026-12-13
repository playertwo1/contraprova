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
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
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
import contraprova.dados.CicloBackup
import contraprova.dados.DadosBackup
import contraprova.dados.TrechoBackup
import contraprova.dados.ImportadorBackup
import contraprova.dados.PlanoImportacao
import contraprova.dados.RegistroFalhas
import contraprova.dados.SenhaBackupInvalida
import contraprova.dados.TAMANHO_MINIMO_SENHA
import contraprova.dados.abrirBanco
import contraprova.dados.decifrarBackup
import contraprova.dados.ehBackupCifrado
import contraprova.dados.exportarBackup
import contraprova.dados.lerBackup
import contraprova.dados.lerTextoLimitado
import contraprova.dados.planejarImportacao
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
private const val AVISO_BACKUP = "O backup leva casos, sessões, anotações e o diário \"levei para o trabalho\". Sem senha, o arquivo fica legível para quem o abrir. Credenciais da conta não entram no arquivo."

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
    var dialogoExportar by remember { mutableStateOf(false) }
    var senhaExportacao by rememberSaveable { mutableStateOf<String?>(null) }
    var exportacaoComSenha by rememberSaveable { mutableStateOf(false) }
    var textoCifrado by remember { mutableStateOf<String?>(null) }
    var erroSenhaImportacao by remember { mutableStateOf<String?>(null) }
    var previa by remember { mutableStateOf<PlanoImportacao?>(null) }
    val backupDisponivel = casos != null && sessoes != null && conversas != null && progresso != null

    suspend fun capturarDadosAtuais(): DadosBackup {
        val progressoDao = abrirBanco(context).progressoDao()
        return DadosBackup(
            casos = casos!!.listar(), analises = sessoes!!.listar(), conversas = conversas!!.listar(),
            mapas = progresso!!.exportarMapas(), revisoes = progresso.exportarRevisoes(), diario = progresso.diario(),
            ciclos = progressoDao.ciclos().map { CicloBackup(it.id, it.inicioMs, it.fimMs) },
            trechos = progressoDao.trechos().map { TrechoBackup(it.id, it.sessaoId, it.inicioMs, it.fimMs) },
            configuracao = repo.carregar(),
        )
    }

    suspend fun prepararPrevia(texto: String) {
        val plano = withContext(Dispatchers.IO) { planejarImportacao(lerBackup(texto), capturarDadosAtuais()) }
        previa = plano
    }

    val exportar = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri ->
        val senha = senhaExportacao
        senhaExportacao = null
        if (uri != null && exportacaoComSenha && senha.isNullOrEmpty()) {
            exportacaoComSenha = false
            mensagemBackup = "A senha foi perdida. O backup não foi gravado; exporte novamente."
            return@rememberLauncherForActivityResult
        }
        exportacaoComSenha = false
        if (uri != null && backupDisponivel) scope.launch {
            try {
                val texto = withContext(Dispatchers.IO) { exportarBackup(capturarDadosAtuais(), senha) }
                withContext(Dispatchers.IO) { context.contentResolver.openOutputStream(uri)?.bufferedWriter()?.use { it.write(texto) } ?: error("Não foi possível gravar o arquivo.") }
                mensagemBackup = if (senha != null) "Backup exportado com senha." else "Backup exportado."
            } catch (e: CancellationException) { throw e
            } catch (e: Exception) {
                RegistroFalhas.registrar("exportar backup", e)
                mensagemBackup = "Não foi possível exportar o backup."
            }
        }
    }
    val importar = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null && backupDisponivel) scope.launch {
            try {
                val texto = withContext(Dispatchers.IO) { context.contentResolver.openInputStream(uri)?.use { lerTextoLimitado(it) } ?: error("Não foi possível ler o arquivo.") }
                if (ehBackupCifrado(texto)) { erroSenhaImportacao = null; textoCifrado = texto } else prepararPrevia(texto)
            } catch (e: CancellationException) { throw e
            } catch (e: IllegalArgumentException) {
                RegistroFalhas.registrar("ler backup", e)
                mensagemBackup = "Backup não importado: ${e.message ?: "arquivo inválido"}"
            } catch (e: Exception) {
                RegistroFalhas.registrar("ler backup", e)
                mensagemBackup = "Backup não importado: não foi possível ler o arquivo."
            }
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
        Text(AVISO_BACKUP, style=MaterialTheme.typography.bodySmall, color=MaterialTheme.colorScheme.onSurfaceVariant)
        TextButton(onClick={dialogoExportar=true}) { Text("Exportar backup") }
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

    if (dialogoExportar) {
        DialogoExportar(
            onConfirmar = { senha ->
                dialogoExportar = false
                senhaExportacao = senha
                exportacaoComSenha = senha != null
                exportar.launch(if (senha != null) "contraprova-backup-cifrado.json" else "contraprova-backup.json")
            },
            onCancelar = { dialogoExportar = false },
        )
    }
    textoCifrado?.let { cifrado ->
        DialogoSenhaImportacao(
            erro = erroSenhaImportacao,
            onConfirmar = { senha ->
                scope.launch {
                    try {
                        val aberto = withContext(Dispatchers.IO) { decifrarBackup(cifrado, senha) }
                        textoCifrado = null
                        prepararPrevia(aberto)
                    } catch (e: CancellationException) { throw e
                    } catch (e: SenhaBackupInvalida) {
                        erroSenhaImportacao = "Senha incorreta ou arquivo alterado."
                    } catch (e: IllegalArgumentException) {
                        RegistroFalhas.registrar("abrir backup cifrado", e)
                        textoCifrado = null
                        mensagemBackup = "Backup não importado: ${e.message ?: "arquivo inválido"}"
                    } catch (e: Exception) {
                        RegistroFalhas.registrar("abrir backup cifrado", e)
                        textoCifrado = null
                        mensagemBackup = "Backup não importado: não foi possível abrir o arquivo."
                    }
                }
            },
            onCancelar = { textoCifrado = null; erroSenhaImportacao = null },
        )
    }
    previa?.let { plano ->
        DialogoPrevia(
            plano = plano,
            onConfirmar = {
                previa = null
                scope.launch {
                    try {
                        withContext(Dispatchers.IO) { ImportadorBackup(abrirBanco(context).restauracaoDao()).aplicar(plano) }
                        val nova = repo.carregar(); config = nova; aoAlterarConfig(nova)
                        mensagemBackup = "Backup importado: ${plano.pacote.casos.size} casos e ${plano.pacote.analises.size + plano.pacote.conversas.size} sessões no total, mais o progresso e as configurações."
                    } catch (e: CancellationException) { throw e
                    } catch (e: Exception) {
                        RegistroFalhas.registrar("importar backup", e)
                        mensagemBackup = "Backup não importado: ocorreu um erro e nada foi alterado."
                    }
                }
            },
            onCancelar = { previa = null; mensagemBackup = "Importação cancelada. Nada foi alterado." },
        )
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

@Composable
private fun DialogoExportar(onConfirmar: (String?) -> Unit, onCancelar: () -> Unit) {
    var comSenha by remember { mutableStateOf(false) }
    var senha by remember { mutableStateOf("") }
    var confirmacao by remember { mutableStateOf("") }
    val senhaValida = senha.length >= TAMANHO_MINIMO_SENHA && senha == confirmacao
    AlertDialog(
        onDismissRequest = onCancelar,
        title = { Text("Exportar backup") },
        text = {
            Column {
                Text("O arquivo inclui o diário e todas as suas anotações. Guarde-o em local seguro.")
                listOf(false to "Sem senha", true to "Com senha (recomendado)").forEach { (valor, rotulo) ->
                    Row(
                        Modifier.fillMaxWidth().selectable(selected = comSenha == valor, onClick = { comSenha = valor }, role = Role.RadioButton).padding(vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        RadioButton(selected = comSenha == valor, onClick = null)
                        Spacer(Modifier.width(12.dp))
                        Text(rotulo)
                    }
                }
                if (comSenha) {
                    OutlinedTextField(value = senha, onValueChange = { senha = it }, singleLine = true, label = { Text("Senha (mín. $TAMANHO_MINIMO_SENHA caracteres)") }, visualTransformation = PasswordVisualTransformation(), modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(value = confirmacao, onValueChange = { confirmacao = it }, singleLine = true, label = { Text("Repita a senha") }, visualTransformation = PasswordVisualTransformation(), modifier = Modifier.fillMaxWidth())
                    Text("Sem a senha não há como recuperar o arquivo.", style = MaterialTheme.typography.bodySmall)
                }
            }
        },
        confirmButton = { TextButton(onClick = { onConfirmar(if (comSenha) senha else null) }, enabled = !comSenha || senhaValida) { Text("Exportar") } },
        dismissButton = { TextButton(onClick = onCancelar) { Text("Cancelar") } },
    )
}

@Composable
private fun DialogoSenhaImportacao(erro: String?, onConfirmar: (String) -> Unit, onCancelar: () -> Unit) {
    var senha by remember { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onCancelar,
        title = { Text("Backup protegido por senha") },
        text = {
            Column {
                OutlinedTextField(value = senha, onValueChange = { senha = it }, singleLine = true, label = { Text("Senha") }, visualTransformation = PasswordVisualTransformation(), modifier = Modifier.fillMaxWidth())
                erro?.let { Text(it, color = MaterialTheme.colorScheme.error) }
            }
        },
        confirmButton = { TextButton(onClick = { onConfirmar(senha) }, enabled = senha.isNotEmpty()) { Text("Abrir") } },
        dismissButton = { TextButton(onClick = onCancelar) { Text("Cancelar") } },
    )
}

@Composable
private fun DialogoPrevia(plano: PlanoImportacao, onConfirmar: () -> Unit, onCancelar: () -> Unit) {
    AlertDialog(
        onDismissRequest = onCancelar,
        title = { Text("Prévia da importação") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                plano.resumos.forEach { r ->
                    Text("${r.tipo}: ${r.novos} novo(s), ${r.substituidos} substituído(s) pelo backup, ${r.mantidos} mantido(s) por serem mais recentes, ${r.iguais} igual(is).", style = MaterialTheme.typography.bodyMedium)
                }
                Spacer(Modifier.height(8.dp))
                if (plano.conflitos.isEmpty()) Text("Nenhum conflito.") else {
                    Text("Conflitos (vale o registro mais recente):", style = MaterialTheme.typography.titleSmall)
                    plano.conflitos.take(LIMITE_CONFLITOS_VISIVEIS).forEach {
                        Text("• ${it.tipo} “${it.rotulo}”: ${if (it.backupSubstitui) "o backup é mais recente e substitui" else "o atual é mais recente e fica"}", style = MaterialTheme.typography.bodySmall)
                    }
                    if (plano.conflitos.size > LIMITE_CONFLITOS_VISIVEIS) Text("… e mais ${plano.conflitos.size - LIMITE_CONFLITOS_VISIVEIS} conflito(s).", style = MaterialTheme.typography.bodySmall)
                }
                Spacer(Modifier.height(8.dp))
                Text("Os modelos e o tema do backup substituem os atuais. A importação é tudo ou nada: se algo falhar, nada muda.", style = MaterialTheme.typography.bodySmall)
            }
        },
        confirmButton = { TextButton(onClick = onConfirmar) { Text("Importar") } },
        dismissButton = { TextButton(onClick = onCancelar) { Text("Cancelar") } },
    )
}

private const val LIMITE_CONFLITOS_VISIVEIS = 20
