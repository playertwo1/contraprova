package contraprova.dados

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import kotlinx.coroutines.flow.Flow

// Todas as funções são suspend: o Room executa fora da thread principal.

@Dao
interface CasoDao {
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun salvar(caso: CasoEntidade)

    @Query("SELECT * FROM caso WHERE id = :id")
    suspend fun buscar(id: String): CasoEntidade?

    @Query("SELECT * FROM caso ORDER BY criadoEm DESC, id")
    suspend fun listar(): List<CasoEntidade>

    @Query("DELETE FROM caso WHERE id = :id")
    suspend fun excluir(id: String)
}

@Dao
interface SessaoDao {
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun salvar(sessao: SessaoEntidade)

    @Query("SELECT * FROM sessao WHERE id = :id")
    suspend fun buscar(id: String): SessaoEntidade?

    @Query("SELECT * FROM sessao ORDER BY criadaEm DESC, id")
    suspend fun listar(): List<SessaoEntidade>

    @Query("SELECT * FROM sessao WHERE modo = :modo ORDER BY criadaEm DESC, id")
    suspend fun listarPorModo(modo: String): List<SessaoEntidade>

    @Query(
        "SELECT * FROM sessao WHERE casoId = :casoId AND modo = :modo ORDER BY criadaEm DESC, id",
    )
    suspend fun doCaso(
        casoId: String,
        modo: String,
    ): List<SessaoEntidade>

    @Query("DELETE FROM sessao WHERE id = :id")
    suspend fun excluir(id: String)
}

@Dao
interface DocumentoDao {
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun salvar(documento: DocumentoEntidade)

    @Query("SELECT * FROM documento WHERE chave = :chave")
    suspend fun buscar(chave: String): DocumentoEntidade?

    @Query("SELECT * FROM documento WHERE substr(chave, 1, length(:prefixo)) = :prefixo ORDER BY chave")
    suspend fun comPrefixo(prefixo: String): List<DocumentoEntidade>

    @Query("SELECT * FROM documento WHERE chave = :chave")
    fun observar(chave: String): Flow<DocumentoEntidade?>
}

/** Totais de respostas agregados no SQLite sem decodificar o JSON de cada revisão. */
data class ContagemRetencao(
    val naoLembrei: Int,
    val parcial: Int,
    val acertei: Int,
    val facil: Int,
)

/** Par `(origem, referencia)` retornado pela consulta indexada de deduplicação de revisões. */
data class ChaveRevisaoEntidade(
    val origem: String,
    val referencia: String,
)

/** Registros individuais do progresso. Só inserem ou substituem por chave; nunca apagam registros ilegíveis. */
@Dao
interface ProgressoDao {
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun salvarMapas(itens: List<MapaEntidade>)

    @Query("SELECT * FROM progresso_mapa")
    suspend fun mapas(): List<MapaEntidade>

    @Query("SELECT * FROM progresso_mapa WHERE sessaoId = :sessaoId LIMIT 1")
    suspend fun mapaPorSessao(sessaoId: String): MapaEntidade?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun salvarRevisao(item: RevisaoEntidade)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun salvarRevisoes(itens: List<RevisaoEntidade>)

    @Query("SELECT * FROM progresso_revisao")
    suspend fun revisoes(): List<RevisaoEntidade>

    @Query("SELECT * FROM progresso_revisao WHERE id = :id LIMIT 1")
    suspend fun revisaoPorId(id: String): RevisaoEntidade?

    @Query(
        "SELECT * FROM progresso_revisao WHERE concluido = 0 AND suspenso = 0 AND proximaEm <= :agora ORDER BY proximaEm ASC",
    )
    suspend fun revisoesPendentes(agora: Long): List<RevisaoEntidade>

    @Query(
        "SELECT * FROM progresso_revisao WHERE concluido = 0 AND suspenso = 0 AND proximaEm > :agora AND (:ate IS NULL OR proximaEm <= :ate) ORDER BY proximaEm ASC",
    )
    suspend fun revisoesProximas(
        agora: Long,
        ate: Long? = null,
    ): List<RevisaoEntidade>

    @Query(
        "SELECT * FROM progresso_revisao WHERE concluido = 0 AND suspenso = 1 ORDER BY proximaEm ASC",
    )
    suspend fun revisoesSuspensas(): List<RevisaoEntidade>

    @Query("DELETE FROM progresso_revisao WHERE id = :id")
    suspend fun excluirRevisao(id: String)

    /** Conta revisões pendentes usando o índice `(concluido, suspenso, proximaEm)`, sem ordenar nem decodificar `dados`. */
    @Query(
        "SELECT COUNT(*) FROM progresso_revisao WHERE concluido = 0 AND suspenso = 0 AND proximaEm <= :agora",
    )
    suspend fun contarRevisoesPendentes(agora: Long): Int

    /** Soma as contagens de respostas diretamente nas colunas SQLite, sem ler nem decodificar `dados`. */
    @Query(
        "SELECT COALESCE(SUM(naoLembrei), 0) AS naoLembrei, " + "COALESCE(SUM(parcial), 0) AS parcial, " +
            "COALESCE(SUM(acertei), 0) AS acertei, " + "COALESCE(SUM(facil), 0) AS facil " + "FROM progresso_revisao",
    )
    suspend fun retencaoRevisoes(): ContagemRetencao

    /** Busca apenas os pares `(origem, referencia)` já gravados para as candidatas usando o índice composto. */
    @Query(
        "SELECT origem, referencia FROM progresso_revisao WHERE origem = :origem AND referencia IN (:referencias)",
    )
    suspend fun chavesExistentes(
        origem: String,
        referencias: List<String>,
    ): List<ChaveRevisaoEntidade>

