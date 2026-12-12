package contraprova.progresso

import contraprova.analise.SessaoAnalise
import contraprova.caso.Caso
import contraprova.conversa.SessaoConversa
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

/** Pergunta-chave ou risco do catálogo fixo; ids estáveis para contar recorrência entre casos (D6, D12). */
@Serializable data class PontoChave(val id: String, val tipo: TipoPonto, val texto: String)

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
        if (pontos.isEmpty()) esquecidos else pontos.filter { it.situacao == SituacaoPonto.ESQUECIDO }.map { it.id }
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
    @SerialName("investigado") INVESTIGADO,
    @SerialName("esquecido") ESQUECIDO,
    @SerialName("nao_aplicavel") NAO_APLICAVEL,
    @SerialName("informacao_insuficiente") INFORMACAO_INSUFICIENTE,
}

/** Item de revisão espaçada (C5.4): ponto cego do catálogo ou ponto fraco de uma conversa. */
@Serializable data class ItemRevisao(
    val id: String,
    val origem: OrigemRevisao,
    val referencia: String,
    val texto: String,
    val etapa: Int = 0,
    val proximaEm: Long,
    val concluido: Boolean = false,
)

@Serializable enum class OrigemRevisao { PONTO_CEGO, CONVERSA }

/** Registro "levei para o trabalho" (C5.5, D9). */
@Serializable data class EntradaDiario(val id: String, val texto: String, val pontoId: String? = null, val criadaEm: Long)

/** As 4 métricas da D9 na semana/mês. */
data class MetricasD9(
    val sessoesNaSemana: Int,
    val metaSemanal: Int,
    val recorrentesAtuais: List<PontoChave>,
    val recorrentesMesAnterior: Int,
    val casosComNaoTinhaPensado: Int,
    val casosComContraprova: Int,
    val entradasDiarioNoMes: Int,
)

/** Gera o mapa de pontos cegos depois da avaliação da análise. */
interface MapeadorPontosCegos {
    val catalogo: List<PontoChave>
    suspend fun mapear(caso: Caso, sessao: SessaoAnalise): MapaPontosCegos
}

/** Dados do progresso guardados no aparelho. */
interface ArquivoProgresso {
    suspend fun salvarMapa(mapa: MapaPontosCegos)
    suspend fun mapas(): List<MapaPontosCegos>
    suspend fun revisoes(): List<ItemRevisao>
    suspend fun salvarRevisoes(itens: List<ItemRevisao>)
    suspend fun diario(): List<EntradaDiario>
    suspend fun salvarDiario(entradas: List<EntradaDiario>)
}

/** Junta casos, sessões e progresso para Início, Progresso e Histórico. */
interface ServicoProgresso {
    suspend fun exportarMapas(): List<MapaPontosCegos> = emptyList()
    suspend fun exportarRevisoes(): List<ItemRevisao> = emptyList()
    suspend fun importarMapa(mapa: MapaPontosCegos) = Unit
    suspend fun importarRevisoes(itens: List<ItemRevisao>) = Unit
    suspend fun importarDiario(entradas: List<EntradaDiario>) = Unit
    suspend fun metricas(agora: Long = System.currentTimeMillis()): MetricasD9
    suspend fun revisoesPendentes(agora: Long = System.currentTimeMillis()): List<ItemRevisao>
    suspend fun concluirRevisao(id: String, agora: Long = System.currentTimeMillis())
    suspend fun registrarDiario(texto: String, pontoId: String? = null, agora: Long = System.currentTimeMillis())
    suspend fun diario(): List<EntradaDiario>
    /** Depois da avaliação da análise: mapeia pontos cegos, salva e agenda revisões. */
    suspend fun aposAnalise(caso: Caso, sessao: SessaoAnalise): MapaPontosCegos
    /** Depois da avaliação da conversa: agenda revisões dos pontos fracos. */
    suspend fun aposConversa(sessao: SessaoConversa)
    suspend fun mapaDaSessao(sessaoId: String, sessaoAtualizadaEm: Long? = null): MapaPontosCegos?
}
