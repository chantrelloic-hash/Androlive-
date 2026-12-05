package app.androlive.sim

import java.time.Instant
import java.time.ZoneId

/**
 * Point d'entrée réel : fait avancer tout le foyer jusqu'à [to].
 *
 * - Un seul vivant : on délègue à [simulate], comme au MVP (aucune règle de foyer).
 *   S'il devient Ancien avec un score adulte suffisant, il pond un œuf : la simulation
 *   s'arrête à cet instant et l'œuf est rendu dans [HouseholdResult.laid].
 * - Deux vivants : ils avancent ensemble, heure locale par heure locale. Au début de chaque
 *   heure franchie strictement après le début de l'appel, ils s'influencent (compagnie,
 *   consolation, contagion, réveil). Le résultat ne dépend donc pas du découpage des appels.
 * - Quand le principal meurt et que l'enfant vit : l'enfant devient principal (passage de relais),
 *   et il n'y a pas d'œuf sur la tombe.
 *
 * La météo vient de la graine du foyer et de l'[hemisphere] ; null = pas de météo.
 */
fun simulateHousehold(
    household: Household,
    to: Instant,
    zone: ZoneId,
    tuning: Tuning = Tuning.DEFAULT,
    hemisphere: Hemisphere? = null,
): HouseholdResult = withLodgers(household, to, tuning) { h, until ->
    advanceHousehold(h, until, zone, tuning, hemisphere?.let { Climate(household.weatherSeed, it) })
}

internal fun advanceHousehold(household: Household, to: Instant, zone: ZoneId, tuning: Tuning, climate: Climate?): HouseholdResult {
    val living = household.members.values.count { it.phase != Phase.DEAD }
    if (living >= 2) return together(household, to, zone, tuning, climate)

    val results = household.members.mapValues { (_, c) -> simulate(c, to, zone, tuning, climate) }
    val principal = household.members[Role.PRINCIPAL]
    val elder = results[Role.PRINCIPAL]?.events?.filterIsInstance<BecameElder>()?.firstOrNull()
    if (principal != null && elder != null && canLayEgg(principal, household, elder.adultScore, tuning)) {
        // On rejoue jusqu'à la ponte (même entrée, même résultat) et on s'arrête là.
        val upTo = simulate(principal, elder.at, zone, tuning, climate)
        return HouseholdResult(
            household = household.copy(members = household.members + (Role.PRINCIPAL to upTo.state)),
            events = mapOf(principal.id to upTo.events + EggLaid(elder.at)),
            laid = layEgg(upTo.state, elder.at, tuning),
        )
    }
    return HouseholdResult(
        household = household.copy(members = results.mapValues { it.value.state }),
        events = results.values.associate { it.state.id to it.events },
    )
}

/** Œuf tardif : un principal pur, sans partenaire ni enfant, bien soigné adulte. */
internal fun canLayEgg(parent: Creature, household: Household, adultScore: Double, tuning: Tuning): Boolean {
    val lineage = parent.lineage ?: return false
    return parent.role == Role.PRINCIPAL &&
        !lineage.isHybrid &&
        household.members.keys.none { it == Role.CHILD || it == Role.PARTNER } &&
        adultScore >= tuning.lateEggMinScore
}

/**
 * L'œuf de l'enfant : même espèce, génération suivante, éclosion 30 min plus tard.
 * Il hérite d'un des traits actifs du parent (tiré au sort) et de sa cicatrice, à moitié d'effet.
 */
fun layEgg(parent: Creature, at: Instant, tuning: Tuning = Tuning.DEFAULT): Creature {
    val traits = parent.traits
    val inherited = if (traits.isEmpty()) null else {
        traits[(unit(parent.id, INHERIT_ROLL, at.epochSecond) * traits.size).toInt().coerceAtMost(traits.size - 1)]
    }
    return Creature(
        id = 0,
        householdId = parent.householdId,
        role = Role.CHILD,
        parentIds = listOf(parent.id),
        generation = parent.generation + 1,
        name = "",
        lineage = parent.lineage,
        phase = Phase.EGG,
        hatchAt = at.plus(tuning.hatchDelay),
        bornAt = null,
        lastUpdate = at,
        needs = Needs.FULL,
        asleep = false,
        sleepUntil = null,
        sleepKind = null,
        distress = 0.0,
        traits = listOfNotNull(inherited?.let { ActiveTrait(it.trait, at) }),
        familyTrait = parent.scar,
    )
}

