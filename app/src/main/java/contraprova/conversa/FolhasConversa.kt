package contraprova.conversa

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.PrimaryTabRow
import androidx.compose.material3.SuggestionChip
import androidx.compose.material3.SuggestionChipDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import contraprova.caso.Caso
import contraprova.caso.ConteudoDossieSomenteLeitura
import contraprova.caso.LinhaContexto
import contraprova.caso.SecaoContexto
import contraprova.ia.ErroIa
import contraprova.ia.TipoErroIa
import contraprova.ui.IconesContraprova
import contraprova.ui.LocalAbrirConta
import contraprova.ui.Raios
import contraprova.ui.textoErro

internal enum class AbaContextoConversa { DOSSIE, PERSONA }

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun FolhaContextoConversa(
    caso: Caso,
    persona: PersonaCliente?,
    abaAtual: AbaContextoConversa,
    onSelecionarAba: (AbaContextoConversa) -> Unit,
    onDispensar: () -> Unit,
) {
    val estadoFolha = rememberModalBottomSheetState(skipPartiallyExpanded = false)
    ModalBottomSheet(
        onDismissRequest = onDispensar,
        sheetState = estadoFolha,
        containerColor = MaterialTheme.colorScheme.surface,
    ) {
        val indiceAba = if (abaAtual == AbaContextoConversa.DOSSIE) 0 else 1
        PrimaryTabRow(
            selectedTabIndex = indiceAba,
            containerColor = MaterialTheme.colorScheme.surface,
        ) {
            Tab(
                selected = abaAtual == AbaContextoConversa.DOSSIE,
                onClick = { onSelecionarAba(AbaContextoConversa.DOSSIE) },
                text = { Text("Dossiê") },
            )
            Tab(
                selected = abaAtual == AbaContextoConversa.PERSONA,
                onClick = { onSelecionarAba(AbaContextoConversa.PERSONA) },
                text = { Text("Persona") },
            )
        }
        Column(
            modifier =
                Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 16.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            when (abaAtual) {
                AbaContextoConversa.DOSSIE -> ConteudoDossieSomenteLeitura(caso)
                AbaContextoConversa.PERSONA -> ConteudoPersonaConversa(persona)
            }
            Spacer(Modifier.height(16.dp))
        }
    }
}

