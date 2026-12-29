package contraprova.conversa

import android.Manifest
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.media.AudioManager
import android.os.SystemClock
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.createSavedStateHandle
import androidx.lifecycle.viewmodel.CreationExtras
import androidx.lifecycle.viewmodel.compose.viewModel
import contraprova.caso.Caso
import contraprova.dados.VELOCIDADE_LEITURA_PADRAO
import contraprova.dados.normalizarVelocidadeLeitura
import contraprova.dados.proximaVelocidadeLeitura
import contraprova.progresso.RegistrarTempoAtivo
import contraprova.ui.IconesContraprova
import contraprova.ui.PainelErroIa
import contraprova.ui.Raios
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TelaConversa(
    caso: Caso,
    inicial: SessaoConversa,
    cliente: ClienteVirtual,
    arquivo: ArquivoConversas,
    onSessao: (SessaoConversa) -> Unit,
    onAvaliar: (SessaoConversa) -> Unit,
    onVoltar: () -> Unit,
    onSecundaria: (() -> Unit)? = null,
    treinadorIa: TreinadorConversa? = null,
    reconhecedorVoz: ReconhecedorVoz? = null,
    leitorVoz: LeitorVoz? = null,
    consentimentoVozInicial: Boolean? = null,
    permissaoAudioInicial: Boolean? = null,
    velocidadeLeituraInicial: Float = VELOCIDADE_LEITURA_PADRAO,
    onAlterarVelocidadeLeitura: (Float) -> Unit = {},
    duracaoContagemEnvioMs: Long = DURACAO_CONTAGEM_ENVIO_MS,
    atrasoReaberturaMicrofoneMs: Long = ATRASO_REABERTURA_MICROFONE_MS,
) {
    val fabrica =
        remember(caso, inicial.id, cliente, arquivo, treinadorIa) {
            object : ViewModelProvider.Factory {
                @Suppress("UNCHECKED_CAST")
                override fun <T : ViewModel> create(
                    modelClass: Class<T>,
                    extras: CreationExtras,
                ): T =
                    ConversaViewModel(
                        caso,
                        inicial,
                        cliente,
                        arquivo,
                        treinadorIa = treinadorIa,
                        salvo = extras.createSavedStateHandle(),
                    ) as T
            }
        }
    val modelo = viewModel<ConversaViewModel>(key = "conversa-${inicial.id}", factory = fabrica)
    // O ViewModel sobrevive à recriação; o callback da tela não: registra ao entrar e solta ao sair.
    DisposableEffect(modelo, onSessao) {
        modelo.definirAoSessao(onSessao)
        onDispose { modelo.definirAoSessao(null) }
    }
    val estado by modelo.estado.collectAsState()
    val estadoLista = rememberLazyListState()
    val focoCompositor = remember { FocusRequester() }
    val contexto = LocalContext.current
    val reconhecedor =
        remember(reconhecedorVoz, contexto) {
            reconhecedorVoz ?: ReconhecedorVozAndroid(contexto)
        }
    val leitor =
        remember(leitorVoz, contexto) {
            leitorVoz ?: LeitorVozAndroid(contexto)
        }
    DisposableEffect(reconhecedor, leitor) {
        onDispose {
            reconhecedor.liberar()
            leitor.liberar()
        }
    }

    var mostrarContexto by rememberSaveable(inicial.id) { mutableStateOf(false) }
    var abaContextoNome by rememberSaveable(inicial.id) {
        mutableStateOf(AbaContextoConversa.DOSSIE.name)
    }
    var fatoSelecionadoId by rememberSaveable(inicial.id) { mutableStateOf<String?>(null) }
    var gravandoVoz by remember(inicial.id) { mutableStateOf(false) }
    var ditadoPendente by remember(inicial.id) { mutableStateOf(false) }
    // Cada interrupção do ditado muda a geração; resultado de uma geração antiga é descartado.
    var geracaoDitado by remember(inicial.id) { mutableIntStateOf(0) }
    var rascunhoAntesDitado by remember(inicial.id) { mutableStateOf("") }
    var medidorRitmo by remember(inicial.id) { mutableStateOf<MedidorRitmo?>(null) }
    var mostrarConsentimentoVoz by remember(inicial.id) { mutableStateOf(false) }
    var consentimentoCarregado by remember(inicial.id, consentimentoVozInicial) {
        mutableStateOf(consentimentoVozInicial != null)
    }
    var consentimentoVozDado by remember(inicial.id, consentimentoVozInicial) {
        mutableStateOf(consentimentoVozInicial ?: false)
    }
    var disponibilidadeCarregada by remember(reconhecedor) {
        mutableStateOf(reconhecedor !is ReconhecedorVozAndroid)
    }
    var ditadoDisponivel by remember(reconhecedor) {
        mutableStateOf(if (reconhecedor is ReconhecedorVozAndroid) true else reconhecedor.disponivel)
    }
    var reconhecimentoLocalDisponivel by remember(reconhecedor) {
        mutableStateOf(
            if (reconhecedor is ReconhecedorVozAndroid) false else reconhecedor.reconhecimentoLocalDisponivel,
        )
    }
    var confirmarAvaliacao by rememberSaveable(inicial.id) { mutableStateOf(false) }
    var confirmarReenvioEdicao by rememberSaveable(inicial.id) { mutableStateOf(false) }
    var avisoVoz by remember(inicial.id) { mutableStateOf<String?>(null) }
    var mensagemLendoId by remember(inicial.id) { mutableStateOf<String?>(null) }
    var leituraAutomatica by rememberSaveable(inicial.id) { mutableStateOf(false) }
    var velocidadeLeitura by remember(inicial.id, velocidadeLeituraInicial) {
        mutableFloatStateOf(normalizarVelocidadeLeitura(velocidadeLeituraInicial))
    }
    var ultimaMensagemLidaAutoId by remember(inicial.id) {
        mutableStateOf(inicial.mensagens.lastOrNull()?.id)
    }
    var modoMaosLivres by remember(inicial.id) { mutableStateOf(false) }
    var estadoMaosLivres by remember(inicial.id) { mutableStateOf(EstadoMaosLivres.PAUSADO) }
    var ativarMaosLivresAposPermissao by remember(inicial.id) { mutableStateOf(false) }
    var restanteContagemMs by remember(inicial.id, duracaoContagemEnvioMs) {
        mutableLongStateOf(duracaoContagemEnvioMs)
    }
    var geracaoContagem by remember(inicial.id) { mutableIntStateOf(0) }
    var rearmarDitadoToken by remember(inicial.id) { mutableIntStateOf(0) }

    LaunchedEffect(inicial.id, contexto, consentimentoVozInicial, reconhecedor) {
        if (consentimentoVozInicial == null) {
            val registrado = withContext(Dispatchers.IO) { consentimentoDitadoRegistrado(contexto) }
            consentimentoVozDado = registrado
            consentimentoCarregado = true
        }
        if (reconhecedor is ReconhecedorVozAndroid) {
            val (disponivel, local) = withContext(Dispatchers.IO) { reconhecedor.verificarDisponibilidade() }
            ditadoDisponivel = disponivel
            reconhecimentoLocalDisponivel = local
            disponibilidadeCarregada = true
        }
    }

    val fatosRevelados =
        remember(caso.fatosOcultos, estado.sessao.fatosRevelados) {
            resolverFatosRevelados(caso, estado.sessao.fatosRevelados)
        }
    val fatoSelecionado =
        remember(fatosRevelados, fatoSelecionadoId) {
            fatosRevelados.find { it.id == fatoSelecionadoId }
        }
    val fechado = estado.sessao.encerramento != null || falasDoGerente(estado.sessao) >= cliente.limiteFalas
    val infoEdicao =
        remember(estado.sessao, estado.editandoMensagemId) {
            estado.editandoMensagemId?.let { id -> contextoEdicaoMensagem(estado.sessao, id) }
        }
    val emEdicao = infoEdicao != null
    val mostrarCompositor = !fechado || emEdicao
    val numerosFalasGerente =
        remember(estado.sessao.mensagens) {
            var contador = 0
            buildMap {
                estado.sessao.mensagens.forEach { msg ->
                    if (msg.autor == Autor.GERENTE) {
                        contador++
                        put(msg.id, contador)
                    }
                }
            }
        }
    // Celular deitado tem pouca altura: cabeçalho e ações ficam em uma linha só para sobrar espaço para as mensagens.
    val telaBaixa = LocalConfiguration.current.screenHeightDp < 480

    // Deitado com o teclado aberto sobram uns 120 dp: ficam só o campo e Enviar, e o resto da parte de baixo rola.
    var semEspaco by remember { mutableStateOf(false) }
    val alturaMinima = with(LocalDensity.current) { 200.dp.roundToPx() }
    val rolagemEntrada = rememberScrollState()

    fun cancelarContagemEnvio() {
        geracaoContagem++
        restanteContagemMs = duracaoContagemEnvioMs
    }

    fun pararLeitura() {
        leitor.parar()
        mensagemLendoId = null
    }

    fun iniciarLeitura(
        mensagem: Mensagem,
        velocidade: Float = velocidadeLeitura,
    ) {
        avisoVoz = null
        mensagemLendoId = mensagem.id
        if (modoMaosLivres && !fechado) {
            estadoMaosLivres =
                proximoEstadoMaosLivres(
                    estadoMaosLivres,
                    EventoMaosLivres.RespostaClienteRecebida(fechado = false, iniciarLeitura = true),
                )
        }
        var houveErro = false
        leitor.falar(
            mensagemId = mensagem.id,
            texto = mensagem.texto,
            aoTerminar = {
                if (mensagemLendoId == mensagem.id) {
                    mensagemLendoId = null
                    if (modoMaosLivres) {
                        val proximo =
                            proximoEstadoMaosLivres(
                                estadoMaosLivres,
                                EventoMaosLivres.LeituraConcluida(
                                    houveErro = houveErro,
                                    fechado = fechado,
                                ),
                            )
                        if (proximo == EstadoMaosLivres.OUVINDO) {
                            rearmarDitadoToken++
                        } else {
                            estadoMaosLivres = proximo
                        }
                    }
                }
            },
            aoErro = { erro ->
                houveErro = true
                avisoVoz = erro
                if (mensagemLendoId == mensagem.id) {
                    mensagemLendoId = null
                }
                if (modoMaosLivres) {
                    estadoMaosLivres =
                        proximoEstadoMaosLivres(
                            estadoMaosLivres,
                            EventoMaosLivres.InterrupcaoExterna,
                        )
                }
            },
            velocidade = velocidade,
        )
    }

    fun lerMensagem(mensagem: Mensagem) {
        if (mensagemLendoId == mensagem.id) {
            pararLeitura()
            return
        }
        iniciarLeitura(mensagem)
    }

    fun alternarVelocidadeLeitura() {
        val novaVelocidade = proximaVelocidadeLeitura(velocidadeLeitura)
        velocidadeLeitura = novaVelocidade
        onAlterarVelocidadeLeitura(novaVelocidade)
        val mensagemAtiva = mensagemLendoId?.let { id -> estado.sessao.mensagens.find { it.id == id } }
        if (mensagemAtiva != null) {
            pararLeitura()
            iniciarLeitura(mensagemAtiva, novaVelocidade)
        }
    }

    /** Uma vez por ditado, e só com autorização; sem resultado final vale o último texto que já está no campo. */
    fun entregarRitmo(textoFinal: String? = null) {
        medidorRitmo?.encerrar(textoFinal)?.let(modelo::anexarRitmo)
        medidorRitmo = null
    }

    fun iniciarDitado() {
        pararLeitura()
        avisoVoz = null
        rascunhoAntesDitado = modelo.estado.value.texto
        gravandoVoz = true
        ditadoPendente = true
        // Cada ditado tem a sua geração: retorno atrasado do anterior não mexe no atual.
        val geracao = ++geracaoDitado
        var houveErro = false
        medidorRitmo = if (ritmoAutorizado(contexto)) MedidorRitmo(SystemClock::elapsedRealtime) else null
        reconhecedor.iniciar(
            aoParcial = { parcial ->
                if (geracao == geracaoDitado) {
                    modelo.editar(mesclarTextoDitado(rascunhoAntesDitado, parcial))
                    medidorRitmo?.parcial(parcial)
                }
            },
            aoFinal = { textoFinal ->
                if (geracao == geracaoDitado) {
                    modelo.editar(mesclarTextoDitado(rascunhoAntesDitado, textoFinal))
                    entregarRitmo(textoFinal)
                }
            },
            aoErro = { erro ->
                if (geracao == geracaoDitado) {
                    houveErro = true
                    avisoVoz = erro
                    gravandoVoz = false
                    ditadoPendente = false
                    if (modoMaosLivres) {
                        estadoMaosLivres =
                            proximoEstadoMaosLivres(
                                estadoMaosLivres,
                                EventoMaosLivres.InterrupcaoExterna,
                            )
                    }
                }
            },
            aoEncerrar = {
                if (geracao == geracaoDitado) {
                    gravandoVoz = false
                    ditadoPendente = false
                    entregarRitmo()
                    if (modoMaosLivres) {
                        val proximo =
                            proximoEstadoMaosLivres(
                                estadoMaosLivres,
                                EventoMaosLivres.DitadoEncerrado(
                                    textoAtual = modelo.estado.value.texto,
                                    houveErro = houveErro,
                                    fechado = fechado,
                                ),
                            )
                        estadoMaosLivres = proximo
                        if (proximo == EstadoMaosLivres.CONTAGEM_ENVIO) {
                            restanteContagemMs = duracaoContagemEnvioMs
                            geracaoContagem++
                        }
                    }
                }
            },
        )
    }

    fun pararDitado() {
        reconhecedor.parar()
        gravandoVoz = false
    }

    // Digitar, enviar ou sair da tela interrompe o ditado; o texto já ditado fica no campo.
    fun interromperDitado() {
        if (!gravandoVoz && !ditadoPendente && medidorRitmo == null) return
        // Cancela mesmo após "Parar": o resultado tardio do ditado recolocaria no campo a fala já enviada.
        reconhecedor.cancelar()
        gravandoVoz = false
        ditadoPendente = false
        geracaoDitado++
        // Entra antes do envio: o ritmo deste ditado tem de estar na fala que está sendo enviada.
        entregarRitmo()
    }

    fun cancelarDitado() {
        // Descarta o ritmo antes de interromper, para que a interrupção não o entregue.
        medidorRitmo = null
        interromperDitado()
        modelo.editar(rascunhoAntesDitado)
    }

    fun pausarMaosLivres(motivoAviso: String? = null) {
        cancelarContagemEnvio()
        interromperDitado()
        pararLeitura()
        estadoMaosLivres = proximoEstadoMaosLivres(estadoMaosLivres, EventoMaosLivres.Pausar)
        if (motivoAviso != null) avisoVoz = motivoAviso
    }

    fun sairParaTeclado() {
        cancelarContagemEnvio()
        interromperDitado()
        pararLeitura()
        estadoMaosLivres = proximoEstadoMaosLivres(estadoMaosLivres, EventoMaosLivres.Pausar)
        modoMaosLivres = false
    }

    fun editarContagemMaosLivres() {
        cancelarContagemEnvio()
        interromperDitado()
        estadoMaosLivres = proximoEstadoMaosLivres(estadoMaosLivres, EventoMaosLivres.EditarContagem)
        modoMaosLivres = false
    }

    fun cancelarContagemMaosLivres() {
        cancelarContagemEnvio()
        medidorRitmo = null
        interromperDitado()
        modelo.editar(rascunhoAntesDitado)
        estadoMaosLivres = proximoEstadoMaosLivres(estadoMaosLivres, EventoMaosLivres.CancelarContagem)
    }

    fun retomarMaosLivres() {
        if (fechado) return
        avisoVoz = null
        cancelarContagemEnvio()
        estadoMaosLivres = proximoEstadoMaosLivres(estadoMaosLivres, EventoMaosLivres.Retomar)
        iniciarDitado()
    }

    fun interromperEFalar() {
        if (fechado) return
        avisoVoz = null
        cancelarContagemEnvio()
        pararLeitura()
        estadoMaosLivres = proximoEstadoMaosLivres(estadoMaosLivres, EventoMaosLivres.InterromperEFalar)
        iniciarDitado()
    }

    fun iniciarMaosLivresAutorizado() {
        ativarMaosLivresAposPermissao = false
        if (fechado || emEdicao) return
        modoMaosLivres = true
        if (leitor.disponivel) {
            leituraAutomatica = true
        }
        val proximo =
            proximoEstadoMaosLivres(
                estadoMaosLivres,
                EventoMaosLivres.Ativar(
                    carregando = modelo.estado.value.carregando,
                    lendo = mensagemLendoId != null,
                    fechado = fechado,
                ),
            )
        estadoMaosLivres = proximo
        if (proximo == EstadoMaosLivres.OUVINDO) {
            iniciarDitado()
        }
    }

    val solicitarPermissaoAudio =
        rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { concedida ->
            if (concedida) {
                if (ativarMaosLivresAposPermissao) {
                    iniciarMaosLivresAutorizado()
                } else {
                    iniciarDitado()
                }
            } else {
                ativarMaosLivresAposPermissao = false
                avisoVoz = "Permissão de microfone negada. Continue digitando."
            }
        }

    fun iniciarComPermissao() {
        val temPermissao =
            permissaoAudioInicial
                ?: (
                    ContextCompat.checkSelfPermission(
                        contexto,
                        Manifest.permission.RECORD_AUDIO,
                    ) == PackageManager.PERMISSION_GRANTED
                )
        if (temPermissao) {
            if (ativarMaosLivresAposPermissao) {
                iniciarMaosLivresAutorizado()
            } else {
                iniciarDitado()
            }
        } else {
            solicitarPermissaoAudio.launch(Manifest.permission.RECORD_AUDIO)
        }
    }

    fun verificarDisponibilidadeEConsentimentoParaVoz(paraMaosLivres: Boolean): Boolean {
        if (!disponibilidadeCarregada && reconhecedor is ReconhecedorVozAndroid) {
            val (disponivel, local) = reconhecedor.verificarDisponibilidade()
            ditadoDisponivel = disponivel
            reconhecimentoLocalDisponivel = local
            disponibilidadeCarregada = true
        }
        if (!ditadoDisponivel) {
            ativarMaosLivresAposPermissao = false
            avisoVoz = "Reconhecimento de voz indisponível neste aparelho. Continue digitando."
            return false
        }
        if (!consentimentoCarregado && consentimentoVozInicial == null) {
            consentimentoVozDado = consentimentoDitadoRegistrado(contexto)
            consentimentoCarregado = true
        }
        ativarMaosLivresAposPermissao = paraMaosLivres
        if (!consentimentoVozDado) {
            mostrarConsentimentoVoz = true
            return false
        }
        return true
    }

    fun tocarMicrofone() {
        if (gravandoVoz) {
            pararDitado()
            return
        }
        if (verificarDisponibilidadeEConsentimentoParaVoz(paraMaosLivres = false)) {
            iniciarComPermissao()
        }
    }

    fun alternarModoMaosLivres() {
        if (modoMaosLivres) {
            sairParaTeclado()
            return
        }
        if (fechado || emEdicao) return
        if (verificarDisponibilidadeEConsentimentoParaVoz(paraMaosLivres = true)) {
            iniciarComPermissao()
        }
    }

    fun enviarMensagem() {
        cancelarContagemEnvio()
        interromperDitado()
        geracaoDitado++
        pararLeitura()
        modelo.enviar()
    }

    fun iniciarEdicaoMensagem(mensagemId: String) {
        if (modoMaosLivres) sairParaTeclado()
        interromperDitado()
        pararLeitura()
        confirmarReenvioEdicao = false
        modelo.iniciarEdicao(mensagemId)
    }

    fun cancelarEdicaoMensagem() {
        interromperDitado()
        confirmarReenvioEdicao = false
        modelo.cancelarEdicao()
    }

    fun acionarEnvioOuReenvio() {
        val contextoEdicao = infoEdicao
        if (contextoEdicao != null && contextoEdicao.turnosSeguintesDescartados > 0) {
            interromperDitado()
            confirmarReenvioEdicao = true
        } else {
            enviarMensagem()
        }
    }

    fun cancelarTurno() {
        pararLeitura()
        if (modoMaosLivres) {
            estadoMaosLivres = proximoEstadoMaosLivres(estadoMaosLivres, EventoMaosLivres.Pausar)
        }
        modelo.cancelar()
    }

    val voltarOuCancelar: () -> Unit = {
        when {
            modoMaosLivres && estadoMaosLivres != EstadoMaosLivres.PAUSADO -> {
                if (estado.carregando) {
                    cancelarTurno()
                } else {
                    pausarMaosLivres()
                }
            }
            gravandoVoz -> {
                interromperDitado()
                pararLeitura()
            }
            estado.carregando -> {
                pararLeitura()
                modelo.cancelar()
            }
            emEdicao -> {
                cancelarEdicaoMensagem()
            }
            else -> {
                if (modoMaosLivres) sairParaTeclado()
                interromperDitado()
                pararLeitura()
                onVoltar()
            }
        }
    }

    RegistrarTempoAtivo(inicial.id)
    BackHandler(onBack = voltarOuCancelar)
    // Em segundo plano, microfone e leitura param; o texto já ditado continua no campo.
    LifecycleEventEffect(Lifecycle.Event.ON_STOP) {
        if (modoMaosLivres) {
            pausarMaosLivres()
        } else {
            interromperDitado()
            pararLeitura()
        }
    }

    DisposableEffect(modoMaosLivres, contexto) {
        if (!modoMaosLivres) {
            onDispose { }
        } else {
            val receptor =
                object : BroadcastReceiver() {
                    override fun onReceive(
                        context: Context?,
                        intent: Intent?,
                    ) {
                        if (intent?.action == AudioManager.ACTION_AUDIO_BECOMING_NOISY && modoMaosLivres) {
                            pausarMaosLivres("Fone desconectado. Modo mãos livres pausado.")
                        }
                    }
                }
            val registrado =
                runCatching {
                    ContextCompat.registerReceiver(
                        contexto.applicationContext,
                        receptor,
                        IntentFilter(AudioManager.ACTION_AUDIO_BECOMING_NOISY),
                        ContextCompat.RECEIVER_NOT_EXPORTED,
                    )
                    true
                }.getOrDefault(false)
            onDispose {
                if (registrado) {
                    runCatching { contexto.applicationContext.unregisterReceiver(receptor) }
                }
            }
        }
    }

    LaunchedEffect(modoMaosLivres, estadoMaosLivres, geracaoContagem) {
        if (!modoMaosLivres || estadoMaosLivres != EstadoMaosLivres.CONTAGEM_ENVIO) return@LaunchedEffect
        var restante = duracaoContagemEnvioMs
        restanteContagemMs = restante
        while (restante > 0L) {
            val passo = minOf(PASSO_CONTAGEM_ENVIO_MS, restante)
            delay(passo)
            restante -= passo
            restanteContagemMs = restante
        }
        val atual = modelo.estado.value
        val sessaoFechada = atual.sessao.encerramento != null || falasDoGerente(atual.sessao) >= cliente.limiteFalas
        if (
            modoMaosLivres &&
            estadoMaosLivres == EstadoMaosLivres.CONTAGEM_ENVIO &&
            !sessaoFechada &&
            !atual.carregando &&
            atual.texto.isNotBlank()
        ) {
            estadoMaosLivres = proximoEstadoMaosLivres(estadoMaosLivres, EventoMaosLivres.ContagemConcluida)
            enviarMensagem()
        }
    }

    LaunchedEffect(rearmarDitadoToken) {
        if (rearmarDitadoToken == 0) return@LaunchedEffect
        delay(atrasoReaberturaMicrofoneMs)
        if (
            modoMaosLivres &&
            estadoMaosLivres == EstadoMaosLivres.CLIENTE_FALANDO &&
            !fechado &&
            !modelo.estado.value.carregando &&
            mensagemLendoId == null
        ) {
            estadoMaosLivres = EstadoMaosLivres.OUVINDO
            iniciarDitado()
        }
    }

    LaunchedEffect(fechado) {
        if (fechado && modoMaosLivres) {
            cancelarContagemEnvio()
            interromperDitado()
            estadoMaosLivres = proximoEstadoMaosLivres(estadoMaosLivres, EventoMaosLivres.SessaoFechada)
            modoMaosLivres = false
        }
    }

    LaunchedEffect(estado.carregando, estado.erro, mensagemLendoId, modoMaosLivres) {
        if (!modoMaosLivres) return@LaunchedEffect
        if (estado.carregando) {
            if (estadoMaosLivres != EstadoMaosLivres.CLIENTE_PENSANDO) {
                estadoMaosLivres = EstadoMaosLivres.CLIENTE_PENSANDO
            }
        } else if (estadoMaosLivres == EstadoMaosLivres.CLIENTE_PENSANDO) {
            if (estado.erro != null) {
                estadoMaosLivres = proximoEstadoMaosLivres(estadoMaosLivres, EventoMaosLivres.ErroRespostaCliente)
            } else if (mensagemLendoId == null && (!leituraAutomatica || !leitor.disponivel)) {
                estadoMaosLivres =
                    proximoEstadoMaosLivres(
                        estadoMaosLivres,
                        EventoMaosLivres.RespostaClienteRecebida(fechado = fechado, iniciarLeitura = false),
                    )
            }
        }
    }

    LaunchedEffect(estado.editandoMensagemId, mostrarCompositor) {
        if (estado.editandoMensagemId != null && mostrarCompositor && !estado.carregando) {
            focoCompositor.requestFocus()
        }
    }

    LaunchedEffect(estado.sessao.mensagens.size, estado.carregando) {
        val alvo = ultimoIndiceRolagemConversa(estado.sessao.mensagens.size) ?: return@LaunchedEffect
        estadoLista.animateScrollToItem(alvo)
    }

    LaunchedEffect(
        estado.sessao.mensagens
            .lastOrNull()
            ?.id,
        leituraAutomatica,
    ) {
        val ultima = estado.sessao.mensagens.lastOrNull() ?: return@LaunchedEffect
        if (ultima.id != ultimaMensagemLidaAutoId) {
            ultimaMensagemLidaAutoId = ultima.id
            if (leituraAutomatica && ultima.autor == Autor.CLIENTE && leitor.disponivel && !gravandoVoz) {
                lerMensagem(ultima)
            }
        }
    }

    Column(
        modifier =
            Modifier
                .fillMaxSize()
                .background(MaterialTheme.colorScheme.background)
                .safeDrawingPadding()
                .imePadding()
                .onSizeChanged { semEspaco = it.height < alturaMinima },
    ) {
        if (!semEspaco) {
            CabecalhoConversa(
                nomePersona = estado.sessao.persona?.nome ?: "Cliente",
                nomeEmpresa = caso.empresa.nomeFantasia,
                humor = estado.sessao.humor,
                falas = falasDoGerente(estado.sessao),
                limiteFalas = cliente.limiteFalas,
                emLinhaUnica = telaBaixa,
                mostrarDica = !fechado && !estado.carregando && !emEdicao,
                mostrarLeituraAutomatica = leitor.disponivel,
                leituraAutomaticaAtiva = leituraAutomatica,
                mostrarMaosLivres = !fechado && !emEdicao && ditadoDisponivel,
                maosLivresAtivo = modoMaosLivres,
                velocidadeLeitura = velocidadeLeitura,
                onVoltar = voltarOuCancelar,
                onAbrirDica = modelo::abrirDica,
                onAbrirContexto = { mostrarContexto = true },
                onAlternarLeituraAutomatica = {
                    val novoEstado = !leituraAutomatica
                    leituraAutomatica = novoEstado
                    if (!novoEstado) {
                        pararLeitura()
                        if (modoMaosLivres && estadoMaosLivres == EstadoMaosLivres.CLIENTE_FALANDO) {
                            estadoMaosLivres = proximoEstadoMaosLivres(estadoMaosLivres, EventoMaosLivres.Pausar)
                        }
                    }
                },
                onAlternarMaosLivres = ::alternarModoMaosLivres,
                onAlternarVelocidadeLeitura = ::alternarVelocidadeLeitura,
            )
        }

        if (fatosRevelados.isNotEmpty() && !semEspaco) {
            FaixaFatosRevelados(
                fatos = fatosRevelados,
                selecionadoId = fatoSelecionado?.id,
                aoTocar = { fato -> fatoSelecionadoId = if (fatoSelecionadoId == fato.id) null else fato.id },
            )
            fatoSelecionado?.let { fato ->
                CartaoFatoSelecionado(
                    fato = fato,
                    onFechar = { fatoSelecionadoId = null },
                )
            }
        }

        LazyColumn(
            state = estadoLista,
            modifier =
                Modifier
                    .weight(1f)
                    .fillMaxWidth(),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            if (estado.sessao.mensagens.isEmpty()) {
                item(key = "abertura-conversa") {
                    CartaoAberturaConversa(
                        caso = caso,
                        nomePersona = estado.sessao.persona?.nome,
                    )
                }
            } else {
                val podeEditarFalas = estado.sessao.avaliacao == null && !estado.carregando
                itemsIndexed(estado.sessao.mensagens, key = { _, it -> it.id }) { indice, mensagem ->
                    val estaEditando = infoEdicao?.mensagemId == mensagem.id && !estado.carregando
                    val esmaecida = infoEdicao != null && !estado.carregando && indice > infoEdicao.indice
                    BolhaMensagem(
                        mensagem = mensagem,
                        mostrarLeitura = leitor.disponivel && mensagem.autor == Autor.CLIENTE,
                        estaLendo = mensagemLendoId == mensagem.id,
                        velocidadeLeitura = velocidadeLeitura,
                        onAlternarLeitura = { lerMensagem(mensagem) },
                        onAlternarVelocidadeLeitura = ::alternarVelocidadeLeitura,
                        mostrarEditar = podeEditarFalas && mensagem.autor == Autor.GERENTE,
                        editando = estaEditando,
                        esmaecida = esmaecida,
                        numeroFalaGerente = numerosFalasGerente[mensagem.id],
                        onEditar = { iniciarEdicaoMensagem(mensagem.id) },
                    )
                }
            }
        }

        Column(
            modifier =
                Modifier
                    .fillMaxWidth()
                    // Invertida: começa pelo campo, que fica embaixo; avisos longos são vistos rolando para cima.
                    .then(
                        if (telaBaixa || semEspaco) Modifier.verticalScroll(rolagemEntrada, reverseScrolling = true) else Modifier,
                    ).padding(horizontal = 16.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            val botaoEnviar: @Composable (Modifier) -> Unit = { modificador ->
                Button(
                    onClick = ::acionarEnvioOuReenvio,
                    enabled =
                        podeEnviar(
                            estado.sessao,
                            cliente.limiteFalas,
                            estado.texto,
                            estado.carregando,
                            editando = emEdicao,
                        ),
                    modifier = modificador,
                ) {
                    Text(if (emEdicao) "Reenviar" else "Enviar")
                }
            }
            // Nunca avalia com resposta pendente, em edição ou no limite de falas: a avaliação espera o último turno chegar.
            val mostrarAvaliar = podeAvaliar(estado.sessao) && !estado.carregando && !emEdicao
            val botaoAvaliar: @Composable (Modifier) -> Unit = { modificador ->
                OutlinedButton(
                    onClick = {
                        cancelarContagemEnvio()
                        if (modoMaosLivres) pausarMaosLivres()
                        interromperDitado()
                        if (fechado) {
                            pararLeitura()
                            onAvaliar(estado.sessao)
                        } else {
                            confirmarAvaliacao = true
                        }
                    },
                    modifier = modificador,
                ) {
                    Text(if (fechado) "Ver avaliação" else "Encerrar e avaliar")
                }
            }
            if (semEspaco && mostrarAvaliar) botaoAvaliar(Modifier.fillMaxWidth())
            estado.erro?.let { falha ->
                PainelErroIa(falha, onTentarDeNovo = ::enviarMensagem, onSecundaria = onSecundaria)
            }
            avisoVoz?.let { mensagemAviso ->
                Surface(
                    color = MaterialTheme.colorScheme.surfaceVariant,
                    shape = RoundedCornerShape(Raios.sm),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    modifier =
                        Modifier
                            .fillMaxWidth()
                            .semantics { liveRegion = LiveRegionMode.Assertive },
                ) {
                    Row(
                        modifier =
                            Modifier
                                .fillMaxWidth()
                                .padding(start = 12.dp, top = 6.dp, bottom = 6.dp, end = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Text(
                            text = mensagemAviso,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.weight(1f),
                        )
                        IconButton(onClick = { avisoVoz = null }) {
                            Icon(
                                imageVector = IconesContraprova.Fechar,
                                contentDescription = "Fechar aviso de voz",
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }
            }
            val mostrarBarraMaosLivres = modoMaosLivres && mostrarCompositor
            if (gravandoVoz && !mostrarBarraMaosLivres) {
                Surface(
                    color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.65f),
                    shape = RoundedCornerShape(Raios.sm),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.4f)),
                    modifier =
                        Modifier
                            .fillMaxWidth()
                            .semantics { liveRegion = LiveRegionMode.Polite },
                ) {
                    Row(
                        modifier =
                            Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp, vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Icon(
                            imageVector = IconesContraprova.Microfone,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(18.dp),
                        )
                        Text(
                            text = "Gravando · pt-BR",
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.onPrimaryContainer,
                            modifier = Modifier.weight(1f),
                        )
                        TextButton(onClick = ::pararDitado) {
                            Text("Parar")
                        }
                        TextButton(onClick = ::cancelarDitado) {
                            Text("Cancelar")
                        }
                    }
                }
            }
            if (estado.carregando && !mostrarBarraMaosLivres) {
                LinearProgressIndicator(Modifier.fillMaxWidth())
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        "O cliente está respondendo…",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    TextButton(onClick = ::cancelarTurno) { Text("Cancelar") }
                }
            }
            if (infoEdicao != null && !estado.carregando) {
                BannerEdicaoFala(
                    contexto = infoEdicao,
                    onCancelar = ::cancelarEdicaoMensagem,
                )
            }
            if (mostrarBarraMaosLivres) {
                BarraModoMaosLivres(
                    estado = estadoMaosLivres,
                    transcricao = estado.texto,
                    restanteContagemMs = restanteContagemMs,
                    duracaoContagemMs = duracaoContagemEnvioMs,
                    compacta = telaBaixa || semEspaco,
                    onEditar = ::editarContagemMaosLivres,
                    onCancelarContagem = ::cancelarContagemMaosLivres,
                    onCancelarTurno = ::cancelarTurno,
                    onInterromperEFalar = ::interromperEFalar,
                    onPausar = { pausarMaosLivres() },
                    onRetomar = ::retomarMaosLivres,
                    onTeclado = ::sairParaTeclado,
                )
            } else if (mostrarCompositor) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    OutlinedTextField(
                        value = estado.texto,
                        onValueChange = { novo ->
                            interromperDitado()
                            modelo.editar(novo)
                        },
                        modifier =
                            Modifier
                                .weight(1f)
                                .focusRequester(focoCompositor),
                        label = { Text("Sua fala") },
                        enabled = !estado.carregando,
                    )
                    if (ditadoDisponivel) {
                        IconButton(
                            onClick = ::tocarMicrofone,
                            enabled = !estado.carregando,
                        ) {
                            Icon(
                                imageVector = if (gravandoVoz) IconesContraprova.Parar else IconesContraprova.Microfone,
                                contentDescription = if (gravandoVoz) "Parar ditado" else "Ditar fala",
                                tint =
                                    if (gravandoVoz) {
                                        MaterialTheme.colorScheme.error
                                    } else {
                                        MaterialTheme.colorScheme.primary
                                    },
                            )
                        }
                    }
                    if (semEspaco) botaoEnviar(Modifier)
                }
            }
            // Sem espaço, Enviar já está ao lado do campo e Encerrar, no alto desta parte rolável.
            if (telaBaixa && mostrarCompositor && !mostrarBarraMaosLivres && mostrarAvaliar && !semEspaco) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    botaoEnviar(Modifier.weight(1f))
                    botaoAvaliar(Modifier.weight(1f))
                }
            } else {
                if (mostrarCompositor && !mostrarBarraMaosLivres && !semEspaco) botaoEnviar(Modifier.fillMaxWidth())
                estado.sessao.encerramento?.let {
                    Text("O cliente encerrou: $it", style = MaterialTheme.typography.bodyMedium)
                }
                if (mostrarAvaliar && !semEspaco) botaoAvaliar(Modifier.fillMaxWidth())
            }
        }
    }

    if (confirmarReenvioEdicao && infoEdicao != null) {
        val descartados = infoEdicao.turnosSeguintesDescartados
        AlertDialog(
            onDismissRequest = { confirmarReenvioEdicao = false },
            title = { Text("Reenviar fala ${infoEdicao.numeroFala}?") },
            text = {
                Text(
                    text =
                        if (descartados == 1) {
                            "1 turno seguinte será descartado e o cliente responderá novamente a partir desta fala."
                        } else {
                            "$descartados turnos seguintes serão descartados e o cliente responderá novamente a partir desta fala."
                        },
                    style = MaterialTheme.typography.bodyMedium,
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        confirmarReenvioEdicao = false
                        enviarMensagem()
                    },
                ) {
                    Text("Reenviar")
                }
            },
            dismissButton = {
                TextButton(onClick = { confirmarReenvioEdicao = false }) {
                    Text("Voltar")
                }
            },
        )
    }

    if (confirmarAvaliacao) {
        val temRascunho = estado.texto.isNotBlank()
        AlertDialog(
            onDismissRequest = { confirmarAvaliacao = false },
            title = { Text("Encerrar e avaliar agora?") },
            text = {
                Text(
                    text =
                        if (temRascunho) {
                            "A avaliação encerra esta conversa e impede novas falas. O rascunho ainda não enviado no campo será descartado."
                        } else {
                            "A avaliação encerra esta conversa e impede novas falas."
                        },
                    style = MaterialTheme.typography.bodyMedium,
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        confirmarAvaliacao = false
                        pararLeitura()
                        onAvaliar(estado.sessao)
                    },
                ) {
                    Text("Encerrar e avaliar")
                }
            },
            dismissButton = {
                TextButton(onClick = { confirmarAvaliacao = false }) {
                    Text("Continuar conversa")
                }
            },
        )
    }

    if (mostrarConsentimentoVoz) {
        AlertDialog(
            onDismissRequest = {
                mostrarConsentimentoVoz = false
                ativarMaosLivresAposPermissao = false
            },
            title = { Text("Usar ditado por voz") },
            text = {
                Text(
                    text = textoConsentimentoDitado(reconhecimentoLocalDisponivel),
                    style = MaterialTheme.typography.bodyMedium,
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        mostrarConsentimentoVoz = false
                        consentimentoVozDado = true
                        if (consentimentoVozInicial == null) {
                            registrarConsentimentoDitado(contexto)
                        }
                        iniciarComPermissao()
                    },
                ) {
                    Text("Continuar")
                }
            },
            dismissButton = {
                TextButton(
                    onClick = {
                        mostrarConsentimentoVoz = false
                        ativarMaosLivresAposPermissao = false
                    },
                ) {
                    Text("Agora não")
                }
            },
        )
    }

    if (mostrarContexto) {
        val abaAtual =
            AbaContextoConversa.entries.find { it.name == abaContextoNome }
                ?: AbaContextoConversa.DOSSIE
        FolhaContextoConversa(
            caso = caso,
            persona = estado.sessao.persona,
            abaAtual = abaAtual,
            onSelecionarAba = { abaContextoNome = it.name },
            onDispensar = { mostrarContexto = false },
        )
    }

    if (estado.folhaDicaAberta) {
        estado.dicaLocal?.let { dicaLocal ->
            FolhaDicaTreinador(
                dicasUsadas = estado.sessao.dicasUsadas,
                dicaLocal = dicaLocal,
                dicaIa = estado.dicaIa,
                carregandoDicaIa = estado.carregandoDicaIa,
                erroDicaIa = estado.erroDicaIa,
                onAplicarDica = { sugestao ->
                    if (modoMaosLivres) sairParaTeclado()
                    interromperDitado()
                    modelo.aplicarDica(sugestao)
                },
                onSolicitarDicaIa = modelo::solicitarDicaIa,
                onCancelarDicaIa = modelo::cancelarDicaIa,
                onSecundaria = onSecundaria,
                onDispensar = modelo::fecharDica,
            )
        }
    }
}
