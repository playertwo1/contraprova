package contraprova.conversa

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioManager
import android.os.Handler
import android.os.Looper
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import androidx.core.content.ContextCompat
import contraprova.dados.VELOCIDADE_LEITURA_PADRAO
import java.util.Locale

private const val ERRO_LEITURA = "Não foi possível ler a mensagem em voz alta."

interface LeitorVoz {
    val disponivel: Boolean

    fun falar(
        mensagemId: String,
        texto: String,
        aoTerminar: () -> Unit,
        aoErro: (String) -> Unit,
        velocidade: Float = VELOCIDADE_LEITURA_PADRAO,
    )

    fun parar()

    fun liberar()
}

internal interface ControladorFocoLeitura {
    fun assumir(aoPerder: (String) -> Unit): Boolean

    fun soltar()
}

internal interface MotorTts {
    fun definirIdioma(locale: Locale): Int?

    fun definirVelocidade(velocidade: Float): Int

    fun registrarProgresso(
        aoTerminar: (String?) -> Unit,
        aoErro: (String?) -> Unit,
    )

    fun falar(
        texto: String,
        utteranceId: String,
    ): Int

    fun parar()

    fun encerrar()
}

/**
 * Guarda o foco de áudio enquanto a voz lê. Perder o foco ou desconectar o fone avisa uma vez e solta tudo.
 */
internal class FocoLeitura(
    context: Context,
) : ControladorFocoLeitura {
    private val appContext = context.applicationContext
    private val audioManager: AudioManager = appContext.getSystemService(AudioManager::class.java)
    private val principal = Handler(Looper.getMainLooper())
    private var pedido: AudioFocusRequest? = null
    private var receptor: BroadcastReceiver? = null
    private var aoPerderAtual: ((String) -> Unit)? = null
    private var geracao = 0

    @Synchronized
    override fun assumir(aoPerder: (String) -> Unit): Boolean {
        soltar()
        val geracaoDoPedido = geracao
        val novoPedido =
            AudioFocusRequest
                .Builder(AudioManager.AUDIOFOCUS_GAIN_TRANSIENT)
                .setAudioAttributes(
                    AudioAttributes
                        .Builder()
                        .setUsage(AudioAttributes.USAGE_ASSISTANT)
                        .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                        .build(),
                ).setOnAudioFocusChangeListener({ mudanca -> aoMudarFoco(geracaoDoPedido, mudanca) }, principal)
                .build()
        if (audioManager.requestAudioFocus(novoPedido) != AudioManager.AUDIOFOCUS_REQUEST_GRANTED) return false
        val novoReceptor =
            object : BroadcastReceiver() {
                override fun onReceive(
                    context: Context?,
                    intent: Intent?,
                ) {
                    if (intent?.action == AudioManager.ACTION_AUDIO_BECOMING_NOISY) tratarFoneDesconectado()
                }
            }
        ContextCompat.registerReceiver(
            appContext,
            novoReceptor,
            IntentFilter(AudioManager.ACTION_AUDIO_BECOMING_NOISY),
            ContextCompat.RECEIVER_NOT_EXPORTED,
        )
        pedido = novoPedido
        receptor = novoReceptor
        aoPerderAtual = aoPerder
        return true
    }

    @Synchronized
    override fun soltar() {
        geracao++
        aoPerderAtual = null
        pedido?.let { runCatching { audioManager.abandonAudioFocusRequest(it) } }
        pedido = null
        receptor?.let { runCatching { appContext.unregisterReceiver(it) } }
        receptor = null
    }

    internal fun tratarFoneDesconectado() {
        avisarPerda(null, "Fone desconectado. A leitura parou.")
    }

    private fun aoMudarFoco(
        geracaoDoPedido: Int,
        mudanca: Int,
    ) {
        if (mudanca != AudioManager.AUDIOFOCUS_LOSS && mudanca != AudioManager.AUDIOFOCUS_LOSS_TRANSIENT) return
        avisarPerda(geracaoDoPedido, "Leitura interrompida por outro áudio.")
    }

    private fun avisarPerda(
        geracaoDoPedido: Int?,
        motivo: String,
    ) {
        // Chamado fora da trava: o aviso pode mexer na UI ou no TTS.
        val aviso = tirarAviso(geracaoDoPedido) ?: return
        aviso(motivo)
    }

    @Synchronized
    private fun tirarAviso(geracaoDoPedido: Int?): ((String) -> Unit)? {
        if (geracaoDoPedido != null && geracaoDoPedido != geracao) return null
        val aviso = aoPerderAtual ?: return null
        soltar()
        return aviso
    }
}

