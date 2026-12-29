package contraprova.config

import android.Manifest
import android.content.Context
import android.os.Build
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedCard
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.viewmodel.compose.viewModel
import contraprova.analise.ArquivoSessoes
import contraprova.android.BuildConfig
import contraprova.caso.ArquivoCasos
import contraprova.caso.carregarCasosReferencia
import contraprova.conversa.ArquivoConversas
import contraprova.conversa.consentimentoDitadoRegistrado
import contraprova.conversa.definirRitmoAutorizado
import contraprova.conversa.retirarConsentimentoDitado
import contraprova.conversa.ritmoAutorizado
import contraprova.dados.CicloBackup
import contraprova.dados.ConfigApp
import contraprova.dados.DadosBackup
import contraprova.dados.ESFORCOS_PADRAO
import contraprova.dados.EsforcoRaciocinio
import contraprova.dados.ImportadorBackup
import contraprova.dados.ModoTema
import contraprova.dados.PROVEDORES_PADRAO
import contraprova.dados.PlanoImportacao
import contraprova.dados.RegistroFalhas
import contraprova.dados.RepositorioConfig
import contraprova.dados.TipoProvedorIa
import contraprova.dados.TrechoBackup
import contraprova.dados.VELOCIDADES_LEITURA
import contraprova.dados.abrirBanco
import contraprova.dados.aplicarProvedorEmTodos
import contraprova.dados.decifrarBackup
import contraprova.dados.ehBackupCifrado
import contraprova.dados.exportarBackup
import contraprova.dados.formatarVelocidadeLeitura
import contraprova.dados.lerBackup
import contraprova.dados.lerTextoLimitado
import contraprova.dados.normalizarVelocidadeLeitura
import contraprova.dados.planejarImportacao
import contraprova.ia.Papel
import contraprova.lembretes.StatusNotificacaoSistema
import contraprova.lembretes.abrirConfiguracoesNotificacao
import contraprova.lembretes.marcarPermissaoNotificacaoSolicitada
import contraprova.lembretes.sincronizarLembretes
import contraprova.lembretes.verificarStatusNotificacao
import contraprova.progresso.ServicoProgresso
import contraprova.treino.abrirRegistroTreino
import contraprova.ui.Espacamento
import contraprova.ui.EstadoCarregamento
import contraprova.ui.EstadoTela
import contraprova.ui.IconesContraprova
import contraprova.ui.PainelErroLocal
import contraprova.ui.Raios
import contraprova.ui.executarEstadoTela
import contraprova.ui.numero
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

internal fun rotuloPapel(papel: Papel): String =
    when (papel) {
        Papel.GERADOR -> "Gerador de casos"
        Papel.PERSONA -> "Personagem do cliente"
        Papel.CONTRAPROVA -> "Contraprova"
        Papel.AVALIADOR -> "Avaliador"
    }

