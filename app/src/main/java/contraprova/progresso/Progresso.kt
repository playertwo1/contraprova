package contraprova.progresso

import contraprova.analise.SessaoAnalise
import contraprova.caso.Caso
import contraprova.conversa.SessaoConversa
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import java.time.DayOfWeek

/** Pergunta-chave ou risco do catálogo fixo; ids estáveis para contar recorrência entre casos (D6, D12). */
@Serializable data class PontoChave(
    val id: String,
    val tipo: TipoPonto,
    val texto: String,
)

@Serializable enum class TipoPonto { PERGUNTA, RISCO }

/** Mapa de pontos cegos de uma análise (C5.1): ids do catálogo esquecidos e cobertos, e riscos próprios do caso. */
@Serializable data class MapaPontosCegos(
    val casoId: String,
    val sessaoId: String,
    /** Ids com situação [SituacaoPonto.ESQUECIDO]: só eles são aplicáveis e não cobertos. */
    val esquecidos: List<String>,
    /** Ids com situação [SituacaoPonto.INVESTIGADO]: cobertos por trecho literal das falas ou hipóteses do gerente. */
    val cobertos: List<String>,
    val riscosDoCaso: List<String>,
    val geradoEm: Long,
    /** Revisão da sessão usada no cálculo; zero identifica mapas legados que devem ser recalculados. */
    val sessaoAtualizadaEm: Long = 0,
    /** Situação de cada ponto do catálogo (B08). Vazia em mapas salvos antes da classificação. */
    val pontos: List<ClassificacaoPonto> = emptyList(),
) {
    /** Pontos que contam para recorrência: só os esquecidos aplicáveis. Mapas antigos usam [esquecidos] como estão. */
    fun esquecidosAplicaveis(): List<String> =
        if (pontos.isEmpty()) {
            esquecidos
        } else {
            pontos
                .filter {
                    it.situacao == SituacaoPonto.ESQUECIDO
                }.map { it.id }
        }
}

/**
 * Situação de um ponto do catálogo. [observado] é fato do dossiê ou fala do gerente, sem interpretação;
 * [inferencia] é a leitura da IA. [evidenciaGerente] é trecho literal das falas ou hipóteses do gerente
 * e só existe quando a situação é investigado. [motivoAjuste] explica quando o app rebaixou a classificação da IA.
 */
@Serializable data class ClassificacaoPonto(
    val id: String,
    val situacao: SituacaoPonto,
    val observado: String = "",
    val inferencia: String = "",
    val evidenciaGerente: String = "",
    val motivoAjuste: String = "",
)

@Serializable enum class SituacaoPonto {
    @SerialName("investigado")
    INVESTIGADO,

    @SerialName("esquecido")
    ESQUECIDO,

    @SerialName("nao_aplicavel")
    NAO_APLICAVEL,

    @SerialName("informacao_insuficiente")
    INFORMACAO_INSUFICIENTE,
}

/**
 * Resposta da revisão ativa (M15), da mais difícil para a mais fácil.
 * A ordem do enum é a ordem do intervalo: Não lembrei < Lembrei parcialmente < Acertei < Foi fácil.
 */
@Serializable enum class RespostaRevisao { NAO_LEMBREI, PARCIAL, ACERTEI, FACIL }

fun rotuloResposta(resposta: RespostaRevisao): String =
    when (resposta) {
        RespostaRevisao.NAO_LEMBREI -> "Não lembrei"
        RespostaRevisao.PARCIAL -> "Lembrei parcialmente"
        RespostaRevisao.ACERTEI -> "Acertei"
        RespostaRevisao.FACIL -> "Foi fácil"
    }

