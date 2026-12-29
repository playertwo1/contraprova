package contraprova.progresso

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import contraprova.dados.RegistroFalhas
import contraprova.ui.EstadoTela
import contraprova.ui.executarEstadoTela
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.time.ZoneId

enum class FilaRevisao {
    PENDENTES,
    PROXIMAS,
    SUSPENSAS,
}

data class DadosRevisoes(
    val pendentes: List<ItemRevisao>,
    val proximas: List<ItemRevisao>,
    val suspensas: List<ItemRevisao>,
    val retencao: RetencaoRevisao,
)

data class AcaoDesfazerRevisao(
    val id: Long,
    val snapshot: ItemRevisao,
    val filaOrigem: FilaRevisao,
    val nomeFalha: String,
    val mensagemErroDesfazer: String,
    val mensagemSnackbar: String,
    val atualizarRetencao: Boolean,
    val manterReveladaAoDesfazer: Boolean,
)

data class EventoRevelacaoRevisao(
    val id: Long,
    val itemId: String,
    val revelar: Boolean,
)

data class EstadoRevisoes(
    val estadoTela: EstadoTela<DadosRevisoes> = EstadoTela.Carregando,
    val gravando: Set<String> = emptySet(),
    val erroAcao: String? = null,
    val desfazerPendente: AcaoDesfazerRevisao? = null,
    val eventoRevelacao: EventoRevelacaoRevisao? = null,
)

internal fun List<ItemRevisao>.filtrarPorOrigem(origem: OrigemRevisao?): List<ItemRevisao> = if (origem == null) this else filter { it.origem == origem }

internal fun DadosRevisoes.removerItem(id: String): DadosRevisoes =
    copy(
        pendentes = pendentes.filterNot { it.id == id },
        proximas = proximas.filterNot { it.id == id },
        suspensas = suspensas.filterNot { it.id == id },
    )

internal fun DadosRevisoes.inserirNaFila(
    item: ItemRevisao,
    fila: FilaRevisao,
): DadosRevisoes {
    val limpo = removerItem(item.id)
    return when (fila) {
        FilaRevisao.PENDENTES -> limpo.copy(pendentes = (limpo.pendentes + item).sortedBy { it.proximaEm })
        FilaRevisao.PROXIMAS -> limpo.copy(proximas = (limpo.proximas + item).sortedBy { it.proximaEm })
        FilaRevisao.SUSPENSAS -> limpo.copy(suspensas = (limpo.suspensas + item).sortedBy { it.proximaEm })
    }
}

/**
 * Mantém estado, gravações e ação de desfazer da tela de revisões fora da composição,
 * preservando gravações em andamento, erros e snackbar de desfazer em rotações de tela.
 */
