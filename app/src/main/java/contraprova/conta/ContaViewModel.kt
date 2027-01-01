package contraprova.conta

import android.net.Uri
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import contraprova.dados.ConfigApp
import contraprova.dados.RegistroFalhas
import contraprova.dados.RepositorioConfig
import contraprova.dados.TipoProvedorIa
import contraprova.dados.alinharPapeisAoConectar
import contraprova.dados.aplicarProvedorEmTodos
import contraprova.ia.Conta
import contraprova.ia.ContaGemini
import contraprova.ia.ErroIa
import contraprova.ia.EstadoConta
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

internal enum class OperacaoConta(
    val mensagemStatus: String,
) {
    SALVANDO_CHAVE_OPENAI("Salvando chave da OpenAI…"),
    SAINDO_OPENAI("Saindo da conta OpenAI…"),
    SALVANDO_CHAVE_GEMINI("Salvando chave do Google AI Studio…"),
    REMOVENDO_CHAVE_GEMINI("Removendo chave do Google AI Studio…"),
    APLICANDO_PROVEDOR("Atualizando papéis de IA…"),
}

internal data class EstadoTelaConta(
    val estadoOpenAi: EstadoConta = EstadoConta.DESCONECTADA,
    val conectadaGemini: Boolean = false,
    val loginOcupado: Boolean = false,
    val erroLogin: String? = null,
    val uriNavegadorPendente: Uri? = null,
    val chaveOpenAi: String = "",
    val mostrarFormularioOpenAi: Boolean = false,
    val chaveOpenAiVisivel: Boolean = false,
    val erroChaveOpenAi: String? = null,
    val chaveGemini: String = "",
    val mostrarFormularioGemini: Boolean = false,
    val chaveGeminiVisivel: Boolean = false,
    val erroChaveGemini: String? = null,
    val operacaoEmAndamento: OperacaoConta? = null,
    val erroOperacao: String? = null,
    val aviso: String? = null,
    val bannerSegundoProvedor: TipoProvedorIa? = null,
    val conclusaoPendente: Boolean = false,
    val configAlteradaPendente: ConfigApp? = null,
) {
    val conectadaOpenAi: Boolean
        get() = estadoOpenAi != EstadoConta.DESCONECTADA

    val ocupado: Boolean
        get() = loginOcupado || operacaoEmAndamento != null
}