/** Contagem das respostas já dadas. Calculada na hora; revisões antigas, sem resposta, não entram. */
data class RetencaoRevisao(
    val total: Int,
    val naoLembrei: Int = 0,
    val parcial: Int = 0,
    val acertei: Int = 0,
    val facil: Int = 0,
) {
    fun contagem(resposta: RespostaRevisao): Int =
        when (resposta) {
            RespostaRevisao.NAO_LEMBREI -> naoLembrei
            RespostaRevisao.PARCIAL -> parcial
            RespostaRevisao.ACERTEI -> acertei
            RespostaRevisao.FACIL -> facil
        }

    fun taxa(resposta: RespostaRevisao): Double? =
        if (total ==
            0
        ) {
            null
        } else {
            contagem(resposta).toDouble() / total
        }
}

/**
 * Item de revisão espaçada (C5.4): ponto cego do catálogo ou ponto fraco de uma conversa.
 * [resposta] e [respostas] ficam vazios em revisões anteriores à C6A.8 e em itens ainda não respondidos.
 * [texto] é a explicação, mostrada só depois da resposta.
 */
@Serializable data class ItemRevisao(
    val id: String,
    val origem: OrigemRevisao,
    val referencia: String,
    val texto: String,
    val etapa: Int = 0,
    val proximaEm: Long,
    val concluido: Boolean = false,
    val resposta: RespostaRevisao? = null,
    val respostas: List<RespostaRevisao> = emptyList(),
    val contexto: String? = null,
    val suspenso: Boolean = false,
    val atualizadoEm: Long = 0L,
)

/** Estado esperado de uma revisão para manter idempotência em toque duplo, inclusive em revisão antecipada. */
data class EstadoEsperadoRevisao(
    val etapa: Int,
    val proximaEm: Long,
    val totalRespostas: Int,
)

fun ItemRevisao.estadoEsperado(): EstadoEsperadoRevisao =
    EstadoEsperadoRevisao(
        etapa = etapa,
        proximaEm = proximaEm,
        totalRespostas = respostas.size,
    )

@Serializable enum class OrigemRevisao { PONTO_CEGO, CONVERSA }

/** Registro "levei para o trabalho" (C5.5, D9). */
@Serializable data class EntradaDiario(
    val id: String,
    val texto: String,
    val pontoId: String? = null,
    val criadaEm: Long,
)

/** Trecho em primeiro plano de uma sessão, em epoch ms (B07). Fim sempre maior que início. */
data class TrechoAtivo(
    val inicioMs: Long,
    val fimMs: Long,
)

/**
 * Ciclo de quatro semanas da D9. [inicioMs] é o início do dia local em que começou e [fimMs] o início
 * do dia 29 (exclusivo). As semanas são derivadas: semana n vai de inicio + 7·(n−1) dias até inicio + 7·n dias.
 * Só o ciclo [iniciadoPeloUsuario] é o ciclo real; os demais foram criados sozinhos por versões antigas.
 */
data class CicloProgresso(
    val inicioMs: Long,
    val fimMs: Long,
    val iniciadoPeloUsuario: Boolean = false,
)

/** Resultado de uma semana do ciclo. Denominadores explícitos: sessões avaliadas e análises com mapa. */
data class SemanaCiclo(
    val numero: Int,
    val inicioMs: Long,
    val fimMs: Long,
    /** Sessões de análise e conversa com avaliação na semana. */
    val sessoesAvaliadas: Int,
    /** Sessões com tempo ativo entre 10 e 20 minutos. */
    val sessoesNaFaixa: Int,
    /** Sessões medidas fora da faixa (menos de 10 ou mais de 20 minutos). */
    val sessoesForaDaFaixa: Int,
    /** Sessões sem nenhum trecho medido; não entram na faixa nem fora dela. */
    val sessoesSemMedida: Int,
    /** Média do tempo ativo das sessões medidas, em minutos; nulo sem medida. */
    val duracaoMediaMin: Double?,
    /** Análises avaliadas na semana: denominador da cobertura de mapas. */
    val analisesAvaliadas: Int,
    /** Análises avaliadas que têm mapa de pontos cegos válido. */
    val mapasDisponiveis: Int,
    /** Primeira análise avaliada de cada caso, em qualquer momento do histórico. */
    val casosNovos: Int,
    /** Análises de um caso já analisado e conversas marcadas como repetição (tentativaDe). */
    val repeticoes: Int,
)

