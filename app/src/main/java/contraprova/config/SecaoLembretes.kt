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
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.ExperimentalMaterial3Api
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
import contraprova.ui.Botao
import contraprova.ui.Cartao
import contraprova.ui.ChipEscolha
import contraprova.ui.Escala
import contraprova.ui.Espacamento
import contraprova.ui.Fileira
import contraprova.ui.Fio
import contraprova.ui.IconesContraprova
import contraprova.ui.LinhaLigaDesliga
import contraprova.ui.LocalTintas
import contraprova.ui.MARGEM_TELA
import contraprova.ui.Molas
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
    val tintas = LocalTintas.current
    val lembretesEfetivamenteAtivos = config.lembretesAtivos && statusNotificacao.podeNotificar
    val exibirBannerRecuperacao = statusNotificacao.bloqueadaNoSistema || permissaoNegadaNaSessao

    val entrada = fadeIn(Molas.sobe.ouDireto()) + expandVertically(Molas.sobe.ouDireto())
    val saida = fadeOut(Molas.sobe.ouDireto()) + shrinkVertically(Molas.sobe.ouDireto())

    val resumoApoio =
        if (lembretesEfetivamenteAtivos) {
            "${formatarHorarioLembrete(config.lembreteHora, config.lembreteMinuto)}, se houver revisão ou sessão faltando"
        } else {
            formatarResumoAgendamentoLembrete(config)
        }

    Column(Modifier.fillMaxWidth()) {
        Fio()
        LinhaLigaDesliga(
            titulo = "Lembrete diário",
            ligado = lembretesEfetivamenteAtivos,
            onMudar = aoAlternarAtivos,
            recuo = PaddingValues(horizontal = MARGEM_TELA, vertical = 12.dp),
            apoio = resumoApoio,
        )
        AnimatedVisibility(visible = exibirBannerRecuperacao, enter = entrada, exit = saida) {
            BannerRecuperacaoNotificacoes(
                canalSilenciado = statusNotificacao == StatusNotificacaoSistema.CANAL_SILENCIADO,
                aoAbrirConfiguracoes = aoAbrirConfiguracoesSistema,
                modifier = Modifier.padding(start = MARGEM_TELA, end = MARGEM_TELA, bottom = 14.dp),
            )
        }
        AnimatedVisibility(visible = lembretesEfetivamenteAtivos, enter = entrada, exit = saida) {
            Column(Modifier.fillMaxWidth()) {
                Fio()
                Row(
                    Modifier
                        .fillMaxWidth()
                        .heightIn(min = 56.dp)
                        .clickable(onClick = aoAbrirHorario)
                        .padding(horizontal = MARGEM_TELA, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text("Horário preferido", style = MaterialTheme.typography.titleMedium)
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(Espacamento.xs),
                    ) {
                        Text(
                            formatarHorarioLembrete(config.lembreteHora, config.lembreteMinuto),
                            style = MaterialTheme.typography.numero,
                            color = tintas.tinta,
                        )
                        Icon(
                            imageVector = IconesContraprova.SetaDireita,
                            contentDescription = null,
                            tint = tintas.tinta2,
                            modifier = Modifier.size(20.dp),
                        )
                    }
                }
                Fio()
                Column(
                    Modifier
                        .fillMaxWidth()
                        .padding(horizontal = MARGEM_TELA, vertical = 14.dp),
                    verticalArrangement = Arrangement.spacedBy(Espacamento.sm),
                ) {
                    Text("Avisar a partir de", style = MaterialTheme.typography.titleMedium)
                    Fileira {
                        MINIMO_REVISOES_OPCOES.forEach { minimo ->
                            val selecionado = config.lembreteMinimoRevisoes == minimo
                            val rotulo = if (minimo == 1) "1 revisão" else "$minimo revisões"
                            ChipEscolha(rotulo, selecionado, { aoSelecionarMinimoRevisoes(minimo) })
                        }
                    }
                }
                Fio()
                LinhaLigaDesliga(
                    titulo = "Lembrete da meta semanal",
                    ligado = config.lembreteMetaSemanal,
                    onMudar = aoAlternarMetaSemanal,
                    recuo = PaddingValues(horizontal = MARGEM_TELA, vertical = 12.dp),
                    apoio = "Lembrar quando faltarem sessões para completar 3 por semana.",
                )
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
        cor = tintas.bandeja,
        borda = BorderStroke(1.dp, tintas.fio),
        espaco = Espacamento.md,
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(Espacamento.xs)) {
            Text(titulo, style = Escala.titulo3, color = tintas.tinta)
            Text(descricao, style = Escala.apoio, color = tintas.tinta2)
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
