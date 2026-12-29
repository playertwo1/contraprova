package contraprova.config

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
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
import androidx.compose.ui.unit.dp
import contraprova.dados.EsforcoRaciocinio
import contraprova.dados.TipoProvedorIa
import contraprova.dados.esforcosDisponiveis
import contraprova.dados.modelosSugeridos
import contraprova.ia.Papel
import contraprova.ui.Espacamento

private const val OUTRO = "__outro__"

@Composable
internal fun DialogoModelo(
    papel: Papel,
    provedorAtual: TipoProvedorIa,
    modeloAtual: String,
    esforcoAtual: EsforcoRaciocinio,
    onConfirmar: (TipoProvedorIa, String, EsforcoRaciocinio) -> Unit,
    onCancelar: () -> Unit,
) {
    val eSugerido = modeloAtual in modelosSugeridos(provedorAtual)
    var provedor by rememberSaveable(papel) { mutableStateOf(provedorAtual) }
    var selecao by rememberSaveable(papel) { mutableStateOf(if (eSugerido) modeloAtual else OUTRO) }
    var outroId by rememberSaveable(papel) { mutableStateOf(if (eSugerido) "" else modeloAtual) }
    var esforco by rememberSaveable(papel) {
        mutableStateOf(
            if (esforcoAtual in esforcosDisponiveis(provedorAtual)) esforcoAtual else EsforcoRaciocinio.ALTO,
        )
    }
    val valorFinal = if (selecao == OUTRO) outroId.trim() else selecao

    fun trocarProvedor(novo: TipoProvedorIa) {
        if (novo == provedor) return
        provedor = novo
        val sugeridos = modelosSugeridos(novo)
        if (selecao != OUTRO && selecao !in sugeridos) selecao = sugeridos.first()
        if (esforco !in esforcosDisponiveis(novo)) esforco = EsforcoRaciocinio.ALTO
    }

    AlertDialog(
        onDismissRequest = onCancelar,
        title = { Text(rotuloPapel(papel)) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                Text("Provedor", style = MaterialTheme.typography.titleSmall)
                Column(Modifier.selectableGroup()) {
                    TipoProvedorIa.entries.forEach { opcao ->
                        OpcaoRadioDialogo(
                            texto = opcao.rotulo,
                            selecionada = provedor == opcao,
                            onSelecionar = { trocarProvedor(opcao) },
                        )
                    }
                }
                Spacer(Modifier.height(12.dp))
                Text("Modelo", style = MaterialTheme.typography.titleSmall)
                Column(Modifier.selectableGroup()) {
                    (modelosSugeridos(provedor) + OUTRO).forEach { opcao ->
                        OpcaoRadioDialogo(
                            texto = if (opcao == OUTRO) "Outro ID" else opcao,
                            selecionada = selecao == opcao,
                            onSelecionar = { selecao = opcao },
                        )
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
                Spacer(Modifier.height(12.dp))
                Text("Esforço de raciocínio", style = MaterialTheme.typography.titleSmall)
                Column(Modifier.selectableGroup()) {
                    esforcosDisponiveis(provedor).forEach { opcao ->
                        OpcaoRadioDialogo(
                            texto = opcao.rotulo,
                            selecionada = esforco == opcao,
                            onSelecionar = { esforco = opcao },
                        )
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = { onConfirmar(provedor, valorFinal, esforco) }, enabled = valorFinal.isNotBlank()) {
                Text("Salvar")
            }
        },
        dismissButton = { TextButton(onClick = onCancelar) { Text("Cancelar") } },
    )
}

@Composable
internal fun OpcaoRadioDialogo(
    texto: String,
    selecionada: Boolean,
    onSelecionar: () -> Unit,
    enabled: Boolean = true,
) {
    Row(
        Modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp)
            .selectable(
                selected = selecionada,
                enabled = enabled,
                onClick = onSelecionar,
                role = Role.RadioButton,
            ).padding(vertical = Espacamento.xs),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        RadioButton(selected = selecionada, enabled = enabled, onClick = null)
        Spacer(Modifier.width(12.dp))
        Text(texto)
    }
}
