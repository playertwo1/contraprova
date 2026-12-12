package contraprova.conversa

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import contraprova.caso.Caso
import contraprova.ia.ErroIa
import contraprova.ia.TipoErroIa
import contraprova.ui.PainelErroIa
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import java.util.UUID

@Composable
fun TelaConversa(caso: Caso, inicial: SessaoConversa, cliente: ClienteVirtual, arquivo: ArquivoConversas, onSessao:(SessaoConversa)->Unit, onAvaliar:(SessaoConversa)->Unit, onVoltar:()->Unit, onSecundaria:(()->Unit)?=null) {
 val scope= rememberCoroutineScope(); var s by remember(inicial.id){ mutableStateOf(inicial) }; var texto by remember{ mutableStateOf("") }; var espera by remember{ mutableStateOf(false) }; var erro by remember{ mutableStateOf<ErroIa?>(null) }; var job by remember{ mutableStateOf<Job?>(null) }
 BackHandler { if(espera) job?.cancel() else onVoltar() }
 fun enviar() { if(!podeEnviar(s,cliente.limiteFalas,texto,espera)) return; val fala=texto.trim(); texto=""; erro=null; espera=true
   job=scope.launch { val pendente=Mensagem(UUID.randomUUID().toString(),Autor.GERENTE,fala,System.currentTimeMillis()); val base=s.copy(mensagens=s.mensagens+pendente,atualizadaEm=System.currentTimeMillis()); s=base
     try { val turno=cliente.responder(caso,base,fala); val final=base.copy(mensagens=base.mensagens+Mensagem(UUID.randomUUID().toString(),Autor.CLIENTE,turno.resposta,System.currentTimeMillis()), fatosRevelados=(base.fatosRevelados+turno.fatosRevelados).distinct(), humor=turno.humor, encerramento=turno.encerrar,atualizadaEm=System.currentTimeMillis()); arquivo.salvar(final);s=final;onSessao(final) }
     catch(_:CancellationException){ val rollback=base.copy(mensagens=base.mensagens.dropLast(1)); arquivo.salvar(rollback);s=rollback;onSessao(rollback) }
     catch(e:ErroIa){ erro=e; texto=fala; val rollback=base.copy(mensagens=base.mensagens.dropLast(1)); arquivo.salvar(rollback);s=rollback;onSessao(rollback) }
     catch(_:Exception){ erro=ErroIa("Não foi possível obter a resposta. Tente novamente.", TipoErroIa.OUTRO); texto=fala; val rollback=base.copy(mensagens=base.mensagens.dropLast(1)); arquivo.salvar(rollback);s=rollback;onSessao(rollback) }
     finally { espera=false;job=null }
   }
 }
 Column(Modifier.fillMaxSize().safeDrawingPadding().imePadding().padding(16.dp),verticalArrangement=Arrangement.spacedBy(10.dp)) {
   Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.SpaceBetween){ TextButton(onClick=onVoltar){Text("← Início")}; Text("${falasDoGerente(s)} de ${cliente.limiteFalas} falas", modifier=Modifier.padding(12.dp)) }
   Text("Conversa com ${s.persona?.nome ?: "o cliente"}",style=MaterialTheme.typography.titleLarge); Text("Humor: ${s.humor}",style=MaterialTheme.typography.labelMedium,color=MaterialTheme.colorScheme.onSurfaceVariant)
   LazyColumn(Modifier.weight(1f).fillMaxWidth(),verticalArrangement=Arrangement.spacedBy(8.dp)){ items(s.mensagens,key={it.id}){ m -> Card(Modifier.fillMaxWidth()){ Column(Modifier.padding(12.dp)){Text(if(m.autor==Autor.GERENTE) "Gerente" else "Cliente",style=MaterialTheme.typography.labelLarge);Text(m.texto)} } } }
   erro?.let { falha -> PainelErroIa(falha, onTentarDeNovo=::enviar, onSecundaria=onSecundaria) }
   if(espera){ LinearProgressIndicator(Modifier.fillMaxWidth()); Text("O cliente está respondendo…"); TextButton(onClick={job?.cancel()}){Text("Cancelar")} }
   val fechado=s.encerramento!=null || falasDoGerente(s)>=cliente.limiteFalas
   if(!fechado){ OutlinedTextField(texto,{texto=it},Modifier.fillMaxWidth(),label={Text("Sua fala")},enabled=!espera); Button(onClick=::enviar,enabled=podeEnviar(s,cliente.limiteFalas,texto,espera),modifier=Modifier.fillMaxWidth()){Text("Enviar")} }
   if(s.encerramento!=null) Text("O cliente encerrou: ${s.encerramento}")
   if(podeAvaliar(s) && (fechado || !espera)) OutlinedButton(onClick={onAvaliar(s)},modifier=Modifier.fillMaxWidth()){Text(if(fechado) "Ver avaliação" else "Encerrar e avaliar")}
 }
}
