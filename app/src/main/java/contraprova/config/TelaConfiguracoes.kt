package contraprova.config

import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.foundation.layout.sizeIn
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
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
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import contraprova.analise.ArquivoSessoes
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
import contraprova.dados.MODELOS_SUGERIDOS_GEMINI
import contraprova.dados.MODELOS_SUGERIDOS_OPENAI
import contraprova.dados.ModoTema
import contraprova.dados.PROVEDORES_PADRAO
import contraprova.dados.PlanoImportacao
import contraprova.dados.RegistroFalhas
import contraprova.dados.RepositorioConfig
import contraprova.dados.SenhaBackupInvalida
import contraprova.dados.TAMANHO_MINIMO_SENHA
import contraprova.dados.TipoProvedorIa
import contraprova.dados.TrechoBackup
import contraprova.dados.abrirBanco
import contraprova.dados.decifrarBackup
import contraprova.dados.ehBackupCifrado
import contraprova.dados.exportarBackup
import contraprova.dados.lerBackup
import contraprova.dados.lerTextoLimitado
import contraprova.dados.planejarImportacao
import contraprova.ia.Papel
import contraprova.progresso.ServicoProgresso
import contraprova.treino.abrirRegistroTreino
import contraprova.ui.Espacamento
import contraprova.ui.EstadoCarregamento
import contraprova.ui.EstadoTela
import contraprova.ui.PainelErroLocal
import contraprova.ui.executarEstadoTela
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private const val OUTRO = "__outro__"
private const val AVISO_BACKUP = "O backup leva casos, sessões, anotações, o diário \"levei para o trabalho\" e o histórico dos exercícios rápidos. Sem senha, o arquivo fica legível para quem o abrir. Credenciais da conta não entram no arquivo."

private fun rotuloPapel(papel: Papel): String =
    when (papel) {
        Papel.GERADOR -> "Gerador de casos"
        Papel.PERSONA -> "Personagem do cliente"
        Papel.CONTRAPROVA -> "Contraprova"
        Papel.AVALIADOR -> "Avaliador"
    }

