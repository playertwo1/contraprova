package contraprova.dados

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction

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

    @Query("SELECT * FROM sessao WHERE casoId = :casoId AND modo = :modo ORDER BY criadaEm DESC, id")
    suspend fun doCaso(casoId: String, modo: String): List<SessaoEntidade>

    @Query("DELETE FROM sessao WHERE id = :id")
    suspend fun excluir(id: String)
}

@Dao
interface DocumentoDao {
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun salvar(documento: DocumentoEntidade)

    @Query("SELECT * FROM documento WHERE chave = :chave")
    suspend fun buscar(chave: String): DocumentoEntidade?
}

/** Registros individuais do progresso. Só inserem ou substituem por chave; nunca apagam registros ilegíveis. */
@Dao
interface ProgressoDao {
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun salvarMapas(itens: List<MapaEntidade>)

    @Query("SELECT * FROM progresso_mapa")
    suspend fun mapas(): List<MapaEntidade>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun salvarRevisoes(itens: List<RevisaoEntidade>)

    @Query("SELECT * FROM progresso_revisao")
    suspend fun revisoes(): List<RevisaoEntidade>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun salvarDiario(itens: List<DiarioEntidade>)

    @Query("SELECT * FROM progresso_diario")
    suspend fun diario(): List<DiarioEntidade>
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
    abstract suspend fun inserirDocumento(documento: DocumentoEntidade)

    /** [aposEtapa] recebe o nome de cada etapa concluída; serve para injetar falhas em testes. */
    @Transaction
    open suspend fun restaurar(
        casos: List<CasoEntidade>,
        sessoes: List<SessaoEntidade>,
        mapas: List<MapaEntidade>,
        revisoes: List<RevisaoEntidade>,
        diario: List<DiarioEntidade>,
        configuracao: DocumentoEntidade,
        aposEtapa: (String) -> Unit,
    ) {
        inserirCasos(casos); aposEtapa("casos")
        inserirSessoes(sessoes); aposEtapa("sessoes")
        inserirMapas(mapas); aposEtapa("mapas")
        inserirRevisoes(revisoes); aposEtapa("revisoes")
        inserirDiario(diario); aposEtapa("diario")
        inserirDocumento(configuracao); aposEtapa("configuracao")
    }
}
