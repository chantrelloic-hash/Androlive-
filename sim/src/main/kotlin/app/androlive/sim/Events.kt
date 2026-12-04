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

enum class WakeReason { RESTED, ACTION }

/** Se réveille : reposé, ou réveillé par une action du joueur (compte pour Insomniaque). */
data class WokeUp(override val at: Instant, val reason: WakeReason) : SimEvent

/** Une action du joueur a été appliquée (enregistrée dans care_event). */
data class ActionApplied(override val at: Instant, val action: ActionType) : SimEvent

enum class RefusalReason { NOT_HATCHED, DEAD, FULL }

data class ActionRefused(override val at: Instant, val action: ActionType, val reason: RefusalReason) : SimEvent
