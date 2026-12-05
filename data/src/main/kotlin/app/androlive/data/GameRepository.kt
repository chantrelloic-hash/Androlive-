package app.androlive.data

import androidx.room.withTransaction
import app.androlive.sim.absenceJournal
import app.androlive.sim.ActionType
import app.androlive.sim.applyHouseholdAction
import app.androlive.sim.defaultTarget
import app.androlive.sim.layEgg
import app.androlive.sim.applyLodgerAction
import app.androlive.sim.chooseEgg as chooseEggIn
import app.androlive.sim.Creature
import app.androlive.sim.DayClosed
import app.androlive.sim.Evolved
import app.androlive.sim.Form
import app.androlive.sim.Hatched
import app.androlive.sim.Hemisphere
import app.androlive.sim.Household
import app.androlive.sim.Climate
import app.androlive.sim.Weather
import app.androlive.sim.weatherAt
import app.androlive.sim.eggOnGrave
import app.androlive.sim.reminderSent as markReminder
import app.androlive.sim.Lineage
import app.androlive.sim.Needs
import app.androlive.sim.Phase
import app.androlive.sim.Role
import app.androlive.sim.SimEvent
import app.androlive.sim.simulateHousehold
import app.androlive.sim.Tuning
import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

/**
 * Ce que le joueur voit en revenant : les lignes du journal d'absence de chaque membre
 * (le principal d'abord) et depuis quand.
 */
data class Welcome(val household: Household?, val journals: List<Pair<Creature, List<SimEvent>>>, val since: Instant?)

/**
 * Seule porte d'entrée vers l'état du jeu : lit Room, fait simuler par :sim,
 * puis écrit le nouvel état et les événements dans une seule transaction.
 * L'heure est toujours passée en paramètre : le mode debug peut la faire avancer.
 */
