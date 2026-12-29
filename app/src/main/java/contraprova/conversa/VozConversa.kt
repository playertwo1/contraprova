package contraprova.conversa

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioManager
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import androidx.core.content.ContextCompat
import contraprova.dados.VELOCIDADE_LEITURA_PADRAO
import java.util.Locale

private const val PREFS_VOZ = "contraprova_voz"
private const val CHAVE_CONSENTIMENTO_DITADO = "consentimento_ditado"
private const val CHAVE_RITMO_AUTORIZADO = "ritmo_autorizado"
private const val ERRO_LEITURA = "Não foi possível ler a mensagem em voz alta."
private const val LIMITE_PAUSA_MS = 2000L

internal const val DURACAO_CONTAGEM_ENVIO_MS = 2_000L
internal const val PASSO_CONTAGEM_ENVIO_MS = 50L
internal const val ATRASO_REABERTURA_MICROFONE_MS = 250L

/** Estados explícitos do turno contínuo no modo mãos livres. */
internal enum class EstadoMaosLivres {
    OUVINDO,
    CONTAGEM_ENVIO,
    CLIENTE_PENSANDO,
    CLIENTE_FALANDO,
    PAUSADO,
}

/** Eventos que conduzem as transições do modo mãos livres. */
internal sealed interface EventoMaosLivres {
    data class Ativar(
        val carregando: Boolean = false,
        val lendo: Boolean = false,
        val fechado: Boolean = false,
    ) : EventoMaosLivres

    data class DitadoEncerrado(
        val textoAtual: String,
        val houveErro: Boolean = false,
        val fechado: Boolean = false,
    ) : EventoMaosLivres

    data object ContagemConcluida : EventoMaosLivres

    data object EditarContagem : EventoMaosLivres

    data object CancelarContagem : EventoMaosLivres

    data class RespostaClienteRecebida(
        val fechado: Boolean,
        val iniciarLeitura: Boolean,
    ) : EventoMaosLivres

    data object ErroRespostaCliente : EventoMaosLivres

    data class LeituraConcluida(
        val houveErro: Boolean = false,
        val fechado: Boolean = false,
    ) : EventoMaosLivres

    data object InterromperEFalar : EventoMaosLivres

    data object Pausar : EventoMaosLivres

    data object Retomar : EventoMaosLivres

    data object InterrupcaoExterna : EventoMaosLivres

    data object SessaoFechada : EventoMaosLivres
}

/** Calcula o próximo estado da máquina de turnos do modo mãos livres. */
internal fun proximoEstadoMaosLivres(
    estadoAtual: EstadoMaosLivres,
    evento: EventoMaosLivres,
): EstadoMaosLivres =
    when (evento) {
        is EventoMaosLivres.Ativar ->
            when {
                evento.fechado -> EstadoMaosLivres.PAUSADO
                evento.carregando -> EstadoMaosLivres.CLIENTE_PENSANDO
                evento.lendo -> EstadoMaosLivres.CLIENTE_FALANDO
                else -> EstadoMaosLivres.OUVINDO
            }
        is EventoMaosLivres.DitadoEncerrado ->
            if (estadoAtual != EstadoMaosLivres.OUVINDO || evento.houveErro || evento.fechado || evento.textoAtual.isBlank()) {
                EstadoMaosLivres.PAUSADO
            } else {
                EstadoMaosLivres.CONTAGEM_ENVIO
            }
        EventoMaosLivres.ContagemConcluida ->
            if (estadoAtual == EstadoMaosLivres.CONTAGEM_ENVIO) {
                EstadoMaosLivres.CLIENTE_PENSANDO
            } else {
                estadoAtual
            }
        EventoMaosLivres.EditarContagem,
        EventoMaosLivres.CancelarContagem,
        EventoMaosLivres.ErroRespostaCliente,
        EventoMaosLivres.Pausar,
        EventoMaosLivres.InterrupcaoExterna,
        EventoMaosLivres.SessaoFechada,
        -> EstadoMaosLivres.PAUSADO
        is EventoMaosLivres.RespostaClienteRecebida ->
            if (evento.fechado || !evento.iniciarLeitura) {
                EstadoMaosLivres.PAUSADO
            } else {
                EstadoMaosLivres.CLIENTE_FALANDO
            }
        is EventoMaosLivres.LeituraConcluida ->
            if (estadoAtual == EstadoMaosLivres.CLIENTE_FALANDO && !evento.houveErro && !evento.fechado) {
                EstadoMaosLivres.OUVINDO
            } else {
                EstadoMaosLivres.PAUSADO
            }
        EventoMaosLivres.InterromperEFalar,
        EventoMaosLivres.Retomar,
        -> EstadoMaosLivres.OUVINDO
    }

