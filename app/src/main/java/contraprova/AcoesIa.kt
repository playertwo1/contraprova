package contraprova

import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import contraprova.android.BuildConfig
import contraprova.caso.ArquivoCasos
import contraprova.caso.Caso
import contraprova.caso.Nivel
import contraprova.config.DialogoComAcoesTexto

internal enum class ModoInicioAviso { ANALISE, CONVERSA }

internal data class AcaoAvisoPendente(
    val modo: ModoInicioAviso,
    val casoId: String,
)

internal val ROTAS_QUE_EXIGEM_IA: Set<Rota> =
    setOf(
        Rota.NOVO_CASO,
        Rota.TESTE_IA,
        Rota.ANALISE,
        Rota.MAPA,
        Rota.PERSONA,
        Rota.CONVERSA,
        Rota.RESULTADO_CONVERSA,
        Rota.REPLAY,
    )

/** Telas que só leem um resultado já salvo quando a sessão tem avaliação (D16). */
private val ROTAS_DE_RESULTADO: Set<Rota> = setOf(Rota.ANALISE, Rota.MAPA, Rota.RESULTADO_CONVERSA, Rota.REPLAY)

/** [resultadoSalvo]: a sessão aberta já foi avaliada, então a tela funciona sem conta. */
internal fun resolverRotaParaEstadoConta(
    rota: Rota,
    conectada: Boolean,
    laboratorioDisponivel: Boolean = BuildConfig.DEBUG,
    resultadoSalvo: Boolean = false,
): Rota =
    when {
        rota == Rota.LABORATORIO && !laboratorioDisponivel -> Rota.AJUSTES
        resultadoSalvo && rota in ROTAS_DE_RESULTADO -> rota
        !conectada && rota in ROTAS_QUE_EXIGEM_IA -> Rota.INICIO
        else -> rota
    }

internal fun deveMostrarPrimeiraDecisao(
    rotaRestaurada: Rota,
    destinoNotificacao: Rota?,
    conectada: Boolean,
    temCasoSalvo: Boolean,
    jaVista: Boolean,
): Boolean = rotaRestaurada == Rota.INICIO && destinoNotificacao == null && !conectada && !temCasoSalvo && !jaVista

internal sealed interface AcaoIaPendente {
    val titulo: String
    val descricao: String

    data object NovoCaso : AcaoIaPendente {
        override val titulo = "Conectar IA para gerar novo caso"
        override val descricao = "Gerar um caso personalizado usa sua conta ChatGPT, chave da OpenAI ou chave do Google AI Studio. Você pode conectar agora ou continuar praticando nos casos de referência e exercícios rápidos."
    }

    data class GerarCasoTreino(
        val nivel: Nivel,
    ) : AcaoIaPendente {
        override val titulo = "Conectar IA para gerar caso recomendado"
        override val descricao = "Gerar o caso recomendado do treino usa sua conta ChatGPT, chave da OpenAI ou chave do Google AI Studio. Você pode conectar agora ou continuar praticando offline."
    }

    data class IniciarAnalise(
        val caso: Caso,
        val sessaoId: String? = null,
    ) : AcaoIaPendente {
        override val titulo = "Conectar IA para iniciar análise"
        override val descricao = "A análise interativa com contraprova e avaliação usa sua conta ChatGPT, chave da OpenAI ou chave do Google AI Studio. Você pode conectar agora ou continuar lendo o dossiê offline."
    }

    data class IniciarConversa(
        val caso: Caso,
        val sessaoId: String? = null,
    ) : AcaoIaPendente {
        override val titulo = "Conectar IA para conversar com o cliente"
        override val descricao = "A simulação de conversa com cliente virtual usa sua conta ChatGPT, chave da OpenAI ou chave do Google AI Studio. Você pode conectar agora ou continuar praticando offline."
    }

    data class IniciarEncontro(
        val clienteId: String,
        val situacaoId: String,
        val nivel: Int,
        val treinadorLigado: Boolean,
    ) : AcaoIaPendente {
        override val titulo = "Conectar IA para iniciar encontro"
        override val descricao = "Os encontros com clientes do elenco usam sua conta ChatGPT, chave da OpenAI ou chave do Google AI Studio. Conecte agora para começar a conversa."
    }

    data class AbrirEncontro(
        val sessaoId: String,
    ) : AcaoIaPendente {
        override val titulo = "Conectar IA para abrir encontro"
        override val descricao = "Retomar ou avaliar este encontro usa sua conta ChatGPT, chave da OpenAI ou chave do Google AI Studio. Conecte agora para continuar."
    }

    data object TestarIa : AcaoIaPendente {
        override val titulo = "Conectar IA para testar a conexão"
        override val descricao = "O teste de IA envia uma chamada ao provedor usando sua conta ChatGPT, chave da OpenAI ou chave do Google AI Studio. Conecte uma credencial para executar o teste."
    }
}

