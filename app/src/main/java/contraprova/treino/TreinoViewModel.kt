package contraprova.treino

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import contraprova.caso.ArquivoCasos
import contraprova.caso.Caso
import contraprova.caso.ExecutorGeracaoCaso
import contraprova.caso.GeradorCaso
import contraprova.caso.Nivel
import contraprova.ia.ErroIa
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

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
    arquivo: ArquivoCasos,
) : ViewModel() {
    private val _estado = MutableStateFlow(EstadoTreino())
    val estado: StateFlow<EstadoTreino> = _estado.asStateFlow()
    private val executor =
        ExecutorGeracaoCaso(_estado, arquivo, viewModelScope, EstadoTreino::casoPronto) { gerando, erro, caso ->
            copy(gerando = gerando, erro = erro, casoPronto = caso)
        }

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
    ) = executor.executar(mensagemFalha, { it.copy(nivel = nivelEscolhido) }) {
        gerador.gerarParaTreino(nivelEscolhido, foco)
    }

    fun cancelar() = executor.cancelar()

    /** A tela consome o caso uma vez, inclusive se ele ficou pronto durante a recriação. */
    fun consumirCasoPronto(): Caso? = executor.consumirCasoPronto()

    class Factory(
        gerador: GeradorCaso,
        arquivo: ArquivoCasos,
    ) : ViewModelProvider.Factory by viewModelFactory({ initializer { TreinoViewModel(gerador, arquivo) } })
}
