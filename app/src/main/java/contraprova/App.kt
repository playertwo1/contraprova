package contraprova

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.exclude
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import contraprova.analise.SessaoAnalise
import contraprova.analise.TelaAnalise
import contraprova.android.BuildConfig
import contraprova.caso.ArquivoCasos
import contraprova.caso.Caso
import contraprova.caso.Nivel
import contraprova.caso.TelaCasoGerado
import contraprova.caso.TelaCasosReferencia
import contraprova.caso.TelaDossie
import contraprova.caso.TelaNovoCaso
import contraprova.caso.carregarDossiesReferenciaAssets
import contraprova.caso.garantirCasoReferenciaSalvo
import contraprova.config.TelaConfiguracoes
import contraprova.conta.TelaConta
import contraprova.conversa.*
import contraprova.dados.ConfigApp
import contraprova.dados.RegistroFalhas
import contraprova.dados.normalizarVelocidadeLeitura
import contraprova.diagnostico.TelaTesteIa
import contraprova.ia.EstadoConta
import contraprova.laboratorio.CASO_PARES
import contraprova.laboratorio.TelaLaboratorio
import contraprova.progresso.*
import contraprova.treino.CartaoTreinoDeHoje
import contraprova.treino.ExerciciosRapidosViewModel
import contraprova.treino.RecomendacaoDia
import contraprova.treino.TelaExerciciosRapidos
import contraprova.treino.TelaTreino
import contraprova.treino.TreinoViewModel
import contraprova.treino.abrirRegistroTreino
import contraprova.treino.calcularPerfil
import contraprova.treino.carregarCasosReferenciaAssets
import contraprova.treino.novaSessaoAnalise
import contraprova.treino.novaSessaoConversa
import contraprova.treino.recomendarTreino
import contraprova.ui.ContraprovaTema
import contraprova.ui.EstadoCarregamento
import contraprova.ui.EstadoTela
import contraprova.ui.IconesContraprova
import contraprova.ui.LocalCoresContraprova
import contraprova.ui.PainelErroLocal
import contraprova.ui.Raios
import contraprova.ui.executarEstadoTela
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import java.util.UUID

internal enum class ModoInicioAviso { ANALISE, CONVERSA }

internal data class AcaoAvisoPendente(
    val modo: ModoInicioAviso,
    val casoId: String,
)

internal val ROTAS_QUE_EXIGEM_IA: Set<Rota> =
    setOf(
        Rota.NOVO_CASO,
        Rota.TESTE_IA,
        Rota.ANALISE,
        Rota.MAPA,
        Rota.PERSONA,
        Rota.CONVERSA,
        Rota.RESULTADO_CONVERSA,
        Rota.REPLAY,
    )

internal fun resolverRotaParaEstadoConta(
    rota: Rota,
    conectada: Boolean,
    laboratorioDisponivel: Boolean = BuildConfig.DEBUG,
): Rota =
    when {
        rota == Rota.LABORATORIO && !laboratorioDisponivel -> Rota.AJUSTES
        !conectada && rota in ROTAS_QUE_EXIGEM_IA -> Rota.INICIO
        else -> rota
    }

internal sealed interface AcaoIaPendente {
    val titulo: String
    val descricao: String

    data object NovoCaso : AcaoIaPendente {
        override val titulo = "Conectar IA para gerar novo caso"
        override val descricao = "Gerar um caso personalizado usa sua conta ChatGPT, chave da OpenAI ou chave do Google AI Studio. Você pode conectar agora ou continuar praticando nos casos de referência e exercícios rápidos."
    }

    data class GerarCasoTreino(
        val nivel: Nivel,
    ) : AcaoIaPendente {
        override val titulo = "Conectar IA para gerar caso recomendado"
        override val descricao = "Gerar o caso recomendado do treino usa sua conta ChatGPT, chave da OpenAI ou chave do Google AI Studio. Você pode conectar agora ou continuar praticando offline."
    }

    data class IniciarAnalise(
        val caso: Caso,
    ) : AcaoIaPendente {
        override val titulo = "Conectar IA para iniciar análise"
        override val descricao = "A análise interativa com contraprova e avaliação usa sua conta ChatGPT, chave da OpenAI ou chave do Google AI Studio. Você pode conectar agora ou continuar lendo o dossiê offline."
    }

    data class IniciarConversa(
        val caso: Caso,
    ) : AcaoIaPendente {
        override val titulo = "Conectar IA para conversar com o cliente"
        override val descricao = "A simulação de conversa com cliente virtual usa sua conta ChatGPT, chave da OpenAI ou chave do Google AI Studio. Você pode conectar agora ou continuar praticando offline."
    }

    data object TestarIa : AcaoIaPendente {
        override val titulo = "Conectar IA para testar a conexão"
        override val descricao = "O teste de IA envia uma chamada ao provedor usando sua conta ChatGPT, chave da OpenAI ou chave do Google AI Studio. Conecte uma credencial para executar o teste."
    }
}

internal fun AcaoIaPendente.paraSalva(): AcaoIaPendenteSalva =
    when (this) {
        AcaoIaPendente.NovoCaso -> AcaoIaPendenteSalva(TipoAcaoIaPendente.NOVO_CASO)
        is AcaoIaPendente.GerarCasoTreino ->
            AcaoIaPendenteSalva(TipoAcaoIaPendente.GERAR_CASO_TREINO, nivel = nivel)
        is AcaoIaPendente.IniciarAnalise ->
            AcaoIaPendenteSalva(TipoAcaoIaPendente.INICIAR_ANALISE, casoId = caso.id)
        is AcaoIaPendente.IniciarConversa ->
            AcaoIaPendenteSalva(TipoAcaoIaPendente.INICIAR_CONVERSA, casoId = caso.id)
        AcaoIaPendente.TestarIa -> AcaoIaPendenteSalva(TipoAcaoIaPendente.TESTAR_IA)
    }

internal suspend fun AcaoIaPendenteSalva.resolver(
    casoAtual: Caso?,
    arquivoCasos: ArquivoCasos,
): AcaoIaPendente? =
    when (tipo) {
        TipoAcaoIaPendente.NOVO_CASO -> AcaoIaPendente.NovoCaso
        TipoAcaoIaPendente.TESTAR_IA -> AcaoIaPendente.TestarIa
        TipoAcaoIaPendente.GERAR_CASO_TREINO -> nivel?.let { AcaoIaPendente.GerarCasoTreino(it) }
        TipoAcaoIaPendente.INICIAR_ANALISE ->
            casoId?.let { id ->
                (casoAtual?.takeIf { it.id == id } ?: arquivoCasos.buscar(id))
                    ?.let { AcaoIaPendente.IniciarAnalise(it) }
            }
        TipoAcaoIaPendente.INICIAR_CONVERSA ->
            casoId?.let { id ->
                (casoAtual?.takeIf { it.id == id } ?: arquivoCasos.buscar(id))
                    ?.let { AcaoIaPendente.IniciarConversa(it) }
            }
    }

internal sealed interface RetornoConta {
    data class Navegar(
        val rota: Rota,
    ) : RetornoConta

