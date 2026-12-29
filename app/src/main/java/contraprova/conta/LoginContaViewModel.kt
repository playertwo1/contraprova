package contraprova.conta

import android.net.Uri
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import contraprova.ia.Conta
import contraprova.ia.ErroIa
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

internal data class EstadoLogin(
    val ocupado: Boolean = false,
    val erro: String? = null,
    val concluido: Boolean = false,
    val uriNavegadorPendente: Uri? = null,
)

internal class LoginContaViewModel(
    private val conta: Conta,
) : ViewModel() {
    var estado by mutableStateOf(EstadoLogin())
        private set

    private val emPrimeiroPlano = MutableStateFlow(false)
    private var trabalhoLogin: Job? = null
    private var tentativaAtual = 0

    fun atualizarPrimeiroPlano(ativo: Boolean) {
        emPrimeiroPlano.value = ativo
    }

    fun entrar() {
        if (estado.ocupado) return
        val tentativa = ++tentativaAtual
        estado = EstadoLogin(ocupado = true)
        trabalhoLogin =
            viewModelScope.launch {
                try {
                    conta.entrarComChatGpt(
                        aguardarRetorno = { emPrimeiroPlano.first { it } },
                        abrirNavegador = { uri ->
                            if (tentativa == tentativaAtual) {
                                estado = estado.copy(uriNavegadorPendente = uri)
                            }
                        },
                    )
                    if (tentativa == tentativaAtual) {
                        estado = EstadoLogin(concluido = true)
                    }
                } catch (e: ErroIa) {
                    if (tentativa == tentativaAtual) {
                        estado = EstadoLogin(erro = e.message ?: "Não foi possível entrar na conta.")
                    }
                } catch (e: CancellationException) {
                    throw e
                } catch (_: Exception) {
                    if (tentativa == tentativaAtual) {
                        estado = EstadoLogin(erro = "Não foi possível concluir a operação.")
                    }
                } finally {
                    if (tentativa == tentativaAtual) {
                        trabalhoLogin = null
                        if (estado.ocupado) {
                            estado = estado.copy(ocupado = false, uriNavegadorPendente = null)
                        }
                    }
                }
            }
    }

    fun registrarFalhaAoAbrirNavegador() {
        tentativaAtual++
        val job = trabalhoLogin
        trabalhoLogin = null
        estado = EstadoLogin(erro = "Nenhum navegador disponível para concluir o login.")
        job?.cancel()
    }

    fun cancelarLogin() {
        tentativaAtual++
        val job = trabalhoLogin
        trabalhoLogin = null
        estado = EstadoLogin()
        job?.cancel()
    }

    /** A tela consome a URI pendente uma única vez e abre o navegador com o Context atual. */
    fun consumirUriNavegador(): Uri? {
        val uri = estado.uriNavegadorPendente ?: return null
        estado = estado.copy(uriNavegadorPendente = null)
        return uri
    }

    /** A tela consome a conclusão uma única vez, evitando redirecionar ao reabrir a Conta. */
    fun consumirConcluido(): Boolean {
        if (!estado.concluido) return false
        estado = estado.copy(concluido = false)
        return true
    }
}