/** Situação da comparação de pontos cegos recorrentes entre a semana 1 e a semana 4. */
enum class SituacaoRecorrencia {
    /** Faltam casos novos com mapa para comparar (menos de 1 na semana 1 ou menos de 10 na semana 4). */
    AMOSTRA_INSUFICIENTE,

    /** Amostra suficiente e nenhum ponto recorrente na semana 4: zero esquecimentos recorrentes. */
    SEM_RECORRENCIA,

    /** Amostra suficiente, há pontos recorrentes na semana 4 e menos do que na semana 1. */
    CAINDO,

    /** Amostra suficiente, há pontos recorrentes na semana 4 e igual ou mais que na semana 1. */
    ESTAVEL,
}

data class RecorrenciaCiclo(
    val situacao: SituacaoRecorrencia,
    val recorrentesSemana1: List<PontoChave>,
    val recorrentesSemana4: List<PontoChave>,
    /** Casos novos com mapa até o fim da semana 1 e da semana 4; a janela da regra 3-de-10 usa os dez mais recentes. */
    val casosNovosAteSemana1: Int,
    val casosNovosAteSemana4: Int,
)

/** Contraprova do ciclo. A contagem é por caso: marcar "não tinha pensado nisso" várias vezes no mesmo caso conta uma vez. */
data class ContraprovaCiclo(
    val contraprovasRespondidas: Int,
    val casosComContraprova: Int,
    val casosComNaoTinhaPensado: Int,
) {
    val proporcao: Double? get() =
        if (casosComContraprova ==
            0
        ) {
            null
        } else {
            casosComNaoTinhaPensado.toDouble() / casosComContraprova
        }
}

/** Métricas D9 do ciclo, com totais, denominadores e resultados por semana. */
data class MetricasCiclo(
    val ciclo: CicloProgresso,
    val semanas: List<SemanaCiclo>,
    /** Semanas com ao menos três sessões de 10–20 minutos ativos. */
    val semanasComHabito: Int,
    val recorrencia: RecorrenciaCiclo,
    val contraprova: ContraprovaCiclo,
    val entradasDiario: Int,
    val casosNovos: Int,
    val repeticoes: Int,
    /** Análises avaliadas no ciclo sem mapa de pontos cegos válido. */
    val casosSemMapa: Int,
)

/** Estado de um dia na faixa semanal (segunda a domingo) da sequência de prática. */
enum class EstadoDiaSequencia {
    PRATICADO,
    PROTEGIDO,
    PROTECAO_PENDENTE,
    VAZIO,
}

/** Dia individual exibido na faixa de segunda a domingo da sequência de prática. */
data class DiaSemanaSequencia(
    val diaSemana: DayOfWeek,
    val estado: EstadoDiaSequencia,
    val ehHoje: Boolean = false,
)

/** Resumo de sequência diária, recorde pessoal, semanas seguidas na meta e proteção semanal. */
data class ResumoSequencia(
    val diasConsecutivos: Int = 0,
    val melhorSequenciaDias: Int = 0,
    val semanasConsecutivasNaMeta: Int = 0,
    val praticouHoje: Boolean = false,
    val protecaoUsadaNaSemana: Boolean = false,
    val diaProtecaoNaSemana: DayOfWeek? = null,
    val protecaoPendenteHoje: Boolean = false,
    val diaProtecaoPendente: DayOfWeek? = null,
    val diasDaSemana: List<DiaSemanaSequencia> = emptyList(),
)

