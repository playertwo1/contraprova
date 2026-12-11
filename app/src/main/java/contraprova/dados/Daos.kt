package contraprova.dados

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query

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
