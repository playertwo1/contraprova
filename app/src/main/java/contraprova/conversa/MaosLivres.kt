package contraprova.conversa

internal const val DURACAO_CONTAGEM_ENVIO_MS = 2_000L

internal const val PASSO_CONTAGEM_ENVIO_MS = 50L

internal const val ATRASO_REABERTURA_MICROFONE_MS = 250L

/** Estados explícitos do turno contínuo no modo mãos livres. */
internal enum class EstadoMaosLivres {
    OUVINDO,
    CONTAGEM_ENVIO,
    CLIENTE_PENSANDO,
    CLIENTE_FALANDO,
    PAUSADO,
}

/** Eventos que conduzem as transições do modo mãos livres. */
internal sealed interface EventoMaosLivres {
    data class Ativar(
        val carregando: Boolean = false,
        val lendo: Boolean = false,
        val fechado: Boolean = false,
    ) : EventoMaosLivres

    data class DitadoEncerrado(
        val textoAtual: String,
        val houveErro: Boolean = false,
        val fechado: Boolean = false,
    ) : EventoMaosLivres

    data object ContagemConcluida : EventoMaosLivres

    data object EditarContagem : EventoMaosLivres

    data object CancelarContagem : EventoMaosLivres

    data class RespostaClienteRecebida(
        val fechado: Boolean,
        val iniciarLeitura: Boolean,
    ) : EventoMaosLivres

    data object ErroRespostaCliente : EventoMaosLivres

    data class LeituraConcluida(
        val houveErro: Boolean = false,
        val fechado: Boolean = false,
    ) : EventoMaosLivres

    data object InterromperEFalar : EventoMaosLivres

    data object Pausar : EventoMaosLivres

    data object Retomar : EventoMaosLivres

    data object InterrupcaoExterna : EventoMaosLivres

    data object SessaoFechada : EventoMaosLivres
}

/** Calcula o próximo estado da máquina de turnos do modo mãos livres. */
internal fun proximoEstadoMaosLivres(
    estadoAtual: EstadoMaosLivres,
    evento: EventoMaosLivres,
): EstadoMaosLivres =
    when (evento) {
        is EventoMaosLivres.Ativar ->
            when {
                evento.fechado -> EstadoMaosLivres.PAUSADO
                evento.carregando -> EstadoMaosLivres.CLIENTE_PENSANDO
                evento.lendo -> EstadoMaosLivres.CLIENTE_FALANDO
                else -> EstadoMaosLivres.OUVINDO
            }
        is EventoMaosLivres.DitadoEncerrado ->
            if (estadoAtual != EstadoMaosLivres.OUVINDO || evento.houveErro || evento.fechado || evento.textoAtual.isBlank()) {
                EstadoMaosLivres.PAUSADO
            } else {
                EstadoMaosLivres.CONTAGEM_ENVIO
            }
        EventoMaosLivres.ContagemConcluida ->
            if (estadoAtual == EstadoMaosLivres.CONTAGEM_ENVIO) {
                EstadoMaosLivres.CLIENTE_PENSANDO
            } else {
                estadoAtual
            }
        EventoMaosLivres.EditarContagem,
        EventoMaosLivres.CancelarContagem,
        EventoMaosLivres.ErroRespostaCliente,
        EventoMaosLivres.Pausar,
        EventoMaosLivres.InterrupcaoExterna,
        EventoMaosLivres.SessaoFechada,
        -> EstadoMaosLivres.PAUSADO
        is EventoMaosLivres.RespostaClienteRecebida ->
            if (evento.fechado || !evento.iniciarLeitura) {
                EstadoMaosLivres.PAUSADO
            } else {
                EstadoMaosLivres.CLIENTE_FALANDO
            }
        is EventoMaosLivres.LeituraConcluida ->
            if (estadoAtual == EstadoMaosLivres.CLIENTE_FALANDO && !evento.houveErro && !evento.fechado) {
                EstadoMaosLivres.OUVINDO
            } else {
                EstadoMaosLivres.PAUSADO
            }
        EventoMaosLivres.InterromperEFalar,
        EventoMaosLivres.Retomar,
        -> EstadoMaosLivres.OUVINDO
    }

internal fun segundosRestantesContagem(restanteMs: Long): Int = ((restanteMs.coerceAtLeast(1L) + 999L) / 1_000L).toInt()

internal fun progressoContagemEnvio(
    restanteMs: Long,
    totalMs: Long = DURACAO_CONTAGEM_ENVIO_MS,
): Float {
    if (totalMs <= 0L) return 0f
    return (restanteMs.toFloat() / totalMs.toFloat()).coerceIn(0f, 1f)
}

internal fun rotuloEstadoMaosLivres(
    estado: EstadoMaosLivres,
    restanteContagemMs: Long = DURACAO_CONTAGEM_ENVIO_MS,
): String =
    when (estado) {
        EstadoMaosLivres.OUVINDO -> "Ouvindo"
        EstadoMaosLivres.CONTAGEM_ENVIO -> "Enviando em ${segundosRestantesContagem(restanteContagemMs)}s"
        EstadoMaosLivres.CLIENTE_PENSANDO -> "Cliente pensando"
        EstadoMaosLivres.CLIENTE_FALANDO -> "Cliente falando"
        EstadoMaosLivres.PAUSADO -> "Pausado"
    }
