package app.androlive.data

import app.androlive.sim.ActionApplied
import app.androlive.sim.ActionRecord
import app.androlive.sim.ActionRefused
import app.androlive.sim.ActionType
import app.androlive.sim.BecameElder
import app.androlive.sim.EggLaid
import app.androlive.sim.Lodger
import app.androlive.sim.LodgerArrived
import app.androlive.sim.LodgerChased
import app.androlive.sim.LodgerKind
import app.androlive.sim.LodgerLeft
import app.androlive.sim.FoodStolen
import app.androlive.sim.ParentDeparted
import app.androlive.sim.CareStats
import app.androlive.sim.Creature
import app.androlive.sim.DayClosed
import app.androlive.sim.DeathCause
import app.androlive.sim.Died
import app.androlive.sim.DistressFading
import app.androlive.sim.DistressWill
import app.androlive.sim.Evolved
import app.androlive.sim.FellAsleepAlone
import app.androlive.sim.Form
import app.androlive.sim.Hatched
import app.androlive.sim.Illness
import app.androlive.sim.IllnessCured
import app.androlive.sim.IllnessStarted
import app.androlive.sim.Lineage
import app.androlive.sim.Need
import app.androlive.sim.Needs
import app.androlive.sim.Phase
import app.androlive.sim.RefusalReason
import app.androlive.sim.Role
import app.androlive.sim.SimEvent
import app.androlive.sim.SleepKind
import app.androlive.sim.Tier
import app.androlive.sim.TierCrossed
import app.androlive.sim.Oddity
import app.androlive.sim.NewEggAvailable
import app.androlive.sim.Souvenir
import java.time.Duration
import app.androlive.sim.ActiveTrait
import app.androlive.sim.Habit
import app.androlive.sim.ScarFormed
import app.androlive.sim.Trait
import app.androlive.sim.TraitGained
import app.androlive.sim.TraitLost
import app.androlive.sim.WakeReason
import app.androlive.sim.WeatherOddity
import app.androlive.sim.WokeUp
import java.time.Instant

internal fun CreatureEntity.toSim(): Creature = Creature(
    id = id,
    householdId = householdId,
    role = Role.valueOf(role),
    parentIds = listOfNotNull(parentAId, parentBId),
    generation = generation,
    name = name,
    lineage = lineage?.let(Lineage::valueOf),
    phase = Phase.valueOf(phase),
    form = form?.let(Form::valueOf),
    hatchAt = hatchAt?.let(Instant::ofEpochMilli),
    bornAt = bornAt?.let(Instant::ofEpochMilli),
    lastUpdate = Instant.ofEpochMilli(lastUpdate),
    needs = Needs(hunger = hunger, clean = clean, mood = mood, energy = energy),
    asleep = asleep,
    sleepUntil = sleepUntil?.let(Instant::ofEpochMilli),
    sleepKind = sleepKind?.let(SleepKind::valueOf),
    distress = distress,
    recentActions = recentActions.split(';').filter { it.isNotBlank() }.map {
        val (type, at) = it.split('@')
        ActionRecord(ActionType.valueOf(type), Instant.ofEpochMilli(at.toLong()))
    },
    emptySince = emptySince.decodeInstants<Need>(),
    illnesses = illnesses.decodeInstants<Illness>(),
    cureProgress = cureProgress.decodeCounts<Illness>(),
    selfCureAt = selfCureAt.decodeInstants<Illness>(),
    coolSince = coolSince?.let(Instant::ofEpochMilli),
    traits = traits.decodeInstants<Trait>().map { (trait, since) -> ActiveTrait(trait, since) }.sortedBy { it.since },
    scar = scar?.let(Trait::valueOf),
    recentDays = recentDays.decodeDays(),
    lastActionAt = lastActionAt?.let(Instant::ofEpochMilli),
    pendingReminderAt = pendingReminderAt?.let(Instant::ofEpochMilli),
    ignoredReminders = ignoredReminders,
    reachedWill = reachedWill,
    lifeStats = lifeStats.toSim(),
    longestAbsence = Duration.ofMinutes(longestAbsenceMin),
    heirloom = heirloom?.let(Souvenir::valueOf),
    familyTrait = familyTrait?.let(Trait::valueOf),
    lodgersFed = lodgersFed,
    lodgersIgnored = lodgersIgnored,
    phaseStats = phaseStats.toSim(),
    dayStats = dayStats.toSim(),
    dayStart = dayStart?.let(Instant::ofEpochMilli),
    elderDeathAt = elderDeathAt?.let(Instant::ofEpochMilli),
    diedAt = diedAt?.let(Instant::ofEpochMilli),
    deathCause = deathCause?.let(DeathCause::valueOf),
)

