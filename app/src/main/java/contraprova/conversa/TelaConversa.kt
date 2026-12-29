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
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.PrimaryTabRow
import androidx.compose.material3.SuggestionChip
import androidx.compose.material3.SuggestionChipDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.createSavedStateHandle
import androidx.lifecycle.viewmodel.CreationExtras
import androidx.lifecycle.viewmodel.compose.viewModel
import contraprova.caso.Caso
import contraprova.caso.ConteudoDossieSomenteLeitura
import contraprova.caso.FatoOculto
import contraprova.caso.LinhaContexto
import contraprova.caso.SecaoContexto
import contraprova.caso.formatarReais
import contraprova.dados.VELOCIDADE_LEITURA_PADRAO
import contraprova.dados.formatarVelocidadeLeitura
import contraprova.dados.normalizarVelocidadeLeitura
import contraprova.dados.proximaVelocidadeLeitura
import contraprova.ia.ErroIa
import contraprova.ia.TipoErroIa
import contraprova.progresso.RegistrarTempoAtivo
import contraprova.ui.IconesContraprova
import contraprova.ui.LocalAbrirConta
import contraprova.ui.PainelErroIa
import contraprova.ui.Raios
import contraprova.ui.numero
import contraprova.ui.textoErro
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext

private enum class AbaContextoConversa { DOSSIE, PERSONA }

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
    val fechado =
        estado.sessao.encerramento != null || falasDoGerente(estado.sessao) >= cliente.limiteFalas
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
        val sessaoFechada =
            atual.sessao.encerramento != null || falasDoGerente(atual.sessao) >= cliente.limiteFalas
        if (
            modoMaosLivres &&
            estadoMaosLivres == EstadoMaosLivres.CONTAGEM_ENVIO &&
            !sessaoFechada &&
            !atual.carregando &&
            atual.texto.isNotBlank()
        ) {
            estadoMaosLivres =
                proximoEstadoMaosLivres(estadoMaosLivres, EventoMaosLivres.ContagemConcluida)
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
                estadoMaosLivres =
                    proximoEstadoMaosLivres(estadoMaosLivres, EventoMaosLivres.ErroRespostaCliente)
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
        val alvo =
            ultimoIndiceRolagemConversa(estado.sessao.mensagens.size) ?: return@LaunchedEffect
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
                            estadoMaosLivres =
                                proximoEstadoMaosLivres(estadoMaosLivres, EventoMaosLivres.Pausar)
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
                aoTocar = { fato ->
                    fatoSelecionadoId = if (fatoSelecionadoId == fato.id) null else fato.id
                },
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
                                imageVector =
                                    if (gravandoVoz) {
                                        IconesContraprova.Parar
                                    } else {
                                        IconesContraprova.Microfone
                                    },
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

@Composable
private fun CabecalhoConversa(
    nomePersona: String,
    nomeEmpresa: String,
    humor: String,
    falas: Int,
    limiteFalas: Int,
    emLinhaUnica: Boolean,
    mostrarDica: Boolean,
    mostrarLeituraAutomatica: Boolean,
    leituraAutomaticaAtiva: Boolean,
    mostrarMaosLivres: Boolean,
    maosLivresAtivo: Boolean,
    velocidadeLeitura: Float,
    onVoltar: () -> Unit,
    onAbrirDica: () -> Unit,
    onAbrirContexto: () -> Unit,
    onAlternarLeituraAutomatica: () -> Unit,
    onAlternarMaosLivres: () -> Unit,
    onAlternarVelocidadeLeitura: () -> Unit,
) {
    // Os mesmos elementos aparecem em uma linha (celular deitado) ou em duas (em pé); só o contêiner muda.
    val identidade: @Composable RowScope.() -> Unit = {
        IconButton(onClick = onVoltar) {
            Icon(
                imageVector = IconesContraprova.Voltar,
                contentDescription = "Voltar",
                tint = MaterialTheme.colorScheme.onSurface,
            )
        }
        Box(
            modifier =
                Modifier
                    .size(36.dp)
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.primaryContainer),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                text = iniciaisPersona(nomePersona),
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onPrimaryContainer,
            )
        }
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = nomePersona,
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = "$nomeEmpresa · ${formatarHumor(humor)}",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        Surface(
            shape = CircleShape,
            color = MaterialTheme.colorScheme.surfaceVariant,
            modifier =
                Modifier.semantics {
                    contentDescription = "$falas de $limiteFalas falas"
                },
        ) {
            Text(
                text = "$falas/$limiteFalas",
                style =
                    MaterialTheme.typography.numero.copy(
                        fontSize = 12.sp,
                        lineHeight = 16.sp,
                    ),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
            )
        }
    }
    val acoes: @Composable RowScope.() -> Unit = {
        if (mostrarDica) {
            BotaoAcaoCabecalho(
                texto = "Dica",
                icone = IconesContraprova.Dica,
                destaque = true,
                onClick = onAbrirDica,
            )
        }
        BotaoAcaoCabecalho(
            texto = "Contexto",
            icone = IconesContraprova.Documento,
            onClick = onAbrirContexto,
        )
        if (mostrarLeituraAutomatica) {
            BotaoAcaoCabecalho(
                texto = "Leitura automática",
                icone = IconesContraprova.AltoFalante,
                selecionado = leituraAutomaticaAtiva,
                alternavel = true,
                onClick = onAlternarLeituraAutomatica,
            )
        }
        if (mostrarMaosLivres) {
            BotaoAcaoCabecalho(
                texto = "Modo mãos livres",
                icone = IconesContraprova.Microfone,
                selecionado = maosLivresAtivo,
                alternavel = true,
                onClick = onAlternarMaosLivres,
            )
        }
        if (mostrarLeituraAutomatica) {
            PilulaVelocidadeLeitura(
                velocidade = velocidadeLeitura,
                onClick = onAlternarVelocidadeLeitura,
            )
        }
    }
    Surface(
        color = MaterialTheme.colorScheme.surface,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(Modifier.fillMaxWidth()) {
            if (emLinhaUnica) {
                Row(
                    modifier =
                        Modifier
                            .fillMaxWidth()
                            .padding(start = 4.dp, end = 12.dp, top = 6.dp, bottom = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    identidade()
                    Row(
                        modifier = Modifier.weight(2f, fill = false).horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        acoes()
                    }
                }
            } else {
                Row(
                    modifier =
                        Modifier
                            .fillMaxWidth()
                            .padding(start = 4.dp, end = 12.dp, top = 6.dp, bottom = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    identidade()
                }
                Row(
                    modifier =
                        Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState())
                            .padding(start = 12.dp, end = 12.dp, bottom = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    acoes()
                }
            }
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f))
        }
    }
}

