package contraprova.progresso

import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import contraprova.dados.RegistroFalhas
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

/** Trechos menores que isto são ruído de rotação ou troca de tela e não são gravados. */
internal const val TRECHO_MINIMO_MS = 1_000L

/** Intervalo em que o trecho aberto é gravado, para não perder a sessão se o processo for encerrado. */
internal const val INTERVALO_DESCARGA_MS = 60_000L

/**
 * Mede o tempo em primeiro plano de uma sessão (B07). Cada saída do primeiro plano fecha um trecho;
 * [descarregar] fecha o trecho aberto e abre outro no mesmo instante, sem lacuna.
 * A regra de pausa vive em [tempoAtivoMs]: o medidor só registra o que ficou em primeiro plano.
 * Perder o processo custa no máximo [INTERVALO_DESCARGA_MS] de tempo.
 */
class MedidorTempoAtivo(
    private val agora: () -> Long = System::currentTimeMillis,
    private val emitir: (TrechoAtivo) -> Unit,
) {
    private var abertoDesde: Long? = null

    @Synchronized fun entrarEmPrimeiroPlano() {
        if (abertoDesde == null) abertoDesde = agora()
    }

    @Synchronized fun sairDoPrimeiroPlano() = fechar(reabrir = false)

    @Synchronized fun descarregar() = fechar(reabrir = true)

    private fun fechar(reabrir: Boolean) {
        val inicio = abertoDesde ?: return
        val fim = agora()
        if (fim - inicio >= TRECHO_MINIMO_MS) {
            emitir(TrechoAtivo(inicio, fim))
            abertoDesde = if (reabrir) fim else null
        } else {
            abertoDesde = if (reabrir) inicio else null
        }
    }
}

/** Grava os trechos fora da thread principal e fora do ciclo de vida da tela, que pode sumir antes do último trecho. */
internal object EscritaTempo {
    private val escopo = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    fun gravar(
        sessaoId: String,
        trecho: TrechoAtivo,
    ) {
        escopo.launch {
            try {
                servicoGlobal()?.registrarTrecho(sessaoId, trecho)
            } catch (
                e: Exception,
            ) {
                RegistroFalhas.registrar("gravar tempo ativo", e)
            }
        }
    }

    fun periodicamente(acao: () -> Unit): Job =
        escopo.launch {
            while (isActive) {
                delay(INTERVALO_DESCARGA_MS)
                acao()
            }
        }

    /** O serviço vem do `Dependencias` do app; sem ele (testes de tela) a medição fica desligada. */
    private fun servicoGlobal(): ServicoProgresso? =
        try {
            contraprova.Dependencias.progresso
        } catch (
            _: UninitializedPropertyAccessException,
        ) {
            null
        }
}

/**
 * Registra o tempo em primeiro plano da sessão [sessaoId] enquanto a tela estiver composta.
 * Segundo plano (ON_PAUSE até ON_RESUME) não conta como trecho ativo.
 */
@Composable
fun RegistrarTempoAtivo(sessaoId: String) {
    val dono = LocalLifecycleOwner.current
    DisposableEffect(sessaoId, dono) {
        val medidor = MedidorTempoAtivo { trecho -> EscritaTempo.gravar(sessaoId, trecho) }
        val observador =
            LifecycleEventObserver { _, evento ->
                when (evento) {
                    Lifecycle.Event.ON_RESUME -> medidor.entrarEmPrimeiroPlano()
                    Lifecycle.Event.ON_PAUSE -> medidor.sairDoPrimeiroPlano()
                    else -> Unit
                }
            }
        dono.lifecycle.addObserver(observador)
        if (dono.lifecycle.currentState.isAtLeast(
                Lifecycle.State.RESUMED,
            )
        ) {
            medidor.entrarEmPrimeiroPlano()
        }
        val descarga = EscritaTempo.periodicamente { medidor.descarregar() }
        onDispose {
            dono.lifecycle.removeObserver(observador)
            descarga.cancel()
            medidor.sairDoPrimeiroPlano()
        }
    }
}
