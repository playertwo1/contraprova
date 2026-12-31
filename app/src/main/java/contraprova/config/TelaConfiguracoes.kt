package contraprova.config

import android.Manifest
import android.content.Context
import android.os.Build
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.selectableGroup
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
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.viewmodel.compose.viewModel
import contraprova.analise.ArquivoSessoes
import contraprova.android.BuildConfig
import contraprova.caso.ArquivoCasos
import contraprova.caso.ArquivoMarcas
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
import contraprova.registro.RegistroUso
import contraprova.treino.abrirRegistroTreino
import contraprova.ui.BotaoContorno
import contraprova.ui.BotaoTexto
import contraprova.ui.ChipEscolha
import contraprova.ui.Escala
import contraprova.ui.EstadoTela
import contraprova.ui.Fileira
import contraprova.ui.Fio
import contraprova.ui.LinhaIr
import contraprova.ui.LinhaLigaDesliga
import contraprova.ui.LocalTintas
import contraprova.ui.MARGEM_TELA
import contraprova.ui.PainelErroLocal
import contraprova.ui.Tela
import contraprova.ui.TopoTela
import contraprova.ui.executarEstadoTela
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private enum class SubtelaAjustes {
    NENHUMA,
    MODELOS,
    BACKUP,
    CALIBRACAO,
    REGISTRO,
}

internal fun rotuloPapel(papel: Papel): String = tituloPapelModelo(papel)

private fun rotuloTema(modo: ModoTema): String =
    when (modo) {
        ModoTema.SISTEMA -> "Do sistema"
        ModoTema.CLARO -> "Claro"
        ModoTema.ESCURO -> "Escuro"
    }

private fun resumoConta(
    openAiConectada: Boolean,
    geminiConectada: Boolean,
): String =
    when {
        openAiConectada && geminiConectada -> "OpenAI e Google AI Studio conectadas"
        openAiConectada -> "OpenAI conectada"
        geminiConectada -> "Google AI Studio conectado"
        else -> "Nenhuma conta conectada"
    }

