package contraprova.analise

import androidx.lifecycle.ViewModel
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
    val carregandoInvestigacao: Boolean = false,
    val erroInvestigacao: ErroIa? = null,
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

    private class SlotTrabalhoIa(
        var job: Job? = null,
        var geracao: Int = 0,
    )

    private val slotInvestigacao = SlotTrabalhoIa()
    private val slotContraprova = SlotTrabalhoIa()
    private val slotAvaliacao = SlotTrabalhoIa()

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
                        erroRecuperacao = if (mudou) null else "Não foi possível recuperar a análise.",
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
                if (_estado.value.sessao == atualizada) {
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
                if (_estado.value.sessao == atualizada) {
                    _estado.value =
                        _estado.value.copy(
                            salvando = false,
                            erro = "Não foi possível salvar a análise.",
                        )
                }
            }
        }
    }

    fun salvarConfirmado(
        aoFalhar: () -> Unit,
        transformar: (SessaoAnalise) -> SessaoAnalise,
    ) {
        viewModelScope.launch {
            try {
                travaSalvamento.withLock {
                    val base = _estado.value.sessao
                    val atualizada =
                        transformar(base).copy(
                            atualizadaEm = System.currentTimeMillis(),
                        )
                    withContext(io) { arquivo.salvar(atualizada) }
                    val atual = _estado.value.sessao
                    if (atual == base) {
                        _estado.value = _estado.value.copy(sessao = atualizada, salvando = false, erro = null)
                    } else {
                        // Uma atualização concorrente (ex.: avaliação chegando) entrou durante a escrita: preserva ambos.
                        val mesclada = transformar(atual).copy(atualizadaEm = System.currentTimeMillis())
                        withContext(io) { arquivo.salvar(mesclada) }
                        _estado.value = _estado.value.copy(sessao = mesclada, salvando = false, erro = null)
                    }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                RegistroFalhas.registrar("salvar análise", e)
                aoFalhar()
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

    private fun <T> executarTrabalhoIa(
        slot: SlotTrabalhoIa,
        estaCarregando: (EstadoAnalise) -> Boolean,
        definirCarregando: (EstadoAnalise, Boolean) -> EstadoAnalise,
        definirErro: (EstadoAnalise, ErroIa?) -> EstadoAnalise,
        temResultado: (SessaoAnalise) -> Boolean,
        mensagemCancelada: String,
        mensagemErroPadrao: String,
        executar: suspend (SessaoAnalise) -> T,
        aplicarResultado: (SessaoAnalise, T) -> SessaoAnalise,
    ) {
        if (estaCarregando(_estado.value) || slot.job?.isActive == true) return
        val minha = ++slot.geracao
        val sessaoAlvo = _estado.value.sessao
        _estado.value = definirErro(definirCarregando(_estado.value, true), null)
        slot.job =
            viewModelScope.launch {
                try {
                    val resultado = executar(sessaoAlvo)
                    if (minha != slot.geracao) return@launch
                    val atualizada =
                        aplicarResultado(_estado.value.sessao, resultado).copy(
                            atualizadaEm = System.currentTimeMillis(),
                        )
                    atualizar(atualizada)
                } catch (e: CancellationException) {
                    if (minha == slot.geracao && !temResultado(_estado.value.sessao)) {
                        _estado.value =
                            definirErro(
                                _estado.value,
                                ErroIa(mensagemCancelada, TipoErroIa.OUTRO),
                            )
                    }
                    throw e
                } catch (e: ErroIa) {
                    RegistroFalhas.registrar("operação de IA na análise", e)
                    if (minha == slot.geracao) {
                        _estado.value = definirErro(_estado.value, e)
                    }
                } catch (_: Exception) {
                    if (minha == slot.geracao) {
                        _estado.value =
                            definirErro(
                                _estado.value,
                                ErroIa(mensagemErroPadrao, TipoErroIa.OUTRO),
                            )
                    }
                } finally {
                    if (minha == slot.geracao) {
                        _estado.value = definirCarregando(_estado.value, false)
                        slot.job = null
                    }
                }
            }
    }

    fun investigar(
        caso: Caso,
        investigador: Investigador,
        texto: String,
    ) {
        val textoLimpo = texto.trim()
        if (textoLimpo.isBlank()) return
        val perguntasAntes = _estado.value.sessao.perguntas.size
        executarTrabalhoIa(
            slot = slotInvestigacao,
            estaCarregando = { it.carregandoInvestigacao },
            definirCarregando = { estado, ativo -> estado.copy(carregandoInvestigacao = ativo) },
            definirErro = { estado, erro -> estado.copy(erroInvestigacao = erro) },
            temResultado = { it.perguntas.size > perguntasAntes },
            mensagemCancelada = "A investigação foi cancelada. Tente de novo.",
            mensagemErroPadrao = "Não foi possível responder. Tente novamente.",
            executar = { sessao -> investigador.perguntar(caso, sessao, textoLimpo) },
            aplicarResultado = { sessao, resposta -> sessao.copy(perguntas = sessao.perguntas + resposta) },
        )
    }

    fun cancelarInvestigacao() {
        slotInvestigacao.job?.cancel()
    }

    fun gerarContraprova(
        caso: Caso,
        contraditor: Contraditor,
    ) {
        executarTrabalhoIa(
            slot = slotContraprova,
            estaCarregando = { it.carregandoContraprova },
            definirCarregando = { estado, ativo -> estado.copy(carregandoContraprova = ativo) },
            definirErro = { estado, erro -> estado.copy(erroContraprova = erro) },
            temResultado = { it.contraprova != null },
            mensagemCancelada = "A contraprova foi cancelada. Tente de novo.",
            mensagemErroPadrao = "Não foi possível preparar a contraprova. Tente novamente.",
            executar = { sessao -> contraditor.gerar(caso, sessao) },
            aplicarResultado = { sessao, gerada -> sessao.copy(contraprova = gerada) },
        )
    }

    fun cancelarContraprova() {
        slotContraprova.job?.cancel()
    }

    fun avaliarAnalise(
        caso: Caso,
        avaliador: Avaliador,
    ) {
        executarTrabalhoIa(
            slot = slotAvaliacao,
            estaCarregando = { it.carregandoAvaliacao },
            definirCarregando = { estado, ativo -> estado.copy(carregandoAvaliacao = ativo) },
            definirErro = { estado, erro -> estado.copy(erroAvaliacao = erro) },
            temResultado = { it.avaliacao != null },
            mensagemCancelada = "A avaliação foi cancelada. Tente de novo.",
            mensagemErroPadrao = "A avaliação não pôde ser concluída. Tente novamente.",
            executar = { sessao -> avaliador.avaliar(caso, sessao) },
            aplicarResultado = { sessao, resultado -> sessao.copy(avaliacao = resultado) },
        )
    }

    fun cancelarAvaliacao() {
        slotAvaliacao.job?.cancel()
    }

    fun limparErrosIa() {
        _estado.value =
            _estado.value.copy(
                erroInvestigacao = null,
                erroContraprova = null,
                erroAvaliacao = null,
            )
    }
}
