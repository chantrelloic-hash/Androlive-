package app.androlive.data

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase

@Database(
    entities = [HouseholdEntity::class, CreatureEntity::class, CareEventEntity::class, DailySummaryEntity::class, CodexEntity::class],
    version = 5,
    exportSchema = true,
)
abstract class AndroliveDatabase : RoomDatabase() {
    abstract fun householdDao(): HouseholdDao
    abstract fun creatureDao(): CreatureDao
    abstract fun careEventDao(): CareEventDao
    abstract fun dailySummaryDao(): DailySummaryDao
    abstract fun codexDao(): CodexDao

    companion object {
        fun create(context: Context): AndroliveDatabase =
            Room.databaseBuilder(context.applicationContext, AndroliveDatabase::class.java, "androlive.db")
                // Avant la sortie du MVP, un changement de schéma efface la partie de test.
                // Les migrations écrites à la main commenceront avec la première vraie partie.
                .fallbackToDestructiveMigration(dropAllTables = true)
                .build()
    }
}
