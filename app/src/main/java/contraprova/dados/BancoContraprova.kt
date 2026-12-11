package contraprova.dados

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase

@Database(
    entities = [CasoEntidade::class, SessaoEntidade::class, DocumentoEntidade::class],
    version = 1,
    exportSchema = false,
)
abstract class BancoContraprova : RoomDatabase() {
    abstract fun casoDao(): CasoDao
    abstract fun sessaoDao(): SessaoDao
    abstract fun documentoDao(): DocumentoDao
}

private const val NOME_BANCO = "contraprova.db"

@Volatile
private var instancia: BancoContraprova? = null

/** Devolve a instância única do banco. Sem consultas na thread principal e sem migração destrutiva. */
fun abrirBanco(context: Context): BancoContraprova =
    instancia ?: synchronized(BancoContraprova::class.java) {
        instancia ?: Room.databaseBuilder(
            context.applicationContext,
            BancoContraprova::class.java,
            NOME_BANCO,
        ).build().also { instancia = it }
    }
