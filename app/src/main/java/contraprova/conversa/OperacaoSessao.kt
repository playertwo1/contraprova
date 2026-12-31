package contraprova.conversa

import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import contraprova.dados.RegistroFalhas
import contraprova.ia.ErroIa
import contraprova.ia.TipoErroIa
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

internal data class EstadoOperacaoSessao(
    val sessao: SessaoConversa,
    val carregando: Boolean = false,
    val erro: ErroIa? = null,
    val cancelada: Boolean = false,
)

internal fun sessaoEhMaisRecente(
    atual: SessaoConversa,
    candidata: SessaoConversa,
): Boolean {
    if (candidata.id != atual.id || candidata == atual) return false
    if (candidata.atualizadaEm != atual.atualizadaEm) {
        return candidata.atualizadaEm > atual.atualizadaEm
    }
    val perdeuAvaliacao = atual.avaliacao != null && candidata.avaliacao == null
    val perdeuPersona = atual.persona != null && candidata.persona == null
    if (perdeuAvaliacao || perdeuPersona) return false
    return candidata.mensagens.size > atual.mensagens.size ||
        candidata.fatosRevelados.size > atual.fatosRevelados.size ||
        candidata.dicasUsadas > atual.dicasUsadas ||
        (atual.encerramento == null && candidata.encerramento != null) ||
        (atual.persona == null && candidata.persona != null) ||
        (atual.avaliacao == null && candidata.avaliacao != null) ||
        candidata.mensagens != atual.mensagens ||
        candidata.humor != atual.humor
}

/**
 * Gerencia o callback de atualização de sessão com buffer de reentrega única
 * quando a atualização termina enquanto a tela está desanexada.
 */
internal class EntregaSessaoPendente {
    private var aoSessao: ((SessaoConversa) -> Unit)? = null
    private var sessaoPendenteEntrega: SessaoConversa? = null

    fun definirCallback(callback: ((SessaoConversa) -> Unit)?) {
        aoSessao = callback
        if (callback != null) {
            val pendente = sessaoPendenteEntrega
            if (pendente != null) {
                sessaoPendenteEntrega = null
                callback(pendente)
            }
        }
    }

    fun notificar(sessao: SessaoConversa) {
        val callback = aoSessao
        if (callback != null) {
            sessaoPendenteEntrega = null
            callback(sessao)
        } else {
            sessaoPendenteEntrega = sessao
        }
    }

    fun descartarSeObsoleta(recebida: SessaoConversa) {
        val pendente = sessaoPendenteEntrega
        if (pendente != null && (recebida == pendente || sessaoEhMaisRecente(pendente, recebida))) {
            sessaoPendenteEntrega = null
        }
    }
}

/**
 * Coordena estado, sincronização de entrada, cancelamento e execução assíncrona
 * com recarga e mesclagem no Room para operações sobre uma [SessaoConversa].
 */
