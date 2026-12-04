package app.androlive.reminders

import android.content.Context
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import java.time.LocalDate

private val Context.reminderStore by preferencesDataStore(name = "reminders")

data class ReminderPrefs(
    /** Faim ou propreté qui urge. */
    val needs: Boolean = true,
    /** Détresse 48 : la seule active par défaut si on coupe les autres. */
    val distress: Boolean = true,
)

/** Réglages des notifications et compteur du jour (3 par jour au plus). */
class ReminderSettings(private val context: Context) {
    private val needsKey = booleanPreferencesKey("needs")
    private val distressKey = booleanPreferencesKey("distress")
    private val countDayKey = stringPreferencesKey("count_day")
    private val countKey = intPreferencesKey("count")

    val prefs: Flow<ReminderPrefs> = context.reminderStore.data.map {
        ReminderPrefs(needs = it[needsKey] ?: true, distress = it[distressKey] ?: true)
    }

    suspend fun current(): ReminderPrefs = prefs.first()

    suspend fun setNeeds(enabled: Boolean) {
        context.reminderStore.edit { it[needsKey] = enabled }
    }

    suspend fun setDistress(enabled: Boolean) {
        context.reminderStore.edit { it[distressKey] = enabled }
    }

    suspend fun sentOn(day: LocalDate): Int {
        val data = context.reminderStore.data.first()
        return if (data[countDayKey] == day.toString()) data[countKey] ?: 0 else 0
    }

    suspend fun recordSent(day: LocalDate) {
        context.reminderStore.edit {
            val same = it[countDayKey] == day.toString()
            it[countDayKey] = day.toString()
            it[countKey] = (if (same) it[countKey] ?: 0 else 0) + 1
        }
    }
}
