package app.androlive.sim

import java.time.Duration
import java.time.Instant
import java.time.ZoneId
import kotlin.math.ceil

/**
 * Traits de caractère. Les conditions sont SECRÈTES : seuls [TraitGained], [TraitLost] et
 * [ScarFormed] sortent du module, jamais de progression. Chaque seuil est multiplié par un facteur
 * propre à la créature (entre 0,8 et 1,2), tiré de sa graine. Un trait observe, il n'incite pas :
 * ses effets restent faibles.
 *
 * [dark] : trait sombre, peut devenir cicatrice. [opposite] : un trait chasse son opposé.
 * Ascète et Lève-tôt sont déclarés pour les paires opposées mais n'arrivent qu'en V4.
 */
enum class Trait(val dark: Boolean = false, val inMvp: Boolean = true) {
    JOUEUR,
    CALIN,
    SIESTEUR,
    GOURMAND,
    MANIAQUE,
    COUCHE_TARD,
    SAUVAGE(dark = true),
    FAROUCHE(dark = true),
    RANCUNIER(dark = true),
    SURVIVANT(dark = true),
    ASCETE(inMvp = false),
    LEVE_TOT(inMvp = false),
    /** V1.3 : déclenchés au départ d'un colocataire, pas par le bilan du jour. */
    HOSPITALIER,
    TERRITORIAL(dark = true),
    ;

    val opposite: Trait?
        get() = when (this) {
            CALIN -> SAUVAGE
            SAUVAGE -> CALIN
            GOURMAND -> ASCETE
            ASCETE -> GOURMAND
            COUCHE_TARD -> LEVE_TOT
            LEVE_TOT -> COUCHE_TARD
            HOSPITALIER -> TERRITORIAL
            TERRITORIAL -> HOSPITALIER
            else -> null
        }
}

/** Trait actif et depuis quand (le plus ancien s'efface quand un 4e arrive). */
data class ActiveTrait(val trait: Trait, val since: Instant)

/** Petites habitudes comptées en plus des actions, pour les conditions des traits. */
enum class Habit {
    /** Coucher hors fenêtre de sommeil : une sieste. */
    NAP,
    /** Coucher entre minuit et 4 h. */
    LATE_BED,
    /** Laver alors que la propreté est déjà au-dessus de 70. */
    WASH_WHEN_CLEAN,
    /** Rappel resté sans réponse 2 h. */
    IGNORED_REMINDER,
}

fun Creature.has(trait: Trait): Boolean = scar == trait || traits.any { it.trait == trait }

/**
 * Facteur de seuil propre à la créature, entre 1 − [Tuning.traitJitter] et 1 + [Tuning.traitJitter].
 * Calculé depuis l'id et la naissance : le même à chaque appel, sans rien stocker.
 */
internal fun jitter(c: Creature, trait: Trait, tuning: Tuning): Double {
    if (tuning.traitJitter == 0.0) return 1.0
    val born = c.bornAt?.epochSecond ?: 0L
    return 1.0 - tuning.traitJitter + 2 * tuning.traitJitter * unit(c.id, born, TRAIT_JITTER, trait.ordinal.toLong())
}

/** Seuil entier (nombre d'actions) après facteur : au moins 1. */
internal fun countThreshold(c: Creature, trait: Trait, base: Double, tuning: Tuning): Int =
    ceil(base * jitter(c, trait, tuning) - 1e-9).toInt().coerceAtLeast(1)

private fun foodCount(d: CareStats) =
    (d.actions[ActionType.FEED_MEAL] ?: 0) + (d.actions[ActionType.FEED_TREAT] ?: 0) + (d.actions[ActionType.FEED_ODD] ?: 0)

