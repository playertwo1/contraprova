package contraprova.progresso

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import java.time.ZoneId
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import contraprova.ia.ErroIa
import contraprova.ia.TipoErroIa
import contraprova.ui.PainelErroIa

@Composable private fun Pagina(titulo: String, voltar: () -> Unit, conteudo: @Composable ColumnScope.() -> Unit) {
 Column(Modifier.fillMaxSize().safeDrawingPadding().verticalScroll(rememberScrollState()).padding(20.dp), verticalArrangement=Arrangement.spacedBy(14.dp)) {
 TextButton(onClick=voltar) { Text("← Voltar") }; Text(titulo, style=MaterialTheme.typography.headlineMedium, modifier=Modifier.semantics { heading() }); conteudo()
 }
}

@Composable fun TelaMapaPontosCegos(sessaoId:String, caso:contraprova.caso.Caso, sessao:contraprova.analise.SessaoAnalise, progresso:ServicoProgresso, voltar:()->Unit, textoDoPonto:(String)->String={it}, tipoDoPonto:(String)->TipoPonto?={null}, onSecundaria:(()->Unit)?=null) {
 val scope= rememberCoroutineScope(); var mapa by remember(sessaoId){ mutableStateOf<MapaPontosCegos?>(null) }; var erro by remember { mutableStateOf<ErroIa?>(null) }; var carregando by remember { mutableStateOf(true) }
 var job by remember { mutableStateOf<Job?>(null) }; var carga by remember { mutableStateOf(0) }
 fun carregar(){
  val token=carga+1; carga=token; job?.cancel()
  job=scope.launch {
   carregando=true; erro=null
   try {
    val resultado=progresso.mapaDaSessao(sessaoId, sessao.atualizadaEm) ?: progresso.aposAnalise(caso,sessao)
    if(carga==token) mapa=resultado
   } catch(e:CancellationException){ throw e } catch(e:ErroIa){ if(carga==token) erro=e } catch(_:Exception){ if(carga==token) erro=ErroIa("Não foi possível carregar o mapa.", TipoErroIa.OUTRO) }
   finally { if(carga==token) carregando=false }
  }
 }
 LaunchedEffect(sessaoId){ carregar() }
 Pagina("Pontos cegos deste caso", voltar) {
 if(carregando) CircularProgressIndicator()
 erro?.let { PainelErroIa(it, onTentarDeNovo=::carregar, onSecundaria=onSecundaria) }
 mapa?.let { m ->
 listOf(TipoPonto.PERGUNTA to "Perguntas que você não fez", TipoPonto.RISCO to "Riscos que você não citou").forEach { (tipo,titulo)-> Text(titulo,style=MaterialTheme.typography.titleLarge); val itens=m.esquecidos.filter { tipoDoPonto(it)==tipo }; if(itens.isEmpty()) Text("Nenhum ponto registrado.") else itens.forEach { Text("• ${textoDoPonto(it)}") } }
 Text("Riscos deste caso",style=MaterialTheme.typography.titleLarge); m.riscosDoCaso.forEach{Text("• $it")}
 var expandido by remember { mutableStateOf(false) }; TextButton(onClick={expandido=!expandido}){Text(if(expandido) "Ocultar pontos cobertos" else "Ver pontos cobertos")}; if(expandido)m.cobertos.forEach{Text("• ${textoDoPonto(it)}")}
 }
 }
}

@Composable fun TelaRevisoes(progresso:ServicoProgresso, voltar:()->Unit) {
 val scope= rememberCoroutineScope()
 var itens by remember { mutableStateOf(emptyList<ItemRevisao>()) }
 var retencao by remember { mutableStateOf(RetencaoRevisao(0)) }
 var aberta by remember { mutableStateOf<Pair<ItemRevisao, RespostaRevisao>?>(null) }
 var gravando by remember { mutableStateOf(setOf<String>()) }
 LaunchedEffect(Unit){ itens=progresso.revisoesPendentes(); retencao=progresso.retencaoRevisoes() }
 Pagina("Revisões pendentes",voltar){
  Text(textoRetencao(retencao), style=MaterialTheme.typography.bodyMedium, color=MaterialTheme.colorScheme.onSurfaceVariant)
  aberta?.let { (item, resposta) ->
   Card(Modifier.fillMaxWidth()){ Column(Modifier.padding(16.dp), verticalArrangement=Arrangement.spacedBy(8.dp)){
    Text(perguntaDaRevisao(item), style=MaterialTheme.typography.titleMedium)
    Text(rotuloResposta(resposta), style=MaterialTheme.typography.labelLarge, color=MaterialTheme.colorScheme.primary)
    Text("Explicação", style=MaterialTheme.typography.labelLarge)
    Text(explicacaoDaRevisao(item))
    Button(onClick={ aberta=null; scope.launch { itens=progresso.revisoesPendentes(); retencao=progresso.retencaoRevisoes() } }, modifier=Modifier.fillMaxWidth()){ Text("Continuar") }
   } }
  }
  if(itens.isEmpty() && aberta==null) Text("Você não tem revisões pendentes.")
  itens.forEach { item -> Card(Modifier.fillMaxWidth()){ Column(Modifier.padding(16.dp), verticalArrangement=Arrangement.spacedBy(8.dp)){
   Text(perguntaDaRevisao(item), style=MaterialTheme.typography.titleMedium)
   Text(if(item.origem==OrigemRevisao.PONTO_CEGO) "Ponto cego" else "Conversa", style=MaterialTheme.typography.labelMedium)
   RespostaRevisao.entries.forEach { resposta ->
    OutlinedButton(enabled=item.id !in gravando, onClick={
     if(item.id in gravando) return@OutlinedButton
     gravando = gravando + item.id
     scope.launch {
      try {
       progresso.responderRevisao(item.id, resposta)
       aberta = item to resposta
       itens = itens.filter { it.id != item.id }
       retencao = progresso.retencaoRevisoes()
      } finally { gravando = gravando - item.id }
     }
    }, modifier=Modifier.fillMaxWidth()){ Text(rotuloResposta(resposta)) }
   }
  } } }
 }
}

