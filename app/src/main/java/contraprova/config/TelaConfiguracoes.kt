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
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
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
import androidx.compose.ui.semantics.Role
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
import contraprova.ui.Apoio
import contraprova.ui.BotaoTexto
import contraprova.ui.Cartao
import contraprova.ui.ChipEscolha
import contraprova.ui.Espacamento
import contraprova.ui.EstadoTela
import contraprova.ui.Fileira
import contraprova.ui.IconesContraprova
import contraprova.ui.LinhaLigaDesliga
import contraprova.ui.PainelErroLocal
import contraprova.ui.Secao
import contraprova.ui.Titulo
import contraprova.ui.executarEstadoTela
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
        if (novoStatus.podeNotificar) permissaoNegadaNaSessao = false
        val ativarAposRetorno = novoStatus.podeNotificar && aguardandoRetornoConfiguracoes && !atual.lembretesAtivos
        aguardandoRetornoConfiguracoes = false
        if (ativarAposRetorno) {
            persistirConfig(atualizarLembretes = true) { it.copy(lembretesAtivos = true) }
        } else {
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
            permissaoNegadaNaSessao = !concedida
            val ativar = concedida && novoStatus.podeNotificar
            persistirConfig(atualizarLembretes = true) { it.copy(lembretesAtivos = ativar) }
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

    Column(
        Modifier
            .fillMaxSize()
            .safeDrawingPadding()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
    ) {
        Titulo("Ajustes")
        Spacer(Modifier.height(Espacamento.md))
        SecaoContaEConexao(
            abrirConta = abrirConta,
            testarIa = testarIa,
        )
        Spacer(Modifier.height(Espacamento.md))
        Secao("Aparência")
        Fileira(Modifier.selectableGroup()) {
            ModoTema.entries.forEach { modo ->
                val selecionado = (configCarregada ?: configAtual).modoTema == modo
                val rotulo = modo.name.lowercase().replaceFirstChar { it.uppercase() }
                ChipEscolha(rotulo, selecionado, { persistirConfig { it.copy(modoTema = modo) } })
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
        SecaoBackup(
            controle = controle,
            feedbackBackup = viewModel.feedbackBackup,
            aoExportar = { dialogoExportar = true },
            aoImportar = { importar.launch(arrayOf("application/json")) },
            aoDispensarFeedback = viewModel::limparFeedbackBackup,
        )
        Spacer(Modifier.height(Espacamento.md))
        SecaoLeitura(configVisivel.velocidadeLeitura) { velocidade ->
            persistirConfig { it.copy(velocidadeLeitura = velocidade) }
        }
        if (ditadoAutorizado) {
            Spacer(Modifier.height(8.dp))
            SecaoDitado(
                ditadoRetirado = ditadoRetirado,
                ritmoGuardado = ritmoGuardado,
                aoAlterarRitmo = {
                    ritmoGuardado = it
                    definirRitmoAutorizado(context, it)
                },
                aoRetirarAutorizacao = {
                    retirarConsentimentoDitado(context)
                    ditadoRetirado = true
                },
            )
        }
        Spacer(Modifier.height(8.dp))
        SecaoModelos(
            estadoConfig = estadoConfig,
            openAiConectada = openAiConectada,
            geminiConectada = geminiConectada,
            abrirConta = abrirConta,
            aoRecarregar = { chaveRecarga++ },
            aoAplicarProvedor = ::aplicarProvedorEmTodosPapeis,
            aoEditarPapel = { papelEditando = it },
        )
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
private fun SecaoLeitura(
    velocidadeLeitura: Float,
    aoAlterarVelocidade: (Float) -> Unit,
) {
    Secao("Leitura em voz alta")
    Apoio("Velocidade padrão ao ouvir as falas do cliente nas conversas.", estilo = MaterialTheme.typography.bodySmall)
    Spacer(Modifier.height(Espacamento.xs))
    Fileira(Modifier.selectableGroup()) {
        val velocidadeAtual = normalizarVelocidadeLeitura(velocidadeLeitura)
        VELOCIDADES_LEITURA.forEach { velocidade ->
            ChipEscolha(
                rotulo = formatarVelocidadeLeitura(velocidade),
                marcado = velocidadeAtual == velocidade,
                onClick = { aoAlterarVelocidade(velocidade) },
            )
        }
    }
}

@Composable
private fun SecaoDitado(
    ditadoRetirado: Boolean,
    ritmoGuardado: Boolean,
    aoAlterarRitmo: (Boolean) -> Unit,
    aoRetirarAutorizacao: () -> Unit,
) {
    Secao("Ditado por voz")
    if (ditadoRetirado) {
        Text("Autorização retirada.", color = MaterialTheme.colorScheme.onSurfaceVariant)
    } else {
        Apoio(
            "Você autorizou o ditado nas conversas. Se retirar a autorização, o app pergunta de novo antes de usar o microfone.",
            estilo = MaterialTheme.typography.bodySmall,
        )
        LinhaLigaDesliga(
            titulo = "Guardar o ritmo das falas ditadas",
            ligado = ritmoGuardado,
            onMudar = aoAlterarRitmo,
            apoio = "Duração, pausas e palavras por minuto, só neste aparelho e no seu backup. Não muda a nota e não vai para a IA.",
        )
        BotaoTexto(onClick = aoRetirarAutorizacao) { Text("Retirar autorização") }
    }
}

@Composable
private fun SecaoContaEConexao(
    abrirConta: () -> Unit,
    testarIa: () -> Unit,
) {
    Secao("Conta e conexão")
    Spacer(Modifier.height(Espacamento.sm))
    Cartao(
        borda = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        recuo = 0.dp,
        espaco = 0.dp,
    ) {
        LinhaAcaoAjustes("Conta", "OpenAI e Google AI Studio", abrirConta)
        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
        LinhaAcaoAjustes("Testar IA", "Verificar conexão com o provedor", testarIa)
    }
}

@Composable
private fun SecaoDiagnosticoDebug(abrirLaboratorio: () -> Unit) {
    Secao("Diagnóstico (debug)")
    Spacer(Modifier.height(Espacamento.sm))
    Cartao(borda = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant), recuo = 0.dp) {
        LinhaAcaoAjustes("Laboratório de IA", "Executar pares simulados de regressão", abrirLaboratorio)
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
            Apoio(subtitulo, estilo = MaterialTheme.typography.bodySmall)
        }
        Icon(
            imageVector = IconesContraprova.SetaDireita,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.size(20.dp),
        )
    }
}
