package contraprova

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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

private enum class Rota { INICIO, CONTA, CONFIGURACOES, TESTE_IA, NOVO_CASO, CASO_GERADO, DOSSIÊ, ANALISE, PERSONA, CONVERSA, RESULTADO_CONVERSA, REPLAY }

@Composable
fun App() {
    MaterialTheme {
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

        when (rota) {
            Rota.CONTA -> TelaConta(
                conta = Dependencias.conta,
                onConcluido = {
                    conectada = Dependencias.conta.estado() != EstadoConta.DESCONECTADA
                    rota = if (conectada) Rota.INICIO else Rota.CONTA
                },
                onVoltar = if (conectada) voltarInicio else null,
            )
            Rota.CONFIGURACOES -> TelaConfiguracoes(Dependencias.repositorioConfig, voltarInicio)
            Rota.TESTE_IA -> TelaTesteIa(Dependencias.provedorIa, Dependencias.repositorioConfig, voltarInicio)
            Rota.NOVO_CASO -> TelaNovoCaso(
                Dependencias.geradorCaso,
                Dependencias.arquivoCasos,
                onCasoGerado = { casoSelecionado = it; rota = Rota.CASO_GERADO },
                onVoltar = voltarInicio,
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
                if (caso != null && sessao != null) TelaAnalise(caso, sessao, Dependencias.investigador, Dependencias.arquivoSessoes, Dependencias.arquivoCasos, Dependencias.contraditor, Dependencias.avaliador, { rota = Rota.DOSSIÊ }, voltarInicio) else rota = Rota.INICIO
            }
            Rota.PERSONA -> { val c=casoSelecionado; val s=conversaSelecionada; if(c!=null&&s!=null) TelaPersona(c,s,Dependencias.geradorPersona,Dependencias.arquivoConversas,{conversaSelecionada=it},{conversaSelecionada=it;rota=Rota.CONVERSA},voltarInicio) else rota=Rota.INICIO }
            Rota.CONVERSA -> { val c=casoSelecionado; val s=conversaSelecionada; if(c!=null&&s!=null) TelaConversa(c,s,Dependencias.clienteVirtual,Dependencias.arquivoConversas,{conversaSelecionada=it},{conversaSelecionada=it;rota=Rota.RESULTADO_CONVERSA},voltarInicio) else rota=Rota.INICIO }
            Rota.RESULTADO_CONVERSA -> { val c=casoSelecionado; val s=conversaSelecionada; if(c!=null&&s!=null) TelaResultadoConversa(c,s,Dependencias.avaliadorConversa,Dependencias.arquivoConversas,{conversaSelecionada=it},{conversaSelecionada=it;rota=Rota.REPLAY},voltarInicio) else rota=Rota.INICIO }
            Rota.REPLAY -> conversaSelecionada?.let { TelaReplay(it) { rota=Rota.RESULTADO_CONVERSA } } ?: run { rota=Rota.INICIO }
            Rota.INICIO -> {
                BackHandler(enabled = true) { }
                var recentes by remember { mutableStateOf<List<Caso>>(emptyList()) }
                androidx.compose.runtime.LaunchedEffect(Unit) {
                    recentes = Dependencias.arquivoCasos.listar()
                }
                Column(
                    Modifier.fillMaxSize().safeDrawingPadding().verticalScroll(rememberScrollState()).padding(24.dp),
                    verticalArrangement = Arrangement.spacedBy(16.dp),
                ) {
                    Text("Início", style = MaterialTheme.typography.headlineMedium)
                    Button(onClick = { rota = Rota.NOVO_CASO }, modifier = Modifier.fillMaxWidth()) { Text("Novo caso") }
                    Text("Casos recentes", style = MaterialTheme.typography.titleLarge)
                    if (recentes.isEmpty()) Text("Seus casos gerados aparecerão aqui.")
                    recentes.forEach { caso ->
                        TextButton(onClick = { casoSelecionado = caso; rota = Rota.DOSSIÊ }) {
                            Text("${caso.empresa.nomeFantasia} · ${caso.empresa.setor}")
                        }
                    }
                    Button(onClick = { rota = Rota.TESTE_IA }) { Text("Testar IA") }
                    Button(onClick = { rota = Rota.CONFIGURACOES }) { Text("Configurações") }
                    TextButton(onClick = { rota = Rota.CONTA }) { Text("Conta") }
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