internal fun segundosRestantesContagem(restanteMs: Long): Int = ((restanteMs.coerceAtLeast(1L) + 999L) / 1_000L).toInt()

internal fun progressoContagemEnvio(
    restanteMs: Long,
    totalMs: Long = DURACAO_CONTAGEM_ENVIO_MS,
): Float {
    if (totalMs <= 0L) return 0f
    return (restanteMs.toFloat() / totalMs.toFloat()).coerceIn(0f, 1f)
}

internal fun rotuloEstadoMaosLivres(
    estado: EstadoMaosLivres,
    restanteContagemMs: Long = DURACAO_CONTAGEM_ENVIO_MS,
): String =
    when (estado) {
        EstadoMaosLivres.OUVINDO -> "Ouvindo"
        EstadoMaosLivres.CONTAGEM_ENVIO -> "Enviando em ${segundosRestantesContagem(restanteContagemMs)}s"
        EstadoMaosLivres.CLIENTE_PENSANDO -> "Cliente pensando"
        EstadoMaosLivres.CLIENTE_FALANDO -> "Cliente falando"
        EstadoMaosLivres.PAUSADO -> "Pausado"
    }

/** Combina o texto que já estava no rascunho com o trecho transcrito pelo ditado. */
internal fun mesclarTextoDitado(
    rascunhoAnterior: String,
    ditado: String,
): String {
    val limpo = ditado.trim()
    if (limpo.isEmpty()) return rascunhoAnterior
    val base = rascunhoAnterior.trimEnd()
    return if (base.isEmpty()) limpo else "$base $limpo"
}

/** Explica ao usuário se o reconhecimento de voz disponível no aparelho é local ou remoto. */
internal fun textoConsentimentoDitado(reconhecimentoLocalDisponivel: Boolean): String =
    if (reconhecimentoLocalDisponivel) {
        "O ditado usa o reconhecimento de voz do próprio Android em português (pt-BR), com processamento local disponível neste aparelho. O áudio não é gravado nem salvo no backup; apenas o texto que você revisar e enviar entra na conversa."
    } else {
        "O ditado usa o serviço de reconhecimento de voz configurado no Android em português (pt-BR), que pode enviar o áudio aos servidores do provedor do sistema para transcrição. O Contraprova não grava áudio nem salva gravações no backup; apenas o texto que você revisar e enviar entra na conversa."
    }

internal fun mensagemErroReconhecimento(codigoErro: Int): String =
    when (codigoErro) {
        SpeechRecognizer.ERROR_AUDIO -> "Não foi possível capturar o áudio do microfone. Continue digitando."
        SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS -> "Permissão de microfone necessária para ditar. Continue digitando."
        SpeechRecognizer.ERROR_NETWORK,
        SpeechRecognizer.ERROR_NETWORK_TIMEOUT,
        -> "Sem conexão para o serviço de voz do Android. Continue digitando."
        SpeechRecognizer.ERROR_NO_MATCH,
        SpeechRecognizer.ERROR_SPEECH_TIMEOUT,
        -> "Não foi possível entender a fala. Tente falar novamente ou continue digitando."
        SpeechRecognizer.ERROR_RECOGNIZER_BUSY -> "O microfone está ocupado no momento. Tente novamente em instantes."
        else -> "Não foi possível usar o ditado neste aparelho. Continue digitando."
    }