class RevisoesViewModel(
    private val progresso: ServicoProgresso,
    private val agora: () -> Long = System::currentTimeMillis,
    private val zona: ZoneId = ZoneId.systemDefault(),
) : ViewModel() {
    private val _estado = MutableStateFlow(EstadoRevisoes())
    val estado: StateFlow<EstadoRevisoes> = _estado.asStateFlow()

    private var jobCarga: Job? = null
    private var proximoIdEvento: Long = 1L
    private var precisaRecarregar: Boolean = false

    init {
        carregar()
    }

    fun carregarSeNecessario() {
        if (precisaRecarregar && jobCarga?.isActive != true) {
            precisaRecarregar = false
            carregar()
        }
    }

    fun invalidar() {
        precisaRecarregar = true
    }

    fun tentarNovamente() {
        precisaRecarregar = false
        carregar()
    }

    fun dispensarErroAcao() {
        _estado.update { it.copy(erroAcao = null) }
    }

    fun dispensarDesfazer(id: Long) {
        _estado.update { atual ->
            if (atual.desfazerPendente?.id == id) atual.copy(desfazerPendente = null) else atual
        }
    }

    fun consumirEventoRevelacao(id: Long) {
        _estado.update { atual ->
            if (atual.eventoRevelacao?.id == id) atual.copy(eventoRevelacao = null) else atual
        }
    }

    fun responder(
        item: ItemRevisao,
        filaOrigem: FilaRevisao,
        resposta: RespostaRevisao,
    ) {
        executarAcaoComDesfazer(
            item = item,
            filaOrigem = filaOrigem,
            nomeFalha = "salvar resposta da revisão",
            mensagemErro = "Não foi possível salvar sua resposta. Tente novamente.",
            mensagemErroDesfazer = "Não foi possível desfazer a resposta. Tente novamente.",
            mensagemSnackbar = "Resposta registrada · ${rotuloResposta(resposta)}",
            atualizarRetencao = true,
            manterReveladaAoDesfazer = true,
            acaoServico = { momento ->
                progresso.responderRevisao(
                    id = item.id,
                    resposta = resposta,
                    agora = momento,
                    permitirAntecipada = filaOrigem == FilaRevisao.PROXIMAS,
                    estadoEsperado = item.estadoEsperado(),
                )
            },
            atualizarEstadoLocal = { dados, momento ->
                val atualizada = responder(item, resposta, momento)
                if (atualizada.concluido) {
                    dados.removerItem(item.id)
                } else {
                    dados.inserirNaFila(atualizada, FilaRevisao.PROXIMAS)
                }
            },
        )
    }

    fun adiar(
        item: ItemRevisao,
        filaOrigem: FilaRevisao,
    ) {
        executarAcaoComDesfazer(
            item = item,
            filaOrigem = filaOrigem,
            nomeFalha = "adiar revisão",
            mensagemErro = "Não foi possível adiar a revisão. Tente novamente.",
            mensagemErroDesfazer = "Não foi possível desfazer o adiamento. Tente novamente.",
            mensagemSnackbar = "Revisão adiada para amanhã",
            atualizarRetencao = false,
            acaoServico = { momento -> progresso.adiarRevisaoParaAmanha(item.id, momento) },
            atualizarEstadoLocal = { dados, momento ->
                dados.inserirNaFila(adiarParaAmanha(item, momento, zona), FilaRevisao.PROXIMAS)
            },
        )
    }

    fun alternarSuspensao(
        item: ItemRevisao,
        filaOrigem: FilaRevisao,
        suspender: Boolean,
    ) {
        executarAcaoComDesfazer(
            item = item,
            filaOrigem = filaOrigem,
            nomeFalha = if (suspender) "suspender revisão" else "reativar revisão",
            mensagemErro =
                if (suspender) {
                    "Não foi possível suspender a revisão. Tente novamente."
                } else {
                    "Não foi possível reativar a revisão. Tente novamente."
                },
            mensagemErroDesfazer = "Não foi possível desfazer a alteração. Tente novamente.",
            mensagemSnackbar = if (suspender) "Revisão suspensa" else "Revisão reativada",
            atualizarRetencao = false,
            acaoServico = { momento -> progresso.suspenderRevisao(item.id, suspender, momento) },
            atualizarEstadoLocal = { dados, momento ->
                val atualizada = alternarSuspensao(item, suspender, momento)
                val destino =
                    when {
                        suspender -> FilaRevisao.SUSPENSAS
                        atualizada.proximaEm <= momento -> FilaRevisao.PENDENTES
                        else -> FilaRevisao.PROXIMAS
                    }
                dados.inserirNaFila(atualizada, destino)
            },
        )
    }

    fun excluir(
        item: ItemRevisao,
        filaOrigem: FilaRevisao,
    ) {
        executarAcaoComDesfazer(
            item = item,
            filaOrigem = filaOrigem,
            nomeFalha = "excluir revisão",
            mensagemErro = "Não foi possível excluir a revisão. Tente novamente.",
            mensagemErroDesfazer = "Não foi possível restaurar a revisão. Tente novamente.",
            mensagemSnackbar = "Revisão excluída",
            atualizarRetencao = true,
            acaoServico = { progresso.excluirRevisao(item.id) },
            atualizarEstadoLocal = { dados, _ -> dados.removerItem(item.id) },
        )
    }

    fun desfazer(id: Long? = null) {
        val atual = _estado.value
        val pendente = atual.desfazerPendente ?: return
        if (id != null && pendente.id != id) return
        if (pendente.snapshot.id in atual.gravando) return

        _estado.update {
            it.copy(
                gravando = it.gravando + pendente.snapshot.id,
                erroAcao = null,
                desfazerPendente = if (it.desfazerPendente?.id == pendente.id) null else it.desfazerPendente,
            )
        }
        viewModelScope.launch {
            try {
                progresso.restaurarRevisao(pendente.snapshot)
                val retencaoRestaurada =
                    if (pendente.atualizarRetencao) progresso.retencaoRevisoes() else null
                val eventoRevelacao =
                    if (pendente.manterReveladaAoDesfazer) {
                        EventoRevelacaoRevisao(
                            id = proximoIdEvento++,
                            itemId = pendente.snapshot.id,
                            revelar = true,
                        )
                    } else {
                        null
                    }
                _estado.update { estadoAtual ->
                    val novoEstadoTela =
                        (estadoAtual.estadoTela as? EstadoTela.Sucesso)?.let { sucesso ->
                            val restaurado = sucesso.dados.inserirNaFila(pendente.snapshot, pendente.filaOrigem)
                            EstadoTela.Sucesso(
                                if (retencaoRestaurada != null) {
                                    restaurado.copy(retencao = retencaoRestaurada)
                                } else {
                                    restaurado
                                },
                            )
                        } ?: estadoAtual.estadoTela
                    estadoAtual.copy(
                        estadoTela = novoEstadoTela,
                        eventoRevelacao = eventoRevelacao ?: estadoAtual.eventoRevelacao,
                    )
                }
            } catch (cancelamento: CancellationException) {
                throw cancelamento
            } catch (erro: Exception) {
                RegistroFalhas.registrar("desfazer ${pendente.nomeFalha}", erro)
                _estado.update { it.copy(erroAcao = pendente.mensagemErroDesfazer) }
            } finally {
                _estado.update { it.copy(gravando = it.gravando - pendente.snapshot.id) }
            }
        }
    }

    private fun carregar() {
        jobCarga?.cancel()
        _estado.update {
            it.copy(
                estadoTela = EstadoTela.Carregando,
                erroAcao = null,
                desfazerPendente = null,
            )
        }
        jobCarga =
            viewModelScope.launch {
                val resultado =
                    executarEstadoTela("Não foi possível carregar as revisões pendentes.") {
                        val momento = agora()
                        DadosRevisoes(
                            pendentes = progresso.revisoesPendentes(momento),
                            proximas = progresso.revisoesProximas(momento),
                            suspensas = progresso.revisoesSuspensas(),
                            retencao = progresso.retencaoRevisoes(),
                        )
                    }
                _estado.update { it.copy(estadoTela = resultado) }
            }
    }

    private fun executarAcaoComDesfazer(
        item: ItemRevisao,
        filaOrigem: FilaRevisao,
        nomeFalha: String,
        mensagemErro: String,
        mensagemErroDesfazer: String,
        mensagemSnackbar: String,
        atualizarRetencao: Boolean,
        manterReveladaAoDesfazer: Boolean = false,
        acaoServico: suspend (Long) -> Unit,
        atualizarEstadoLocal: (DadosRevisoes, Long) -> DadosRevisoes,
    ) {
        if (item.id in _estado.value.gravando) return
        val snapshot = item
        _estado.update { it.copy(gravando = it.gravando + item.id, erroAcao = null) }
        viewModelScope.launch {
            try {
                val momento = agora()
                acaoServico(momento)
                val novaRetencao = if (atualizarRetencao) progresso.retencaoRevisoes() else null
                val eventoOcultar =
                    EventoRevelacaoRevisao(
                        id = proximoIdEvento++,
                        itemId = item.id,
                        revelar = false,
                    )
                val desfazer =
                    AcaoDesfazerRevisao(
                        id = proximoIdEvento++,
                        snapshot = snapshot,
                        filaOrigem = filaOrigem,
                        nomeFalha = nomeFalha,
                        mensagemErroDesfazer = mensagemErroDesfazer,
                        mensagemSnackbar = mensagemSnackbar,
                        atualizarRetencao = atualizarRetencao,
                        manterReveladaAoDesfazer = manterReveladaAoDesfazer,
                    )
                _estado.update { estadoAtual ->
                    val novoEstadoTela =
                        (estadoAtual.estadoTela as? EstadoTela.Sucesso)?.let { sucesso ->
                            val atualizado = atualizarEstadoLocal(sucesso.dados, momento)
                            EstadoTela.Sucesso(
                                if (novaRetencao != null) {
                                    atualizado.copy(retencao = novaRetencao)
                                } else {
                                    atualizado
                                },
                            )
                        } ?: estadoAtual.estadoTela
                    estadoAtual.copy(
                        estadoTela = novoEstadoTela,
                        desfazerPendente = desfazer,
                        eventoRevelacao = eventoOcultar,
                    )
                }
            } catch (cancelamento: CancellationException) {
                throw cancelamento
            } catch (erro: Exception) {
                RegistroFalhas.registrar(nomeFalha, erro)
                _estado.update { it.copy(erroAcao = mensagemErro) }
            } finally {
                _estado.update { it.copy(gravando = it.gravando - item.id) }
            }
        }
    }

    class Factory(
        private val progresso: ServicoProgresso,
        private val agora: () -> Long = System::currentTimeMillis,
        private val zona: ZoneId = ZoneId.systemDefault(),
    ) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            require(modelClass.isAssignableFrom(RevisoesViewModel::class.java))
            return RevisoesViewModel(progresso, agora, zona) as T
        }
    }
}