internal fun Creature.toEntity(): CreatureEntity = CreatureEntity(
    id = id,
    householdId = householdId,
    role = role.name,
    parentAId = parentIds.getOrNull(0),
    parentBId = parentIds.getOrNull(1),
    generation = generation,
    name = name,
    lineage = lineage?.name,
    phase = phase.name,
    form = form?.name,
    hatchAt = hatchAt?.toEpochMilli(),
    bornAt = bornAt?.toEpochMilli(),
    lastUpdate = lastUpdate.toEpochMilli(),
    hunger = needs.hunger,
    clean = needs.clean,
    mood = needs.mood,
    energy = needs.energy,
    asleep = asleep,
    sleepUntil = sleepUntil?.toEpochMilli(),
    sleepKind = sleepKind?.name,
    distress = distress,
    recentActions = recentActions.joinToString(";") { "${it.type.name}@${it.at.toEpochMilli()}" },
    emptySince = emptySince.encodeInstants(),
    illnesses = illnesses.encodeInstants(),
    cureProgress = cureProgress.encodeCounts(),
    selfCureAt = selfCureAt.encodeInstants(),
    coolSince = coolSince?.toEpochMilli(),
    traits = traits.associate { it.trait to it.since }.encodeInstants(),
    scar = scar?.name,
    recentDays = recentDays.encodeDays(),
    lastActionAt = lastActionAt?.toEpochMilli(),
    pendingReminderAt = pendingReminderAt?.toEpochMilli(),
    ignoredReminders = ignoredReminders,
    reachedWill = reachedWill,
    lifeStats = lifeStats.toColumns(),
    longestAbsenceMin = longestAbsence.toMinutes(),
    heirloom = heirloom?.name,
    familyTrait = familyTrait?.name,
    lodgersFed = lodgersFed,
    lodgersIgnored = lodgersIgnored,
    phaseStats = phaseStats.toColumns(),
    dayStats = dayStats.toColumns(),
    dayStart = dayStart?.toEpochMilli(),
    elderDeathAt = elderDeathAt?.toEpochMilli(),
    diedAt = diedAt?.toEpochMilli(),
    deathCause = deathCause?.name,
)

private fun StatsColumns.toSim() =
    CareStats(careIntegral, hours, neglectHours, actions.decodeCounts<ActionType>(), habits.decodeCounts<Habit>())

private fun CareStats.toColumns() = StatsColumns(careIntegral, hours, neglectHours, actions.encodeCounts(), habits.encodeCounts())

// Les événements deviennent des lignes de care_event et inversement (pour le journal d'absence).
// Le JSON est écrit et lu à la main : les valeurs sont des noms d'énumération, sans caractère à échapper.

internal fun SimEvent.toEntity(creatureId: Long): CareEventEntity {
    val (type, payload) = when (this) {
        is TierCrossed -> "TIER_CROSSED" to mapOf("need" to need.name, "from" to from.name, "to" to to.name)
        is FellAsleepAlone -> "FELL_ASLEEP" to emptyMap()
        is WokeUp -> "WOKE_UP" to mapOf("reason" to reason.name)
        is ActionApplied -> "ACTION" to mapOf("action" to action.name)
        is ActionRefused -> "ACTION_REFUSED" to mapOf("action" to action.name, "reason" to reason.name)
        is Hatched -> "HATCHED" to mapOf("lineage" to lineage.name)
        is Evolved -> "EVOLVED" to listOfNotNull(
            from?.let { "from" to it.name }, to?.let { "to" to it.name }, "phase" to phase.name,
        ).toMap()
        is BecameElder -> "BECAME_ELDER" to mapOf("score" to adultScore.toString())
        is EggLaid -> "EGG_LAID" to emptyMap()
        is ParentDeparted -> "PARENT_DEPARTED" to emptyMap()
        is FoodStolen -> "FOOD_STOLEN" to emptyMap()
        is LodgerArrived -> "LODGER_ARRIVED" to mapOf("kind" to kind.name)
        is LodgerLeft -> "LODGER_LEFT" to mapOf("kind" to kind.name, "happy" to happy.toString())
        is LodgerChased -> "LODGER_CHASED" to mapOf("kind" to kind.name)
        is Died -> "DIED" to mapOf("cause" to cause.name)
        is NewEggAvailable -> "NEW_EGG" to emptyMap()
        is IllnessStarted -> "ILLNESS_STARTED" to mapOf("illness" to illness.name)
        is IllnessCured -> "ILLNESS_CURED" to mapOf("illness" to illness.name)
        is DistressFading -> "DISTRESS_24" to emptyMap()
        is DistressWill -> "DISTRESS_48" to emptyMap()
        is WeatherOddity -> "WEATHER_ODDITY" to mapOf("oddity" to oddity.name)
        is TraitGained -> "TRAIT_GAINED" to listOfNotNull("trait" to trait.name, replaced?.let { "replaced" to it.name }).toMap()
        is TraitLost -> "TRAIT_LOST" to mapOf("trait" to trait.name)
        is ScarFormed -> "SCAR_FORMED" to mapOf("trait" to trait.name)
        // Le bilan du jour va dans daily_summary, pas dans le journal brut.
        is DayClosed -> "DAY_CLOSED" to mapOf("day" to day.toString())
    }
    return CareEventEntity(
        creatureId = creatureId,
        at = at.toEpochMilli(),
        type = type,
        payloadJson = payload.entries.joinToString(",", "{", "}") { (k, v) -> "\"$k\":\"$v\"" },
    )
}