@Composable fun TelaProgresso(progresso:ServicoProgresso, voltar:()->Unit, abrirDiario:()->Unit) {
 var m by remember { mutableStateOf<MetricasD9?>(null) }; val zona = remember { ZoneId.systemDefault() }; LaunchedEffect(Unit){m=progresso.metricas()}
 Pagina("Progresso",voltar){
  m?.let { d9 ->
   Text("Hábito · ${textoMetaSemanal(d9.sessoesNaSemana,d9.metaSemanal)} nesta semana",style=MaterialTheme.typography.titleLarge, modifier=Modifier.semantics { heading() })
   val fracao=(d9.sessoesNaSemana.toFloat()/d9.metaSemanal.coerceAtLeast(1)).coerceIn(0f,1f)
   LinearProgressIndicator(progress={ fracao }, modifier=Modifier.fillMaxWidth().semantics { contentDescription = "Progresso semanal: ${d9.sessoesNaSemana} de ${d9.metaSemanal} sessões" })
   Text("Conta sessão avaliada com 10 a 20 minutos ativos. Pausas de mais de 5 minutos em segundo plano não entram no tempo.",style=MaterialTheme.typography.bodyMedium,color=MaterialTheme.colorScheme.onSurfaceVariant)
   d9.ciclo?.let { PainelCiclo(it, zona) } ?: Text("Nenhum ciclo de 4 semanas começou. Ele começa na primeira análise concluída.")
  }
  Button(onClick=abrirDiario){Text("Registrar no diário")}
 }
}

@Composable private fun PainelCiclo(m: MetricasCiclo, zona: ZoneId) {
 var resumo by remember(m) { mutableStateOf<String?>(null) }
 Text("Ciclo de 4 semanas · ${textoPeriodo(m, zona)}",style=MaterialTheme.typography.titleLarge, modifier=Modifier.semantics { heading() })
 resultadoDasMetas(m).forEach { meta ->
  Card(Modifier.fillMaxWidth().semantics(mergeDescendants = true) { contentDescription = "${meta.nome}: ${meta.status.rotulo}. ${meta.detalhe}" }) {
   Column(Modifier.padding(16.dp),verticalArrangement=Arrangement.spacedBy(4.dp)) {
    Text("${meta.nome} · ${meta.status.rotulo}",style=MaterialTheme.typography.titleMedium)
    Text(meta.detalhe)
   }
  }
 }
 val r = m.recorrencia
 if (r.recorrentesSemana4.isNotEmpty()) { Text("Pontos recorrentes na semana 4",style=MaterialTheme.typography.titleMedium); r.recorrentesSemana4.forEach { Text("• ${it.texto}") } }
 Text("Semana a semana",style=MaterialTheme.typography.titleMedium, modifier=Modifier.semantics { heading() })
 m.semanas.forEach { Text(textoSemana(it)) }
 Text("Casos novos: ${m.casosNovos} · repetições: ${m.repeticoes} · análises sem mapa: ${m.casosSemMapa}")
 OutlinedButton(onClick={ resumo = resumoCiclo(m, System.currentTimeMillis(), zona) }, modifier=Modifier.fillMaxWidth()){Text("Gerar resumo do ciclo")}
 resumo?.let { SelectionContainer { Text(it, style=MaterialTheme.typography.bodyMedium) } }
}

@Composable fun TelaDiario(progresso:ServicoProgresso, voltar:()->Unit) {
 val scope= rememberCoroutineScope(); var lista by remember { mutableStateOf(emptyList<EntradaDiario>()) }; var texto by remember { mutableStateOf("") }; LaunchedEffect(Unit){lista=progresso.diario()}
 Pagina("Diário",voltar){ OutlinedTextField(texto,{texto=it},label={Text("Levei para o trabalho")},modifier=Modifier.fillMaxWidth()); Button(enabled=texto.isNotBlank(),onClick={scope.launch{progresso.registrarDiario(texto.trim());texto="";lista=progresso.diario()}}){Text("Registrar")}; lista.forEach{Text(it.texto)} }
}
