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
        TecnicoEntity::class,
        DocumentoEntity::class,
    ],
    version = 5,
    exportSchema = false
)
abstract class AppDatabase : RoomDatabase() {
    abstract fun obraDao(): ObraDao
    abstract fun categoriaDao(): CategoriaDao
    abstract fun itemChecklistDao(): ItemChecklistDao
    abstract fun tecnicoDao(): TecnicoDao
    abstract fun documentoDao(): DocumentoDao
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

        /** Acrescenta os campos da nova retificação e os técnicos, sem tocar no que existe. */
        val MIGRACAO_3_4 = object : Migration(3, 4) {
            override fun migrate(db: SupportSQLiteDatabase) {
                for (coluna in listOf("orc", "donoDaObra", "telefoneDono", "frentes")) {
                    db.execSQL("ALTER TABLE obras ADD COLUMN $coluna TEXT NOT NULL DEFAULT ''")
                }
                db.execSQL("ALTER TABLE equipamentos ADD COLUMN instalacao TEXT NOT NULL DEFAULT ''")
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `documentos` (`id` TEXT NOT NULL, `obraId` TEXT NOT NULL, " +
                        "`caminhoLocal` TEXT NOT NULL, `sha256` TEXT NOT NULL, `bytes` INTEGER NOT NULL, " +
                        "`criadoEm` TEXT NOT NULL, `excluidoEm` TEXT, PRIMARY KEY(`id`))"
                )
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `tecnicos` (`id` TEXT NOT NULL, `nome` TEXT NOT NULL, " +
                        "`excluidoEm` TEXT, PRIMARY KEY(`id`))"
                )
            }
        }

        val MIGRACAO_4_5 = object : Migration(4, 5) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE obras ADD COLUMN cicloEm TEXT")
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
                    .addMigrations(MIGRACAO_1_2, MIGRACAO_2_3, MIGRACAO_3_4, MIGRACAO_4_5)
                    .build()
                instancia = nova
                nova
            }
        }
    }
}
