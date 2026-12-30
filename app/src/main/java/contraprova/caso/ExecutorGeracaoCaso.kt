package contraprova.caso

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import contraprova.ia.ErroIa
import contraprova.ia.TipoErroIa
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch

/** Coordena o ciclo de vida de geração, persistência, cancelamento e consumo único de um [Caso]. */
internal class ExecutorGeracaoCaso<S>(
    private val estado: MutableStateFlow<S>,
    private val arquivo: ArquivoCasos,
    private val scope: CoroutineScope,
    private val casoPronto: (S) -> Caso?,
    private val atualizar: S.(gerando: Boolean, erro: ErroIa?, casoPronto: Caso?) -> S,
) {
    private var job: Job? = null

    fun executar(
        mensagemFalha: String,
        prepararEstado: (S) -> S = { it },
        gerar: suspend () -> Caso,
    ) {
        if (job?.isActive == true) return
        estado.value = prepararEstado(estado.value).atualizar(true, null, null)
        job =
            scope.launch {
                var pronto: Caso? = null
                var erro: ErroIa? = null
                try {
                    val caso = gerar()
                    arquivo.salvar(caso)
                    pronto = caso
                } catch (cancelamento: CancellationException) {
                    throw cancelamento
                } catch (falha: ErroIa) {
                    erro = falha
                } catch (_: Exception) {
                    erro = ErroIa(mensagemFalha, TipoErroIa.OUTRO)
                } finally {
                    estado.value = estado.value.atualizar(false, erro, pronto)
                    job = null
                }
            }
    }

    fun cancelar() {
        job?.cancel()
    }

    /** A tela consome o caso uma vez, inclusive se ele ficou pronto durante a recriação. */
    fun consumirCasoPronto(): Caso? {
        val pronto = casoPronto(estado.value) ?: return null
        estado.value = estado.value.atualizar(false, null, null)
        return pronto
    }
}

internal inline fun <reified VM : ViewModel> fabricaViewModel(crossinline criar: () -> VM): ViewModelProvider.Factory =
    object : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            require(modelClass.isAssignableFrom(VM::class.java))
            return criar() as T
        }
    }
