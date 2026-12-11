package contraprova.conversa

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import contraprova.caso.Caso
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

@Composable
fun TelaResultadoConversa(caso:Caso,inicial:SessaoConversa,avaliador:AvaliadorConversa,arquivo:ArquivoConversas,onSessao:(SessaoConversa)->Unit,onReplay:(SessaoConversa)->Unit,onVoltar:()->Unit,aposAvaliar:suspend (SessaoConversa)->Unit={}){
 val scope=rememberCoroutineScope();var s by remember(inicial.id){mutableStateOf(inicial)};var carregando by remember{mutableStateOf(false)};var erro by remember{mutableStateOf<String?>(null)};var job by remember{mutableStateOf<Job?>(null)}
 fun avaliar(){carregando=true;erro=null;job=scope.launch{try{val a=avaliador.avaliar(caso,s);val atualizado=s.copy(avaliacao=a,atualizadaEm=System.currentTimeMillis());arquivo.salvar(atualizado);s=atualizado;onSessao(atualizado)}catch(_:CancellationException){}catch(e:Exception){s=s.copy(avaliacao=null);erro=e.message ?: "A avaliação não pôde ser validada."}finally{carregando=false;job=null}}}
 BackHandler{if(carregando)job?.cancel() else onVoltar()};LaunchedEffect(s.id,s.avaliacao?.avaliadaEm){if(s.avaliacao==null&&erro==null)avaliar()}; LaunchedEffect(s.id,s.avaliacao?.avaliadaEm){if(s.avaliacao!=null) runCatching { aposAvaliar(s) }}
 Column(Modifier.fillMaxSize().safeDrawingPadding().verticalScroll(rememberScrollState()).padding(20.dp),verticalArrangement=Arrangement.spacedBy(14.dp)){
 TextButton(onClick=onVoltar){Text("← Voltar")};Text("Resultado da conversa",style=MaterialTheme.typography.headlineMedium)
 if(carregando){CircularProgressIndicator();Text("Avaliando a conversa…");TextButton(onClick={job?.cancel()}){Text("Cancelar")}}
 if(erro!=null){Card(colors=CardDefaults.cardColors(containerColor=MaterialTheme.colorScheme.errorContainer)){Column(Modifier.padding(16.dp),verticalArrangement=Arrangement.spacedBy(8.dp)){Text(erro!!);Text("Nenhuma nota foi dada",style=MaterialTheme.typography.titleMedium);Button(onClick=::avaliar,enabled=!carregando){Text("Avaliar de novo")}}}}
 s.avaliacao?.let{a->Text("${a.total}/100",style=MaterialTheme.typography.displaySmall,color=MaterialTheme.colorScheme.primary);Text(a.resumo);Text("Critérios",style=MaterialTheme.typography.titleLarge)
 a.criterios.forEach{n->val c=avaliador.criterios.firstOrNull{it.id==n.criterioId};Card(Modifier.fillMaxWidth()){Column(Modifier.padding(16.dp),verticalArrangement=Arrangement.spacedBy(8.dp)){Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.SpaceBetween){Text(c?.nome?:n.criterioId,style=MaterialTheme.typography.titleMedium);Text("${n.nota}/${c?.maximo ?: 0}",color=MaterialTheme.colorScheme.primary)};Text(n.justificativa);n.mensagens.mapNotNull{id->s.mensagens.firstOrNull{it.id==id}}.forEach{Text("“${it.texto}”",color=MaterialTheme.colorScheme.onSurfaceVariant)}}}}
 Button(onClick={onReplay(s)},modifier=Modifier.fillMaxWidth()){Text("Ver replay comentado")} }
 }
}
