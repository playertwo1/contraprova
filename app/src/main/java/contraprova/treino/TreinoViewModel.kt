package contraprova.treino

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import contraprova.caso.ArquivoCasos
import contraprova.caso.Caso
import contraprova.caso.GeradorCaso
import contraprova.caso.Nivel
import contraprova.ia.ErroIa
import contraprova.ia.TipoErroIa
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

data class EstadoTreino(
    val nivel: Nivel = Nivel.INICIANTE,
    val gerando: Boolean = false,
    val erro: ErroIa? = null,
    val casoPronto: Caso? = null,
    val recomendacao: RecomendacaoDia? = null,
)

/** Gera o caso recomendado fora da composição, para rotação não cancelar o trabalho nem perder nível e erro. */
class TreinoViewModel(
    private val gerador: GeradorCaso,
    private val arquivo: ArquivoCasos,
) : ViewModel() {
    private val _estado = MutableStateFlow(EstadoTreino())
    val estado: StateFlow<EstadoTreino> = _estado.asStateFlow()
    private var job: Job? = null

    fun atualizarRecomendacao(recomendacao: RecomendacaoDia) {
        if (_estado.value.recomendacao == recomendacao) return
        _estado.value = _estado.value.copy(recomendacao = recomendacao)
    }

    fun escolherNivel(nivel: Nivel) {
        if (_estado.value.gerando) return
        _estado.value = _estado.value.copy(nivel = nivel)
    }

    fun gerar(
        foco: String?,
        nivelEscolhido: Nivel = _estado.value.nivel,
        mensagemFalha: String = "Não foi possível gerar o caso.",
    ) {
        if (job?.isActive == true) return
        _estado.value =
            _estado.value.copy(
                nivel = nivelEscolhido,
                gerando = true,
                erro = null,
                casoPronto = null,
            )
        job =
            viewModelScope.launch {
                try {
                    val caso = gerador.gerarParaTreino(nivelEscolhido, foco)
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
            require(modelClass.isAssignableFrom(TreinoViewModel::class.java))
            return TreinoViewModel(gerador, arquivo) as T
        }
    }
}
