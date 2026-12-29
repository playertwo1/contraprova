package contraprova.progresso

import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import contraprova.ia.ErroIa
import contraprova.ia.TipoErroIa
import contraprova.ui.EstadoCarregamento
import contraprova.ui.PainelErroIa
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

@Composable fun TelaMapaPontosCegos(
    sessaoId: String,
    caso: contraprova.caso.Caso,
    sessao: contraprova.analise.SessaoAnalise,
    progresso: ServicoProgresso,
    voltar: () -> Unit,
    textoDoPonto: (String) -> String = { it },
    tipoDoPonto: (String) -> TipoPonto? = { null },
    onSecundaria: (() -> Unit)? = null,
) {
    val scope = rememberCoroutineScope()
    var mapa by remember(sessaoId) { mutableStateOf<MapaPontosCegos?>(null) }
    var expandido by rememberSaveable(sessaoId) { mutableStateOf(false) }
    var erro by remember { mutableStateOf<ErroIa?>(null) }
    var carregando by remember { mutableStateOf(true) }
    var job by remember { mutableStateOf<Job?>(null) }
    var carga by remember { mutableStateOf(0) }

    fun carregar() {
        val token = carga + 1
        carga = token
        job?.cancel()
        job =
            scope.launch {
                carregando = true
                erro = null
                try {
                    val resultado =
                        progresso.mapaDaSessao(sessaoId, sessao.atualizadaEm)
                            ?: progresso.aposAnalise(caso, sessao)
                    if (carga == token) mapa = resultado
                } catch (e: CancellationException) {
                    throw e
                } catch (e: ErroIa) {
                    if (carga == token) {
                        erro = e
                    }
                } catch (_: Exception) {
                    if (carga == token) {
                        erro = ErroIa("Não foi possível carregar o mapa.", TipoErroIa.OUTRO)
                    }
                } finally {
                    if (carga == token) carregando = false
                }
            }
    }
    LaunchedEffect(sessaoId) { carregar() }
    Pagina("Pontos cegos deste caso", voltar) {
        if (carregando) {
            EstadoCarregamento(
                "Carregando pontos cegos…",
                Modifier.fillMaxWidth().padding(vertical = 32.dp),
            )
        }
        erro?.let { PainelErroIa(it, onTentarDeNovo = ::carregar, onSecundaria = onSecundaria) }
        mapa?.let { m ->
            listOf(
                TipoPonto.PERGUNTA to "Perguntas que você não fez",
                TipoPonto.RISCO to "Riscos que você não citou",
            ).forEach { (tipo, titulo) ->
                Text(
                    titulo,
                    style = MaterialTheme.typography.titleLarge,
                    modifier =
                        Modifier.semantics {
                            heading()
                        },
                )
                val itens =
                    m.esquecidos.filter {
                        tipoDoPonto(it) == tipo
                    }
                if (itens.isEmpty()) {
                    Text("Nenhum ponto registrado.")
                } else {
                    itens.forEach {
                        Text("• ${textoDoPonto(it)}")
                    }
                }
            }
            Text(
                "Riscos deste caso",
                style = MaterialTheme.typography.titleLarge,
                modifier =
                    Modifier.semantics {
                        heading()
                    },
            )
            m.riscosDoCaso.forEach { Text("• $it") }
            TextButton(onClick = {
                expandido = !expandido
            }) { Text(if (expandido) "Ocultar pontos cobertos" else "Ver pontos cobertos") }
            if (expandido) {
                if (m.cobertos.isEmpty()) {
                    Text("Nenhum ponto coberto registrado.")
                } else {
                    m.cobertos.forEach { Text("• ${textoDoPonto(it)}") }
                }
            }
        }
    }
}