private fun criarDespachantePrincipal(): (() -> Unit) -> Unit {
    val principal = Handler(Looper.getMainLooper())
    return { acao ->
        if (Looper.myLooper() == Looper.getMainLooper()) acao() else principal.post(acao)
    }
}

private fun criarMotorTtsAndroid(
    appContext: Context,
    aoIniciar: (Int) -> Unit,
): MotorTts {
    val tts = TextToSpeech(appContext) { status -> aoIniciar(status) }
    return object : MotorTts {
        override fun definirIdioma(locale: Locale): Int = tts.setLanguage(locale)

        override fun definirVelocidade(velocidade: Float): Int = tts.setSpeechRate(velocidade)

        override fun registrarProgresso(
            aoTerminar: (String?) -> Unit,
            aoErro: (String?) -> Unit,
        ) {
            tts.setOnUtteranceProgressListener(
                object : UtteranceProgressListener() {
                    override fun onStart(utteranceId: String?) = Unit

                    override fun onStop(
                        utteranceId: String?,
                        interrupted: Boolean,
                    ) = aoTerminar(utteranceId)

                    override fun onDone(utteranceId: String?) = aoTerminar(utteranceId)

                    @Deprecated("Deprecated in Java")
                    override fun onError(utteranceId: String?) = aoErro(utteranceId)

                    override fun onError(
                        utteranceId: String?,
                        errorCode: Int,
                    ) = aoErro(utteranceId)
                },
            )
        }

        override fun falar(
            texto: String,
            utteranceId: String,
        ): Int = tts.speak(texto, TextToSpeech.QUEUE_FLUSH, null, utteranceId)

        override fun parar() {
            tts.stop()
        }

        override fun encerrar() {
            tts.shutdown()
        }
    }
}

