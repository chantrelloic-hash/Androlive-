package app.androlive.data

import androidx.room.withTransaction
import app.androlive.sim.ActionType
import app.androlive.sim.Creature
import app.androlive.sim.DayClosed
import app.androlive.sim.Form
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
import java.time.LocalDate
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
    private val summaries = db.dailySummaryDao()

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
        if (principal != null && principal.phase != Phase.DEAD) {
            val day = simulatedDay(now).toString()
            val absenceH = since?.let { Duration.between(it, now).toMinutes() / 60.0 } ?: 0.0
            summaries.insertIfAbsent(DailySummaryEntity(creatureId = principal.id, day = day))
            summaries.addVisit(principal.id, day, now.toEpochMilli(), absenceH)
        }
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
                    form = Form.of(lineage, Form.Stage.BABY),
                    bornAt = now,
                    lastUpdate = now,
                    needs = Needs.FULL,
                    asleep = false,
                    sleepUntil = null,
                    sleepKind = null,
                    distress = 0.0,
                    dayStart = now,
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

    /** Bilans journaliers récents (écran de debug). */
    suspend fun recentSummaries(creatureId: Long, limit: Int = 7): List<DailySummaryEntity> =
        summaries.recent(creatureId, limit)

    /** Les vivants du foyer ; s'il n'y en a plus, la dernière créature (pour l'écran de fin). */
    private suspend fun load(householdId: Long): Household {
        val living = creatures.living(householdId).map { it.toSim() }
        val members = living.ifEmpty { listOfNotNull(creatures.latest(householdId)?.toSim()) }
        return Household(id = householdId, members = members.associateBy { it.role })
    }

    private suspend fun save(household: Household, events: Map<Long, List<SimEvent>>) {
        creatures.update(household.members.values.map { it.toEntity() })
        for ((creatureId, list) in events) {
            careEvents.insertAll(list.filter { it !is DayClosed }.map { it.toEntity(creatureId) })
            for (closed in list.filterIsInstance<DayClosed>()) {
                val day = closed.day.toString()
                summaries.insertIfAbsent(DailySummaryEntity(creatureId = creatureId, day = day))
                summaries.setCare(
                    creatureId, day, closed.stats.careScore, closed.stats.neglectHours, closed.stats.actions.encodeCounts(),
                )
            }
        }
    }

    /** Le jour simulé en cours : il commence à 4 h locale. */
    private fun simulatedDay(now: Instant): LocalDate =
        now.atZone(zone()).minusHours(tuning.dayCloseHour.toLong()).toLocalDate()

    private companion object {
        val EVENT_RETENTION: Duration = Duration.ofDays(30)
    }
}
