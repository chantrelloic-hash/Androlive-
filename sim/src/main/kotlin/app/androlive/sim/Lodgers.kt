package app.androlive.sim

import java.time.Duration
import java.time.Instant

/** Les visiteurs de passage. Ils ne meurent jamais et ne comptent pas dans le soin. */
enum class LodgerKind {
    /** Un escargot philosophe. */
    ESCARGOT,
    /** Un pigeon qui se dit agent immobilier. */
    PIGEON,
    /** Un caillou qui prétend être un œuf. */
    CAILLOU,
    /** Une taupe en vacances, avec lunettes de soleil. */
    TAUPE,
    /** Une mouche qui écrit ses mémoires. */
    MOUCHE,
}

/**
 * Colocataire de passage : seulement la faim (−100 / 24 h) et l'humeur (−100 / 48 h,
 * deux fois plus vite le ventre vide). Ses jauges sont calculées à la demande depuis [lastUpdate].
 */
data class Lodger(
    val kind: LodgerKind,
    val arrivedAt: Instant,
    val leavesAt: Instant,
    val hunger: Double,
    val mood: Double,
    /** Repas et friandises reçus pendant le séjour. */
    val fedCount: Int,
    val lastUpdate: Instant,
)

/** Le colocataire à l'instant [t] (jamais avant son dernier état). */
fun Lodger.at(t: Instant, tuning: Tuning = Tuning.DEFAULT): Lodger {
    if (!t.isAfter(lastUpdate)) return this
    val h = Duration.between(lastUpdate, t).toNanos() / 3_600_000_000_000.0
    val toEmpty = hunger / tuning.lodgerHungerPerHour
    val moodLoss = tuning.lodgerMoodPerHour * (h + (h - toEmpty).coerceAtLeast(0.0))
    return copy(
        hunger = (hunger - tuning.lodgerHungerPerHour * h).coerceAtLeast(0.0),
        mood = (mood - moodLoss).coerceAtLeast(0.0),
        lastUpdate = t,
    )
}

/**
 * Découpe la période aux arrivées et départs des visiteurs : [advance] fait avancer les membres
 * jusqu'à chaque instant, puis la visite est réglée à cet instant. Un instant qui tombe pile sur
 * [to] est réglé dans cet appel, pas dans le suivant : le découpage ne change rien.
 */
internal fun withLodgers(
    household: Household,
    to: Instant,
    tuning: Tuning,
    advance: (Household, Instant) -> HouseholdResult,
): HouseholdResult {
    var h = household
    val events = mutableMapOf<Long, MutableList<SimEvent>>()
    val left = mutableListOf<Creature>()
    var guard = 0
    while (guard++ < MAX_VISIT_STEPS) {
        val now = h.members.values.minOfOrNull { it.lastUpdate } ?: return advance(h, to)
        if (h.nextGuestAt == null && h.lodger == null && hosting(h)) h = h.copy(nextGuestAt = drawNextGuest(h, now, tuning))
        if (!hosting(h) && h.lodger == null) h = h.copy(nextGuestAt = null)
        val visit = listOfNotNull(h.lodger?.leavesAt, h.nextGuestAt).minOrNull()
        val stop = if (visit != null && visit.isBefore(to)) maxOf(visit, now) else to
        val r = advance(h, stop)
        r.events.forEach { (id, list) -> events.getOrPut(id) { mutableListOf() } += list }
        left += r.left
        h = r.household
        if (r.laid != null) return HouseholdResult(h, events, left, r.laid)
        if (visit != null && !visit.isAfter(stop)) h = settleVisit(h, visit, tuning, events)
        if (stop == to) {
            // Une arrivée tirée pile à [to] après un départ : réglée maintenant aussi.
            val again = listOfNotNull(h.lodger?.leavesAt, h.nextGuestAt).minOrNull()
            if (again != null && !again.isAfter(to)) continue
            return HouseholdResult(h, events, left)
        }
    }
    return HouseholdResult(h, events, left)
}

private const val MAX_VISIT_STEPS = 1000

/** Un visiteur ne vient que s'il y a un principal éclos et vivant, et au plus 2 vivants. */
private fun hosting(h: Household): Boolean {
    val p = h.members[Role.PRINCIPAL] ?: return false
    val living = h.members.values.count { it.phase != Phase.DEAD }
    return p.phase != Phase.EGG && p.phase != Phase.DEAD && living <= 2
}

private fun drawNextGuest(h: Household, from: Instant, tuning: Tuning): Instant {
    val span = tuning.guestGapMax.minus(tuning.guestGapMin).toSeconds()
    return from.plus(tuning.guestGapMin).plusSeconds((unit(h.weatherSeed, GUEST_DELAY, from.epochSecond) * span).toLong())
}

