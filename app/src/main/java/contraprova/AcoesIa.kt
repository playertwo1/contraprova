package contraprova

import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import contraprova.android.BuildConfig
import contraprova.caso.ArquivoCasos
import contraprova.caso.Caso
import contraprova.caso.Nivel
import contraprova.conversa.*
import contraprova.progresso.*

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

internal fun resolverRotaParaEstadoConta(
    rota: Rota,
    conectada: Boolean,
    laboratorioDisponivel: Boolean = BuildConfig.DEBUG,
): Rota =
    when {
        rota == Rota.LABORATORIO && !laboratorioDisponivel -> Rota.AJUSTES
        !conectada && rota in ROTAS_QUE_EXIGEM_IA -> Rota.INICIO
        else -> rota
    }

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
    ) : AcaoIaPendente {
        override val titulo = "Conectar IA para iniciar análise"
        override val descricao = "A análise interativa com contraprova e avaliação usa sua conta ChatGPT, chave da OpenAI ou chave do Google AI Studio. Você pode conectar agora ou continuar lendo o dossiê offline."
    }

    data class IniciarConversa(
        val caso: Caso,
    ) : AcaoIaPendente {
        override val titulo = "Conectar IA para conversar com o cliente"
        override val descricao = "A simulação de conversa com cliente virtual usa sua conta ChatGPT, chave da OpenAI ou chave do Google AI Studio. Você pode conectar agora ou continuar praticando offline."
    }

    data object TestarIa : AcaoIaPendente {
        override val titulo = "Conectar IA para testar a conexão"
        override val descricao = "O teste de IA envia uma chamada ao provedor usando sua conta ChatGPT, chave da OpenAI ou chave do Google AI Studio. Conecte uma credencial para executar o teste."
    }
}

internal fun AcaoIaPendente.paraSalva(): AcaoIaPendenteSalva =
    when (this) {
        AcaoIaPendente.NovoCaso -> AcaoIaPendenteSalva(TipoAcaoIaPendente.NOVO_CASO)
        is AcaoIaPendente.GerarCasoTreino ->
            AcaoIaPendenteSalva(TipoAcaoIaPendente.GERAR_CASO_TREINO, nivel = nivel)
        is AcaoIaPendente.IniciarAnalise ->
            AcaoIaPendenteSalva(TipoAcaoIaPendente.INICIAR_ANALISE, casoId = caso.id)
        is AcaoIaPendente.IniciarConversa ->
            AcaoIaPendenteSalva(TipoAcaoIaPendente.INICIAR_CONVERSA, casoId = caso.id)
        AcaoIaPendente.TestarIa -> AcaoIaPendenteSalva(TipoAcaoIaPendente.TESTAR_IA)
    }

internal suspend fun AcaoIaPendenteSalva.resolver(
    casoAtual: Caso?,
    arquivoCasos: ArquivoCasos,
): AcaoIaPendente? =
    when (tipo) {
        TipoAcaoIaPendente.NOVO_CASO -> AcaoIaPendente.NovoCaso
        TipoAcaoIaPendente.TESTAR_IA -> AcaoIaPendente.TestarIa
        TipoAcaoIaPendente.GERAR_CASO_TREINO -> nivel?.let { AcaoIaPendente.GerarCasoTreino(it) }
        TipoAcaoIaPendente.INICIAR_ANALISE ->
            casoId?.let { id ->
                (casoAtual?.takeIf { it.id == id } ?: arquivoCasos.buscar(id))
                    ?.let { AcaoIaPendente.IniciarAnalise(it) }
            }
        TipoAcaoIaPendente.INICIAR_CONVERSA ->
            casoId?.let { id ->
                (casoAtual?.takeIf { it.id == id } ?: arquivoCasos.buscar(id))
                    ?.let { AcaoIaPendente.IniciarConversa(it) }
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
): Rota = resolverRotaParaEstadoConta(rotaAnterior, conectada)

@androidx.compose.runtime.Composable
internal fun DialogoContaNecessaria(
    acao: AcaoIaPendente?,
    aoContinuarOffline: () -> Unit,
    aoConectar: (AcaoIaPendente) -> Unit,
) {
    if (acao != null) {
        androidx.compose.material3.AlertDialog(
            onDismissRequest = aoContinuarOffline,
            title = { Text(acao.titulo) },
            text = { Text(acao.descricao) },
            confirmButton = {
                androidx.compose.material3.TextButton(onClick = { aoConectar(acao) }) { Text("Conectar conta") }
            },
            dismissButton = {
                androidx.compose.material3.TextButton(onClick = aoContinuarOffline) {
                    Text("Continuar offline")
                }
            },
        )
    }
}

@androidx.compose.runtime.Composable
internal fun DialogoAvisoCota(
    texto: String,
    acao: AcaoAvisoPendente?,
    aoDispensar: () -> Unit,
    aoConfirmar: (AcaoAvisoPendente) -> Unit,
) {
    if (acao != null) {
        androidx.compose.material3.AlertDialog(
            onDismissRequest = aoDispensar,
            title = { Text("Aviso de cota") },
            text = { Text(texto) },
            confirmButton = {
                androidx.compose.material3.TextButton(onClick = { aoConfirmar(acao) }) { Text("Começar mesmo assim") }
            },
            dismissButton = { androidx.compose.material3.TextButton(onClick = aoDispensar) { Text("Voltar") } },
        )
    }
}