    /** Lê, transforma e grava uma linha na mesma transação; [transformar] devolve nulo para não gravar. */
    @Transaction
    suspend fun atualizarRevisao(
        id: String,
        transformar: (RevisaoEntidade) -> RevisaoEntidade?,
    ) {
        revisaoPorId(id)?.let(transformar)?.let { salvarRevisao(it) }
    }

    /**
     * Grava o mapa e a agenda juntos: [novas] recebe apenas os pares `(origem, referencia)` já gravados dentre
     * [referenciasCandidatas], consultados dentro da transação pelo índice composto.
     * [aposEtapa] recebe o nome de cada etapa concluída; serve para injetar falhas em testes.
     */
    @Transaction
    suspend fun salvarMapaERevisoes(
        mapa: MapaEntidade?,
        origem: String,
        referenciasCandidatas: List<String>,
        novas: (Set<ChaveRevisaoEntidade>) -> List<RevisaoEntidade>,
        aposEtapa: (String) -> Unit,
    ) {
        mapa?.let { salvarMapas(listOf(it)) }
        aposEtapa("mapa")
        val existentes =
            if (referenciasCandidatas.isEmpty()) {
                emptySet()
            } else {
                referenciasCandidatas
                    .distinct()
                    .chunked(500)
                    .flatMapTo(HashSet()) { bloco -> chavesExistentes(origem, bloco) }
            }
        val itens = novas(existentes)
        if (itens.isNotEmpty()) salvarRevisoes(itens)
        aposEtapa("revisoes")
    }

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun salvarEntradaDiario(item: DiarioEntidade)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun salvarDiario(itens: List<DiarioEntidade>)

    @Query("SELECT * FROM progresso_diario")
    suspend fun diario(): List<DiarioEntidade>

    @Query("SELECT * FROM progresso_diario ORDER BY criadaEm DESC")
    suspend fun diarioOrdenado(): List<DiarioEntidade>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun salvarCiclos(itens: List<CicloEntidade>)

    @Query("SELECT * FROM progresso_ciclo ORDER BY inicioMs")
    suspend fun ciclos(): List<CicloEntidade>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun salvarTrechos(itens: List<TrechoEntidade>)

    /** Todos os trechos em uma consulta, agrupados depois por sessão: evita uma consulta por sessão. */
    @Query("SELECT * FROM progresso_trecho ORDER BY sessaoId, inicioMs")
    suspend fun trechos(): List<TrechoEntidade>
}

/** Exercícios rápidos: só insere por id, sem sobrescrever o que já está no banco. */
@Dao
abstract class ExercicioRapidoDao {
    @Query("SELECT * FROM exercicio_rapido ORDER BY respondidoEm, id")
    abstract suspend fun listar(): List<ExercicioRapidoEntidade>

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    abstract suspend fun inserirSeAusente(item: ExercicioRapidoEntidade)

    /** Cópia do arquivo antigo: tudo ou nada. [aposItem] serve para injetar interrupções em testes. */
    @Transaction
    open suspend fun copiar(
        itens: List<ExercicioRapidoEntidade>,
        aposItem: () -> Unit,
    ) {
        itens.forEach {
            inserirSeAusente(it)
            aposItem()
        }
    }
}

/**
 * Restauração de backup: grava casos, sessões, progresso e configuração numa única transação.
 * Qualquer exceção desfaz tudo e o banco fica como estava.
 */
@Dao
abstract class RestauracaoDao {
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    abstract suspend fun inserirCasos(itens: List<CasoEntidade>)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    abstract suspend fun inserirSessoes(itens: List<SessaoEntidade>)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    abstract suspend fun inserirMapas(itens: List<MapaEntidade>)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    abstract suspend fun inserirRevisoes(itens: List<RevisaoEntidade>)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    abstract suspend fun inserirDiario(itens: List<DiarioEntidade>)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    abstract suspend fun inserirCiclos(itens: List<CicloEntidade>)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    abstract suspend fun inserirTrechos(itens: List<TrechoEntidade>)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    abstract suspend fun inserirDocumentos(documentos: List<DocumentoEntidade>)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    abstract suspend fun inserirExercicios(itens: List<ExercicioRapidoEntidade>)

    /** [aposEtapa] recebe o nome de cada etapa concluída; serve para injetar falhas em testes. */
    @Transaction
    open suspend fun restaurar(
        casos: List<CasoEntidade>,
        sessoes: List<SessaoEntidade>,
        mapas: List<MapaEntidade>,
        revisoes: List<RevisaoEntidade>,
        diario: List<DiarioEntidade>,
        ciclos: List<CicloEntidade>,
        trechos: List<TrechoEntidade>,
        exercicios: List<ExercicioRapidoEntidade>,
        documentos: List<DocumentoEntidade>,
        aposEtapa: (String) -> Unit,
    ) {
        inserirCasos(casos)
        aposEtapa("casos")
        inserirSessoes(sessoes)
        aposEtapa("sessoes")
        inserirMapas(mapas)
        aposEtapa("mapas")
        inserirRevisoes(revisoes)
        aposEtapa("revisoes")
        inserirDiario(diario)
        aposEtapa("diario")
        inserirCiclos(ciclos)
        aposEtapa("ciclos")
        inserirTrechos(trechos)
        aposEtapa("trechos")
        inserirExercicios(exercicios)
        aposEtapa("exercicios")
        inserirDocumentos(documentos)
        aposEtapa("configuracao")
    }
}
