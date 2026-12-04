package app.androlive.reminders

import app.androlive.sim.Reminder
import app.androlive.sim.ReminderKind
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId

/**
 * Règles des notifications (Plan d'implémentation) : 3 par jour au plus, jamais entre 22 h et 8 h,
 * type activé dans les réglages. La détresse 48 ignore la nuit et le plafond.
 * Un rappel qui tombe la nuit est repoussé à 8 h.
 */
object ReminderPlanner {
    val QUIET_START: LocalTime = LocalTime.of(22, 0)
    val QUIET_END: LocalTime = LocalTime.of(8, 0)
    const val MAX_PER_DAY = 3

    suspend fun next(
        reminders: List<Reminder>,
        prefs: ReminderPrefs,
        zone: ZoneId,
        sentOn: suspend (LocalDate) -> Int,
    ): Reminder? = reminders
        .filter { if (it.kind == ReminderKind.DISTRESS_WILL) prefs.distress else prefs.needs }
        .mapNotNull { reminder ->
            if (reminder.kind == ReminderKind.DISTRESS_WILL) return@mapNotNull reminder
            val at = outOfQuietHours(reminder.at, zone)
            if (sentOn(at.atZone(zone).toLocalDate()) >= MAX_PER_DAY) null else reminder.copy(at = at)
        }
        .minByOrNull { it.at }

    fun outOfQuietHours(at: Instant, zone: ZoneId): Instant {
        val local = at.atZone(zone)
        val time = local.toLocalTime()
        return when {
            time >= QUIET_START -> local.toLocalDate().plusDays(1).atTime(QUIET_END).atZone(zone).toInstant()
            time < QUIET_END -> local.toLocalDate().atTime(QUIET_END).atZone(zone).toInstant()
            else -> at
        }
    }
}
