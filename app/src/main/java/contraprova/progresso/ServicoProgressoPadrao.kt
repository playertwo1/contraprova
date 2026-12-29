package contraprova.progresso

import contraprova.analise.ArquivoSessoes
import contraprova.analise.SessaoAnalise
import contraprova.caso.ArquivoCasos
import contraprova.conversa.ArquivoConversas
import contraprova.conversa.SessaoConversa
import contraprova.dados.RepositorioConfig
import contraprova.dados.mesclarDiario
import contraprova.dados.mesclarRevisoes
import contraprova.dados.normalizarDiasProtegidos
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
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
    private val config: RepositorioConfig? = null,
    private val dispatcherCalculo: CoroutineDispatcher = Dispatchers.Default,
) : ServicoProgresso {
    private val travaCiclo = Mutex()

    override suspend fun exportarMapas() = arquivo.mapas()

    override suspend fun exportarRevisoes() = arquivo.revisoes()

    override suspend fun importarMapa(mapa: MapaPontosCegos) = arquivo.salvarMapa(mapa)

    // Em conflito de identificador vence o registro mais recente (mesma regra da prévia de backup).
    override suspend fun importarRevisoes(itens: List<ItemRevisao>) = arquivo.salvarRevisoes(mesclarRevisoes(arquivo.revisoes(), itens).valores)

    override suspend fun importarDiario(entradas: List<EntradaDiario>) = arquivo.salvarDiario(mesclarDiario(arquivo.diario(), entradas).valores)

    /**
     * Lê casos, sessões, conversas, mapas, diário, ciclos e trechos em uma consulta cada, sem consulta por caso (M05),
     * e calcula a D9. O ciclo mostrado é o último iniciado pelo usuário, inclusive um ciclo encerrado.
     */
    override suspend fun metricas(agora: Long): MetricasD9 =
        calcularMetricas(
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
     * Lê apenas sessões e conversas e, somente se houver alguma avaliada na semana civil atual, os trechos ativos.
     * Evita ler casos, mapas, diário, ciclos e rodar análises de ciclo para o lembrete diário.
     */
    override suspend fun sessoesNaSemana(agora: Long): Int {
        val analises = sessoes.listar()
        val conversasAtuais = conversas.listar()
        val (analisesDaSemana, conversasDaSemana) =
            withContext(dispatcherCalculo) {
                filtrarAvaliadasNaSemana(analises, conversasAtuais, agora)
            }
        if (analisesDaSemana.isEmpty() && conversasDaSemana.isEmpty()) return 0
        val trechos = arquivo.trechos()
        return withContext(dispatcherCalculo) {
            sessoesNaSemana(
                analises = analisesDaSemana,
                conversas = conversasDaSemana,
                agora = agora,
                zona = zona,
                tempos = trechos,
            )
        }
    }

    override suspend fun resumoSequencia(agora: Long): ResumoSequencia =
        calcularEPersistirSequencia(
            sessoesAtuais = sessoes.listar(),
            conversasAtuais = conversas.listar(),
            trechosAtuais = emptyMap(),
            agora = agora,
        )

    override suspend fun resumoLembreteDiario(
        agora: Long,
        incluirSessoesNaSemana: Boolean,
    ): ResumoLembreteDiario {
        val sessoesAtuais = sessoes.listar()
        val conversasAtuais = conversas.listar()
        val diasSalvos = config?.carregar()?.diasProtegidosSequencia.orEmpty()
        val (resultadoSequencia, sessoesDaSemana) =
            withContext(dispatcherCalculo) {
                val avaliadas = sessoesAvaliadas(sessoesAtuais, conversasAtuais, emptyMap())
                val resultado =
                    calcularSequencia(
                        avaliadas = avaliadas,
                        agora = agora,
                        zona = zona,
                        diasProtegidosSalvos = diasSalvos,
                    )
                val sequenciaEmRisco =
                    resultado.resumo.diasConsecutivos > 0 && !resultado.resumo.praticouHoje
                val daSemana =
                    if (incluirSessoesNaSemana && !sequenciaEmRisco) {
                        filtrarAvaliadasNaSemana(sessoesAtuais, conversasAtuais, agora)
                    } else {
                        emptyList<SessaoAnalise>() to emptyList()
                    }
                resultado to daSemana
            }
        persistirProtecaoSequencia(resultadoSequencia, sessoesAtuais, conversasAtuais)
        val (analisesDaSemana, conversasDaSemana) = sessoesDaSemana
        if (analisesDaSemana.isEmpty() && conversasDaSemana.isEmpty()) {
            return ResumoLembreteDiario(
                sequencia = resultadoSequencia.resumo,
                sessoesNaSemana = 0,
            )
        }
        val trechos = arquivo.trechos()
        val naSemana =
            withContext(dispatcherCalculo) {
                sessoesNaSemana(
                    analises = analisesDaSemana,
                    conversas = conversasDaSemana,
                    agora = agora,
                    zona = zona,
                    tempos = trechos,
                )
            }
        return ResumoLembreteDiario(
            sequencia = resultadoSequencia.resumo,
            sessoesNaSemana = naSemana,
        )
    }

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
        val diasSalvos = config?.carregar()?.diasProtegidosSequencia.orEmpty()

        val (resumo, resultadoSequencia) =
            withContext(dispatcherCalculo) {
                val (metricas, resultadoSeq) =
                    calcularMetricasPuramente(
                        casosAtuais = casosAtuais,
                        sessoesAtuais = sessoesAtuais,
                        conversasAtuais = conversasAtuais,
                        mapasAtuais = mapasAtuais,
                        diarioAtual = diarioAtual,
                        ciclosAtuais = ciclosAtuais,
                        trechosAtuais = trechosAtuais,
                        diasSalvos = diasSalvos,
                        agora = agora,
                    )
                val estado = estadoParaCasoDoDia(sessoesAtuais, conversasAtuais)
                val inicio =
                    ResumoInicio(
                        casos = casosAtuais,
                        sessoes = sessoesAtuais,
                        conversas = conversasAtuais,
                        mapas = mapasAtuais,
                        revisoes = revisoesAtuais,
                        metricas = metricas,
                        revisoesPendentes = pendentes(revisoesAtuais, agora).size,
                        revisoesProximas = proximas(revisoesAtuais, agora).size,
                        revisoesSuspensas = suspensas(revisoesAtuais).size,
                        casoDoDia = escolherCasoDoDia(casosAtuais, estado.comAnalise, estado.comConversa),
                    )
                inicio to resultadoSeq
            }
        persistirProtecaoSequencia(resultadoSequencia, sessoesAtuais, conversasAtuais)
        return resumo
    }

    private suspend fun calcularMetricas(
        casosAtuais: List<contraprova.caso.Caso>,
        sessoesAtuais: List<SessaoAnalise>,
        conversasAtuais: List<SessaoConversa>,
        mapasAtuais: List<MapaPontosCegos>,
        diarioAtual: List<EntradaDiario>,
        ciclosAtuais: List<CicloProgresso>,
        trechosAtuais: Map<String, List<TrechoAtivo>>,
        agora: Long,
    ): MetricasD9 {
        val diasSalvos = config?.carregar()?.diasProtegidosSequencia.orEmpty()
        val (metricas, resultadoSequencia) =
            withContext(dispatcherCalculo) {
                calcularMetricasPuramente(
                    casosAtuais = casosAtuais,
                    sessoesAtuais = sessoesAtuais,
                    conversasAtuais = conversasAtuais,
                    mapasAtuais = mapasAtuais,
                    diarioAtual = diarioAtual,
                    ciclosAtuais = ciclosAtuais,
                    trechosAtuais = trechosAtuais,
                    diasSalvos = diasSalvos,
                    agora = agora,
                )
            }
        persistirProtecaoSequencia(resultadoSequencia, sessoesAtuais, conversasAtuais)
        return metricas
    }

    private fun calcularMetricasPuramente(
        casosAtuais: List<contraprova.caso.Caso>,
        sessoesAtuais: List<SessaoAnalise>,
        conversasAtuais: List<SessaoConversa>,
        mapasAtuais: List<MapaPontosCegos>,
        diarioAtual: List<EntradaDiario>,
        ciclosAtuais: List<CicloProgresso>,
        trechosAtuais: Map<String, List<TrechoAtivo>>,
        diasSalvos: List<String>,
        agora: Long,
    ): Pair<MetricasD9, ResultadoSequencia> {
        val mapas = mapasValidos(casosAtuais, sessoesAtuais, mapasAtuais)
        val avaliadas = sessoesAvaliadas(sessoesAtuais, conversasAtuais, trechosAtuais)
        val resultadoSequencia =
            calcularSequencia(
                avaliadas = avaliadas,
                agora = agora,
                zona = zona,
                diasProtegidosSalvos = diasSalvos,
            )
        val metricas =
            metricasD9(
                mapas = mapas,
                analises = sessoesAtuais,
                conversas = conversasAtuais,
                diario = diarioAtual,
                avaliadas = avaliadas,
                agora = agora,
                zona = zona,
                ciclo = cicloMostrado(ciclosAtuais, agora),
                sequenciaCalculada = resultadoSequencia.resumo,
            )
        return metricas to resultadoSequencia
    }

    private suspend fun calcularEPersistirSequencia(
        sessoesAtuais: List<SessaoAnalise>,
        conversasAtuais: List<SessaoConversa>,
        trechosAtuais: Map<String, List<TrechoAtivo>>,
        agora: Long,
    ): ResumoSequencia {
        val diasSalvos = config?.carregar()?.diasProtegidosSequencia.orEmpty()
        val resultado =
            withContext(dispatcherCalculo) {
                calcularSequencia(
                    analises = sessoesAtuais,
                    conversas = conversasAtuais,
                    agora = agora,
                    zona = zona,
                    tempos = trechosAtuais,
                    diasProtegidosSalvos = diasSalvos,
                )
            }
        persistirProtecaoSequencia(resultado, sessoesAtuais, conversasAtuais)
        return resultado.resumo
    }

    private suspend fun persistirProtecaoSequencia(
        resultado: ResultadoSequencia,
        sessoesAtuais: List<SessaoAnalise>,
        conversasAtuais: List<SessaoConversa>,
    ) {
        if (resultado.houveNovaProtecao && resultado.resumo.praticouHoje && config != null) {
            val praticados = diasPraticados(sessoesAtuais, conversasAtuais, zona)
            config.atualizar { atual ->
                val mesclados =
                    normalizarDiasProtegidos(
                        atual.diasProtegidosSequencia + resultado.diasProtegidosAtualizados,
                        diasExcluidos = praticados,
                    )
                if (mesclados != atual.diasProtegidosSequencia) {
                    atual.copy(diasProtegidosSequencia = mesclados)
                } else {
                    atual
                }
            }
        }
    }

    private fun filtrarAvaliadasNaSemana(
        analises: List<SessaoAnalise>,
        conversasAtuais: List<SessaoConversa>,
        agora: Long,
    ): Pair<List<SessaoAnalise>, List<SessaoConversa>> {
        val (de, ate) = limitesSemanaCivil(agora, zona)
        val analisesDaSemana =
            analises.filter { s -> s.avaliacao?.avaliadaEm?.let { it in de until ate } == true }
        val conversasDaSemana =
            conversasAtuais.filter { s -> s.avaliacao?.avaliadaEm?.let { it in de until ate } == true }
        return analisesDaSemana to conversasDaSemana
    }

    private fun mapasValidos(
        casosAtuais: List<contraprova.caso.Caso>,
        sessoesAtuais: List<SessaoAnalise>,
        mapasAtuais: List<MapaPontosCegos>,
    ): List<MapaPontosCegos> {
        val idsCasos = casosAtuais.map { it.id }.toSet()
        val sessoesPorId = sessoesAtuais.associateBy { it.id }
        return mapasAtuais.filter { mapa ->
            mapa.casoId in idsCasos &&
                sessoesPorId[mapa.sessaoId]?.let { mapaCorrespondeASessao(mapa, it) } == true
        }
    }

    private fun cicloMostrado(
        ciclos: List<CicloProgresso>,
        agora: Long,
    ): CicloProgresso? = ciclos.filter { it.iniciadoPeloUsuario && it.inicioMs <= agora }.maxByOrNull { it.inicioMs }

    /**
     * A trava cobre toque duplo e chamadas simultâneas. O id gravado é o início do dia, então um ciclo automático
     * antigo do mesmo dia é promovido em vez de duplicado.
     */
    override suspend fun iniciarCiclo(agora: Long): CicloProgresso =
        travaCiclo.withLock {
            cicloMostrado(arquivo.ciclos(), agora)?.takeIf { agora < it.fimMs }
                ?: novoCiclo(agora, zona).copy(iniciadoPeloUsuario = true).also {
                    arquivo.salvarCiclos(listOf(it))
                }
        }

    override suspend fun ciclosAnteriores(agora: Long): List<MetricasCiclo> {
        val ciclos = arquivo.ciclos()
        val mostrado = cicloMostrado(ciclos, agora)
        val anteriores = ciclos.filter { it != mostrado }.sortedByDescending { it.inicioMs }
        if (anteriores.isEmpty()) return emptyList()
        val casosAtuais = casos.listar()
        val sessoesAtuais = sessoes.listar()
        val conversasAtuais = conversas.listar()
        val mapasAtuais = arquivo.mapas()
        val diarioAtual = arquivo.diario()
        val trechosAtuais = arquivo.trechos()
        return withContext(dispatcherCalculo) {
            val mapas = mapasValidos(casosAtuais, sessoesAtuais, mapasAtuais)
            val avaliadas = sessoesAvaliadas(sessoesAtuais, conversasAtuais, trechosAtuais)
            anteriores.map {
                calcularCiclo(
                    ciclo = it,
                    mapas = mapas,
                    analises = sessoesAtuais,
                    diario = diarioAtual,
                    conversas = conversasAtuais,
                    avaliadas = avaliadas,
                    zona = zona,
                )
            }
        }
    }

    override suspend fun revisoesPendentes(agora: Long): List<ItemRevisao> = arquivo.revisoesPendentes(agora)

    override suspend fun revisoesProximas(
        agora: Long,
        ate: Long?,
    ): List<ItemRevisao> = arquivo.revisoesProximas(agora, ate)

    override suspend fun revisoesSuspensas(): List<ItemRevisao> = arquivo.revisoesSuspensas()

    override suspend fun contarRevisoesPendentes(agora: Long): Int = arquivo.contarRevisoesPendentes(agora)

    override suspend fun concluirRevisao(
        id: String,
        agora: Long,
    ) = atualizarRevisaoAtiva(id, agora, permitirAntecipada = false, estadoEsperado = null) {
        concluir(it, agora)
    }

    override suspend fun responderRevisao(
        id: String,
        resposta: RespostaRevisao,
        agora: Long,
        permitirAntecipada: Boolean,
        estadoEsperado: EstadoEsperadoRevisao?,
    ) = atualizarRevisaoAtiva(id, agora, permitirAntecipada, estadoEsperado) {
        responder(it, resposta, agora)
    }

    override suspend fun adiarRevisaoParaAmanha(
        id: String,
        agora: Long,
    ) = arquivo.atualizarRevisao(id) {
        if (it.concluido || it.suspenso) {
            null
        } else {
            adiarParaAmanha(it, agora, zona)
        }
    }

    override suspend fun suspenderRevisao(
        id: String,
        suspenso: Boolean,
        agora: Long,
    ) = arquivo.atualizarRevisao(id) {
        if (it.concluido || it.suspenso == suspenso) {
            null
        } else {
            alternarSuspensao(it, suspenso, agora)
        }
    }

    override suspend fun excluirRevisao(id: String) = arquivo.excluirRevisao(id)

    override suspend fun restaurarRevisao(item: ItemRevisao) = arquivo.salvarRevisao(item.copy(atualizadoEm = maxOf(item.atualizadoEm, agora())))

    /**
     * Item concluído ou suspenso fica como está. Sem [permitirAntecipada], item ainda não vencido
     * também é ignorado. Quando [estadoEsperado] é informado, garante idempotência em toque duplo
     * mesmo em revisão antecipada.
     */
    private suspend fun atualizarRevisaoAtiva(
        id: String,
        agora: Long,
        permitirAntecipada: Boolean,
        estadoEsperado: EstadoEsperadoRevisao?,
        transformar: (ItemRevisao) -> ItemRevisao,
    ) = arquivo.atualizarRevisao(id) {
        if (it.concluido || it.suspenso) {
            null
        } else if (!permitirAntecipada && it.proximaEm > agora) {
            null
        } else if (estadoEsperado != null && it.estadoEsperado() != estadoEsperado) {
            null
        } else {
            transformar(it)
        }
    }

    override suspend fun retencaoRevisoes(): RetencaoRevisao = arquivo.retencaoRevisoes()

    override suspend fun registrarDiario(
        texto: String,
        pontoId: String?,
        agora: Long,
    ) {
        if (texto.isBlank()) return
        arquivo.salvarEntradaDiario(
            EntradaDiario(UUID.randomUUID().toString(), texto.trim(), pontoId, agora),
        )
    }

    override suspend fun diario(): List<EntradaDiario> = arquivo.diarioOrdenado()

    /**
     * Salva o mapa e agenda, juntos, uma sequência de revisão por ponto esquecido desta avaliação. A referência inclui a
     * sessão (`sessaoId:pontoId`): reavaliar ou reabrir a mesma análise não cria outra sequência (B12).
     * A IA é chamada antes, fora da transação.
     */
    override suspend fun aposAnalise(
        caso: contraprova.caso.Caso,
        sessao: SessaoAnalise,
    ): MapaPontosCegos {
        val mapa = mapeador.mapear(caso, sessao).copy(sessaoAtualizadaEm = sessao.atualizadaEm)
        val candidatas = mapa.esquecidos.map { "${sessao.id}:$it" }
        arquivo.salvarMapaERevisoes(mapa, OrigemRevisao.PONTO_CEGO, candidatas) { existentes ->
            revisoesDosPontos(existentes, sessao.id, mapa.esquecidos)
        }
        return mapa
    }

    /** Uma sequência por comentário (`mensagemId`): reabrir uma conversa concluída não reagenda a revisão (B12). */
    override suspend fun aposConversa(sessao: SessaoConversa) {
        val comentarios =
            sessao.avaliacao?.comentarios.orEmpty().filter {
                it.tipo ==
                    contraprova.conversa.TipoComentario.PONTO_FRACO
            }
        if (comentarios.isEmpty()) return
        val falasPorId = sessao.mensagens.associateBy { it.id }
        val candidatas = comentarios.map { it.mensagemId }
        arquivo.salvarMapaERevisoes(null, OrigemRevisao.CONVERSA, candidatas) { existentes ->
            val chaves = HashSet(existentes)
            val novas = ArrayList<ItemRevisao>(comentarios.size)
            for (comentario in comentarios) {
                val texto = listOfNotNull(comentario.texto, comentario.reescrita).joinToString("\n")
                val contexto = falasPorId[comentario.mensagemId]?.texto?.takeIf(String::isNotBlank)
                agendarSeAusente(
                    chaves,
                    OrigemRevisao.CONVERSA,
                    comentario.mensagemId,
                    texto,
                    agora(),
                    contexto = contexto,
                ) { UUID.randomUUID().toString() }?.let { novas.add(it) }
            }
            novas
        }
    }

    /** Ao devolver o mapa, agenda o que ficou faltando (mapa salvo sem a agenda por uma falha). */
    override suspend fun mapaDaSessao(
        sessaoId: String,
        sessaoAtualizadaEm: Long?,
    ): MapaPontosCegos? {
        val mapa =
            arquivo.mapaPorSessao(sessaoId)?.takeIf {
                sessaoAtualizadaEm == null ||
                    it.sessaoAtualizadaEm == sessaoAtualizadaEm
            }
                ?: return null
        if (mapa.esquecidos.isEmpty()) return mapa
        val candidatas =
            mapa.esquecidos.flatMap { listOf("${mapa.sessaoId}:$it", it) }.distinct()
        // Checagem barata primeiro: consulta indexada só pelas chaves candidatas, sem ler nem decodificar a tabela.
        val jaExistentes = arquivo.chavesExistentes(OrigemRevisao.PONTO_CEGO, candidatas)
        val incompleta =
            mapa.esquecidos.any { ponto ->
                ChaveRevisao(OrigemRevisao.PONTO_CEGO, "${mapa.sessaoId}:$ponto") !in jaExistentes &&
                    ChaveRevisao(OrigemRevisao.PONTO_CEGO, ponto) !in jaExistentes
            }
        if (incompleta) {
            arquivo.salvarMapaERevisoes(null, OrigemRevisao.PONTO_CEGO, candidatas) { existentes ->
                // Revisões antigas guardavam só o ponto como referência: também contam como sequência existente.
                val pontosFaltantes =
                    mapa.esquecidos.filterNot { ponto ->
                        ChaveRevisao(OrigemRevisao.PONTO_CEGO, ponto) in existentes
                    }
                revisoesDosPontos(existentes, mapa.sessaoId, pontosFaltantes)
            }
        }
        return mapa
    }

    /** Só as revisões novas: [agendarSeAusente] ignora o ponto que já tem sequência, aberta ou concluída. */
    private fun revisoesDosPontos(
        existentes: Set<ChaveRevisao>,
        sessaoId: String,
        pontos: List<String>,
    ): List<ItemRevisao> {
        val chaves = HashSet(existentes)
        val catalogoPorId = mapeador.catalogo.associateBy { it.id }
        val novas = ArrayList<ItemRevisao>(pontos.size)
        for (id in pontos) {
            val texto = catalogoPorId[id]?.texto ?: id
            agendarSeAusente(chaves, OrigemRevisao.PONTO_CEGO, "$sessaoId:$id", texto, agora()) {
                UUID.randomUUID().toString()
            }?.let { novas.add(it) }
        }
        return novas
    }

    override suspend fun registrarTrecho(
        sessaoId: String,
        trecho: TrechoAtivo,
    ) {
        if (trecho.fimMs <= trecho.inicioMs) return
        arquivo.salvarTrecho(sessaoId, trecho)
    }
}
