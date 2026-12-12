package contraprova.progresso

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import contraprova.caso.*

private fun rotuloModo(modo: FiltroModo) = when (modo) { FiltroModo.TODOS -> "Todos"; FiltroModo.ANALISE -> "Análise"; FiltroModo.CONVERSA -> "Conversa" }

/**
 * Histórico de casos. Os filtros quebram de linha (F06) para continuarem inteiros a fonte 200%; a lista usa LazyColumn
 * e o estado de todos os casos vem de duas consultas em lote (M05).
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable fun TelaHistorico(arquivoCasos: ArquivoCasos, arquivoSessoes: contraprova.analise.ArquivoSessoes, arquivoConversas: contraprova.conversa.ArquivoConversas, voltar: () -> Unit, abrir: (Caso) -> Unit) {
    var casos by remember { mutableStateOf(emptyList<Caso>()) }
    var estado by remember { mutableStateOf(EstadoDosCasos.VAZIO) }
    var modo by remember { mutableStateOf(FiltroModo.TODOS) }
    var setor by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(Unit) {
        casos = arquivoCasos.listar()
        estado = carregarEstadoDosCasos(arquivoSessoes, arquivoConversas)
    }
    val setores = remember(casos) { casos.map { it.empresa.setor }.distinct() }
    val filtrados = remember(casos, estado, modo, setor) { filtrarHistorico(casos, modo, estado.comAnalise, estado.comConversa, setor) }
    Column(Modifier.fillMaxSize().safeDrawingPadding().padding(horizontal = 20.dp, vertical = 12.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        TextButton(onClick = voltar) { Text("← Voltar") }
        Text("Histórico de casos", style = MaterialTheme.typography.headlineMedium, modifier = Modifier.semantics { heading() })
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            FiltroModo.values().forEach { FilterChip(selected = modo == it, onClick = { modo = it }, label = { Text(rotuloModo(it)) }) }
        }
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            (listOf<String?>(null) + setores).forEach { s -> FilterChip(selected = setor == s, onClick = { setor = s }, label = { Text(s ?: "Todos os setores") }) }
        }
        LazyColumn(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            items(filtrados, key = { it.id }) { c -> OutlinedButton(onClick = { abrir(c) }, modifier = Modifier.fillMaxWidth()) { Text("${c.empresa.nomeFantasia} · ${c.empresa.setor}") } }
        }
    }
}
