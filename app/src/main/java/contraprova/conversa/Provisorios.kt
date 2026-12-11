package contraprova.conversa

import contraprova.caso.Caso
import contraprova.ia.ErroIa

/** Substituídos pelas implementações reais da C4. */
object GeradorPersonaIndisponivel : GeradorPersona {
    override suspend fun gerar(caso: Caso): PersonaCliente = throw ErroIa("Conversa ainda não disponível")
}

object ClienteVirtualIndisponivel : ClienteVirtual {
    override val limiteFalas = 12
    override suspend fun responder(caso: Caso, sessao: SessaoConversa, texto: String): TurnoCliente = throw ErroIa("Conversa ainda não disponível")
}

object AvaliadorConversaIndisponivel : AvaliadorConversa {
    override val criterios: List<CriterioConversa> = emptyList()
    override suspend fun avaliar(caso: Caso, sessao: SessaoConversa): AvaliacaoConversa = throw ErroIa("Avaliação da conversa ainda não disponível")
}

class ArquivoConversasMemoria : ArquivoConversas {
    private val sessoes = mutableMapOf<String, SessaoConversa>()
    override suspend fun salvar(sessao: SessaoConversa) { sessoes[sessao.id] = sessao }
    override suspend fun buscar(id: String) = sessoes[id]
    override suspend fun listar() = sessoes.values.toList()
    override suspend fun doCaso(casoId: String) = sessoes.values.filter { it.casoId == casoId }.maxByOrNull { it.atualizadaEm }
}
