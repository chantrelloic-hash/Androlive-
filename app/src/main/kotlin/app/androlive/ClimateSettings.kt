package app.androlive

import android.content.Context
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import app.androlive.sim.Hemisphere
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.climateStore by preferencesDataStore(name = "climate")

/** Hémisphère du joueur : il décide des saisons de la météo simulée. Nord par défaut. */
class ClimateSettings(private val context: Context) {
    private val hemisphereKey = stringPreferencesKey("hemisphere")

    val hemisphere: Flow<Hemisphere> = context.climateStore.data.map { prefs ->
        prefs[hemisphereKey]?.let { runCatching { Hemisphere.valueOf(it) }.getOrNull() } ?: Hemisphere.NORTH
    }

    suspend fun setHemisphere(value: Hemisphere) {
        context.climateStore.edit { it[hemisphereKey] = value.name }
    }
}