internal fun AcaoIaPendente.paraSalva(): AcaoIaPendenteSalva =
    when (this) {
        AcaoIaPendente.NovoCaso -> AcaoIaPendenteSalva(TipoAcaoIaPendente.NOVO_CASO)
        is AcaoIaPendente.GerarCasoTreino -> AcaoIaPendenteSalva(TipoAcaoIaPendente.GERAR_CASO_TREINO, nivel = nivel)
        is AcaoIaPendente.IniciarAnalise -> AcaoIaPendenteSalva(TipoAcaoIaPendente.INICIAR_ANALISE, casoId = caso.id, sessaoId = sessaoId)
        is AcaoIaPendente.IniciarConversa -> AcaoIaPendenteSalva(TipoAcaoIaPendente.INICIAR_CONVERSA, casoId = caso.id, sessaoId = sessaoId)
        is AcaoIaPendente.IniciarEncontro ->
            AcaoIaPendenteSalva(
                TipoAcaoIaPendente.INICIAR_ENCONTRO,
                clienteId = clienteId,
                situacaoId = situacaoId,
                nivelEncontro = nivel,
                treinadorLigado = treinadorLigado,
            )
        is AcaoIaPendente.AbrirEncontro -> AcaoIaPendenteSalva(TipoAcaoIaPendente.ABRIR_ENCONTRO, sessaoId = sessaoId)
        AcaoIaPendente.TestarIa -> AcaoIaPendenteSalva(TipoAcaoIaPendente.TESTAR_IA)
    }

internal suspend fun AcaoIaPendenteSalva.resolver(
    casoAtual: Caso?,
    arquivoCasos: ArquivoCasos,
): AcaoIaPendente? {
    suspend fun resolverCaso(): Caso? = casoId?.let { id -> casoAtual?.takeIf { it.id == id } ?: arquivoCasos.buscar(id) }

    return when (tipo) {
        TipoAcaoIaPendente.NOVO_CASO -> AcaoIaPendente.NovoCaso
        TipoAcaoIaPendente.TESTAR_IA -> AcaoIaPendente.TestarIa
        TipoAcaoIaPendente.GERAR_CASO_TREINO -> nivel?.let { AcaoIaPendente.GerarCasoTreino(it) }
        TipoAcaoIaPendente.INICIAR_ANALISE -> resolverCaso()?.let { AcaoIaPendente.IniciarAnalise(it, sessaoId) }
        TipoAcaoIaPendente.INICIAR_CONVERSA -> resolverCaso()?.let { AcaoIaPendente.IniciarConversa(it, sessaoId) }
        TipoAcaoIaPendente.INICIAR_ENCONTRO -> {
            if (!clienteId.isNullOrBlank() && !situacaoId.isNullOrBlank()) {
                AcaoIaPendente.IniciarEncontro(
                    clienteId = clienteId,
                    situacaoId = situacaoId,
                    nivel = nivelEncontro ?: 2,
                    treinadorLigado = treinadorLigado ?: true,
                )
            } else {
                null
            }
        }
        TipoAcaoIaPendente.ABRIR_ENCONTRO -> sessaoId?.takeIf { it.isNotBlank() }?.let { AcaoIaPendente.AbrirEncontro(it) }
    }
}

internal sealed interface RetornoConta {
    data class Navegar(
        val rota: Rota,
    ) : RetornoConta

    data class RetomarAcao(
        val acao: AcaoIaPendente,
    ) : RetornoConta
}

internal fun resolverAposConclusaoConta(
    estavaConectada: Boolean,
    agoraConectada: Boolean,
    rotaAnterior: Rota,
    acaoPendente: AcaoIaPendente?,
): RetornoConta =
    when {
        agoraConectada && acaoPendente != null -> RetornoConta.RetomarAcao(acaoPendente)
        agoraConectada -> RetornoConta.Navegar(rotaAnterior)
        estavaConectada -> RetornoConta.Navegar(Rota.INICIO)
        else -> RetornoConta.Navegar(resolverRotaParaEstadoConta(rotaAnterior, conectada = false))
    }

internal fun resolverAoVoltarDaConta(
    rotaAnterior: Rota,
    conectada: Boolean,
    resultadoSalvo: Boolean = false,
): Rota = resolverRotaParaEstadoConta(rotaAnterior, conectada, resultadoSalvo = resultadoSalvo)

@Composable
internal fun DialogoContaNecessaria(
    acao: AcaoIaPendente?,
    aoContinuarOffline: () -> Unit,
    aoConectar: (AcaoIaPendente) -> Unit,
) {
    if (acao != null) {
        DialogoComAcoesTexto(
            titulo = acao.titulo,
            confirmar = "Conectar conta",
            dispensar = "Continuar offline",
            onConfirmar = { aoConectar(acao) },
            onDispensar = aoContinuarOffline,
        ) { Text(acao.descricao) }
    }
}

@Composable
internal fun DialogoAvisoCota(
    texto: String,
    acao: AcaoAvisoPendente?,
    aoDispensar: () -> Unit,
    aoConfirmar: (AcaoAvisoPendente) -> Unit,
) {
    if (acao != null) {
        DialogoComAcoesTexto(
            titulo = "Aviso de cota",
            confirmar = "Começar mesmo assim",
            dispensar = "Voltar",
            onConfirmar = { aoConfirmar(acao) },
            onDispensar = aoDispensar,
        ) { Text(texto) }
    }
}