/**
 * Mede o ritmo de um ditado pelos textos parciais do reconhecedor; não guarda áudio. Use uma instância por ditado.
 * A duração vai do primeiro parcial até a última mudança. Pausa é um intervalo de 2 s ou mais entre dois textos diferentes.
 */
internal class MedidorRitmo(
    private val agora: () -> Long,
) {
    private var inicio: Long? = null
    private var ultimaMudanca = 0L
    private var ultimoTexto = ""
    private var pausas = 0

    fun parcial(texto: String) {
        val limpo = texto.trim()
        if (limpo.isEmpty() || limpo == ultimoTexto) return
        val momento = agora()
        if (inicio == null) {
            inicio = momento
        } else if (momento - ultimaMudanca >= LIMITE_PAUSA_MS) {
            pausas++
        }
        ultimoTexto = limpo
        ultimaMudanca = momento
    }

    /** O texto final só conta palavras: ele chega depois da fala, e essa espera não é ritmo. Nulo se não houve parciais. */
    fun encerrar(textoFinal: String? = null): RitmoFala? {
        val comeco = inicio ?: return null
        val texto = textoFinal?.takeIf { it.isNotBlank() } ?: ultimoTexto
        return RitmoFala(
            duracaoMs = ultimaMudanca - comeco,
            palavras = texto.split(Regex("\\s+")).count { it.isNotBlank() },
            pausas = pausas,
        )
    }
}

interface ReconhecedorVoz {
    val disponivel: Boolean
    val reconhecimentoLocalDisponivel: Boolean

    fun iniciar(
        aoParcial: (String) -> Unit,
        aoFinal: (String) -> Unit,
        aoErro: (String) -> Unit,
        aoEncerrar: () -> Unit,
    )

    fun parar()

    fun cancelar()

    fun liberar()
}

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

internal fun consentimentoDitadoRegistrado(context: Context): Boolean =
    context
        .getSharedPreferences(PREFS_VOZ, Context.MODE_PRIVATE)
        .getBoolean(CHAVE_CONSENTIMENTO_DITADO, false)

internal fun registrarConsentimentoDitado(context: Context) {
    context
        .getSharedPreferences(PREFS_VOZ, Context.MODE_PRIVATE)
        .edit()
        .putBoolean(CHAVE_CONSENTIMENTO_DITADO, true)
        .apply()
}

internal fun retirarConsentimentoDitado(context: Context) {
    context
        .getSharedPreferences(PREFS_VOZ, Context.MODE_PRIVATE)
        .edit()
        .remove(CHAVE_CONSENTIMENTO_DITADO)
        .remove(CHAVE_RITMO_AUTORIZADO)
        .apply()
}

/** Padrão falso: o ritmo das falas só é medido e guardado se o usuário autorizar. */
internal fun ritmoAutorizado(context: Context): Boolean =
    context
        .getSharedPreferences(PREFS_VOZ, Context.MODE_PRIVATE)
        .getBoolean(CHAVE_RITMO_AUTORIZADO, false)

internal fun definirRitmoAutorizado(
    context: Context,
    autorizado: Boolean,
) {
    context
        .getSharedPreferences(PREFS_VOZ, Context.MODE_PRIVATE)
        .edit()
        .putBoolean(CHAVE_RITMO_AUTORIZADO, autorizado)
        .apply()
}

