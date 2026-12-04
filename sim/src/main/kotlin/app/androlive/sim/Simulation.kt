package app.androlive.sim

import java.time.Duration
import java.time.Instant
import java.time.ZoneId
import java.time.temporal.ChronoUnit
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToLong

/**
 * Besoins simulés à l'étape 1 : la faim et la propreté.
 * L'humeur, l'énergie et le sommeil arrivent à l'étape 2.
 */
internal val SIMULATED_NEEDS = listOf(Need.HUNGER, Need.CLEAN)

private const val NANOS_PER_HOUR = 3_600_000_000_000.0

/**
 * Fait avancer une créature jusqu'à [to]. Fonction pure : même entrée, même sortie.
 *
 * Le temps avance par tranches d'au plus 1 heure, alignées sur l'heure locale de [zone].
 * Dans une tranche chaque besoin baisse en ligne droite ; une tranche est coupée à
 * l'instant exact où une jauge atteint un seuil de palier, ce qui date les
 * [TierCrossed] à la nanoseconde près.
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

    val cap = state.lastUpdate.plus(tuning.maxCatchUp)
    val end = minOf(to, cap)
    val rates = SIMULATED_NEEDS.associateWith { decayPerHour(state, it, tuning) }

    var t = state.lastUpdate
    var needs = state.needs
    val events = mutableListOf<SimEvent>()

    while (t.isBefore(end)) {
        var sliceEnd = minOf(end, nextLocalHour(t, zone))

        // Le prochain seuil atteint par chaque besoin, s'il tombe avant la fin de la tranche.
        val crossings = mutableListOf<Crossing>()
        for (need in SIMULATED_NEEDS) {
            val rate = rates.getValue(need)
            if (rate <= 0.0) continue
            val value = needs[need]
            val index = tuning.tierThresholds.indexOfFirst { it < value }
            if (index == -1) continue
            val threshold = tuning.tierThresholds[index]
            val at = t.plusNanos(((value - threshold) / rate * NANOS_PER_HOUR).roundToLong())
            crossings += Crossing(need, index, threshold, at)
        }
        val first = crossings.minOfOrNull { it.at }
        if (first != null && !first.isAfter(sliceEnd)) sliceEnd = first
        val reached = crossings.filter { it.at == sliceEnd }

        val hours = Duration.between(t, sliceEnd).toNanos() / NANOS_PER_HOUR
        for (need in SIMULATED_NEEDS) {
            val next = max(0.0, needs[need] - rates.getValue(need) * hours)
            needs = needs.with(need, min(100.0, next))
        }
        // Le besoin qui a atteint son seuil est posé exactement dessus : pas de dérive d'arrondi.
        for (c in reached) {
            needs = needs.with(c.need, c.threshold)
            events += TierCrossed(c.at, c.need, Tier.entries[c.index], Tier.entries[c.index + 1])
        }
        t = sliceEnd
    }

    // Rattrapage plafonné : au-delà de maxCatchUp les jauges sont vides depuis longtemps,
    // on saute à la fin. (À l'étape 3, la créature sera morte bien avant.)
    return SimResult(state.copy(needs = needs, lastUpdate = to), events)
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

/** Baisse par heure d'un besoin, tous coefficients appliqués. */
internal fun decayPerHour(state: Creature, need: Need, tuning: Tuning): Double {
    val lineage = state.lineage ?: return 0.0
    val phaseFactor = tuning.phaseFactors[state.phase]?.get(need) ?: return 0.0
    val base = tuning.baseDecayPerHour.getValue(need)
    val lineageFactor = tuning.lineageFactors.getValue(lineage)[need]
    val sleepFactor = if (state.asleep) tuning.asleepFactors[need] else 1.0
    return base * lineageFactor * phaseFactor * sleepFactor
}

/** Début de l'heure locale suivante (gère les changements d'heure). */
internal fun nextLocalHour(t: Instant, zone: ZoneId): Instant =
    t.atZone(zone).truncatedTo(ChronoUnit.HOURS).plusHours(1).toInstant()

private data class Crossing(val need: Need, val index: Int, val threshold: Double, val at: Instant)
