package contraprova.progresso

import contraprova.analise.ArquivoSessoes
import contraprova.analise.SessaoAnalise
import contraprova.caso.ArquivoCasos
import contraprova.conversa.ArquivoConversas
import contraprova.conversa.SessaoConversa
import contraprova.dados.mesclarDiario
import contraprova.dados.mesclarRevisoes
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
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
    private val revisoesEmCurso = mutableSetOf<String>()
    private val travaRevisao = Mutex()
    override suspend fun exportarMapas() = arquivo.mapas()
    override suspend fun exportarRevisoes() = arquivo.revisoes()
    override suspend fun importarMapa(mapa: MapaPontosCegos) = arquivo.salvarMapa(mapa)
    // Em conflito de identificador vence o registro mais recente (mesma regra da prévia de backup).
    override suspend fun importarRevisoes(itens: List<ItemRevisao>) =
        arquivo.salvarRevisoes(mesclarRevisoes(arquivo.revisoes(), itens).valores)
    override suspend fun importarDiario(entradas: List<EntradaDiario>) =
        arquivo.salvarDiario(mesclarDiario(arquivo.diario(), entradas).valores)

    /**
     * Lê casos, sessões, conversas, mapas, diário, ciclos e trechos em uma consulta cada, sem consulta por caso (M05),
     * e calcula a D9. O ciclo mostrado é o mais recente que já começou, inclusive um ciclo encerrado.
     */
    override suspend fun metricas(agora: Long): MetricasD9 {
        val idsCasos = casos.listar().map { it.id }.toSet()
        val sessoesAtuais = sessoes.listar()
        val sessoesPorId = sessoesAtuais.associateBy { it.id }
        val mapasValidos = arquivo.mapas().filter { mapa ->
            mapa.casoId in idsCasos && sessoesPorId[mapa.sessaoId]?.let { mapaCorrespondeASessao(mapa, it) } == true
        }
        val ciclo = arquivo.ciclos().filter { it.inicioMs <= agora }.maxByOrNull { it.inicioMs }
        return metricasD9(mapasValidos, sessoesAtuais, conversas.listar(), arquivo.diario(), agora, zona, arquivo.trechos(), ciclo)
    }

    override suspend fun revisoesPendentes(agora: Long): List<ItemRevisao> = pendentes(arquivo.revisoes(), agora)

    override suspend fun concluirRevisao(id: String, agora: Long) {
        val itens = arquivo.revisoes()
        if (itens.none { it.id == id && !it.concluido }) return
        arquivo.salvarRevisoes(itens.map { if (it.id == id) concluir(it, agora) else it })
    }

    override suspend fun responderRevisao(id: String, resposta: RespostaRevisao, agora: Long) {
        val entrou = travaRevisao.withLock { if (id in revisoesEmCurso) false else { revisoesEmCurso += id; true } }
        if (!entrou) return
        try {
            val itens = arquivo.revisoes()
            val alvo = itens.find { it.id == id && !it.concluido } ?: return
            arquivo.salvarRevisoes(itens.map { if (it.id == id) responder(alvo, resposta, agora) else it })
        } finally {
            travaRevisao.withLock { revisoesEmCurso -= id }
        }
    }

    override suspend fun retencaoRevisoes(): RetencaoRevisao = retencaoDe(arquivo.revisoes())

    override suspend fun registrarDiario(texto: String, pontoId: String?, agora: Long) {
        if (texto.isBlank()) return
        arquivo.salvarDiario(arquivo.diario() + EntradaDiario(UUID.randomUUID().toString(), texto.trim(), pontoId, agora))
    }

    override suspend fun diario(): List<EntradaDiario> = arquivo.diario().sortedByDescending { it.criadaEm }

    /**
     * Salva o mapa e agenda uma sequência de revisão por ponto esquecido desta avaliação. A referência inclui a sessão
     * (`sessaoId:pontoId`): reavaliar ou reabrir a mesma análise não cria outra sequência (B12).
     */
    override suspend fun aposAnalise(caso: contraprova.caso.Caso, sessao: SessaoAnalise): MapaPontosCegos {
        val mapa = mapeador.mapear(caso, sessao).copy(sessaoAtualizadaEm = sessao.atualizadaEm)
        arquivo.salvarMapa(mapa)
        garantirCiclo(agora())
        var itens = arquivo.revisoes()
        mapa.esquecidos.forEach { id ->
            val texto = mapeador.catalogo.firstOrNull { it.id == id }?.texto ?: id
            itens = agendar(itens, OrigemRevisao.PONTO_CEGO, "${sessao.id}:$id", texto, agora()) { UUID.randomUUID().toString() }
        }
        arquivo.salvarRevisoes(itens)
        return mapa
    }

    /** Uma sequência por comentário (`mensagemId`): reabrir uma conversa concluída não reagenda a revisão (B12). */
    override suspend fun aposConversa(sessao: SessaoConversa) {
        val comentarios = sessao.avaliacao?.comentarios.orEmpty().filter { it.tipo == contraprova.conversa.TipoComentario.PONTO_FRACO }
        garantirCiclo(agora())
        var itens = arquivo.revisoes()
        comentarios.forEach { comentario ->
            val texto = listOfNotNull(comentario.texto, comentario.reescrita).joinToString("\n")
            itens = agendar(itens, OrigemRevisao.CONVERSA, comentario.mensagemId, texto, agora()) { UUID.randomUUID().toString() }
        }
        arquivo.salvarRevisoes(itens)
    }

    override suspend fun mapaDaSessao(sessaoId: String, sessaoAtualizadaEm: Long?): MapaPontosCegos? =
        arquivo.mapas().firstOrNull { it.sessaoId == sessaoId && (sessaoAtualizadaEm == null || it.sessaoAtualizadaEm == sessaoAtualizadaEm) }

    override suspend fun registrarTrecho(sessaoId: String, trecho: TrechoAtivo) {
        if (trecho.fimMs <= trecho.inicioMs) return
        garantirCiclo(trecho.inicioMs)
        arquivo.salvarTrecho(sessaoId, trecho)
    }

    /**
     * Devolve o ciclo que cobre [em]; se não houver, começa um novo no dia local de [em] e o persiste.
     * O id do ciclo é o início, então duas chamadas simultâneas gravam o mesmo registro.
     */
    private suspend fun garantirCiclo(em: Long): CicloProgresso {
        arquivo.ciclos().firstOrNull { em >= it.inicioMs && em < it.fimMs }?.let { return it }
        return novoCiclo(em, zona).also { arquivo.salvarCiclos(listOf(it)) }
    }
}
