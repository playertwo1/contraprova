package contraprova.dados

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase

@Database(
    entities = [
        CasoEntidade::class, SessaoEntidade::class, DocumentoEntidade::class,
        MapaEntidade::class, RevisaoEntidade::class, DiarioEntidade::class,
        CicloEntidade::class, TrechoEntidade::class, ExercicioRapidoEntidade::class,
    ],
    version = 4,
    exportSchema = false,
)
abstract class BancoContraprova : RoomDatabase() {
    abstract fun casoDao(): CasoDao

    abstract fun sessaoDao(): SessaoDao

    abstract fun documentoDao(): DocumentoDao

    abstract fun progressoDao(): ProgressoDao

    abstract fun restauracaoDao(): RestauracaoDao

    abstract fun exercicioRapidoDao(): ExercicioRapidoDao
}

private const val NOME_BANCO = "contraprova.db"

@Volatile
private var instancia: BancoContraprova? = null

/** Devolve a instância única do banco. Sem consultas na thread principal e sem migração destrutiva (a versão 1 migra por [MIGRACAO_1_2], a 2 por [MIGRACAO_2_3] e a 3 por [MIGRACAO_3_4]). */
fun abrirBanco(context: Context): BancoContraprova =
    instancia ?: synchronized(BancoContraprova::class.java) {
        instancia ?: Room
            .databaseBuilder(
                context.applicationContext,
                BancoContraprova::class.java,
                NOME_BANCO,
            ).addMigrations(MIGRACAO_1_2, MIGRACAO_2_3, MIGRACAO_3_4)
            .build()
            .also { instancia = it }
    }
