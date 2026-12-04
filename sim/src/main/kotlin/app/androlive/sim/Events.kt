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
