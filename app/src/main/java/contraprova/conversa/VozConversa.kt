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
import java.util.Locale

private const val PREFS_VOZ = "contraprova_voz"
private const val CHAVE_CONSENTIMENTO_DITADO = "consentimento_ditado"
private const val CHAVE_RITMO_AUTORIZADO = "ritmo_autorizado"
private const val ERRO_LEITURA = "Não foi possível ler a mensagem em voz alta."
private const val LIMITE_PAUSA_MS = 2000L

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

/**
 * Guarda o foco de áudio enquanto a voz lê. Perder o foco ou desconectar o fone avisa uma vez e solta tudo.
 */
internal class FocoLeitura(
    context: Context,
) {
    private val appContext = context.applicationContext
    private val audioManager: AudioManager = appContext.getSystemService(AudioManager::class.java)
    private val principal = Handler(Looper.getMainLooper())
    private var pedido: AudioFocusRequest? = null
    private var receptor: BroadcastReceiver? = null
    private var aoPerderAtual: ((String) -> Unit)? = null
    private var geracao = 0

    @Synchronized
    fun assumir(aoPerder: (String) -> Unit): Boolean {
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
    fun soltar() {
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

internal class LeitorVozAndroid internal constructor(
    private val criarFoco: () -> FocoLeitura,
    private val criarTts: (TextToSpeech.OnInitListener) -> TextToSpeech?,
) : LeitorVoz {
    constructor(context: Context) : this(
        criarFoco = { FocoLeitura(context.applicationContext) },
        criarTts = { listener ->
            runCatching { TextToSpeech(context.applicationContext, listener) }.getOrNull()
        },
    )

    private var foco: FocoLeitura? = null
    private var tts: TextToSpeech? = null
    private var inicializacaoTentada = false
    private var pronto = false
    private var falhaInit = false
    private var liberado = false
    private var pendente: Triple<String, String, Pair<() -> Unit, (String) -> Unit>>? = null
    private var aoTerminarAtual: (() -> Unit)? = null
    private var aoErroAtual: ((String) -> Unit)? = null

    @Volatile private var utteranceAtual: String? = null
    private var sequenciaFala = 0
    private val localePtBr =
        Locale
            .Builder()
            .setLanguage("pt")
            .setRegion("BR")
            .build()

    override val disponivel: Boolean
        get() = !falhaInit && !liberado

    private fun garantirFoco(): FocoLeitura = foco ?: criarFoco().also { foco = it }

    private fun iniciarTtsSeNecessario(): Boolean {
        if (inicializacaoTentada) return tts != null && !falhaInit
        inicializacaoTentada = true
        val instancia =
            criarTts { status ->
                val atual = tts
                if (liberado) {
                    pendente = null
                    runCatching { atual?.shutdown() }
                    tts = null
                    return@criarTts
                }
                if (status == TextToSpeech.SUCCESS) {
                    val idioma = atual?.setLanguage(localePtBr)
                    val suportado =
                        idioma != TextToSpeech.LANG_MISSING_DATA &&
                            idioma != TextToSpeech.LANG_NOT_SUPPORTED
                    pronto = suportado
                    falhaInit = !suportado
                    val pedido = pendente
                    pendente = null
                    if (pedido != null) {
                        if (suportado) {
                            executarFala(pedido.first, pedido.second, pedido.third.first, pedido.third.second)
                        } else {
                            pedido.third.second("Voz em português (pt-BR) indisponível neste aparelho.")
                            pedido.third.first()
                        }
                    }
                } else {
                    falhaInit = true
                    val pedido = pendente
                    pendente = null
                    pedido?.third?.second?.invoke("Leitura em voz alta indisponível neste aparelho.")
                    pedido?.third?.first?.invoke()
                }
            }
        if (instancia == null) {
            falhaInit = true
            return false
        }
        if (liberado) {
            runCatching { instancia.shutdown() }
            return false
        }
        instancia.setOnUtteranceProgressListener(
            object : UtteranceProgressListener() {
                override fun onStart(utteranceId: String?) = Unit

                override fun onStop(
                    utteranceId: String?,
                    interrupted: Boolean,
                ) = encerrarFala(utteranceId)

                override fun onDone(utteranceId: String?) = encerrarFala(utteranceId)

                @Deprecated("Deprecated in Java")
                override fun onError(utteranceId: String?) = encerrarFala(utteranceId, ERRO_LEITURA)

                override fun onError(
                    utteranceId: String?,
                    errorCode: Int,
                ) = encerrarFala(utteranceId, ERRO_LEITURA)
            },
        )
        tts = instancia
        return true
    }

    override fun falar(
        mensagemId: String,
        texto: String,
        aoTerminar: () -> Unit,
        aoErro: (String) -> Unit,
    ) {
        if (liberado || falhaInit) {
            aoErro("Leitura em voz alta em português (pt-BR) indisponível neste aparelho.")
            aoTerminar()
            return
        }
        if (!inicializacaoTentada) {
            pendente = Triple(mensagemId, texto, aoTerminar to aoErro)
            if (!iniciarTtsSeNecessario()) {
                pendente = null
                aoErro("Leitura em voz alta em português (pt-BR) indisponível neste aparelho.")
                aoTerminar()
            }
            return
        }
        if (tts == null || falhaInit) {
            aoErro("Leitura em voz alta em português (pt-BR) indisponível neste aparelho.")
            aoTerminar()
            return
        }
        if (!pronto) {
            pendente = Triple(mensagemId, texto, aoTerminar to aoErro)
            return
        }
        executarFala(mensagemId, texto, aoTerminar, aoErro)
    }

    /** Terminou, falhou ou foi parada pelo sistema. Callback de uma fala anterior é ignorado. */
    private fun encerrarFala(
        utteranceId: String?,
        erro: String? = null,
    ) {
        if (utteranceId == null || utteranceId != utteranceAtual) return
        utteranceAtual = null
        foco?.soltar()
        erro?.let { aoErroAtual?.invoke(it) }
        aoTerminarAtual?.invoke()
    }

    private fun executarFala(
        mensagemId: String,
        texto: String,
        aoTerminar: () -> Unit,
        aoErro: (String) -> Unit,
    ) {
        if (!garantirFoco().assumir { motivo -> interromperPorPerdaDeFoco(motivo) }) {
            aoErro("Outro app está usando o áudio. Tente ouvir depois.")
            aoTerminar()
            return
        }
        aoTerminarAtual = aoTerminar
        aoErroAtual = aoErro
        // Id único por chamada: o callback de uma fala anterior não pode encerrar a nova.
        sequenciaFala++
        val idFala = "$mensagemId#$sequenciaFala"
        utteranceAtual = idFala
        val resultado = tts?.speak(texto, TextToSpeech.QUEUE_FLUSH, null, idFala)
        if (resultado != TextToSpeech.SUCCESS) {
            encerrarFala(idFala, ERRO_LEITURA)
        }
    }

    private fun interromperPorPerdaDeFoco(motivo: String) {
        val aoErroDaFala = aoErroAtual
        val aoTerminarDaFala = aoTerminarAtual
        parar()
        aoErroDaFala?.invoke(motivo)
        aoTerminarDaFala?.invoke()
    }

    override fun parar() {
        pendente = null
        utteranceAtual = null
        tts?.let { runCatching { it.stop() } }
        aoTerminarAtual = null
        aoErroAtual = null
        foco?.soltar()
    }

    override fun liberar() {
        liberado = true
        parar()
        tts?.let { runCatching { it.shutdown() } }
        tts = null
    }
}