internal class ControleBackupEmAndamento(
    statusInicial: String? = null,
) {
    var statusEmAndamento by mutableStateOf(statusInicial)
        private set

    val ocupado: Boolean
        get() = statusEmAndamento != null

    fun iniciar(mensagem: String): Boolean {
        if (ocupado) return false
        statusEmAndamento = mensagem
        return true
    }

    fun finalizar() {
        statusEmAndamento = null
    }

    suspend inline fun executar(
        mensagem: String,
        bloco: suspend () -> Unit,
    ): Boolean {
        if (!iniciar(mensagem)) return false
        try {
            bloco()
        } finally {
            finalizar()
        }
        return true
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
    testarIa: () -> Unit = {},
    abrirLaboratorio: () -> Unit = {},
) {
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
    controleBackup: ControleBackupEmAndamento = remember { ControleBackupEmAndamento() },
) {
    var estadoConfig by remember { mutableStateOf<EstadoTela<ConfigApp>>(EstadoTela.Carregando) }
    var chaveRecarga by remember { mutableIntStateOf(0) }
    var papelEditando by remember { mutableStateOf<Papel?>(null) }
    var erroSalvar by remember { mutableStateOf<String?>(null) }
    val configCarregada = (estadoConfig as? EstadoTela.Sucesso)?.dados
    val scope = rememberCoroutineScope()
    val context = LocalContext.current
    var mensagemBackup by remember { mutableStateOf<String?>(null) }
    var dialogoExportar by remember { mutableStateOf(false) }
    var senhaExportacao by rememberSaveable { mutableStateOf<String?>(null) }
    var exportacaoComSenha by rememberSaveable { mutableStateOf(false) }
    var textoCifrado by remember { mutableStateOf<String?>(null) }
    var erroSenhaImportacao by remember { mutableStateOf<String?>(null) }
    var previa by remember { mutableStateOf<PlanoImportacao?>(null) }
    val ditadoAutorizado = remember { consentimentoDitadoRegistrado(context) }
    var ditadoRetirado by remember { mutableStateOf(false) }
    var ritmoGuardado by remember { mutableStateOf(ritmoAutorizado(context)) }
    val backupDisponivel =
        casos != null && sessoes != null && conversas != null && progresso != null

    suspend fun capturarDadosAtuais(): DadosBackup {
        val progressoDao = abrirBanco(context).progressoDao()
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
            exerciciosRapidos = abrirRegistroTreino(context).listar(),
            configuracao = repo.carregar(),
        )
    }

    suspend fun prepararPrevia(texto: String) {
        val plano =
            withContext(Dispatchers.IO) {
                val referencias =
                    carregarCasosReferencia { caminho ->
                        context.assets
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
        previa = plano
    }

    val exportar =
        rememberLauncherForActivityResult(
            ActivityResultContracts.CreateDocument("application/json"),
        ) { uri ->
            val senha = senhaExportacao
            senhaExportacao = null
            if (uri != null && exportacaoComSenha && senha.isNullOrEmpty()) {
                exportacaoComSenha = false
                mensagemBackup = "A senha foi perdida. O backup não foi gravado; exporte novamente."
                return@rememberLauncherForActivityResult
            }
            exportacaoComSenha = false
            if (uri != null && backupDisponivel && controleBackup.iniciar("Exportando backup…")) {
                mensagemBackup = null
                scope.launch {
                    try {
                        val texto =
                            withContext(Dispatchers.IO) {
                                exportarBackup(capturarDadosAtuais(), senha)
                            }
                        withContext(Dispatchers.IO) {
                            context.contentResolver.openOutputStream(uri)?.bufferedWriter()?.use {
                                it.write(texto)
                            }
                                ?: error("Não foi possível gravar o arquivo.")
                        }
                        mensagemBackup =
                            if (senha !=
                                null
                            ) {
                                "Backup exportado com senha."
                            } else {
                                "Backup exportado."
                            }
                    } catch (e: CancellationException) {
                        throw e
                    } catch (e: Exception) {
                        RegistroFalhas.registrar("exportar backup", e)
                        mensagemBackup = "Não foi possível exportar o backup."
                    } finally {
                        controleBackup.finalizar()
                    }
                }
            }
        }
    val importar =
        rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
            if (uri != null && backupDisponivel && controleBackup.iniciar("Lendo backup…")) {
                mensagemBackup = null
                scope.launch {
                    try {
                        val texto =
                            withContext(Dispatchers.IO) {
                                context.contentResolver.openInputStream(uri)?.use {
                                    lerTextoLimitado(it)
                                }
                                    ?: error("Não foi possível ler o arquivo.")
                            }
                        if (ehBackupCifrado(texto)) {
                            erroSenhaImportacao = null
                            textoCifrado = texto
                        } else {
                            prepararPrevia(texto)
                        }
                    } catch (e: CancellationException) {
                        throw e
                    } catch (e: IllegalArgumentException) {
                        RegistroFalhas.registrar("ler backup", e)
                        mensagemBackup = "Backup não importado: ${e.message ?: "arquivo inválido"}"
                    } catch (e: Exception) {
                        RegistroFalhas.registrar("ler backup", e)
                        mensagemBackup = "Backup não importado: não foi possível ler o arquivo."
                    } finally {
                        controleBackup.finalizar()
                    }
                }
            }
        }

    BackHandler(onBack = onVoltar)

    // Room executa suspend fora da thread principal.
    LaunchedEffect(repo, chaveRecarga) {
        estadoConfig = EstadoTela.Carregando
        estadoConfig =
            executarEstadoTela(
                mensagemPadrao = "Não foi possível carregar as configurações.",
            ) {
                repo.carregar()
            }
    }

    fun persistirConfig(
        nova: ConfigApp,
        notificarTema: Boolean = false,
    ) {
        scope.launch {
            try {
                repo.salvar(nova)
                estadoConfig = EstadoTela.Sucesso(nova)
                erroSalvar = null
                if (notificarTema) aoAlterarConfig(nova)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                RegistroFalhas.registrar("salvar configurações", e)
                erroSalvar = "Não foi possível salvar as configurações."
            }
        }
    }

    fun salvarConfigPapel(
        papel: Papel,
        provedor: TipoProvedorIa,
        modelo: String,
        esforco: EsforcoRaciocinio,
    ) {
        val atual = configCarregada ?: return
        val nova =
            atual.copy(
                provedores = atual.provedores + (papel to provedor),
                modelos = atual.modelos + (papel to modelo),
                esforcos = atual.esforcos + (papel to esforco),
            )
        persistirConfig(nova)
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
        TextButton(onClick = abrirConta) { Text("Conta") }
        TextButton(onClick = testarIa) { Text("Testar IA") }
        TextButton(onClick = abrirLaboratorio) { Text("Laboratório de IA") }
        Text(
            "Aparência",
            style = MaterialTheme.typography.titleMedium,
            modifier = Modifier.semantics { heading() },
        )
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(Espacamento.sm),
            verticalArrangement = Arrangement.spacedBy(Espacamento.sm),
        ) {
            ModoTema.entries.forEach { modo ->
                TextButton(onClick = {
                    val nova = (configCarregada ?: configAtual).copy(modoTema = modo)
                    persistirConfig(nova, notificarTema = true)
                }) {
                    val rotulo = modo.name.lowercase().replaceFirstChar { it.uppercase() }
                    Text(if ((configCarregada ?: configAtual).modoTema == modo) "✓ $rotulo" else rotulo)
                }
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
            enabled = !controleBackup.ocupado,
            onClick = { if (!controleBackup.ocupado) dialogoExportar = true },
        ) { Text("Exportar backup") }
        TextButton(
            enabled = !controleBackup.ocupado,
            onClick = { if (!controleBackup.ocupado) importar.launch(arrayOf("application/json")) },
        ) { Text("Importar backup") }
        controleBackup.statusEmAndamento?.let { status ->
            IndicadorBackupEmAndamento(status)
        }
        mensagemBackup?.let { Text(it, color = MaterialTheme.colorScheme.onSurfaceVariant) }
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
                Papel.entries.forEach { papel ->
                    Column(
                        Modifier
                            .fillMaxWidth()
                            .sizeIn(minHeight = 48.dp)
                            .clickable { papelEditando = papel }
                            .padding(vertical = 12.dp),
                        verticalArrangement = Arrangement.spacedBy(2.dp),
                    ) {
                        Text(rotuloPapel(papel), style = MaterialTheme.typography.bodyLarge)
                        val provedor = c.provedores[papel] ?: PROVEDORES_PADRAO.getValue(papel)
                        val modelo = c.modelos[papel].orEmpty()
                        val esforco = c.esforcos[papel] ?: ESFORCOS_PADRAO.getValue(papel)
                        Text(
                            "${provedor.rotulo} · $modelo · Esforço: ${esforco.rotulo}",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
        }
    }

    if (dialogoExportar) {
        DialogoExportar(
            ocupado = controleBackup.ocupado,
            onConfirmar = { senha ->
                if (!controleBackup.ocupado) {
                    dialogoExportar = false
                    senhaExportacao = senha
                    exportacaoComSenha = senha != null
                    exportar.launch(
                        if (senha !=
                            null
                        ) {
                            "contraprova-backup-cifrado.json"
                        } else {
                            "contraprova-backup.json"
                        },
                    )
                }
            },
            onCancelar = { if (!controleBackup.ocupado) dialogoExportar = false },
        )
    }
    textoCifrado?.let { cifrado ->
        DialogoSenhaImportacao(
            erro = erroSenhaImportacao,
            ocupado = controleBackup.ocupado,
            statusOcupado = controleBackup.statusEmAndamento,
            onConfirmar = { senha ->
                if (controleBackup.iniciar("Abrindo backup…")) {
                    erroSenhaImportacao = null
                    scope.launch {
                        try {
                            val aberto =
                                withContext(Dispatchers.IO) { decifrarBackup(cifrado, senha) }
                            textoCifrado = null
                            prepararPrevia(aberto)
                        } catch (e: CancellationException) {
                            throw e
                        } catch (e: SenhaBackupInvalida) {
                            erroSenhaImportacao = "Senha incorreta ou arquivo alterado."
                        } catch (e: IllegalArgumentException) {
                            RegistroFalhas.registrar("abrir backup cifrado", e)
                            textoCifrado = null
                            mensagemBackup =
                                "Backup não importado: ${e.message ?: "arquivo inválido"}"
                        } catch (e: Exception) {
                            RegistroFalhas.registrar("abrir backup cifrado", e)
                            textoCifrado = null
                            mensagemBackup =
                                "Backup não importado: não foi possível abrir o arquivo."
                        } finally {
                            controleBackup.finalizar()
                        }
                    }
                }
            },
            onCancelar = {
                if (!controleBackup.ocupado) {
                    textoCifrado = null
                    erroSenhaImportacao = null
                }
            },
        )
    }
    previa?.let { plano ->
        DialogoPrevia(
            plano = plano,
            ocupado = controleBackup.ocupado,
            onConfirmar = {
                if (controleBackup.iniciar("Importando backup…")) {
                    previa = null
                    mensagemBackup = null
                    scope.launch {
                        try {
                            withContext(Dispatchers.IO) {
                                ImportadorBackup(
                                    abrirBanco(context).restauracaoDao(),
                                ).aplicar(plano)
                            }
                            val nova = repo.carregar()
                            estadoConfig = EstadoTela.Sucesso(nova)
                            aoAlterarConfig(nova)
                            mensagemBackup =
                                "Backup importado: ${plano.pacote.casos.size} casos e ${plano.pacote.analises.size + plano.pacote.conversas.size} sessões no total, mais o progresso e as configurações."
                        } catch (e: CancellationException) {
                            throw e
                        } catch (e: Exception) {
                            RegistroFalhas.registrar("importar backup", e)
                            mensagemBackup =
                                "Backup não importado: ocorreu um erro e nada foi alterado."
                        } finally {
                            controleBackup.finalizar()
                        }
                    }
                }
            },
            onCancelar = {
                if (!controleBackup.ocupado) {
                    previa = null
                    mensagemBackup = "Importação cancelada. Nada foi alterado."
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
}

private fun modelosSugeridos(provedor: TipoProvedorIa): List<String> =
    when (provedor) {
        TipoProvedorIa.OPENAI -> MODELOS_SUGERIDOS_OPENAI
        TipoProvedorIa.GEMINI -> MODELOS_SUGERIDOS_GEMINI
    }

private fun esforcosDisponiveis(provedor: TipoProvedorIa): List<EsforcoRaciocinio> =
    when (provedor) {
        TipoProvedorIa.OPENAI -> EsforcoRaciocinio.entries
        TipoProvedorIa.GEMINI -> listOf(EsforcoRaciocinio.BAIXO, EsforcoRaciocinio.MEDIO, EsforcoRaciocinio.ALTO)
    }

@Composable
private fun DialogoModelo(
    papel: Papel,
    provedorAtual: TipoProvedorIa,
    modeloAtual: String,
    esforcoAtual: EsforcoRaciocinio,
    onConfirmar: (TipoProvedorIa, String, EsforcoRaciocinio) -> Unit,
    onCancelar: () -> Unit,
) {
    val eSugerido = modeloAtual in modelosSugeridos(provedorAtual)
    var provedor by remember { mutableStateOf(provedorAtual) }
    var selecao by remember { mutableStateOf(if (eSugerido) modeloAtual else OUTRO) }
    var outroId by remember { mutableStateOf(if (eSugerido) "" else modeloAtual) }
    var esforco by remember {
        mutableStateOf(
            if (esforcoAtual in esforcosDisponiveis(provedorAtual)) esforcoAtual else EsforcoRaciocinio.ALTO,
        )
    }
    val valorFinal = if (selecao == OUTRO) outroId.trim() else selecao

    fun trocarProvedor(novo: TipoProvedorIa) {
        if (novo == provedor) return
        provedor = novo
        val sugeridos = modelosSugeridos(novo)
        if (selecao != OUTRO && selecao !in sugeridos) selecao = sugeridos.first()
        if (esforco !in esforcosDisponiveis(novo)) esforco = EsforcoRaciocinio.ALTO
    }

    AlertDialog(
        onDismissRequest = onCancelar,
        title = { Text(rotuloPapel(papel)) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                Text("Provedor", style = MaterialTheme.typography.titleSmall)
                TipoProvedorIa.entries.forEach { opcao ->
                    OpcaoRadioDialogo(
                        texto = opcao.rotulo,
                        selecionada = provedor == opcao,
                        onSelecionar = { trocarProvedor(opcao) },
                    )
                }
                Spacer(Modifier.height(12.dp))
                Text("Modelo", style = MaterialTheme.typography.titleSmall)
                (modelosSugeridos(provedor) + OUTRO).forEach { opcao ->
                    OpcaoRadioDialogo(
                        texto = if (opcao == OUTRO) "Outro ID" else opcao,
                        selecionada = selecao == opcao,
                        onSelecionar = { selecao = opcao },
                    )
                }
                if (selecao == OUTRO) {
                    OutlinedTextField(
                        value = outroId,
                        onValueChange = { outroId = it },
                        singleLine = true,
                        label = { Text("ID do modelo") },
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
                Spacer(Modifier.height(12.dp))
                Text("Esforço de raciocínio", style = MaterialTheme.typography.titleSmall)
                esforcosDisponiveis(provedor).forEach { opcao ->
                    OpcaoRadioDialogo(
                        texto = opcao.rotulo,
                        selecionada = esforco == opcao,
                        onSelecionar = { esforco = opcao },
                    )
                }
            }
        },
        confirmButton = {
            TextButton(onClick = { onConfirmar(provedor, valorFinal, esforco) }, enabled = valorFinal.isNotBlank()) {
                Text("Salvar")
            }
        },
        dismissButton = { TextButton(onClick = onCancelar) { Text("Cancelar") } },
    )
}

@Composable
private fun OpcaoRadioDialogo(
    texto: String,
    selecionada: Boolean,
    onSelecionar: () -> Unit,
) {
    Row(
        Modifier
            .fillMaxWidth()
            .selectable(
                selected = selecionada,
                onClick = onSelecionar,
                role = Role.RadioButton,
            ).padding(vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        RadioButton(selected = selecionada, onClick = null)
        Spacer(Modifier.width(12.dp))
        Text(texto)
    }
}

@Composable
internal fun IndicadorBackupEmAndamento(
    mensagem: String,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier =
            modifier
                .fillMaxWidth()
                .padding(vertical = Espacamento.xs)
                .semantics(mergeDescendants = true) {},
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(Espacamento.sm),
    ) {
        CircularProgressIndicator(
            modifier = Modifier.size(18.dp),
            strokeWidth = 2.dp,
        )
        Text(
            text = mensagem,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
internal fun DialogoExportar(
    onConfirmar: (String?) -> Unit,
    onCancelar: () -> Unit,
    ocupado: Boolean = false,
) {
    var comSenha by remember { mutableStateOf(false) }
    var senha by remember { mutableStateOf("") }
    var confirmacao by remember { mutableStateOf("") }
    val senhaCurta = senha.isNotEmpty() && senha.length < TAMANHO_MINIMO_SENHA
    val confirmacaoDivergente = confirmacao.isNotEmpty() && senha != confirmacao
    val senhaValida = senha.length >= TAMANHO_MINIMO_SENHA && senha == confirmacao
    AlertDialog(
        onDismissRequest = { if (!ocupado) onCancelar() },
        title = { Text("Exportar backup") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                Text(
                    "O arquivo inclui o diário e todas as suas anotações. Guarde-o em local seguro.",
                )
                listOf(
                    false to "Sem senha",
                    true to "Com senha (recomendado)",
                ).forEach { (valor, rotulo) ->
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .selectable(selected = comSenha == valor, enabled = !ocupado, onClick = {
                                comSenha =
                                    valor
                            }, role = Role.RadioButton)
                            .padding(vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        RadioButton(
                            selected = comSenha == valor,
                            enabled = !ocupado,
                            onClick = null,
                        )
                        Spacer(Modifier.width(12.dp))
                        Text(rotulo)
                    }
                }
                if (comSenha) {
                    OutlinedTextField(
                        value = senha,
                        onValueChange = { senha = it },
                        enabled = !ocupado,
                        singleLine = true,
                        isError = senhaCurta,
                        label = { Text("Senha (mín. $TAMANHO_MINIMO_SENHA caracteres)") },
                        supportingText = {
                            if (senhaCurta) {
                                Text("Use pelo menos $TAMANHO_MINIMO_SENHA caracteres.")
                            }
                        },
                        visualTransformation = PasswordVisualTransformation(),
                        modifier = Modifier.fillMaxWidth(),
                    )
                    OutlinedTextField(
                        value = confirmacao,
                        onValueChange = { confirmacao = it },
                        enabled = !ocupado,
                        singleLine = true,
                        isError = confirmacaoDivergente,
                        label = { Text("Repita a senha") },
                        supportingText = {
                            if (confirmacaoDivergente) {
                                Text("As senhas não conferem.")
                            }
                        },
                        visualTransformation = PasswordVisualTransformation(),
                        modifier = Modifier.fillMaxWidth(),
                    )
                    Text(
                        "Sem a senha não há como recuperar o arquivo.",
                        style = MaterialTheme.typography.bodySmall,
                    )
                }
            }
        },
        confirmButton = {
            TextButton(
                onClick = { onConfirmar(if (comSenha) senha else null) },
                enabled =
                    !ocupado && (!comSenha || senhaValida),
            ) { Text("Exportar") }
        },
        dismissButton = {
            TextButton(onClick = onCancelar, enabled = !ocupado) { Text("Cancelar") }
        },
    )
}

@Composable
internal fun DialogoSenhaImportacao(
    erro: String?,
    onConfirmar: (String) -> Unit,
    onCancelar: () -> Unit,
    ocupado: Boolean = false,
    statusOcupado: String? = null,
) {
    var senha by remember { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = { if (!ocupado) onCancelar() },
        title = { Text("Backup protegido por senha") },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(Espacamento.sm),
            ) {
                OutlinedTextField(value = senha, onValueChange = {
                    senha = it
                }, enabled = !ocupado, singleLine = true, label = {
                    Text("Senha")
                }, visualTransformation = PasswordVisualTransformation(), modifier = Modifier.fillMaxWidth())
                if (ocupado) {
                    IndicadorBackupEmAndamento(statusOcupado ?: "Abrindo backup…")
                }
                erro?.let { Text(it, color = MaterialTheme.colorScheme.error) }
            }
        },
        confirmButton = {
            TextButton(
                onClick = { onConfirmar(senha) },
                enabled =
                    !ocupado && senha.isNotEmpty(),
            ) { Text("Abrir") }
        },
        dismissButton = {
            TextButton(onClick = onCancelar, enabled = !ocupado) { Text("Cancelar") }
        },
    )
}

@Composable
internal fun DialogoPrevia(
    plano: PlanoImportacao,
    onConfirmar: () -> Unit,
    onCancelar: () -> Unit,
    ocupado: Boolean = false,
) {
    AlertDialog(
        onDismissRequest = { if (!ocupado) onCancelar() },
        title = { Text("Prévia da importação") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                plano.resumos.forEach { r ->
                    Text(
                        "${r.tipo}: ${r.novos} novo(s), ${r.substituidos} substituído(s) pelo backup, ${r.mantidos} mantido(s) por serem mais recentes, ${r.iguais} igual(is).",
                        style = MaterialTheme.typography.bodyMedium,
                    )
                }
                Spacer(Modifier.height(8.dp))
                if (plano.conflitos.isEmpty()) {
                    Text("Nenhum conflito.")
                } else {
                    Text(
                        "Conflitos (vale o registro mais recente):",
                        style = MaterialTheme.typography.titleSmall,
                    )
                    plano.conflitos.take(LIMITE_CONFLITOS_VISIVEIS).forEach {
                        Text(
                            "• ${it.tipo} “${it.rotulo}”: ${if (it.backupSubstitui) "o backup é mais recente e substitui" else "o atual é mais recente e fica"}",
                            style = MaterialTheme.typography.bodySmall,
                        )
                    }
                    if (plano.conflitos.size >
                        LIMITE_CONFLITOS_VISIVEIS
                    ) {
                        Text(
                            "… e mais ${plano.conflitos.size - LIMITE_CONFLITOS_VISIVEIS} conflito(s).",
                            style = MaterialTheme.typography.bodySmall,
                        )
                    }
                }
                Spacer(Modifier.height(8.dp))
                Text(
                    "Os modelos e o tema do backup substituem os atuais. A importação é tudo ou nada: se algo falhar, nada muda.",
                    style = MaterialTheme.typography.bodySmall,
                )
            }
        },
        confirmButton = {
            TextButton(onClick = onConfirmar, enabled = !ocupado) { Text("Importar") }
        },
        dismissButton = {
            TextButton(onClick = onCancelar, enabled = !ocupado) { Text("Cancelar") }
        },
    )
}

private const val LIMITE_CONFLITOS_VISIVEIS = 20
