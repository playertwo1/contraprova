package contraprova.conversa

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import contraprova.ui.Botao
import contraprova.ui.BotaoContorno
import contraprova.ui.BotaoTexto
import contraprova.ui.Espacamento
import contraprova.ui.Fileira
import contraprova.ui.IconesContraprova
import contraprova.ui.LocalTintas
import contraprova.ui.Pilula
import contraprova.ui.Raios
import contraprova.ui.RotuloComIcone

/** A tinta da borda diz de quem é a vez: azul é você, vermelho é o cliente. */
@Composable
internal fun BarraModoMaosLivres(
    voz: ControleVoz,
    transcricao: String,
    compacta: Boolean,
    onCancelarTurno: () -> Unit,
) {
    val estado = voz.estado
    val tintas = LocalTintas.current
    val corVez =
        when (estado) {
            EstadoMaosLivres.PAUSADO -> tintas.fio
            EstadoMaosLivres.CLIENTE_PENSANDO, EstadoMaosLivres.CLIENTE_FALANDO -> tintas.vermelho
            EstadoMaosLivres.OUVINDO, EstadoMaosLivres.CONTAGEM_ENVIO -> tintas.azul
        }
    Surface(
        Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(Raios.campo),
        color = tintas.papel,
        border = BorderStroke(2.dp, corVez),
    ) {
        if (compacta) {
            Column {
                Row(
                    Modifier.padding(horizontal = Espacamento.md, vertical = 6.dp),
                    Arrangement.spacedBy(Espacamento.sm),
                    Alignment.CenterVertically,
                ) {
                    RotuloVez(voz, Modifier.weight(1f), maxLines = 1)
                    when (estado) {
                        EstadoMaosLivres.CLIENTE_FALANDO -> Pilula("Interromper e falar", voz::interromperEFalar)
                        EstadoMaosLivres.PAUSADO -> Pilula("Retomar", voz::retomar)
                        else -> Pilula("Pausar", { voz.pausar() })
                    }
                    Pilula("Teclado", voz::sairParaTeclado, icone = IconesContraprova.Teclado)
                }
                AndamentoVez(voz)
            }
        } else {
            Column(Modifier.padding(Espacamento.lg), verticalArrangement = Arrangement.spacedBy(Espacamento.md)) {
                RotuloVez(voz, Modifier.fillMaxWidth())
                AndamentoVez(voz)
                val temTranscricao = transcricao.isNotBlank()
                val previa = if (temTranscricao) transcricao else instrucaoMaosLivres(estado)
                if (previa.isNotEmpty()) {
                    Text(previa, color = if (temTranscricao) tintas.tinta else tintas.tinta2, style = MaterialTheme.typography.bodyMedium)
                }
                Fileira {
                    when (estado) {
                        EstadoMaosLivres.CONTAGEM_ENVIO -> {
                            BotaoContorno(voz::editarContagem) { Text("Editar") }
                            BotaoContorno(voz::cancelarContagem) { Text("Cancelar") }
                        }
                        EstadoMaosLivres.CLIENTE_FALANDO ->
                            Botao(voz::interromperEFalar) { RotuloComIcone("Interromper e falar", IconesContraprova.Microfone) }
                        EstadoMaosLivres.CLIENTE_PENSANDO -> BotaoContorno(onCancelarTurno) { Text("Cancelar") }
                        EstadoMaosLivres.PAUSADO -> Botao(voz::retomar) { RotuloComIcone("Retomar", IconesContraprova.Microfone) }
                        EstadoMaosLivres.OUVINDO -> Unit
                    }
                    if (estado != EstadoMaosLivres.PAUSADO) BotaoContorno({ voz.pausar() }) { Text("Pausar") }
                    BotaoTexto(voz::sairParaTeclado) { RotuloComIcone("Teclado", IconesContraprova.Teclado) }
                }
            }
        }
    }
}

/** Só este rótulo recompõe durante a contagem, e uma vez por segundo. */
@Composable
private fun RotuloVez(
    voz: ControleVoz,
    modifier: Modifier,
    maxLines: Int = Int.MAX_VALUE,
) {
    val rotulo by remember(voz) { derivedStateOf { rotuloEstadoMaosLivres(voz.estado, voz.restanteContagemMs) } }
    val icone =
        when (voz.estado) {
            EstadoMaosLivres.OUVINDO, EstadoMaosLivres.CONTAGEM_ENVIO -> IconesContraprova.Microfone
            EstadoMaosLivres.CLIENTE_PENSANDO -> IconesContraprova.Relogio
            EstadoMaosLivres.CLIENTE_FALANDO -> IconesContraprova.AltoFalante
            EstadoMaosLivres.PAUSADO -> IconesContraprova.Pausar
        }
    Row(
        modifier.semantics(mergeDescendants = true) { liveRegion = LiveRegionMode.Polite },
        Arrangement.spacedBy(Espacamento.sm),
        Alignment.CenterVertically,
    ) {
        Icon(icone, contentDescription = null, Modifier.size(20.dp))
        Text(rotulo, maxLines = maxLines, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.titleSmall)
    }
}

@Composable
private fun AndamentoVez(voz: ControleVoz) {
    val tintas = LocalTintas.current
    val modifier = Modifier.fillMaxWidth().height(6.dp)
    when (voz.estado) {
        EstadoMaosLivres.CONTAGEM_ENVIO ->
            LinearProgressIndicator(
                progress = { progressoContagemEnvio(voz.restanteContagemMs, voz.duracaoContagemMs) },
                modifier = modifier,
                color = tintas.azul,
                trackColor = tintas.fio,
            )
        EstadoMaosLivres.CLIENTE_PENSANDO -> LinearProgressIndicator(modifier, tintas.vermelho, tintas.fio)
        else -> Unit
    }
}

private fun instrucaoMaosLivres(estado: EstadoMaosLivres): String =
    when (estado) {
        EstadoMaosLivres.OUVINDO -> "Fale naturalmente em português (pt-BR)…"
        EstadoMaosLivres.CLIENTE_PENSANDO -> "Aguardando a resposta do cliente…"
        EstadoMaosLivres.CLIENTE_FALANDO -> "Toque em Interromper e falar para responder antes do fim."
        EstadoMaosLivres.PAUSADO -> "Modo mãos livres pausado. Toque em Retomar ou mude para o teclado."
        EstadoMaosLivres.CONTAGEM_ENVIO -> ""
    }
