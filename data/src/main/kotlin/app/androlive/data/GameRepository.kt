package app.androlive.data

import androidx.room.withTransaction
import app.androlive.sim.ActionType
import app.androlive.sim.Creature
import app.androlive.sim.Household
import app.androlive.sim.Lineage
import app.androlive.sim.Needs
import app.androlive.sim.Phase
import app.androlive.sim.Role
import app.androlive.sim.SimEvent
import app.androlive.sim.Tuning
import app.androlive.sim.absenceJournal
import app.androlive.sim.applyAction
import app.androlive.sim.simulateHousehold
import java.time.Duration
import java.time.Instant
import java.time.ZoneId

/** Ce que le joueur voit en revenant : les lignes du journal d'absence et depuis quand. */
data class Welcome(val household: Household?, val journal: List<SimEvent>, val since: Instant?)

/**
 * Seule porte d'entrée vers l'état du jeu : lit Room, fait simuler par :sim,
 * puis écrit le nouvel état et les événements dans une seule transaction.
 * L'heure est toujours passée en paramètre : le mode debug peut la faire avancer.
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
        val result = simulateHousehold(load(household.id), now, zone(), tuning)
        save(result.household, result.events)
        careEvents.purgeBefore(now.minus(EVENT_RETENTION).toEpochMilli())
        result.household
    }

    /**
     * Retour du joueur : simule jusqu'à [now] et construit le journal d'absence
     * à partir des événements survenus depuis qu'il a quitté l'écran.
     */
    suspend fun welcome(now: Instant): Welcome = db.withTransaction {
        val household = advance(now)
        val entity = households.current()
        val since = entity?.lastSeenAt?.let(Instant::ofEpochMilli)
        val principal = household?.members?.get(Role.PRINCIPAL)
        val journal = if (since == null || principal == null) {
            emptyList()
        } else {
            absenceJournal(careEvents.since(principal.id, since.toEpochMilli()).mapNotNull { it.toSimEvent() })
        }
        Welcome(household, journal, since)
    }

    /** Le joueur quitte l'écran : le prochain journal d'absence partira de [now]. */
    suspend fun leave(now: Instant) {
        val household = households.current() ?: return
        households.setLastSeenAt(household.id, now.toEpochMilli())
    }

    /**
     * Applique une action du joueur au membre principal (la cible au choix arrive en V1).
     * Renvoie le foyer mis à jour et les événements de l'action.
     */
    suspend fun act(action: ActionType, now: Instant): Pair<Household, List<SimEvent>>? = db.withTransaction {
        val household = households.current() ?: return@withTransaction null
        val state = load(household.id)
        val target = state.members[Role.PRINCIPAL] ?: return@withTransaction null
        val result = applyAction(target, action, now, zone(), tuning)
        val updated = state.copy(members = state.members + (target.role to result.state))
        save(updated, mapOf(target.id to result.events))
        updated to result.events
    }

    /**
     * Debug : crée un foyer avec un bébé déjà éclos.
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
                    sleepKind = null,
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

    private suspend fun load(householdId: Long): Household {
        val living = creatures.living(householdId).map { it.toSim() }
        return Household(id = householdId, members = living.associateBy { it.role })
    }

    private suspend fun save(household: Household, events: Map<Long, List<SimEvent>>) {
        creatures.update(household.members.values.map { it.toEntity() })
        careEvents.insertAll(events.flatMap { (creatureId, list) -> list.map { it.toEntity(creatureId) } })
    }

    private companion object {
        val EVENT_RETENTION: Duration = Duration.ofDays(30)
    }
}