internal class ContaViewModel(
    private val conta: Conta,
    private val contaGemini: ContaGemini? = null,
    private val repositorioConfig: RepositorioConfig? = null,
) : ViewModel() {
    var estado by mutableStateOf(
        EstadoTelaConta(
            estadoOpenAi = conta.estado(),
            conectadaGemini = contaGemini?.conectada() ?: false,
        ),
    )
        private set

    private val emPrimeiroPlano = MutableStateFlow(false)
    private var trabalhoLogin: Job? = null
    private var tentativaAtual = 0

    fun atualizarPrimeiroPlano(ativo: Boolean) {
        emPrimeiroPlano.value = ativo
    }

    fun sincronizarEstado() {
        val estadoAtualOpenAi = conta.estado()
        val geminiAtual = contaGemini?.conectada() ?: false
        if (estadoAtualOpenAi != estado.estadoOpenAi || geminiAtual != estado.conectadaGemini) {
            estado =
                estado.copy(
                    estadoOpenAi = estadoAtualOpenAi,
                    conectadaGemini = geminiAtual,
                )
        }
    }

    fun alternarFormularioOpenAi() {
        if (estado.ocupado) return
        estado = estado.copy(mostrarFormularioOpenAi = !estado.mostrarFormularioOpenAi)
    }

    fun editarChaveOpenAi(valor: String) {
        estado = estado.copy(chaveOpenAi = valor, erroChaveOpenAi = null)
    }

    fun alternarVisibilidadeChaveOpenAi() {
        if (estado.ocupado) return
        estado = estado.copy(chaveOpenAiVisivel = !estado.chaveOpenAiVisivel)
    }

    fun alternarFormularioGemini() {
        if (estado.ocupado) return
        estado = estado.copy(mostrarFormularioGemini = !estado.mostrarFormularioGemini)
    }

    fun editarChaveGemini(valor: String) {
        estado = estado.copy(chaveGemini = valor, erroChaveGemini = null)
    }

    fun alternarVisibilidadeChaveGemini() {
        if (estado.ocupado) return
        estado = estado.copy(chaveGeminiVisivel = !estado.chaveGeminiVisivel)
    }

    fun dispensarBannerSegundoProvedor() {
        if (estado.operacaoEmAndamento == OperacaoConta.APLICANDO_PROVEDOR) return
        estado = estado.copy(bannerSegundoProvedor = null)
    }

    fun entrar() {
        if (estado.ocupado) return
        val tentativa = ++tentativaAtual
        estado =
            estado.copy(
                loginOcupado = true,
                erroLogin = null,
                erroOperacao = null,
                aviso = null,
                uriNavegadorPendente = null,
            )
        trabalhoLogin =
            viewModelScope.launch {
                var loginConcluido = false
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
                        loginConcluido = true
                        trabalhoLogin = null
                        val geminiConectada = contaGemini?.conectada() ?: false
                        estado =
                            estado.copy(
                                loginOcupado = false,
                                uriNavegadorPendente = null,
                                estadoOpenAi = conta.estado(),
                                conectadaGemini = geminiConectada,
                            )
                        finalizarConexaoProvedor(
                            provedor = TipoProvedorIa.OPENAI,
                            outroProvedorConectado = geminiConectada,
                        )
                    }
                } catch (e: ErroIa) {
                    if (tentativa == tentativaAtual && !loginConcluido) {
                        estado =
                            estado.copy(
                                loginOcupado = false,
                                uriNavegadorPendente = null,
                                erroLogin = e.message ?: "Não foi possível entrar na conta.",
                            )
                    }
                } catch (e: CancellationException) {
                    throw e
                } catch (_: Exception) {
                    if (tentativa == tentativaAtual && !loginConcluido) {
                        estado =
                            estado.copy(
                                loginOcupado = false,
                                uriNavegadorPendente = null,
                                erroLogin = "Não foi possível concluir a operação.",
                            )
                    }
                } finally {
                    if (tentativa == tentativaAtual) {
                        trabalhoLogin = null
                        if (estado.loginOcupado) {
                            estado = estado.copy(loginOcupado = false, uriNavegadorPendente = null)
                        }
                    }
                }
            }
    }

    fun registrarFalhaAoAbrirNavegador() {
        tentativaAtual++
        val job = trabalhoLogin
        trabalhoLogin = null
        estado =
            estado.copy(
                loginOcupado = false,
                uriNavegadorPendente = null,
                erroLogin = "Nenhum navegador disponível para concluir o login.",
            )
        job?.cancel()
    }

    fun cancelarLogin() {
        tentativaAtual++
        val job = trabalhoLogin
        trabalhoLogin = null
        estado =
            estado.copy(
                loginOcupado = false,
                erroLogin = null,
                uriNavegadorPendente = null,
            )
        job?.cancel()
    }

    fun salvarChaveOpenAi() {
        val chave = estado.chaveOpenAi
        if (estado.ocupado || chave.isBlank()) return
        estado =
            estado.copy(
                operacaoEmAndamento = OperacaoConta.SALVANDO_CHAVE_OPENAI,
                erroChaveOpenAi = null,
                erroOperacao = null,
                aviso = null,
            )
        executarOperacaoConta(
            onFalha = { falha ->
                estado =
                    estado.copy(
                        erroChaveOpenAi =
                            when (falha) {
                                is ErroIa -> falha.message ?: ERRO_GENERICO_CONTA
                                else -> ERRO_GENERICO_CONTA
                            },
                    )
            },
        ) {
            conta.definirChaveApi(chave)
            val geminiConectada = contaGemini?.conectada() ?: false
            estado =
                estado.copy(
                    chaveOpenAi = "",
                    chaveOpenAiVisivel = false,
                    mostrarFormularioOpenAi = false,
                    estadoOpenAi = conta.estado(),
                    conectadaGemini = geminiConectada,
                )
            finalizarConexaoProvedor(
                provedor = TipoProvedorIa.OPENAI,
                outroProvedorConectado = geminiConectada,
            )
        }
    }

    fun sairOpenAi() {
        if (estado.ocupado) return
        estado =
            estado.copy(
                operacaoEmAndamento = OperacaoConta.SAINDO_OPENAI,
                erroOperacao = null,
                erroChaveOpenAi = null,
                aviso = null,
            )
        executarOperacaoConta(
            onFalha = {
                estado = estado.copy(erroOperacao = ERRO_GENERICO_CONTA)
            },
        ) {
            val revogada = conta.sair()
            val avisoRevogacao = if (revogada) null else AVISO_REVOGACAO_NAO_CONFIRMADA
            estado =
                estado.copy(
                    estadoOpenAi = conta.estado(),
                    aviso = avisoRevogacao,
                    bannerSegundoProvedor =
                        if (estado.bannerSegundoProvedor == TipoProvedorIa.OPENAI) {
                            null
                        } else {
                            estado.bannerSegundoProvedor
                        },
                    conclusaoPendente = true,
                )
        }
    }

    fun salvarChaveGemini() {
        val gemini = contaGemini ?: return
        val chave = estado.chaveGemini
        if (estado.ocupado || chave.isBlank()) return
        estado =
            estado.copy(
                operacaoEmAndamento = OperacaoConta.SALVANDO_CHAVE_GEMINI,
                erroChaveGemini = null,
                erroOperacao = null,
                aviso = null,
            )
        executarOperacaoConta(
            onFalha = { falha ->
                estado =
                    estado.copy(
                        erroChaveGemini =
                            when (falha) {
                                is ErroIa ->
                                    falha.message ?: "Não foi possível salvar a chave do Google AI Studio."
                                else -> "Não foi possível salvar a chave do Google AI Studio. Tente de novo."
                            },
                    )
            },
        ) {
            gemini.definirChaveApi(chave)
            val estadoAtualOpenAi = conta.estado()
            estado =
                estado.copy(
                    chaveGemini = "",
                    chaveGeminiVisivel = false,
                    mostrarFormularioGemini = false,
                    estadoOpenAi = estadoAtualOpenAi,
                    conectadaGemini = gemini.conectada(),
                )
            finalizarConexaoProvedor(
                provedor = TipoProvedorIa.GEMINI,
                outroProvedorConectado = estadoAtualOpenAi != EstadoConta.DESCONECTADA,
            )
        }
    }

    fun removerChaveGemini() {
        val gemini = contaGemini ?: return
        if (estado.ocupado) return
        estado =
            estado.copy(
                operacaoEmAndamento = OperacaoConta.REMOVENDO_CHAVE_GEMINI,
                erroChaveGemini = null,
                erroOperacao = null,
                aviso = null,
            )
        executarOperacaoConta(
            onFalha = {
                estado =
                    estado.copy(
                        erroOperacao = "Não foi possível remover a chave do Google AI Studio. Tente de novo.",
                    )
            },
        ) {
            gemini.removerChave()
            estado =
                estado.copy(
                    conectadaGemini = gemini.conectada(),
                    bannerSegundoProvedor =
                        if (estado.bannerSegundoProvedor == TipoProvedorIa.GEMINI) {
                            null
                        } else {
                            estado.bannerSegundoProvedor
                        },
                    conclusaoPendente = true,
                )
        }
    }

    fun aplicarProvedorEmTodos(novoProvedor: TipoProvedorIa) {
        val repo = repositorioConfig ?: return
        if (estado.ocupado) return
        estado =
            estado.copy(
                operacaoEmAndamento = OperacaoConta.APLICANDO_PROVEDOR,
                erroOperacao = null,
            )
        executarOperacaoConta(
            onFalha = { falha ->
                RegistroFalhas.registrar("aplicar provedor em todos", falha)
                estado = estado.copy(aviso = "Não foi possível atualizar os papéis agora.")
            },
        ) {
            val nova = repo.atualizar { it.aplicarProvedorEmTodos(novoProvedor) }
            estado =
                estado.copy(
                    configAlteradaPendente = nova,
                    bannerSegundoProvedor = null,
                    aviso = "Todos os papéis agora usam ${novoProvedor.rotulo}.",
                )
        }
    }

    /** A tela consome a URI pendente uma única vez e abre o navegador com o Context atual. */
    fun consumirUriNavegador(): Uri? {
        val uri = estado.uriNavegadorPendente ?: return null
        estado = estado.copy(uriNavegadorPendente = null)
        return uri
    }

    /** A tela consome a conclusão uma única vez, evitando redirecionar ao reabrir a Conta. */
    fun consumirConclusao(): Boolean {
        if (!estado.conclusaoPendente) return false
        estado = estado.copy(conclusaoPendente = false)
        return true
    }

    /** A tela consome a configuração atualizada uma única vez após conclusão ou alinhamento. */
    fun consumirConfigAlterada(): ConfigApp? {
        val config = estado.configAlteradaPendente ?: return null
        estado = estado.copy(configAlteradaPendente = null)
        return config
    }

    private suspend fun finalizarConexaoProvedor(
        provedor: TipoProvedorIa,
        outroProvedorConectado: Boolean,
    ) {
        val repo = repositorioConfig
        if (outroProvedorConectado && repo != null) {
            estado = estado.copy(bannerSegundoProvedor = provedor)
            return
        }
        if (repo != null) {
            val assumiuOperacao = estado.operacaoEmAndamento == null
            if (assumiuOperacao) {
                estado = estado.copy(operacaoEmAndamento = OperacaoConta.APLICANDO_PROVEDOR)
            }
            try {
                var mudou = false
                val alinhada =
                    repo.atualizar { atual ->
                        val nova = alinharPapeisAoConectar(atual, provedor, outroProvedorConectado = false)
                        mudou = nova != atual
                        nova
                    }
                if (mudou) {
                    estado = estado.copy(configAlteradaPendente = alinhada)
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                RegistroFalhas.registrar("alinhar papéis de IA", e)
            } finally {
                if (assumiuOperacao) {
                    estado = estado.copy(operacaoEmAndamento = null)
                }
            }
        }
        estado = estado.copy(conclusaoPendente = true)
    }

    private fun executarOperacaoConta(
        onFalha: (Exception) -> Unit,
        operar: suspend () -> Unit,
    ) {
        viewModelScope.launch {
            try {
                operar()
            } catch (cancelamento: CancellationException) {
                throw cancelamento
            } catch (falha: Exception) {
                onFalha(falha)
            } finally {
                estado = estado.copy(operacaoEmAndamento = null)
            }
        }
    }

    internal companion object {
        const val ERRO_GENERICO_CONTA =
            "Não foi possível concluir a operação. Confira a conexão e tente novamente."
        const val AVISO_REVOGACAO_NAO_CONFIRMADA =
            "Sessão removida deste aparelho; não foi possível confirmar a revogação na OpenAI."
    }
}
