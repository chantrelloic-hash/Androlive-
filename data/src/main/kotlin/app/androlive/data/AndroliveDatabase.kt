package app.androlive.data

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase

@Database(
    entities = [HouseholdEntity::class, CreatureEntity::class, CareEventEntity::class],
    version = 1,
    exportSchema = true,
)
abstract class AndroliveDatabase : RoomDatabase() {
    abstract fun householdDao(): HouseholdDao
    abstract fun creatureDao(): CreatureDao
    abstract fun careEventDao(): CareEventDao

    companion object {
        fun create(context: Context): AndroliveDatabase =
            Room.databaseBuilder(context.applicationContext, AndroliveDatabase::class.java, "androlive.db")
                .build()
    }
}
