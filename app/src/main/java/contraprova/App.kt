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
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.compose.runtime.collectAsState
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import contraprova.config.TelaConfiguracoes
import contraprova.conta.TelaConta
import contraprova.diagnostico.TelaTesteIa
import contraprova.ia.EstadoConta
import contraprova.caso.Caso
import contraprova.caso.TelaDossie
import contraprova.caso.TelaCasosReferencia
import contraprova.caso.TelaNovoCaso
import contraprova.caso.garantirCasoReferenciaSalvo
import contraprova.caso.TelaCasoGerado
import contraprova.analise.SessaoAnalise
import contraprova.analise.TelaAnalise
import java.util.UUID
import java.io.File
import androidx.compose.ui.platform.LocalContext
import kotlinx.coroutines.CancellationException
import contraprova.treino.CartaoTreinoDeHoje
import contraprova.treino.RecomendacaoDia
import contraprova.treino.RegistroTreinoArquivo
import contraprova.treino.TelaExerciciosRapidos
import contraprova.treino.TelaTreino
import contraprova.treino.calcularPerfil
import contraprova.treino.novaSessaoAnalise
import contraprova.treino.novaSessaoConversa
import contraprova.treino.recomendarTreino
import contraprova.conversa.*
import kotlinx.coroutines.launch
import contraprova.progresso.*
import contraprova.ui.ContraprovaTema
import contraprova.dados.ConfigApp
import contraprova.dados.ModoTema

internal enum class ModoInicioAviso { ANALISE, CONVERSA }
internal data class AcaoAvisoPendente(val modo: ModoInicioAviso, val casoId: String)

@androidx.compose.runtime.Composable
internal fun DialogoAvisoCota(
    texto: String,
    acao: AcaoAvisoPendente?,
    aoDispensar: () -> Unit,
    aoConfirmar: (AcaoAvisoPendente) -> Unit,
) {
    if (acao != null) androidx.compose.material3.AlertDialog(
        onDismissRequest = aoDispensar,
        title = { Text("Aviso de cota") },
        text = { Text(texto) },
        confirmButton = { androidx.compose.material3.TextButton(onClick = { aoConfirmar(acao) }) { Text("Começar mesmo assim") } },
        dismissButton = { androidx.compose.material3.TextButton(onClick = aoDispensar) { Text("Voltar") } },
    )
}

