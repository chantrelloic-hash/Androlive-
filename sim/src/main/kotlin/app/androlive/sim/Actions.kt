package app.androlive.sim

import java.time.Duration
import java.time.Instant
import java.time.ZoneId

/**
 * Applique une action du joueur à l'instant [at] : simule d'abord jusqu'à [at],
 * puis applique l'effet. Toute action réveille la créature (sauf Caresser, étape 3).
 */
fun applyAction(
    state: Creature,
    action: ActionType,
    at: Instant,
    zone: ZoneId,
    tuning: Tuning = Tuning.DEFAULT,
): SimResult {
    val simulated = simulate(state, at, zone, tuning)
    val events = simulated.events.toMutableList()
    var c = simulated.state
    val now = maxOf(at, c.lastUpdate) // si l'horloge a reculé, l'action reste datée après l'état

    when (c.phase) {
        Phase.EGG -> return SimResult(c, events + ActionRefused(now, action, RefusalReason.NOT_HATCHED))
        Phase.DEAD -> return SimResult(c, events + ActionRefused(now, action, RefusalReason.DEAD))
        else -> Unit
    }

    val recent = c.recentActions.filter { Duration.between(it.at, now) < tuning.actionMemory }
    val windows = tuning.sleepWindows[c.lineage].orEmpty()

    if (action == ActionType.BED) {
        if (c.asleep) return SimResult(c, events) // déjà endormi : ignoré
        c = if (inWindow(now, zone, windows)) {
            c.copy(asleep = true, sleepKind = SleepKind.NIGHT, sleepUntil = windowEnd(now, zone, windows))
        } else {
            c.copy(asleep = true, sleepKind = SleepKind.NAP, sleepUntil = now.plus(tuning.napDuration))
        }
        return done(c, action, now, recent, events)
    }

    if (c.asleep) {
        events += WokeUp(now, WakeReason.ACTION)
        c = c.awake()
    }

    val needs = c.needs
    when (action) {
        ActionType.FEED_MEAL -> {
            if (needs.hunger > tuning.mealRefusedAbove) {
                c = c.copy(needs = needs.with(Need.MOOD, (needs.mood + tuning.mealRefusedMood).clamp()))
                events += ActionRefused(now, action, RefusalReason.FULL)
                return SimResult(c, events)
            }
            c = c.copy(
                needs = needs
                    .with(Need.HUNGER, (needs.hunger + tuning.mealHunger).clamp())
                    .with(Need.CLEAN, (needs.clean + tuning.mealClean).clamp()),
            )
        }
        ActionType.WASH -> {
            var next = needs.with(Need.CLEAN, 100.0)
            if (recent.any { it.type == ActionType.WASH }) {
                next = next.with(Need.MOOD, (next.mood + tuning.secondWashMood).clamp())
            }
            c = c.copy(needs = next)
        }
        ActionType.BED -> error("traité plus haut")
    }
    return done(c, action, now, recent, events)
}

private fun done(
    c: Creature,
    action: ActionType,
    at: Instant,
    recent: List<ActionRecord>,
    events: MutableList<SimEvent>,
): SimResult {
    events += ActionApplied(at, action)
    return SimResult(c.copy(recentActions = recent + ActionRecord(action, at)), events)
}

private fun Double.clamp(): Double = coerceIn(0.0, 100.0)
