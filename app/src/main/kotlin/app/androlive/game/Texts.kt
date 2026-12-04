package app.androlive.game

import app.androlive.sim.ActionRefused
import app.androlive.sim.FellAsleepAlone
import app.androlive.sim.Need
import app.androlive.sim.RefusalReason
import app.androlive.sim.SimEvent
import app.androlive.sim.Tier
import app.androlive.sim.TierCrossed

// Textes en dur de l'étape 2. La bible de textes (3 variantes par situation et par espèce,
// en JSON) les remplacera plus tard.

fun journalLine(event: SimEvent, name: String): String? = when (event) {
    is FellAsleepAlone -> "$name s'est endormi tout seul, là où il était."
    is TierCrossed -> if (event.to != Tier.EMPTY) null else when (event.need) {
        Need.HUNGER -> "$name a eu très faim. Il a mâchouillé le coin du tapis."
        Need.CLEAN -> "$name sent… quelque chose. Les mouches ont tenu une réunion."
        Need.MOOD -> "$name a boudé, le nez contre le mur."
        Need.ENERGY -> "$name n'en pouvait plus. Il a fixé le vide, longtemps."
    }
    else -> null
}

fun ambianceLine(name: String): String = "Rien à signaler. $name a regardé le plafond, très sérieusement."

fun refusalLine(event: ActionRefused, name: String): String = when (event.reason) {
    RefusalReason.FULL -> "$name détourne la tête : il n'a plus faim. Il boude un peu."
    RefusalReason.NOT_HATCHED -> "L'œuf ne réagit pas. C'est un œuf."
    RefusalReason.DEAD -> "Il est trop tard."
}

fun tierLabel(tier: Tier): String = when (tier) {
    Tier.GOOD -> "Bien"
    Tier.OK -> "Moyen"
    Tier.URGENT -> "Ça urge"
    Tier.EMPTY -> "Vide"
}

fun needLabel(need: Need): String = when (need) {
    Need.HUNGER -> "Faim"
    Need.CLEAN -> "Propreté"
    Need.MOOD -> "Humeur"
    Need.ENERGY -> "Énergie"
}