/** Deux vivants : pas à pas, heure locale par heure locale. */
private fun together(household: Household, to: Instant, zone: ZoneId, tuning: Tuning, climate: Climate?): HouseholdResult {
    val members = household.members.toMutableMap()
    val events = mutableMapOf<Long, MutableList<SimEvent>>()
    val left = mutableListOf<Creature>()
    val start = members.values.minOf { it.lastUpdate }
    if (!to.isAfter(start)) return HouseholdResult(household, emptyMap())
    val end = minOf(to, start.plus(tuning.maxCatchUp))
    val seed = household.weatherSeed xor 0x5DEECE66DL

    var t = start
    while (t.isBefore(end)) {
        val next = minOf(nextLocalHour(t, zone), end)
        for ((role, m) in members.toMap()) {
            val r = simulate(m, next, zone, tuning, climate)
            members[role] = r.state
            events.getOrPut(m.id) { mutableListOf() } += r.events
        }
        relay(members, events, left)
        if (members.values.count { it.phase != Phase.DEAD } < 2) {
            // Seul désormais : la suite comme d'habitude (avec l'œuf tardif possible).
            val rest = advanceHousehold(household.copy(members = members.toMap()), to, zone, tuning, climate)
            rest.events.forEach { (id, list) -> events.getOrPut(id) { mutableListOf() } += list }
            return HouseholdResult(rest.household, sorted(events), left + rest.left, rest.laid)
        }
        if (next == hourStart(next, zone)) interact(members, next, seed, tuning, events)
        t = next
    }
    // Rattrapage plafonné : on saute à la fin, comme simulate.
    if (end.isBefore(to)) members.replaceAll { _, c -> c.copy(lastUpdate = to) }
    return HouseholdResult(household.copy(members = members.toMap()), sorted(events), left)
}

/**
 * Une mort alors que l'autre vit encore : le mort sort du foyer, sans œuf sur la tombe.
 * Si c'est le principal, l'enfant prend sa place.
 */
private fun relay(members: MutableMap<Role, Creature>, events: MutableMap<Long, MutableList<SimEvent>>, left: MutableList<Creature>) {
    val parent = members[Role.PRINCIPAL] ?: return
    val child = members[Role.CHILD] ?: return
    val parentDied = parent.diedAt
    val childDied = child.diedAt
    fun leave(c: Creature) {
        left += c
        events[c.id]?.removeAll { it is NewEggAvailable }
    }
    when {
        parentDied != null && (childDied == null || !childDied.isBefore(parentDied)) -> {
            leave(parent)
            members.remove(Role.CHILD)
            members[Role.PRINCIPAL] = child.copy(role = Role.PRINCIPAL)
            events.getOrPut(child.id) { mutableListOf() } += ParentDeparted(parentDied)
        }
        childDied != null -> {
            leave(child)
            members.remove(Role.CHILD)
        }
    }
}