private fun resumoModelos(config: ConfigApp): String {
    val openAi = Papel.entries.count { (config.provedores[it] ?: PROVEDORES_PADRAO.getValue(it)) == TipoProvedorIa.OPENAI }
    val gemini = Papel.entries.size - openAi
    return when {
        openAi == Papel.entries.size -> "OpenAI nos quatro papéis"
        gemini == Papel.entries.size -> "Google AI Studio nos quatro papéis"
        else -> "OpenAI em $openAi, Google em $gemini"
    }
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
    marcas: ArquivoMarcas? = null,
    registro: RegistroUso? = null,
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
        marcas = marcas,
        registro = registro,
        testarIa = testarIa,
        abrirLaboratorio = abrirLaboratorio,
        exibirLaboratorio = exibirLaboratorio,
        openAiConectada = openAiConectada,
        geminiConectada = geminiConectada,
        viewModel = vm,
    )
}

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
    marcas: ArquivoMarcas? = null,
    registro: RegistroUso? = null,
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
    var subtela by rememberSaveable { mutableStateOf(SubtelaAjustes.NENHUMA) }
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
            marcas = marcas?.listar().orEmpty(),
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
                        // "wt" trunca: sem isso, substituir um backup maior deixa sobras e o arquivo não restaura.
                        appContext.contentResolver.openOutputStream(uri, "wt")?.bufferedWriter()?.use {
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

    BackHandler(onBack = {
        if (subtela != SubtelaAjustes.NENHUMA) {
            subtela = SubtelaAjustes.NENHUMA
        } else {
            onVoltar()
        }
    })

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

    val tintas = LocalTintas.current
    val configVisivel = configCarregada ?: configAtual

    when (subtela) {
        SubtelaAjustes.MODELOS -> {
            Tela(
                cor = tintas.papel,
                topo = {
                    TopoTela(
                        titulo = "Modelos por papel",
                        onVoltar = { subtela = SubtelaAjustes.NENHUMA },
                    )
                },
                rodape = {
                    BotaoContorno(
                        onClick = testarIa,
                        modifier = Modifier.fillMaxWidth(),
                    ) { Text("Testar a IA") }
                },
            ) {
                ConteudoModelosPorPapel(
                    estadoConfig = estadoConfig,
                    openAiConectada = openAiConectada,
                    geminiConectada = geminiConectada,
                    abrirConta = abrirConta,
                    aoRecarregar = { chaveRecarga++ },
                    aoAplicarProvedor = ::aplicarProvedorEmTodosPapeis,
                    aoEditarPapel = { papelEditando = it },
                )
            }
        }
        SubtelaAjustes.BACKUP -> {
            Tela(
                cor = tintas.papel,
                topo = {
                    TopoTela(
                        titulo = "Backup",
                        onVoltar = { subtela = SubtelaAjustes.NENHUMA },
                    )
                },
            ) {
                SecaoBackup(
                    controle = controle,
                    feedbackBackup = viewModel.feedbackBackup,
                    aoExportar = { dialogoExportar = true },
                    aoImportar = { importar.launch(arrayOf("application/json")) },
                    aoDispensarFeedback = viewModel::limparFeedbackBackup,
                )
            }
        }
        SubtelaAjustes.CALIBRACAO -> {
            Tela(
                cor = tintas.papel,
                topo = { TopoTela("Calibração", onVoltar = { subtela = SubtelaAjustes.NENHUMA }) },
            ) {
                LinhaLigaDesliga(
                    titulo = "Dar minha nota antes da IA",
                    ligado = configVisivel.notaAntesDaIa,
                    onMudar = { ligada -> persistirConfig { it.copy(notaAntesDaIa = ligada) } },
                    apoio = "Ao terminar uma análise ou conversa, você nota cada critério e só depois vê a nota da IA.",
                    recuo = PaddingValues(horizontal = MARGEM_TELA, vertical = 12.dp),
                )
                Fio()
                SecaoCalibracao(sessoes, conversas)
            }
        }
        SubtelaAjustes.REGISTRO -> {
            Tela(
                cor = tintas.papel,
                topo = { TopoTela("Registro de uso", onVoltar = { subtela = SubtelaAjustes.NENHUMA }) },
            ) {
                registro?.let { SecaoRegistroUso(it, repo, sessoes, conversas, casos) }
            }
        }
        SubtelaAjustes.NENHUMA -> {
            Tela(
                cor = tintas.papel,
                topo = {
                    TopoTela(
                        titulo = "Ajustes",
                        onVoltar = onVoltar,
                    )
                },
            ) {
                if (estadoConfig is EstadoTela.Erro) {
                    PainelErroLocal(
                        titulo = estadoConfig.titulo,
                        mensagem = "Não foi possível carregar as configurações.",
                        onTentarDeNovo = { chaveRecarga++ },
                        modifier = Modifier.padding(horizontal = MARGEM_TELA, vertical = 8.dp),
                    )
                }
                LinhaIr(
                    titulo = "Conta de IA",
                    apoio = resumoConta(openAiConectada, geminiConectada),
                    fio = false,
                    onClick = abrirConta,
                )
                val faltaCredencial =
                    Papel.entries.any { papel ->
                        when (configVisivel.provedores[papel] ?: PROVEDORES_PADRAO.getValue(papel)) {
                            TipoProvedorIa.OPENAI -> !openAiConectada
                            TipoProvedorIa.GEMINI -> !geminiConectada
                        }
                    }
                LinhaIr(
                    titulo = "Modelos por papel",
                    apoio = resumoModelos(configVisivel),
                    destaque = if (faltaCredencial) "Falta credencial conectada" else null,
                    onClick = { subtela = SubtelaAjustes.MODELOS },
                )
                LinhaIr(
                    titulo = "Testar a IA",
                    apoio = "Verificar conexão com o provedor",
                    onClick = testarIa,
                )
                FaixaBandeja()
                Column(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = MARGEM_TELA, vertical = 16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Text(
                        text = "Tema",
                        style = Escala.titulo3,
                        modifier = Modifier.semantics { heading() },
                    )
                    Fileira(Modifier.selectableGroup()) {
                        ModoTema.entries.forEach { modo ->
                            val selecionado = configVisivel.modoTema == modo
                            ChipEscolha(rotuloTema(modo), selecionado, { persistirConfig { it.copy(modoTema = modo) } })
                        }
                    }
                    erroSalvar?.let { mensagem ->
                        PainelErroLocal(
                            titulo = "Não foi possível salvar",
                            mensagem = mensagem,
                            onDispensar = { erroSalvar = null },
                        )
                    }
                }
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
                Fio()
                SecaoLeitura(configVisivel.velocidadeLeitura) { velocidade ->
                    persistirConfig { it.copy(velocidadeLeitura = velocidade) }
                }
                if (ditadoAutorizado) {
                    Fio()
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
                FaixaBandeja()
                LinhaIr(
                    titulo = "Backup",
                    apoio = "Exportar ou importar, com senha",
                    fio = false,
                    onClick = { subtela = SubtelaAjustes.BACKUP },
                )
                if (sessoes != null && conversas != null) {
                    LinhaIr(
                        titulo = "Calibração",
                        apoio = if (configVisivel.notaAntesDaIa) "Sua nota antes da nota da IA" else "Comparar a sua nota com a da IA",
                        onClick = { subtela = SubtelaAjustes.CALIBRACAO },
                    )
                }
                if (registro != null) {
                    LinhaIr(
                        titulo = "Registro de uso",
                        apoio = "Anotar e enviar para melhorar o app",
                        onClick = { subtela = SubtelaAjustes.REGISTRO },
                    )
                }
                if (exibirLaboratorio) {
                    LinhaIr(
                        titulo = "Laboratório",
                        apoio = "Só na versão de teste",
                        onClick = abrirLaboratorio,
                    )
                }
                Spacer(Modifier.height(12.dp))
            }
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

    if (dialogoHorarioLembrete && configVisivel.lembretesAtivos && statusNotificacao.podeNotificar) {
        DialogoHorarioLembrete(
            horaInicial = configVisivel.lembreteHora,
            minutoInicial = configVisivel.lembreteMinuto,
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
private fun FaixaBandeja() =
    Box(
        Modifier
            .fillMaxWidth()
            .height(8.dp)
            .background(LocalTintas.current.bandeja),
    )

@Composable
private fun SecaoLeitura(
    velocidadeLeitura: Float,
    aoAlterarVelocidade: (Float) -> Unit,
) {
    Column(
        modifier = Modifier.fillMaxWidth().padding(horizontal = MARGEM_TELA, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Text(
            text = "Velocidade da voz do cliente",
            style = Escala.titulo3,
            modifier = Modifier.semantics { heading() },
        )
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
}

@Composable
private fun SecaoDitado(
    ditadoRetirado: Boolean,
    ritmoGuardado: Boolean,
    aoAlterarRitmo: (Boolean) -> Unit,
    aoRetirarAutorizacao: () -> Unit,
) {
    val tintas = LocalTintas.current
    if (ditadoRetirado) {
        Text(
            text = "Autorização retirada.",
            color = tintas.tinta2,
            style = Escala.apoio,
            modifier = Modifier.padding(horizontal = MARGEM_TELA, vertical = 14.dp),
        )
    } else {
        Column(Modifier.fillMaxWidth()) {
            LinhaLigaDesliga(
                titulo = "Guardar o ritmo das falas",
                ligado = ritmoGuardado,
                onMudar = aoAlterarRitmo,
                apoio = "Fica só neste aparelho, não muda a nota",
                recuo = PaddingValues(horizontal = MARGEM_TELA, vertical = 12.dp),
            )
            BotaoTexto(
                onClick = aoRetirarAutorizacao,
                modifier = Modifier.padding(horizontal = MARGEM_TELA - 12.dp),
            ) { Text("Retirar autorização") }
        }
    }
}
