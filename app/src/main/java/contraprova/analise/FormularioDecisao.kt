package contraprova.analise

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import contraprova.ui.LocalCoresContraprova

private val OPCOES_DECISAO =
    listOf(
        OpcaoDecisao.APROVAR to "Aprovar",
        OpcaoDecisao.APROVAR_COM_CONDICOES to "Aprovar com condições",
        OpcaoDecisao.NEGAR to "Negar",
        OpcaoDecisao.PEDIR_MAIS_INFORMACOES to "Pedir mais informações",
    )

@Composable
internal fun DialogoRascunhoPendente(
    titulo: String,
    mensagem: String,
    onDescartarEContinuar: () -> Unit,
    onContinuarEditando: () -> Unit,
    onSalvarEContinuar: (() -> Unit)? = null,
    rotuloDescartar: String = "Descartar e continuar",
    rotuloContinuarEditando: String = "Continuar editando",
) {
    AlertDialog(
        onDismissRequest = onContinuarEditando,
        title = { Text(titulo) },
        text = { Text(mensagem) },
        confirmButton = {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                if (onSalvarEContinuar != null) {
                    Button(
                        onClick = onSalvarEContinuar,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Text("Salvar e continuar")
                    }
                    OutlinedButton(
                        onClick = onDescartarEContinuar,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Text(rotuloDescartar)
                    }
                    TextButton(
                        onClick = onContinuarEditando,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Text(rotuloContinuarEditando)
                    }
                } else {
                    Button(
                        onClick = onContinuarEditando,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Text(rotuloContinuarEditando)
                    }
                    OutlinedButton(
                        onClick = onDescartarEContinuar,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Text(rotuloDescartar)
                    }
                }
            }
        },
    )
}

@Composable
fun FormularioDecisao(
    decisao: Decisao,
    onDecisao: (Decisao) -> Unit,
    modifier: Modifier = Modifier,
    chaveRascunho: Any? = null,
    rotuloCondicao: String = "Condição",
    rotuloConfianca: (Int) -> String = { "Confiança: $it%" },
    descricaoConfianca: (Int) -> String = { "Confiança: $it por cento" },
    avisoConfianca: String? = null,
    condicaoRascunho: String? = null,
    onCondicaoRascunho: ((String) -> Unit)? = null,
) {
    var condicaoLocal by rememberSaveable(chaveRascunho) { mutableStateOf("") }
    val condicao = condicaoRascunho ?: condicaoLocal
    val definirCondicao: (String) -> Unit = { novo ->
        if (onCondicaoRascunho != null) {
            onCondicaoRascunho(novo)
        } else {
            condicaoLocal = novo
        }
    }

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Column(modifier = Modifier.fillMaxWidth().selectableGroup()) {
            OPCOES_DECISAO.forEach { (op, rotulo) ->
                val selecionada = decisao.opcao == op
                Row(
                    modifier =
                        Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                            .selectable(
                                selected = selecionada,
                                onClick = { onDecisao(decisao.copy(opcao = op)) },
                                role = Role.RadioButton,
                            ),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    RadioButton(selected = selecionada, onClick = null)
                    Text(rotulo)
                }
            }
        }
        if (decisao.opcao == OpcaoDecisao.APROVAR_COM_CONDICOES) {
            OutlinedTextField(
                value = condicao,
                onValueChange = definirCondicao,
                label = { Text(rotuloCondicao) },
                modifier = Modifier.fillMaxWidth(),
            )
            TextButton(
                enabled = condicao.isNotBlank(),
                onClick = {
                    onDecisao(decisao.copy(condicoes = decisao.condicoes + condicao.trim()))
                    definirCondicao("")
                },
            ) {
                Text("Adicionar condição")
            }
            decisao.condicoes.forEachIndexed { indice, item ->
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Text("• $item", modifier = Modifier.weight(1f))
                    TextButton(
                        onClick = {
                            onDecisao(
                                decisao.copy(
                                    condicoes =
                                        decisao.condicoes.filterIndexed {
                                            i,
                                            _,
                                            ->
                                            i !=
                                                indice
                                        },
                                ),
                            )
                        },
                    ) {
                        Text("Remover")
                    }
                }
            }
        }
        OutlinedTextField(
            value = decisao.justificativa,
            onValueChange = { onDecisao(decisao.copy(justificativa = it)) },
            label = { Text("Justificativa (mínimo 30 caracteres)") },
            modifier = Modifier.fillMaxWidth(),
            minLines = 3,
        )
        Text(rotuloConfianca(decisao.confianca))
        Slider(
            value = decisao.confianca.toFloat(),
            onValueChange = { onDecisao(decisao.copy(confianca = it.toInt())) },
            valueRange = 0f..100f,
            modifier =
                Modifier.semantics {
                    contentDescription =
                        descricaoConfianca(decisao.confianca)
                },
        )
        avisoConfianca?.let { aviso ->
            Text(aviso, color = LocalCoresContraprova.current.warning)
        }
        problemasDecisao(decisao).forEach { problema ->
            Text(
                text = problema,
                color = MaterialTheme.colorScheme.error,
                style = MaterialTheme.typography.bodySmall,
            )
        }
    }
}