    data class RetomarAcao(
        val acao: AcaoIaPendente,
    ) : RetornoConta
}

internal fun resolverAposConclusaoConta(
    estavaConectada: Boolean,
    agoraConectada: Boolean,
    rotaAnterior: Rota,
    acaoPendente: AcaoIaPendente?,
): RetornoConta =
    when {
        agoraConectada && acaoPendente != null -> RetornoConta.RetomarAcao(acaoPendente)
        agoraConectada -> RetornoConta.Navegar(rotaAnterior)
        estavaConectada -> RetornoConta.Navegar(Rota.INICIO)
        else -> RetornoConta.Navegar(resolverRotaParaEstadoConta(rotaAnterior, conectada = false))
    }

internal fun resolverAoVoltarDaConta(
    rotaAnterior: Rota,
    conectada: Boolean,
): Rota = resolverRotaParaEstadoConta(rotaAnterior, conectada)

@androidx.compose.runtime.Composable
internal fun DialogoContaNecessaria(
    acao: AcaoIaPendente?,
    aoContinuarOffline: () -> Unit,
    aoConectar: (AcaoIaPendente) -> Unit,
) {
    if (acao != null) {
        androidx.compose.material3.AlertDialog(
            onDismissRequest = aoContinuarOffline,
            title = { Text(acao.titulo) },
            text = { Text(acao.descricao) },
            confirmButton = {
                androidx.compose.material3.TextButton(onClick = {
                    aoConectar(acao)
                }) { Text("Conectar conta") }
            },
            dismissButton = {
                androidx.compose.material3.TextButton(onClick = aoContinuarOffline) {
                    Text("Continuar offline")
                }
            },
        )
    }
}

@androidx.compose.runtime.Composable
internal fun DialogoAvisoCota(
    texto: String,
    acao: AcaoAvisoPendente?,
    aoDispensar: () -> Unit,
    aoConfirmar: (AcaoAvisoPendente) -> Unit,
) {
    if (acao != null) {
        androidx.compose.material3.AlertDialog(
            onDismissRequest = aoDispensar,
            title = { Text("Aviso de cota") },
            text = { Text(texto) },
            confirmButton = {
                androidx.compose.material3.TextButton(onClick = {
                    aoConfirmar(acao)
                }) { Text("Começar mesmo assim") }
            },
            dismissButton = {
                androidx.compose.material3.TextButton(onClick = aoDispensar) { Text("Voltar") }
            },
        )
    }
}