@Composable
private fun BotaoAcaoCabecalho(
    texto: String,
    icone: ImageVector,
    destaque: Boolean = false,
    selecionado: Boolean = false,
    alternavel: Boolean = false,
    onClick: () -> Unit,
) {
    val corFundo =
        if (selecionado) {
            MaterialTheme.colorScheme.primaryContainer
        } else {
            MaterialTheme.colorScheme.surface
        }
    val corConteudo =
        when {
            selecionado -> MaterialTheme.colorScheme.onPrimaryContainer
            destaque -> MaterialTheme.colorScheme.primary
            else -> MaterialTheme.colorScheme.onSurface
        }
    val corBorda =
        if (selecionado) {
            MaterialTheme.colorScheme.primary
        } else {
            MaterialTheme.colorScheme.outlineVariant
        }
    OutlinedButton(
        onClick = onClick,
        shape = CircleShape,
        border = BorderStroke(1.dp, corBorda),
        colors =
            ButtonDefaults.outlinedButtonColors(
                containerColor = corFundo,
                contentColor = corConteudo,
            ),
        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
        modifier =
            Modifier
                .heightIn(min = 48.dp)
                .semantics {
                    if (alternavel) {
                        role = Role.Switch
                        stateDescription = if (selecionado) "Ativada" else "Desativada"
                    }
                },
    ) {
        Icon(
            imageVector = icone,
            contentDescription = null,
            tint = if (selecionado) corConteudo else MaterialTheme.colorScheme.primary,
            modifier = Modifier.size(16.dp),
        )
        Spacer(Modifier.width(6.dp))
        Text(
            text = texto,
            style = MaterialTheme.typography.labelLarge,
            color = corConteudo,
            maxLines = 1,
        )
    }
}

