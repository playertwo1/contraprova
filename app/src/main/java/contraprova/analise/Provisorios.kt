package contraprova.analise

import contraprova.caso.Caso
import contraprova.ia.ErroIa

/** Substituídos pelas implementações reais da C2 (investigador por IA, sessões no Room, aviso de cota). */
object InvestigadorIndisponivel : Investigador {
    override suspend fun perguntar(caso: Caso, sessao: SessaoAnalise, texto: String): Pergunta = throw ErroIa("Investigação ainda não disponível")
    override fun sugestoes(caso: Caso, sessao: SessaoAnalise): List<String> = emptyList()
}

class ArquivoSessoesMemoria : ArquivoSessoes {
    private val sessoes = mutableMapOf<String, SessaoAnalise>()
    override suspend fun salvar(sessao: SessaoAnalise) { sessoes[sessao.id] = sessao }
    override suspend fun buscar(id: String) = sessoes[id]
    override suspend fun listar() = sessoes.values.toList()
    override suspend fun doCaso(casoId: String) = sessoes.values.filter { it.casoId == casoId }.maxByOrNull { it.atualizadaEm }
}

object SemAvisoCota : AvisoCota { override suspend fun aviso(): String? = null }

object ContraditorIndisponivel : Contraditor {
    override suspend fun gerar(caso: Caso, sessao: SessaoAnalise): Contraprova = throw ErroIa("Contraprova ainda não disponível")
}

object AvaliadorIndisponivel : Avaliador {
    override suspend fun avaliar(caso: Caso, sessao: SessaoAnalise): Avaliacao = throw ErroIa("Avaliação ainda não disponível")
}
