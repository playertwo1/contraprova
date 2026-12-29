package contraprova.config

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import contraprova.dados.PlanoImportacao
import contraprova.dados.TAMANHO_MINIMO_SENHA
import contraprova.ui.Espacamento
import contraprova.ui.LocalCoresContraprova

internal const val AVISO_BACKUP = "O backup leva casos, sessões, anotações, o diário \"levei para o trabalho\" e o histórico dos exercícios rápidos. Sem senha, o arquivo fica legível para quem o abrir. Credenciais da conta não entram no arquivo."

internal class ControleBackupEmAndamento(
    statusInicial: String? = null,
) {
    var statusEmAndamento by mutableStateOf(statusInicial)
        private set

    val ocupado: Boolean
        get() = statusEmAndamento != null

    fun iniciar(mensagem: String): Boolean {
        if (ocupado) return false
        statusEmAndamento = mensagem
        return true
    }

    fun finalizar() {
        statusEmAndamento = null
    }

    suspend inline fun executar(
        mensagem: String,
        bloco: suspend () -> Unit,
    ): Boolean {
        if (!iniciar(mensagem)) return false
        try {
            bloco()
        } finally {
            finalizar()
        }
        return true
    }
}

@Composable
internal fun PainelConfirmacaoBackup(
    titulo: String,
    mensagem: String,
    onDispensar: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val cores = LocalCoresContraprova.current
    Card(
        modifier = modifier.fillMaxWidth().semantics { liveRegion = LiveRegionMode.Polite },
        colors =
            CardDefaults.cardColors(
                containerColor = cores.successContainer,
                contentColor = cores.onSuccessContainer,
            ),
    ) {
        Column(
            modifier = Modifier.padding(Espacamento.xl),
            verticalArrangement = Arrangement.spacedBy(Espacamento.md),
        ) {
            Text(
                text = titulo,
                style = MaterialTheme.typography.titleLarge,
                color = cores.onSuccessContainer,
                modifier = Modifier.semantics { heading() },
            )
            Text(
                text = mensagem,
                style = MaterialTheme.typography.bodyMedium,
                color = cores.onSuccessContainer,
            )
            OutlinedButton(
                onClick = onDispensar,
                modifier = Modifier.heightIn(min = 48.dp),
                colors =
                    ButtonDefaults.outlinedButtonColors(
                        contentColor = cores.onSuccessContainer,
                    ),
            ) {
                Text("Dispensar")
            }
        }
    }
}

