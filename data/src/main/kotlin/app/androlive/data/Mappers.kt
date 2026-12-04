package app.androlive.data

import app.androlive.sim.Creature
import app.androlive.sim.Lineage
import app.androlive.sim.Needs
import app.androlive.sim.Phase
import app.androlive.sim.Role
import app.androlive.sim.SimEvent
import app.androlive.sim.TierCrossed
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
    distress = distress,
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
    distress = distress,
)

/**
 * Un événement de simulation devient une ligne de care_event.
 * Le JSON est écrit à la main : les valeurs sont des noms d'énumération, sans caractère à échapper.
 */
internal fun SimEvent.toEntity(creatureId: Long): CareEventEntity = when (this) {
    is TierCrossed -> CareEventEntity(
        creatureId = creatureId,
        at = at.toEpochMilli(),
        type = "TIER_CROSSED",
        payloadJson = """{"need":"${need.name}","from":"${from.name}","to":"${to.name}"}""",
    )
}