/** Le jour [d] ressemble-t-il au trait ? Sert à perdre le trait : 3 jours sans ressemblance. */
private fun dayMatches(c: Creature, trait: Trait, d: CareStats, tuning: Tuning): Boolean = when (trait) {
    Trait.JOUEUR -> (d.actions[ActionType.PLAY] ?: 0) >= countThreshold(c, trait, tuning.joueurPlays, tuning)
    Trait.CALIN -> (d.actions[ActionType.PET] ?: 0) >= countThreshold(c, trait, tuning.calinPets, tuning)
    Trait.SIESTEUR -> (d.habits[Habit.NAP] ?: 0) >= countThreshold(c, trait, tuning.siesteurNaps, tuning)
    Trait.GOURMAND -> foodCount(d) > 0 &&
        (d.actions[ActionType.FEED_TREAT] ?: 0).toDouble() / foodCount(d) > tuning.gourmandShare * jitter(c, trait, tuning)
    Trait.MANIAQUE -> (d.habits[Habit.WASH_WHEN_CLEAN] ?: 0) > 0
    Trait.COUCHE_TARD -> (d.habits[Habit.LATE_BED] ?: 0) > 0
    Trait.SAUVAGE -> d.totalActions < countThreshold(c, trait, tuning.sauvageInteractions, tuning)
    Trait.FAROUCHE -> d.totalActions == 0
    Trait.RANCUNIER -> (d.habits[Habit.IGNORED_REMINDER] ?: 0) > 0
    // Les visites sont rares : ces traits ne se perdent pas faute de jours ressemblants.
    Trait.SURVIVANT, Trait.HOSPITALIER, Trait.TERRITORIAL -> true
    Trait.ASCETE, Trait.LEVE_TOT -> false
}

/** Le trait se déclenche-t-il sur les derniers jours clos ? */
private fun gained(c: Creature, trait: Trait, days: List<CareStats>, tuning: Tuning): Boolean {
    if (days.size < tuning.traitDays) return false
    val window = days.takeLast(tuning.traitDays)
    return when (trait) {
        Trait.JOUEUR, Trait.CALIN, Trait.SIESTEUR, Trait.SAUVAGE -> window.all { dayMatches(c, trait, it, tuning) }
        Trait.COUCHE_TARD -> window.count { dayMatches(c, trait, it, tuning) } >= tuning.coucheTardNights
        Trait.GOURMAND -> {
            val food = window.sumOf(::foodCount)
            val treats = window.sumOf { it.actions[ActionType.FEED_TREAT] ?: 0 }
            food >= tuning.gourmandMinFood && treats.toDouble() / food > tuning.gourmandShare * jitter(c, trait, tuning)
        }
        Trait.MANIAQUE -> window.sumOf { it.habits[Habit.WASH_WHEN_CLEAN] ?: 0 } >=
            countThreshold(c, trait, tuning.maniaqueWashes, tuning)
        // Déclenchés sur le moment, pas par le bilan du jour.
        Trait.FAROUCHE, Trait.RANCUNIER, Trait.SURVIVANT, Trait.ASCETE, Trait.LEVE_TOT,
        Trait.HOSPITALIER, Trait.TERRITORIAL -> false
    }
}

/**
 * Bilan des traits à la clôture d'un jour (4 h) : pertes (3 jours sans ressemblance),
 * cicatrice (trait sombre tenu 7 jours, une seule par vie), puis gains.
 */
internal fun evaluateTraits(creature: Creature, at: Instant, tuning: Tuning, events: MutableList<SimEvent>): Creature {
    var c = creature
    val days = c.recentDays
    if (days.size >= tuning.traitDays) {
        val window = days.takeLast(tuning.traitDays)
        for (active in c.traits) {
            if (window.none { dayMatches(c, active.trait, it, tuning) }) {
                events += TraitLost(at, active.trait)
                c = c.copy(traits = c.traits - active)
            }
        }
    }
    if (c.scar == null) {
        val ripe = c.traits.firstOrNull { it.trait.dark && Duration.between(it.since, at) >= tuning.scarAfter }
        if (ripe != null) {
            events += ScarFormed(at, ripe.trait)
            c = c.copy(traits = c.traits - ripe, scar = ripe.trait)
        }
    }
    for (trait in Trait.entries) {
        if (trait.inMvp && !c.has(trait) && gained(c, trait, days, tuning)) c = gainTrait(c, trait, at, events)
    }
    return c
}

