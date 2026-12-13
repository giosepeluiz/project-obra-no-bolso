package de.arqueirover.obranobolso.dados

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase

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
    ],
    version = 1,
    exportSchema = false
)
abstract class AppDatabase : RoomDatabase() {
    abstract fun obraDao(): ObraDao
    abstract fun categoriaDao(): CategoriaDao
    abstract fun filaEnvioDao(): FilaEnvioDao
    abstract fun lixeiraDao(): LixeiraDao

    companion object {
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
                    .build()
                instancia = nova
                nova
            }
        }
    }
}
