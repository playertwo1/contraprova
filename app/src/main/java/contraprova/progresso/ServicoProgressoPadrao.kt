package contraprova.progresso

import contraprova.analise.ArquivoSessoes
import contraprova.analise.SessaoAnalise
import contraprova.caso.ArquivoCasos
import contraprova.conversa.ArquivoConversas
import contraprova.conversa.SessaoConversa
import java.time.ZoneId
import java.util.UUID

class ServicoProgressoPadrao(
    private val arquivo: ArquivoProgresso,
    private val casos: ArquivoCasos,
    private val sessoes: ArquivoSessoes,
    private val conversas: ArquivoConversas,
    private val mapeador: MapeadorPontosCegos,
    private val agora: () -> Long = System::currentTimeMillis,
    private val zona: ZoneId = ZoneId.systemDefault(),
) : ServicoProgresso {
    override suspend fun exportarMapas() = arquivo.mapas()
    override suspend fun exportarRevisoes() = arquivo.revisoes()
    override suspend fun importarMapa(mapa: MapaPontosCegos) = arquivo.salvarMapa(mapa)
    override suspend fun importarRevisoes(itens: List<ItemRevisao>) {
        val atuais = arquivo.revisoes().associateBy { it.id }
        arquivo.salvarRevisoes((atuais + itens.associateBy { it.id }).values.toList())
    }
    override suspend fun importarDiario(entradas: List<EntradaDiario>) {
        val atuais = arquivo.diario().associateBy { it.id }
        arquivo.salvarDiario((atuais + entradas.associateBy { it.id }).values.toList())
    }
    override suspend fun metricas(agora: Long): MetricasD9 {
        val idsCasos = casos.listar().map { it.id }.toSet()
        val sessoesAtuais = sessoes.listar()
        val sessoesPorId = sessoesAtuais.associateBy { it.id }
        val mapasValidos = arquivo.mapas().filter { mapa ->
            mapa.casoId in idsCasos && sessoesPorId[mapa.sessaoId]?.let { mapaCorrespondeASessao(mapa, it) } == true
        }
        return metricasD9(mapasValidos, sessoesAtuais, conversas.listar(), arquivo.diario(), agora, zona)
    }

    override suspend fun revisoesPendentes(agora: Long): List<ItemRevisao> = pendentes(arquivo.revisoes(), agora)

    override suspend fun concluirRevisao(id: String, agora: Long) {
        val itens = arquivo.revisoes()
        if (itens.none { it.id == id && !it.concluido }) return
        arquivo.salvarRevisoes(itens.map { if (it.id == id) concluir(it, agora) else it })
    }

    override suspend fun registrarDiario(texto: String, pontoId: String?, agora: Long) {
        if (texto.isBlank()) return
        arquivo.salvarDiario(arquivo.diario() + EntradaDiario(UUID.randomUUID().toString(), texto.trim(), pontoId, agora))
    }

    override suspend fun diario(): List<EntradaDiario> = arquivo.diario().sortedByDescending { it.criadaEm }

    override suspend fun aposAnalise(caso: contraprova.caso.Caso, sessao: SessaoAnalise): MapaPontosCegos {
        val mapa = mapeador.mapear(caso, sessao).copy(sessaoAtualizadaEm = sessao.atualizadaEm)
        arquivo.salvarMapa(mapa)
        var itens = arquivo.revisoes()
        mapa.esquecidos.forEach { id ->
            val texto = mapeador.catalogo.firstOrNull { it.id == id }?.texto ?: id
            itens = agendar(itens, OrigemRevisao.PONTO_CEGO, id, texto, agora()) { UUID.randomUUID().toString() }
        }
        arquivo.salvarRevisoes(itens)
        return mapa
    }

    override suspend fun aposConversa(sessao: SessaoConversa) {
        val comentarios = sessao.avaliacao?.comentarios.orEmpty().filter { it.tipo == contraprova.conversa.TipoComentario.PONTO_FRACO }
        var itens = arquivo.revisoes()
        comentarios.forEach { comentario ->
            val texto = listOfNotNull(comentario.texto, comentario.reescrita).joinToString("\n")
            itens = agendar(itens, OrigemRevisao.CONVERSA, comentario.mensagemId, texto, agora()) { UUID.randomUUID().toString() }
        }
        arquivo.salvarRevisoes(itens)
    }

    override suspend fun mapaDaSessao(sessaoId: String, sessaoAtualizadaEm: Long?): MapaPontosCegos? =
        arquivo.mapas().firstOrNull { it.sessaoId == sessaoId && (sessaoAtualizadaEm == null || it.sessaoAtualizadaEm == sessaoAtualizadaEm) }
}
