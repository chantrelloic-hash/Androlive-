package app.androlive.sim

import java.time.Instant

/**
 * Lignée de la créature. Au MVP seules les 3 espèces pures existent en jeu ;
 * les hybrides (V3) sont déclarés dès maintenant pour que la base n'ait pas à changer.
 */
enum class Lineage(val isHybrid: Boolean) {
    BULBE(false),
    PLUMO(false),
    MOTTE(false),
    PLOUF(true),
    GADOUE(true),
    PLUMOTTE(true),
}

enum class Phase { EGG, BABY, TEEN, ADULT, ELDER, DEAD }

/** Rôle dans le foyer. Au MVP il n'y a qu'un PRINCIPAL (aucune logique de foyer avant V1). */
enum class Role { PRINCIPAL, PARTNER, CHILD }

enum class Need { HUNGER, CLEAN, MOOD, ENERGY }

/**
 * Paliers d'affichage d'une jauge, du meilleur au pire.
 * Une jauge quitte un palier à l'instant exact où elle atteint son seuil bas
 * (voir [Tuning.tierThresholds]) : 60 exactement est déjà OK, 10 exactement déjà EMPTY.
 */
enum class Tier { GOOD, OK, URGENT, EMPTY }

/** Besoins de 0.0 à 100.0, en Double pour ne pas accumuler d'arrondis ; l'UI arrondit. */
data class Needs(
    val hunger: Double,
    val clean: Double,
    val mood: Double,
    val energy: Double,
) {
    operator fun get(need: Need): Double = when (need) {
        Need.HUNGER -> hunger
        Need.CLEAN -> clean
        Need.MOOD -> mood
        Need.ENERGY -> energy
    }

    fun with(need: Need, value: Double): Needs = when (need) {
        Need.HUNGER -> copy(hunger = value)
        Need.CLEAN -> copy(clean = value)
        Need.MOOD -> copy(mood = value)
        Need.ENERGY -> copy(energy = value)
    }

    companion object {
        val FULL = Needs(100.0, 100.0, 100.0, 100.0)
    }
}

/**
 * État immuable d'une créature. Les champs des étapes suivantes (forme, maladies,
 * traits, statistiques de phase…) seront ajoutés quand leur logique arrivera.
 */
data class Creature(
    val id: Long,
    val householdId: Long,
    val role: Role,
    /** 0 à 2 parents ; vide pour le premier de la lignée. */
    val parentIds: List<Long>,
    val generation: Int,
    val name: String,
    /** null tant que l'œuf n'est pas choisi. */
    val lineage: Lineage?,
    val phase: Phase,
    /** Instant de l'éclosion ; null pour un œuf. */
    val bornAt: Instant?,
    val lastUpdate: Instant,
    val needs: Needs,
    val asleep: Boolean,
    /** Fin prévue du sommeil ; null si éveillé. */
    val sleepUntil: Instant?,
    /** Genre de sommeil en cours ; null si éveillé. */
    val sleepKind: SleepKind?,
    /** Jauge de détresse cachée, 0 à 72 (logique à l'étape 3). */
    val distress: Double,
    /** Actions des 60 dernières minutes, pour les rendements décroissants. */
    val recentActions: List<ActionRecord> = emptyList(),
)

enum class SleepKind {
    /** Nuit (fenêtre de sommeil de l'espèce) : jusqu'à la fin de la fenêtre, et jusqu'à énergie 100. */
    NIGHT,
    /** Sieste hors fenêtre : 1 h au plus. */
    NAP,
    /** Écroulé d'épuisement (énergie 0) : jusqu'à énergie 60. */
    COLLAPSE,
}

/** Actions du joueur. Jouer et Caresser arrivent à l'étape 3, Soigner à l'étape 4 bis. */
enum class ActionType { FEED_MEAL, WASH, BED }

data class ActionRecord(val type: ActionType, val at: Instant)

/** Foyer : 1 à 3 créatures vivantes, au plus une par rôle. Au MVP, un seul PRINCIPAL. */
data class Household(
    val id: Long,
    val members: Map<Role, Creature>,
)

data class SimResult(val state: Creature, val events: List<SimEvent>)

data class HouseholdResult(
    val household: Household,
    /** Événements par id de créature, dans l'ordre chronologique. */
    val events: Map<Long, List<SimEvent>>,
)
