package contraprova

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import contraprova.config.TelaConfiguracoes
import contraprova.conta.TelaConta
import contraprova.diagnostico.TelaTesteIa
import contraprova.ia.EstadoConta
import contraprova.caso.Caso
import contraprova.caso.TelaDossie
import contraprova.caso.TelaNovoCaso
import contraprova.caso.TelaCasoGerado
import contraprova.analise.SessaoAnalise
import contraprova.analise.Etapa
import contraprova.analise.TelaAnalise
import java.util.UUID
import contraprova.conversa.*
import kotlinx.coroutines.launch
import contraprova.progresso.*
import contraprova.ui.ContraprovaTema
import contraprova.dados.ConfigApp
import contraprova.dados.ModoTema

private enum class Rota { INICIO, CASOS, PROGRESSO, AJUSTES, REVISOES, DIARIO, HISTORICO, MAPA, CONTA, CONFIGURACOES, TESTE_IA, NOVO_CASO, CASO_GERADO, DOSSIÊ, ANALISE, PERSONA, CONVERSA, RESULTADO_CONVERSA, REPLAY }

@Composable
fun App() {
    var configApp by remember { mutableStateOf(ConfigApp()) }
    androidx.compose.runtime.LaunchedEffect(Unit) { configApp = Dependencias.repositorioConfig.carregar() }
    ContraprovaTema(configApp.modoTema) {
        var conectada by remember { mutableStateOf(Dependencias.conta.estado() != EstadoConta.DESCONECTADA) }
        var rota by remember(conectada) { mutableStateOf(if (conectada) Rota.INICIO else Rota.CONTA) }
        var casoSelecionado by remember { mutableStateOf<Caso?>(null) }
        var sessaoSelecionada by remember { mutableStateOf<SessaoAnalise?>(null) }
        var conversaSelecionada by remember { mutableStateOf<SessaoConversa?>(null) }
        var avisoInicial by remember { mutableStateOf<String?>(null) }
        var mostrarAviso by remember { mutableStateOf(false) }
        var continuarAposAviso by remember { mutableStateOf<(() -> Unit)?>(null) }
        var temAnaliseDoCaso by remember { mutableStateOf(false) }
        val scope = rememberCoroutineScope()
        val abrirConversa: (Caso) -> Unit = { caso -> scope.launch {
            val existente = Dependencias.arquivoConversas.doCaso(caso.id)
            if (existente != null) { conversaSelecionada = existente; rota = if (existente.persona == null) Rota.PERSONA else if (existente.avaliacao != null) Rota.RESULTADO_CONVERSA else Rota.CONVERSA }
            else {
                avisoInicial = Dependencias.avisoCota.aviso(); mostrarAviso = avisoInicial != null
                val criar: () -> Unit = { scope.launch { iniciarConversa(caso, Dependencias.arquivoConversas) { conversaSelecionada = it; rota = Rota.PERSONA } }; Unit }
                continuarAposAviso = criar
                if (avisoInicial == null) criar()
            }
        } }
        androidx.compose.runtime.LaunchedEffect(casoSelecionado?.id) {
            temAnaliseDoCaso = casoSelecionado?.let { Dependencias.arquivoSessoes.doCaso(it.id) != null } ?: false
        }
        val voltarInicio: () -> Unit = { rota = Rota.INICIO }

        Column(Modifier.fillMaxSize()) {
        Box(Modifier.weight(1f)) {
        when (rota) {
            Rota.CONTA -> TelaConta(
                conta = Dependencias.conta,
                onConcluido = {
                    conectada = Dependencias.conta.estado() != EstadoConta.DESCONECTADA
                    rota = if (conectada) Rota.INICIO else Rota.CONTA
                },
                onVoltar = if (conectada) voltarInicio else null,
            )
            Rota.CONFIGURACOES -> TelaConfiguracoes(Dependencias.repositorioConfig, voltarInicio, configApp, { novo -> configApp = novo }, { rota = Rota.CONTA }, Dependencias.arquivoCasos, Dependencias.arquivoSessoes, Dependencias.arquivoConversas, Dependencias.progresso, { rota = Rota.TESTE_IA })
            Rota.TESTE_IA -> TelaTesteIa(Dependencias.provedorIa, Dependencias.repositorioConfig, voltarInicio) { rota = Rota.AJUSTES }
            Rota.CASOS -> TelaHistorico(Dependencias.arquivoCasos, Dependencias.arquivoSessoes, Dependencias.arquivoConversas, voltarInicio) { casoSelecionado = it; rota = Rota.DOSSIÊ }
            Rota.PROGRESSO -> TelaProgresso(Dependencias.progresso, voltarInicio) { rota = Rota.DIARIO }
            Rota.DIARIO -> TelaDiario(Dependencias.progresso) { rota = Rota.PROGRESSO }
            Rota.REVISOES -> TelaRevisoes(Dependencias.progresso) { rota = Rota.INICIO }
            Rota.HISTORICO -> TelaHistorico(Dependencias.arquivoCasos, Dependencias.arquivoSessoes, Dependencias.arquivoConversas, voltarInicio) { casoSelecionado = it; rota = Rota.DOSSIÊ }
            Rota.AJUSTES -> TelaConfiguracoes(Dependencias.repositorioConfig, voltarInicio, configApp, { novo -> configApp = novo }, { rota = Rota.CONTA }, Dependencias.arquivoCasos, Dependencias.arquivoSessoes, Dependencias.arquivoConversas, Dependencias.progresso, { rota = Rota.TESTE_IA })
            Rota.NOVO_CASO -> TelaNovoCaso(
                Dependencias.geradorCaso,
                Dependencias.arquivoCasos,
                onCasoGerado = { casoSelecionado = it; rota = Rota.CASO_GERADO },
                onVoltar = voltarInicio,
                onSecundaria = { rota = Rota.AJUSTES },
            )
            Rota.CASO_GERADO -> casoSelecionado?.let { caso ->
                TelaCasoGerado(caso, onAnalisar = { rota = Rota.DOSSIÊ }, onVoltar = voltarInicio, onConversar = { abrirConversa(caso) })
            } ?: run { rota = Rota.INICIO }
            Rota.DOSSIÊ -> casoSelecionado?.let { caso ->
                TelaDossie(caso, Dependencias.arquivoCasos, voltarInicio, onComecarAnalise = {
                    scope.launch {
                        val existente = Dependencias.arquivoSessoes.doCaso(caso.id)
                        if (existente != null) { sessaoSelecionada = existente; rota = Rota.ANALISE }
                        else { avisoInicial = Dependencias.avisoCota.aviso(); mostrarAviso = avisoInicial != null; if (avisoInicial == null) iniciarAnalise(caso, { sessaoSelecionada = it; rota = Rota.ANALISE }, Dependencias.arquivoSessoes) }
                    }
                }, textoAcaoAnalise = if (temAnaliseDoCaso) "Continuar análise" else "Começar análise", onConversar = {
                    abrirConversa(caso)
                })
            } ?: run { rota = Rota.INICIO }
            Rota.ANALISE -> { val caso = casoSelecionado; val sessao = sessaoSelecionada
                if (caso != null && sessao != null) TelaAnalise(caso, sessao, Dependencias.investigador, Dependencias.arquivoSessoes, Dependencias.arquivoCasos, Dependencias.contraditor, Dependencias.avaliador, { rota = Rota.DOSSIÊ }, voltarInicio, { rota = Rota.MAPA }, { rota = Rota.AJUSTES }) else rota = Rota.INICIO
            }
            Rota.MAPA -> { val c=casoSelecionado; val s=sessaoSelecionada; if(c!=null&&s!=null) TelaMapaPontosCegos(s.id,c,s,Dependencias.progresso,voltarInicio,{ id -> contraprova.progresso.CATALOGO_PONTOS.find { it.id == id }?.texto ?: id },{ id -> contraprova.progresso.CATALOGO_PONTOS.find { it.id == id }?.tipo },{ rota = Rota.AJUSTES }) else rota=Rota.INICIO }
            Rota.PERSONA -> { val c=casoSelecionado; val s=conversaSelecionada; if(c!=null&&s!=null) TelaPersona(c,s,Dependencias.geradorPersona,Dependencias.arquivoConversas,{conversaSelecionada=it},{conversaSelecionada=it;rota=Rota.CONVERSA},voltarInicio) { rota = Rota.AJUSTES } else rota=Rota.INICIO }
            Rota.CONVERSA -> { val c=casoSelecionado; val s=conversaSelecionada; if(c!=null&&s!=null) TelaConversa(c,s,Dependencias.clienteVirtual,Dependencias.arquivoConversas,{conversaSelecionada=it},{conversaSelecionada=it;rota=Rota.RESULTADO_CONVERSA},voltarInicio) { rota = Rota.AJUSTES } else rota=Rota.INICIO }
            Rota.RESULTADO_CONVERSA -> { val c=casoSelecionado; val s=conversaSelecionada; if(c!=null&&s!=null) TelaResultadoConversa(c,s,Dependencias.avaliadorConversa,Dependencias.arquivoConversas,{conversaSelecionada=it},{conversaSelecionada=it;rota=Rota.REPLAY},voltarInicio,{ Dependencias.progresso.aposConversa(it) }) { rota = Rota.AJUSTES } else rota=Rota.INICIO }
            Rota.REPLAY -> conversaSelecionada?.let { TelaReplay(it) { rota=Rota.RESULTADO_CONVERSA } } ?: run { rota=Rota.INICIO }
            Rota.INICIO -> {
                BackHandler(enabled = true) { }
                var recentes by remember { mutableStateOf<List<Caso>>(emptyList()) }
                var metricas by remember { mutableStateOf<MetricasD9?>(null) }
                var casoDoDia by remember { mutableStateOf<Caso?>(null) }
                androidx.compose.runtime.LaunchedEffect(Unit) {
                    recentes = Dependencias.arquivoCasos.listar()
                    metricas = Dependencias.progresso.metricas()
                    val idsAnalise = recentes.filter { Dependencias.arquivoSessoes.doCaso(it.id) != null }.map { it.id }.toSet()
                    val idsConversa = recentes.filter { Dependencias.arquivoConversas.doCaso(it.id)?.avaliacao != null }.map { it.id }.toSet()
                    casoDoDia = escolherCasoDoDia(recentes, idsAnalise, idsConversa)
                }
                Column(
                    Modifier.fillMaxSize().safeDrawingPadding().verticalScroll(rememberScrollState()).padding(24.dp),
                    verticalArrangement = Arrangement.spacedBy(16.dp),
                ) {
                    Text("Início", style = MaterialTheme.typography.headlineMedium)
                    Text("${textoMetaSemanal(metricas?.sessoesNaSemana ?: 0, metricas?.metaSemanal ?: 3)} nesta semana", style = MaterialTheme.typography.titleLarge)
                    Text("Caso do dia", style = MaterialTheme.typography.titleLarge)
                    casoDoDia?.let { Button(onClick={casoSelecionado=it;rota=Rota.DOSSIÊ}) { Text("${it.empresa.nomeFantasia} · abrir caso") } } ?: Text("Você está em dia com seus casos.")
                    Row(horizontalArrangement=Arrangement.spacedBy(8.dp)) { OutlinedButton(onClick={rota=Rota.CASOS}) { Text("Analisar") }; OutlinedButton(onClick={ recentes.firstOrNull()?.let { abrirConversa(it) } ?: Unit }) { Text("Conversar") } }
                    TextButton(onClick={rota=Rota.REVISOES}) { Text("Revisões pendentes") }
                    Button(onClick = { rota = Rota.NOVO_CASO }, modifier = Modifier.fillMaxWidth()) { Text("Novo caso") }
                    Text("Casos recentes", style = MaterialTheme.typography.titleLarge)
                    if (recentes.isEmpty()) Text("Seus casos gerados aparecerão aqui.")
                    recentes.forEach { caso ->
                        TextButton(onClick = { casoSelecionado = caso; rota = Rota.DOSSIÊ }) {
                            Text("${caso.empresa.nomeFantasia} · ${caso.empresa.setor}")
                        }
                    }
                    Button(onClick = { rota = Rota.REVISOES }) { Text("Revisões pendentes") }
                    Button(onClick = { rota = Rota.HISTORICO }) { Text("Histórico de casos") }
                }
            }
        }
        }
        if (rota in setOf(Rota.INICIO, Rota.CASOS, Rota.PROGRESSO, Rota.AJUSTES)) {
            NavigationBar {
                listOf(Rota.INICIO to "Início", Rota.CASOS to "Casos", Rota.PROGRESSO to "Progresso", Rota.AJUSTES to "Ajustes").forEach { (destino, rotulo) ->
                    NavigationBarItem(selected=rota==destino, onClick={rota=destino}, icon={}, label={Text(rotulo)})
                }
            }
        }
        }
        if (mostrarAviso) androidx.compose.material3.AlertDialog(
            onDismissRequest = { mostrarAviso = false }, title = { Text("Aviso de cota") },
            text = { Text(avisoInicial.orEmpty()) },
            confirmButton = { androidx.compose.material3.TextButton(onClick = { mostrarAviso = false; val acao=continuarAposAviso; continuarAposAviso=null; if (acao != null) acao() else casoSelecionado?.let { caso -> scope.launch { iniciarAnalise(caso, { sessaoSelecionada = it; rota = Rota.ANALISE }, Dependencias.arquivoSessoes) } } }) { Text("Começar mesmo assim") } },
            dismissButton = { androidx.compose.material3.TextButton(onClick = { mostrarAviso = false }) { Text("Voltar") } },
        )
    }
}

private suspend fun iniciarAnalise(caso: Caso, aoIniciar: (SessaoAnalise) -> Unit, arquivo: contraprova.analise.ArquivoSessoes) {
    val agora = System.currentTimeMillis()
    val sessao = SessaoAnalise(UUID.randomUUID().toString(), caso.id, Etapa.INVESTIGACAO, criadaEm = agora, atualizadaEm = agora)
    arquivo.salvar(sessao)
    aoIniciar(sessao)
}

private suspend fun iniciarConversa(caso: Caso, arquivo: ArquivoConversas, aoIniciar: (SessaoConversa) -> Unit) {
    val agora=System.currentTimeMillis(); val sessao=SessaoConversa(UUID.randomUUID().toString(),caso.id,criadaEm=agora,atualizadaEm=agora); arquivo.salvar(sessao); aoIniciar(sessao)
}
