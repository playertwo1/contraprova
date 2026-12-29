package contraprova.conversa

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import contraprova.ui.Espacamento
import contraprova.ui.IconesContraprova
import contraprova.ui.LocalCoresContraprova
import java.util.UUID

/** Linha do ritmo no replay, por exemplo "Ritmo: 42 s · 128 palavras por minuto · 2 pausas". */
internal fun textoRitmo(ritmo: RitmoFala): String {
    val partes = mutableListOf("Ritmo: ${ritmo.duracaoMs / 1000} s")
    ritmo.palavrasPorMinuto?.let { partes += "$it palavras por minuto" }
    partes +=
        when (ritmo.pausas) {
            0 -> "sem pausas"
            1 -> "1 pausa"
            else -> "${ritmo.pausas} pausas"
        }
    return partes.joinToString(" · ")
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun TelaReplay(
    sessao: SessaoConversa,
    onRepetir: (SessaoConversa) -> Unit = {
    },
    mensagemDestacadaId: String? = null,
    onVoltar: () -> Unit,
) {
    BackHandler(onBack = onVoltar)
    val cores = LocalCoresContraprova.current
    val resumoEntrega = remember(sessao) { sessao.resumoEntregaEfetivo() }
    val entregaPorMensagem =
        remember(resumoEntrega) {
            resumoEntrega.entregasPorTurno.associateBy { it.mensagemId }
        }
    Column(
        Modifier
            .fillMaxSize()
            .safeDrawingPadding()
            .verticalScroll(
                rememberScrollState(),
            ).padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        TextButton(onClick = onVoltar) { Text("← Resultado") }
        Text(
            "Replay comentado",
            style = MaterialTheme.typography.headlineMedium,
            modifier =
                Modifier.semantics {
                    heading()
                },
        )
        sessao.mensagens.forEach { m ->
            val destacada = mensagemDestacadaId != null && m.id == mensagemDestacadaId
            val ancora = remember(m.id) { BringIntoViewRequester() }
            LaunchedEffect(destacada) {
                if (destacada) {
                    ancora.bringIntoView()
                }
            }
            val entrega = if (m.autor == Autor.GERENTE) entregaPorMensagem[m.id] else null
            Card(
                modifier = Modifier.fillMaxWidth().bringIntoViewRequester(ancora),
                border = if (destacada) BorderStroke(2.dp, MaterialTheme.colorScheme.primary) else null,
                colors =
                    if (destacada) {
                        CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer)
                    } else {
                        CardDefaults.cardColors()
                    },
            ) {
                Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            if (m.autor ==
                                Autor.GERENTE
                            ) {
                                "Gerente"
                            } else {
                                "Cliente"
                            },
                            style = MaterialTheme.typography.labelLarge,
                        )
                        if (entrega?.alertaMonologo == true) {
                            Surface(
                                shape = CircleShape,
                                color = cores.warningContainer,
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = Espacamento.sm, vertical = Espacamento.xs),
                                    horizontalArrangement = Arrangement.spacedBy(Espacamento.xs),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Icon(
                                        imageVector = IconesContraprova.Alerta,
                                        contentDescription = null,
                                        tint = cores.onWarningContainer,
                                        modifier = Modifier.size(14.dp),
                                    )
                                    Text(
                                        text = "Monólogo longo · ${formatarDetalheEntregaTurno(entrega)}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = cores.onWarningContainer,
                                    )
                                }
                            }
                        }
                    }
                    Text(m.texto)
                    m.ritmo?.let { Text(textoRitmo(it), style = MaterialTheme.typography.bodySmall) }
                    entrega?.let { turno ->
                        textoViciosTurno(turno)?.let { linhaVicios ->
                            Text(
                                text = linhaVicios,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                    TextButton(onClick = {
                        val agora = System.currentTimeMillis()
                        repetirAPartirDe(
                            sessao,
                            m.id,
                            UUID.randomUUID().toString(),
                            agora,
                        )?.let(onRepetir)
                    }) { Text("Repetir a partir daqui") }
                }
            }
            sessao.avaliacao
                ?.comentarios
                ?.filter {
                    it.mensagemId == m.id
                }?.forEach { c ->
                    Card(
                        Modifier.fillMaxWidth(),
                        colors =
                            CardDefaults.cardColors(
                                containerColor = MaterialTheme.colorScheme.secondaryContainer,
                            ),
                    ) {
                        Column(
                            Modifier.padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            Text(
                                when (c.tipo) {
                                    TipoComentario.PONTO_FORTE -> "Ponto forte"
                                    TipoComentario.PONTO_FRACO -> "Ponto fraco"
                                    TipoComentario.NEUTRO -> "Neutro"
                                },
                                style = MaterialTheme.typography.labelLarge,
                            )
                            Text(c.texto)
                            c.reescrita?.takeIf { it.isNotBlank() }?.let { Text("Como poderia ser: $it") }
                        }
                    }
                }
        }
    }
}
