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
    val editandoMensagemId: String? = null,
    val avisoDadosReais: AvisoDadosReais? = null,
)

/** Dados da fala em edição; nulo quando nada está sendo editado. */
internal fun EstadoTelaConversa.edicao(): ContextoEdicaoMensagem? = editandoMensagemId?.let { contextoEdicaoMensagem(sessao, it) }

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
        val editandoSalvo = salvo.get<String>(CHAVE_EDITANDO_ID)
        if (editandoSalvo != null && contextoEdicaoMensagem(inicial, editandoSalvo) == null) {
            salvo[CHAVE_RASCUNHO] = salvo.get<String>(CHAVE_RASCUNHO_PRE_EDICAO) ?: ""
            salvo.remove<String>(CHAVE_EDITANDO_ID)
            salvo.remove<String>(CHAVE_RASCUNHO_PRE_EDICAO)
        }
    }

    private val _estado =
        MutableStateFlow(
            EstadoTelaConversa(
                sessao =
                    if (inicial.regras != null && inicial.estadoMental == null) {
                        inicial.copy(
                            estadoMental =
                                EstadoMentalCliente(
                                    confianca = inicial.confiancaDePartida,
                                    emocao = inicial.humor.takeIf(String::isNotBlank) ?: "neutro",
                                ),
                        )
                    } else {
                        inicial
                    },
                texto = salvo.get<String>(CHAVE_RASCUNHO) ?: "",
                editandoMensagemId = salvo.get<String>(CHAVE_EDITANDO_ID),
            ),
        )
    val estado: StateFlow<EstadoTelaConversa> = _estado.asStateFlow()
    private var respostaPendente: Job? = null
    private var dicaIaPendente: Job? = null
    private val travaSalvar = Mutex()
    private var versaoSessao: Long = 0L
    private val entregaSessao = EntregaSessaoPendente()

    // Ritmo dos ditados da fala em montagem: só em memória; some quando a fala é gravada ou o rascunho é descartado.
    private var ritmoAcumulado: RitmoFala? = null
    private var ritmoAntesEdicao: RitmoFala? = null

    /**
     * A tela registra o callback atual ao entrar na composição e o solta ao sair.
     * Assim, após recriação, o ViewModel nunca chama um callback de uma tela antiga
     * e entrega atualizações concluídas enquanto a tela estava desanexada.
     */
    fun definirAoSessao(callback: ((SessaoConversa) -> Unit)?) {
        entregaSessao.definirCallback(callback)
    }

    fun editar(texto: String) {
        salvo[CHAVE_RASCUNHO] = texto
        if (texto.isBlank()) ritmoAcumulado = null
        val atual = _estado.value
        val avisoAtualizado =
            if (atual.avisoDadosReais != null) {
                detectarDadosBancariosReais(texto).takeIf { it.isNotEmpty() }?.let(::criarAvisoDadosReais)
            } else {
                null
            }
        _estado.value = atual.copy(texto = texto, avisoDadosReais = avisoAtualizado)
    }

    /** Entra no modo de edição inline de uma fala enviada do gerente, preservando o rascunho prévio. */
    fun iniciarEdicao(mensagemId: String) {
        val atual = _estado.value
        if (atual.carregando || respostaPendente?.isActive == true) return
        val contexto = contextoEdicaoMensagem(atual.sessao, mensagemId) ?: return
        if (atual.editandoMensagemId == mensagemId) return
        dicaIaPendente?.cancel()
        dicaIaPendente = null
        if (atual.editandoMensagemId == null) {
            salvo[CHAVE_RASCUNHO_PRE_EDICAO] = atual.texto
            ritmoAntesEdicao = ritmoAcumulado
        }
        ritmoAcumulado = null
        salvo[CHAVE_EDITANDO_ID] = mensagemId
        salvo[CHAVE_RASCUNHO] = contexto.textoOriginal
        _estado.value =
            atual.copy(
                editandoMensagemId = mensagemId,
                texto = contexto.textoOriginal,
                erro = null,
                avisoDadosReais = null,
                folhaDicaAberta = false,
                carregandoDicaIa = false,
            )
    }

    /** Sai do modo de edição sem alterar a conversa e restaura o rascunho digitado antes da edição. */
    fun cancelarEdicao() {
        val atual = _estado.value
        if (atual.editandoMensagemId == null || atual.carregando) return
        val rascunhoPrevio = salvo.get<String>(CHAVE_RASCUNHO_PRE_EDICAO) ?: ""
        ritmoAcumulado = ritmoAntesEdicao
        ritmoAntesEdicao = null
        salvo.remove<String>(CHAVE_EDITANDO_ID)
        salvo.remove<String>(CHAVE_RASCUNHO_PRE_EDICAO)
        salvo[CHAVE_RASCUNHO] = rascunhoPrevio
        _estado.value =
            atual.copy(
                editandoMensagemId = null,
                texto = rascunhoPrevio,
                erro = null,
                avisoDadosReais = null,
            )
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
        if (!atual.sessao.treinadorLigado ||
            atual.sessao.fechada(atual.sessao.limiteDeFalas(cliente.limiteFalas)) ||
            atual.carregando ||
            atual.editandoMensagemId != null
        ) {
            return
        }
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
        if (atual.editandoMensagemId != null) return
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
                    // Uma sugestão cancelada pode terminar depois de outra já pedida: só o pedido atual encerra a espera.
                    if (dicaIaPendente == null || dicaIaPendente === currentCoroutineContext()[Job]) {
                        _estado.value = _estado.value.copy(carregandoDicaIa = false)
                        dicaIaPendente = null
                    }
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
        val atual = _estado.value
        if (atual.editandoMensagemId != null) return
        val limpa = sugestao.trim()
        if (limpa.isEmpty()) return
        // Segundo toque enquanto a folha se fecha: a mesma dica não conta duas vezes.
        if (!atual.folhaDicaAberta && atual.sessao.dicasUsadas > 0 && limpa == atual.texto) return
        ritmoAcumulado = null
        salvo[CHAVE_RASCUNHO] = limpa
        dicaIaPendente?.cancel()
        dicaIaPendente = null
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
                avisoDadosReais = null,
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
                        entregaSessao.notificar(atualizada)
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
        val editandoId = atual.editandoMensagemId
        val emEdicao = editandoId != null
        val limiteFalas = atual.sessao.limiteDeFalas(cliente.limiteFalas)
        if (!podeEnviar(atual.sessao, limiteFalas, atual.texto, atual.carregando, editando = emEdicao)) return
        val fala = atual.texto.trim()
        val dadosReais = detectarDadosBancariosReais(fala)
        if (dadosReais.isNotEmpty()) {
            _estado.value =
                atual.copy(
                    avisoDadosReais = criarAvisoDadosReais(dadosReais),
                    erro = null,
                )
            return
        }
        val sessaoBase = if (editandoId != null) retrocederAntesDe(atual.sessao, editandoId) ?: return else atual.sessao
        dicaIaPendente?.cancel()
        dicaIaPendente = null
        val idFala = UUID.randomUUID().toString()
        val ritmoEnviado = ritmoAcumulado
        salvo[CHAVE_FALA_ENVIADA] = idFala
        val agoraEnvio = System.currentTimeMillis()
        val base =
            sessaoBase.copy(
                mensagens =
                    sessaoBase.mensagens +
                        Mensagem(
                            idFala,
                            Autor.GERENTE,
                            fala,
                            agoraEnvio,
                            ritmo = ritmoEnviado,
                        ),
                atualizadaEm = agoraEnvio,
            )
        _estado.value =
            atual.copy(
                sessao = base,
                texto = "",
                erro = null,
                avisoDadosReais = null,
                carregando = true,
                folhaDicaAberta = false,
                carregandoDicaIa = false,
            )
        respostaPendente =
            viewModelScope.launch {
                try {
                    val turno = cliente.responder(caso, base, fala)
                    val agoraResposta = System.currentTimeMillis()
                    val regras = base.regras
                    val estadoAnterior =
                        base.estadoMental ?: EstadoMentalCliente(
                            confianca = base.confiancaDePartida,
                            emocao = base.humor.takeIf(String::isNotBlank) ?: "neutro",
                        )
                    val novaConfianca = limitarPassoConfianca(estadoAnterior.confianca, turno.confianca, regras?.quedaMaxima ?: 1)
                    val novaPreocupacao =
                        if (turno.preocupacaoAtualizada) {
                            turno.preocupacaoAberta?.takeIf(String::isNotBlank)
                        } else {
                            turno.preocupacaoAberta?.takeIf(String::isNotBlank) ?: estadoAnterior.preocupacaoAberta
                        }
                    val novoEstadoMental =
                        EstadoMentalCliente(
                            confianca = novaConfianca,
                            emocao = turno.humor,
                            preocupacaoAberta = novaPreocupacao,
                        )
                    val idResposta = UUID.randomUUID().toString()
                    val mudancasAtualizadas =
                        if (novaConfianca != estadoAnterior.confianca) {
                            base.mudancasConfianca +
                                MudancaConfianca(
                                    mensagemGerenteId = idFala,
                                    mensagemClienteId = idResposta,
                                    de = estadoAnterior.confianca,
                                    para = novaConfianca,
                                    motivo = turno.motivoConfianca.orEmpty(),
                                )
                        } else {
                            base.mudancasConfianca
                        }
                    val naoAceitaViolado =
                        limiteNaoAceitaAtivo(
                            naoAceita = base.persona?.naoAceita,
                            preocupacaoAberta = novaPreocupacao,
                            motivoConfianca = turno.motivoConfianca,
                            falaGerente = fala,
                        )
                    val tipoDoTurno =
                        regras
                            ?.validarEncerramento(turno.tipoEncerramento, novaConfianca, naoAceitaViolado)
                            ?.takeIf { !turno.encerrar.isNullOrBlank() }
                    val cansou = regras != null && tipoDoTurno == null && falasDoGerente(base) >= limiteFalas
                    val encerramento =
                        when {
                            regras == null || tipoDoTurno != null -> turno.encerrar
                            cansou -> "O cliente se cansou e encerrou a conversa."
                            else -> null
                        }
                    val final =
                        base.copy(
                            mensagens =
                                base.mensagens +
                                    Mensagem(
                                        idResposta,
                                        Autor.CLIENTE,
                                        turno.resposta,
                                        agoraResposta,
                                        fatosRevelados = turno.fatosRevelados.distinct(),
                                        humor = turno.humor,
                                        confiancaApos = novaConfianca,
                                        preocupacaoApos = novaPreocupacao,
                                    ),
                            fatosRevelados = (base.fatosRevelados + turno.fatosRevelados).distinct(),
                            humor = turno.humor,
                            encerramento = encerramento,
                            tipoEncerramento = if (cansou) TipoEncerramento.CANSACO else tipoDoTurno,
                            encerramentoMensagemId = idFala.takeIf { tipoDoTurno == TipoEncerramento.DESISTENCIA },
                            atualizadaEm = agoraResposta,
                            estadoMental = novoEstadoMental,
                            mudancasConfianca = mudancasAtualizadas,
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
                            ritmoAntesEdicao = null
                            // Limpa só o ritmo que foi nesta fala; um ditado feito durante a espera fica para a próxima.
                            if (ritmoAcumulado === ritmoEnviado) ritmoAcumulado = null
                            _estado.value =
                                _estado.value.copy(
                                    sessao = final,
                                    erro = null,
                                    editandoMensagemId = null,
                                    dicaLocal = null,
                                    dicaIa = null,
                                    erroDicaIa = null,
                                )
                            entregaSessao.notificar(final)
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
            _estado.value.copy(
                sessao = anterior.sessao,
                texto = anterior.texto,
                erro = erro,
                editandoMensagemId = anterior.editandoMensagemId,
            )
    }

    private fun esquecerRascunho() {
        salvo.remove<String>(CHAVE_RASCUNHO)
        salvo.remove<String>(CHAVE_FALA_ENVIADA)
        salvo.remove<String>(CHAVE_EDITANDO_ID)
        salvo.remove<String>(CHAVE_RASCUNHO_PRE_EDICAO)
    }

    private companion object {
        const val CHAVE_RASCUNHO = "conversa.rascunho"
        const val CHAVE_FALA_ENVIADA = "conversa.falaEnviada"
        const val CHAVE_EDITANDO_ID = "conversa.editandoMensagemId"
        const val CHAVE_RASCUNHO_PRE_EDICAO = "conversa.rascunhoPreEdicao"
    }
}
