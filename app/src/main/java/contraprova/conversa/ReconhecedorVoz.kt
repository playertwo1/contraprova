package contraprova.conversa

import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer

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
