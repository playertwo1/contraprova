package contraprova

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import contraprova.analise.ArquivoSessoes
import contraprova.analise.SessaoAnalise
import contraprova.caso.ArquivoCasos
import contraprova.caso.Caso
import contraprova.conversa.ArquivoConversas
import contraprova.conversa.SessaoConversa
import contraprova.dados.RegistroFalhas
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
}

data class EstadoNavegacao(
    val rota: String = Rota.INICIO.name,
    val casoId: String? = null,
    val sessaoAnaliseId: String? = null,
    val sessaoConversaId: String? = null,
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
            ),
        )
    val estado: StateFlow<EstadoNavegacao> = _estado.asStateFlow()
    private var sequenciaRestauracao = 0L

    fun limparErro() {
        atualizar(_estado.value.copy(erro = null))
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
        val casoAtivo = novaRota in ROTAS_COM_CASO
        val analiseAtiva = novaRota in ROTAS_ANALISE
        val conversaAtiva = novaRota in ROTAS_CONVERSA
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
        val idAnalise = salvoNoInicio.sessaoAnaliseId.takeIf { rotaSalva in ROTAS_ANALISE }
        val idConversa = salvoNoInicio.sessaoConversaId.takeIf { rotaSalva in ROTAS_CONVERSA }
        val casoIdSalvo = salvoNoInicio.casoId.takeIf { rotaSalva in ROTAS_COM_CASO }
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
                    exigir(rotaSalva !in ROTAS_ANALISE || analise != null) {
                        "A análise salva não foi encontrada."
                    }
                    exigir(rotaSalva !in ROTAS_CONVERSA || conversa != null) {
                        "A conversa salva não foi encontrada."
                    }
                    val sessaoCasoId = analise?.casoId ?: conversa?.casoId
                    val casoId = casoIdSalvo ?: sessaoCasoId
                    exigir(sessaoCasoId == null || casoId == sessaoCasoId) {
                        "A sessão salva não pertence ao caso selecionado."
                    }
                    exigir(
                        (idAnalise == null || analise != null) &&
                            (idConversa == null || conversa != null),
                    ) {
                        "A sessão salva não foi encontrada."
                    }
                    exigir(rotaSalva !in ROTAS_COM_CASO || casoId != null) {
                        "O caso salvo não foi encontrado."
                    }
                    val caso = casoId?.let { arquivoCasos.buscar(it) }
                    exigir(casoId == null || caso != null) { "O caso salvo não foi encontrado." }
                    Triple(caso, analise, conversa)
                } catch (cancelamento: CancellationException) {
                    throw cancelamento
                } catch (falha: Exception) {
                    // Uma consulta antiga nunca pode substituir uma seleção ou navegação mais nova.
                    if (sequencia != sequenciaRestauracao ||
                        !mesmoContextoDeRestauracao(salvoNoInicio, _estado.value)
                    ) {
                        return@launch
                    }
                    RegistroFalhas.registrar("restaurar sessão", falha)
                    val estadoAtual =
                        _estado.value.copy(
                            rota = Rota.INICIO.name,
                            casoId = null,
                            sessaoAnaliseId = null,
                            sessaoConversaId = null,
                            carregando = false,
                            erro = (falha as? SessaoNaoRestaurada)?.message ?: "Não foi possível restaurar a sessão.",
                        )
                    atualizar(estadoAtual)
                    aoRestaurar(Rota.INICIO, null, null, null)
                    return@launch
                }

            // Uma consulta antiga nunca pode substituir uma seleção ou navegação mais nova.
            if (sequencia != sequenciaRestauracao ||
                !mesmoContextoDeRestauracao(salvoNoInicio, _estado.value)
            ) {
                return@launch
            }

            val rotaRestaurada = Rota.valueOf(rotaSalva)
            atualizar(
                _estado.value.copy(
                    rota = rotaRestaurada.name,
                    casoId = caso?.id ?: salvoNoInicio.casoId,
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
    }

    private companion object {
        const val CHAVE_ROTA = "navegacao.rota"
        const val CHAVE_CASO = "navegacao.caso"
        const val CHAVE_ANALISE = "navegacao.analise"
        const val CHAVE_CONVERSA = "navegacao.conversa"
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
                else ->
                    valor?.takeIf { nome -> Rota.values().any { it.name == nome } }
                        ?: Rota.INICIO.name
            }
    }
}

/** A mensagem é texto do app e pode ir para a tela; a de qualquer outra exceção, não. */
private class SessaoNaoRestaurada(
    mensagem: String,
) : Exception(mensagem)