/**
 * Ajoute un trait : il chasse son opposé, sinon le plus ancien s'il y en a déjà 3.
 * Survivant va directement dans l'emplacement de cicatrice s'il est libre.
 */
internal fun gainTrait(creature: Creature, trait: Trait, at: Instant, events: MutableList<SimEvent>): Creature {
    var c = creature
    if (c.has(trait)) return c
    if (trait == Trait.SURVIVANT && c.scar == null) {
        events += ScarFormed(at, trait)
        return c.copy(scar = trait)
    }
    val opposite = c.traits.firstOrNull { it.trait == trait.opposite }
    val replaced = opposite ?: c.traits.takeIf { it.size >= MAX_TRAITS }?.minByOrNull { it.since }
    if (replaced != null) c = c.copy(traits = c.traits - replaced)
    events += TraitGained(at, trait, replaced?.trait)
    return c.copy(traits = c.traits + ActiveTrait(trait, at))
}

/** Coefficient des traits sur la baisse des besoins. */
internal fun traitFactors(c: Creature, tuning: Tuning): NeedFactors {
    var f = NeedFactors.NEUTRAL
    fun times(other: NeedFactors) {
        f = NeedFactors(f.hunger * other.hunger, f.clean * other.clean, f.mood * other.mood, f.energy * other.energy)
    }
    if (c.has(Trait.JOUEUR)) times(NeedFactors(mood = tuning.joueurMoodFactor))
    if (c.has(Trait.SAUVAGE)) times(all(tuning.sauvageNeedsFactor))
    if (c.has(Trait.SURVIVANT)) times(all(tuning.survivantNeedsFactor))
    // Trait de famille : à moitié d'effet, et seulement s'il ne l'a pas déjà lui-même.
    val family = c.familyTrait?.takeIf { !c.has(it) }
    fun half(x: Double) = 1.0 + (x - 1.0) * tuning.familyTraitShare
    when (family) {
        Trait.SAUVAGE -> times(all(half(tuning.sauvageNeedsFactor)))
        Trait.SURVIVANT -> times(all(half(tuning.survivantNeedsFactor)))
        else -> Unit
    }
    return f
}

private fun all(x: Double) = NeedFactors(x, x, x, x)

/** Fenêtres de sommeil de la créature : Couche-tard les décale de 2 h. */
internal fun windowsFor(c: Creature, tuning: Tuning): List<SleepWindow> {
    val base = tuning.sleepWindows[c.lineage].orEmpty()
    if (!c.has(Trait.COUCHE_TARD)) return base
    return base.map { SleepWindow(it.start.plus(tuning.coucheTardShift), it.end.plus(tuning.coucheTardShift)) }
}

/**
 * L'app signale qu'un rappel vient d'être envoyé. Sans action dans les 2 h, il compte comme
 * ignoré ; au 3e ignoré d'affilée (seuil propre à la créature), Rancunier.
 */
fun reminderSent(state: Creature, at: Instant): Creature =
    if (state.phase == Phase.EGG || state.phase == Phase.DEAD) state else state.copy(pendingReminderAt = at)

/** Absence longue : Farouche à la première action après plus de 48 h sans rien (seuil propre). */
internal fun checkAbsence(c: Creature, at: Instant, tuning: Tuning, events: MutableList<SimEvent>): Creature {
    val last = c.lastActionAt ?: return c
    val limit = tuning.faroucheAbsence.toMinutes() * jitter(c, Trait.FAROUCHE, tuning)
    return if (Duration.between(last, at).toMinutes() > limit) gainTrait(c, Trait.FAROUCHE, at, events) else c
}

internal fun rancunierThreshold(c: Creature, tuning: Tuning): Int =
    countThreshold(c, Trait.RANCUNIER, tuning.rancunierIgnored, tuning)

internal fun isLateBed(at: Instant, zone: ZoneId): Boolean = at.atZone(zone).hour < 4

const val MAX_TRAITS = 3
