package contraprova.caso

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import contraprova.ui.EstadoCarregamento
import contraprova.ui.EstadoTela
import contraprova.ui.PainelErroLocal
import contraprova.ui.executarEstadoTela

/**
 * Lista dos casos de referência embutidos. Mostra só nome, setor e nível: situação, tema e
 * respostas da referência ficam fora da tela para não antecipar a análise.
 */
@Composable
fun TelaCasosReferencia(
    onVoltar: () -> Unit,
    carregar: (suspend () -> List<Caso>)? = null,
    onAbrir: (Caso) -> Unit,
) {
    val contexto = LocalContext.current
    val carregador =
        carregar ?: remember(contexto) {
            suspend { carregarDossiesReferenciaAssets(contexto.assets) }
        }
    var estado by remember(carregador) { mutableStateOf<EstadoTela<List<Caso>>>(EstadoTela.Carregando) }
    var recarga by remember { mutableIntStateOf(0) }
    LaunchedEffect(carregador, recarga) {
        estado = EstadoTela.Carregando
        estado =
            executarEstadoTela(
                mensagemPadrao = "Não foi possível carregar os casos de referência.",
            ) {
                carregador()
            }
    }
    BackHandler(onBack = onVoltar)
    Column(
        Modifier
            .fillMaxSize()
            .safeDrawingPadding()
            .verticalScroll(
                rememberScrollState(),
            ).padding(24.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        TextButton(onClick = onVoltar) { Text("←  Voltar") }
        Text(
            "Casos de referência",
            style = MaterialTheme.typography.headlineMedium,
            modifier =
                Modifier.semantics {
                    heading()
                },
        )
        Text(
            "Casos fictícios prontos para treinar, sem precisar de internet. Abra um para analisar o dossiê.",
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        when (val atual = estado) {
            EstadoTela.Carregando -> {
                EstadoCarregamento(
                    mensagem = "Carregando casos de referência…",
                    modifier = Modifier.fillMaxWidth(),
                )
            }
            is EstadoTela.Sucesso -> {
                atual.dados.forEach { caso ->
                    OutlinedButton(onClick = {
                        onAbrir(caso)
                    }, modifier = Modifier.fillMaxWidth()) {
                        Column(Modifier.fillMaxWidth()) {
                            Text(
                                caso.empresa.nomeFantasia,
                                style = MaterialTheme.typography.titleMedium,
                            )
                            Text(
                                "${caso.empresa.setor} · ${caso.nivel.rotulo()}",
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }
            }
            is EstadoTela.Erro -> {
                PainelErroLocal(
                    titulo = atual.titulo,
                    mensagem = "Não foi possível carregar os casos de referência.",
                    onTentarDeNovo = { recarga++ },
                )
            }
        }
    }
}