private val FIELD = Regex(""""(\w+)":"([\w-]+)"""")

/** null si le type est inconnu (ligne écrite par une version future ou supprimée). */
internal fun CareEventEntity.toSimEvent(): SimEvent? {
    val p = FIELD.findAll(payloadJson).associate { it.groupValues[1] to it.groupValues[2] }
    val at = Instant.ofEpochMilli(at)
    return runCatching {
        when (type) {
            "TIER_CROSSED" -> TierCrossed(
                at, Need.valueOf(p.getValue("need")), Tier.valueOf(p.getValue("from")), Tier.valueOf(p.getValue("to")),
            )
            "FELL_ASLEEP" -> FellAsleepAlone(at)
            "WOKE_UP" -> WokeUp(at, WakeReason.valueOf(p.getValue("reason")))
            "ACTION" -> ActionApplied(at, ActionType.valueOf(p.getValue("action")))
            "ACTION_REFUSED" -> ActionRefused(
                at, ActionType.valueOf(p.getValue("action")), RefusalReason.valueOf(p.getValue("reason")),
            )
            "HATCHED" -> Hatched(at, Lineage.valueOf(p.getValue("lineage")))
            "EVOLVED" -> Evolved(
                at, p["from"]?.let(Form::valueOf), p["to"]?.let(Form::valueOf), Phase.valueOf(p.getValue("phase")),
            )
            "BECAME_ELDER" -> BecameElder(at, p["score"]?.toDoubleOrNull() ?: 100.0)
            "EGG_LAID" -> EggLaid(at)
            "PARENT_DEPARTED" -> ParentDeparted(at)
            "FOOD_STOLEN" -> FoodStolen(at)
            "LODGER_ARRIVED" -> LodgerArrived(at, LodgerKind.valueOf(p.getValue("kind")))
            "LODGER_LEFT" -> LodgerLeft(at, LodgerKind.valueOf(p.getValue("kind")), p["happy"] == "true")
            "LODGER_CHASED" -> LodgerChased(at, LodgerKind.valueOf(p.getValue("kind")))
            "DIED" -> Died(at, DeathCause.valueOf(p.getValue("cause")))
            "NEW_EGG" -> NewEggAvailable(at)
            "ILLNESS_STARTED" -> IllnessStarted(at, Illness.valueOf(p.getValue("illness")))
            "ILLNESS_CURED" -> IllnessCured(at, Illness.valueOf(p.getValue("illness")))
            "DISTRESS_24" -> DistressFading(at)
            "DISTRESS_48" -> DistressWill(at)
            "WEATHER_ODDITY" -> WeatherOddity(at, Oddity.valueOf(p.getValue("oddity")))
            "TRAIT_GAINED" -> TraitGained(at, Trait.valueOf(p.getValue("trait")), p["replaced"]?.let(Trait::valueOf))
            "TRAIT_LOST" -> TraitLost(at, Trait.valueOf(p.getValue("trait")))
            "SCAR_FORMED" -> ScarFormed(at, Trait.valueOf(p.getValue("trait")))
            else -> null
        }
    }.getOrNull()
}

// Colocataire : colonnes du foyer.

internal fun HouseholdEntity.lodger(): Lodger? {
    val kind = lodgerKind?.let { k -> runCatching { LodgerKind.valueOf(k) }.getOrNull() } ?: return null
    return Lodger(
        kind = kind,
        arrivedAt = Instant.ofEpochMilli(lodgerArrivedAt ?: return null),
        leavesAt = Instant.ofEpochMilli(lodgerLeavesAt ?: return null),
        hunger = lodgerHunger ?: 0.0,
        mood = lodgerMood ?: 0.0,
        fedCount = lodgerFed,
        lastUpdate = Instant.ofEpochMilli(lodgerUpdatedAt ?: lodgerArrivedAt),
    )
}

internal fun HouseholdEntity.withLodger(lodger: Lodger?, nextGuestAt: Instant?): HouseholdEntity = copy(
    lodgerKind = lodger?.kind?.name,
    lodgerArrivedAt = lodger?.arrivedAt?.toEpochMilli(),
    lodgerLeavesAt = lodger?.leavesAt?.toEpochMilli(),
    lodgerHunger = lodger?.hunger,
    lodgerMood = lodger?.mood,
    lodgerFed = lodger?.fedCount ?: 0,
    lodgerUpdatedAt = lodger?.lastUpdate?.toEpochMilli(),
    nextGuestAt = nextGuestAt?.toEpochMilli(),
)
