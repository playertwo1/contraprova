package contraprova.analise

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

data class EstadoAnalise(
    val sessao: SessaoAnalise,
    val restaurando: Boolean = true,
    val salvando: Boolean = false,
    val carregando: Boolean = false,
    val erro: String? = null,
    val erroRecuperacao: String? = null,
)

/** Dono da sessão de análise enquanto a tela existir; recarrega o registro persistido ao recriar a tela. */
class AnaliseViewModel(
    private val arquivo: ArquivoSessoes,
    inicial: SessaoAnalise,
) : ViewModel() {
    private val _estado = MutableStateFlow(EstadoAnalise(inicial))
    val estado: StateFlow<EstadoAnalise> = _estado.asStateFlow()
    private val travaSalvamento = Mutex()

    fun restaurar(id: String, fallback: SessaoAnalise) {
        viewModelScope.launch {
            val antesDaLeitura = _estado.value.sessao
            _estado.value = _estado.value.copy(restaurando = true, erroRecuperacao = null)
            try {
                val salva = withContext(Dispatchers.IO) { arquivo.buscar(id) }
                _estado.value = if (_estado.value.sessao == antesDaLeitura) EstadoAnalise(salva ?: fallback, restaurando = false) else _estado.value.copy(restaurando = false)
            } catch (e: Exception) {
                _estado.value = if (_estado.value.sessao == antesDaLeitura) _estado.value.copy(restaurando = false, erroRecuperacao = e.message ?: "Não foi possível recuperar a análise.") else _estado.value.copy(restaurando = false)
            }
        }
    }

    fun atualizar(nova: SessaoAnalise, debounceMs: Long = 0) {
        val atualizada = nova.copy(atualizadaEm = System.currentTimeMillis())
        _estado.value = _estado.value.copy(sessao = atualizada, salvando = true, erro = null)
        viewModelScope.launch {
            try {
                if (debounceMs > 0) kotlinx.coroutines.delay(debounceMs)
                travaSalvamento.withLock {
                    if (_estado.value.sessao == atualizada) withContext(Dispatchers.IO) { arquivo.salvar(atualizada) }
                }
                if (_estado.value.sessao == atualizada) _estado.value = _estado.value.copy(salvando = false)
            } catch (e: Exception) {
                if (_estado.value.sessao == atualizada) _estado.value = _estado.value.copy(salvando = false, erro = e.message ?: "Não foi possível salvar a análise.")
            }
        }
    }

    suspend fun salvarAntesDeSair(): SessaoAnalise? {
        val atual = _estado.value.sessao
        return try {
            travaSalvamento.withLock { withContext(Dispatchers.IO) { arquivo.salvar(atual) } }
            _estado.value = _estado.value.copy(salvando = false, erro = null)
            atual
        } catch (e: Exception) {
            _estado.value = _estado.value.copy(salvando = false, erro = e.message ?: "Não foi possível salvar a análise.")
            null
        }
    }

    fun tentarSalvar() = atualizar(_estado.value.sessao)

    fun tentarRecuperar(id: String, fallback: SessaoAnalise) = restaurar(id, fallback)

    fun marcarOperacao(carregando: Boolean, erro: String? = null) {
        _estado.value = _estado.value.copy(carregando = carregando, erro = erro)
    }

    class Factory(private val arquivo: ArquivoSessoes, private val inicial: SessaoAnalise) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            require(modelClass.isAssignableFrom(AnaliseViewModel::class.java))
            return AnaliseViewModel(arquivo, inicial) as T
        }
    }
}
