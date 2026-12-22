package de.arqueirover.obranobolso.data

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
        ExclusaoDriveEntity::class,
    ],
    version = 15,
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
    abstract fun exclusaoDriveDao(): ExclusaoDriveDao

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

        val MIGRACAO_5_6 = object : Migration(5, 6) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE obras ADD COLUMN conferenciaJson TEXT NOT NULL DEFAULT '{}'")
            }
        }

        /** Colunas de rastreio do envio real e confirmação no Google Drive. */
        val MIGRACAO_6_7 = object : Migration(6, 7) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE obras ADD COLUMN drivePastaId TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE obras ADD COLUMN driveObraJsonId TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE obras ADD COLUMN sincronizadaVersao INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE fotos ADD COLUMN driveFileId TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE videos_acesso ADD COLUMN driveFileId TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE notas ADD COLUMN driveMidiaFileId TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE notas ADD COLUMN sincronizadaVersao INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE equipamentos ADD COLUMN sincronizadaVersao INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE documentos ADD COLUMN driveFileId TEXT NOT NULL DEFAULT ''")
            }
        }

        /** Registra a origem da obra (`pc` ou `android`) para exibir ícone na abertura. */
        val MIGRACAO_7_8 = object : Migration(7, 8) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE obras ADD COLUMN origem TEXT NOT NULL DEFAULT ''")
            }
        }

        /** Indica obras importadas da planilha que ainda não foram editadas nem enviadas ao Drive. */
        val MIGRACAO_8_9 = object : Migration(8, 9) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE obras ADD COLUMN soPlanilha INTEGER NOT NULL DEFAULT 0")
            }
        }

        /** Fila de exclusões pendentes para apagar pastas e arquivos definitivos também no Google Drive. */
        val MIGRACAO_9_10 = object : Migration(9, 10) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `exclusoes_drive` (`id` TEXT NOT NULL, `driveFileId` TEXT, `obraId` TEXT, `criadoEm` TEXT NOT NULL, PRIMARY KEY(`id`))"
                )
            }
        }

        /** Vínculo de foto ao equipamento, ordem das notas para reordenação e nota vinculada ao equipamento. */
        val MIGRACAO_10_11 = object : Migration(10, 11) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE fotos ADD COLUMN equipamentoId TEXT")
                db.execSQL("ALTER TABLE notas ADD COLUMN ordem INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE equipamentos ADD COLUMN notaId TEXT")
            }
        }

        /** Data em que a obra foi arquivada à mão (vem do PC); coluna nula, nada existente muda. */
        val MIGRACAO_11_12 = object : Migration(11, 12) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE obras ADD COLUMN arquivadaEm TEXT")
            }
        }

        /** Documentos ganham tipo (projeto em obra) e o equipamento a que pertencem. */
        val MIGRACAO_12_13 = object : Migration(12, 13) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE documentos ADD COLUMN tipo TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE documentos ADD COLUMN equipamentoId TEXT")
            }
        }

        /** Obra guarda o link da pasta no Drive que vem da planilha. */
        val MIGRACAO_13_14 = object : Migration(13, 14) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE obras ADD COLUMN linkPastaPlanilha TEXT NOT NULL DEFAULT ''")
            }
        }

        /** Apartamentos passam a ser obras completas, ligadas ao prédio. */
        val MIGRACAO_14_15 = object : Migration(14, 15) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE obras ADD COLUMN predioId TEXT")
                db.execSQL("ALTER TABLE obras ADD COLUMN equipamentosOcultosJson TEXT NOT NULL DEFAULT '[]'")
                db.execSQL("ALTER TABLE equipamentos ADD COLUMN substituiId TEXT")
                db.execSQL("ALTER TABLE obras ADD COLUMN medidaEm TEXT")
                db.execSQL("ALTER TABLE obras ADD COLUMN instalacao TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE obras ADD COLUMN baseDriveJson TEXT NOT NULL DEFAULT '{}'")
                db.execSQL("ALTER TABLE documentos ADD COLUMN nomeOriginal TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE notas ADD COLUMN baseJson TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE equipamentos ADD COLUMN baseJson TEXT NOT NULL DEFAULT ''")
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
                    .addMigrations(MIGRACAO_1_2, MIGRACAO_2_3, MIGRACAO_3_4, MIGRACAO_4_5, MIGRACAO_5_6, MIGRACAO_6_7, MIGRACAO_7_8, MIGRACAO_8_9, MIGRACAO_9_10, MIGRACAO_10_11, MIGRACAO_11_12, MIGRACAO_12_13, MIGRACAO_13_14, MIGRACAO_14_15)
                    .build()
                instancia = nova
                nova
            }
        }
    }
}
