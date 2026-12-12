package contraprova.conversa

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import contraprova.caso.Caso
import contraprova.ia.ErroIa
import contraprova.ia.TipoErroIa
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.UUID

data class EstadoTelaConversa(
    val sessao: SessaoConversa,
    val texto: String = "",
    val carregando: Boolean = false,
    val erro: ErroIa? = null,
)

/** Mantém o rascunho e as operações da conversa enquanto a tela é recriada. */
class ConversaViewModel(
    private val caso: Caso,
    inicial: SessaoConversa,
    private val cliente: ClienteVirtual,
    private val arquivo: ArquivoConversas,
) : ViewModel() {
    private val _estado = MutableStateFlow(EstadoTelaConversa(inicial))
    val estado: StateFlow<EstadoTelaConversa> = _estado.asStateFlow()
    private var respostaPendente: Job? = null
    private var aoSessao: ((SessaoConversa) -> Unit)? = null

    /**
     * A tela registra o callback atual ao entrar na composição e o solta ao sair.
     * Assim, após recriação, o ViewModel nunca chama um callback de uma tela antiga.
     */
    fun definirAoSessao(callback: ((SessaoConversa) -> Unit)?) {
        aoSessao = callback
    }

    fun editar(texto: String) {
        _estado.value = _estado.value.copy(texto = texto)
    }

    fun enviar() {
        val atual = _estado.value
        if (respostaPendente?.isActive == true) return
        if (!podeEnviar(atual.sessao, cliente.limiteFalas, atual.texto, atual.carregando)) return
        val fala = atual.texto.trim()
        val base = atual.sessao.copy(
            mensagens = atual.sessao.mensagens + Mensagem(UUID.randomUUID().toString(), Autor.GERENTE, fala, System.currentTimeMillis()),
            atualizadaEm = System.currentTimeMillis(),
        )
        _estado.value = atual.copy(sessao = base, texto = "", erro = null, carregando = true)
        respostaPendente = viewModelScope.launch {
            try {
                val turno = cliente.responder(caso, base, fala)
                val final = base.copy(
                    mensagens = base.mensagens + Mensagem(UUID.randomUUID().toString(), Autor.CLIENTE, turno.resposta, System.currentTimeMillis()),
                    fatosRevelados = (base.fatosRevelados + turno.fatosRevelados).distinct(),
                    humor = turno.humor,
                    encerramento = turno.encerrar,
                    atualizadaEm = System.currentTimeMillis(),
                )
                // Cancelamento antes deste ponto não grava nada.
                currentCoroutineContext().ensureActive()
                // Depois que a escrita começa, ela e a publicação do estado terminam mesmo se a coroutine for cancelada.
                withContext(NonCancellable) {
                    arquivo.salvar(final)
                    _estado.value = _estado.value.copy(sessao = final, erro = null)
                    aoSessao?.invoke(final)
                }
            } catch (cancelamento: CancellationException) {
                restaurar(atual, null)
                throw cancelamento
            } catch (erro: ErroIa) {
                restaurar(atual, erro)
            } catch (_: Exception) {
                restaurar(atual, ErroIa("Não foi possível obter a resposta. Tente novamente.", TipoErroIa.OUTRO))
            } finally {
                _estado.value = _estado.value.copy(carregando = false)
                respostaPendente = null
            }
        }
    }

    fun cancelar() {
        respostaPendente?.cancel()
    }

    /**
     * Volta à sessão e ao texto de antes do envio, somente em memória: a fala do gerente
     * nunca foi gravada, então não há rollback no arquivo.
     */
    private fun restaurar(anterior: EstadoTelaConversa, erro: ErroIa?) {
        _estado.value = _estado.value.copy(sessao = anterior.sessao, texto = anterior.texto, erro = erro)
    }
}