@Composable
fun TelaConfiguracoes(
    repo: RepositorioConfig,
    onVoltar: () -> Unit,
    configAtual: ConfigApp = ConfigApp(),
    aoAlterarConfig: (ConfigApp) -> Unit = {},
    abrirConta: () -> Unit = {},
    casos: ArquivoCasos? = null,
    sessoes: ArquivoSessoes? = null,
    conversas: ArquivoConversas? = null,
    progresso: ServicoProgresso? = null,
    testarIa: () -> Unit = {},
    abrirLaboratorio: () -> Unit = {},
    exibirLaboratorio: Boolean = BuildConfig.DEBUG,
    openAiConectada: Boolean = true,
    geminiConectada: Boolean = true,
) {
    val vm: ConfiguracoesViewModel = viewModel()
    TelaConfiguracoesInterna(
        repo = repo,
        onVoltar = onVoltar,
        configAtual = configAtual,
        aoAlterarConfig = aoAlterarConfig,
        abrirConta = abrirConta,
        casos = casos,
        sessoes = sessoes,
        conversas = conversas,
        progresso = progresso,
        testarIa = testarIa,
        abrirLaboratorio = abrirLaboratorio,
        exibirLaboratorio = exibirLaboratorio,
        openAiConectada = openAiConectada,
        geminiConectada = geminiConectada,
        viewModel = vm,
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun TelaConfiguracoesInterna(
    repo: RepositorioConfig,
    onVoltar: () -> Unit,
    configAtual: ConfigApp = ConfigApp(),
    aoAlterarConfig: (ConfigApp) -> Unit = {},
    abrirConta: () -> Unit = {},
    casos: ArquivoCasos? = null,
    sessoes: ArquivoSessoes? = null,
    conversas: ArquivoConversas? = null,
    progresso: ServicoProgresso? = null,
    testarIa: () -> Unit = {},
    abrirLaboratorio: () -> Unit = {},
    exibirLaboratorio: Boolean = BuildConfig.DEBUG,
    openAiConectada: Boolean = true,
    geminiConectada: Boolean = true,
    controleBackup: ControleBackupEmAndamento? = null,
    viewModel: ConfiguracoesViewModel = viewModel(),
    consultarStatusNotificacao: (Context) -> StatusNotificacaoSistema = { verificarStatusNotificacao(it) },
    aoAbrirConfiguracoesNotificacao: (Context, StatusNotificacaoSistema) -> Unit = { ctx, status ->
        abrirConfiguracoesNotificacao(ctx, status)
    },
    aoSincronizarLembretes: (Context, ConfigApp) -> Unit = { ctx, config ->
        sincronizarLembretes(ctx, config)
    },
) {
    val controle = controleBackup ?: viewModel.controleBackup
    val estadoConfig = viewModel.estadoConfig
    var chaveRecarga by remember { mutableIntStateOf(0) }
    var papelEditando by rememberSaveable { mutableStateOf<Papel?>(null) }
    var erroSalvar by rememberSaveable { mutableStateOf<String?>(null) }
    val configCarregada = (estadoConfig as? EstadoTela.Sucesso)?.dados
    val scope = rememberCoroutineScope()
    val context = LocalContext.current
    val appContext = context.applicationContext
    var dialogoExportar by rememberSaveable { mutableStateOf(false) }
    var senhaExportacao by rememberSaveable { mutableStateOf<String?>(null) }
    var exportacaoComSenha by rememberSaveable { mutableStateOf(false) }
    val ditadoAutorizado = remember { consentimentoDitadoRegistrado(context) }
    var ditadoRetirado by rememberSaveable { mutableStateOf(false) }
    var ritmoGuardado by rememberSaveable { mutableStateOf(ritmoAutorizado(context)) }
    var dialogoHorarioLembrete by rememberSaveable { mutableStateOf(false) }
    var statusNotificacao by remember { mutableStateOf(consultarStatusNotificacao(context)) }
    var permissaoNegadaNaSessao by rememberSaveable { mutableStateOf(false) }
    var aguardandoRetornoConfiguracoes by rememberSaveable { mutableStateOf(false) }
    var sincronizacaoRetomadaPendente by remember { mutableStateOf(false) }
    val backupDisponivel = casos != null && sessoes != null && conversas != null && progresso != null

    suspend fun capturarDadosAtuais(): DadosBackup {
        val progressoDao = abrirBanco(appContext).progressoDao()
        return DadosBackup(
            casos = casos!!.listar(),
            analises = sessoes!!.listar(),
            conversas = conversas!!.listar(),
            mapas = progresso!!.exportarMapas(),
            revisoes = progresso.exportarRevisoes(),
            diario = progresso.diario(),
            ciclos =
                progressoDao.ciclos().map {
                    CicloBackup(it.id, it.inicioMs, it.fimMs, it.iniciadoPeloUsuario)
                },
            trechos =
                progressoDao.trechos().map {
                    TrechoBackup(it.id, it.sessaoId, it.inicioMs, it.fimMs)
                },
            // Copia o arquivo antigo antes de ler: quem nunca abriu os exercícios não perde o histórico.
            exerciciosRapidos = abrirRegistroTreino(appContext).listar(),
            configuracao = repo.carregar(),
        )
    }

    suspend fun prepararPrevia(texto: String): PlanoImportacao =
        withContext(Dispatchers.IO) {
            val referencias =
                carregarCasosReferencia { caminho ->
                    appContext.assets
                        .open(caminho)
                        .bufferedReader()
                        .use { it.readText() }
                }
            planejarImportacao(
                lerBackup(texto),
                capturarDadosAtuais(),
                referencias.mapTo(HashSet()) {
                    it.caso.id
                },
            )
        }

    val exportar =
        rememberLauncherForActivityResult(
            ActivityResultContracts.CreateDocument("application/json"),
        ) { uri ->
            val senha = senhaExportacao
            senhaExportacao = null
            if (uri != null && exportacaoComSenha && senha.isNullOrEmpty()) {
                exportacaoComSenha = false
                viewModel.registrarErroBackup(
                    "A senha foi perdida. O backup não foi gravado; exporte novamente.",
                )
                return@rememberLauncherForActivityResult
            }
            exportacaoComSenha = false
            if (uri != null && backupDisponivel) {
                viewModel.iniciarExportacao(
                    controle = controle,
                    comSenha = senha != null,
                ) {
                    val texto =
                        withContext(Dispatchers.IO) {
                            exportarBackup(capturarDadosAtuais(), senha)
                        }
                    withContext(Dispatchers.IO) {
                        appContext.contentResolver.openOutputStream(uri)?.bufferedWriter()?.use {
                            it.write(texto)
                        }
                            ?: error("Não foi possível gravar o arquivo.")
                    }
                }
            }
        }
    val importar =
        rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
            if (uri != null && backupDisponivel) {
                viewModel.iniciarLeituraImportacao(
                    controle = controle,
                    lerTexto = {
                        withContext(Dispatchers.IO) {
                            appContext.contentResolver.openInputStream(uri)?.use {
                                lerTextoLimitado(it)
                            }
                                ?: error("Não foi possível ler o arquivo.")
                        }
                    },
                    ehCifrado = ::ehBackupCifrado,
                    prepararPrevia = ::prepararPrevia,
                )
            }
        }

    BackHandler(onBack = onVoltar)

    // Room executa suspend fora da thread principal.
    LaunchedEffect(repo, chaveRecarga) {
        if (chaveRecarga > 0 || viewModel.estadoConfig !is EstadoTela.Sucesso) {
            viewModel.atualizarEstadoConfig(EstadoTela.Carregando)
        }
        viewModel.atualizarEstadoConfig(
            executarEstadoTela(
                mensagemPadrao = "Não foi possível carregar as configurações.",
            ) {
                repo.carregar()
            },
        )
    }

    LaunchedEffect(viewModel.versaoConfigImportada) {
        viewModel.consumirConfigImportada()?.let { nova ->
            aoAlterarConfig(nova)
            statusNotificacao = consultarStatusNotificacao(context)
            aoSincronizarLembretes(appContext, nova)
        }
    }

    fun persistirConfig(
        atualizarLembretes: Boolean = false,
        transformar: (ConfigApp) -> ConfigApp,
    ) {
        scope.launch {
            try {
                val salva = repo.atualizar(transformar)
                viewModel.atualizarEstadoConfig(EstadoTela.Sucesso(salva))
                erroSalvar = null
                aoAlterarConfig(salva)
                if (atualizarLembretes) aoSincronizarLembretes(appContext, salva)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                RegistroFalhas.registrar("salvar configurações", e)
                erroSalvar = "Não foi possível salvar as configurações."
            }
        }
    }

    fun sincronizarAoRetomar(atual: ConfigApp) {
        val novoStatus = consultarStatusNotificacao(context)
        statusNotificacao = novoStatus
        if (novoStatus.podeNotificar) {
            permissaoNegadaNaSessao = false
            if (aguardandoRetornoConfiguracoes) {
                aguardandoRetornoConfiguracoes = false
                if (!atual.lembretesAtivos) {
                    persistirConfig(atualizarLembretes = true) {
                        it.copy(lembretesAtivos = true)
                    }
                } else {
                    aoSincronizarLembretes(appContext, atual)
                }
            } else {
                aoSincronizarLembretes(appContext, atual)
            }
        } else {
            aguardandoRetornoConfiguracoes = false
            aoSincronizarLembretes(appContext, atual)
        }
    }

    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) {
        val novoStatus = consultarStatusNotificacao(context)
        statusNotificacao = novoStatus
        val atual = configCarregada
        if (atual == null) {
            sincronizacaoRetomadaPendente = true
        } else {
            sincronizacaoRetomadaPendente = false
            sincronizarAoRetomar(atual)
        }
    }

    LaunchedEffect(configCarregada, sincronizacaoRetomadaPendente) {
        val atual = configCarregada
        if (atual != null && sincronizacaoRetomadaPendente) {
            sincronizacaoRetomadaPendente = false
            sincronizarAoRetomar(atual)
        }
    }

    val pedirPermissaoNotificacao =
        rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { concedida ->
            val novoStatus = consultarStatusNotificacao(context)
            statusNotificacao = novoStatus
            if (concedida && novoStatus.podeNotificar) {
                permissaoNegadaNaSessao = false
                persistirConfig(atualizarLembretes = true) { it.copy(lembretesAtivos = true) }
            } else {
                permissaoNegadaNaSessao = !concedida
                persistirConfig(atualizarLembretes = true) { it.copy(lembretesAtivos = false) }
            }
        }

    fun salvarConfigPapel(
        papel: Papel,
        provedor: TipoProvedorIa,
        modelo: String,
        esforco: EsforcoRaciocinio,
    ) {
        if (configCarregada == null) return
        persistirConfig { atual ->
            atual.copy(
                provedores = atual.provedores + (papel to provedor),
                modelos = atual.modelos + (papel to modelo),
                esforcos = atual.esforcos + (papel to esforco),
            )
        }
    }

    fun aplicarProvedorEmTodosPapeis(provedor: TipoProvedorIa) {
        if (configCarregada == null) return
        persistirConfig { it.aplicarProvedorEmTodos(provedor) }
    }

    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp)) {
        Text(
            "Ajustes",
            style = MaterialTheme.typography.headlineMedium,
            modifier =
                Modifier.semantics {
                    heading()
                },
        )
        Spacer(Modifier.height(Espacamento.md))
        SecaoContaEConexao(
            abrirConta = abrirConta,
            testarIa = testarIa,
        )
        Spacer(Modifier.height(Espacamento.md))
        Text(
            "Aparência",
            style = MaterialTheme.typography.titleMedium,
            modifier = Modifier.semantics { heading() },
        )
        FlowRow(
            modifier = Modifier.selectableGroup(),
            horizontalArrangement = Arrangement.spacedBy(Espacamento.sm),
            verticalArrangement = Arrangement.spacedBy(Espacamento.sm),
        ) {
            ModoTema.entries.forEach { modo ->
                val selecionado = (configCarregada ?: configAtual).modoTema == modo
                val rotulo = modo.name.lowercase().replaceFirstChar { it.uppercase() }
                FilterChip(
                    selected = selecionado,
                    onClick = { persistirConfig { it.copy(modoTema = modo) } },
                    label = { Text(rotulo) },
                )
            }
        }
        erroSalvar?.let { mensagem ->
            Spacer(Modifier.height(8.dp))
            PainelErroLocal(
                titulo = "Não foi possível salvar",
                mensagem = mensagem,
                onDispensar = { erroSalvar = null },
            )
        }
        val configVisivel = configCarregada ?: configAtual
        Spacer(Modifier.height(Espacamento.md))
        SecaoLembretes(
            config = configVisivel,
            statusNotificacao = statusNotificacao,
            permissaoNegadaNaSessao = permissaoNegadaNaSessao,
            aoAlternarAtivos = { ativar ->
                if (ativar) {
                    val statusAtual = consultarStatusNotificacao(context)
                    statusNotificacao = statusAtual
                    when (statusAtual) {
                        StatusNotificacaoSistema.AUTORIZADA -> {
                            permissaoNegadaNaSessao = false
                            persistirConfig(atualizarLembretes = true) {
                                it.copy(lembretesAtivos = true)
                            }
                        }
                        StatusNotificacaoSistema.SOLICITAR_PERMISSAO -> {
                            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                                marcarPermissaoNotificacaoSolicitada(context)
                                pedirPermissaoNotificacao.launch(Manifest.permission.POST_NOTIFICATIONS)
                            } else {
                                aoSincronizarLembretes(appContext, configVisivel)
                            }
                        }
                        StatusNotificacaoSistema.BLOQUEADA_APP,
                        StatusNotificacaoSistema.CANAL_SILENCIADO,
                        -> {
                            aoSincronizarLembretes(appContext, configVisivel)
                        }
                    }
                } else {
                    permissaoNegadaNaSessao = false
                    aguardandoRetornoConfiguracoes = false
                    persistirConfig(atualizarLembretes = true) {
                        it.copy(lembretesAtivos = false)
                    }
                }
            },
            aoAbrirConfiguracoesSistema = {
                aguardandoRetornoConfiguracoes = true
                aoAbrirConfiguracoesNotificacao(context, statusNotificacao)
            },
            aoAbrirHorario = { dialogoHorarioLembrete = true },
            aoSelecionarMinimoRevisoes = { minimo ->
                persistirConfig(atualizarLembretes = true) {
                    it.copy(lembreteMinimoRevisoes = minimo)
                }
            },
            aoAlternarMetaSemanal = { ativo ->
                persistirConfig(atualizarLembretes = true) {
                    it.copy(lembreteMetaSemanal = ativo)
                }
            },
        )
        Spacer(Modifier.height(Espacamento.md))
        Text(
            "Backup",
            style = MaterialTheme.typography.titleMedium,
            modifier = Modifier.semantics { heading() },
        )
        Text(
            AVISO_BACKUP,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        TextButton(
            enabled = !controle.ocupado,
            onClick = { if (!controle.ocupado) dialogoExportar = true },
        ) { Text("Exportar backup") }
        TextButton(
            enabled = !controle.ocupado,
            onClick = { if (!controle.ocupado) importar.launch(arrayOf("application/json")) },
        ) { Text("Importar backup") }
        controle.statusEmAndamento?.let { status ->
            IndicadorBackupEmAndamento(status)
        }
        viewModel.feedbackBackup?.let { feedback ->
            Spacer(Modifier.height(Espacamento.sm))
            when (feedback) {
                is FeedbackBackup.Erro -> {
                    PainelErroLocal(
                        titulo = feedback.titulo,
                        mensagem = feedback.mensagem,
                        onDispensar = { viewModel.limparFeedbackBackup() },
                        modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
                    )
                }
                is FeedbackBackup.Sucesso -> {
                    PainelConfirmacaoBackup(
                        titulo = feedback.titulo,
                        mensagem = feedback.mensagem,
                        onDispensar = { viewModel.limparFeedbackBackup() },
                    )
                }
            }
        }
        Spacer(Modifier.height(Espacamento.md))
        Text(
            "Leitura em voz alta",
            style = MaterialTheme.typography.titleMedium,
            modifier = Modifier.semantics { heading() },
        )
        Text(
            "Velocidade padrão ao ouvir as falas do cliente nas conversas.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(Modifier.height(Espacamento.xs))
        FlowRow(
            modifier = Modifier.selectableGroup(),
            horizontalArrangement = Arrangement.spacedBy(Espacamento.sm),
            verticalArrangement = Arrangement.spacedBy(Espacamento.sm),
        ) {
            val velocidadeAtual = normalizarVelocidadeLeitura(configVisivel.velocidadeLeitura)
            VELOCIDADES_LEITURA.forEach { velocidade ->
                FilterChip(
                    selected = velocidadeAtual == velocidade,
                    onClick = { persistirConfig { it.copy(velocidadeLeitura = velocidade) } },
                    label = {
                        Text(
                            text = formatarVelocidadeLeitura(velocidade),
                            style = MaterialTheme.typography.numero,
                        )
                    },
                )
            }
        }
        if (ditadoAutorizado) {
            Spacer(Modifier.height(8.dp))
            Text(
                "Ditado por voz",
                style = MaterialTheme.typography.titleMedium,
                modifier = Modifier.semantics { heading() },
            )
            if (ditadoRetirado) {
                Text("Autorização retirada.", color = MaterialTheme.colorScheme.onSurfaceVariant)
            } else {
                Text(
                    "Você autorizou o ditado nas conversas. Se retirar a autorização, o app pergunta de novo antes de usar o microfone.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Row(
                    Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .toggleable(
                            value = ritmoGuardado,
                            role = Role.Switch,
                            onValueChange = {
                                ritmoGuardado = it
                                definirRitmoAutorizado(context, it)
                            },
                        ).padding(vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(Modifier.weight(1f).padding(end = 12.dp)) {
                        Text(
                            "Guardar o ritmo das falas ditadas",
                            style = MaterialTheme.typography.bodyLarge,
                        )
                        Text(
                            "Duração, pausas e palavras por minuto, só neste aparelho e no seu backup. Não muda a nota e não vai para a IA.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    Switch(
                        checked = ritmoGuardado,
                        onCheckedChange = null,
                    )
                }
                TextButton(
                    onClick = {
                        retirarConsentimentoDitado(context)
                        ditadoRetirado = true
                    },
                ) { Text("Retirar autorização") }
            }
        }
        Spacer(Modifier.height(8.dp))
        Text(
            "Modelos por papel",
            style = MaterialTheme.typography.titleMedium,
            modifier = Modifier.semantics { heading() },
        )
        Spacer(Modifier.height(8.dp))

        when (val atual = estadoConfig) {
            EstadoTela.Carregando -> {
                EstadoCarregamento(
                    mensagem = "Carregando configurações…",
                    modifier = Modifier.fillMaxWidth(),
                )
            }
            is EstadoTela.Erro -> {
                PainelErroLocal(
                    titulo = atual.titulo,
                    mensagem = "Não foi possível carregar as configurações.",
                    onTentarDeNovo = { chaveRecarga++ },
                )
            }
            is EstadoTela.Sucesso -> {
                val c = atual.dados
                val statusOpenAi = if (openAiConectada) "conectada" else "desconectada"
                val statusGemini = if (geminiConectada) "conectada" else "desconectada"
                Text(
                    "OpenAI: $statusOpenAi · Google AI Studio: $statusGemini",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(Modifier.height(Espacamento.sm))
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(Espacamento.sm),
                    verticalArrangement = Arrangement.spacedBy(Espacamento.sm),
                ) {
                    OutlinedButton(onClick = { aplicarProvedorEmTodosPapeis(TipoProvedorIa.OPENAI) }) {
                        Text("Usar OpenAI em todos")
                    }
                    OutlinedButton(onClick = { aplicarProvedorEmTodosPapeis(TipoProvedorIa.GEMINI) }) {
                        Text("Usar Google AI Studio em todos")
                    }
                }
                TextButton(onClick = abrirConta) {
                    Text("Gerenciar chaves em Conta")
                }
                Spacer(Modifier.height(Espacamento.xs))
                Papel.entries.forEach { papel ->
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                            .clickable(role = Role.Button, onClick = { papelEditando = papel })
                            .semantics(mergeDescendants = true) {}
                            .padding(vertical = Espacamento.md),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(
                            Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(2.dp),
                        ) {
                            Text(rotuloPapel(papel), style = MaterialTheme.typography.bodyLarge)
                            val provedor = c.provedores[papel] ?: PROVEDORES_PADRAO.getValue(papel)
                            val modelo = c.modelos[papel].orEmpty()
                            val esforco = c.esforcos[papel] ?: ESFORCOS_PADRAO.getValue(papel)
                            val provedorConectado =
                                when (provedor) {
                                    TipoProvedorIa.OPENAI -> openAiConectada
                                    TipoProvedorIa.GEMINI -> geminiConectada
                                }
                            Text(
                                "${provedor.rotulo} · $modelo · Esforço: ${esforco.rotulo}",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            if (!provedorConectado) {
                                Text(
                                    "Sem credencial conectada",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.error,
                                )
                            }
                        }
                        Text(
                            "Alterar",
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.padding(start = Espacamento.sm),
                        )
                    }
                }
            }
        }
        if (exibirLaboratorio) {
            Spacer(Modifier.height(Espacamento.lg))
            SecaoDiagnosticoDebug(abrirLaboratorio = abrirLaboratorio)
        }
    }

    if (dialogoExportar) {
        DialogoExportar(
            ocupado = controle.ocupado,
            onConfirmar = { senha ->
                if (!controle.ocupado) {
                    dialogoExportar = false
                    senhaExportacao = senha
                    exportacaoComSenha = senha != null
                    exportar.launch(
                        if (senha != null) "contraprova-backup-cifrado.json" else "contraprova-backup.json",
                    )
                }
            },
            onCancelar = { if (!controle.ocupado) dialogoExportar = false },
        )
    }
    viewModel.textoCifrado?.let { cifrado ->
        DialogoSenhaImportacao(
            erro = viewModel.erroSenhaImportacao,
            ocupado = controle.ocupado,
            statusOcupado = controle.statusEmAndamento,
            onConfirmar = { senha ->
                viewModel.iniciarDecifragemImportacao(
                    controle = controle,
                    decifrar = { withContext(Dispatchers.IO) { decifrarBackup(cifrado, senha) } },
                    prepararPrevia = ::prepararPrevia,
                )
            },
            onCancelar = {
                if (!controle.ocupado) {
                    viewModel.limparTextoCifrado()
                }
            },
        )
    }
    viewModel.previa?.let { plano ->
        DialogoPrevia(
            plano = plano,
            ocupado = controle.ocupado,
            onConfirmar = {
                viewModel.iniciarAplicacaoImportacao(
                    plano = plano,
                    controle = controle,
                ) {
                    withContext(Dispatchers.IO) {
                        ImportadorBackup(
                            abrirBanco(appContext).restauracaoDao(),
                        ).aplicar(plano)
                    }
                    repo.carregar()
                }
            },
            onCancelar = {
                if (!controle.ocupado) {
                    viewModel.cancelarPrevia()
                }
            },
        )
    }

    val editando = papelEditando
    val atual = configCarregada
    if (editando != null && atual != null) {
        key(editando) {
            DialogoModelo(
                papel = editando,
                provedorAtual = atual.provedores[editando] ?: PROVEDORES_PADRAO.getValue(editando),
                modeloAtual = atual.modelos[editando].orEmpty(),
                esforcoAtual = atual.esforcos[editando] ?: ESFORCOS_PADRAO.getValue(editando),
                onConfirmar = { provedor, id, esforco ->
                    papelEditando = null
                    salvarConfigPapel(editando, provedor, id, esforco)
                },
                onCancelar = { papelEditando = null },
            )
        }
    }

    if (dialogoHorarioLembrete && (configCarregada ?: configAtual).lembretesAtivos && statusNotificacao.podeNotificar) {
        val baseHorario = configCarregada ?: configAtual
        DialogoHorarioLembrete(
            horaInicial = baseHorario.lembreteHora,
            minutoInicial = baseHorario.lembreteMinuto,
            onConfirmar = { hora, minuto ->
                dialogoHorarioLembrete = false
                persistirConfig(atualizarLembretes = true) {
                    it.copy(lembreteHora = hora, lembreteMinuto = minuto)
                }
            },
            onCancelar = { dialogoHorarioLembrete = false },
        )
    }
}

@Composable
private fun SecaoContaEConexao(
    abrirConta: () -> Unit,
    testarIa: () -> Unit,
) {
    Text(
        "Conta e conexão",
        style = MaterialTheme.typography.titleMedium,
        modifier = Modifier.semantics { heading() },
    )
    Spacer(Modifier.height(Espacamento.sm))
    OutlinedCard(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(Raios.padrao),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
    ) {
        Column(Modifier.fillMaxWidth()) {
            LinhaAcaoAjustes(
                titulo = "Conta",
                subtitulo = "OpenAI e Google AI Studio",
                onClick = abrirConta,
            )
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            LinhaAcaoAjustes(
                titulo = "Testar IA",
                subtitulo = "Verificar conexão com o provedor",
                onClick = testarIa,
            )
        }
    }
}

@Composable
private fun SecaoDiagnosticoDebug(abrirLaboratorio: () -> Unit) {
    Text(
        "Diagnóstico (debug)",
        style = MaterialTheme.typography.titleMedium,
        modifier = Modifier.semantics { heading() },
    )
    Spacer(Modifier.height(Espacamento.sm))
    OutlinedCard(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(Raios.padrao),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
    ) {
        LinhaAcaoAjustes(
            titulo = "Laboratório de IA",
            subtitulo = "Executar pares simulados de regressão",
            onClick = abrirLaboratorio,
        )
    }
}

@Composable
private fun LinhaAcaoAjustes(
    titulo: String,
    subtitulo: String,
    onClick: () -> Unit,
) {
    Row(
        modifier =
            Modifier
                .fillMaxWidth()
                .heightIn(min = 48.dp)
                .clickable(role = Role.Button, onClick = onClick)
                .semantics(mergeDescendants = true) {}
                .padding(Espacamento.lg),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Column(Modifier.weight(1f).padding(end = Espacamento.md)) {
            Text(
                text = titulo,
                style = MaterialTheme.typography.titleMedium,
            )
            Spacer(Modifier.height(Espacamento.xs))
            Text(
                text = subtitulo,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Icon(
            imageVector = IconesContraprova.SetaDireita,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.size(20.dp),
        )
    }
}
