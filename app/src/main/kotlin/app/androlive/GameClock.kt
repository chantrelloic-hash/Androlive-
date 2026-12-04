package app.androlive

import android.content.Context
import java.time.Duration
import java.time.Instant

/**
 * Heure du jeu : l'heure réelle plus un décalage que le mode debug peut augmenter
 * (« +1 h », « +12 h », « +3 j »). Le décalage est gardé entre deux lancements.
 */
class GameClock(context: Context) {
    private val prefs = context.getSharedPreferences("game_clock", Context.MODE_PRIVATE)

    val offset: Duration get() = Duration.ofMillis(prefs.getLong(KEY, 0))

    fun now(): Instant = Instant.now().plus(offset)

    fun advance(by: Duration) {
        prefs.edit().putLong(KEY, offset.plus(by).toMillis()).apply()
    }

    fun reset() {
        prefs.edit().putLong(KEY, 0).apply()
    }

    private companion object {
        const val KEY = "offset_ms"
    }
}
