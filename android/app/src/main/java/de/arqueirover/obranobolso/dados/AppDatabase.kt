package de.arqueirover.obranobolso.dados

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

@Database(
    entities = [
        ObraEntity::class,
        FotoEntity::class,
        VideoAcessoEntity::class,
        NotaEntity::class,
        CategoriaEquipamentoEntity::class,
        EquipamentoEntity::class,
        ApartamentoEntity::class,
        FilaEnvioEntity::class,
        ItemLixeiraEntity::class,
        ItemChecklistEntity::class,
    ],
    version = 3,
    exportSchema = false
)
abstract class AppDatabase : RoomDatabase() {
    abstract fun obraDao(): ObraDao
    abstract fun categoriaDao(): CategoriaDao
    abstract fun itemChecklistDao(): ItemChecklistDao
    abstract fun filaEnvioDao(): FilaEnvioDao
    abstract fun lixeiraDao(): LixeiraDao

    companion object {
        /** Acrescenta o checklist sem tocar nos dados já gravados. */
        val MIGRACAO_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE obras ADD COLUMN itensJson TEXT NOT NULL DEFAULT '{}'")
                db.execSQL("ALTER TABLE notas ADD COLUMN midiaCaminho TEXT")
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `itens_checklist` (`id` TEXT NOT NULL, `rotulo` TEXT NOT NULL, " +
                        "`grupo` TEXT NOT NULL, `tipo` TEXT NOT NULL, `padraoFabrica` INTEGER NOT NULL, " +
                        "`ordem` INTEGER NOT NULL, `excluidoEm` TEXT, PRIMARY KEY(`id`))"
                )
            }
        }

        /** Acrescenta o texto sobre as fotos. */
        val MIGRACAO_2_3 = object : Migration(2, 3) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE fotos ADD COLUMN legendaJson TEXT NOT NULL DEFAULT ''")
            }
        }

        @Volatile
        private var instancia: AppDatabase? = null

        fun obter(context: Context): AppDatabase {
            return instancia ?: synchronized(this) {
                val nova = Room.databaseBuilder(
                    context.applicationContext,
                    AppDatabase::class.java,
                    "obra_no_bolso.db"
                )
                    .setJournalMode(JournalMode.WRITE_AHEAD_LOGGING)
                    .addMigrations(MIGRACAO_1_2, MIGRACAO_2_3)
                    .build()
                instancia = nova
                nova
            }
        }
    }
}
