package contraprova.conversa

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp

@Composable fun TelaReplay(sessao:SessaoConversa,onVoltar:()->Unit){
 BackHandler(onBack=onVoltar)
 Column(Modifier.fillMaxSize().safeDrawingPadding().verticalScroll(rememberScrollState()).padding(20.dp),verticalArrangement=Arrangement.spacedBy(12.dp)){
 TextButton(onClick=onVoltar){Text("← Resultado")};Text("Replay comentado",style=MaterialTheme.typography.headlineMedium)
 sessao.mensagens.forEach{m->Card(Modifier.fillMaxWidth()){Column(Modifier.padding(14.dp),verticalArrangement=Arrangement.spacedBy(8.dp)){Text(if(m.autor==Autor.GERENTE)"Gerente" else "Cliente",style=MaterialTheme.typography.labelLarge);Text(m.texto)} }
 sessao.avaliacao?.comentarios?.filter{it.mensagemId==m.id}?.forEach{c->Card(Modifier.fillMaxWidth(),colors=CardDefaults.cardColors(containerColor=MaterialTheme.colorScheme.secondaryContainer)){Column(Modifier.padding(14.dp),verticalArrangement=Arrangement.spacedBy(6.dp)){Text(when(c.tipo){TipoComentario.PONTO_FORTE->"Ponto forte";TipoComentario.PONTO_FRACO->"Ponto fraco";TipoComentario.NEUTRO->"Neutro"},style=MaterialTheme.typography.labelLarge);Text(c.texto);c.reescrita?.let{Text("Como poderia ser: $it")}}} }
 }
 }
}
