package app.androlive.data

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.Query
import androidx.room.Update

@Dao
interface HouseholdDao {
    @Insert
    suspend fun insert(household: HouseholdEntity): Long

    /** Le foyer actif : au MVP il n'y en a qu'un. */
    @Query("SELECT * FROM household ORDER BY id DESC LIMIT 1")
    suspend fun current(): HouseholdEntity?

    @Query("UPDATE household SET lastSeenAt = :at WHERE id = :id")
    suspend fun setLastSeenAt(id: Long, at: Long)

    @Query("DELETE FROM household")
    suspend fun deleteAll()
}

@Dao
interface CreatureDao {
    @Insert
    suspend fun insert(creature: CreatureEntity): Long

    @Update
    suspend fun update(creatures: List<CreatureEntity>)

    /** Les vivants d'un foyer (le code ne suppose jamais qu'il n'y en a qu'un). */
    @Query("SELECT * FROM creature WHERE householdId = :householdId AND phase != 'DEAD' ORDER BY id")
    suspend fun living(householdId: Long): List<CreatureEntity>
}

@Dao
interface CareEventDao {
    @Insert
    suspend fun insertAll(events: List<CareEventEntity>)

    @Query("SELECT * FROM care_event WHERE creatureId = :creatureId ORDER BY at DESC, id DESC LIMIT :limit")
    suspend fun recent(creatureId: Long, limit: Int): List<CareEventEntity>

    @Query("SELECT * FROM care_event WHERE creatureId = :creatureId AND at > :after ORDER BY at, id")
    suspend fun since(creatureId: Long, after: Long): List<CareEventEntity>

    @Query("DELETE FROM care_event WHERE at < :before")
    suspend fun purgeBefore(before: Long)
}