@Composable
private fun ConteudoPersonaConversa(persona: PersonaCliente?) {
    if (persona == null) {
        Text(
            "Persona ainda não disponível.",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        return
    }
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text(
            text = persona.nome,
            style = MaterialTheme.typography.titleLarge,
            color = MaterialTheme.colorScheme.onSurface,
        )
        Text(
            text = "${persona.idade} anos · ${persona.cargo}",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        LinhaContexto("Temperamento", persona.temperamento)
        LinhaContexto("Estilo de fala", persona.estiloFala, divisoria = false)

        listOf(
            "Prioridades" to persona.prioridades,
            "O que irrita" to persona.irritaCom,
            "Objeções esperadas" to persona.objecoes,
        ).forEach { (titulo, itens) ->
            SecaoContexto(titulo) {
                if (itens.isEmpty()) {
                    Text(
                        "Nenhum item registrado",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 12.dp),
                    )
                } else {
                    Column(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 12.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        itens.forEach { item ->
                            Text("• $item", style = MaterialTheme.typography.bodyMedium)
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun FolhaDicaTreinador(
    dicasUsadas: Int,
    dicaLocal: DicaLocalConversa,
    dicaIa: DicaIaConversa?,
    carregandoDicaIa: Boolean,
    erroDicaIa: ErroIa?,
    onAplicarDica: (String) -> Unit,
    onSolicitarDicaIa: () -> Unit,
    onCancelarDicaIa: () -> Unit,
    onSecundaria: (() -> Unit)?,
    onDispensar: () -> Unit,
) {
    val estadoFolha = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var rascunhoIa by remember(dicaIa?.sugestaoFala) {
        mutableStateOf(dicaIa?.sugestaoFala.orEmpty())
    }

    ModalBottomSheet(
        onDismissRequest = onDispensar,
        sheetState = estadoFolha,
        containerColor = MaterialTheme.colorScheme.surface,
    ) {
        Column(
            modifier =
                Modifier
                    .fillMaxWidth()
                    .imePadding()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 16.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = "Dica do treinador",
                    style = MaterialTheme.typography.titleLarge,
                    color = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.semantics { heading() },
                )
                if (dicasUsadas > 0) {
                    Surface(
                        shape = CircleShape,
                        color = MaterialTheme.colorScheme.primaryContainer,
                    ) {
                        Text(
                            text = formatarContagemDicas(dicasUsadas),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onPrimaryContainer,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                        )
                    }
                }
            }

            Surface(
                color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f),
                shape = RoundedCornerShape(Raios.padrao),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(
                    modifier = Modifier.padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Icon(
                            imageVector = IconesContraprova.Alvo,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(16.dp),
                        )
                        Text(
                            text = "Foco sugerido",
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.primary,
                        )
                    }
                    Text(
                        text = dicaLocal.foco,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                }
            }

            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = "Sugestões rápidas (offline)",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                dicaLocal.sugestoes.forEach { sugestao ->
                    SuggestionChip(
                        onClick = { onAplicarDica(sugestao) },
                        label = {
                            Text(
                                text = sugestao,
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurface,
                                modifier = Modifier.padding(vertical = 8.dp),
                            )
                        },
                        shape = RoundedCornerShape(Raios.sm),
                        colors =
                            SuggestionChipDefaults.suggestionChipColors(
                                containerColor = MaterialTheme.colorScheme.surface,
                                labelColor = MaterialTheme.colorScheme.onSurface,
                            ),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            }

            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f))

            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Icon(
                        imageVector = IconesContraprova.IaBrilho,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(18.dp),
                    )
                    Text(
                        text = "Sugestão contextual da IA",
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                }

                erroDicaIa?.let { falha ->
                    val texto = textoErro(falha.tipo)
                    val abrirConta = LocalAbrirConta.current
                    val descricao =
                        when (falha.tipo) {
                            TipoErroIa.SEM_INTERNET ->
                                "As sugestões rápidas acima continuam disponíveis offline."
                            TipoErroIa.COTA ->
                                "Aguarde um pouco ou troque o modelo do papel em Ajustes."
                            TipoErroIa.AUTENTICACAO ->
                                "A IA recusou o acesso. Entre de novo ou confira a chave em Conta."
                            else ->
                                falha.message
                                    ?: "Não foi possível gerar a sugestão da IA agora. Use as sugestões rápidas acima."
                        }
                    Surface(
                        color = MaterialTheme.colorScheme.errorContainer,
                        contentColor = MaterialTheme.colorScheme.onErrorContainer,
                        shape = RoundedCornerShape(Raios.sm),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Column(
                            modifier = Modifier.padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Text(
                                text = texto.titulo,
                                style = MaterialTheme.typography.titleSmall,
                            )
                            Text(
                                text = descricao,
                                style = MaterialTheme.typography.bodySmall,
                            )
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                OutlinedButton(onClick = onSolicitarDicaIa) {
                                    Text(texto.acao)
                                }
                                when (falha.tipo) {
                                    TipoErroIa.COTA ->
                                        onSecundaria?.let { abrirAjustes ->
                                            OutlinedButton(onClick = abrirAjustes) {
                                                Text("Ajustes")
                                            }
                                        }
                                    TipoErroIa.AUTENTICACAO ->
                                        (abrirConta ?: onSecundaria)?.let { irConta ->
                                            OutlinedButton(onClick = irConta) {
                                                Text("Entrar na conta")
                                            }
                                        }
                                    else -> Unit
                                }
                            }
                        }
                    }
                }

                when {
                    carregandoDicaIa -> {
                        LinearProgressIndicator(Modifier.fillMaxWidth())
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                text = "Gerando sugestão contextual…",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            TextButton(onClick = onCancelarDicaIa) {
                                Text("Cancelar")
                            }
                        }
                    }
                    dicaIa != null -> {
                        Text(
                            text = dicaIa.justificativa,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        OutlinedTextField(
                            value = rascunhoIa,
                            onValueChange = { rascunhoIa = it },
                            label = { Text("Sugestão editável") },
                            modifier = Modifier.fillMaxWidth(),
                            minLines = 2,
                        )
                        Button(
                            onClick = { onAplicarDica(rascunhoIa) },
                            enabled = rascunhoIa.isNotBlank(),
                            shape = CircleShape,
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Text("Usar na minha fala")
                        }
                    }
                    else -> {
                        Text(
                            text = "Receba uma justificativa tática e uma sugestão de fala editável para o turno atual. A IA só é chamada quando você pedir.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        OutlinedButton(
                            onClick = onSolicitarDicaIa,
                            shape = CircleShape,
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Text("Sugestão da IA")
                        }
                    }
                }
            }

            Spacer(Modifier.height(16.dp))
        }
    }
}
