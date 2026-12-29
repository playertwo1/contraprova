package contraprova.config

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TimePicker
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import contraprova.dados.ConfigApp
import contraprova.lembretes.MINIMO_REVISOES_OPCOES
import contraprova.lembretes.StatusNotificacaoSistema
import contraprova.lembretes.formatarHorarioLembrete
import contraprova.lembretes.formatarResumoAgendamentoLembrete
import contraprova.ui.Apoio
import contraprova.ui.Botao
import contraprova.ui.Cartao
import contraprova.ui.ChipEscolha
import contraprova.ui.Espacamento
import contraprova.ui.Fileira
import contraprova.ui.IconesContraprova
import contraprova.ui.LinhaLigaDesliga
import contraprova.ui.LocalTintas
import contraprova.ui.Molas
import contraprova.ui.Secao
import contraprova.ui.numero
import contraprova.ui.ouDireto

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

    val entrada = fadeIn(Molas.sobe.ouDireto()) + expandVertically(Molas.sobe.ouDireto())
    val saida = fadeOut(Molas.sobe.ouDireto()) + shrinkVertically(Molas.sobe.ouDireto())

    Secao("Lembretes")
    Spacer(Modifier.height(Espacamento.sm))
    Cartao(
        borda = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        recuo = 0.dp,
        espaco = 0.dp,
    ) {
        LinhaLigaDesliga(
            titulo = "Lembretes diários de prática",
            ligado = lembretesEfetivamenteAtivos,
            onMudar = aoAlternarAtivos,
            recuo = PaddingValues(Espacamento.lg),
            apoio = "Avise quando houver revisões pendentes ou sessões restantes na semana.",
        )
        AnimatedVisibility(visible = exibirBannerRecuperacao, enter = entrada, exit = saida) {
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
        AnimatedVisibility(visible = lembretesEfetivamenteAtivos, enter = entrada, exit = saida) {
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
                    Fileira {
                        MINIMO_REVISOES_OPCOES.forEach { minimo ->
                            val selecionado = config.lembreteMinimoRevisoes == minimo
                            val rotulo = if (minimo == 1) "1 revisão" else "$minimo revisões"
                            ChipEscolha(rotulo, selecionado, { aoSelecionarMinimoRevisoes(minimo) })
                        }
                    }
                }
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                LinhaLigaDesliga(
                    titulo = "Lembrete da meta semanal",
                    ligado = config.lembreteMetaSemanal,
                    onMudar = aoAlternarMetaSemanal,
                    recuo = PaddingValues(Espacamento.lg),
                    apoio = "Lembrar quando faltarem sessões para completar 3 por semana.",
                )
            }
        }
        AnimatedVisibility(visible = !lembretesEfetivamenteAtivos, enter = entrada, exit = saida) {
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
                Apoio(formatarResumoAgendamentoLembrete(config), estilo = MaterialTheme.typography.numero)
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
    val tintas = LocalTintas.current
    val titulo = if (canalSilenciado) "Canal de lembretes silenciado" else "Notificações bloqueadas no Android"
    val descricao =
        if (canalSilenciado) {
            "O canal de lembretes está silenciado nas configurações do Android. Reative o canal para voltar a receber avisos."
        } else {
            "Ative as notificações do Contraprova nas configurações do aparelho para voltar a receber lembretes."
        }

    Cartao(
        modifier = modifier.semantics { liveRegion = LiveRegionMode.Polite },
        cor = tintas.fio,
        borda = BorderStroke(1.dp, tintas.tinta.copy(alpha = 0.4f)),
        espaco = Espacamento.md,
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(Espacamento.xs)) {
            Text(titulo, style = MaterialTheme.typography.labelLarge, color = tintas.tinta)
            Text(descricao, style = MaterialTheme.typography.bodySmall, color = tintas.tinta)
        }
        Botao(aoAbrirConfiguracoes, Modifier.fillMaxWidth()) { Text("Abrir configurações") }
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
    DialogoComAcoesTexto(
        titulo = "Horário preferido",
        confirmar = "Salvar",
        onConfirmar = { onConfirmar(estadoHorario.hour, estadoHorario.minute) },
        onDispensar = onCancelar,
    ) { TimePicker(state = estadoHorario) }
}