/** Effets d'une heure passée ensemble, appliqués au début de l'heure [at]. */
private fun interact(
    members: MutableMap<Role, Creature>,
    at: Instant,
    seed: Long,
    tuning: Tuning,
    events: MutableMap<Long, MutableList<SimEvent>>,
) {
    val before = members.filterValues { it.phase != Phase.EGG && it.phase != Phase.DEAD }
    if (before.size < 2) return
    val hour = Math.floorDiv(at.epochSecond, 3600L)
    for ((role, me) in before) {
        val other = before.entries.first { it.key != role }.value
        val ev = events.getOrPut(me.id) { mutableListOf() }
        var c = me
        var mood = 0.0
        if (!me.asleep && !other.asleep) mood += tuning.companyMood
        val otherCheerful = tuning.tierOf(other.needs.mood) <= Tier.OK
        if (!other.asleep && otherCheerful && tuning.tierOf(me.needs.mood) >= Tier.URGENT) mood += tuning.consoleMood
        if (role == Role.CHILD && other.role == Role.PRINCIPAL && tuning.tierOf(other.needs.mood) == Tier.GOOD) {
            mood += tuning.parentGoodChildMood
        }
        if (mood > 0) c = jumpNeed(c, Need.MOOD, c.needs.mood + mood, at, tuning, ev)

        val catches = Illness.RHUME in other.illnesses && Illness.RHUME !in c.illnesses &&
            c.illnesses.size < tuning.maxIllnesses
        if (catches && unit(seed, CONTAGION_ROLL, c.id, hour) < tuning.contagionChance) {
            val span = tuning.rhumeMax.minus(tuning.rhumeMin).toSeconds()
            val length = tuning.rhumeMin.plusSeconds((unit(seed, RHUME_LENGTH, c.id, hour) * span).toLong())
            ev += IllnessStarted(at, Illness.RHUME)
            c = c.copy(
                illnesses = c.illnesses + (Illness.RHUME to at),
                selfCureAt = c.selfCureAt + (Illness.RHUME to at.plus(length)),
            )
        }

        val wakeable = c.asleep && c.sleepKind != SleepKind.COLLAPSE && !other.asleep
        if (wakeable && unit(seed, WAKE_ROLL, c.id, hour) < tuning.companionWakeChance) {
            ev += WokeUp(at, WakeReason.COMPANION)
            c = c.awake()
        }
        members[role] = c
    }
}

private fun sorted(events: Map<Long, List<SimEvent>>): Map<Long, List<SimEvent>> =
    events.mapValues { (_, list) -> list.sortedBy { it.at } }

/**
 * Action du joueur sur le membre [role]. Le foyer doit déjà être simulé jusqu'à [at]
 * (l'appelant fait avancer le foyer d'abord). Un repas peut être en partie chipé par l'autre,
 * s'il est éveillé et a faim.
 */
fun applyHouseholdAction(
    household: Household,
    role: Role,
    action: ActionType,
    at: Instant,
    zone: ZoneId,
    tuning: Tuning = Tuning.DEFAULT,
    hemisphere: Hemisphere? = null,
): HouseholdResult {
    val target = household.members[role] ?: return HouseholdResult(household, emptyMap())
    val result = applyAction(target, action, at, zone, tuning, hemisphere?.let { Climate(household.weatherSeed, it) })
    var fed = result.state
    val events = mutableMapOf(target.id to result.events.toMutableList())
    val members = household.members.toMutableMap()

    val meal = result.events.filterIsInstance<ActionApplied>().firstOrNull { it.action == ActionType.FEED_MEAL }
    val thief = members.entries.firstOrNull { (r, c) ->
        r != role && c.phase != Phase.EGG && c.phase != Phase.DEAD && !c.asleep && c.needs.hunger < tuning.stealHungerBelow
    }
    if (meal != null && thief != null) {
        val stolen = minOf(tuning.stealAmount, fed.needs.hunger)
        val ev = events.getValue(target.id)
        ev += FoodStolen(meal.at)
        fed = jumpNeed(fed, Need.HUNGER, fed.needs.hunger - stolen, meal.at, tuning, ev)
        val other = thief.value
        val otherEvents = events.getOrPut(other.id) { mutableListOf() }
        members[thief.key] = jumpNeed(other, Need.HUNGER, other.needs.hunger + stolen, meal.at, tuning, otherEvents)
    }
    members[role] = fed
    return HouseholdResult(household.copy(members = members.toMap()), events)
}

/**
 * Cible par défaut des actions : le membre éclos dont la jauge la plus basse est la plus basse ;
 * à égalité, le principal. null s'il n'y a personne d'éclos.
 */
fun defaultTarget(household: Household): Role? =
    household.members.entries
        .filter { it.value.phase != Phase.EGG && it.value.phase != Phase.DEAD }
        .sortedWith(compareBy({ e -> Need.entries.minOf { e.value.needs[it] } }, { it.key.ordinal }))
        .firstOrNull()?.key