/** Départ puis arrivée, à l'instant [at]. Les événements vont au principal. */
private fun settleVisit(
    household: Household,
    at: Instant,
    tuning: Tuning,
    events: MutableMap<Long, MutableList<SimEvent>>,
): Household {
    var h = household
    val lodger = h.lodger
    if (lodger != null && !lodger.leavesAt.isAfter(at)) h = depart(h, lodger.at(lodger.leavesAt, tuning), tuning, events)
    val next = h.nextGuestAt
    if (h.lodger == null && next != null && !next.isAfter(at)) h = arrive(h, next, tuning, events)
    return h
}

private fun depart(h: Household, lodger: Lodger, tuning: Tuning, events: MutableMap<Long, MutableList<SimEvent>>): Household {
    val at = lodger.leavesAt
    val after = h.copy(lodger = null, nextGuestAt = drawNextGuest(h, at, tuning))
    val p = h.members[Role.PRINCIPAL] ?: return after
    val ev = events.getOrPut(p.id) { mutableListOf() }
    val happy = p.has(Trait.HOSPITALIER) || lodger.mood >= tuning.lodgerHappyAt
    ev += LodgerLeft(at, lodger.kind, happy)
    var c = if (lodger.fedCount > 0) p.copy(lodgersFed = p.lodgersFed + 1) else p.copy(lodgersIgnored = p.lodgersIgnored + 1)
    if (p.phase != Phase.DEAD) {
        if (c.lodgersFed >= countThreshold(c, Trait.HOSPITALIER, tuning.lodgerTraitCount, tuning) && lodger.fedCount > 0) {
            c = gainTrait(c, Trait.HOSPITALIER, at, ev)
        }
        if (c.lodgersIgnored >= countThreshold(c, Trait.TERRITORIAL, tuning.lodgerTraitCount, tuning) && lodger.fedCount == 0) {
            c = gainTrait(c, Trait.TERRITORIAL, at, ev)
        }
    }
    return after.copy(members = h.members + (Role.PRINCIPAL to c))
}

private fun arrive(h: Household, at: Instant, tuning: Tuning, events: MutableMap<Long, MutableList<SimEvent>>): Household {
    // Personne pour l'accueillir : la visite sera retirée quand il y aura quelqu'un.
    if (!hosting(h)) return h.copy(nextGuestAt = null)
    val p = h.members.getValue(Role.PRINCIPAL)
    val ev = events.getOrPut(p.id) { mutableListOf() }
    val kinds = LodgerKind.entries
    val kind = kinds[(unit(h.weatherSeed, GUEST_KIND, at.epochSecond) * kinds.size).toInt().coerceAtMost(kinds.size - 1)]
    if (p.has(Trait.TERRITORIAL)) {
        ev += LodgerChased(at, kind)
        return h.copy(nextGuestAt = drawNextGuest(h, at, tuning))
    }
    val span = tuning.guestStayMax.minus(tuning.guestStayMin).toSeconds()
    var stay = tuning.guestStayMin.plusSeconds((unit(h.weatherSeed, GUEST_STAY, at.epochSecond) * span).toLong())
    if (p.has(Trait.HOSPITALIER)) stay = stay.plus(tuning.hospitalierExtraStay)
    ev += LodgerArrived(at, kind)
    return h.copy(
        lodger = Lodger(kind, at, at.plus(stay), hunger = 80.0, mood = 70.0, fedCount = 0, lastUpdate = at),
        nextGuestAt = null,
    )
}

/**
 * Le joueur s'occupe du colocataire : manger (repas, friandise, truc bizarre) ou jouer.
 * Le reste ne le concerne pas. Rien ne se passe sans colocataire.
 */
fun applyLodgerAction(household: Household, action: ActionType, at: Instant, tuning: Tuning = Tuning.DEFAULT): Household {
    val l = household.lodger?.at(at, tuning) ?: return household
    val updated = when (action) {
        ActionType.FEED_MEAL, ActionType.FEED_ODD ->
            l.copy(hunger = (l.hunger + tuning.lodgerMealHunger).coerceAtMost(100.0), fedCount = l.fedCount + 1)
        ActionType.FEED_TREAT -> l.copy(
            hunger = (l.hunger + tuning.lodgerTreatHunger).coerceAtMost(100.0),
            mood = (l.mood + tuning.lodgerTreatMood).coerceAtMost(100.0),
            fedCount = l.fedCount + 1,
        )
        ActionType.PLAY, ActionType.PET -> l.copy(mood = (l.mood + tuning.lodgerPlayMood).coerceAtMost(100.0))
        else -> l
    }
    return household.copy(lodger = updated)
}
