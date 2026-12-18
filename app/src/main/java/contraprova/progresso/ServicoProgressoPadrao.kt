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
    override suspend fun metricas(agora: Long): MetricasD9 = calcularMetricas(
        casosAtuais = casos.listar(),
        sessoesAtuais = sessoes.listar(),
        conversasAtuais = conversas.listar(),
        mapasAtuais = arquivo.mapas(),
        diarioAtual = arquivo.diario(),
        ciclosAtuais = arquivo.ciclos(),
        trechosAtuais = arquivo.trechos(),
        agora = agora,
    )

    /**
     * Carrega em lote todos os dados da tela Início em 8 consultas fixas (casos, sessões, conversas, mapas,
     * revisões, diário, ciclos e trechos), sem consultas por caso nem leituras duplicadas (M05).
     */
    override suspend fun resumoInicio(agora: Long): ResumoInicio {
        val casosAtuais = casos.listar()
        val sessoesAtuais = sessoes.listar()
        val conversasAtuais = conversas.listar()
        val mapasAtuais = arquivo.mapas()
        val revisoesAtuais = arquivo.revisoes()
        val diarioAtual = arquivo.diario()
        val ciclosAtuais = arquivo.ciclos()
        val trechosAtuais = arquivo.trechos()

        val metricas = calcularMetricas(
            casosAtuais = casosAtuais,
            sessoesAtuais = sessoesAtuais,
            conversasAtuais = conversasAtuais,
            mapasAtuais = mapasAtuais,
            diarioAtual = diarioAtual,
            ciclosAtuais = ciclosAtuais,
            trechosAtuais = trechosAtuais,
            agora = agora,
        )
        val estado = estadoParaCasoDoDia(sessoesAtuais, conversasAtuais)
        return ResumoInicio(
            casos = casosAtuais,
            sessoes = sessoesAtuais,
            conversas = conversasAtuais,
            mapas = mapasAtuais,
            revisoes = revisoesAtuais,
            metricas = metricas,
            revisoesPendentes = pendentes(revisoesAtuais, agora).size,
            casoDoDia = escolherCasoDoDia(casosAtuais, estado.comAnalise, estado.comConversa),
        )
    }

    private fun calcularMetricas(
        casosAtuais: List<contraprova.caso.Caso>,
        sessoesAtuais: List<SessaoAnalise>,
        conversasAtuais: List<SessaoConversa>,
        mapasAtuais: List<MapaPontosCegos>,
        diarioAtual: List<EntradaDiario>,
        ciclosAtuais: List<CicloProgresso>,
        trechosAtuais: Map<String, List<TrechoAtivo>>,
        agora: Long,
    ): MetricasD9 {
        val idsCasos = casosAtuais.map { it.id }.toSet()
        val sessoesPorId = sessoesAtuais.associateBy { it.id }
        val mapasValidos = mapasAtuais.filter { mapa ->
            mapa.casoId in idsCasos && sessoesPorId[mapa.sessaoId]?.let { mapaCorrespondeASessao(mapa, it) } == true
        }
        val ciclo = ciclosAtuais.filter { it.inicioMs <= agora }.maxByOrNull { it.inicioMs }
        return metricasD9(mapasValidos, sessoesAtuais, conversasAtuais, diarioAtual, agora, zona, trechosAtuais, ciclo)
    }

    override suspend fun revisoesPendentes(agora: Long): List<ItemRevisao> = arquivo.revisoesPendentes(agora)

    override suspend fun concluirRevisao(id: String, agora: Long) {
        val alvo = arquivo.revisaoPorId(id)?.takeIf { !it.concluido } ?: return
        arquivo.salvarRevisao(concluir(alvo, agora))
    }

    override suspend fun responderRevisao(id: String, resposta: RespostaRevisao, agora: Long) {
        val entrou = travaRevisao.withLock { if (id in revisoesEmCurso) false else { revisoesEmCurso += id; true } }
        if (!entrou) return
        try {
            val alvo = arquivo.revisaoPorId(id)?.takeIf { !it.concluido } ?: return
            arquivo.salvarRevisao(responder(alvo, resposta, agora))
        } finally {
            travaRevisao.withLock { revisoesEmCurso -= id }
        }
    }

    override suspend fun retencaoRevisoes(): RetencaoRevisao = retencaoDe(arquivo.revisoes())

    override suspend fun registrarDiario(texto: String, pontoId: String?, agora: Long) {
        if (texto.isBlank()) return
        arquivo.salvarEntradaDiario(EntradaDiario(UUID.randomUUID().toString(), texto.trim(), pontoId, agora))
    }

    override suspend fun diario(): List<EntradaDiario> = arquivo.diarioOrdenado()

    /**
     * Salva o mapa e agenda uma sequência de revisão por ponto esquecido desta avaliação. A referência inclui a sessão
     * (`sessaoId:pontoId`): reavaliar ou reabrir a mesma análise não cria outra sequência (B12).
     */
    override suspend fun aposAnalise(caso: contraprova.caso.Caso, sessao: SessaoAnalise): MapaPontosCegos {
        val mapa = mapeador.mapear(caso, sessao).copy(sessaoAtualizadaEm = sessao.atualizadaEm)
        arquivo.salvarMapa(mapa)
        garantirCiclo(agora())
        if (mapa.esquecidos.isNotEmpty()) {
            var itens = arquivo.revisoes()
            val novas = mutableListOf<ItemRevisao>()
            mapa.esquecidos.forEach { id ->
                val texto = mapeador.catalogo.firstOrNull { it.id == id }?.texto ?: id
                val antes = itens.size
                itens = agendar(itens, OrigemRevisao.PONTO_CEGO, "${sessao.id}:$id", texto, agora()) { UUID.randomUUID().toString() }
                if (itens.size > antes) novas += itens.last()
            }
            if (novas.isNotEmpty()) arquivo.salvarRevisoes(novas)
        }
        return mapa
    }

    /** Uma sequência por comentário (`mensagemId`): reabrir uma conversa concluída não reagenda a revisão (B12). */
    override suspend fun aposConversa(sessao: SessaoConversa) {
        val comentarios = sessao.avaliacao?.comentarios.orEmpty().filter { it.tipo == contraprova.conversa.TipoComentario.PONTO_FRACO }
        garantirCiclo(agora())
        if (comentarios.isEmpty()) return
        var itens = arquivo.revisoes()
        val novas = mutableListOf<ItemRevisao>()
        comentarios.forEach { comentario ->
            val texto = listOfNotNull(comentario.texto, comentario.reescrita).joinToString("\n")
            val antes = itens.size
            itens = agendar(itens, OrigemRevisao.CONVERSA, comentario.mensagemId, texto, agora()) { UUID.randomUUID().toString() }
            if (itens.size > antes) novas += itens.last()
        }
        if (novas.isNotEmpty()) arquivo.salvarRevisoes(novas)
    }

    override suspend fun mapaDaSessao(sessaoId: String, sessaoAtualizadaEm: Long?): MapaPontosCegos? =
        arquivo.mapaPorSessao(sessaoId)?.takeIf { sessaoAtualizadaEm == null || it.sessaoAtualizadaEm == sessaoAtualizadaEm }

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
