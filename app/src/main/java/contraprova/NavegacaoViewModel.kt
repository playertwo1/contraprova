package contraprova

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import contraprova.analise.ArquivoSessoes
import contraprova.analise.SessaoAnalise
import contraprova.caso.ArquivoCasos
import contraprova.caso.Caso
import contraprova.caso.Nivel
import contraprova.conversa.ArquivoConversas
import contraprova.conversa.SessaoConversa
import contraprova.conversa.casoSinteticoDaSessao
import contraprova.dados.RegistroFalhas
import contraprova.progresso.FiltroModo
import contraprova.progresso.OrdenacaoHistorico
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

enum class Rota {
    INICIO,
    CASOS,
    PROGRESSO,
    AJUSTES,
    REVISOES,
    DIARIO,
    MAPA,
    CONTA,
    TESTE_IA,
    NOVO_CASO,
    CASO_GERADO,
    DOSSIÊ,
    ANALISE,
    PERSONA,
    CONVERSA,
    RESULTADO_CONVERSA,
    REPLAY,
    CASOS_REFERENCIA,
    TREINO,
    EXERCICIOS_RAPIDOS,
    LABORATORIO,
    CLIENTES,
    FICHA_CLIENTE,
    PREPARAR_ENCONTRO,
    PRIMEIRA_DECISAO,
}

enum class TipoAcaoIaPendente {
    NOVO_CASO,
    GERAR_CASO_TREINO,
    INICIAR_ANALISE,
    INICIAR_CONVERSA,
    INICIAR_ENCONTRO,
    ABRIR_ENCONTRO,
    TESTAR_IA,
}

data class AcaoIaPendenteSalva(
    val tipo: TipoAcaoIaPendente,
    val casoId: String? = null,
    val nivel: Nivel? = null,
    val sessaoId: String? = null,
    val clienteId: String? = null,
    val situacaoId: String? = null,
    val nivelEncontro: Int? = null,
    val treinadorLigado: Boolean? = null,
)

data class EstadoNavegacao(
    val rota: String = Rota.INICIO.name,
    val casoId: String? = null,
    val sessaoAnaliseId: String? = null,
    val sessaoConversaId: String? = null,
    val clienteSelecionadoId: String? = null,
    val pilhaRetorno: List<String> = emptyList(),
    val rotaAnteriorConta: String = Rota.INICIO.name,
    val veioDeAjustesTeste: Boolean = false,
    val acaoIaPendente: AcaoIaPendenteSalva? = null,
    val filtroModoCasos: FiltroModo = FiltroModo.TODOS,
    val filtroSetorCasos: String? = null,
    val buscaCasos: String = "",
    val ordenacaoCasos: OrdenacaoHistorico = OrdenacaoHistorico.MAIS_RECENTES,
    val carregando: Boolean = true,
    val erro: String? = null,
)

