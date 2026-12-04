package app.androlive.sim

import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.temporal.ChronoUnit
import kotlin.math.roundToLong

private const val NANOS_PER_HOUR = 3_600_000_000_000.0

/**
 * Fait avancer une créature jusqu'à [to]. Fonction pure : même entrée, même sortie.
 *
 * Le temps avance par tranches pendant lesquelles chaque besoin évolue en ligne droite.
 * Une tranche dure au plus 1 heure, alignée sur l'heure locale de [zone], et elle est
 * coupée à chaque instant où quelque chose change : un besoin atteint un seuil
 * (palier, énergie 0, propreté 90 pour Motte), une fenêtre de sommeil s'ouvre ou se
 * ferme, un sommeil se termine. Les événements sont donc datés exactement.
 *
 * Si [to] n'est pas après `lastUpdate` (horloge qui recule), rien ne change.
 */
fun simulate(
    state: Creature,
    to: Instant,
    zone: ZoneId,
    tuning: Tuning = Tuning.DEFAULT,
): SimResult {
    if (!to.isAfter(state.lastUpdate)) return SimResult(state, emptyList())
    // Une créature morte ne bouge plus ; un œuf n'a pas de besoins.
    if (state.phase == Phase.DEAD) return SimResult(state, emptyList())
    if (state.phase == Phase.EGG) return SimResult(state.copy(lastUpdate = to), emptyList())

    val end = minOf(to, state.lastUpdate.plus(tuning.maxCatchUp))
    val windows = tuning.sleepWindows[state.lineage].orEmpty()
    val events = mutableListOf<SimEvent>()
    var c = state
    var t = state.lastUpdate

    while (true) {
        c = transitions(c, t, zone, windows, tuning, events)
        if (!t.isBefore(end)) break

        val inWindow = inWindow(t, zone, windows)
        val rates = Need.entries.associateWith { rate(c, it, inWindow, tuning) }

        var cut = minOf(end, nextLocalHour(t, zone))
        nextWindowBoundary(t, zone, windows)?.let { cut = minOf(cut, it) }
        if (c.asleep && c.sleepUntil != null && c.sleepUntil.isAfter(t)) cut = minOf(cut, c.sleepUntil)

        // Le prochain point de rupture de chaque besoin, dans le sens où il évolue.
        val crossings = Need.entries.mapNotNull { need -> nextCrossing(c, need, rates.getValue(need), t, tuning) }
        crossings.minOfOrNull { it.at }?.let { if (!it.isAfter(cut)) cut = it }

        val hours = Duration.between(t, cut).toNanos() / NANOS_PER_HOUR
        var needs = c.needs
        for (need in Need.entries) {
            needs = needs.with(need, (needs[need] + rates.getValue(need) * hours).coerceIn(0.0, 100.0))
        }
        // Un besoin qui atteint son seuil est posé exactement dessus : pas de dérive d'arrondi.
        for (x in crossings.filter { it.at == cut }) {
            needs = needs.with(x.need, x.value)
            x.tier?.let { (from, to) -> events += TierCrossed(x.at, x.need, from, to) }
        }
        c = c.copy(needs = needs)
        t = cut
    }

    // Rattrapage plafonné : au-delà de maxCatchUp les jauges sont vides depuis longtemps,
    // on saute à la fin. (À l'étape 3, la créature sera morte bien avant.)
    val pruned = c.recentActions.filter { Duration.between(it.at, to) < tuning.actionMemory }
    return SimResult(c.copy(lastUpdate = to, recentActions = pruned), events)
}

/**
 * Point d'entrée réel : fait avancer chaque membre du foyer.
 * Au MVP il n'y a aucune règle d'interaction : on délègue à [simulate].
 */
fun simulateHousehold(
    household: Household,
    to: Instant,
    zone: ZoneId,
    tuning: Tuning = Tuning.DEFAULT,
): HouseholdResult {
    val results = household.members.mapValues { (_, creature) -> simulate(creature, to, zone, tuning) }
    return HouseholdResult(
        household = household.copy(members = results.mapValues { it.value.state }),
        events = results.values.associate { it.state.id to it.events },
    )
}

/**
 * Changements d'état instantanés à l'instant [t] : réveil, endormissement.
 * Appliquer deux fois au même instant ne change rien de plus.
 */
private fun transitions(
    creature: Creature,
    t: Instant,
    zone: ZoneId,
    windows: List<SleepWindow>,
    tuning: Tuning,
    events: MutableList<SimEvent>,
): Creature {
    var c = creature
    val energy = c.needs.energy
    if (c.asleep && c.sleepUntil != null && !t.isBefore(c.sleepUntil)) {
        c = if (c.sleepKind == SleepKind.NIGHT && energy < 100.0) {
            // Fin de la fenêtre mais pas encore reposé : il dort jusqu'à énergie 100.
            c.copy(sleepUntil = t.plusHours((100.0 - energy) / tuning.sleepEnergyGainPerHour))
        } else {
            events += WokeUp(t, WakeReason.RESTED)
            c.awake()
        }
    }
    if (!c.asleep) {
        if (inWindow(t, zone, windows) && energy <= tuning.windowSleepEnergy) {
            events += FellAsleepAlone(t)
            c = c.copy(asleep = true, sleepKind = SleepKind.NIGHT, sleepUntil = windowEnd(t, zone, windows))
        } else if (energy <= 0.0) {
            events += FellAsleepAlone(t)
            val hours = tuning.collapseWakeEnergy / tuning.sleepEnergyGainPerHour
            c = c.copy(asleep = true, sleepKind = SleepKind.COLLAPSE, sleepUntil = t.plusHours(hours))
        }
    }
    return c
}