@Composable
fun App(
    destinoNotificacao: Rota? = null,
    aoConsumirDestinoNotificacao: () -> Unit = {},
) {
    val navegacao = viewModel<NavegacaoViewModel>()
    val estadoNavegacao by navegacao.estado.collectAsState()
    val configApp by
        remember(Dependencias.repositorioConfig) {
            Dependencias.repositorioConfig.observar()
        }.collectAsState(initial = ConfigApp())
    ContraprovaTema(configApp.modoTema) {
        var conectada by remember {
            mutableStateOf(
                Dependencias.conta.estado() != EstadoConta.DESCONECTADA ||
                    Dependencias.contaGemini.conectada(),
            )
        }
        var rota by remember {
            val rotaInicial =
                runCatching {
                    Rota.valueOf(estadoNavegacao.rota)
                }.getOrDefault(Rota.INICIO)
            mutableStateOf(resolverRotaParaEstadoConta(rotaInicial, conectada))
        }
        val rotaAnteriorConta =
            runCatching { Rota.valueOf(estadoNavegacao.rotaAnteriorConta) }
                .getOrDefault(Rota.INICIO)
        var dialogoContaPendente by remember { mutableStateOf<AcaoIaPendente?>(null) }
        var gerarTreinoNivelPendente by remember { mutableStateOf<Nivel?>(null) }
        var casoSelecionado by remember { mutableStateOf<Caso?>(null) }
        var sessaoSelecionada by remember { mutableStateOf<SessaoAnalise?>(null) }
        var conversaSelecionada by remember { mutableStateOf<SessaoConversa?>(null) }
        var mensagemFocoReplay by remember { mutableStateOf<String?>(null) }
        var avisoInicial by remember { mutableStateOf<String?>(null) }
        var avisoRestauracao by remember { mutableStateOf<String?>(null) }
        var erroAcaoCaso by remember { mutableStateOf<String?>(null) }
        var mostrarAviso by remember { mutableStateOf(false) }
        var acaoAvisoPendente by remember { mutableStateOf<AcaoAvisoPendente?>(null) }
        var iniciandoAcaoDossie by remember { mutableStateOf(false) }
        var temAnaliseDoCaso by remember { mutableStateOf(false) }
        var revisoesPendentes by remember { mutableStateOf(0) }
        var recomendacao by remember { mutableStateOf<RecomendacaoDia?>(null) }
        val contexto = LocalContext.current
        val registroTreino = remember { abrirRegistroTreino(contexto) }
        val scope = rememberCoroutineScope()
        // A seleção abaixo nasce vazia quando a Activity é recriada; nada é gravado nem desenhado antes de restaurá-la.
        var restaurado by remember { mutableStateOf(false) }
        androidx.compose.runtime.LaunchedEffect(Unit) {
            navegacao.restaurar(
                scope,
                Dependencias.arquivoCasos,
                Dependencias.arquivoSessoes,
                Dependencias.arquivoConversas,
            ) {
                rotaRestaurada,
                caso,
                analise,
                conversa,
                ->
                val rotaEfetiva = resolverRotaParaEstadoConta(rotaRestaurada, conectada)
                rota = rotaEfetiva
                if (rotaEfetiva == rotaRestaurada) {
                    casoSelecionado = caso
                    sessaoSelecionada = analise
                    conversaSelecionada = conversa
                } else {
                    casoSelecionado = null
                    sessaoSelecionada = null
                    conversaSelecionada = null
                }
                restaurado = true
            }
        }
        androidx.compose.runtime.LaunchedEffect(destinoNotificacao, restaurado) {
            if (restaurado && destinoNotificacao != null) {
                navegacao.limparPilhaRetorno()
                rota = resolverRotaParaEstadoConta(destinoNotificacao, conectada)
                casoSelecionado = null
                sessaoSelecionada = null
                conversaSelecionada = null
                aoConsumirDestinoNotificacao()
            }
        }
        androidx.compose.runtime.LaunchedEffect(
            rota,
            casoSelecionado?.id,
            sessaoSelecionada?.id,
            conversaSelecionada?.id,
            estadoNavegacao.carregando,
            restaurado,
        ) {
            if (restaurado && !estadoNavegacao.carregando) {
                navegacao.atualizarContexto(
                    rota.name,
                    casoSelecionado?.id,
                    sessaoSelecionada?.id,
                    conversaSelecionada?.id,
                )
            }
        }
        val abrirContaManual: (Rota) -> Unit = { origem ->
            navegacao.limparAcaoIaPendente()
            dialogoContaPendente = null
            navegacao.definirRotaAnteriorConta(origem)
            navegacao.empilharRetorno(origem)
            rota = Rota.CONTA
        }
        val abrirNovoCaso: () -> Unit = {
            if (conectada) {
                rota = Rota.NOVO_CASO
            } else {
                dialogoContaPendente = AcaoIaPendente.NovoCaso
            }
        }
        val abrirTesteIa: () -> Unit = {
            if (conectada) {
                navegacao.definirVeioDeAjustesTeste(true)
                navegacao.empilharRetorno(Rota.AJUSTES)
                rota = Rota.TESTE_IA
            } else {
                dialogoContaPendente = AcaoIaPendente.TestarIa
            }
        }
        val abrirLaboratorio: () -> Unit = {
            if (BuildConfig.DEBUG) {
                rota = Rota.LABORATORIO
            }
        }
        val abrirAnalise: (Caso) -> Unit = { caso ->
            if (!conectada) {
                dialogoContaPendente = AcaoIaPendente.IniciarAnalise(caso)
            } else if (!iniciandoAcaoDossie) {
                iniciandoAcaoDossie = true
                erroAcaoCaso = null
                casoSelecionado = caso
                scope.launch {
                    try {
                        val existente = Dependencias.arquivoSessoes.doCaso(caso.id)
                        if (casoSelecionado?.id != caso.id) return@launch
                        if (existente != null) {
                            sessaoSelecionada = existente
                            rota = Rota.ANALISE
                        } else {
                            avisoInicial = Dependencias.avisoCota.aviso()
                            mostrarAviso = avisoInicial != null
                            acaoAvisoPendente =
                                AcaoAvisoPendente(ModoInicioAviso.ANALISE, caso.id).takeIf {
                                    avisoInicial !=
                                        null
                                }
                            if (avisoInicial ==
                                null
                            ) {
                                iniciarAnalise(caso, {
                                    sessaoSelecionada = it
                                    rota =
                                        Rota.ANALISE
                                }, Dependencias.arquivoSessoes)
                            }
                        }
                    } catch (cancelamento: CancellationException) {
                        throw cancelamento
                    } catch (erro: Exception) {
                        RegistroFalhas.registrar("iniciar análise", erro)
                        erroAcaoCaso = "Não foi possível iniciar a análise. Tente novamente."
                    } finally {
                        iniciandoAcaoDossie = false
                    }
                }
            }
        }
        val abrirConversa: (Caso) -> Unit = { caso ->
            if (!conectada) {
                dialogoContaPendente = AcaoIaPendente.IniciarConversa(caso)
            } else if (!iniciandoAcaoDossie) {
                iniciandoAcaoDossie = true
                erroAcaoCaso = null
                casoSelecionado = caso
                scope.launch {
                    try {
                        val existente = Dependencias.arquivoConversas.doCaso(caso.id)
                        if (casoSelecionado?.id != caso.id) return@launch
                        if (existente != null && sessaoConversaPertenceAoCaso(caso.id, existente)) {
                            conversaSelecionada = existente
                            rota =
                                if (existente.persona ==
                                    null
                                ) {
                                    Rota.PERSONA
                                } else if (existente.avaliacao !=
                                    null
                                ) {
                                    Rota.RESULTADO_CONVERSA
                                } else {
                                    Rota.CONVERSA
                                }
                        } else {
                            avisoInicial = Dependencias.avisoCota.aviso()
                            mostrarAviso =
                                avisoInicial != null
                            acaoAvisoPendente =
                                AcaoAvisoPendente(ModoInicioAviso.CONVERSA, caso.id).takeIf {
                                    avisoInicial !=
                                        null
                                }
                            if (avisoInicial ==
                                null
                            ) {
                                iniciarConversa(caso, Dependencias.arquivoConversas) {
                                    conversaSelecionada =
                                        it
                                    rota = Rota.PERSONA
                                }
                            }
                        }
                    } catch (cancelamento: CancellationException) {
                        throw cancelamento
                    } catch (erro: Exception) {
                        RegistroFalhas.registrar("abrir conversa", erro)
                        erroAcaoCaso = "Não foi possível abrir a conversa. Tente novamente."
                    } finally {
                        iniciandoAcaoDossie = false
                    }
                }
            }
        }
        val retomarAcaoIaPendente: (AcaoIaPendente, Rota) -> Unit = { pendente, origem ->
            when (pendente) {
                AcaoIaPendente.NovoCaso -> rota = Rota.NOVO_CASO
                AcaoIaPendente.TestarIa -> {
                    navegacao.definirVeioDeAjustesTeste(true)
                    navegacao.empilharRetorno(Rota.AJUSTES)
                    rota = Rota.TESTE_IA
                }
                is AcaoIaPendente.GerarCasoTreino -> {
                    gerarTreinoNivelPendente = pendente.nivel
                    rota = Rota.TREINO
                }
                is AcaoIaPendente.IniciarAnalise -> {
                    casoSelecionado = pendente.caso
                    rota = Rota.DOSSIÊ
                    abrirAnalise(pendente.caso)
                }
                is AcaoIaPendente.IniciarConversa -> {
                    casoSelecionado = pendente.caso
                    rota = origem
                    abrirConversa(pendente.caso)
                }
            }
        }
        androidx.compose.runtime.LaunchedEffect(rota) {
            erroAcaoCaso = null
        }
        androidx.compose.runtime.LaunchedEffect(casoSelecionado?.id, rota) {
            temAnaliseDoCaso =
                casoSelecionado?.let { Dependencias.arquivoSessoes.doCaso(it.id) != null } ?: false
        }
        androidx.compose.runtime.LaunchedEffect(rota) {
            if (rota == Rota.TREINO) {
                recomendacao =
                    try {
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
                        recomendarTreino(
                            calcularPerfil(emptyList(), emptyList(), emptyList(), emptyList()),
                        )
                    }
            }
        }
        val voltarInicio: () -> Unit = {
            navegacao.limparPilhaRetorno()
            rota = Rota.INICIO
        }
        androidx.compose.runtime.LaunchedEffect(estadoNavegacao.erro) {
            estadoNavegacao.erro?.let {
                avisoRestauracao = it
                navegacao.limparErro()
            }
        }

        ConteinerPrincipalApp(
            rotaAtual = rota,
            aoSelecionarRota = { destino ->
                navegacao.selecionarAbaPrincipal(destino)
                rota = destino
            },
        ) {
            androidx.compose.runtime.CompositionLocalProvider(
                contraprova.ui.LocalAbrirConta provides { abrirContaManual(rota) },
            ) {
                if (estadoNavegacao.carregando || !restaurado) {
                    EstadoCarregamento(
                        "Restaurando sessão…",
                        Modifier.fillMaxSize().safeDrawingPadding(),
                    )
                } else {
                    when (rota) {
                        Rota.CONTA ->
                            TelaConta(
                                conta = Dependencias.conta,
                                contaGemini = Dependencias.contaGemini,
                                repositorioConfig = Dependencias.repositorioConfig,
                                onConcluido = {
                                    val estavaConectada = conectada
                                    val agoraConectada =
                                        Dependencias.conta.estado() != EstadoConta.DESCONECTADA ||
                                            Dependencias.contaGemini.conectada()
                                    conectada = agoraConectada
                                    val pendenteSalva = estadoNavegacao.acaoIaPendente
                                    navegacao.limparAcaoIaPendente()
                                    val origem = navegacao.desempilharRetorno(padrao = rotaAnteriorConta)
                                    if (agoraConectada && pendenteSalva != null) {
                                        scope.launch {
                                            val pendente =
                                                try {
                                                    pendenteSalva.resolver(
                                                        casoSelecionado,
                                                        Dependencias.arquivoCasos,
                                                    )
                                                } catch (cancelamento: CancellationException) {
                                                    throw cancelamento
                                                } catch (erro: Exception) {
                                                    RegistroFalhas.registrar("retomar ação de IA", erro)
                                                    null
                                                }
                                            when (
                                                val retorno =
                                                    resolverAposConclusaoConta(
                                                        estavaConectada,
                                                        agoraConectada,
                                                        origem,
                                                        pendente,
                                                    )
                                            ) {
                                                is RetornoConta.RetomarAcao ->
                                                    retomarAcaoIaPendente(retorno.acao, origem)
                                                is RetornoConta.Navegar -> rota = retorno.rota
                                            }
                                        }
                                    } else {
                                        when (
                                            val retorno =
                                                resolverAposConclusaoConta(
                                                    estavaConectada,
                                                    agoraConectada,
                                                    origem,
                                                    null,
                                                )
                                        ) {
                                            is RetornoConta.RetomarAcao ->
                                                retomarAcaoIaPendente(retorno.acao, origem)
                                            is RetornoConta.Navegar -> {
                                                if (!agoraConectada) {
                                                    navegacao.definirRotaAnteriorConta(Rota.INICIO)
                                                }
                                                rota = retorno.rota
                                            }
                                        }
                                    }
                                },
                                onVoltar = {
                                    navegacao.limparAcaoIaPendente()
                                    val origem = navegacao.desempilharRetorno(padrao = rotaAnteriorConta)
                                    rota = resolverAoVoltarDaConta(origem, conectada)
                                },
                            )
                        Rota.AJUSTES ->
                            TelaConfiguracoes(
                                repo = Dependencias.repositorioConfig,
                                onVoltar = voltarInicio,
                                configAtual = configApp,
                                abrirConta = { abrirContaManual(Rota.AJUSTES) },
                                casos = Dependencias.arquivoCasos,
                                sessoes = Dependencias.arquivoSessoes,
                                conversas = Dependencias.arquivoConversas,
                                progresso = Dependencias.progresso,
                                testarIa = abrirTesteIa,
                                abrirLaboratorio = abrirLaboratorio,
                                exibirLaboratorio = BuildConfig.DEBUG,
                                openAiConectada = Dependencias.conta.estado() != EstadoConta.DESCONECTADA,
                                geminiConectada = Dependencias.contaGemini.conectada(),
                            )
                        Rota.LABORATORIO ->
                            if (BuildConfig.DEBUG) {
                                TelaLaboratorio(
                                    onVoltar = { rota = Rota.AJUSTES },
                                    carregarCaso = {
                                        carregarDossiesReferenciaAssets(contexto.assets).first { it.id == CASO_PARES }
                                    },
                                )
                            } else {
                                androidx.compose.runtime.LaunchedEffect(Unit) {
                                    rota = Rota.AJUSTES
                                }
                            }
                        Rota.TESTE_IA ->
                            TelaTesteIa(
                                Dependencias.provedorIa,
                                Dependencias.repositorioConfig,
                                {
                                    val padrao =
                                        if (estadoNavegacao.veioDeAjustesTeste) Rota.AJUSTES else Rota.INICIO
                                    navegacao.definirVeioDeAjustesTeste(false)
                                    rota = navegacao.desempilharRetorno(padrao = padrao)
                                },
                                onSecundaria = {
                                    navegacao.selecionarAbaPrincipal(Rota.AJUSTES)
                                    rota = Rota.AJUSTES
                                },
                            )
                        Rota.CASOS ->
                            TelaHistorico(
                                arquivoCasos = Dependencias.arquivoCasos,
                                arquivoSessoes = Dependencias.arquivoSessoes,
                                arquivoConversas = Dependencias.arquivoConversas,
                                voltar = voltarInicio,
                                novoCaso = abrirNovoCaso,
                                modoSelecionado = estadoNavegacao.filtroModoCasos,
                                setorSelecionado = estadoNavegacao.filtroSetorCasos,
                                buscaAtual = estadoNavegacao.buscaCasos,
                                ordenacaoSelecionada = estadoNavegacao.ordenacaoCasos,
                                onModoSelecionado = navegacao::definirFiltroModoCasos,
                                onSetorSelecionado = navegacao::definirFiltroSetorCasos,
                                onBuscaAlterada = navegacao::definirBuscaCasos,
                                onOrdenacaoSelecionada = navegacao::definirOrdenacaoCasos,
                            ) {
                                navegacao.empilharRetorno(Rota.CASOS)
                                casoSelecionado = it
                                rota = Rota.DOSSIÊ
                            }
                        Rota.CASOS_REFERENCIA ->
                            TelaCasosReferencia(voltarInicio) { ref ->
                                scope.launch {
                                    casoSelecionado =
                                        garantirCasoReferenciaSalvo(ref, Dependencias.arquivoCasos)
                                    navegacao.empilharRetorno(Rota.CASOS_REFERENCIA)
                                    rota = Rota.DOSSIÊ
                                }
                            }
                        Rota.PROGRESSO ->
                            TelaProgresso(Dependencias.progresso, voltarInicio) {
                                rota =
                                    Rota.DIARIO
                            }
                        Rota.DIARIO -> TelaDiario(Dependencias.progresso) { rota = Rota.PROGRESSO }
                        Rota.REVISOES -> {
                            val fabricaRevisoes =
                                remember(Dependencias.progresso) {
                                    RevisoesViewModel.Factory(Dependencias.progresso)
                                }
                            val modeloRevisoes =
                                viewModel<RevisoesViewModel>(
                                    key = "revisoes",
                                    factory = fabricaRevisoes,
                                )
                            TelaRevisoes(
                                progresso = Dependencias.progresso,
                                modelo = modeloRevisoes,
                            ) {
                                modeloRevisoes.invalidar()
                                rota = Rota.INICIO
                            }
                        }
                        Rota.TREINO -> {
                            val fabricaTreino =
                                remember(Dependencias.geradorCaso, Dependencias.arquivoCasos) {
                                    TreinoViewModel.Factory(Dependencias.geradorCaso, Dependencias.arquivoCasos)
                                }
                            val modeloTreino = viewModel<TreinoViewModel>(key = "treino", factory = fabricaTreino)
                            val estadoTreino by modeloTreino.estado.collectAsState()
                            androidx.compose.runtime.LaunchedEffect(recomendacao) {
                                recomendacao?.let(modeloTreino::atualizarRecomendacao)
                            }
                            val recomendacaoAtual = recomendacao ?: estadoTreino.recomendacao
                            recomendacaoAtual?.let { rec ->
                                TelaTreino(
                                    rec,
                                    Dependencias.geradorCaso,
                                    Dependencias.arquivoCasos,
                                    onCasoGerado = {
                                        casoSelecionado = it
                                        rota = Rota.CASO_GERADO
                                    },
                                    onLivre = abrirNovoCaso,
                                    onExercicios = {
                                        navegacao.empilharRetorno(Rota.TREINO)
                                        rota = Rota.EXERCICIOS_RAPIDOS
                                    },
                                    onVoltar = voltarInicio,
                                    onAbrirAjustes = {
                                        navegacao.selecionarAbaPrincipal(Rota.AJUSTES)
                                        rota = Rota.AJUSTES
                                    },
                                    onAntesDeGerar = { nivel ->
                                        if (conectada) {
                                            true
                                        } else {
                                            dialogoContaPendente = AcaoIaPendente.GerarCasoTreino(nivel)
                                            false
                                        }
                                    },
                                    nivelGeracaoAutomatica = gerarTreinoNivelPendente,
                                    onGeracaoAutomaticaIniciada = { gerarTreinoNivelPendente = null },
                                    modelo = modeloTreino,
                                )
                            }
                                ?: EstadoCarregamento(
                                    "Calculando o treino…",
                                    Modifier.fillMaxSize().safeDrawingPadding(),
                                )
                        }
                        Rota.EXERCICIOS_RAPIDOS -> {
                            val fabricaExercicios =
                                remember(registroTreino, contexto) {
                                    ExerciciosRapidosViewModel.Factory(
                                        registro = registroTreino,
                                        carregar = { carregarCasosReferenciaAssets(contexto) },
                                    )
                                }
                            val modeloExercicios =
                                viewModel<ExerciciosRapidosViewModel>(
                                    key = "exercicios-rapidos",
                                    factory = fabricaExercicios,
                                )
                            TelaExerciciosRapidos(
                                registro = registroTreino,
                                onVoltar = { rota = navegacao.desempilharRetorno(padrao = Rota.INICIO) },
                                modelo = modeloExercicios,
                            )
                        }
                        Rota.NOVO_CASO ->
                            TelaNovoCaso(
                                Dependencias.geradorCaso,
                                Dependencias.arquivoCasos,
                                onCasoGerado = {
                                    casoSelecionado = it
                                    rota = Rota.CASO_GERADO
                                },
                                onVoltar = voltarInicio,
                                onSecundaria = { rota = Rota.AJUSTES },
                            )
                        Rota.CASO_GERADO ->
                            casoSelecionado?.let { caso ->
                                Column(Modifier.fillMaxSize()) {
                                    erroAcaoCaso?.let { mensagem ->
                                        PainelErroLocal(
                                            titulo = "Não foi possível abrir a conversa",
                                            mensagem = mensagem,
                                            modifier =
                                                Modifier.safeDrawingPadding().padding(
                                                    horizontal = 20.dp,
                                                    vertical = 12.dp,
                                                ),
                                            onDispensar = { erroAcaoCaso = null },
                                        )
                                    }
                                    Box(Modifier.weight(1f)) {
                                        TelaCasoGerado(caso, onAnalisar = {
                                            navegacao.empilharRetorno(Rota.CASO_GERADO)
                                            rota = Rota.DOSSIÊ
                                        }, onVoltar = voltarInicio, onConversar = {
                                            abrirConversa(caso)
                                        })
                                    }
                                }
                            } ?: run { rota = Rota.INICIO }
                        Rota.DOSSIÊ ->
                            casoSelecionado?.let { caso ->
                                TelaDossie(
                                    caso,
                                    Dependencias.arquivoCasos,
                                    { rota = navegacao.desempilharRetorno(padrao = Rota.INICIO) },
                                    onComecarAnalise = { abrirAnalise(caso) },
                                    textoAcaoAnalise = if (temAnaliseDoCaso) "Continuar análise" else "Começar análise",
                                    onConversar = {
                                        abrirConversa(caso)
                                    },
                                    acoesBloqueadas =
                                        iniciandoAcaoDossie || mostrarAviso || dialogoContaPendente != null,
                                    erroAcao = erroAcaoCaso,
                                    onDispensarErroAcao = { erroAcaoCaso = null },
                                )
                            } ?: run { rota = Rota.INICIO }
                        Rota.ANALISE -> {
                            val caso = casoSelecionado
                            val sessao = sessaoSelecionada
                            if (caso != null &&
                                sessao != null &&
                                sessao.casoId == caso.id
                            ) {
                                TelaAnalise(caso, sessao, Dependencias.investigador, Dependencias.arquivoSessoes, Dependencias.arquivoCasos, Dependencias.contraditor, Dependencias.avaliador, {
                                    rota =
                                        Rota.DOSSIÊ
                                }, voltarInicio, { atual ->
                                    sessaoSelecionada = atual
                                    navegacao.empilharRetorno(Rota.ANALISE)
                                    rota =
                                        Rota.MAPA
                                }, {
                                    navegacao.selecionarAbaPrincipal(Rota.AJUSTES)
                                    rota = Rota.AJUSTES
                                }, { atual ->
                                    Dependencias.progresso.mapaDaSessao(atual.id, atual.atualizadaEm)
                                })
                            } else {
                                rota = Rota.INICIO
                            }
                        }
                        Rota.MAPA -> {
                            val c = casoSelecionado
                            val s = sessaoSelecionada
                            if (c != null &&
                                s != null
                            ) {
                                TelaMapaPontosCegos(
                                    s.id,
                                    c,
                                    s,
                                    Dependencias.progresso,
                                    { rota = navegacao.desempilharRetorno(padrao = Rota.ANALISE) },
                                    { id ->
                                        contraprova.progresso.CATALOGO_PONTOS
                                            .find {
                                                it.id ==
                                                    id
                                            }?.texto
                                            ?: id
                                    },
                                    { id ->
                                        contraprova.progresso.CATALOGO_PONTOS
                                            .find { it.id == id }
                                            ?.tipo
                                    },
                                    {
                                        navegacao.selecionarAbaPrincipal(Rota.AJUSTES)
                                        rota = Rota.AJUSTES
                                    },
                                )
                            } else {
                                rota = Rota.INICIO
                            }
                        }
                        Rota.PERSONA -> {
                            val c = casoSelecionado
                            val s = conversaSelecionada
                            if (c != null &&
                                s != null &&
                                sessaoConversaPertenceAoCaso(c.id, s)
                            ) {
                                TelaPersona(c, s, Dependencias.geradorPersona, Dependencias.arquivoConversas, {
                                    conversaSelecionada =
                                        it
                                }, {
                                    conversaSelecionada = it
                                    rota = Rota.CONVERSA
                                }, voltarInicio) {
                                    rota =
                                        Rota.AJUSTES
                                }
                            } else {
                                rota = Rota.INICIO
                            }
                        }
                        Rota.CONVERSA -> {
                            val c = casoSelecionado
                            val s = conversaSelecionada
                            if (c != null &&
                                s != null &&
                                sessaoConversaPertenceAoCaso(c.id, s)
                            ) {
                                TelaConversa(
                                    caso = c,
                                    inicial = s,
                                    cliente = Dependencias.clienteVirtual,
                                    arquivo = Dependencias.arquivoConversas,
                                    onSessao = {
                                        conversaSelecionada =
                                            it
                                    },
                                    onAvaliar = {
                                        conversaSelecionada = it
                                        rota = Rota.RESULTADO_CONVERSA
                                    },
                                    onVoltar = voltarInicio,
                                    onSecundaria = {
                                        rota =
                                            Rota.AJUSTES
                                    },
                                    treinadorIa = Dependencias.treinadorConversa,
                                    velocidadeLeituraInicial = configApp.velocidadeLeitura,
                                    onAlterarVelocidadeLeitura = { novaVelocidade ->
                                        val normalizada = normalizarVelocidadeLeitura(novaVelocidade)
                                        scope.launch {
                                            try {
                                                Dependencias.repositorioConfig.atualizar {
                                                    it.copy(velocidadeLeitura = normalizada)
                                                }
                                            } catch (e: CancellationException) {
                                                throw e
                                            } catch (e: Exception) {
                                                RegistroFalhas.registrar("salvar velocidade de leitura", e)
                                            }
                                        }
                                    },
                                )
                            } else {
                                rota = Rota.INICIO
                            }
                        }
                        Rota.RESULTADO_CONVERSA -> {
                            val c = casoSelecionado
                            val s = conversaSelecionada
                            if (c !=
                                null &&
                                s != null &&
                                sessaoConversaPertenceAoCaso(c.id, s)
                            ) {
                                TelaResultadoConversa(
                                    caso = c,
                                    inicial = s,
                                    avaliador = Dependencias.avaliadorConversa,
                                    arquivo = Dependencias.arquivoConversas,
                                    onSessao = {
                                        conversaSelecionada = it
                                    },
                                    onReplay = {
                                        mensagemFocoReplay = null
                                        conversaSelecionada = it
                                        rota = Rota.REPLAY
                                    },
                                    onVoltar = voltarInicio,
                                    aposAvaliar = { Dependencias.progresso.aposConversa(it) },
                                    onSecundaria = {
                                        rota = Rota.AJUSTES
                                    },
                                    onReplayEmMensagem = { atual, mensagemId ->
                                        mensagemFocoReplay = mensagemId
                                        conversaSelecionada = atual
                                        rota = Rota.REPLAY
                                    },
                                )
                            } else {
                                rota = Rota.INICIO
                            }
                        }
                        Rota.REPLAY ->
                            conversaSelecionada?.let { atual ->
                                TelaReplay(
                                    sessao = atual,
                                    onRepetir = { nova ->
                                        scope.launch {
                                            Dependencias.arquivoConversas.salvar(nova)
                                            mensagemFocoReplay = null
                                            conversaSelecionada = nova
                                            rota =
                                                if (nova.persona ==
                                                    null
                                                ) {
                                                    Rota.PERSONA
                                                } else {
                                                    Rota.CONVERSA
                                                }
                                        }
                                    },
                                    mensagemDestacadaId = mensagemFocoReplay,
                                ) {
                                    mensagemFocoReplay = null
                                    rota = Rota.RESULTADO_CONVERSA
                                }
                            }
                                ?: run { rota = Rota.INICIO }
                        Rota.INICIO -> {
                            TelaInicio(
                                progresso = Dependencias.progresso,
                                avisoRestauracao = avisoRestauracao,
                                onDispensarAvisoRestauracao = { avisoRestauracao = null },
                                erroAcao = erroAcaoCaso,
                                onDispensarErroAcao = { erroAcaoCaso = null },
                                onResumoCarregado = { resumo, rec ->
                                    revisoesPendentes = resumo.revisoesPendentes
                                    recomendacao = rec
                                },
                                onAbrirTreino = { rota = Rota.TREINO },
                                onAbrirExerciciosRapidos = {
                                    navegacao.empilharRetorno(Rota.INICIO)
                                    rota = Rota.EXERCICIOS_RAPIDOS
                                },
                                onAbrirCaso = {
                                    navegacao.empilharRetorno(Rota.INICIO)
                                    casoSelecionado = it
                                    rota = Rota.DOSSIÊ
                                },
                                onConversar = { abrirConversa(it) },
                                onNovoCaso = abrirNovoCaso,
                                onAbrirRevisoes = { rota = Rota.REVISOES },
                                onAbrirCasosReferencia = { rota = Rota.CASOS_REFERENCIA },
                                onAbrirProgresso = { rota = Rota.PROGRESSO },
                                conectada = conectada,
                                onAbrirConta = { abrirContaManual(Rota.INICIO) },
                            )
                        }
                    }
                }
            }
        }
        DialogoContaNecessaria(
            acao = dialogoContaPendente,
            aoContinuarOffline = { dialogoContaPendente = null },
            aoConectar = { pendente ->
                dialogoContaPendente = null
                navegacao.definirAcaoIaPendente(pendente.paraSalva())
                navegacao.definirRotaAnteriorConta(rota)
                navegacao.empilharRetorno(rota)
                rota = Rota.CONTA
            },
        )
        if (mostrarAviso && acaoAvisoPendente != null) {
            DialogoAvisoCota(
                texto = avisoInicial.orEmpty(),
                acao = acaoAvisoPendente,
                aoDispensar = {
                    mostrarAviso = false
                    acaoAvisoPendente = null
                },
                aoConfirmar = { pendente ->
                    if (!iniciandoAcaoDossie) {
                        // O estado é limpo antes de iniciar trabalho assíncrono: um segundo toque não repete a ação.
                        acaoAvisoPendente = null
                        mostrarAviso = false
                        iniciandoAcaoDossie = true
                        erroAcaoCaso = null
                        scope.launch {
                            try {
                                val caso =
                                    Dependencias.arquivoCasos.buscar(pendente.casoId)
                                        ?: return@launch
                                when (pendente.modo) {
                                    ModoInicioAviso.ANALISE ->
                                        iniciarAnalise(caso, {
                                            sessaoSelecionada =
                                                it
                                            rota = Rota.ANALISE
                                        }, Dependencias.arquivoSessoes)
                                    ModoInicioAviso.CONVERSA ->
                                        iniciarConversa(
                                            caso,
                                            Dependencias.arquivoConversas,
                                        ) {
                                            conversaSelecionada =
                                                it
                                            rota = Rota.PERSONA
                                        }
                                }
                            } catch (cancelamento: CancellationException) {
                                throw cancelamento
                            } catch (erro: Exception) {
                                RegistroFalhas.registrar("iniciar sessão do dossiê", erro)
                                erroAcaoCaso = "Não foi possível iniciar a sessão. Tente novamente."
                            } finally {
                                iniciandoAcaoDossie = false
                            }
                        }
                    }
                },
            )
        }
    }
}

