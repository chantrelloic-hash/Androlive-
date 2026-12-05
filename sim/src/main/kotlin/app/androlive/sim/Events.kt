package app.androlive.sim

import java.time.Instant

/**
 * Ce qui s'est passé pendant une simulation, daté et dans l'ordre.
 * Le moteur ne produit aucun texte : l'UI choisit une phrase à partir de l'événement.
 * Les autres événements de la spec arrivent avec leur étape.
 */
sealed interface SimEvent {
    val at: Instant
}

/** Une jauge change de palier, datée à l'instant exact du franchissement. */
data class TierCrossed(
    override val at: Instant,
    val need: Need,
    val from: Tier,
    val to: Tier,
) : SimEvent

/** S'endort tout seul : épuisé, ou fatigué pendant sa fenêtre de sommeil. */
data class FellAsleepAlone(override val at: Instant) : SimEvent

enum class WakeReason {
    RESTED, ACTION,
    /** Réveillé par l'autre membre du foyer. */
    COMPANION,
}

/** Se réveille : reposé, ou réveillé par une action du joueur (compte pour Insomniaque). */
data class WokeUp(override val at: Instant, val reason: WakeReason) : SimEvent

/** Une action du joueur a été appliquée (enregistrée dans care_event). */
data class ActionApplied(override val at: Instant, val action: ActionType) : SimEvent

enum class RefusalReason {
    NOT_HATCHED, DEAD, FULL, TOO_TIRED, NOT_SICK, TOO_SOON,
    /** Gourmand : refuse le repas, il voulait une friandise. */
    GREEDY,
    /** Sauvage : fuit la caresse. */
    FLED,
}

data class ActionRefused(override val at: Instant, val action: ActionType, val reason: RefusalReason) : SimEvent

// ---- Vie ----

data class Hatched(override val at: Instant, val lineage: Lineage) : SimEvent

data class Evolved(override val at: Instant, val from: Form?, val to: Form?, val phase: Phase) : SimEvent

/** [adultScore] : score de soin moyen de la phase adulte (décide de l'œuf tardif). */
data class BecameElder(override val at: Instant, val adultScore: Double = 100.0) : SimEvent

// ---- Lignée (V1.2) ----

/** Un ancien bien soigné pond un œuf : l'enfant arrive dans le foyer. */
data class EggLaid(override val at: Instant) : SimEvent

/** Le parent est parti : l'enfant devient le principal du foyer. */
data class ParentDeparted(override val at: Instant) : SimEvent

// ---- Colocataires (V1.3) ----

data class LodgerArrived(override val at: Instant, val kind: LodgerKind) : SimEvent

/** [happy] : il laisse un objet ; sinon il repart furieux. */
data class LodgerLeft(override val at: Instant, val kind: LodgerKind, val happy: Boolean) : SimEvent

/** Territorial : le visiteur est chassé dès son arrivée, avec une scène absurde. */
data class LodgerChased(override val at: Instant, val kind: LodgerKind) : SimEvent

/** L'autre membre du foyer a chipé une part du repas. */
data class FoodStolen(override val at: Instant) : SimEvent

data class Died(override val at: Instant, val cause: DeathCause) : SimEvent

/** Un œuf est apparu sur la tombe (prochain 7 h après la mort). */
data class NewEggAvailable(override val at: Instant) : SimEvent

// ---- Santé et détresse ----

data class IllnessStarted(override val at: Instant, val illness: Illness) : SimEvent

data class IllnessCured(override val at: Instant, val illness: Illness) : SimEvent

/** Détresse 24 : la créature pâlit. */
data class DistressFading(override val at: Instant) : SimEvent

/** Détresse 48 : le testament ; déclenche la notification. */
data class DistressWill(override val at: Instant) : SimEvent

// ---- Traits ----

/** Nouveau trait ; [replaced] : l'opposé ou le plus ancien qu'il a chassé. */
data class TraitGained(override val at: Instant, val trait: Trait, val replaced: Trait?) : SimEvent

data class TraitLost(override val at: Instant, val trait: Trait) : SimEvent

/** Un trait sombre devient permanent. */
data class ScarFormed(override val at: Instant, val trait: Trait) : SimEvent

// ---- Météo ----

/** Phénomène absurde au début d'un bloc de 6 h : une ligne de journal, aucun effet. */
data class WeatherOddity(override val at: Instant, val oddity: Oddity) : SimEvent

// ---- Bilan ----

/** Clôture d'un jour simulé à 4 h locale : devient une ligne de daily_summary. */
data class DayClosed(override val at: Instant, val day: java.time.LocalDate, val stats: CareStats) : SimEvent
