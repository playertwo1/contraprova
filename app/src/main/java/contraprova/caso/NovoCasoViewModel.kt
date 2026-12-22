package contraprova.caso

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import contraprova.ia.ErroIa
import contraprova.ia.TipoErroIa
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

data class EstadoNovoCaso(
    val nivel: Nivel = Nivel.INICIANTE,
    val gerando: Boolean = false,
    val erro: ErroIa? = null,
    val casoPronto: Caso? = null,
)

/** Gera o caso fora da composição, para rotação não cancelar o trabalho nem perder nível e erro. */
class NovoCasoViewModel(
    private val gerador: GeradorCaso,
    private val arquivo: ArquivoCasos,
) : ViewModel() {
    private val _estado = MutableStateFlow(EstadoNovoCaso())
    val estado: StateFlow<EstadoNovoCaso> = _estado.asStateFlow()
    private var job: Job? = null

    fun escolherNivel(nivel: Nivel) {
        if (_estado.value.gerando) return
        _estado.value = _estado.value.copy(nivel = nivel)
    }

    fun gerar(mensagemFalha: String = "Não foi possível concluir a operação. Tente novamente.") {
        if (job?.isActive == true) return
        val nivel = _estado.value.nivel
        _estado.value = _estado.value.copy(gerando = true, erro = null, casoPronto = null)
        job =
            viewModelScope.launch {
                try {
                    val caso = gerador.gerar(nivel)
                    arquivo.salvar(caso)
                    _estado.value = _estado.value.copy(casoPronto = caso)
                } catch (cancelamento: CancellationException) {
                    throw cancelamento
                } catch (falha: ErroIa) {
                    _estado.value = _estado.value.copy(erro = falha)
                } catch (_: Exception) {
                    _estado.value = _estado.value.copy(erro = ErroIa(mensagemFalha, TipoErroIa.OUTRO))
                } finally {
                    _estado.value = _estado.value.copy(gerando = false)
                    job = null
                }
            }
    }

    fun cancelar() {
        job?.cancel()
    }

    /** A tela consome o caso uma vez, inclusive se ele ficou pronto durante a recriação. */
    fun consumirCasoPronto(): Caso? {
        val pronto = _estado.value.casoPronto ?: return null
        _estado.value = _estado.value.copy(casoPronto = null)
        return pronto
    }

    class Factory(
        private val gerador: GeradorCaso,
        private val arquivo: ArquivoCasos,
    ) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            require(modelClass.isAssignableFrom(NovoCasoViewModel::class.java))
            return NovoCasoViewModel(gerador, arquivo) as T
        }
    }
}
