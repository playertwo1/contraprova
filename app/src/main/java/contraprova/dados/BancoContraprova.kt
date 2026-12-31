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
    version = 7,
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

/** Devolve a instância única do banco. Sem consultas na thread principal e sem migração destrutiva (as versões 1 a 6 migram por [MIGRACAO_1_2], [MIGRACAO_2_3], [MIGRACAO_3_4], [MIGRACAO_4_5], [MIGRACAO_5_6] e [MIGRACAO_6_7]). */
fun abrirBanco(context: Context): BancoContraprova =
    instancia ?: synchronized(BancoContraprova::class.java) {
        instancia ?: Room
            .databaseBuilder(
                context.applicationContext,
                BancoContraprova::class.java,
                NOME_BANCO,
            ).addMigrations(MIGRACAO_1_2, MIGRACAO_2_3, MIGRACAO_3_4, MIGRACAO_4_5, MIGRACAO_5_6, MIGRACAO_6_7)
            .build()
            .also { instancia = it }
    }