/** Mantém navegação por identificadores; objetos são reidratados dos arquivos persistentes. */
class NavegacaoViewModel(
    private val salvo: SavedStateHandle = SavedStateHandle(),
) : ViewModel() {
    private val _estado =
        MutableStateFlow(
            EstadoNavegacao(
                rota = normalizarRota(salvo[CHAVE_ROTA]),
                casoId = salvo[CHAVE_CASO],
                sessaoAnaliseId = salvo[CHAVE_ANALISE],
                sessaoConversaId = salvo[CHAVE_CONVERSA],
                clienteSelecionadoId = salvo[CHAVE_CLIENTE],
                pilhaRetorno = restaurarPilhaRetorno(salvo.get<List<*>>(CHAVE_PILHA_RETORNO)),
                rotaAnteriorConta = normalizarRota(salvo[CHAVE_ROTA_ANTERIOR_CONTA]),
                veioDeAjustesTeste = salvo[CHAVE_VEIO_DE_AJUSTES_TESTE] ?: false,
                acaoIaPendente =
                    restaurarAcaoIaPendente(
                        tipo = salvo[CHAVE_ACAO_IA_TIPO],
                        casoId = salvo[CHAVE_ACAO_IA_CASO],
                        nivel = salvo[CHAVE_ACAO_IA_NIVEL],
                        sessaoId = salvo[CHAVE_ACAO_IA_SESSAO],
                        clienteId = salvo[CHAVE_ACAO_IA_CLIENTE],
                        situacaoId = salvo[CHAVE_ACAO_IA_SITUACAO],
                        nivelEncontro = salvo[CHAVE_ACAO_IA_NIVEL_ENCONTRO],
                        treinadorLigado = salvo[CHAVE_ACAO_IA_TREINADOR],
                    ),
                filtroModoCasos = normalizarFiltroModo(salvo[CHAVE_FILTRO_MODO_CASOS]),
                filtroSetorCasos = salvo[CHAVE_FILTRO_SETOR_CASOS],
                buscaCasos = salvo[CHAVE_BUSCA_CASOS] ?: "",
                ordenacaoCasos = normalizarOrdenacaoCasos(salvo[CHAVE_ORDENACAO_CASOS]),
            ),
        )
    val estado: StateFlow<EstadoNavegacao> = _estado.asStateFlow()
    private var sequenciaRestauracao = 0L

    fun limparErro() {
        atualizar(_estado.value.copy(erro = null))
    }

    fun empilharRetorno(origem: Rota) {
        val normalizada = normalizarRota(origem.name)
        val novaPilha = (_estado.value.pilhaRetorno + normalizada).takeLast(MAX_PILHA_RETORNO)
        atualizar(_estado.value.copy(pilhaRetorno = novaPilha))
    }

    fun desempilharRetorno(padrao: Rota = Rota.INICIO): Rota {
        val pilhaAtual = _estado.value.pilhaRetorno
        if (pilhaAtual.isEmpty()) return padrao
        val destino = Rota.valueOf(normalizarRota(pilhaAtual.last()))
        atualizar(_estado.value.copy(pilhaRetorno = pilhaAtual.dropLast(1)))
        return destino
    }

    fun limparPilhaRetorno() {
        if (_estado.value.pilhaRetorno.isEmpty() && !_estado.value.veioDeAjustesTeste) return
        atualizar(
            _estado.value.copy(
                pilhaRetorno = emptyList(),
                veioDeAjustesTeste = false,
            ),
        )
    }

    fun selecionarAbaPrincipal(destino: Rota) {
        val novaRota = normalizarRota(destino.name)
        atualizar(
            _estado.value.copy(
                rota = novaRota,
                casoId = null,
                sessaoAnaliseId = null,
                sessaoConversaId = null,
                pilhaRetorno = emptyList(),
                veioDeAjustesTeste = false,
                carregando = false,
                erro = null,
            ),
        )
    }

    fun abrirAjustes(origem: Rota) {
        if (origem != Rota.AJUSTES) empilharRetorno(origem)
    }

    fun definirRotaAnteriorConta(rota: Rota) {
        atualizar(_estado.value.copy(rotaAnteriorConta = normalizarRota(rota.name)))
    }

    fun definirVeioDeAjustesTeste(veioDeAjustes: Boolean) {
        atualizar(_estado.value.copy(veioDeAjustesTeste = veioDeAjustes))
    }

    fun definirClienteSelecionado(clienteId: String?) {
        atualizar(_estado.value.copy(clienteSelecionadoId = clienteId))
    }

    fun definirAcaoIaPendente(acao: AcaoIaPendenteSalva?) {
        atualizar(_estado.value.copy(acaoIaPendente = acao))
    }

    fun limparAcaoIaPendente() {
        if (_estado.value.acaoIaPendente == null) return
        atualizar(_estado.value.copy(acaoIaPendente = null))
    }

    fun definirFiltroModoCasos(modo: FiltroModo) {
        atualizar(_estado.value.copy(filtroModoCasos = modo))
    }

    fun definirFiltroSetorCasos(setor: String?) {
        atualizar(_estado.value.copy(filtroSetorCasos = setor))
    }

    fun definirBuscaCasos(busca: String) {
        atualizar(_estado.value.copy(buscaCasos = busca))
    }

    fun definirOrdenacaoCasos(ordenacao: OrdenacaoHistorico) {
        atualizar(_estado.value.copy(ordenacaoCasos = ordenacao))
    }

    fun limparFiltrosCasos() {
        atualizar(
            _estado.value.copy(
                filtroModoCasos = FiltroModo.TODOS,
                filtroSetorCasos = null,
                buscaCasos = "",
                ordenacaoCasos = OrdenacaoHistorico.MAIS_RECENTES,
            ),
        )
    }

    /** Atualiza rota e seleção como uma única operação, guardando IDs só do fluxo ativo. */
    fun atualizarContexto(
        rota: String,
        casoId: String?,
        analiseId: String?,
        conversaId: String?,
    ) {
        sequenciaRestauracao++
        val novaRota = normalizarRota(rota)
        val contexto = rotaDoContexto(novaRota, _estado.value.pilhaRetorno)
        val casoAtivo = contexto in ROTAS_COM_CASO || novaRota == Rota.CONTA.name
        val analiseAtiva = contexto in ROTAS_ANALISE
        val conversaAtiva = contexto in ROTAS_CONVERSA
        atualizar(
            _estado.value.copy(
                rota = novaRota,
                casoId = casoId.takeIf { casoAtivo },
                sessaoAnaliseId = analiseId.takeIf { analiseAtiva },
                sessaoConversaId = conversaId.takeIf { conversaAtiva },
                carregando = false,
                erro = null,
            ),
        )
    }

    fun restaurar(
        escopo: CoroutineScope,
        arquivoCasos: ArquivoCasos,
        arquivoSessoes: ArquivoSessoes,
        arquivoConversas: ArquivoConversas,
        aoRestaurar: (Rota, Caso?, SessaoAnalise?, SessaoConversa?) -> Unit,
    ): Job {
        val sequencia = ++sequenciaRestauracao
        val salvoNoInicio = _estado.value
        val rotaSalva = normalizarRota(salvoNoInicio.rota)
        val contexto = rotaDoContexto(rotaSalva, salvoNoInicio.pilhaRetorno)
        val idAnalise = salvoNoInicio.sessaoAnaliseId.takeIf { contexto in ROTAS_ANALISE }
        val idConversa = salvoNoInicio.sessaoConversaId.takeIf { contexto in ROTAS_CONVERSA }
        val casoIdSalvo =
            salvoNoInicio.casoId.takeIf {
                contexto in ROTAS_COM_CASO || rotaSalva == Rota.CONTA.name
            }
        atualizar(
            salvoNoInicio.copy(
                rota = rotaSalva,
                sessaoAnaliseId = idAnalise,
                sessaoConversaId = idConversa,
                carregando = true,
                erro = null,
            ),
        )

        return escopo.launch {
            val (caso, analise, conversa) =
                try {
                    val analise = idAnalise?.let { arquivoSessoes.buscar(it) }
                    val conversa = idConversa?.let { arquivoConversas.buscar(it) }
                    exigir(contexto !in ROTAS_ANALISE || analise != null) {
                        "A análise salva não foi encontrada."
                    }
                    exigir(contexto !in ROTAS_CONVERSA || conversa != null) {
                        "A conversa salva não foi encontrada."
                    }
                    val ehEncontro = conversa?.ehEncontro == true
                    val caso =
                        if (ehEncontro) {
                            val encontro = checkNotNull(conversa)
                            val sintetico = casoSinteticoDaSessao(encontro)
                            exigir(sintetico != null) {
                                "O cliente ou a situação deste encontro não foi encontrada."
                            }
                            sintetico
                        } else {
                            val sessaoCasoId = analise?.casoId ?: conversa?.casoId
                            val casoId = casoIdSalvo ?: sessaoCasoId
                            exigir(sessaoCasoId == null || casoId == sessaoCasoId) {
                                "A sessão salva não pertence ao caso selecionado."
                            }
                            exigir(
                                (idAnalise == null || analise != null) && (idConversa == null || conversa != null),
                            ) {
                                "A sessão salva não foi encontrada."
                            }
                            exigir(contexto !in ROTAS_COM_CASO || casoId != null) {
                                "O caso salvo não foi encontrado."
                            }
                            val encontrado = casoId?.let { arquivoCasos.buscar(it) }
                            exigir(contexto !in ROTAS_COM_CASO || encontrado != null) {
                                "O caso salvo não foi encontrado."
                            }
                            encontrado
                        }
                    Triple(caso, analise, conversa)
                } catch (cancelamento: CancellationException) {
                    throw cancelamento
                } catch (falha: Exception) {
                    // Uma consulta antiga nunca pode substituir uma seleção ou navegação mais nova.
                    if (sequencia != sequenciaRestauracao || !mesmoContextoDeRestauracao(salvoNoInicio, _estado.value)) {
                        return@launch
                    }
                    RegistroFalhas.registrar("restaurar sessão", falha)
                    val estadoAtual =
                        _estado.value.copy(
                            rota = Rota.INICIO.name,
                            casoId = null,
                            sessaoAnaliseId = null,
                            sessaoConversaId = null,
                            pilhaRetorno = emptyList(),
                            carregando = false,
                            erro = (falha as? SessaoNaoRestaurada)?.message ?: "Não foi possível restaurar a sessão.",
                        )
                    atualizar(estadoAtual)
                    aoRestaurar(Rota.INICIO, null, null, null)
                    return@launch
                }

            // Uma consulta antiga nunca pode substituir uma seleção ou navegação mais nova.
            if (sequencia != sequenciaRestauracao || !mesmoContextoDeRestauracao(salvoNoInicio, _estado.value)) {
                return@launch
            }

            val rotaRestaurada = Rota.valueOf(rotaSalva)
            atualizar(
                _estado.value.copy(
                    rota = rotaRestaurada.name,
                    casoId = if (conversa?.ehEncontro == true) null else (caso?.id ?: salvoNoInicio.casoId.takeIf { contexto in ROTAS_COM_CASO }),
                    sessaoAnaliseId = analise?.id,
                    sessaoConversaId = conversa?.id,
                    carregando = false,
                    erro = null,
                ),
            )
            aoRestaurar(rotaRestaurada, caso, analise, conversa)
        }
    }

    private inline fun exigir(
        condicao: Boolean,
        mensagem: () -> String,
    ) {
        if (!condicao) throw SessaoNaoRestaurada(mensagem())
    }

    private fun mesmoContextoDeRestauracao(
        inicial: EstadoNavegacao,
        atual: EstadoNavegacao,
    ): Boolean =
        normalizarRota(atual.rota) == normalizarRota(inicial.rota) &&
            atual.casoId == inicial.casoId &&
            (atual.sessaoAnaliseId == inicial.sessaoAnaliseId || atual.sessaoAnaliseId == null) &&
            (atual.sessaoConversaId == inicial.sessaoConversaId || atual.sessaoConversaId == null)

    private fun atualizar(novo: EstadoNavegacao) {
        _estado.value = novo
        salvo[CHAVE_ROTA] = novo.rota
        salvo[CHAVE_CASO] = novo.casoId
        salvo[CHAVE_ANALISE] = novo.sessaoAnaliseId
        salvo[CHAVE_CONVERSA] = novo.sessaoConversaId
        salvo[CHAVE_CLIENTE] = novo.clienteSelecionadoId
        salvo[CHAVE_PILHA_RETORNO] = ArrayList(novo.pilhaRetorno)
        salvo[CHAVE_ROTA_ANTERIOR_CONTA] = novo.rotaAnteriorConta
        salvo[CHAVE_VEIO_DE_AJUSTES_TESTE] = novo.veioDeAjustesTeste
        salvo[CHAVE_ACAO_IA_TIPO] = novo.acaoIaPendente?.tipo?.name
        salvo[CHAVE_ACAO_IA_CASO] = novo.acaoIaPendente?.casoId
        salvo[CHAVE_ACAO_IA_NIVEL] = novo.acaoIaPendente?.nivel?.name
        salvo[CHAVE_ACAO_IA_SESSAO] = novo.acaoIaPendente?.sessaoId
        salvo[CHAVE_ACAO_IA_CLIENTE] = novo.acaoIaPendente?.clienteId
        salvo[CHAVE_ACAO_IA_SITUACAO] = novo.acaoIaPendente?.situacaoId
        salvo[CHAVE_ACAO_IA_NIVEL_ENCONTRO] = novo.acaoIaPendente?.nivelEncontro
        salvo[CHAVE_ACAO_IA_TREINADOR] = novo.acaoIaPendente?.treinadorLigado
        salvo[CHAVE_FILTRO_MODO_CASOS] = novo.filtroModoCasos.name
        salvo[CHAVE_FILTRO_SETOR_CASOS] = novo.filtroSetorCasos
        salvo[CHAVE_BUSCA_CASOS] = novo.buscaCasos
        salvo[CHAVE_ORDENACAO_CASOS] = novo.ordenacaoCasos.name
    }

    internal companion object {
        const val MAX_PILHA_RETORNO = 16
        const val CHAVE_ROTA = "navegacao.rota"
        const val CHAVE_CASO = "navegacao.caso"
        const val CHAVE_ANALISE = "navegacao.analise"
        const val CHAVE_CONVERSA = "navegacao.conversa"
        const val CHAVE_CLIENTE = "navegacao.cliente"
        const val CHAVE_PILHA_RETORNO = "navegacao.pilha_retorno"
        const val CHAVE_ROTA_ANTERIOR_CONTA = "navegacao.rota_anterior_conta"
        const val CHAVE_VEIO_DE_AJUSTES_TESTE = "navegacao.veio_de_ajustes_teste"
        const val CHAVE_ACAO_IA_TIPO = "navegacao.acao_ia.tipo"
        const val CHAVE_ACAO_IA_CASO = "navegacao.acao_ia.caso"
        const val CHAVE_ACAO_IA_SESSAO = "navegacao.acao_ia.sessao"
        const val CHAVE_ACAO_IA_NIVEL = "navegacao.acao_ia.nivel"
        const val CHAVE_ACAO_IA_CLIENTE = "navegacao.acao_ia.cliente"
        const val CHAVE_ACAO_IA_SITUACAO = "navegacao.acao_ia.situacao"
        const val CHAVE_ACAO_IA_NIVEL_ENCONTRO = "navegacao.acao_ia.nivel_encontro"
        const val CHAVE_ACAO_IA_TREINADOR = "navegacao.acao_ia.treinador"
        const val CHAVE_FILTRO_MODO_CASOS = "navegacao.casos.filtro_modo"
        const val CHAVE_FILTRO_SETOR_CASOS = "navegacao.casos.filtro_setor"
        const val CHAVE_BUSCA_CASOS = "navegacao.casos.busca"
        const val CHAVE_ORDENACAO_CASOS = "navegacao.casos.ordenacao"
        val ROTAS_COM_CASO =
            setOf(
                Rota.CASO_GERADO.name,
                Rota.DOSSIÊ.name,
                Rota.ANALISE.name,
                Rota.MAPA.name,
                Rota.PERSONA.name,
                Rota.CONVERSA.name,
                Rota.RESULTADO_CONVERSA.name,
                Rota.REPLAY.name,
            )
        private val ROTAS_AJUSTES = setOf(Rota.AJUSTES.name, Rota.LABORATORIO.name, Rota.TESTE_IA.name, Rota.CONTA.name)

        private fun rotaDoContexto(
            rota: String,
            pilha: List<String>,
        ): String = if (rota in ROTAS_AJUSTES) pilha.lastOrNull { it !in ROTAS_AJUSTES } ?: rota else rota

        val ROTAS_ANALISE = setOf(Rota.ANALISE.name, Rota.MAPA.name)
        val ROTAS_CONVERSA =
            setOf(
                Rota.PERSONA.name,
                Rota.CONVERSA.name,
                Rota.RESULTADO_CONVERSA.name,
                Rota.REPLAY.name,
            )

        fun normalizarRota(valor: String?): String =
            when (valor) {
                "HISTORICO" -> Rota.CASOS.name
                "CONFIGURACOES" -> Rota.AJUSTES.name
                else -> Rota.entries.firstOrNull { it.name == valor }?.name ?: Rota.INICIO.name
            }

        private fun restaurarPilhaRetorno(valores: List<*>?): List<String> =
            valores
                ?.filterIsInstance<String>()
                ?.map(::normalizarRota)
                ?.takeLast(MAX_PILHA_RETORNO)
                .orEmpty()

        private fun normalizarFiltroModo(valor: String?): FiltroModo =
            valor?.let { nome -> FiltroModo.entries.firstOrNull { it.name == nome } }
                ?: FiltroModo.TODOS

        private fun normalizarOrdenacaoCasos(valor: String?): OrdenacaoHistorico =
            valor?.let { nome -> OrdenacaoHistorico.entries.firstOrNull { it.name == nome } }
                ?: OrdenacaoHistorico.MAIS_RECENTES

        private fun restaurarAcaoIaPendente(
            tipo: String?,
            casoId: String?,
            nivel: String?,
            sessaoId: String?,
            clienteId: String?,
            situacaoId: String?,
            nivelEncontro: Int?,
            treinadorLigado: Boolean?,
        ): AcaoIaPendenteSalva? {
            val tipoResolvido =
                tipo?.let { nome -> TipoAcaoIaPendente.entries.firstOrNull { it.name == nome } }
                    ?: return null
            val nivelResolvido = Nivel.entries.firstOrNull { it.name == nivel }
            return when (tipoResolvido) {
                TipoAcaoIaPendente.NOVO_CASO, TipoAcaoIaPendente.TESTAR_IA -> AcaoIaPendenteSalva(tipoResolvido)
                TipoAcaoIaPendente.GERAR_CASO_TREINO -> nivelResolvido?.let { AcaoIaPendenteSalva(tipoResolvido, nivel = it) }
                TipoAcaoIaPendente.INICIAR_ANALISE, TipoAcaoIaPendente.INICIAR_CONVERSA -> {
                    casoId?.takeIf { it.isNotBlank() }?.let { AcaoIaPendenteSalva(tipoResolvido, casoId = it, sessaoId = sessaoId) }
                }
                TipoAcaoIaPendente.INICIAR_ENCONTRO -> {
                    if (!clienteId.isNullOrBlank() && !situacaoId.isNullOrBlank()) {
                        AcaoIaPendenteSalva(
                            tipo = tipoResolvido,
                            clienteId = clienteId,
                            situacaoId = situacaoId,
                            nivelEncontro = nivelEncontro ?: 2,
                            treinadorLigado = treinadorLigado ?: true,
                        )
                    } else {
                        null
                    }
                }
                TipoAcaoIaPendente.ABRIR_ENCONTRO -> {
                    sessaoId?.takeIf { it.isNotBlank() }?.let { AcaoIaPendenteSalva(tipoResolvido, sessaoId = it) }
                }
            }
        }
    }
}

/** A mensagem é texto do app e pode ir para a tela; a de qualquer outra exceção, não. */
private class SessaoNaoRestaurada(
    mensagem: String,
) : Exception(mensagem)