@Composable
internal fun IndicadorBackupEmAndamento(
    mensagem: String,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier =
            modifier
                .fillMaxWidth()
                .padding(vertical = Espacamento.xs)
                .semantics(mergeDescendants = true) {},
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(Espacamento.sm),
    ) {
        CircularProgressIndicator(
            modifier = Modifier.size(18.dp),
            strokeWidth = 2.dp,
        )
        Text(
            text = mensagem,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
internal fun DialogoExportar(
    onConfirmar: (String?) -> Unit,
    onCancelar: () -> Unit,
    ocupado: Boolean = false,
) {
    var comSenha by rememberSaveable { mutableStateOf(false) }
    var senha by rememberSaveable { mutableStateOf("") }
    var confirmacao by rememberSaveable { mutableStateOf("") }
    val senhaCurta = senha.isNotEmpty() && senha.length < TAMANHO_MINIMO_SENHA
    val confirmacaoDivergente = confirmacao.isNotEmpty() && senha != confirmacao
    val senhaValida = senha.length >= TAMANHO_MINIMO_SENHA && senha == confirmacao
    AlertDialog(
        onDismissRequest = { if (!ocupado) onCancelar() },
        title = { Text("Exportar backup") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                Text(
                    "O arquivo inclui o diário e todas as suas anotações. Guarde-o em local seguro.",
                )
                Column(Modifier.selectableGroup()) {
                    listOf(
                        false to "Sem senha",
                        true to "Com senha (recomendado)",
                    ).forEach { (valor, rotulo) ->
                        OpcaoRadioDialogo(
                            texto = rotulo,
                            selecionada = comSenha == valor,
                            enabled = !ocupado,
                            onSelecionar = { comSenha = valor },
                        )
                    }
                }
                if (comSenha) {
                    OutlinedTextField(
                        value = senha,
                        onValueChange = { senha = it },
                        enabled = !ocupado,
                        singleLine = true,
                        isError = senhaCurta,
                        label = { Text("Senha (mín. $TAMANHO_MINIMO_SENHA caracteres)") },
                        supportingText = {
                            if (senhaCurta) {
                                Text("Use pelo menos $TAMANHO_MINIMO_SENHA caracteres.")
                            }
                        },
                        visualTransformation = PasswordVisualTransformation(),
                        modifier = Modifier.fillMaxWidth(),
                    )
                    OutlinedTextField(
                        value = confirmacao,
                        onValueChange = { confirmacao = it },
                        enabled = !ocupado,
                        singleLine = true,
                        isError = confirmacaoDivergente,
                        label = { Text("Repita a senha") },
                        supportingText = {
                            if (confirmacaoDivergente) {
                                Text("As senhas não conferem.")
                            }
                        },
                        visualTransformation = PasswordVisualTransformation(),
                        modifier = Modifier.fillMaxWidth(),
                    )
                    Text(
                        "Sem a senha não há como recuperar o arquivo.",
                        style = MaterialTheme.typography.bodySmall,
                    )
                }
            }
        },
        confirmButton = {
            TextButton(
                onClick = { onConfirmar(if (comSenha) senha else null) },
                enabled = !ocupado && (!comSenha || senhaValida),
            ) { Text("Exportar") }
        },
        dismissButton = { TextButton(onClick = onCancelar, enabled = !ocupado) { Text("Cancelar") } },
    )
}

@Composable
internal fun DialogoSenhaImportacao(
    erro: String?,
    onConfirmar: (String) -> Unit,
    onCancelar: () -> Unit,
    ocupado: Boolean = false,
    statusOcupado: String? = null,
) {
    var senha by rememberSaveable { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = { if (!ocupado) onCancelar() },
        title = { Text("Backup protegido por senha") },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(Espacamento.sm),
            ) {
                OutlinedTextField(value = senha, onValueChange = {
                    senha = it
                }, enabled = !ocupado, singleLine = true, label = {
                    Text("Senha")
                }, visualTransformation = PasswordVisualTransformation(), modifier = Modifier.fillMaxWidth())
                if (ocupado) {
                    IndicadorBackupEmAndamento(statusOcupado ?: "Abrindo backup…")
                }
                erro?.let { Text(it, color = MaterialTheme.colorScheme.error) }
            }
        },
        confirmButton = {
            TextButton(
                onClick = { onConfirmar(senha) },
                enabled = !ocupado && senha.isNotEmpty(),
            ) { Text("Abrir") }
        },
        dismissButton = { TextButton(onClick = onCancelar, enabled = !ocupado) { Text("Cancelar") } },
    )
}

@Composable
internal fun DialogoPrevia(
    plano: PlanoImportacao,
    onConfirmar: () -> Unit,
    onCancelar: () -> Unit,
    ocupado: Boolean = false,
) {
    AlertDialog(
        onDismissRequest = { if (!ocupado) onCancelar() },
        title = { Text("Prévia da importação") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                plano.resumos.forEach { r ->
                    Text(
                        "${r.tipo}: ${r.novos} novo(s), ${r.substituidos} substituído(s) pelo backup, ${r.mantidos} mantido(s) por serem mais recentes, ${r.iguais} igual(is).",
                        style = MaterialTheme.typography.bodyMedium,
                    )
                }
                Spacer(Modifier.height(8.dp))
                if (plano.conflitos.isEmpty()) {
                    Text("Nenhum conflito.")
                } else {
                    Text(
                        "Conflitos (vale o registro mais recente):",
                        style = MaterialTheme.typography.titleSmall,
                    )
                    plano.conflitos.take(LIMITE_CONFLITOS_VISIVEIS).forEach {
                        Text(
                            "• ${it.tipo} “${it.rotulo}”: ${if (it.backupSubstitui) "o backup é mais recente e substitui" else "o atual é mais recente e fica"}",
                            style = MaterialTheme.typography.bodySmall,
                        )
                    }
                    if (plano.conflitos.size > LIMITE_CONFLITOS_VISIVEIS) {
                        Text(
                            "… e mais ${plano.conflitos.size - LIMITE_CONFLITOS_VISIVEIS} conflito(s).",
                            style = MaterialTheme.typography.bodySmall,
                        )
                    }
                }
                Spacer(Modifier.height(8.dp))
                Text(
                    "Os modelos e o tema do backup substituem os atuais. A importação é tudo ou nada: se algo falhar, nada muda.",
                    style = MaterialTheme.typography.bodySmall,
                )
            }
        },
        confirmButton = { TextButton(onClick = onConfirmar, enabled = !ocupado) { Text("Importar") } },
        dismissButton = { TextButton(onClick = onCancelar, enabled = !ocupado) { Text("Cancelar") } },
    )
}

private const val LIMITE_CONFLITOS_VISIVEIS = 20
