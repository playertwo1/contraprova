package contraprova.config

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedCard
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TimePicker
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import contraprova.dados.ConfigApp
import contraprova.lembretes.MINIMO_REVISOES_OPCOES
import contraprova.lembretes.StatusNotificacaoSistema
import contraprova.lembretes.formatarHorarioLembrete
import contraprova.lembretes.formatarResumoAgendamentoLembrete
import contraprova.ui.Espacamento
import contraprova.ui.IconesContraprova
import contraprova.ui.LocalCoresContraprova
import contraprova.ui.Raios
import contraprova.ui.numero

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun SecaoLembretes(
    config: ConfigApp,
    statusNotificacao: StatusNotificacaoSistema,
    permissaoNegadaNaSessao: Boolean,
    aoAlternarAtivos: (Boolean) -> Unit,
    aoAbrirConfiguracoesSistema: () -> Unit,
    aoAbrirHorario: () -> Unit,
    aoSelecionarMinimoRevisoes: (Int) -> Unit,
    aoAlternarMetaSemanal: (Boolean) -> Unit,
) {
    val lembretesEfetivamenteAtivos = config.lembretesAtivos && statusNotificacao.podeNotificar
    val exibirBannerRecuperacao = statusNotificacao.bloqueadaNoSistema || permissaoNegadaNaSessao

    Text(
        "Lembretes",
        style = MaterialTheme.typography.titleMedium,
        modifier = Modifier.semantics { heading() },
    )
    Spacer(Modifier.height(Espacamento.sm))
    OutlinedCard(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(Raios.padrao),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
    ) {
        Column(Modifier.fillMaxWidth()) {
            Row(
                Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp)
                    .toggleable(
                        value = lembretesEfetivamenteAtivos,
                        role = Role.Switch,
                        onValueChange = aoAlternarAtivos,
                    ).padding(Espacamento.lg),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(Modifier.weight(1f).padding(end = Espacamento.md)) {
                    Text(
                        "Lembretes diários de prática",
                        style = MaterialTheme.typography.titleMedium,
                    )
                    Spacer(Modifier.height(Espacamento.xs))
                    Text(
                        "Avise quando houver revisões pendentes ou sessões restantes na semana.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Switch(
                    checked = lembretesEfetivamenteAtivos,
                    onCheckedChange = null,
                )
            }
            AnimatedVisibility(visible = exibirBannerRecuperacao) {
                BannerRecuperacaoNotificacoes(
                    canalSilenciado = statusNotificacao == StatusNotificacaoSistema.CANAL_SILENCIADO,
                    aoAbrirConfiguracoes = aoAbrirConfiguracoesSistema,
                    modifier =
                        Modifier.padding(
                            start = Espacamento.lg,
                            end = Espacamento.lg,
                            bottom = Espacamento.lg,
                        ),
                )
            }
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            AnimatedVisibility(visible = lembretesEfetivamenteAtivos) {
                Column(Modifier.fillMaxWidth()) {
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                            .clickable(onClick = aoAbrirHorario)
                            .padding(Espacamento.lg),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Text(
                            "Horário preferido",
                            style = MaterialTheme.typography.titleMedium,
                        )
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(Espacamento.xs),
                        ) {
                            Text(
                                formatarHorarioLembrete(config.lembreteHora, config.lembreteMinuto),
                                style = MaterialTheme.typography.numero,
                                color = MaterialTheme.colorScheme.onSurface,
                            )
                            Icon(
                                imageVector = IconesContraprova.SetaDireita,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(20.dp),
                            )
                        }
                    }
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                    Column(
                        Modifier
                            .fillMaxWidth()
                            .padding(Espacamento.lg),
                        verticalArrangement = Arrangement.spacedBy(Espacamento.sm),
                    ) {
                        Text(
                            "Avisar a partir de",
                            style = MaterialTheme.typography.titleMedium,
                        )
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(Espacamento.sm),
                            verticalArrangement = Arrangement.spacedBy(Espacamento.sm),
                        ) {
                            MINIMO_REVISOES_OPCOES.forEach { minimo ->
                                val selecionado = config.lembreteMinimoRevisoes == minimo
                                val rotulo = if (minimo == 1) "1 revisão" else "$minimo revisões"
                                FilterChip(
                                    selected = selecionado,
                                    onClick = { aoSelecionarMinimoRevisoes(minimo) },
                                    label = { Text(if (selecionado) "✓ $rotulo" else rotulo) },
                                )
                            }
                        }
                    }
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                            .toggleable(
                                value = config.lembreteMetaSemanal,
                                role = Role.Switch,
                                onValueChange = aoAlternarMetaSemanal,
                            ).padding(Espacamento.lg),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(Modifier.weight(1f).padding(end = Espacamento.md)) {
                            Text(
                                "Lembrete da meta semanal",
                                style = MaterialTheme.typography.titleMedium,
                            )
                            Spacer(Modifier.height(Espacamento.xs))
                            Text(
                                "Lembrar quando faltarem sessões para completar 3 por semana.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        Switch(
                            checked = config.lembreteMetaSemanal,
                            onCheckedChange = null,
                        )
                    }
                }
            }
            AnimatedVisibility(visible = !lembretesEfetivamenteAtivos) {
                Row(
                    modifier =
                        Modifier
                            .fillMaxWidth()
                            .padding(horizontal = Espacamento.lg, vertical = Espacamento.md)
                            .semantics(mergeDescendants = true) {},
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(Espacamento.sm),
                ) {
                    Icon(
                        imageVector = IconesContraprova.Relogio,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(18.dp),
                    )
                    Text(
                        text = formatarResumoAgendamentoLembrete(config),
                        style = MaterialTheme.typography.numero,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
    }
}

@Composable
private fun BannerRecuperacaoNotificacoes(
    canalSilenciado: Boolean,
    aoAbrirConfiguracoes: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val cores = LocalCoresContraprova.current
    val titulo = if (canalSilenciado) "Canal de lembretes silenciado" else "Notificações bloqueadas no Android"
    val descricao =
        if (canalSilenciado) {
            "O canal de lembretes está silenciado nas configurações do Android. Reative o canal para voltar a receber avisos."
        } else {
            "Ative as notificações do Contraprova nas configurações do aparelho para voltar a receber lembretes."
        }

    Surface(
        modifier = modifier.fillMaxWidth().semantics { liveRegion = LiveRegionMode.Polite },
        shape = RoundedCornerShape(Raios.padrao),
        color = cores.warningContainer,
        contentColor = cores.onWarningContainer,
        border = BorderStroke(1.dp, cores.warning.copy(alpha = 0.4f)),
    ) {
        Column(
            modifier = Modifier.padding(Espacamento.lg),
            verticalArrangement = Arrangement.spacedBy(Espacamento.md),
        ) {
            Row(
                horizontalArrangement = Arrangement.spacedBy(Espacamento.md),
                verticalAlignment = Alignment.Top,
            ) {
                Icon(
                    imageVector = IconesContraprova.Alerta,
                    contentDescription = null,
                    tint = cores.warning,
                    modifier = Modifier.size(20.dp),
                )
                Column(verticalArrangement = Arrangement.spacedBy(Espacamento.xs)) {
                    Text(
                        text = titulo,
                        style = MaterialTheme.typography.labelLarge,
                        color = cores.onWarningContainer,
                    )
                    Text(
                        text = descricao,
                        style = MaterialTheme.typography.bodySmall,
                        color = cores.onWarningContainer,
                    )
                }
            }
            Button(
                onClick = aoAbrirConfiguracoes,
                modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
                shape = RoundedCornerShape(Raios.padrao),
            ) {
                Text("Abrir configurações")
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun DialogoHorarioLembrete(
    horaInicial: Int,
    minutoInicial: Int,
    onConfirmar: (Int, Int) -> Unit,
    onCancelar: () -> Unit,
) {
    val estadoHorario =
        rememberTimePickerState(
            initialHour = horaInicial.coerceIn(0, 23),
            initialMinute = minutoInicial.coerceIn(0, 59),
            is24Hour = true,
        )
    AlertDialog(
        onDismissRequest = onCancelar,
        title = { Text("Horário preferido") },
        text = { TimePicker(state = estadoHorario) },
        confirmButton = {
            TextButton(onClick = { onConfirmar(estadoHorario.hour, estadoHorario.minute) }) {
                Text("Salvar")
            }
        },
        dismissButton = {
            TextButton(onClick = onCancelar) {
                Text("Cancelar")
            }
        },
    )
}