internal class LeitorVozAndroid internal constructor(
    private val criarFoco: () -> ControladorFocoLeitura,
    private val despacharPrincipal: (() -> Unit) -> Unit,
    private val criarMotor: ((Int) -> Unit) -> MotorTts?,
) : LeitorVoz {
    constructor(context: Context) : this(
        criarFoco = { FocoLeitura(context.applicationContext) },
        despacharPrincipal = criarDespachantePrincipal(),
        criarMotor = { aoIniciar -> criarMotorTtsAndroid(context.applicationContext, aoIniciar) },
    )

    private data class PedidoFala(
        val mensagemId: String,
        val texto: String,
        val aoTerminar: () -> Unit,
        val aoErro: (String) -> Unit,
        val velocidade: Float = VELOCIDADE_LEITURA_PADRAO,
    )

    private enum class AcaoFala {
        INDISPONIVEL,
        INICIAR_MOTOR,
        AGUARDAR,
        EXECUTAR,
    }

    private val trava = Any()
    private val localePtBr =
        Locale
            .Builder()
            .setLanguage("pt")
            .setRegion("BR")
            .build()

    private var foco: ControladorFocoLeitura? = null
    private var tts: MotorTts? = null
    private var inicializacaoTentada = false
    private var statusInitPendente: Int? = null
    private var pronto = false
    private var falhaInit = false
    private var liberado = false
    private var pendente: PedidoFala? = null
    private var utteranceAtual: String? = null
    private var aoTerminarAtual: (() -> Unit)? = null
    private var aoErroAtual: ((String) -> Unit)? = null
    private var sequenciaFala = 0

    override val disponivel: Boolean
        get() = synchronized(trava) { !liberado && !falhaInit }

    private fun obterFoco(): ControladorFocoLeitura {
        synchronized(trava) {
            foco?.let { return it }
        }
        val novo = criarFoco()
        synchronized(trava) {
            foco?.let { return it }
            foco = novo
            return novo
        }
    }

    private fun iniciarMotor() {
        val instancia = runCatching { criarMotor { status -> aoIniciarMotor(status) } }.getOrNull()
        if (instancia != null) {
            runCatching {
                instancia.registrarProgresso(
                    aoTerminar = { utteranceId -> encerrarFala(utteranceId) },
                    aoErro = { utteranceId -> encerrarFala(utteranceId, ERRO_LEITURA) },
                )
            }
        }
        var statusPendente: Int? = null
        var deveEncerrar = false
        var pedidoFalho: PedidoFala? = null
        synchronized(trava) {
            if (liberado) {
                deveEncerrar = instancia != null
                pendente = null
            } else if (instancia == null) {
                falhaInit = true
                pedidoFalho = pendente
                pendente = null
            } else {
                tts = instancia
                statusPendente = statusInitPendente
                statusInitPendente = null
            }
        }
        if (deveEncerrar) {
            runCatching { instancia?.encerrar() }
        } else if (pedidoFalho != null) {
            despacharCallbacks(
                pedidoFalho.aoErro,
                "Leitura em voz alta em português (pt-BR) indisponível neste aparelho.",
                pedidoFalho.aoTerminar,
            )
        } else {
            statusPendente?.let { processarInicializacao(it) }
        }
    }

    override fun falar(
        mensagemId: String,
        texto: String,
        aoTerminar: () -> Unit,
        aoErro: (String) -> Unit,
        velocidade: Float,
    ) {
        val pedido = PedidoFala(mensagemId, texto, aoTerminar, aoErro, velocidade)
        val acao =
            synchronized(trava) {
                when {
                    liberado || falhaInit -> AcaoFala.INDISPONIVEL
                    !inicializacaoTentada -> {
                        inicializacaoTentada = true
                        pendente = pedido
                        AcaoFala.INICIAR_MOTOR
                    }
                    tts == null || !pronto -> {
                        pendente = pedido
                        AcaoFala.AGUARDAR
                    }
                    else -> AcaoFala.EXECUTAR
                }
            }
        when (acao) {
            AcaoFala.INDISPONIVEL ->
                despacharCallbacks(
                    aoErro,
                    "Leitura em voz alta em português (pt-BR) indisponível neste aparelho.",
                    aoTerminar,
                )
            AcaoFala.INICIAR_MOTOR -> iniciarMotor()
            AcaoFala.AGUARDAR -> Unit
            AcaoFala.EXECUTAR -> executarFala(pedido)
        }
    }

    private fun aoIniciarMotor(status: Int) {
        val podeProcessar =
            synchronized(trava) {
                if (liberado) return
                if (tts == null) {
                    statusInitPendente = status
                    false
                } else {
                    true
                }
            }
        if (podeProcessar) {
            processarInicializacao(status)
        }
    }

    private fun processarInicializacao(status: Int) {
        val motorAtual =
            synchronized(trava) {
                if (liberado) return
                tts
            } ?: return

        val suportado =
            if (status == TextToSpeech.SUCCESS) {
                val idioma = runCatching { motorAtual.definirIdioma(localePtBr) }.getOrNull()
                idioma != null && idioma != TextToSpeech.LANG_MISSING_DATA && idioma != TextToSpeech.LANG_NOT_SUPPORTED
            } else {
                false
            }

        val pedido: PedidoFala?
        synchronized(trava) {
            if (liberado) return
            pronto = suportado
            falhaInit = !suportado
            pedido = pendente
            pendente = null
        }

        if (pedido != null) {
            if (suportado) {
                executarFala(pedido)
            } else {
                val mensagemErro =
                    if (status == TextToSpeech.SUCCESS) {
                        "Voz em português (pt-BR) indisponível neste aparelho."
                    } else {
                        "Leitura em voz alta indisponível neste aparelho."
                    }
                despacharCallbacks(pedido.aoErro, mensagemErro, pedido.aoTerminar)
            }
        }
    }

    /** Terminou, falhou ou foi parada pelo sistema. Callback de uma fala anterior é ignorado. */
    private fun encerrarFala(
        utteranceId: String?,
        erro: String? = null,
    ) {
        if (utteranceId == null) return
        val encerramento =
            synchronized(trava) {
                if (utteranceId != utteranceAtual) return
                val aoErro = aoErroAtual
                val aoTerminar = aoTerminarAtual
                utteranceAtual = null
                aoTerminarAtual = null
                aoErroAtual = null
                Triple(foco, aoErro, aoTerminar)
            }
        encerramento.first?.soltar()
        despacharCallbacks(encerramento.second, erro, encerramento.third)
    }

    private fun executarFala(pedido: PedidoFala) {
        val preparacao =
            synchronized(trava) {
                val motorAtual = tts
                if (liberado || !pronto || motorAtual == null) {
                    null
                } else {
                    // Id único por chamada: o callback de uma fala anterior não pode encerrar a nova.
                    sequenciaFala++
                    val idFala = "${pedido.mensagemId}#$sequenciaFala"
                    utteranceAtual = idFala
                    aoTerminarAtual = pedido.aoTerminar
                    aoErroAtual = pedido.aoErro
                    motorAtual to idFala
                }
            } ?: return

        val (motorAtual, idFala) = preparacao
        val focoAtual = obterFoco()
        if (!focoAtual.assumir { motivo -> interromperPorPerdaDeFoco(idFala, motivo) }) {
            val callbacks =
                synchronized(trava) {
                    if (utteranceAtual != idFala) return
                    val aoErro = aoErroAtual
                    val aoTerminar = aoTerminarAtual
                    utteranceAtual = null
                    aoTerminarAtual = null
                    aoErroAtual = null
                    aoErro to aoTerminar
                }
            runCatching { motorAtual.parar() }
            despacharCallbacks(
                callbacks.first,
                "Outro app está usando o áudio. Tente ouvir depois.",
                callbacks.second,
            )
            return
        }

        val deveFalar: Boolean
        val deveSoltarFoco: Boolean
        synchronized(trava) {
            deveFalar = !liberado && utteranceAtual == idFala && tts === motorAtual
            deveSoltarFoco = !deveFalar && (liberado || utteranceAtual == null)
        }
        if (!deveFalar) {
            if (deveSoltarFoco) {
                focoAtual.soltar()
            }
            return
        }

        runCatching { motorAtual.definirVelocidade(pedido.velocidade) }
        val resultado = runCatching { motorAtual.falar(pedido.texto, idFala) }.getOrDefault(TextToSpeech.ERROR)
        if (resultado != TextToSpeech.SUCCESS) {
            encerrarFala(idFala, ERRO_LEITURA)
        }
    }

    private fun interromperPorPerdaDeFoco(
        idFala: String,
        motivo: String,
    ) {
        val (motorAtual, focoAtual, callbacks) =
            synchronized(trava) {
                if (utteranceAtual != idFala) return
                val aoErro = aoErroAtual
                val aoTerminar = aoTerminarAtual
                utteranceAtual = null
                aoTerminarAtual = null
                aoErroAtual = null
                Triple(tts, foco, aoErro to aoTerminar)
            }
        runCatching { motorAtual?.parar() }
        focoAtual?.soltar()
        despacharCallbacks(callbacks.first, motivo, callbacks.second)
    }

    override fun parar() {
        val (motorAtual, focoAtual) =
            synchronized(trava) {
                pendente = null
                utteranceAtual = null
                aoTerminarAtual = null
                aoErroAtual = null
                tts to foco
            }
        runCatching { motorAtual?.parar() }
        focoAtual?.soltar()
    }

    override fun liberar() {
        val (motorAtual, focoAtual) =
            synchronized(trava) {
                liberado = true
                pronto = false
                pendente = null
                utteranceAtual = null
                aoTerminarAtual = null
                aoErroAtual = null
                val atual = tts
                tts = null
                atual to foco
            }
        runCatching { motorAtual?.parar() }
        focoAtual?.soltar()
        runCatching { motorAtual?.encerrar() }
    }

    private fun despacharCallbacks(
        aoErro: ((String) -> Unit)?,
        erro: String?,
        aoTerminar: (() -> Unit)?,
    ) {
        if (aoErro == null && aoTerminar == null) return
        despacharPrincipal {
            if (erro != null) {
                aoErro?.invoke(erro)
            }
            aoTerminar?.invoke()
        }
    }
}
