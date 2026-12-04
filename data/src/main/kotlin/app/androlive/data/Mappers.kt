package app.androlive.data

import app.androlive.sim.ActionApplied
import app.androlive.sim.ActionRecord
import app.androlive.sim.ActionRefused
import app.androlive.sim.ActionType
import app.androlive.sim.Creature
import app.androlive.sim.FellAsleepAlone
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
import app.androlive.sim.WakeReason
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
)

// Les événements deviennent des lignes de care_event et inversement (pour le journal d'absence).
// Le JSON est écrit et lu à la main : les valeurs sont des noms d'énumération, sans caractère à échapper.

internal fun SimEvent.toEntity(creatureId: Long): CareEventEntity {
    val (type, payload) = when (this) {
        is TierCrossed -> "TIER_CROSSED" to mapOf("need" to need.name, "from" to from.name, "to" to to.name)
        is FellAsleepAlone -> "FELL_ASLEEP" to emptyMap()
        is WokeUp -> "WOKE_UP" to mapOf("reason" to reason.name)
        is ActionApplied -> "ACTION" to mapOf("action" to action.name)
        is ActionRefused -> "ACTION_REFUSED" to mapOf("action" to action.name, "reason" to reason.name)
    }
    return CareEventEntity(
        creatureId = creatureId,
        at = at.toEpochMilli(),
        type = type,
        payloadJson = payload.entries.joinToString(",", "{", "}") { (k, v) -> "\"$k\":\"$v\"" },
    )
}

private val FIELD = Regex(""""(\w+)":"(\w+)"""")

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
            else -> null
        }
    }.getOrNull()
}