@Composable
private fun PilulaVelocidadeLeitura(
    velocidade: Float,
    onClick: () -> Unit,
    compacta: Boolean = false,
) {
    val rotulo = formatarVelocidadeLeitura(velocidade)
    val destaque = normalizarVelocidadeLeitura(velocidade) != VELOCIDADE_LEITURA_PADRAO
    val corFundo =
        if (destaque) {
            MaterialTheme.colorScheme.primaryContainer
        } else {
            MaterialTheme.colorScheme.surface
        }
    val corConteudo =
        if (destaque) {
            MaterialTheme.colorScheme.onPrimaryContainer
        } else {
            MaterialTheme.colorScheme.onSurfaceVariant
        }
    val corBorda =
        if (destaque) {
            MaterialTheme.colorScheme.primary
        } else {
            MaterialTheme.colorScheme.outlineVariant
        }
    val descricao = "Velocidade de leitura $rotulo"
    if (compacta) {
        Surface(
            onClick = onClick,
            shape = CircleShape,
            color = corFundo,
            contentColor = corConteudo,
            border = BorderStroke(1.dp, corBorda),
            modifier =
                Modifier.semantics {
                    role = Role.Button
                    contentDescription = descricao
                },
        ) {
            Text(
                text = rotulo,
                style =
                    MaterialTheme.typography.numero.copy(
                        fontSize = 12.sp,
                        lineHeight = 16.sp,
                    ),
                color = corConteudo,
                maxLines = 1,
                modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
            )
        }
    } else {
        OutlinedButton(
            onClick = onClick,
            shape = CircleShape,
            border = BorderStroke(1.dp, corBorda),
            colors =
                ButtonDefaults.outlinedButtonColors(
                    containerColor = corFundo,
                    contentColor = corConteudo,
                ),
            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
            modifier =
                Modifier
                    .heightIn(min = 48.dp)
                    .semantics {
                        contentDescription = descricao
                    },
        ) {
            Text(
                text = rotulo,
                style =
                    MaterialTheme.typography.numero.copy(
                        fontSize = 12.sp,
                        lineHeight = 16.sp,
                    ),
                color = corConteudo,
                maxLines = 1,
            )
        }
    }
}