internal fun casoDestaqueInicio(resumo: ResumoInicio): Caso? = resumo.casoDoDia ?: resumo.casos.firstOrNull()

internal fun rotuloEntradaRevisoes(resumo: ResumoInicio): String? =
    when {
        resumo.revisoesPendentes > 0 -> "Revisões pendentes (${resumo.revisoesPendentes})"
        resumo.revisoesProximas > 0 -> "Revisões · ${resumo.revisoesProximas} próximas"
        resumo.revisoesSuspensas > 0 -> "Revisões · ${resumo.revisoesSuspensas} suspensas"
        else -> null
    }

@Composable
private fun CartaoBannerOffline(onAbrirConta: () -> Unit) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors =
            CardDefaults.cardColors(
                containerColor = MaterialTheme.colorScheme.primaryContainer,
            ),
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Row(
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalAlignment = Alignment.Top,
            ) {
                Icon(
                    imageVector = IconesContraprova.ModoOffline,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onPrimaryContainer,
                )
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(
                        "Modo offline",
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                        modifier = Modifier.semantics { heading() },
                    )
                    Text(
                        "Conecte uma conta para gerar novos casos e conversar com clientes",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.End,
            ) {
                FilledTonalButton(onClick = onAbrirConta) {
                    Text("Conectar conta de IA")
                }
            }
        }
    }
}