internal fun Creature.awake(): Creature = copy(asleep = false, sleepKind = null, sleepUntil = null)

/** Variation par heure d'un besoin (négative quand il baisse), tous coefficients appliqués. */
internal fun rate(c: Creature, need: Need, inWindow: Boolean, tuning: Tuning): Double {
    val lineage = c.lineage ?: return 0.0
    val phaseFactor = tuning.phaseFactors[c.phase]?.get(need) ?: return 0.0
    if (need == Need.ENERGY && c.asleep) return tuning.sleepEnergyGainPerHour

    var base = tuning.baseDecayPerHour.getValue(need)
    if (need == Need.MOOD) {
        val emptyOthers = listOf(Need.HUNGER, Need.CLEAN, Need.ENERGY).count { tuning.tierOf(c.needs[it]) == Tier.EMPTY }
        base += tuning.moodDecayPerEmptyGauge * emptyOthers
    }
    var factor = tuning.lineageFactors.getValue(lineage)[need] * phaseFactor
    factor *= if (c.asleep) tuning.asleepFactors[need] else 1.0
    if (need == Need.ENERGY && inWindow) factor *= tuning.awakeInWindowEnergyFactor

    var decay = base * factor
    if (need == Need.MOOD && lineage == Lineage.MOTTE && c.needs.clean > tuning.motteTooCleanAbove) {
        decay += tuning.motteTooCleanMoodPerHour
    }
    return -decay
}

/** Valeurs où l'évolution d'un besoin change : seuils de paliers, 0, et 90 en propreté pour Motte. */
private fun breakpoints(c: Creature, need: Need, tuning: Tuning): List<Double> {
    val points = tuning.tierThresholds.toMutableList()
    points += 0.0
    if (need == Need.CLEAN && c.lineage == Lineage.MOTTE) points += tuning.motteTooCleanAbove
    return points.distinct().sortedDescending()
}

private fun nextCrossing(c: Creature, need: Need, rate: Double, t: Instant, tuning: Tuning): Crossing? {
    if (rate == 0.0) return null
    val value = c.needs[need]
    val points = breakpoints(c, need, tuning)
    val target = if (rate < 0) points.firstOrNull { it < value } else points.lastOrNull { it > value }
    target ?: return null
    val at = t.plusNanos(((target - value) / rate * NANOS_PER_HOUR).roundToLong())
    val index = tuning.tierThresholds.indexOf(target)
    val tier = when {
        index == -1 -> null
        rate < 0 -> Tier.entries[index] to Tier.entries[index + 1]
        else -> Tier.entries[index + 1] to Tier.entries[index]
    }
    return Crossing(need, target, at, tier)
}

private data class Crossing(val need: Need, val value: Double, val at: Instant, val tier: Pair<Tier, Tier>?)

/** Début de l'heure locale suivante (gère les changements d'heure). */
internal fun nextLocalHour(t: Instant, zone: ZoneId): Instant =
    t.atZone(zone).truncatedTo(ChronoUnit.HOURS).plusHours(1).toInstant()

internal fun inWindow(t: Instant, zone: ZoneId, windows: List<SleepWindow>): Boolean {
    val time = t.atZone(zone).toLocalTime()
    return windows.any { time in it }
}

/** Prochain instant strictement après [t] où une fenêtre s'ouvre ou se ferme. */
internal fun nextWindowBoundary(t: Instant, zone: ZoneId, windows: List<SleepWindow>): Instant? {
    val today = t.atZone(zone).toLocalDate()
    return windows.flatMap { listOf(it.start, it.end) }
        .flatMap { time -> listOf(today, today.plusDays(1)).map { day -> day.atTime(time).atZone(zone).toInstant() } }
        .filter { it.isAfter(t) }
        .minOrNull()
}

/** Fin de la fenêtre de sommeil qui contient [t]. */
internal fun windowEnd(t: Instant, zone: ZoneId, windows: List<SleepWindow>): Instant {
    val local = t.atZone(zone)
    val window = windows.first { local.toLocalTime() in it }
    val day: LocalDate = if (local.toLocalTime() < window.end) local.toLocalDate() else local.toLocalDate().plusDays(1)
    return day.atTime(window.end).atZone(zone).toInstant()
}

internal fun Instant.plusHours(hours: Double): Instant = plusNanos((hours * NANOS_PER_HOUR).roundToLong())
