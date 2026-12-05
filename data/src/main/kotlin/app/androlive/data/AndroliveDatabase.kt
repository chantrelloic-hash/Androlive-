package app.androlive.data

import android.content.Context
import androidx.room.AutoMigration
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase

@Database(
    entities = [HouseholdEntity::class, CreatureEntity::class, CareEventEntity::class, DailySummaryEntity::class, CodexEntity::class],
    version = 9,
    exportSchema = true,
    autoMigrations = [AutoMigration(from = 7, to = 8), AutoMigration(from = 8, to = 9)],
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
                // Les versions 1 à 6 sont des bases de test d'avant le MVP : effacées.
                // À partir de la version 7 (MVP complet), la partie est gardée : chaque nouvelle
                // version ajoute une migration (AutoMigration dans @Database, schémas dans data/schemas).
                // Sans migration, Room refuse d'ouvrir la base au lieu d'effacer la partie.
                .fallbackToDestructiveMigrationFrom(dropAllTables = true, 1, 2, 3, 4, 5, 6)
                .build()
    }
}
