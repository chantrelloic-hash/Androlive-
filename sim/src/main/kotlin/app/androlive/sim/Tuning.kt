package app.androlive.sim

import java.time.Duration

/** Multiplicateurs par besoin (1.0 = neutre). */
data class NeedFactors(
    val hunger: Double = 1.0,
    val clean: Double = 1.0,
    val mood: Double = 1.0,
    val energy: Double = 1.0,
) {
    operator fun get(need: Need): Double = when (need) {
        Need.HUNGER -> hunger
        Need.CLEAN -> clean
        Need.MOOD -> mood
        Need.ENERGY -> energy
    }

    companion object {
        val NEUTRAL = NeedFactors()
    }
}

/**
 * Toutes les constantes à calibrer, au même endroit (voir la Spec de simulation).
 * Les valeurs par défaut sont celles de la spec.
 */
data class Tuning(
    /** Baisse de base par heure, éveillé. */
    val baseDecayPerHour: Map<Need, Double> = mapOf(
        Need.HUNGER to 100.0 / 12,
        Need.CLEAN to 100.0 / 24,
        Need.MOOD to 100.0 / 36,
        Need.ENERGY to 100.0 / 16,
    ),
    val lineageFactors: Map<Lineage, NeedFactors> = mapOf(
        Lineage.BULBE to NeedFactors(hunger = 0.8, clean = 1.5, mood = 0.6, energy = 1.0),
        Lineage.PLUMO to NeedFactors(hunger = 1.4, clean = 0.8, mood = 1.4, energy = 1.2),
        Lineage.MOTTE to NeedFactors(hunger = 0.6, clean = 0.4, mood = 0.8, energy = 0.7),
        Lineage.PLOUF to NeedFactors(hunger = 1.1, clean = 1.15, mood = 1.0, energy = 1.1),
        Lineage.GADOUE to NeedFactors(hunger = 0.7, clean = 0.95, mood = 0.7, energy = 0.85),
        Lineage.PLUMOTTE to NeedFactors(hunger = 1.0, clean = 0.6, mood = 1.1, energy = 0.95),
    ),
    /** L'œuf n'a pas de besoins : il n'est pas simulé du tout. */
    val phaseFactors: Map<Phase, NeedFactors> = mapOf(
        Phase.BABY to NeedFactors(hunger = 1.3, energy = 1.2),
        Phase.TEEN to NeedFactors.NEUTRAL,
        Phase.ADULT to NeedFactors.NEUTRAL,
        Phase.ELDER to NeedFactors(energy = 1.3),
    ),
    /** Multiplicateur de baisse pendant le sommeil (l'énergie remonte, étape 2). */
    val asleepFactors: NeedFactors = NeedFactors(hunger = 0.6, clean = 0.5, mood = 0.5, energy = 0.0),
    /** Seuils bas de GOOD, OK et URGENT, dans l'ordre décroissant. */
    val tierThresholds: List<Double> = listOf(60.0, 30.0, 10.0),
    /** Au-delà, la créature est forcément morte (la mort arrive à l'étape 3). */
    val maxCatchUp: Duration = Duration.ofDays(60),
) {
    init {
        require(tierThresholds.size == Tier.entries.size - 1) { "un seuil par limite entre paliers" }
        require(tierThresholds.zipWithNext().all { (a, b) -> a > b }) { "seuils décroissants" }
    }

    /** Une valeur égale à un seuil est déjà dans le palier du dessous. */
    fun tierOf(value: Double): Tier = Tier.entries[tierThresholds.count { value <= it }]

    companion object {
        val DEFAULT = Tuning()
    }
}