/** As métricas da D9: sessões da semana civil atual (Início), sequência de prática e ciclo de quatro semanas (Progresso). */
data class MetricasD9(
    val sessoesNaSemana: Int,
    val metaSemanal: Int = 3,
    /** Último ciclo iniciado pelo usuário, em andamento ou encerrado; nulo se não houver. */
    val ciclo: MetricasCiclo? = null,
    val sequencia: ResumoSequencia = ResumoSequencia(),
)

/** Gera o mapa de pontos cegos depois da avaliação da análise. */
interface MapeadorPontosCegos {
    val catalogo: List<PontoChave>

    suspend fun mapear(
        caso: Caso,
        sessao: SessaoAnalise,
    ): MapaPontosCegos
}

/** Par `(origem, referencia)` que identifica uma sequência única de revisão espaçada (B12). */
data class ChaveRevisao(
    val origem: OrigemRevisao,
    val referencia: String,
)

/** Dados do progresso guardados no aparelho. */
interface ArquivoProgresso {
    suspend fun salvarMapa(mapa: MapaPontosCegos)

    suspend fun mapas(): List<MapaPontosCegos>

    suspend fun mapaPorSessao(sessaoId: String): MapaPontosCegos? =
        mapas().firstOrNull {
            it.sessaoId ==
                sessaoId
        }

    suspend fun revisoes(): List<ItemRevisao>

    suspend fun revisaoPorId(id: String): ItemRevisao? = revisoes().firstOrNull { it.id == id }

    suspend fun revisoesPendentes(agora: Long): List<ItemRevisao> = pendentes(revisoes(), agora)

    suspend fun revisoesProximas(
        agora: Long,
        ate: Long? = null,
    ): List<ItemRevisao> = proximas(revisoes(), agora, ate)

    suspend fun revisoesSuspensas(): List<ItemRevisao> = suspensas(revisoes())

    suspend fun excluirRevisao(id: String) = salvarRevisoes(revisoes().filterNot { it.id == id })

    /** Contagem de revisões pendentes. O banco usa consulta SQLite indexada; arquivos em memória contam a lista. */
    suspend fun contarRevisoesPendentes(agora: Long): Int = revisoesPendentes(agora).size

    /** Contagem agregada de respostas de revisão. O banco usa consulta SQLite; arquivos em memória usam [retencaoDe]. */
    suspend fun retencaoRevisoes(): RetencaoRevisao = retencaoDe(revisoes())

    suspend fun salvarRevisao(item: ItemRevisao) =
        salvarRevisoes(
            revisoes().filterNot { it.id == item.id } + item,
        )

    suspend fun salvarRevisoes(itens: List<ItemRevisao>)

    /** Chaves `(origem, referencia)` já gravadas dentre [referencias]. */
    suspend fun chavesExistentes(
        origem: OrigemRevisao,
        referencias: Collection<String>,
    ): Set<ChaveRevisao> {
        if (referencias.isEmpty()) return emptySet()
        val candidatas = referencias.toSet()
        return revisoes()
            .asSequence()
            .filter { it.origem == origem && it.referencia in candidatas }
            .mapTo(HashSet()) { ChaveRevisao(it.origem, it.referencia) }
    }

    /**
     * Lê, transforma e grava um item; [transformar] devolve nulo para não gravar. O banco faz isso numa transação;
     * esta implementação padrão serve só a arquivos em memória.
     */
    suspend fun atualizarRevisao(
        id: String,
        transformar: (ItemRevisao) -> ItemRevisao?,
    ) {
        revisaoPorId(id)?.let(transformar)?.let { salvarRevisao(it) }
    }

    /**
     * Grava [mapa], se houver, e as revisões que [novas] calcula a partir das chaves já gravadas dentre
     * [referenciasCandidatas]. O banco faz tudo numa única transação; esta implementação padrão serve só a arquivos em memória.
     */
    suspend fun salvarMapaERevisoes(
        mapa: MapaPontosCegos?,
        origem: OrigemRevisao,
        referenciasCandidatas: Collection<String>,
        novas: (Set<ChaveRevisao>) -> List<ItemRevisao>,
    ) {
        mapa?.let { salvarMapa(it) }
        val itens = novas(chavesExistentes(origem, referenciasCandidatas))
        if (itens.isNotEmpty()) salvarRevisoes(itens)
    }

