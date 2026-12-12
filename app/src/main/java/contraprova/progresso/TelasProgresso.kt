package contraprova.progresso

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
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
 fun carregar(){ scope.launch { carregando=true; erro=null; try { mapa=progresso.mapaDaSessao(sessaoId, sessao.atualizadaEm) ?: progresso.aposAnalise(caso,sessao) } catch(e:ErroIa){ erro=e } catch(_:Exception){ erro=ErroIa("Não foi possível carregar o mapa.", TipoErroIa.OUTRO) } finally { carregando=false } } }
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
 val scope= rememberCoroutineScope(); var itens by remember { mutableStateOf(emptyList<ItemRevisao>()) }; LaunchedEffect(Unit){itens=progresso.revisoesPendentes()}
 Pagina("Revisões pendentes",voltar){ if(itens.isEmpty()) Text("Você não tem revisões pendentes."); itens.forEach { item -> Card(Modifier.fillMaxWidth()){Column(Modifier.padding(16.dp),verticalArrangement=Arrangement.spacedBy(8.dp)){Text(item.texto);Text(if(item.origem==OrigemRevisao.PONTO_CEGO) "Ponto cego" else "Conversa",style=MaterialTheme.typography.labelMedium);Button(onClick={scope.launch{progresso.concluirRevisao(item.id);itens=progresso.revisoesPendentes()}}){Text("Revisei")}}} } }
}

@Composable fun TelaProgresso(progresso:ServicoProgresso, voltar:()->Unit, abrirDiario:()->Unit) {
 var m by remember { mutableStateOf<MetricasD9?>(null) }; LaunchedEffect(Unit){m=progresso.metricas()}
 Pagina("Progresso",voltar){ m?.let { Text("Hábito · ${textoMetaSemanal(it.sessoesNaSemana,it.metaSemanal)}",style=MaterialTheme.typography.titleLarge); val fracao=(it.sessoesNaSemana.toFloat()/it.metaSemanal.coerceAtLeast(1)).coerceIn(0f,1f); LinearProgressIndicator(progress={ fracao }, modifier=Modifier.fillMaxWidth().semantics { contentDescription = "Progresso semanal: ${it.sessoesNaSemana} de ${it.metaSemanal} sessões" }); Text("Pontos cegos recorrentes",style=MaterialTheme.typography.titleLarge, modifier=Modifier.semantics { heading() }); if(it.recorrentesAtuais.isEmpty())Text("Ainda não há pontos recorrentes.") else it.recorrentesAtuais.forEach{p->Text("• ${p.texto}")}; Text("Mês anterior: ${it.recorrentesMesAnterior}"); Text("Contraprova · ${it.casosComNaoTinhaPensado} de ${it.casosComContraprova} casos (meta 1 em 4)",style=MaterialTheme.typography.titleLarge); Text("Diário · ${it.entradasDiarioNoMes} entradas nos últimos 30 dias",style=MaterialTheme.typography.titleLarge) }; Button(onClick=abrirDiario){Text("Registrar no diário")} }
}

@Composable fun TelaDiario(progresso:ServicoProgresso, voltar:()->Unit) {
 val scope= rememberCoroutineScope(); var lista by remember { mutableStateOf(emptyList<EntradaDiario>()) }; var texto by remember { mutableStateOf("") }; LaunchedEffect(Unit){lista=progresso.diario()}
 Pagina("Diário",voltar){ OutlinedTextField(texto,{texto=it},label={Text("Levei para o trabalho")},modifier=Modifier.fillMaxWidth()); Button(enabled=texto.isNotBlank(),onClick={scope.launch{progresso.registrarDiario(texto.trim());texto="";lista=progresso.diario()}}){Text("Registrar")}; lista.forEach{Text(it.texto)} }
}