@Composable
fun App() {
    val navegacao = viewModel<NavegacaoViewModel>()
    val estadoNavegacao by navegacao.estado.collectAsState()
    var configApp by remember { mutableStateOf(ConfigApp()) }
    androidx.compose.runtime.LaunchedEffect(Unit) { configApp = Dependencias.repositorioConfig.carregar() }
    ContraprovaTema(configApp.modoTema) {
        var conectada by remember { mutableStateOf(Dependencias.conta.estado() != EstadoConta.DESCONECTADA) }
        var rota by remember { mutableStateOf(if (conectada) runCatching { Rota.valueOf(estadoNavegacao.rota) }.getOrDefault(Rota.INICIO) else Rota.CONTA) }
        var rotaAnteriorConta by remember { mutableStateOf(Rota.INICIO) }
        var veioDeAjustesTeste by remember { mutableStateOf(false) }
        var casoSelecionado by remember { mutableStateOf<Caso?>(null) }
        var sessaoSelecionada by remember { mutableStateOf<SessaoAnalise?>(null) }
        var conversaSelecionada by remember { mutableStateOf<SessaoConversa?>(null) }
        var avisoInicial by remember { mutableStateOf<String?>(null) }
        var avisoRestauracao by remember { mutableStateOf<String?>(null) }
        var mostrarAviso by remember { mutableStateOf(false) }
        var acaoAvisoPendente by remember { mutableStateOf<AcaoAvisoPendente?>(null) }
        var iniciandoAcaoDossie by remember { mutableStateOf(false) }
        var temAnaliseDoCaso by remember { mutableStateOf(false) }
        var revisoesPendentes by remember { mutableStateOf(0) }
        var recomendacao by remember { mutableStateOf<RecomendacaoDia?>(null) }
        val contexto = LocalContext.current
        val registroTreino = remember { RegistroTreinoArquivo(File(contexto.applicationContext.filesDir, "treino-rapido.json")) }
        val scope = rememberCoroutineScope()
        androidx.compose.runtime.LaunchedEffect(Unit) {
            navegacao.restaurar(scope, Dependencias.arquivoCasos, Dependencias.arquivoSessoes, Dependencias.arquivoConversas) { rotaRestaurada, caso, analise, conversa ->
                if (conectada) rota = rotaRestaurada
                casoSelecionado = caso
                sessaoSelecionada = analise
                conversaSelecionada = conversa
            }
        }
        androidx.compose.runtime.LaunchedEffect(rota, casoSelecionado?.id, sessaoSelecionada?.id, conversaSelecionada?.id, estadoNavegacao.carregando) {
            if (!estadoNavegacao.carregando) {
                navegacao.atualizarContexto(rota.name, casoSelecionado?.id, sessaoSelecionada?.id, conversaSelecionada?.id)
            }
        }
        val abrirConversa: (Caso) -> Unit = { caso ->
            if (!iniciandoAcaoDossie) {
                iniciandoAcaoDossie = true
                casoSelecionado = caso
                scope.launch {
                    try {
                        val existente = Dependencias.arquivoConversas.doCaso(caso.id)
                        if (casoSelecionado?.id != caso.id) return@launch
                        if (existente != null && sessaoConversaPertenceAoCaso(caso.id, existente)) {
                            conversaSelecionada = existente
                            rota = if (existente.persona == null) Rota.PERSONA else if (existente.avaliacao != null) Rota.RESULTADO_CONVERSA else Rota.CONVERSA
                        } else {
                            avisoInicial = Dependencias.avisoCota.aviso(); mostrarAviso = avisoInicial != null
                            acaoAvisoPendente = AcaoAvisoPendente(ModoInicioAviso.CONVERSA, caso.id).takeIf { avisoInicial != null }
                            if (avisoInicial == null) iniciarConversa(caso, Dependencias.arquivoConversas) { conversaSelecionada = it; rota = Rota.PERSONA }
                        }
                    } finally {
                        iniciandoAcaoDossie = false
                    }
                }
            }
        }
        androidx.compose.runtime.LaunchedEffect(casoSelecionado?.id, rota) {
            temAnaliseDoCaso = casoSelecionado?.let { Dependencias.arquivoSessoes.doCaso(it.id) != null } ?: false
        }
        androidx.compose.runtime.LaunchedEffect(rota) {
            if (rota == Rota.TREINO) {
                recomendacao = try {
                    recomendarTreino(
                        calcularPerfil(
                            Dependencias.arquivoSessoes.listar(),
                            Dependencias.arquivoConversas.listar(),
                            Dependencias.progresso.exportarMapas(),
                            Dependencias.progresso.exportarRevisoes(),
                        ),
                    )
                } catch (cancelamento: CancellationException) {
                    throw cancelamento
                } catch (_: Exception) {
                    recomendarTreino(calcularPerfil(emptyList(), emptyList(), emptyList(), emptyList()))
                }
            }
        }
        val voltarInicio: () -> Unit = { rota = Rota.INICIO }
        androidx.compose.runtime.LaunchedEffect(estadoNavegacao.erro) {
            estadoNavegacao.erro?.let { avisoRestauracao = it; navegacao.limparErro() }
        }

        Column(Modifier.fillMaxSize()) {
        Box(Modifier.weight(1f)) {
        androidx.compose.runtime.CompositionLocalProvider(contraprova.ui.LocalAbrirConta provides { rotaAnteriorConta = rota; rota = Rota.CONTA }) {
        if (estadoNavegacao.carregando && conectada) Text("Restaurando sessão…", Modifier.padding(24.dp)) else when (rota) {
            Rota.CONTA -> TelaConta(
                conta = Dependencias.conta,
                onConcluido = {
                    conectada = Dependencias.conta.estado() != EstadoConta.DESCONECTADA
                    rota = if (conectada) Rota.INICIO else Rota.CONTA
                },
                onVoltar = if (conectada) ({ rota = rotaAnteriorConta }) else null,
            )
            Rota.AJUSTES -> TelaConfiguracoes(Dependencias.repositorioConfig, voltarInicio, configApp, { novo -> configApp = novo }, { rotaAnteriorConta = Rota.AJUSTES; rota = Rota.CONTA }, Dependencias.arquivoCasos, Dependencias.arquivoSessoes, Dependencias.arquivoConversas, Dependencias.progresso, { veioDeAjustesTeste = true; rota = Rota.TESTE_IA })
            Rota.TESTE_IA -> TelaTesteIa(Dependencias.provedorIa, Dependencias.repositorioConfig, { rota = if (veioDeAjustesTeste) Rota.AJUSTES else Rota.INICIO }, onSecundaria = { rota = Rota.AJUSTES })
            Rota.CASOS -> TelaHistorico(Dependencias.arquivoCasos, Dependencias.arquivoSessoes, Dependencias.arquivoConversas, voltarInicio) { casoSelecionado = it; rota = Rota.DOSSIÊ }
            Rota.CASOS_REFERENCIA -> TelaCasosReferencia(voltarInicio) { ref -> scope.launch { casoSelecionado = garantirCasoReferenciaSalvo(ref, Dependencias.arquivoCasos); rota = Rota.DOSSIÊ } }
            Rota.PROGRESSO -> TelaProgresso(Dependencias.progresso, voltarInicio) { rota = Rota.DIARIO }
            Rota.DIARIO -> TelaDiario(Dependencias.progresso) { rota = Rota.PROGRESSO }
            Rota.REVISOES -> TelaRevisoes(Dependencias.progresso) { rota = Rota.INICIO }
            Rota.TREINO -> recomendacao?.let { rec ->
                TelaTreino(
                    rec,
                    Dependencias.geradorCaso,
                    Dependencias.arquivoCasos,
                    onCasoGerado = { casoSelecionado = it; rota = Rota.CASO_GERADO },
                    onLivre = { rota = Rota.NOVO_CASO },
                    onExercicios = { rota = Rota.EXERCICIOS_RAPIDOS },
                    onVoltar = voltarInicio,
                )
            } ?: Text("Calculando o treino…", Modifier.padding(24.dp))
            Rota.EXERCICIOS_RAPIDOS -> TelaExerciciosRapidos(registroTreino, voltarInicio)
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
                TelaDossie(
                    caso,
                    Dependencias.arquivoCasos,
                    voltarInicio,
                    onComecarAnalise = {
                        if (!iniciandoAcaoDossie) {
                            iniciandoAcaoDossie = true
                            scope.launch {
                                try {
                                    val existente = Dependencias.arquivoSessoes.doCaso(caso.id)
                                    if (existente != null) { sessaoSelecionada = existente; rota = Rota.ANALISE }
                                    else {
                                        avisoInicial = Dependencias.avisoCota.aviso()
                                        mostrarAviso = avisoInicial != null
                                        acaoAvisoPendente = AcaoAvisoPendente(ModoInicioAviso.ANALISE, caso.id).takeIf { avisoInicial != null }
                                        if (avisoInicial == null) iniciarAnalise(caso, { sessaoSelecionada = it; rota = Rota.ANALISE }, Dependencias.arquivoSessoes)
                                    }
                                } finally {
                                    iniciandoAcaoDossie = false
                                }
                            }
                        }
                    },
                    textoAcaoAnalise = if (temAnaliseDoCaso) "Continuar análise" else "Começar análise",
                    onConversar = {
                        abrirConversa(caso)
                    },
                    acoesBloqueadas = iniciandoAcaoDossie || mostrarAviso,
                )
            } ?: run { rota = Rota.INICIO }
            Rota.ANALISE -> { val caso = casoSelecionado; val sessao = sessaoSelecionada
                if (caso != null && sessao != null && sessao.casoId == caso.id) TelaAnalise(caso, sessao, Dependencias.investigador, Dependencias.arquivoSessoes, Dependencias.arquivoCasos, Dependencias.contraditor, Dependencias.avaliador, { rota = Rota.DOSSIÊ }, voltarInicio, { atual -> sessaoSelecionada = atual; rota = Rota.MAPA }, { rota = Rota.AJUSTES }) else rota = Rota.INICIO
            }
            Rota.MAPA -> { val c=casoSelecionado; val s=sessaoSelecionada; if(c!=null&&s!=null) TelaMapaPontosCegos(s.id,c,s,Dependencias.progresso,voltarInicio,{ id -> contraprova.progresso.CATALOGO_PONTOS.find { it.id == id }?.texto ?: id },{ id -> contraprova.progresso.CATALOGO_PONTOS.find { it.id == id }?.tipo },{ rota = Rota.AJUSTES }) else rota=Rota.INICIO }
            Rota.PERSONA -> { val c=casoSelecionado; val s=conversaSelecionada; if(c!=null&&s!=null&&sessaoConversaPertenceAoCaso(c.id,s)) TelaPersona(c,s,Dependencias.geradorPersona,Dependencias.arquivoConversas,{conversaSelecionada=it},{conversaSelecionada=it;rota=Rota.CONVERSA},voltarInicio) { rota = Rota.AJUSTES } else rota=Rota.INICIO }
            Rota.CONVERSA -> { val c=casoSelecionado; val s=conversaSelecionada; if(c!=null&&s!=null&&sessaoConversaPertenceAoCaso(c.id,s)) TelaConversa(c,s,Dependencias.clienteVirtual,Dependencias.arquivoConversas,{conversaSelecionada=it},{conversaSelecionada=it;rota=Rota.RESULTADO_CONVERSA},voltarInicio) { rota = Rota.AJUSTES } else rota=Rota.INICIO }
            Rota.RESULTADO_CONVERSA -> { val c=casoSelecionado; val s=conversaSelecionada; if(c!=null&&s!=null&&sessaoConversaPertenceAoCaso(c.id,s)) TelaResultadoConversa(c,s,Dependencias.avaliadorConversa,Dependencias.arquivoConversas,{conversaSelecionada=it},{conversaSelecionada=it;rota=Rota.REPLAY},voltarInicio,{ Dependencias.progresso.aposConversa(it) }) { rota = Rota.AJUSTES } else rota=Rota.INICIO }
            Rota.REPLAY -> conversaSelecionada?.let { atual -> TelaReplay(atual, onRepetir={ nova -> scope.launch { Dependencias.arquivoConversas.salvar(nova); conversaSelecionada=nova; rota=if(nova.persona==null) Rota.PERSONA else Rota.CONVERSA } }) { rota=Rota.RESULTADO_CONVERSA } } ?: run { rota=Rota.INICIO }
            Rota.INICIO -> {
                BackHandler(enabled = true) { }
                var recentes by remember { mutableStateOf<List<Caso>>(emptyList()) }
                var metricas by remember { mutableStateOf<MetricasD9?>(null) }
                var casoDoDia by remember { mutableStateOf<Caso?>(null) }
                androidx.compose.runtime.LaunchedEffect(Unit) {
                    val resumo = Dependencias.progresso.resumoInicio()
                    recentes = resumo.casos
                    metricas = resumo.metricas
                    casoDoDia = resumo.casoDoDia
                    revisoesPendentes = resumo.revisoesPendentes
                    recomendacao = try {
                        recomendarTreino(
                            calcularPerfil(
                                resumo.sessoes,
                                resumo.conversas,
                                resumo.mapas,
                                resumo.revisoes,
                            ),
                        )
                    } catch (cancelamento: CancellationException) {
                        throw cancelamento
                    } catch (_: Exception) {
                        recomendarTreino(calcularPerfil(emptyList(), emptyList(), emptyList(), emptyList()))
                    }
                }
                Column(
                    Modifier.fillMaxSize().safeDrawingPadding().verticalScroll(rememberScrollState()).padding(24.dp),
                    verticalArrangement = Arrangement.spacedBy(16.dp),
                ) {
                    Text("Início", style = MaterialTheme.typography.headlineMedium)
                    avisoRestauracao?.let { Text(it, color = MaterialTheme.colorScheme.error) }
                    Text("${textoMetaSemanal(metricas?.sessoesNaSemana ?: 0, metricas?.metaSemanal ?: 3)} nesta semana", style = MaterialTheme.typography.titleLarge)
                    CartaoTreinoDeHoje(recomendacao, onAbrir = { rota = Rota.TREINO }, onRapidos = { rota = Rota.EXERCICIOS_RAPIDOS })
                    Text("Caso do dia", style = MaterialTheme.typography.titleLarge)
                    casoDoDia?.let { Button(onClick={casoSelecionado=it;rota=Rota.DOSSIÊ}) { Text("${it.empresa.nomeFantasia} · abrir caso") } } ?: Text("Você está em dia com seus casos.")
                    Row(horizontalArrangement=Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(onClick={rota=Rota.CASOS}) { Text("Analisar") }
                        OutlinedButton(onClick={ recentes.firstOrNull()?.let { abrirConversa(it) } ?: run { rota = Rota.NOVO_CASO } }) { Text("Conversar") }
                    }
                    TextButton(onClick={rota=Rota.REVISOES}) { Text("Revisões pendentes ($revisoesPendentes)") }
                    Button(onClick = { rota = Rota.NOVO_CASO }, modifier = Modifier.fillMaxWidth()) { Text("Novo caso") }
                    Text("Casos recentes", style = MaterialTheme.typography.titleLarge)
                    if (recentes.isEmpty()) Text("Seus casos gerados aparecerão aqui.")
                    recentes.forEach { caso ->
                        TextButton(onClick = { casoSelecionado = caso; rota = Rota.DOSSIÊ }) {
                            Text("${caso.empresa.nomeFantasia} · ${caso.empresa.setor}")
                        }
                    }
                    Button(onClick = { rota = Rota.CASOS }) { Text("Histórico de casos") }
                    OutlinedButton(onClick = { rota = Rota.CASOS_REFERENCIA }) { Text("Casos de referência") }
                }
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
        if (mostrarAviso && acaoAvisoPendente != null) DialogoAvisoCota(
            texto = avisoInicial.orEmpty(),
            acao = acaoAvisoPendente,
            aoDispensar = { mostrarAviso = false; acaoAvisoPendente = null },
            aoConfirmar = { pendente ->
                if (!iniciandoAcaoDossie) {
                    // O estado é limpo antes de iniciar trabalho assíncrono: um segundo toque não repete a ação.
                    acaoAvisoPendente = null
                    mostrarAviso = false
                    iniciandoAcaoDossie = true
                    scope.launch {
                        try {
                            val caso = Dependencias.arquivoCasos.buscar(pendente.casoId) ?: return@launch
                            when (pendente.modo) {
                                ModoInicioAviso.ANALISE -> iniciarAnalise(caso, { sessaoSelecionada = it; rota = Rota.ANALISE }, Dependencias.arquivoSessoes)
                                ModoInicioAviso.CONVERSA -> iniciarConversa(caso, Dependencias.arquivoConversas) { conversaSelecionada = it; rota = Rota.PERSONA }
                            }
                        } finally {
                            iniciandoAcaoDossie = false
                        }
                    }
                }
            },
        )
    }
}

private suspend fun iniciarAnalise(caso: Caso, aoIniciar: (SessaoAnalise) -> Unit, arquivo: contraprova.analise.ArquivoSessoes) {
    val sessao = novaSessaoAnalise(caso.id, Dependencias.repositorioConfig.carregar(), System.currentTimeMillis()) { UUID.randomUUID().toString() }
    arquivo.salvar(sessao)
    aoIniciar(sessao)
}

private suspend fun iniciarConversa(caso: Caso, arquivo: ArquivoConversas, aoIniciar: (SessaoConversa) -> Unit) {
    val sessao = novaSessaoConversa(caso.id, Dependencias.repositorioConfig.carregar(), System.currentTimeMillis()) { UUID.randomUUID().toString() }
    arquivo.salvar(sessao)
    aoIniciar(sessao)
}

internal fun sessaoConversaPertenceAoCaso(casoId: String, sessao: SessaoConversa): Boolean = sessao.casoId == casoId