    suspend fun diario(): List<EntradaDiario>

    suspend fun diarioOrdenado(): List<EntradaDiario> = diario().sortedByDescending { it.criadaEm }

    suspend fun salvarEntradaDiario(entrada: EntradaDiario) =
        salvarDiario(
            diario().filterNot { it.id == entrada.id } + entrada,
        )

    suspend fun salvarDiario(entradas: List<EntradaDiario>)

    suspend fun ciclos(): List<CicloProgresso>

    suspend fun salvarCiclos(itens: List<CicloProgresso>)

    /** Trechos de tempo ativo de todas as sessões, em uma consulta. */
    suspend fun trechos(): Map<String, List<TrechoAtivo>>

    suspend fun salvarTrecho(
        sessaoId: String,
        trecho: TrechoAtivo,
    )
}

/** Retrato em lote da tela Início: carrega cada fonte uma vez, sem consultas por caso (M05). */
data class ResumoInicio(
    val casos: List<Caso> = emptyList(),
    val sessoes: List<SessaoAnalise> = emptyList(),
    val conversas: List<SessaoConversa> = emptyList(),
    val mapas: List<MapaPontosCegos> = emptyList(),
    val revisoes: List<ItemRevisao> = emptyList(),
    val metricas: MetricasD9 = MetricasD9(0, 3),
    val revisoesPendentes: Int = 0,
    val revisoesProximas: Int = 0,
    val revisoesSuspensas: Int = 0,
    val casoDoDia: Caso? = null,
)

/** Resumo consolidado para o lembrete diário: sequência e contagem semanal em uma só leitura. */
data class ResumoLembreteDiario(
    val sequencia: ResumoSequencia = ResumoSequencia(),
    val sessoesNaSemana: Int = 0,
)

/** Junta casos, sessões e progresso para Início, Progresso e Histórico. */
interface ServicoProgresso {
    suspend fun exportarMapas(): List<MapaPontosCegos> = emptyList()

    suspend fun exportarRevisoes(): List<ItemRevisao> = emptyList()

    suspend fun importarMapa(mapa: MapaPontosCegos) = Unit

    suspend fun importarRevisoes(itens: List<ItemRevisao>) = Unit

    suspend fun importarDiario(entradas: List<EntradaDiario>) = Unit

    suspend fun metricas(agora: Long = System.currentTimeMillis()): MetricasD9

    /** Conta sessões válidas na semana civil atual sem carregar tabelas usadas apenas pelo ciclo de quatro semanas. */
    suspend fun sessoesNaSemana(agora: Long = System.currentTimeMillis()): Int = metricas(agora).sessoesNaSemana

    /** Resumo leve da sequência de prática para o lembrete diário, sem carregar mapas, diário nem ciclos. */
    suspend fun resumoSequencia(agora: Long = System.currentTimeMillis()): ResumoSequencia = ResumoSequencia()

    /** Resumo consolidado para o lembrete diário: sequência e, quando necessário, sessões válidas na semana. */
    suspend fun resumoLembreteDiario(
        agora: Long = System.currentTimeMillis(),
        incluirSessoesNaSemana: Boolean = true,
    ): ResumoLembreteDiario {
        val sequencia = resumoSequencia(agora)
        val sequenciaEmRisco = sequencia.diasConsecutivos > 0 && !sequencia.praticouHoje
        val naSemana =
            if (incluirSessoesNaSemana && !sequenciaEmRisco) {
                sessoesNaSemana(agora)
            } else {
                0
            }
        return ResumoLembreteDiario(sequencia = sequencia, sessoesNaSemana = naSemana)
    }

