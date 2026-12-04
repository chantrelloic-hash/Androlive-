package app.androlive.game

import app.androlive.sim.ActionRefused
import app.androlive.sim.BecameElder
import app.androlive.sim.Creature
import app.androlive.sim.DeathCause
import app.androlive.sim.Died
import app.androlive.sim.DistressWill
import app.androlive.sim.Evolved
import app.androlive.sim.FellAsleepAlone
import app.androlive.sim.Hatched
import app.androlive.sim.Illness
import app.androlive.sim.IllnessStarted
import app.androlive.sim.Need
import app.androlive.sim.RefusalReason
import app.androlive.sim.SimEvent
import app.androlive.sim.Tier
import app.androlive.sim.TierCrossed

// Textes en dur. La bible de textes (3 variantes par situation et par espèce, en JSON)
// les remplacera plus tard.

fun journalLine(event: SimEvent, name: String): String? = when (event) {
    is Died -> when (event.cause) {
        DeathCause.NEGLECT -> "$name a attendu. Puis il a arrêté d'attendre."
        DeathCause.OLD_AGE -> "$name est parti, paisiblement."
    }
    is Hatched -> "Est sorti de l'œuf. A regardé autour. N'a pas été impressionné."
    is Evolved -> event.to?.let { "$name a changé. Il est devenu ${it.displayName}." }
    is BecameElder -> "$name a trouvé un cheveu blanc. Il ne sait pas où le ranger."
    is DistressWill -> "$name a rédigé un testament. Il lègue son caillou au caillou."
    is IllnessStarted -> when (event.illness) {
        Illness.MOISI -> "$name s'est couvert de petites taches vertes."
        Illness.MAIGRICHON -> "$name a fondu. On voit le jour à travers."
    }
    is FellAsleepAlone -> "$name s'est endormi tout seul, là où il était."
    is TierCrossed -> if (event.to != Tier.EMPTY) null else when (event.need) {
        Need.HUNGER -> "$name a eu très faim. Il a mâchouillé le coin du tapis."
        Need.CLEAN -> "$name sent… quelque chose. Les mouches ont tenu une réunion."
        Need.MOOD -> "$name a boudé, le nez contre le mur."
        Need.ENERGY -> "$name n'en pouvait plus. Il a fixé le vide, longtemps."
    }
    else -> null
}

/** Avec une détresse de 24 ou plus, le journal devient laconique. */
fun laconicLine(): String = "A attendu."

fun ambianceLine(name: String): String = "Rien à signaler. $name a regardé le plafond, très sérieusement."

fun refusalLine(event: ActionRefused, name: String): String = when (event.reason) {
    RefusalReason.FULL -> "$name détourne la tête : il n'a plus faim. Il boude un peu."
    RefusalReason.TOO_TIRED -> "$name bâille. Trop fatigué pour jouer."
    RefusalReason.NOT_HATCHED -> "L'œuf ne réagit pas. C'est un œuf."
    RefusalReason.DEAD -> "Il est trop tard."
}

fun illnessLabel(illness: Illness): String = when (illness) {
    Illness.MOISI -> "Moisi"
    Illness.MAIGRICHON -> "Maigrichon"
}

fun deathLine(c: Creature): String = when (c.deathCause) {
    DeathCause.OLD_AGE -> "${c.name} est parti paisiblement, à ${ageDays(c)} jours."
    else -> "${c.name} est mort, à ${ageDays(c)} jours. Personne n'est venu."
}

fun ageDays(c: Creature): Long {
    val born = c.bornAt ?: return 0
    val end = c.diedAt ?: c.lastUpdate
    return java.time.Duration.between(born, end).toDays()
}

fun tierLabel(tier: Tier): String = when (tier) {
    Tier.GOOD -> "Bien"
    Tier.OK -> "Ça va"
    Tier.URGENT -> "Ça urge"
    Tier.EMPTY -> "Vide"
}

fun needLabel(need: Need): String = when (need) {
    Need.HUNGER -> "Faim"
    Need.CLEAN -> "Propreté"
    Need.MOOD -> "Humeur"
    Need.ENERGY -> "Énergie"
}
