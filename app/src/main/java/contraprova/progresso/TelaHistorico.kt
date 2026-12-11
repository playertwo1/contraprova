package contraprova.progresso

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import contraprova.caso.*

@Composable fun TelaHistorico(arquivoCasos:ArquivoCasos, arquivoSessoes:contraprova.analise.ArquivoSessoes, arquivoConversas:contraprova.conversa.ArquivoConversas, voltar:()->Unit, abrir:(Caso)->Unit) {
 var casos by remember { mutableStateOf(emptyList<Caso>()) }; var analises by remember { mutableStateOf(emptySet<String>()) }; var conversas by remember { mutableStateOf(emptySet<String>()) }; var modo by remember { mutableStateOf(FiltroModo.TODOS) }; var setor by remember { mutableStateOf<String?>(null) }
 LaunchedEffect(Unit){ casos=arquivoCasos.listar(); analises=casos.filter{arquivoSessoes.doCaso(it.id)!=null}.map{it.id}.toSet(); conversas=casos.filter{arquivoConversas.doCaso(it.id)!=null}.map{it.id}.toSet() }
 Column(Modifier.fillMaxSize().safeDrawingPadding().verticalScroll(rememberScrollState()).padding(20.dp),verticalArrangement=Arrangement.spacedBy(12.dp)){TextButton(onClick=voltar){Text("← Voltar")};Text("Histórico de casos",style=MaterialTheme.typography.headlineMedium); Row(horizontalArrangement=Arrangement.spacedBy(4.dp)){FiltroModo.values().forEach{FilterChip(selected=modo==it,onClick={modo=it},label={Text(when(it){FiltroModo.TODOS->"Todos";FiltroModo.ANALISE->"Análise";FiltroModo.CONVERSA->"Conversa"})})}}; Row(horizontalArrangement=Arrangement.spacedBy(4.dp)){(listOf(null)+casos.map{it.empresa.setor}.distinct()).forEach{s->FilterChip(selected=setor==s,onClick={setor=s},label={Text(s?:"Setores")})}}; filtrarHistorico(casos,modo,analises,conversas,setor).forEach{c->OutlinedButton(onClick={abrir(c)},modifier=Modifier.fillMaxWidth()){Text("${c.empresa.nomeFantasia} · ${c.empresa.setor}")}} }
}