    /** Começa o ciclo de quatro semanas por ação explícita; devolve o que já estiver em andamento. */
    suspend fun iniciarCiclo(agora: Long = System.currentTimeMillis()): CicloProgresso = throw UnsupportedOperationException("Este serviço não inicia ciclos.")

    /** Ciclos guardados que não são o de [metricas], do mais recente ao mais antigo. */
    suspend fun ciclosAnteriores(agora: Long = System.currentTimeMillis()): List<MetricasCiclo> = emptyList()

    suspend fun resumoInicio(agora: Long = System.currentTimeMillis()): ResumoInicio =
        ResumoInicio(
            mapas = exportarMapas(),
            revisoes = exportarRevisoes(),
            metricas = metricas(agora),
            revisoesPendentes = revisoesPendentes(agora).size,
            revisoesProximas = revisoesProximas(agora).size,
            revisoesSuspensas = revisoesSuspensas().size,
        )

    suspend fun revisoesPendentes(agora: Long = System.currentTimeMillis()): List<ItemRevisao>

    suspend fun revisoesProximas(
        agora: Long = System.currentTimeMillis(),
        ate: Long? = null,
    ): List<ItemRevisao> = emptyList()

    suspend fun revisoesSuspensas(): List<ItemRevisao> = emptyList()

    /** Conta revisões pendentes sem materializar nem decodificar cada item. */
    suspend fun contarRevisoesPendentes(agora: Long = System.currentTimeMillis()): Int = revisoesPendentes(agora).size

    suspend fun concluirRevisao(
        id: String,
        agora: Long = System.currentTimeMillis(),
    )

    /** Registra a resposta da revisão ativa e reagenda pelo intervalo da dificuldade (M15). */
    suspend fun responderRevisao(
        id: String,
        resposta: RespostaRevisao,
        agora: Long = System.currentTimeMillis(),
        permitirAntecipada: Boolean = false,
        estadoEsperado: EstadoEsperadoRevisao? = null,
    ) {}

    /** Adia a revisão para o início do próximo dia local sem alterar etapa ou histórico de retenção. */
    suspend fun adiarRevisaoParaAmanha(
        id: String,
        agora: Long = System.currentTimeMillis(),
    ) {}

    /** Suspende ou reativa uma revisão. Itens suspensos saem das filas de estudo até serem reativados. */
    suspend fun suspenderRevisao(
        id: String,
        suspenso: Boolean = true,
        agora: Long = System.currentTimeMillis(),
    ) {}

    /** Exclui definitivamente um item de revisão. */
    suspend fun excluirRevisao(id: String) {}

    /** Restaura o estado anterior de uma revisão após desfazer uma resposta recente. */
    suspend fun restaurarRevisao(item: ItemRevisao) {}

    /** Taxa de cada resposta sobre o histórico guardado. Revisões antigas, sem resposta, não entram. */
    suspend fun retencaoRevisoes(): RetencaoRevisao = RetencaoRevisao(0)

    suspend fun registrarDiario(
        texto: String,
        pontoId: String? = null,
        agora: Long = System.currentTimeMillis(),
    )

    suspend fun diario(): List<EntradaDiario>

    /** Depois da avaliação da análise: mapeia pontos cegos, salva e agenda revisões. */
    suspend fun aposAnalise(
        caso: Caso,
        sessao: SessaoAnalise,
    ): MapaPontosCegos

    /** Depois da avaliação da conversa: agenda revisões dos pontos fracos. */
    suspend fun aposConversa(sessao: SessaoConversa)

    suspend fun mapaDaSessao(
        sessaoId: String,
        sessaoAtualizadaEm: Long? = null,
    ): MapaPontosCegos?

    /** Guarda um trecho de tempo ativo de uma sessão (B07). Não começa ciclo. */
    suspend fun registrarTrecho(
        sessaoId: String,
        trecho: TrechoAtivo,
    ) = Unit
}
