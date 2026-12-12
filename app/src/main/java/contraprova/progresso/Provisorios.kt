package contraprova.progresso

import contraprova.analise.SessaoAnalise
import contraprova.caso.Caso
import contraprova.conversa.SessaoConversa
import contraprova.ia.ErroIa

/** Substituído pela implementação real da C5. */
object ServicoProgressoIndisponivel : ServicoProgresso {
    override suspend fun metricas(agora: Long) = MetricasD9(0, 3, emptyList(), 0, 0, 0, 0)
    override suspend fun revisoesPendentes(agora: Long) = emptyList<ItemRevisao>()
    override suspend fun concluirRevisao(id: String, agora: Long) {}
    override suspend fun registrarDiario(texto: String, pontoId: String?, agora: Long) {}
    override suspend fun diario() = emptyList<EntradaDiario>()
    override suspend fun aposAnalise(caso: Caso, sessao: SessaoAnalise): MapaPontosCegos = throw ErroIa("Mapa de pontos cegos ainda não disponível")
    override suspend fun aposConversa(sessao: SessaoConversa) {}
    override suspend fun mapaDaSessao(sessaoId: String, sessaoAtualizadaEm: Long?): MapaPontosCegos? = null
}
