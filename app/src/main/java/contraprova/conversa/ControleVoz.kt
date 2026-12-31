package contraprova.conversa

import android.Manifest
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.media.AudioManager
import android.os.SystemClock
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import contraprova.dados.proximaVelocidadeLeitura
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext

/**
 * Microfone, leitura em voz alta e modo mãos livres de uma conversa. A tela só desenha o que está aqui.
 * Vive enquanto a tela estiver composta; o texto e a sessão continuam no [modelo].
 */
@Stable
internal class ControleVoz(
    private val contexto: Context,
    private val modelo: ConversaViewModel,
    private val limiteFalas: Int,
    private val reconhecedor: ReconhecedorVoz,
    private val leitor: LeitorVoz,
    private var consentimentoInicial: Boolean?,
    private var permissaoInicial: Boolean?,
    duracaoContagemInicialMs: Long,
    velocidadeInicial: Float,
    leituraAutomaticaSalva: MutableState<Boolean>,
    private val aoMudarVelocidade: (Float) -> Unit,
) {
    var gravando by mutableStateOf(false)
        private set
    var lendoId by mutableStateOf<String?>(null)
        private set
    var aviso by mutableStateOf<String?>(null)
        private set
    var velocidade by mutableFloatStateOf(velocidadeInicial)
    var leituraAutomatica by leituraAutomaticaSalva
        private set
    var pedindoConsentimento by mutableStateOf(false)
        private set
    var ditadoDisponivel by mutableStateOf(reconhecedor is ReconhecedorVozAndroid || reconhecedor.disponivel)
        private set
    var reconhecimentoLocal by mutableStateOf(reconhecedor !is ReconhecedorVozAndroid && reconhecedor.reconhecimentoLocalDisponivel)
        private set

    var maosLivres by mutableStateOf(false)
        private set
    var estado by mutableStateOf(EstadoMaosLivres.PAUSADO)
        private set
    var duracaoContagemMs by mutableLongStateOf(duracaoContagemInicialMs)
        private set
    var restanteContagemMs by mutableLongStateOf(duracaoContagemInicialMs)
        private set

    /** Mudam para reiniciar, respectivamente, a contagem de envio e a reabertura do microfone. */
    var geracaoContagem by mutableIntStateOf(0)
        private set
    var pedidoReabertura by mutableIntStateOf(0)
        private set

    val leituraDisponivel: Boolean get() = leitor.disponivel

    /** A tela liga aqui o pedido de permissão do Android. */
    var pedirPermissao: () -> Unit = {}

    private var disponibilidadeCarregada = reconhecedor !is ReconhecedorVozAndroid
    private var consentimentoCarregado = consentimentoInicial != null
    private var consentimentoDado = consentimentoInicial ?: false
    private var ligarMaosLivresAoPermitir = false
    private var ditadoPendente = false
    private var rascunhoAntes = ""
    private var medidorRitmo: MedidorRitmo? = null
    private var ultimaLidaId =
        modelo.estado.value.sessao.mensagens
            .lastOrNull()
            ?.id

    // Cada interrupção do ditado muda a geração; resultado de uma geração antiga é descartado.
    private var geracaoDitado = 0

    private val fechado get() =
        modelo.estado.value.sessao
            .let { it.fechada(it.limiteDeFalas(limiteFalas)) }
    private val emEdicao get() = modelo.estado.value.edicao() != null

    /** Acompanha os parâmetros da tela sem recriar o controle, que pode estar no meio de um ditado. */
    fun atualizarParametros(
        consentimento: Boolean?,
        permissao: Boolean?,
        duracaoMs: Long,
    ) {
        permissaoInicial = permissao
        if (consentimento != consentimentoInicial) {
            consentimentoInicial = consentimento
            consentimentoCarregado = consentimento != null
            consentimentoDado = consentimento ?: false
        }
        if (duracaoMs != duracaoContagemMs) {
            duracaoContagemMs = duracaoMs
            restanteContagemMs = duracaoMs
        }
    }

    suspend fun carregarPreferencias() {
        if (consentimentoInicial == null) {
            consentimentoDado = withContext(Dispatchers.IO) { consentimentoDitadoRegistrado(contexto) }
            consentimentoCarregado = true
        }
        if (reconhecedor is ReconhecedorVozAndroid) {
            guardarDisponibilidade(withContext(Dispatchers.IO) { reconhecedor.verificarDisponibilidade() })
        }
    }

    private fun guardarDisponibilidade(resultado: Pair<Boolean, Boolean>) {
        ditadoDisponivel = resultado.first
        reconhecimentoLocal = resultado.second
        disponibilidadeCarregada = true
    }

    private fun avancar(evento: EventoMaosLivres) {
        estado = proximoEstadoMaosLivres(estado, evento)
    }

    fun fecharAviso() {
        aviso = null
    }

    // Leitura em voz alta

    fun pararLeitura() {
        leitor.parar()
        lendoId = null
    }

    private fun ler(mensagem: Mensagem) {
        aviso = null
        lendoId = mensagem.id
        if (maosLivres && !fechado) avancar(EventoMaosLivres.RespostaClienteRecebida(fechado = false, iniciarLeitura = true))
        var houveErro = false
        leitor.falar(
            mensagemId = mensagem.id,
            texto = mensagem.texto,
            aoTerminar = {
                if (lendoId == mensagem.id) {
                    lendoId = null
                    if (maosLivres) {
                        val proximo = proximoEstadoMaosLivres(estado, EventoMaosLivres.LeituraConcluida(houveErro, fechado))
                        if (proximo == EstadoMaosLivres.OUVINDO) pedidoReabertura++ else estado = proximo
                    }
                }
            },
            aoErro = { erro ->
                houveErro = true
                aviso = erro
                if (lendoId == mensagem.id) lendoId = null
                if (maosLivres) avancar(EventoMaosLivres.InterrupcaoExterna)
            },
            velocidade = velocidade,
        )
    }

    fun alternarLeitura(mensagem: Mensagem) = if (lendoId == mensagem.id) pararLeitura() else ler(mensagem)

    fun alternarVelocidade() {
        velocidade = proximaVelocidadeLeitura(velocidade)
        aoMudarVelocidade(velocidade)
        val ativa =
            modelo.estado.value.sessao.mensagens
                .find { it.id == lendoId } ?: return
        pararLeitura()
        ler(ativa)
    }

    fun alternarLeituraAutomatica() {
        leituraAutomatica = !leituraAutomatica
        if (leituraAutomatica) return
        pararLeitura()
        if (maosLivres && estado == EstadoMaosLivres.CLIENTE_FALANDO) avancar(EventoMaosLivres.Pausar)
    }

    fun aoChegarMensagem(ultima: Mensagem) {
        if (ultima.id == ultimaLidaId) return
        ultimaLidaId = ultima.id
        if (leituraAutomatica && ultima.autor == Autor.CLIENTE && leitor.disponivel && !gravando) alternarLeitura(ultima)
    }

    // Ditado

    /** Uma vez por ditado, e só com autorização; sem resultado final vale o último texto que já está no campo. */
    private fun entregarRitmo(textoFinal: String? = null) {
        medidorRitmo?.encerrar(textoFinal)?.let(modelo::anexarRitmo)
        medidorRitmo = null
    }

    private fun iniciarDitado() {
        pararLeitura()
        aviso = null
        rascunhoAntes = modelo.estado.value.texto
        gravando = true
        ditadoPendente = true
        val geracao = ++geracaoDitado
        var houveErro = false
        medidorRitmo = if (ritmoAutorizado(contexto)) MedidorRitmo(SystemClock::elapsedRealtime) else null

        fun seAtual(acao: () -> Unit) {
            if (geracao == geracaoDitado) acao()
        }

        reconhecedor.iniciar(
            aoParcial = { parcial ->
                seAtual {
                    modelo.editar(mesclarTextoDitado(rascunhoAntes, parcial))
                    medidorRitmo?.parcial(parcial)
                }
            },
            aoFinal = { textoFinal ->
                seAtual {
                    modelo.editar(mesclarTextoDitado(rascunhoAntes, textoFinal))
                    entregarRitmo(textoFinal)
                }
            },
            aoErro = { erro ->
                seAtual {
                    houveErro = true
                    aviso = erro
                    gravando = false
                    ditadoPendente = false
                    if (maosLivres) avancar(EventoMaosLivres.InterrupcaoExterna)
                }
            },
            aoEncerrar = {
                seAtual {
                    gravando = false
                    ditadoPendente = false
                    entregarRitmo()
                    if (maosLivres) {
                        avancar(EventoMaosLivres.DitadoEncerrado(modelo.estado.value.texto, houveErro, fechado))
                        if (estado == EstadoMaosLivres.CONTAGEM_ENVIO) reiniciarContagem()
                    }
                }
            },
        )
    }

    fun pararDitado() {
        reconhecedor.parar()
        gravando = false
    }

    /** Digitar, enviar ou sair da tela interrompe o ditado; o texto já ditado fica no campo. */
    fun interromperDitado() {
        if (!gravando && !ditadoPendente && medidorRitmo == null) return
        // Cancela mesmo após "Parar": o resultado tardio do ditado recolocaria no campo a fala já enviada.
        reconhecedor.cancelar()
        gravando = false
        ditadoPendente = false
        geracaoDitado++
        // Entra antes do envio: o ritmo deste ditado tem de estar na fala que está sendo enviada.
        entregarRitmo()
    }

    fun cancelarDitado() {
        // Descarta o ritmo antes de interromper, para que a interrupção não o entregue.
        medidorRitmo = null
        interromperDitado()
        modelo.editar(rascunhoAntes)
    }

    fun tocarMicrofone() {
        if (gravando) pararDitado() else pedirVoz(paraMaosLivres = false)
    }

    // Modo mãos livres

    fun reiniciarContagem() {
        geracaoContagem++
        restanteContagemMs = duracaoContagemMs
    }

    private fun calar() {
        reiniciarContagem()
        interromperDitado()
        pararLeitura()
    }

    fun pausar(motivo: String? = null) {
        calar()
        avancar(EventoMaosLivres.Pausar)
        motivo?.let { aviso = it }
    }

    /** Pausa só a máquina de turnos; quem chama cuida do áudio. */
    fun pausarTurno() {
        if (maosLivres) avancar(EventoMaosLivres.Pausar)
    }

    fun sairParaTeclado() {
        pausar()
        maosLivres = false
    }

    fun editarContagem() {
        reiniciarContagem()
        interromperDitado()
        avancar(EventoMaosLivres.EditarContagem)
        maosLivres = false
    }

    fun cancelarContagem() {
        reiniciarContagem()
        cancelarDitado()
        avancar(EventoMaosLivres.CancelarContagem)
    }

    fun retomar() = ouvir(EventoMaosLivres.Retomar)

    fun interromperEFalar() {
        if (!fechado) pararLeitura()
        ouvir(EventoMaosLivres.InterromperEFalar)
    }

    private fun ouvir(evento: EventoMaosLivres) {
        if (fechado) return
        aviso = null
        reiniciarContagem()
        avancar(evento)
        iniciarDitado()
    }

    fun alternarMaosLivres() {
        when {
            maosLivres -> sairParaTeclado()
            !fechado && !emEdicao -> pedirVoz(paraMaosLivres = true)
        }
    }

    private fun ligarMaosLivres() {
        ligarMaosLivresAoPermitir = false
        if (fechado || emEdicao) return
        maosLivres = true
        if (leitor.disponivel) leituraAutomatica = true
        avancar(EventoMaosLivres.Ativar(modelo.estado.value.carregando, lendo = lendoId != null, fechado = fechado))
        if (estado == EstadoMaosLivres.OUVINDO) iniciarDitado()
    }

    /** Quando a sessão atinge o fim com o modo ligado. */
    fun aoFechar() {
        if (!maosLivres) return
        reiniciarContagem()
        interromperDitado()
        avancar(EventoMaosLivres.SessaoFechada)
        maosLivres = false
    }

    /** Leva a espera e a chegada da resposta do cliente para a máquina de turnos. */
    fun aoMudarResposta(
        carregando: Boolean,
        houveErro: Boolean,
    ) {
        if (!maosLivres) return
        if (carregando) {
            estado = EstadoMaosLivres.CLIENTE_PENSANDO
        } else if (estado == EstadoMaosLivres.CLIENTE_PENSANDO) {
            if (houveErro) {
                avancar(EventoMaosLivres.ErroRespostaCliente)
            } else if (lendoId == null && (!leituraAutomatica || !leitor.disponivel)) {
                avancar(EventoMaosLivres.RespostaClienteRecebida(fechado, iniciarLeitura = false))
            }
        }
    }

    suspend fun contarEEnviar(enviar: () -> Unit) {
        if (!maosLivres || estado != EstadoMaosLivres.CONTAGEM_ENVIO) return
        // Conta à parte: uma duração nova só vale na próxima contagem.
        var restante = duracaoContagemMs
        restanteContagemMs = restante
        while (restante > 0L) {
            val passo = minOf(PASSO_CONTAGEM_ENVIO_MS, restante)
            delay(passo)
            restante -= passo
            restanteContagemMs = restante
        }
        val atual = modelo.estado.value
        if (maosLivres && estado == EstadoMaosLivres.CONTAGEM_ENVIO && !fechado && !atual.carregando && atual.texto.isNotBlank()) {
            avancar(EventoMaosLivres.ContagemConcluida)
            enviar()
        }
    }

    suspend fun reabrirMicrofone(atrasoMs: Long) {
        if (pedidoReabertura == 0) return
        delay(atrasoMs)
        if (maosLivres && estado == EstadoMaosLivres.CLIENTE_FALANDO && !fechado && !modelo.estado.value.carregando && lendoId == null) {
            estado = EstadoMaosLivres.OUVINDO
            iniciarDitado()
        }
    }

    fun antesDeEnviar() {
        reiniciarContagem()
        interromperDitado()
        geracaoDitado++
        pararLeitura()
    }

    fun aoSairDaFrente() {
        if (maosLivres) {
            pausar()
        } else {
            interromperDitado()
            pararLeitura()
        }
    }

    // Consentimento e permissão

    private fun pedirVoz(paraMaosLivres: Boolean) {
        if (!disponibilidadeCarregada && reconhecedor is ReconhecedorVozAndroid) guardarDisponibilidade(reconhecedor.verificarDisponibilidade())
        if (!ditadoDisponivel) {
            ligarMaosLivresAoPermitir = false
            aviso = "Reconhecimento de voz indisponível neste aparelho. Continue digitando."
            return
        }
        if (!consentimentoCarregado) {
            consentimentoDado = consentimentoDitadoRegistrado(contexto)
            consentimentoCarregado = true
        }
        ligarMaosLivresAoPermitir = paraMaosLivres
        if (consentimentoDado) iniciarComPermissao() else pedindoConsentimento = true
    }

    fun aceitarConsentimento() {
        pedindoConsentimento = false
        consentimentoDado = true
        if (consentimentoInicial == null) registrarConsentimentoDitado(contexto)
        iniciarComPermissao()
    }

    fun recusarConsentimento() {
        pedindoConsentimento = false
        ligarMaosLivresAoPermitir = false
    }

    private fun iniciarComPermissao() {
        val permitido =
            permissaoInicial
                ?: (ContextCompat.checkSelfPermission(contexto, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED)
        if (permitido) aoResponderPermissao(true) else pedirPermissao()
    }

    fun aoResponderPermissao(concedida: Boolean) {
        when {
            !concedida -> {
                ligarMaosLivresAoPermitir = false
                aviso = "Permissão de microfone negada. Continue digitando."
            }
            ligarMaosLivresAoPermitir -> ligarMaosLivres()
            else -> iniciarDitado()
        }
    }
}

/** Liga [voz] ao ciclo de vida, à permissão do Android e às mudanças da conversa. */
@Composable
internal fun EfeitosVoz(
    voz: ControleVoz,
    tela: EstadoTelaConversa,
    limiteFalas: Int,
    atrasoReaberturaMs: Long,
    enviar: () -> Unit,
) {
    val contexto = LocalContext.current
    val permissao = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission(), voz::aoResponderPermissao)
    SideEffect { voz.pedirPermissao = { permissao.launch(Manifest.permission.RECORD_AUDIO) } }
    // Em segundo plano, microfone e leitura param; o texto já ditado continua no campo.
    LifecycleEventEffect(Lifecycle.Event.ON_STOP) { voz.aoSairDaFrente() }

    if (voz.maosLivres) {
        DisposableEffect(voz, contexto) {
            val receptor =
                object : BroadcastReceiver() {
                    override fun onReceive(
                        context: Context?,
                        intent: Intent?,
                    ) {
                        if (intent?.action == AudioManager.ACTION_AUDIO_BECOMING_NOISY && voz.maosLivres) {
                            voz.pausar("Fone desconectado. Modo mãos livres pausado.")
                        }
                    }
                }
            val app = contexto.applicationContext
            val filtro = IntentFilter(AudioManager.ACTION_AUDIO_BECOMING_NOISY)
            val registro = runCatching { ContextCompat.registerReceiver(app, receptor, filtro, ContextCompat.RECEIVER_NOT_EXPORTED) }
            onDispose { if (registro.isSuccess) runCatching { app.unregisterReceiver(receptor) } }
        }
    }

    val fechado = !tela.carregando && tela.sessao.fechada(tela.sessao.limiteDeFalas(limiteFalas))
    val ultima = tela.sessao.mensagens.lastOrNull()
    LaunchedEffect(voz) { voz.carregarPreferencias() }
    LaunchedEffect(voz, voz.maosLivres, voz.estado, voz.geracaoContagem) { voz.contarEEnviar(enviar) }
    LaunchedEffect(voz, voz.pedidoReabertura) { voz.reabrirMicrofone(atrasoReaberturaMs) }
    LaunchedEffect(voz, fechado) { if (fechado) voz.aoFechar() }
    LaunchedEffect(tela.avisoDadosReais, voz.maosLivres) {
        if (tela.avisoDadosReais != null && voz.maosLivres) voz.sairParaTeclado()
    }
    LaunchedEffect(tela.carregando, tela.erro, voz.lendoId, voz.maosLivres) { voz.aoMudarResposta(tela.carregando, tela.erro != null) }
    LaunchedEffect(ultima?.id, voz.leituraAutomatica) { ultima?.let(voz::aoChegarMensagem) }
}
