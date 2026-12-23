package contraprova.conversa

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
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

@Composable fun TelaReplay(
    sessao: SessaoConversa,
    onRepetir: (SessaoConversa) -> Unit = {
    },
    onVoltar: () -> Unit,
) {
    BackHandler(onBack = onVoltar)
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
            Card(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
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
                    Text(m.texto)
                    m.ritmo?.let { Text(textoRitmo(it), style = MaterialTheme.typography.bodySmall) }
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
