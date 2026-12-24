package contraprova.analise

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import contraprova.caso.Caso
import contraprova.dados.RegistroFalhas
import contraprova.ia.ErroIa
import contraprova.ia.TipoErroIa
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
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
    val carregandoContraprova: Boolean = false,
    val erroContraprova: ErroIa? = null,
    val carregandoAvaliacao: Boolean = false,
    val erroAvaliacao: ErroIa? = null,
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
    private var jobContraprova: Job? = null
    private var geracaoContraprova = 0
    private var jobAvaliacao: Job? = null
    private var geracaoAvaliacao = 0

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

    fun gerarContraprova(
        caso: Caso,
        contraditor: Contraditor,
    ) {
        if (_estado.value.carregandoContraprova || jobContraprova?.isActive == true) return
        val minha = ++geracaoContraprova
        val sessaoAlvo = _estado.value.sessao
        _estado.value = _estado.value.copy(carregandoContraprova = true, erroContraprova = null)
        jobContraprova =
            viewModelScope.launch {
                try {
                    val gerada = contraditor.gerar(caso, sessaoAlvo)
                    if (minha != geracaoContraprova) return@launch
                    val atualizada =
                        _estado.value.sessao.copy(
                            contraprova = gerada,
                            atualizadaEm = System.currentTimeMillis(),
                        )
                    atualizar(atualizada)
                } catch (e: CancellationException) {
                    if (minha == geracaoContraprova && _estado.value.sessao.contraprova == null) {
                        _estado.value =
                            _estado.value.copy(
                                erroContraprova =
                                    ErroIa("A contraprova foi cancelada. Tente de novo.", TipoErroIa.OUTRO),
                            )
                    }
                    throw e
                } catch (e: ErroIa) {
                    if (minha == geracaoContraprova) {
                        _estado.value = _estado.value.copy(erroContraprova = e)
                    }
                } catch (_: Exception) {
                    if (minha == geracaoContraprova) {
                        _estado.value =
                            _estado.value.copy(
                                erroContraprova =
                                    ErroIa(
                                        "Não foi possível preparar a contraprova. Tente novamente.",
                                        TipoErroIa.OUTRO,
                                    ),
                            )
                    }
                } finally {
                    if (minha == geracaoContraprova) {
                        _estado.value = _estado.value.copy(carregandoContraprova = false)
                        jobContraprova = null
                    }
                }
            }
    }

    fun cancelarContraprova() {
        jobContraprova?.cancel()
    }

    fun avaliarAnalise(
        caso: Caso,
        avaliador: Avaliador,
    ) {
        if (_estado.value.carregandoAvaliacao || jobAvaliacao?.isActive == true) return
        val minha = ++geracaoAvaliacao
        val sessaoAlvo = _estado.value.sessao
        _estado.value = _estado.value.copy(carregandoAvaliacao = true, erroAvaliacao = null)
        jobAvaliacao =
            viewModelScope.launch {
                try {
                    val resultado = avaliador.avaliar(caso, sessaoAlvo)
                    if (minha != geracaoAvaliacao) return@launch
                    val atualizada =
                        _estado.value.sessao.copy(
                            avaliacao = resultado,
                            atualizadaEm = System.currentTimeMillis(),
                        )
                    atualizar(atualizada)
                } catch (e: CancellationException) {
                    if (minha == geracaoAvaliacao && _estado.value.sessao.avaliacao == null) {
                        _estado.value =
                            _estado.value.copy(
                                erroAvaliacao =
                                    ErroIa("A avaliação foi cancelada. Tente de novo.", TipoErroIa.OUTRO),
                            )
                    }
                    throw e
                } catch (e: ErroIa) {
                    if (minha == geracaoAvaliacao) {
                        _estado.value = _estado.value.copy(erroAvaliacao = e)
                    }
                } catch (_: Exception) {
                    if (minha == geracaoAvaliacao) {
                        _estado.value =
                            _estado.value.copy(
                                erroAvaliacao =
                                    ErroIa(
                                        "A avaliação não pôde ser concluída. Tente novamente.",
                                        TipoErroIa.OUTRO,
                                    ),
                            )
                    }
                } finally {
                    if (minha == geracaoAvaliacao) {
                        _estado.value = _estado.value.copy(carregandoAvaliacao = false)
                        jobAvaliacao = null
                    }
                }
            }
    }

    fun cancelarAvaliacao() {
        jobAvaliacao?.cancel()
    }

    fun limparErrosIa() {
        _estado.value = _estado.value.copy(erroContraprova = null, erroAvaliacao = null)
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
