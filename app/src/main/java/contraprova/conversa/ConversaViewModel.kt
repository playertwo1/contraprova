package contraprova.conversa

import androidx.lifecycle.SavedStateHandle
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
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.util.UUID

data class EstadoTelaConversa(
    val sessao: SessaoConversa,
    val texto: String = "",
    val carregando: Boolean = false,
    val erro: ErroIa? = null,
    val folhaDicaAberta: Boolean = false,
    val dicaLocal: DicaLocalConversa? = null,
    val dicaIa: DicaIaConversa? = null,
    val carregandoDicaIa: Boolean = false,
    val erroDicaIa: ErroIa? = null,
)

/** Mantém o rascunho e as operações da conversa enquanto a tela é recriada. */
class ConversaViewModel(
    private val caso: Caso,
    inicial: SessaoConversa,
    private val cliente: ClienteVirtual,
    private val arquivo: ArquivoConversas,
    private val treinadorLocal: TreinadorConversaLocal = TreinadorConversaLocal(),
    private val treinadorIa: TreinadorConversa? = null,
    private val salvo: SavedStateHandle = SavedStateHandle(),
) : ViewModel() {
    init {
        // Resposta gravada em segundo plano: o estado salvo ainda traz como rascunho uma fala que já está na sessão.
        if (inicial.mensagens.any { it.id == salvo.get<String>(CHAVE_FALA_ENVIADA) }) esquecerRascunho()
    }

    private val _estado = MutableStateFlow(EstadoTelaConversa(inicial, texto = salvo.get<String>(CHAVE_RASCUNHO) ?: ""))
    val estado: StateFlow<EstadoTelaConversa> = _estado.asStateFlow()
    private var respostaPendente: Job? = null
    private var dicaIaPendente: Job? = null
    private val travaSalvar = Mutex()
    private var versaoSessao: Long = 0L
    private var aoSessao: ((SessaoConversa) -> Unit)? = null
    private var sessaoPendenteEntrega: SessaoConversa? = null

    // Ritmo dos ditados da fala em montagem: só em memória; some quando a fala é gravada ou o rascunho é descartado.
    private var ritmoAcumulado: RitmoFala? = null

    /**
     * A tela registra o callback atual ao entrar na composição e o solta ao sair.
     * Assim, após recriação, o ViewModel nunca chama um callback de uma tela antiga
     * e entrega atualizações concluídas enquanto a tela estava desanexada.
     */
    fun definirAoSessao(callback: ((SessaoConversa) -> Unit)?) {
        aoSessao = callback
        if (callback != null) {
            val pendente = sessaoPendenteEntrega
            if (pendente != null) {
                sessaoPendenteEntrega = null
                callback(pendente)
            }
        }
    }

    private fun notificarSessao(sessao: SessaoConversa) {
        val callback = aoSessao
        if (callback != null) {
            sessaoPendenteEntrega = null
            callback(sessao)
        } else {
            sessaoPendenteEntrega = sessao
        }
    }

    fun editar(texto: String) {
        salvo[CHAVE_RASCUNHO] = texto
        if (texto.isBlank()) ritmoAcumulado = null
        _estado.value = _estado.value.copy(texto = texto)
    }

    /** Soma o ritmo de um ditado ao da fala em montagem; ditados seguidos viram uma fala só. */
    fun anexarRitmo(ritmo: RitmoFala) {
        val atual = ritmoAcumulado
        ritmoAcumulado =
            if (atual == null) {
                ritmo
            } else {
                RitmoFala(
                    duracaoMs = atual.duracaoMs + ritmo.duracaoMs,
                    palavras = atual.palavras + ritmo.palavras,
                    pausas = atual.pausas + ritmo.pausas,
                )
            }
    }

    fun abrirDica() {
        val atual = _estado.value
        val fechado =
            atual.sessao.encerramento != null || falasDoGerente(atual.sessao) >= cliente.limiteFalas
        if (fechado || atual.carregando) return
        val local = treinadorLocal.gerar(caso, atual.sessao)
        _estado.value =
            atual.copy(
                folhaDicaAberta = true,
                dicaLocal = local,
                erroDicaIa = null,
            )
    }

    fun fecharDica() {
        dicaIaPendente?.cancel()
        dicaIaPendente = null
        _estado.value =
            _estado.value.copy(
                folhaDicaAberta = false,
                carregandoDicaIa = false,
            )
    }

    fun solicitarDicaIa() {
        if (dicaIaPendente?.isActive == true) return
        val atual = _estado.value
        val servicoIa = treinadorIa
        if (servicoIa == null) {
            _estado.value =
                atual.copy(
                    erroDicaIa =
                        ErroIa(
                            "Sugestão da IA indisponível no momento. Continue com as sugestões rápidas offline acima.",
                            TipoErroIa.OUTRO,
                        ),
                )
            return
        }
        _estado.value = atual.copy(carregandoDicaIa = true, erroDicaIa = null)
        dicaIaPendente =
            viewModelScope.launch {
                try {
                    val sugestao = servicoIa.sugerir(caso, _estado.value.sessao)
                    currentCoroutineContext().ensureActive()
                    _estado.value = _estado.value.copy(dicaIa = sugestao, erroDicaIa = null)
                } catch (cancelamento: CancellationException) {
                    throw cancelamento
                } catch (erro: ErroIa) {
                    val mensagem =
                        when (erro.tipo) {
                            TipoErroIa.SEM_INTERNET -> "Sem conexão no momento. Continue com as sugestões rápidas offline acima."
                            TipoErroIa.COTA -> "Limite da IA atingido no momento. Continue com as sugestões rápidas offline acima."
                            TipoErroIa.AUTENTICACAO ->
                                erro.message?.takeIf(String::isNotBlank)
                                    ?: "Sua sessão expirou. Entre de novo na sua conta ou continue com as sugestões rápidas offline acima."
                            else ->
                                erro.message?.takeIf(String::isNotBlank)
                                    ?: "Não foi possível gerar sugestão da IA agora. Continue com as sugestões rápidas offline acima."
                        }
                    _estado.value = _estado.value.copy(erroDicaIa = ErroIa(mensagem, erro.tipo))
                } catch (_: Exception) {
                    _estado.value =
                        _estado.value.copy(
                            erroDicaIa =
                                ErroIa(
                                    "Não foi possível gerar sugestão da IA agora. Continue com as sugestões rápidas offline acima.",
                                    TipoErroIa.OUTRO,
                                ),
                        )
                } finally {
                    _estado.value = _estado.value.copy(carregandoDicaIa = false)
                    dicaIaPendente = null
                }
            }
    }

    fun cancelarDicaIa() {
        dicaIaPendente?.cancel()
        dicaIaPendente = null
        _estado.value = _estado.value.copy(carregandoDicaIa = false)
    }

    /** Preenche o rascunho de fala sem enviar automaticamente e registra o uso da dica na sessão. */
    fun aplicarDica(sugestao: String) {
        val limpa = sugestao.trim()
        if (limpa.isEmpty()) return
        ritmoAcumulado = null
        salvo[CHAVE_RASCUNHO] = limpa
        dicaIaPendente?.cancel()
        dicaIaPendente = null
        val atual = _estado.value
        val atualizada =
            atual.sessao.copy(
                dicasUsadas = atual.sessao.dicasUsadas + 1,
                atualizadaEm = System.currentTimeMillis(),
            )
        val versao = ++versaoSessao
        _estado.value =
            atual.copy(
                sessao = atualizada,
                texto = limpa,
                folhaDicaAberta = false,
                carregandoDicaIa = false,
            )
        viewModelScope.launch {
            try {
                withContext(NonCancellable) {
                    travaSalvar.withLock {
                        if (versao != versaoSessao) return@withLock
                        arquivo.salvar(atualizada)
                        if (versao != versaoSessao) return@withLock
                        notificarSessao(atualizada)
                    }
                }
            } catch (cancelamento: CancellationException) {
                throw cancelamento
            } catch (_: Exception) {
                // Rascunho e contador permanecem em memória e serão gravados no próximo turno.
            }
        }
    }

    fun enviar() {
        val atual = _estado.value
        if (respostaPendente?.isActive == true) return
        if (!podeEnviar(atual.sessao, cliente.limiteFalas, atual.texto, atual.carregando)) return
        dicaIaPendente?.cancel()
        dicaIaPendente = null
        val fala = atual.texto.trim()
        val idFala = UUID.randomUUID().toString()
        val ritmoEnviado = ritmoAcumulado
        salvo[CHAVE_FALA_ENVIADA] = idFala
        val base =
            atual.sessao.copy(
                mensagens =
                    atual.sessao.mensagens +
                        Mensagem(
                            idFala,
                            Autor.GERENTE,
                            fala,
                            System.currentTimeMillis(),
                            ritmo = ritmoEnviado,
                        ),
                atualizadaEm = System.currentTimeMillis(),
            )
        _estado.value =
            atual.copy(
                sessao = base,
                texto = "",
                erro = null,
                carregando = true,
                folhaDicaAberta = false,
                carregandoDicaIa = false,
            )
        respostaPendente =
            viewModelScope.launch {
                try {
                    val turno = cliente.responder(caso, base, fala)
                    val final =
                        base.copy(
                            mensagens =
                                base.mensagens +
                                    Mensagem(
                                        UUID.randomUUID().toString(),
                                        Autor.CLIENTE,
                                        turno.resposta,
                                        System.currentTimeMillis(),
                                        fatosRevelados = turno.fatosRevelados.distinct(),
                                    ),
                            fatosRevelados = (base.fatosRevelados + turno.fatosRevelados).distinct(),
                            humor = turno.humor,
                            encerramento = turno.encerrar,
                            atualizadaEm = System.currentTimeMillis(),
                        )
                    // Cancelamento antes deste ponto não grava nada.
                    currentCoroutineContext().ensureActive()
                    // Depois que a escrita começa, ela e a publicação do estado terminam mesmo se a coroutine for cancelada.
                    withContext(NonCancellable) {
                        travaSalvar.withLock {
                            versaoSessao++
                            arquivo.salvar(final)
                            // Só com a resposta gravada a fala deixa de ser rascunho; antes disso ela volta se o processo cair.
                            esquecerRascunho()
                            // Limpa só o ritmo que foi nesta fala; um ditado feito durante a espera fica para a próxima.
                            if (ritmoAcumulado === ritmoEnviado) ritmoAcumulado = null
                            _estado.value =
                                _estado.value.copy(
                                    sessao = final,
                                    erro = null,
                                    dicaLocal = null,
                                    dicaIa = null,
                                    erroDicaIa = null,
                                )
                            notificarSessao(final)
                        }
                    }
                } catch (cancelamento: CancellationException) {
                    restaurar(atual, null)
                    throw cancelamento
                } catch (erro: ErroIa) {
                    restaurar(atual, erro)
                } catch (_: Exception) {
                    restaurar(
                        atual,
                        ErroIa("Não foi possível obter a resposta. Tente novamente.", TipoErroIa.OUTRO),
                    )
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
    private fun restaurar(
        anterior: EstadoTelaConversa,
        erro: ErroIa?,
    ) {
        _estado.value =
            _estado.value.copy(sessao = anterior.sessao, texto = anterior.texto, erro = erro)
    }

    private fun esquecerRascunho() {
        salvo.remove<String>(CHAVE_RASCUNHO)
        salvo.remove<String>(CHAVE_FALA_ENVIADA)
    }

    private companion object {
        const val CHAVE_RASCUNHO = "conversa.rascunho"
        const val CHAVE_FALA_ENVIADA = "conversa.falaEnviada"
    }
}