@Composable
private fun FaixaFatosRevelados(
    fatos: List<FatoOculto>,
    selecionadoId: String?,
    aoTocar: (FatoOculto) -> Unit,
) {
    Surface(
        color = MaterialTheme.colorScheme.surfaceVariant,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(Modifier.fillMaxWidth()) {
            Row(
                modifier =
                    Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState())
                        .padding(horizontal = 16.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Text(
                    text = "Fatos (${fatos.size})",
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                fatos.forEach { fato ->
                    FilterChip(
                        selected = selecionadoId == fato.id,
                        onClick = { aoTocar(fato) },
                        shape = CircleShape,
                        colors =
                            FilterChipDefaults.filterChipColors(
                                containerColor = MaterialTheme.colorScheme.surface,
                                labelColor = MaterialTheme.colorScheme.onSurface,
                                selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                                selectedLabelColor = MaterialTheme.colorScheme.onPrimaryContainer,
                            ),
                        border =
                            FilterChipDefaults.filterChipBorder(
                                enabled = true,
                                selected = selecionadoId == fato.id,
                                borderColor = MaterialTheme.colorScheme.outlineVariant,
                                selectedBorderColor = MaterialTheme.colorScheme.primary,
                            ),
                        label = {
                            Text(
                                text = fato.descricao,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.widthIn(max = 200.dp),
                            )
                        },
                    )
                }
            }
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
        }
    }
}

@Composable
private fun CartaoFatoSelecionado(
    fato: FatoOculto,
    onFechar: () -> Unit,
) {
    Surface(
        color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f),
        shape = RoundedCornerShape(Raios.padrao),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.35f)),
        modifier =
            Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 8.dp),
    ) {
        Row(
            modifier =
                Modifier
                    .fillMaxWidth()
                    .padding(start = 14.dp, top = 8.dp, bottom = 10.dp, end = 4.dp),
            verticalAlignment = Alignment.Top,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Column(
                modifier =
                    Modifier
                        .weight(1f)
                        .padding(top = 4.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Text(
                    text = "Fato novo",
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.primary,
                )
                Text(
                    text = fato.descricao,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                )
            }
            IconButton(onClick = onFechar) {
                Icon(
                    imageVector = IconesContraprova.Fechar,
                    contentDescription = "Fechar fato",
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

@Composable
private fun CartaoAberturaConversa(
    caso: Caso,
    nomePersona: String?,
) {
    Surface(
        color = MaterialTheme.colorScheme.surface,
        shape = RoundedCornerShape(Raios.lg),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text(
                text = "Abertura da reunião",
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.primary,
            )
            Text(
                text = caso.empresa.nomeFantasia,
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurface,
            )
            Text(
                text = "${caso.pedido.linha} · ${formatarReais(
                    caso.pedido.valor,
                )} · ${caso.pedido.prazoMeses} meses",
                style = MaterialTheme.typography.numero,
                color = MaterialTheme.colorScheme.onSurface,
            )
            Text(
                text = caso.pedido.finalidade,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Text(
                text = "Cumprimente ${nomePersona ?: "o cliente"} e abra a conversa sobre o pedido. Use Contexto acima para consultar o dossiê ou a persona sem perder seu rascunho.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun BannerEdicaoFala(
    contexto: ContextoEdicaoMensagem,
    onCancelar: () -> Unit,
) {
    val texto =
        when (contexto.turnosSeguintesDescartados) {
            0 -> "Editando fala ${contexto.numeroFala} · A resposta será refeita"
            1 -> "Editando fala ${contexto.numeroFala} · 1 turno seguinte será descartado"
            else ->
                "Editando fala ${contexto.numeroFala} · ${contexto.turnosSeguintesDescartados} turnos seguintes serão descartados"
        }
    Surface(
        color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f),
        shape = RoundedCornerShape(Raios.sm),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.35f)),
        modifier =
            Modifier
                .fillMaxWidth()
                .semantics {
                    liveRegion = LiveRegionMode.Polite
                    contentDescription = texto
                },
    ) {
        Row(
            modifier =
                Modifier
                    .fillMaxWidth()
                    .padding(start = 12.dp, top = 4.dp, bottom = 4.dp, end = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Icon(
                imageVector = IconesContraprova.Editar,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(18.dp),
            )
            Text(
                text = texto,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
            TextButton(
                onClick = onCancelar,
                modifier = Modifier.heightIn(min = 48.dp),
            ) {
                Text("Cancelar edição")
            }
        }
    }
}

@Composable
private fun BolhaMensagem(
    mensagem: Mensagem,
    mostrarLeitura: Boolean = false,
    estaLendo: Boolean = false,
    velocidadeLeitura: Float = VELOCIDADE_LEITURA_PADRAO,
    onAlternarLeitura: () -> Unit = {},
    onAlternarVelocidadeLeitura: () -> Unit = {},
    mostrarEditar: Boolean = false,
    editando: Boolean = false,
    esmaecida: Boolean = false,
    numeroFalaGerente: Int? = null,
    onEditar: () -> Unit = {},
) {
    val ehGerente = mensagem.autor == Autor.GERENTE
    val forma =
        if (ehGerente) {
            RoundedCornerShape(topStart = 16.dp, topEnd = 4.dp, bottomEnd = 16.dp, bottomStart = 16.dp)
        } else {
            RoundedCornerShape(topStart = 4.dp, topEnd = 16.dp, bottomEnd = 16.dp, bottomStart = 16.dp)
        }
    BoxWithConstraints(
        modifier =
            Modifier
                .fillMaxWidth()
                .alpha(if (esmaecida) 0.5f else 1f),
    ) {
        val larguraMaxima = maxWidth * 0.85f
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = if (ehGerente) Arrangement.End else Arrangement.Start,
        ) {
            Column(
                horizontalAlignment = if (ehGerente) Alignment.End else Alignment.Start,
            ) {
                Surface(
                    shape = forma,
                    color = if (ehGerente) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surface,
                    contentColor = if (ehGerente) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface,
                    border =
                        when {
                            ehGerente && editando -> BorderStroke(2.dp, MaterialTheme.colorScheme.primaryContainer)
                            ehGerente -> null
                            else ->
                                BorderStroke(
                                    1.dp,
                                    MaterialTheme.colorScheme.outlineVariant,
                                )
                        },
                    modifier =
                        Modifier
                            .widthIn(max = larguraMaxima)
                            .semantics(mergeDescendants = true) {
                                contentDescription = "${if (ehGerente) "Gerente" else "Cliente"}: ${mensagem.texto}"
                            },
                ) {
                    Column(
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        if (ehGerente && editando) {
                            Surface(
                                shape = CircleShape,
                                color = MaterialTheme.colorScheme.onPrimary.copy(alpha = 0.18f),
                                contentColor = MaterialTheme.colorScheme.onPrimary,
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                                ) {
                                    Icon(
                                        imageVector = IconesContraprova.Editar,
                                        contentDescription = null,
                                        modifier = Modifier.size(12.dp),
                                    )
                                    Text(
                                        text = "Editando",
                                        style = MaterialTheme.typography.labelSmall,
                                    )
                                }
                            }
                        }
                        Text(
                            text = mensagem.texto,
                            style = MaterialTheme.typography.bodyMedium,
                        )
                    }
                }
                if (ehGerente && mostrarEditar && !editando) {
                    val descricaoEditar = numeroFalaGerente?.let { "Editar fala $it" } ?: "Editar fala"
                    TextButton(
                        onClick = onEditar,
                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp),
                        colors =
                            ButtonDefaults.textButtonColors(
                                contentColor = MaterialTheme.colorScheme.onSurfaceVariant,
                            ),
                        modifier =
                            Modifier
                                .heightIn(min = 48.dp)
                                .semantics {
                                    contentDescription = descricaoEditar
                                },
                    ) {
                        Icon(
                            imageVector = IconesContraprova.Editar,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp),
                        )
                        Spacer(Modifier.width(4.dp))
                        Text(
                            text = "Editar",
                            style = MaterialTheme.typography.labelMedium,
                        )
                    }
                }
                if (mostrarLeitura) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        TextButton(
                            onClick = onAlternarLeitura,
                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp),
                        ) {
                            Icon(
                                imageVector =
                                    if (estaLendo) {
                                        IconesContraprova.Parar
                                    } else {
                                        IconesContraprova.AltoFalante
                                    },
                                contentDescription = null,
                                modifier = Modifier.size(16.dp),
                            )
                            Spacer(Modifier.width(4.dp))
                            Text(
                                text = if (estaLendo) "Parar áudio" else "Ouvir",
                                style = MaterialTheme.typography.labelMedium,
                            )
                        }
                        PilulaVelocidadeLeitura(
                            velocidade = velocidadeLeitura,
                            compacta = true,
                            onClick = onAlternarVelocidadeLeitura,
                        )
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun FolhaContextoConversa(
    caso: Caso,
    persona: PersonaCliente?,
    abaAtual: AbaContextoConversa,
    onSelecionarAba: (AbaContextoConversa) -> Unit,
    onDispensar: () -> Unit,
) {
    val estadoFolha = rememberModalBottomSheetState(skipPartiallyExpanded = false)
    ModalBottomSheet(
        onDismissRequest = onDispensar,
        sheetState = estadoFolha,
        containerColor = MaterialTheme.colorScheme.surface,
    ) {
        val indiceAba = if (abaAtual == AbaContextoConversa.DOSSIE) 0 else 1
        PrimaryTabRow(
            selectedTabIndex = indiceAba,
            containerColor = MaterialTheme.colorScheme.surface,
        ) {
            Tab(
                selected = abaAtual == AbaContextoConversa.DOSSIE,
                onClick = { onSelecionarAba(AbaContextoConversa.DOSSIE) },
                text = { Text("Dossiê") },
            )
            Tab(
                selected = abaAtual == AbaContextoConversa.PERSONA,
                onClick = { onSelecionarAba(AbaContextoConversa.PERSONA) },
                text = { Text("Persona") },
            )
        }
        Column(
            modifier =
                Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 16.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            when (abaAtual) {
                AbaContextoConversa.DOSSIE -> ConteudoDossieSomenteLeitura(caso)
                AbaContextoConversa.PERSONA -> ConteudoPersonaConversa(persona)
            }
            Spacer(Modifier.height(16.dp))
        }
    }
}

@Composable
private fun ConteudoPersonaConversa(persona: PersonaCliente?) {
    if (persona == null) {
        Text(
            "Persona ainda não disponível.",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        return
    }
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text(
            text = persona.nome,
            style = MaterialTheme.typography.titleLarge,
            color = MaterialTheme.colorScheme.onSurface,
        )
        Text(
            text = "${persona.idade} anos · ${persona.cargo}",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        LinhaContexto("Temperamento", persona.temperamento)
        LinhaContexto("Estilo de fala", persona.estiloFala, divisoria = false)

        listOf(
            "Prioridades" to persona.prioridades,
            "O que irrita" to persona.irritaCom,
            "Objeções esperadas" to persona.objecoes,
        ).forEach { (titulo, itens) ->
            SecaoContexto(titulo) {
                if (itens.isEmpty()) {
                    Text(
                        "Nenhum item registrado",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 12.dp),
                    )
                } else {
                    Column(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 12.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        itens.forEach { item ->
                            Text("• $item", style = MaterialTheme.typography.bodyMedium)
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun FolhaDicaTreinador(
    dicasUsadas: Int,
    dicaLocal: DicaLocalConversa,
    dicaIa: DicaIaConversa?,
    carregandoDicaIa: Boolean,
    erroDicaIa: ErroIa?,
    onAplicarDica: (String) -> Unit,
    onSolicitarDicaIa: () -> Unit,
    onCancelarDicaIa: () -> Unit,
    onSecundaria: (() -> Unit)?,
    onDispensar: () -> Unit,
) {
    val estadoFolha = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var rascunhoIa by remember(dicaIa?.sugestaoFala) {
        mutableStateOf(dicaIa?.sugestaoFala.orEmpty())
    }

    ModalBottomSheet(
        onDismissRequest = onDispensar,
        sheetState = estadoFolha,
        containerColor = MaterialTheme.colorScheme.surface,
    ) {
        Column(
            modifier =
                Modifier
                    .fillMaxWidth()
                    .imePadding()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 16.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = "Dica do treinador",
                    style = MaterialTheme.typography.titleLarge,
                    color = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.semantics { heading() },
                )
                if (dicasUsadas > 0) {
                    Surface(
                        shape = CircleShape,
                        color = MaterialTheme.colorScheme.primaryContainer,
                    ) {
                        Text(
                            text = formatarContagemDicas(dicasUsadas),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onPrimaryContainer,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                        )
                    }
                }
            }

            Surface(
                color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f),
                shape = RoundedCornerShape(Raios.padrao),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(
                    modifier = Modifier.padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Icon(
                            imageVector = IconesContraprova.Alvo,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(16.dp),
                        )
                        Text(
                            text = "Foco sugerido",
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.primary,
                        )
                    }
                    Text(
                        text = dicaLocal.foco,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                }
            }

            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = "Sugestões rápidas (offline)",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                dicaLocal.sugestoes.forEach { sugestao ->
                    SuggestionChip(
                        onClick = { onAplicarDica(sugestao) },
                        label = {
                            Text(
                                text = sugestao,
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurface,
                                modifier = Modifier.padding(vertical = 8.dp),
                            )
                        },
                        shape = RoundedCornerShape(Raios.sm),
                        colors =
                            SuggestionChipDefaults.suggestionChipColors(
                                containerColor = MaterialTheme.colorScheme.surface,
                                labelColor = MaterialTheme.colorScheme.onSurface,
                            ),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            }

            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f))

            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Icon(
                        imageVector = IconesContraprova.IaBrilho,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(18.dp),
                    )
                    Text(
                        text = "Sugestão contextual da IA",
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                }

                erroDicaIa?.let { falha ->
                    val texto = textoErro(falha.tipo)
                    val abrirConta = LocalAbrirConta.current
                    val descricao =
                        when (falha.tipo) {
                            TipoErroIa.SEM_INTERNET ->
                                "As sugestões rápidas acima continuam disponíveis offline."
                            TipoErroIa.COTA ->
                                "Aguarde um pouco ou troque o modelo do papel em Ajustes."
                            TipoErroIa.AUTENTICACAO ->
                                "A IA recusou o acesso. Entre de novo ou confira a chave em Conta."
                            else ->
                                falha.message
                                    ?: "Não foi possível gerar a sugestão da IA agora. Use as sugestões rápidas acima."
                        }
                    Surface(
                        color = MaterialTheme.colorScheme.errorContainer,
                        contentColor = MaterialTheme.colorScheme.onErrorContainer,
                        shape = RoundedCornerShape(Raios.sm),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Column(
                            modifier = Modifier.padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Text(
                                text = texto.titulo,
                                style = MaterialTheme.typography.titleSmall,
                            )
                            Text(
                                text = descricao,
                                style = MaterialTheme.typography.bodySmall,
                            )
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                OutlinedButton(onClick = onSolicitarDicaIa) {
                                    Text(texto.acao)
                                }
                                when (falha.tipo) {
                                    TipoErroIa.COTA ->
                                        onSecundaria?.let { abrirAjustes ->
                                            OutlinedButton(onClick = abrirAjustes) {
                                                Text("Ajustes")
                                            }
                                        }
                                    TipoErroIa.AUTENTICACAO ->
                                        (abrirConta ?: onSecundaria)?.let { irConta ->
                                            OutlinedButton(onClick = irConta) {
                                                Text("Entrar na conta")
                                            }
                                        }
                                    else -> Unit
                                }
                            }
                        }
                    }
                }

                when {
                    carregandoDicaIa -> {
                        LinearProgressIndicator(Modifier.fillMaxWidth())
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                text = "Gerando sugestão contextual…",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            TextButton(onClick = onCancelarDicaIa) {
                                Text("Cancelar")
                            }
                        }
                    }
                    dicaIa != null -> {
                        Text(
                            text = dicaIa.justificativa,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        OutlinedTextField(
                            value = rascunhoIa,
                            onValueChange = { rascunhoIa = it },
                            label = { Text("Sugestão editável") },
                            modifier = Modifier.fillMaxWidth(),
                            minLines = 2,
                        )
                        Button(
                            onClick = { onAplicarDica(rascunhoIa) },
                            enabled = rascunhoIa.isNotBlank(),
                            shape = CircleShape,
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Text("Usar na minha fala")
                        }
                    }
                    else -> {
                        Text(
                            text = "Receba uma justificativa tática e uma sugestão de fala editável para o turno atual. A IA só é chamada quando você pedir.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        OutlinedButton(
                            onClick = onSolicitarDicaIa,
                            shape = CircleShape,
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Text("Sugestão da IA")
                        }
                    }
                }
            }

            Spacer(Modifier.height(16.dp))
        }
    }
}

@Composable
private fun BarraModoMaosLivres(
    estado: EstadoMaosLivres,
    transcricao: String,
    restanteContagemMs: Long,
    duracaoContagemMs: Long,
    compacta: Boolean,
    onEditar: () -> Unit,
    onCancelarContagem: () -> Unit,
    onCancelarTurno: () -> Unit,
    onInterromperEFalar: () -> Unit,
    onPausar: () -> Unit,
    onRetomar: () -> Unit,
    onTeclado: () -> Unit,
) {
    val rotuloStatus = rotuloEstadoMaosLivres(estado, restanteContagemMs)
    val iconeStatus =
        when (estado) {
            EstadoMaosLivres.OUVINDO,
            EstadoMaosLivres.CONTAGEM_ENVIO,
            -> IconesContraprova.Microfone
            EstadoMaosLivres.CLIENTE_PENSANDO -> IconesContraprova.IaBrilho
            EstadoMaosLivres.CLIENTE_FALANDO -> IconesContraprova.AltoFalante
            EstadoMaosLivres.PAUSADO -> IconesContraprova.Pausar
        }
    val pausado = estado == EstadoMaosLivres.PAUSADO
    val corFundo =
        if (pausado) {
            MaterialTheme.colorScheme.surfaceVariant
        } else {
            MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f)
        }
    val corBorda =
        if (pausado) {
            MaterialTheme.colorScheme.outlineVariant
        } else {
            MaterialTheme.colorScheme.primary
        }
    val corIcone =
        if (pausado) {
            MaterialTheme.colorScheme.onSurfaceVariant
        } else {
            MaterialTheme.colorScheme.primary
        }

    Surface(
        color = corFundo,
        shape = RoundedCornerShape(Raios.lg),
        border = BorderStroke(1.dp, corBorda),
        modifier = Modifier.fillMaxWidth(),
    ) {
        if (compacta) {
            Column(Modifier.fillMaxWidth()) {
                Row(
                    modifier =
                        Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Row(
                        modifier =
                            Modifier
                                .weight(1f)
                                .semantics(mergeDescendants = true) {
                                    liveRegion = LiveRegionMode.Polite
                                },
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Icon(
                            imageVector = iconeStatus,
                            contentDescription = null,
                            tint = corIcone,
                            modifier = Modifier.size(18.dp),
                        )
                        Text(
                            text = rotuloStatus,
                            style = MaterialTheme.typography.titleSmall,
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    when (estado) {
                        EstadoMaosLivres.CLIENTE_FALANDO -> {
                            FilledTonalButton(
                                onClick = onInterromperEFalar,
                                shape = CircleShape,
                                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                                modifier = Modifier.heightIn(min = 48.dp),
                            ) {
                                Text("Interromper e falar", maxLines = 1)
                            }
                        }
                        EstadoMaosLivres.PAUSADO -> {
                            FilledTonalButton(
                                onClick = onRetomar,
                                shape = CircleShape,
                                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                                modifier = Modifier.heightIn(min = 48.dp),
                            ) {
                                Text("Retomar", maxLines = 1)
                            }
                        }
                        else -> {
                            OutlinedButton(
                                onClick = onPausar,
                                shape = CircleShape,
                                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                                modifier = Modifier.heightIn(min = 48.dp),
                            ) {
                                Text("Pausar", maxLines = 1)
                            }
                        }
                    }
                    TextButton(
                        onClick = onTeclado,
                        shape = CircleShape,
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp),
                        modifier = Modifier.heightIn(min = 48.dp),
                    ) {
                        Icon(
                            imageVector = IconesContraprova.Teclado,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp),
                        )
                        Spacer(Modifier.width(4.dp))
                        Text("Teclado", maxLines = 1)
                    }
                }
                if (estado == EstadoMaosLivres.CONTAGEM_ENVIO) {
                    LinearProgressIndicator(
                        progress = { progressoContagemEnvio(restanteContagemMs, duracaoContagemMs) },
                        modifier =
                            Modifier
                                .fillMaxWidth()
                                .height(4.dp),
                    )
                } else if (estado == EstadoMaosLivres.CLIENTE_PENSANDO) {
                    LinearProgressIndicator(
                        modifier =
                            Modifier
                                .fillMaxWidth()
                                .height(4.dp),
                    )
                }
            }
        } else {
            Column(
                modifier =
                    Modifier
                        .fillMaxWidth()
                        .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Row(
                    modifier =
                        Modifier
                            .fillMaxWidth()
                            .semantics(mergeDescendants = true) {
                                liveRegion = LiveRegionMode.Polite
                            },
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Icon(
                        imageVector = iconeStatus,
                        contentDescription = null,
                        tint = corIcone,
                        modifier = Modifier.size(20.dp),
                    )
                    Text(
                        text = rotuloStatus,
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                }

                when (estado) {
                    EstadoMaosLivres.CONTAGEM_ENVIO -> {
                        LinearProgressIndicator(
                            progress = { progressoContagemEnvio(restanteContagemMs, duracaoContagemMs) },
                            modifier =
                                Modifier
                                    .fillMaxWidth()
                                    .height(6.dp)
                                    .clip(CircleShape),
                            color = MaterialTheme.colorScheme.primary,
                            trackColor = MaterialTheme.colorScheme.primaryContainer,
                        )
                    }
                    EstadoMaosLivres.CLIENTE_PENSANDO -> {
                        LinearProgressIndicator(
                            modifier =
                                Modifier
                                    .fillMaxWidth()
                                    .height(6.dp)
                                    .clip(CircleShape),
                            color = MaterialTheme.colorScheme.primary,
                            trackColor = MaterialTheme.colorScheme.primaryContainer,
                        )
                    }
                    else -> Unit
                }

                val textoPreview =
                    transcricao.takeIf { it.isNotBlank() }
                        ?: when (estado) {
                            EstadoMaosLivres.OUVINDO -> "Fale naturalmente em português (pt-BR)…"
                            EstadoMaosLivres.CLIENTE_PENSANDO -> "Aguardando a resposta do cliente…"
                            EstadoMaosLivres.CLIENTE_FALANDO -> "Toque em Interromper e falar para responder antes do fim."
                            EstadoMaosLivres.PAUSADO -> "Modo mãos livres pausado. Toque em Retomar ou mude para o teclado."
                            EstadoMaosLivres.CONTAGEM_ENVIO -> ""
                        }
                if (textoPreview.isNotBlank()) {
                    Text(
                        text = textoPreview,
                        style = MaterialTheme.typography.bodyMedium,
                        color =
                            if (transcricao.isNotBlank()) {
                                MaterialTheme.colorScheme.onSurface
                            } else {
                                MaterialTheme.colorScheme.onSurfaceVariant
                            },
                    )
                }

                FlowRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    when (estado) {
                        EstadoMaosLivres.CONTAGEM_ENVIO -> {
                            FilledTonalButton(
                                onClick = onEditar,
                                shape = CircleShape,
                                modifier = Modifier.heightIn(min = 48.dp),
                            ) {
                                Text("Editar")
                            }
                            OutlinedButton(
                                onClick = onCancelarContagem,
                                shape = CircleShape,
                                modifier = Modifier.heightIn(min = 48.dp),
                            ) {
                                Text("Cancelar")
                            }
                            OutlinedButton(
                                onClick = onPausar,
                                shape = CircleShape,
                                modifier = Modifier.heightIn(min = 48.dp),
                            ) {
                                Text("Pausar")
                            }
                        }
                        EstadoMaosLivres.CLIENTE_FALANDO -> {
                            Button(
                                onClick = onInterromperEFalar,
                                shape = CircleShape,
                                modifier = Modifier.heightIn(min = 48.dp),
                            ) {
                                Icon(
                                    imageVector = IconesContraprova.Microfone,
                                    contentDescription = null,
                                    modifier = Modifier.size(18.dp),
                                )
                                Spacer(Modifier.width(6.dp))
                                Text("Interromper e falar")
                            }
                            OutlinedButton(
                                onClick = onPausar,
                                shape = CircleShape,
                                modifier = Modifier.heightIn(min = 48.dp),
                            ) {
                                Text("Pausar")
                            }
                        }
                        EstadoMaosLivres.CLIENTE_PENSANDO -> {
                            OutlinedButton(
                                onClick = onCancelarTurno,
                                shape = CircleShape,
                                modifier = Modifier.heightIn(min = 48.dp),
                            ) {
                                Text("Cancelar")
                            }
                            OutlinedButton(
                                onClick = onPausar,
                                shape = CircleShape,
                                modifier = Modifier.heightIn(min = 48.dp),
                            ) {
                                Text("Pausar")
                            }
                        }
                        EstadoMaosLivres.OUVINDO -> {
                            OutlinedButton(
                                onClick = onPausar,
                                shape = CircleShape,
                                modifier = Modifier.heightIn(min = 48.dp),
                            ) {
                                Text("Pausar")
                            }
                        }
                        EstadoMaosLivres.PAUSADO -> {
                            Button(
                                onClick = onRetomar,
                                shape = CircleShape,
                                modifier = Modifier.heightIn(min = 48.dp),
                            ) {
                                Icon(
                                    imageVector = IconesContraprova.Microfone,
                                    contentDescription = null,
                                    modifier = Modifier.size(18.dp),
                                )
                                Spacer(Modifier.width(6.dp))
                                Text("Retomar")
                            }
                        }
                    }
                    TextButton(
                        onClick = onTeclado,
                        shape = CircleShape,
                        modifier = Modifier.heightIn(min = 48.dp),
                    ) {
                        Icon(
                            imageVector = IconesContraprova.Teclado,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp),
                        )
                        Spacer(Modifier.width(6.dp))
                        Text("Teclado")
                    }
                }
            }
        }
    }
}
