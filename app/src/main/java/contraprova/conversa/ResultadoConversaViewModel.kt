package contraprova.conversa

import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import contraprova.caso.Caso
import kotlinx.coroutines.flow.StateFlow

internal class ResultadoConversaViewModel(
    private val caso: Caso,
    inicial: SessaoConversa,
    private val avaliador: AvaliadorConversa,
    arquivo: ArquivoConversas,
) : ViewModel() {
    private val executor =
        ExecutorOperacaoSessao(
            inicial = inicial,
            arquivo = arquivo,
            scope = viewModelScope,
            mensagemErroGenerico = "A avaliação não pôde ser concluída. Tente novamente.",
            recarregarAntesDaOperacao = true,
        )
    val estado: StateFlow<EstadoOperacaoSessao> = executor.estado

    fun definirAoSessao(callback: ((SessaoConversa) -> Unit)?) {
        executor.definirAoSessao(callback)
    }

    fun sincronizarEntrada(
        inicial: SessaoConversa,
        limparEstadoAnterior: Boolean,
    ) {
        executor.sincronizarEntrada(inicial, limparEstadoAnterior)
    }

    fun avaliar() {
        executor.executar(
            operacao = { baseAvaliacao -> avaliador.avaliar(caso, baseAvaliacao) },
            mesclar = { maisRecente, avaliacao ->
                maisRecente.copy(
                    avaliacao = avaliacao,
                    resumoEntrega = calcularResumoEntrega(maisRecente),
                )
            },
        )
    }

    fun avaliarInicialSeNecessario() {
        executor.executarInicialSeNecessario({ it.avaliacao == null }, ::avaliar)
    }

    fun alterar(
        aoFalhar: () -> Unit,
        transformar: (SessaoConversa) -> SessaoConversa,
    ) = executor.alterar(aoFalhar, transformar)

    fun cancelar() {
        executor.cancelar()
    }
}
