package app.androlive.data

import androidx.room.withTransaction
import app.androlive.sim.Creature
import app.androlive.sim.Household
import app.androlive.sim.Lineage
import app.androlive.sim.Needs
import app.androlive.sim.Phase
import app.androlive.sim.Role
import app.androlive.sim.Tuning
import app.androlive.sim.simulateHousehold
import java.time.Duration
import java.time.Instant
import java.time.ZoneId

/**
 * Seule porte d'entrée vers l'état du jeu : lit Room, fait simuler par :sim,
 * puis écrit le nouvel état et les événements dans une seule transaction.
 */
class GameRepository(
    private val db: AndroliveDatabase,
    private val zone: () -> ZoneId = { ZoneId.systemDefault() },
    private val tuning: Tuning = Tuning.DEFAULT,
) {
    private val households = db.householdDao()
    private val creatures = db.creatureDao()
    private val careEvents = db.careEventDao()

    /**
     * Fait avancer le foyer actif jusqu'à [now] et sauvegarde le résultat.
     * Renvoie null s'il n'y a pas encore de foyer.
     */
    suspend fun advance(now: Instant): Household? = db.withTransaction {
        val household = households.current() ?: return@withTransaction null
        val living = creatures.living(household.id).map { it.toSim() }
        val state = Household(id = household.id, members = living.associateBy { it.role })

        val result = simulateHousehold(state, now, zone(), tuning)

        creatures.update(result.household.members.values.map { it.toEntity() })
        careEvents.insertAll(
            result.events.flatMap { (creatureId, events) -> events.map { it.toEntity(creatureId) } },
        )
        careEvents.purgeBefore(now.minus(EVENT_RETENTION).toEpochMilli())
        result.household
    }

    /**
     * Debug (étape 1) : crée un foyer avec un bébé déjà éclos.
     * L'écran des 3 œufs et l'éclosion arrivent à l'étape 4.
     */
    suspend fun createDebugCreature(now: Instant, lineage: Lineage = Lineage.PLUMO): Long =
        db.withTransaction {
            val householdId = households.insert(HouseholdEntity(createdAt = now.toEpochMilli()))
            creatures.insert(
                Creature(
                    id = 0,
                    householdId = householdId,
                    role = Role.PRINCIPAL,
                    parentIds = emptyList(),
                    generation = 1,
                    name = lineage.name.lowercase().replaceFirstChar { it.uppercase() },
                    lineage = lineage,
                    phase = Phase.BABY,
                    bornAt = now,
                    lastUpdate = now,
                    needs = Needs.FULL,
                    asleep = false,
                    sleepUntil = null,
                    distress = 0.0,
                ).toEntity(),
            )
        }

    /** Debug : efface tout. */
    suspend fun resetAll() {
        households.deleteAll()
    }

    /** Derniers événements bruts d'une créature, du plus récent au plus ancien (écran de debug). */
    suspend fun recentEvents(creatureId: Long, limit: Int = 20): List<CareEventEntity> =
        careEvents.recent(creatureId, limit)

    private companion object {
        val EVENT_RETENTION: Duration = Duration.ofDays(30)
    }
}