internal class ReconhecedorVozAndroid private constructor(
    private val appContext: Context?,
    private val checarLocal: () -> Boolean,
    private val checarRemoto: () -> Boolean,
) : ReconhecedorVoz {
    constructor(context: Context) : this(
        appContext = context.applicationContext,
        checarLocal = {
            Build.VERSION.SDK_INT >= Build.VERSION_CODES.S &&
                SpeechRecognizer.isOnDeviceRecognitionAvailable(context.applicationContext)
        },
        checarRemoto = { SpeechRecognizer.isRecognitionAvailable(context.applicationContext) },
    )

    internal constructor(
        checarLocal: () -> Boolean,
        checarRemoto: () -> Boolean,
    ) : this(appContext = null, checarLocal = checarLocal, checarRemoto = checarRemoto)

    @Volatile private var disponibilidadeVerificada = false

    @Volatile private var localCache = false

    @Volatile private var disponivelCache = false

    override val reconhecimentoLocalDisponivel: Boolean
        get() = verificarDisponibilidade().second

    override val disponivel: Boolean
        get() = verificarDisponibilidade().first

    private var recognizer: SpeechRecognizer? = null

    fun verificarDisponibilidade(): Pair<Boolean, Boolean> {
        if (!disponibilidadeVerificada) {
            val local = checarLocal()
            val disp = local || checarRemoto()
            localCache = local
            disponivelCache = disp
            disponibilidadeVerificada = true
        }
        return disponivelCache to localCache
    }

    override fun iniciar(
        aoParcial: (String) -> Unit,
        aoFinal: (String) -> Unit,
        aoErro: (String) -> Unit,
        aoEncerrar: () -> Unit,
    ) {
        val (podeUsar, usarLocal) = verificarDisponibilidade()
        val ctx = appContext
        if (!podeUsar || ctx == null) {
            aoErro("Reconhecimento de voz indisponível neste aparelho. Continue digitando.")
            aoEncerrar()
            return
        }
        liberar()
        val instancia =
            runCatching {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && usarLocal) {
                    SpeechRecognizer.createOnDeviceSpeechRecognizer(ctx)
                } else {
                    SpeechRecognizer.createSpeechRecognizer(ctx)
                }
            }.getOrNull()
        if (instancia == null) {
            aoErro("Não foi possível iniciar o reconhecimento de voz. Continue digitando.")
            aoEncerrar()
            return
        }
        recognizer = instancia
        instancia.setRecognitionListener(
            object : RecognitionListener {
                override fun onReadyForSpeech(params: Bundle?) = Unit

                override fun onBeginningOfSpeech() = Unit

                override fun onRmsChanged(rmsdB: Float) = Unit

                override fun onBufferReceived(buffer: ByteArray?) = Unit

                override fun onEndOfSpeech() = Unit

                override fun onError(error: Int) {
                    destruirInstancia(instancia)
                    aoErro(mensagemErroReconhecimento(error))
                    aoEncerrar()
                }

                override fun onResults(results: Bundle?) {
                    val texto =
                        results
                            ?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                            ?.firstOrNull()
                            .orEmpty()
                    destruirInstancia(instancia)
                    if (texto.isNotBlank()) aoFinal(texto)
                    aoEncerrar()
                }

                override fun onPartialResults(partialResults: Bundle?) {
                    val texto =
                        partialResults
                            ?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                            ?.firstOrNull()
                            .orEmpty()
                    if (texto.isNotBlank()) aoParcial(texto)
                }

                override fun onEvent(
                    eventType: Int,
                    params: Bundle?,
                ) = Unit
            },
        )
        val intent =
            Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
                putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                putExtra(RecognizerIntent.EXTRA_LANGUAGE, "pt-BR")
                putExtra(RecognizerIntent.EXTRA_LANGUAGE_PREFERENCE, "pt-BR")
                putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
                putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 1)
            }
        runCatching {
            instancia.startListening(intent)
        }.onFailure {
            destruirInstancia(instancia)
            aoErro("Não foi possível iniciar o reconhecimento de voz. Continue digitando.")
            aoEncerrar()
        }
    }

    override fun parar() {
        runCatching { recognizer?.stopListening() }
    }

    override fun cancelar() {
        val atual = recognizer ?: return
        recognizer = null
        runCatching {
            atual.cancel()
            atual.destroy()
        }
    }

    override fun liberar() {
        cancelar()
    }

    private fun destruirInstancia(instancia: SpeechRecognizer) {
        if (recognizer === instancia) {
            recognizer = null
        }
        runCatching { instancia.destroy() }
    }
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
        if (Looper.myLooper() == Looper.getMainLooper()) {
            acao()
        } else {
            principal.post(acao)
        }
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
                idioma != null &&
                    idioma != TextToSpeech.LANG_MISSING_DATA &&
                    idioma != TextToSpeech.LANG_NOT_SUPPORTED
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
