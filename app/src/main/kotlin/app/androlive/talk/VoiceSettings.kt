package app.androlive.talk

import android.content.Context
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.voiceStore by preferencesDataStore(name = "voice")

/** Qui fait parler la créature quand on lui écrit. */
enum class VoiceMode {
    /** Seulement les textes écrits (bible de textes). */
    OFF,

    /** Gemini Nano, sur le téléphone : gratuit, hors ligne, rien ne sort du téléphone. Par défaut. */
    DEVICE,

    /** Gemini en ligne, avec la clé API du joueur. Ce qu'on écrit part chez Google. */
    CLOUD,
}

data class VoicePrefs(
    val mode: VoiceMode = VoiceMode.DEVICE,
    val apiKey: String = "",
    /** Vibrations au toucher et aux actions. */
    val haptics: Boolean = true,
)

class VoiceSettings(private val context: Context) {
    private val modeKey = stringPreferencesKey("mode")
    private val apiKeyKey = stringPreferencesKey("api_key")
    private val hapticsKey = booleanPreferencesKey("haptics")

    val prefs: Flow<VoicePrefs> = context.voiceStore.data.map { p ->
        VoicePrefs(
            mode = p[modeKey]?.let { runCatching { VoiceMode.valueOf(it) }.getOrNull() } ?: VoiceMode.DEVICE,
            apiKey = p[apiKeyKey].orEmpty(),
            haptics = p[hapticsKey] ?: true,
        )
    }

    suspend fun setMode(mode: VoiceMode) {
        context.voiceStore.edit { it[modeKey] = mode.name }
    }

    suspend fun setApiKey(key: String) {
        context.voiceStore.edit { it[apiKeyKey] = key.trim() }
    }

    suspend fun setHaptics(enabled: Boolean) {
        context.voiceStore.edit { it[hapticsKey] = enabled }
    }
}
