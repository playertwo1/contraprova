package contraprova.analise

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import contraprova.dados.RegistroFalhas
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

data class EstadoAnalise(
    val sessao: SessaoAnalise,
    val restaurando: Boolean = true,
    val salvando: Boolean = false,
    val carregando: Boolean = false,
    val erro: String? = null,
    val erroRecuperacao: String? = null,
)

/** Fica com quem foi gravado por último. Empate mantém a memória para não perder edição ainda não persistida. */
internal fun sessaoParaRestaurar(
    emMemoria: SessaoAnalise,
    disco: SessaoAnalise?,
): SessaoAnalise = if (disco != null && disco.atualizadaEm > emMemoria.atualizadaEm) disco else emMemoria

/** Dono da sessão de análise enquanto a tela existir; recarrega o registro persistido ao recriar a tela. */
class AnaliseViewModel(
    private val arquivo: ArquivoSessoes,
    inicial: SessaoAnalise,
    private val io: CoroutineDispatcher = Dispatchers.IO,
) : ViewModel() {
    private val _estado = MutableStateFlow(EstadoAnalise(inicial))
    val estado: StateFlow<EstadoAnalise> = _estado.asStateFlow()
    private val travaSalvamento = Mutex()

    fun restaurar(
        id: String,
        fallback: SessaoAnalise,
    ) {
        viewModelScope.launch {
            val antesDaLeitura = _estado.value.sessao
            _estado.value = _estado.value.copy(restaurando = true, erroRecuperacao = null)
            try {
                val salva = withContext(io) { arquivo.buscar(id) }
                val emMemoria = sessaoParaRestaurar(_estado.value.sessao, fallback)
                val escolhida = sessaoParaRestaurar(emMemoria, salva)
                _estado.value =
                    _estado.value.copy(
                        sessao = escolhida,
                        restaurando = false,
                        erroRecuperacao = null,
                    )
                if (salva != null && escolhida != salva) gravarSeAtual(escolhida)
            } catch (e: CancellationException) {
                _estado.value = _estado.value.copy(restaurando = false)
                throw e
            } catch (e: Exception) {
                RegistroFalhas.registrar("recuperar análise", e)
                val mudou = _estado.value.sessao != antesDaLeitura
                _estado.value =
                    _estado.value.copy(
                        restaurando = false,
                        erroRecuperacao =
                            if (mudou) {
                                null
                            } else {
                                "Não foi possível recuperar a análise."
                            },
                    )
            }
        }
    }

    fun atualizar(
        nova: SessaoAnalise,
        debounceMs: Long = 0,
    ) {
        val atualizada = nova.copy(atualizadaEm = System.currentTimeMillis())
        _estado.value = _estado.value.copy(sessao = atualizada, salvando = true, erro = null)
        viewModelScope.launch {
            try {
                if (debounceMs > 0) kotlinx.coroutines.delay(debounceMs)
                gravarSeAtual(atualizada)
                if (_estado.value.sessao ==
                    atualizada
                ) {
                    _estado.value = _estado.value.copy(salvando = false)
                }
            } catch (e: CancellationException) {
                if (_estado.value.sessao == atualizada) {
                    withContext(NonCancellable) {
                        try {
                            gravarSeAtual(atualizada)
                        } catch (falha: CancellationException) {
                            throw falha
                        } catch (_: Exception) {
                        }
                    }
                }
                throw e
            } catch (e: Exception) {
                RegistroFalhas.registrar("salvar análise", e)
                if (_estado.value.sessao ==
                    atualizada
                ) {
                    _estado.value =
                        _estado.value.copy(
                            salvando = false,
                            erro = "Não foi possível salvar a análise.",
                        )
                }
            }
        }
    }

    suspend fun salvarAntesDeSair(): SessaoAnalise? {
        val atual = _estado.value.sessao
        return try {
            travaSalvamento.withLock { withContext(io) { arquivo.salvar(atual) } }
            _estado.value = _estado.value.copy(salvando = false, erro = null)
            atual
        } catch (e: CancellationException) {
            _estado.value = _estado.value.copy(salvando = false)
            throw e
        } catch (e: Exception) {
            RegistroFalhas.registrar("salvar análise", e)
            _estado.value =
                _estado.value.copy(
                    salvando = false,
                    erro = "Não foi possível salvar a análise.",
                )
            null
        }
    }

    private suspend fun gravarSeAtual(sessao: SessaoAnalise) {
        travaSalvamento.withLock {
            if (_estado.value.sessao == sessao) withContext(io) { arquivo.salvar(sessao) }
        }
    }

    fun tentarSalvar() = atualizar(_estado.value.sessao)

    fun tentarRecuperar(
        id: String,
        fallback: SessaoAnalise,
    ) = restaurar(id, fallback)

    fun marcarOperacao(
        carregando: Boolean,
        erro: String? = null,
    ) {
        _estado.value = _estado.value.copy(carregando = carregando, erro = erro)
    }

    class Factory(
        private val arquivo: ArquivoSessoes,
        private val inicial: SessaoAnalise,
    ) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            require(modelClass.isAssignableFrom(AnaliseViewModel::class.java))
            return AnaliseViewModel(arquivo, inicial) as T
        }
    }
}