internal class ExecutorOperacaoSessao(
    inicial: SessaoConversa,
    private val arquivo: ArquivoConversas,
    private val scope: CoroutineScope,
    private val mensagemErroGenerico: String,
    private val recarregarAntesDaOperacao: Boolean = false,
    private val entregaSessao: EntregaSessaoPendente = EntregaSessaoPendente(),
) {
    private val _estado = MutableStateFlow(EstadoOperacaoSessao(inicial))
    val estado: StateFlow<EstadoOperacaoSessao> = _estado.asStateFlow()
    private var job: Job? = null
    private val travaGravacao = Mutex()

    fun definirAoSessao(callback: ((SessaoConversa) -> Unit)?) {
        entregaSessao.definirCallback(callback)
    }

    fun sincronizarEntrada(
        inicial: SessaoConversa,
        limparEstadoAnterior: Boolean,
    ) {
        val atual = _estado.value
        val maisRecente = sessaoEhMaisRecente(atual.sessao, inicial)
        entregaSessao.descartarSeObsoleta(inicial)
        val emAndamento = atual.carregando || job?.isActive == true
        val limpar = (limparEstadoAnterior || maisRecente) && !emAndamento
        if (!maisRecente && !limpar) return
        _estado.value =
            atual.copy(
                sessao = if (maisRecente) inicial else atual.sessao,
                erro = if (limpar) null else atual.erro,
                cancelada = if (limpar) false else atual.cancelada,
            )
    }

    fun <R> executar(
        operacao: suspend (SessaoConversa) -> R,
        mesclar: (SessaoConversa, R) -> SessaoConversa,
    ) {
        if (_estado.value.carregando || job?.isActive == true) return
        _estado.value = _estado.value.copy(carregando = true, erro = null, cancelada = false)
        job =
            scope.launch {
                try {
                    val sessaoEntrada =
                        if (recarregarAntesDaOperacao) {
                            val atualEmMemoria = _estado.value.sessao
                            val recarregada = arquivo.buscar(atualEmMemoria.id) ?: atualEmMemoria
                            if (recarregada != atualEmMemoria) {
                                _estado.value = _estado.value.copy(sessao = recarregada)
                            }
                            recarregada
                        } else {
                            _estado.value.sessao
                        }
                    val resultado = operacao(sessaoEntrada)
                    val fallback = if (recarregarAntesDaOperacao) sessaoEntrada else _estado.value.sessao
                    gravar(fallback) { mesclar(it, resultado) }
                } catch (e: CancellationException) {
                    _estado.value = _estado.value.copy(cancelada = true)
                    throw e
                } catch (e: ErroIa) {
                    RegistroFalhas.registrar("operação de IA na conversa", e)
                    _estado.value = _estado.value.copy(erro = e)
                } catch (_: Exception) {
                    _estado.value =
                        _estado.value.copy(
                            erro = ErroIa(mensagemErroGenerico, TipoErroIa.OUTRO),
                        )
                } finally {
                    _estado.value = _estado.value.copy(carregando = false)
                    job = null
                }
            }
    }

    /** Altera a sessão gravada sem interromper a operação em andamento nem perder o resultado dela. */
    fun alterar(
        aoFalhar: () -> Unit = {},
        transformar: (SessaoConversa) -> SessaoConversa,
    ) {
        scope.launch {
            try {
                gravar(_estado.value.sessao, transformar)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                RegistroFalhas.registrar("gravar nota do gerente", e)
                aoFalhar()
            }
        }
    }

    private suspend fun gravar(
        fallback: SessaoConversa,
        transformar: (SessaoConversa) -> SessaoConversa,
    ) = travaGravacao.withLock {
        val maisRecente = arquivo.buscar(fallback.id) ?: fallback
        val atualizada =
            transformar(maisRecente).copy(
                atualizadaEm = maxOf(System.currentTimeMillis(), maisRecente.atualizadaEm),
            )
        arquivo.salvar(atualizada)
        _estado.value = _estado.value.copy(sessao = atualizada)
        entregaSessao.notificar(atualizada)
    }

    fun executarInicialSeNecessario(
        precisaExecutar: (SessaoConversa) -> Boolean,
        iniciar: () -> Unit,
    ) {
        val atual = _estado.value
        if (precisaExecutar(atual.sessao) && atual.erro == null && !atual.cancelada && !atual.carregando) {
            iniciar()
        }
    }

    fun cancelar() {
        job?.cancel()
    }
}

@Composable
internal fun EfeitoOperacaoSessao(
    chave: Any,
    inicial: SessaoConversa,
    onSessao: (SessaoConversa) -> Unit,
    definirAoSessao: (((SessaoConversa) -> Unit)?) -> Unit,
    sincronizarEntrada: (SessaoConversa, Boolean) -> Unit,
    iniciarSeNecessario: () -> Unit,
) {
    DisposableEffect(chave, onSessao) {
        definirAoSessao(onSessao)
        onDispose { definirAoSessao(null) }
    }
    var entradaRegistrada by rememberSaveable(inicial.id) { mutableStateOf(false) }
    LaunchedEffect(chave, inicial) {
        val novaEntrada = !entradaRegistrada
        entradaRegistrada = true
        sincronizarEntrada(inicial, novaEntrada)
        iniciarSeNecessario()
    }
}