@Composable
internal fun TelaInicio(
    progresso: ServicoProgresso,
    avisoRestauracao: String? = null,
    onDispensarAvisoRestauracao: () -> Unit = {},
    erroAcao: String? = null,
    onDispensarErroAcao: () -> Unit = {},
    onResumoCarregado: (ResumoInicio, RecomendacaoDia) -> Unit = { _, _ -> },
    onAbrirTreino: () -> Unit = {},
    onAbrirExerciciosRapidos: () -> Unit = {},
    onAbrirCaso: (Caso) -> Unit = {},
    onConversar: (Caso) -> Unit = {},
    onNovoCaso: () -> Unit = {},
    onAbrirRevisoes: () -> Unit = {},
    onAbrirCasosReferencia: () -> Unit = {},
    onAbrirProgresso: () -> Unit = {},
    conectada: Boolean = true,
    onAbrirConta: () -> Unit = {},
) {
    var estadoTela by remember {
        mutableStateOf<EstadoTela<Pair<ResumoInicio, RecomendacaoDia>>>(EstadoTela.Carregando)
    }
    var tentativa by remember { mutableStateOf(0) }

    androidx.compose.runtime.LaunchedEffect(tentativa) {
        estadoTela = EstadoTela.Carregando
        estadoTela =
            executarEstadoTela("Não foi possível carregar o resumo inicial.") {
                val resumo = progresso.resumoInicio()
                val recomendacaoCalculada =
                    try {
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
                onResumoCarregado(resumo, recomendacaoCalculada)
                resumo to recomendacaoCalculada
            }
    }

    Column(
        Modifier
            .fillMaxSize()
            .safeDrawingPadding()
            .verticalScroll(rememberScrollState())
            .padding(24.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Text(
            "Início",
            style = MaterialTheme.typography.headlineMedium,
            modifier =
                Modifier.semantics {
                    heading()
                },
        )
        avisoRestauracao?.let { aviso ->
            PainelErroLocal(
                titulo = "Não foi possível restaurar a sessão",
                mensagem = aviso,
                onDispensar = onDispensarAvisoRestauracao,
            )
        }
        erroAcao?.let { mensagem ->
            PainelErroLocal(
                titulo = "Não foi possível abrir a sessão",
                mensagem = mensagem,
                onDispensar = onDispensarErroAcao,
            )
        }
        when (val atual = estadoTela) {
            is EstadoTela.Carregando -> {
                EstadoCarregamento(
                    "Carregando seu resumo…",
                    Modifier.fillMaxWidth().padding(vertical = 32.dp),
                )
            }
            is EstadoTela.Erro -> {
                PainelErroLocal(
                    titulo = atual.titulo,
                    mensagem = atual.mensagem,
                    onTentarDeNovo = { tentativa++ },
                )
            }
            is EstadoTela.Sucesso -> {
                val (resumo, recomendacao) = atual.dados
                val metricas = resumo.metricas
                val recentes = resumo.casos
                val casoDestaque = casoDestaqueInicio(resumo)
                val inicioOfflineVazio = !conectada && recentes.isEmpty()
                if (!conectada) {
                    CartaoBannerOffline(onAbrirConta = onAbrirConta)
                }
                Text(
                    "${textoMetaSemanal(
                        metricas.sessoesNaSemana,
                        metricas.metaSemanal,
                    )} nesta semana",
                    style = MaterialTheme.typography.titleLarge,
                )
                ResumoSequenciaInicio(
                    sequencia = metricas.sequencia,
                    onAbrirProgresso = onAbrirProgresso,
                )
                if (inicioOfflineVazio) {
                    Card(Modifier.fillMaxWidth()) {
                        Column(
                            Modifier.padding(20.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            Text(
                                "Pratique offline antes de conectar",
                                style = MaterialTheme.typography.titleLarge,
                                modifier = Modifier.semantics { heading() },
                            )
                            Text(
                                "Explore 12 casos de referência com dossiê completo ou faça exercícios rápidos de 5 minutos sem precisar conectar ChatGPT ou chave de API.",
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            Button(
                                onClick = onAbrirCasosReferencia,
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                Text("Explorar 12 casos de referência")
                            }
                            OutlinedButton(
                                onClick = onAbrirExerciciosRapidos,
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                Text("Fazer exercício de 5 minutos")
                            }
                        }
                    }
                    rotuloEntradaRevisoes(resumo)?.let { rotuloRevisoes ->
                        TextButton(
                            onClick = onAbrirRevisoes,
                            modifier = Modifier.heightIn(min = 48.dp),
                        ) {
                            Text(rotuloRevisoes)
                        }
                    }
                } else {
                    CartaoTreinoDeHoje(
                        recomendacao,
                        onAbrir = onAbrirTreino,
                        onRapidos = onAbrirExerciciosRapidos,
                    )
                    Button(onClick = onNovoCaso, modifier = Modifier.fillMaxWidth()) {
                        Text("Novo caso")
                    }
                    rotuloEntradaRevisoes(resumo)?.let { rotuloRevisoes ->
                        TextButton(
                            onClick = onAbrirRevisoes,
                            modifier = Modifier.heightIn(min = 48.dp),
                        ) {
                            Text(rotuloRevisoes)
                        }
                    }
                    Text(
                        "Casos recentes",
                        style = MaterialTheme.typography.titleLarge,
                        modifier = Modifier.semantics { heading() },
                    )
                    if (casoDestaque == null) {
                        Text(
                            "Seus casos gerados aparecerão aqui.",
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    } else {
                        Card(Modifier.fillMaxWidth()) {
                            Column(
                                Modifier.padding(20.dp),
                                verticalArrangement = Arrangement.spacedBy(12.dp),
                            ) {
                                Text(
                                    "${casoDestaque.empresa.nomeFantasia} · ${casoDestaque.empresa.setor}",
                                    style = MaterialTheme.typography.titleMedium,
                                )
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    Button(onClick = { onAbrirCaso(casoDestaque) }) {
                                        Text("Abrir caso")
                                    }
                                    OutlinedButton(onClick = { onConversar(casoDestaque) }) {
                                        Text("Conversar")
                                    }
                                }
                            }
                        }
                        recentes
                            .filter { it.id != casoDestaque.id }
                            .forEach { caso ->
                                TextButton(onClick = { onAbrirCaso(caso) }) {
                                    Text("${caso.empresa.nomeFantasia} · ${caso.empresa.setor}")
                                }
                            }
                    }
                    OutlinedButton(
                        onClick = onAbrirCasosReferencia,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Text("Casos de referência")
                    }
                }
            }
        }
    }
}

private val ROTAS_COM_BARRA_INFERIOR = setOf(Rota.INICIO, Rota.CASOS, Rota.PROGRESSO, Rota.AJUSTES)

@Composable
internal fun ConteinerPrincipalApp(
    rotaAtual: Rota,
    aoSelecionarRota: (Rota) -> Unit,
    conteudo: @Composable () -> Unit,
) {
    Scaffold(
        modifier = Modifier.fillMaxSize(),
        bottomBar = {
            if (rotaAtual in ROTAS_COM_BARRA_INFERIOR) {
                BarraNavegacaoPrincipal(rotaAtual = rotaAtual, aoSelecionar = aoSelecionarRota)
            }
        },
        contentWindowInsets = WindowInsets.safeDrawing.exclude(WindowInsets.ime),
    ) { innerPadding ->
        Box(
            modifier =
                Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
                    .consumeWindowInsets(innerPadding),
        ) {
            conteudo()
        }
    }
}

@Composable
internal fun BarraNavegacaoPrincipal(
    rotaAtual: Rota,
    aoSelecionar: (Rota) -> Unit,
) {
    val abas =
        listOf(
            Triple(Rota.INICIO, "Início", IconesContraprova.Inicio),
            Triple(Rota.CASOS, "Casos", IconesContraprova.Casos),
            Triple(Rota.PROGRESSO, "Progresso", IconesContraprova.Progresso),
            Triple(Rota.AJUSTES, "Ajustes", IconesContraprova.Ajustes),
        )
    NavigationBar {
        abas.forEach { (destino, rotulo, icone) ->
            NavigationBarItem(
                selected = rotaAtual == destino,
                onClick = { aoSelecionar(destino) },
                icon = { Icon(imageVector = icone, contentDescription = null) },
                label = { Text(rotulo) },
            )
        }
    }
}

private suspend fun iniciarAnalise(
    caso: Caso,
    aoIniciar: (SessaoAnalise) -> Unit,
    arquivo: contraprova.analise.ArquivoSessoes,
) {
    val sessao =
        novaSessaoAnalise(
            caso.id,
            Dependencias.repositorioConfig.carregar(),
            System.currentTimeMillis(),
        ) {
            UUID.randomUUID().toString()
        }
    arquivo.salvar(sessao)
    aoIniciar(sessao)
}

private suspend fun iniciarConversa(
    caso: Caso,
    arquivo: ArquivoConversas,
    aoIniciar: (SessaoConversa) -> Unit,
) {
    val sessao =
        novaSessaoConversa(
            caso.id,
            Dependencias.repositorioConfig.carregar(),
            System.currentTimeMillis(),
        ) {
            UUID.randomUUID().toString()
        }
    arquivo.salvar(sessao)
    aoIniciar(sessao)
}

internal fun sessaoConversaPertenceAoCaso(
    casoId: String,
    sessao: SessaoConversa,
): Boolean = sessao.casoId == casoId

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun ResumoSequenciaInicio(
    sequencia: ResumoSequencia,
    onAbrirProgresso: () -> Unit = {},
    modifier: Modifier = Modifier,
) {
    val cores = LocalCoresContraprova.current
    val textoDias = textoDiasSeguidos(sequencia.diasConsecutivos)
    val textoProtecao =
        when {
            sequencia.protecaoUsadaNaSemana -> "Proteção usada"
            sequencia.protecaoPendenteHoje -> "Proteção pendente"
            else -> "Proteção disponível"
        }
    val descricaoCompleta =
        when {
            sequencia.protecaoUsadaNaSemana ->
                "Sequência atual: $textoDias. Proteção semanal usada nesta semana."
            sequencia.protecaoPendenteHoje ->
                "Sequência atual: $textoDias. Pratique hoje para ativar a proteção semanal."
            else ->
                "Sequência atual: $textoDias. Proteção semanal disponível."
        }
    val destaqueAviso = sequencia.protecaoUsadaNaSemana || sequencia.protecaoPendenteHoje
    val fundoProtecao =
        if (destaqueAviso) {
            cores.warningContainer
        } else {
            cores.successContainer
        }
    val bordaProtecao =
        if (destaqueAviso) {
            cores.warning.copy(alpha = 0.6f)
        } else {
            cores.success.copy(alpha = 0.4f)
        }
    val corTextoProtecao =
        if (destaqueAviso) {
            cores.onWarningContainer
        } else {
            cores.onSuccessContainer
        }

    Row(
        modifier =
            modifier
                .fillMaxWidth()
                .heightIn(min = 48.dp)
                .clip(RoundedCornerShape(Raios.sm))
                .clickable(
                    role = Role.Button,
                    onClickLabel = "Abrir progresso",
                    onClick = onAbrirProgresso,
                ).padding(vertical = 4.dp)
                .semantics(mergeDescendants = true) {
                    contentDescription = descricaoCompleta
                },
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        FlowRow(
            modifier = Modifier.weight(1f),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Row(
                modifier =
                    Modifier
                        .clip(RoundedCornerShape(Raios.sm))
                        .background(MaterialTheme.colorScheme.surfaceVariant)
                        .padding(horizontal = 10.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Icon(
                    imageVector = IconesContraprova.Chama,
                    contentDescription = null,
                    tint =
                        if (sequencia.diasConsecutivos > 0) {
                            cores.success
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        },
                    modifier = Modifier.size(16.dp),
                )
                Text(
                    text = textoDias,
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurface,
                )
            }
            Row(
                modifier =
                    Modifier
                        .clip(RoundedCornerShape(Raios.sm))
                        .background(fundoProtecao)
                        .border(BorderStroke(1.dp, bordaProtecao), RoundedCornerShape(Raios.sm))
                        .padding(horizontal = 10.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Icon(
                    imageVector = IconesContraprova.Escudo,
                    contentDescription = null,
                    tint = corTextoProtecao,
                    modifier = Modifier.size(16.dp),
                )
                Text(
                    text = textoProtecao,
                    style = MaterialTheme.typography.labelMedium,
                    color = corTextoProtecao,
                )
            }
        }
        Icon(
            imageVector = IconesContraprova.SetaDireita,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.size(18.dp),
        )
    }
}
