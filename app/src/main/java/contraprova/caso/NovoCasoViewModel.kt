package contraprova.caso

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import contraprova.ia.ErroIa
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

data class EstadoNovoCaso(
    val nivel: Nivel = Nivel.INICIANTE,
    val setorSelecionado: String? = null,
    val outroSetorAtivo: Boolean = false,
    val outroSetorTexto: String = "",
    val incluirSetoresIncomuns: Boolean = true,
    val situacaoCredito: SituacaoCredito? = null,
    val focoConversa: String = "",
    val gerando: Boolean = false,
    val erro: ErroIa? = null,
    val casoPronto: Caso? = null,
) {
    fun parametros(): ParametrosGeracaoCaso =
        ParametrosGeracaoCaso(
            setorPersonalizado = if (outroSetorAtivo) outroSetorTexto.trim().takeIf(String::isNotEmpty) else setorSelecionado,
            incluirSetoresIncomuns = incluirSetoresIncomuns,
            situacaoCredito = situacaoCredito,
            focoConversa = focoConversa.trim().takeIf(String::isNotEmpty),
        )
}

/** Gera o caso fora da composição, para rotação não cancelar o trabalho nem perder nível e erro. */
class NovoCasoViewModel(
    private val gerador: GeradorCaso,
    arquivo: ArquivoCasos,
) : ViewModel() {
    private val _estado = MutableStateFlow(EstadoNovoCaso())
    val estado: StateFlow<EstadoNovoCaso> = _estado.asStateFlow()
    private val executor =
        ExecutorGeracaoCaso(_estado, arquivo, viewModelScope, EstadoNovoCaso::casoPronto) { gerando, erro, caso ->
            copy(gerando = gerando, erro = erro, casoPronto = caso)
        }

    fun escolherNivel(nivel: Nivel) {
        if (_estado.value.gerando) return
        _estado.value = _estado.value.copy(nivel = nivel)
    }

    fun escolherSetor(setor: String?) {
        if (_estado.value.gerando) return
        _estado.value = _estado.value.copy(setorSelecionado = setor, outroSetorAtivo = false)
    }

    fun ativarOutroSetor() {
        if (_estado.value.gerando) return
        _estado.value = _estado.value.copy(setorSelecionado = null, outroSetorAtivo = true)
    }

    fun editarOutroSetor(texto: String) {
        if (_estado.value.gerando) return
        _estado.value = _estado.value.copy(outroSetorTexto = texto)
    }

    fun alternarSetoresIncomuns(incluir: Boolean) {
        if (_estado.value.gerando) return
        _estado.value = _estado.value.copy(incluirSetoresIncomuns = incluir)
    }

    fun escolherSituacaoCredito(situacao: SituacaoCredito?) {
        if (_estado.value.gerando) return
        _estado.value = _estado.value.copy(situacaoCredito = situacao)
    }

    fun editarFocoConversa(texto: String) {
        if (_estado.value.gerando) return
        _estado.value = _estado.value.copy(focoConversa = texto)
    }

    fun gerar(mensagemFalha: String = "Não foi possível concluir a operação. Tente novamente.") {
        val atual = _estado.value
        val parametros = atual.parametros()
        executor.executar(mensagemFalha) {
            if (parametros == ParametrosGeracaoCaso()) gerador.gerar(atual.nivel) else gerador.gerar(atual.nivel, parametros)
        }
    }

    fun cancelar() = executor.cancelar()

    /** A tela consome o caso uma vez, inclusive se ele ficou pronto durante a recriação. */
    fun consumirCasoPronto(): Caso? = executor.consumirCasoPronto()

    class Factory(
        gerador: GeradorCaso,
        arquivo: ArquivoCasos,
    ) : ViewModelProvider.Factory by viewModelFactory({ initializer { NovoCasoViewModel(gerador, arquivo) } })
}
