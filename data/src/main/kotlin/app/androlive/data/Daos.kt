package app.androlive.data

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update

@Dao
interface HouseholdDao {
    @Insert
    suspend fun insert(household: HouseholdEntity): Long

    /** Le foyer actif : au MVP il n'y en a qu'un. */
    @Query("SELECT * FROM household ORDER BY id DESC LIMIT 1")
    suspend fun current(): HouseholdEntity?

    @Update
    suspend fun update(household: HouseholdEntity)

    @Query("UPDATE household SET lastSeenAt = :at WHERE id = :id")
    suspend fun setLastSeenAt(id: Long, at: Long)

    @Query("DELETE FROM household")
    suspend fun deleteAll()
}

@Dao
interface CreatureDao {
    @Insert
    suspend fun insert(creature: CreatureEntity): Long

    @Query("UPDATE creature SET name = :name WHERE id = :id")
    suspend fun rename(id: Long, name: String)

    @Update
    suspend fun update(creatures: List<CreatureEntity>)

    /** Les vivants d'un foyer (le code ne suppose jamais qu'il n'y en a qu'un). */
    @Query("SELECT * FROM creature WHERE householdId = :householdId AND phase != 'DEAD' ORDER BY id")
    suspend fun living(householdId: Long): List<CreatureEntity>

    /** La dernière créature du foyer à être morte, sinon la plus récente (écran de fin quand personne n'est vivant). */
    @Query("SELECT * FROM creature WHERE householdId = :householdId ORDER BY COALESCE(diedAt, 0) DESC, id DESC LIMIT 1")
    suspend fun latest(householdId: Long): CreatureEntity?

    /** Le cimetière : toutes les créatures mortes, la plus récente d'abord. */
    @Query("SELECT * FROM creature WHERE phase = 'DEAD' ORDER BY diedAt DESC")
    suspend fun dead(): List<CreatureEntity>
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

@Dao
interface DailySummaryDao {
    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertIfAbsent(row: DailySummaryEntity)

    @Query(
        "UPDATE daily_summary SET careScore = :careScore, neglectHours = :neglectHours, counts = :counts " +
            "WHERE creatureId = :creatureId AND day = :day",
    )
    suspend fun setCare(creatureId: Long, day: String, careScore: Double, neglectHours: Double, counts: String)

    @Query(
        "UPDATE daily_summary SET visits = visits + 1, firstVisitAt = COALESCE(firstVisitAt, :at), " +
            "longestAbsenceH = MAX(longestAbsenceH, :absenceH) WHERE creatureId = :creatureId AND day = :day",
    )
    suspend fun addVisit(creatureId: Long, day: String, at: Long, absenceH: Double)

    @Query("SELECT * FROM daily_summary WHERE creatureId = :creatureId ORDER BY day DESC LIMIT :limit")
    suspend fun recent(creatureId: Long, limit: Int): List<DailySummaryEntity>
}

@Dao
interface CodexDao {
    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun discover(entry: CodexEntity)

    @Query("SELECT * FROM codex ORDER BY discoveredAt")
    suspend fun all(): List<CodexEntity>
}