class GameRepository(
    private val db: AndroliveDatabase,
    private val zone: () -> ZoneId = { ZoneId.systemDefault() },
    private val tuning: Tuning = Tuning.DEFAULT,
    /** Hémisphère choisi dans les réglages : il décide des saisons. */
    private val hemisphere: () -> Hemisphere = { Hemisphere.NORTH },
) {
    private val households = db.householdDao()
    private val creatures = db.creatureDao()
    private val careEvents = db.careEventDao()
    private val summaries = db.dailySummaryDao()
    private val codex = db.codexDao()

    /**
     * Fait avancer le foyer actif jusqu'à [now] et sauvegarde le résultat.
     * Renvoie null s'il n'y a pas encore de foyer.
     */
    suspend fun advance(now: Instant): Household? = db.withTransaction {
        val household = households.current() ?: return@withTransaction null
        var result = simulateHousehold(load(household.id), now, zone(), tuning, hemisphere())
        save(result.household, result.events, result.left)
        // Œuf tardif : la simulation s'arrête à la ponte ; on enregistre l'œuf puis on reprend.
        var lays = 0
        while (lays++ < MAX_LAYS) {
            val egg = result.laid ?: break
            creatures.insert(egg.toEntity())
            result = simulateHousehold(load(household.id), now, zone(), tuning, hemisphere())
            save(result.household, result.events, result.left)
        }
        careEvents.purgeBefore(now.minus(EVENT_RETENTION).toEpochMilli())
        result.household
    }

    /**
     * Retour du joueur : simule jusqu'à [now] et construit le journal d'absence
     * à partir des événements survenus depuis qu'il a quitté l'écran.
     */
    suspend fun welcome(now: Instant): Welcome = db.withTransaction {
        if (households.current() == null) createEgg(now)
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
        val members = household?.members?.values.orEmpty().sortedBy { it.role.ordinal }
        val journals = if (since == null) {
            emptyList()
        } else {
            members.map { m -> m to absenceJournal(careEvents.since(m.id, since.toEpochMilli()).mapNotNull { it.toSimEvent() }) }
        }
        Welcome(household, journals, since)
    }

    /** Le joueur quitte l'écran : le prochain journal d'absence partira de [now]. */
    suspend fun leave(now: Instant) {
        val household = households.current() ?: return
        households.setLastSeenAt(household.id, now.toEpochMilli())
    }

    /**
     * Applique une action du joueur au membre [role] (par défaut le plus mal en point).
     * Le foyer avance d'abord jusqu'à [now]. Renvoie le foyer mis à jour et les événements de la cible.
     */
    suspend fun act(action: ActionType, now: Instant, role: Role? = null): Pair<Household, List<SimEvent>>? = db.withTransaction {
        advance(now) ?: return@withTransaction null
        val household = households.current() ?: return@withTransaction null
        val state = load(household.id)
        val target = role?.takeIf { it in state.members } ?: defaultTarget(state) ?: Role.PRINCIPAL
        val id = state.members[target]?.id ?: return@withTransaction null
        val result = applyHouseholdAction(state, target, action, now, zone(), tuning, hemisphere())
        save(result.household, result.events)
        result.household to result.events[id].orEmpty()
    }

    /**
     * Le joueur prend l'œuf posé sur la tombe (à partir du prochain 7 h après la mort) :
     * nouvelle génération dans le même foyer, avec un souvenir hérité. null si ce n'est pas encore l'heure.
     */
    suspend fun takeEggFromGrave(now: Instant): Household? = db.withTransaction {
        val household = advance(now) ?: return@withTransaction null
        val dead = household.members[Role.PRINCIPAL] ?: return@withTransaction null
        val egg = eggOnGrave(dead, now, zone(), tuning) ?: return@withTransaction null
        creatures.insert(egg.toEntity())
        advance(now)
    }

    /** Toutes les tombes, la plus récente d'abord. */
    suspend fun cemetery(): List<Creature> = creatures.dead().map { it.toSim() }

    /** Un rappel vient de partir : sans action dans les 2 h, il comptera comme ignoré (Rancunier). */
    suspend fun reminderSent(now: Instant) = db.withTransaction {
        val household = households.current() ?: return@withTransaction
        val principal = load(household.id).members[Role.PRINCIPAL] ?: return@withTransaction
        creatures.update(listOf(markReminder(principal, now).toEntity()))
    }

    /** Premier lancement (et, plus tard, après une tombe) : un foyer avec un œuf à choisir. */
    private suspend fun createEgg(now: Instant) {
        val householdId = households.insert(
            HouseholdEntity(createdAt = now.toEpochMilli(), lastSeenAt = null, weatherSeed = newWeatherSeed()),
        )
        creatures.insert(
            Creature(
                id = 0,
                householdId = householdId,
                role = Role.PRINCIPAL,
                parentIds = emptyList(),
                generation = 1,
                name = "",
                lineage = null,
                phase = Phase.EGG,
                bornAt = null,
                lastUpdate = now,
                needs = Needs.FULL,
                asleep = false,
                sleepUntil = null,
                sleepKind = null,
                distress = 0.0,
            ).toEntity(),
        )
    }

    /** Le joueur choisit un des 3 œufs : l'éclosion est prévue 30 min plus tard. */
    suspend fun chooseEgg(lineage: Lineage, now: Instant): Household? = db.withTransaction {
        val household = advance(now) ?: return@withTransaction null
        val egg = household.members[Role.PRINCIPAL] ?: return@withTransaction household
        val chosen = chooseEggIn(egg, lineage, now, tuning)
        creatures.update(listOf(chosen.toEntity()))
        household.copy(members = household.members + (egg.role to chosen))
    }

    /** Le nom donné à l'éclosion. */
    suspend fun rename(creatureId: Long, name: String) {
        creatures.rename(creatureId, name.trim())
    }

    /**
     * Debug : crée un foyer avec un bébé déjà éclos.
     * L'écran des 3 œufs et l'éclosion arrivent à l'étape 4.
     */
    suspend fun createDebugCreature(now: Instant, lineage: Lineage = Lineage.PLUMO): Long =
        db.withTransaction {
            val householdId = households.insert(
                HouseholdEntity(createdAt = now.toEpochMilli(), weatherSeed = newWeatherSeed()),
            )
            creatures.insert(
                Creature(
                    id = 0,
                    householdId = householdId,
                    role = Role.PRINCIPAL,
                    parentIds = emptyList(),
                    generation = 1,
                    name = lineage.name.lowercase().replaceFirstChar { it.uppercase() },
                    // Le nom vient de l'espèce : en debug, pas d'écran de nom.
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

    /** Le joueur s'occupe du colocataire (manger ou jouer). */
    suspend fun actOnLodger(action: ActionType, now: Instant): Household? = db.withTransaction {
        val household = advance(now) ?: return@withTransaction null
        val updated = applyLodgerAction(household, action, now, tuning)
        save(updated, emptyMap())
        updated
    }

    /** Debug : un colocataire arrive tout de suite. */
    suspend fun debugLodger(now: Instant): Household? = db.withTransaction {
        val household = advance(now) ?: return@withTransaction null
        if (household.lodger != null) return@withTransaction household
        save(household.copy(nextGuestAt = now), emptyMap())
        advance(now)
    }

    /** Debug : le principal pond un œuf tout de suite (sans attendre l'âge d'Ancien). */
    suspend fun debugLayEgg(now: Instant): Household? = db.withTransaction {
        val household = advance(now) ?: return@withTransaction null
        val parent = household.members[Role.PRINCIPAL] ?: return@withTransaction household
        if (Role.CHILD in household.members || parent.phase == Phase.EGG || parent.phase == Phase.DEAD) {
            return@withTransaction household
        }
        creatures.insert(layEgg(parent, now, tuning).toEntity())
        advance(now)
    }

    /** Debug : efface la partie (le carnet, partagé entre les vies, reste). */
    suspend fun resetAll() {
        households.deleteAll()
    }

    /** Formes découvertes (carnet d'évolution). */
    suspend fun codex(): List<CodexEntity> = codex.all()

    /** Derniers événements bruts d'une créature, du plus récent au plus ancien (écran de debug). */
    suspend fun recentEvents(creatureId: Long, limit: Int = 20): List<CareEventEntity> =
        careEvents.recent(creatureId, limit)

    /** Bilans journaliers récents (écran de debug). */
    suspend fun recentSummaries(creatureId: Long, limit: Int = 7): List<DailySummaryEntity> =
        summaries.recent(creatureId, limit)

    /** Climat du foyer (graine + hémisphère), pour la météo et les rappels. */
    fun climateOf(household: Household): Climate = Climate(household.weatherSeed, hemisphere())

    /** Météo du foyer à l'instant [now] (fenêtre météo de l'écran). */
    fun weather(household: Household, now: Instant): Weather = weatherAt(climateOf(household), now, zone(), tuning)

    /** Les vivants du foyer ; s'il n'y en a plus, la dernière créature (pour l'écran de fin). */
    private suspend fun load(householdId: Long): Household {
        val living = creatures.living(householdId).map { it.toSim() }
        val members = living.ifEmpty { listOfNotNull(creatures.latest(householdId)?.toSim()) }
        val entity = households.current()?.takeIf { it.id == householdId }
        return Household(
            id = householdId,
            members = members.associateBy { it.role },
            weatherSeed = entity?.weatherSeed ?: 0L,
            lodger = entity?.lodger(),
            nextGuestAt = entity?.nextGuestAt?.let(Instant::ofEpochMilli),
        )
    }

    private fun newWeatherSeed(): Long = java.security.SecureRandom().nextLong()

    private suspend fun save(household: Household, events: Map<Long, List<SimEvent>>, left: List<Creature> = emptyList()) {
        creatures.update((household.members.values + left).map { it.toEntity() })
        households.current()?.takeIf { it.id == household.id }?.let { e ->
            val updated = e.withLodger(household.lodger, household.nextGuestAt)
            if (updated != e) households.update(updated)
        }
        for ((creatureId, list) in events) {
            careEvents.insertAll(list.filter { it !is DayClosed }.map { it.toEntity(creatureId) })
            for (e in list) {
                val form = when (e) {
                    is Hatched -> Form.of(e.lineage, Form.Stage.BABY)
                    is Evolved -> e.to
                    else -> null
                } ?: continue
                codex.discover(CodexEntity(form.name, form.lineage.name, e.at.toEpochMilli()))
            }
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

        /** Garde-fou : au plus quelques pontes par rattrapage (une seule en pratique). */
        const val MAX_LAYS = 3
    }
}
