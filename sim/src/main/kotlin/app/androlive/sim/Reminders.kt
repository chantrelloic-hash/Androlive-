package app.androlive.sim

import java.time.Duration
import java.time.Instant
import java.time.ZoneId

/** Ce qui mérite une notification (DESIGN.md : faim ou propreté qui urge, détresse 48). */
enum class ReminderKind { HUNGER_URGENT, CLEAN_URGENT, DISTRESS_WILL }

data class Reminder(val at: Instant, val kind: ReminderKind)

/**
 * Prédit, sans rien modifier, les prochains paliers intéressants si personne ne s'occupe
 * de la créature : faim ou propreté qui passe en « Ça urge », détresse 48.
 * Une seule fois par palier : seul le passage de Moyen à Ça urge compte, pas de relance.
 */
fun upcomingReminders(
    state: Creature,
    zone: ZoneId,
    horizon: Duration = Duration.ofDays(4),
    tuning: Tuning = Tuning.DEFAULT,
    climate: Climate? = null,
): List<Reminder> =
    simulate(state, state.lastUpdate.plus(horizon), zone, tuning, climate).events.mapNotNull { e ->
        when {
            e is TierCrossed && e.to == Tier.URGENT && e.from == Tier.OK && e.need == Need.HUNGER ->
                Reminder(e.at, ReminderKind.HUNGER_URGENT)
            e is TierCrossed && e.to == Tier.URGENT && e.from == Tier.OK && e.need == Need.CLEAN ->
                Reminder(e.at, ReminderKind.CLEAN_URGENT)
            e is DistressWill -> Reminder(e.at, ReminderKind.DISTRESS_WILL)
            else -> null
        }
    }
