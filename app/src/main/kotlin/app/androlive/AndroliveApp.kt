package app.androlive

import android.app.Application
import app.androlive.data.AndroliveDatabase
import app.androlive.data.GameRepository
import app.androlive.reminders.ReminderScheduler
import app.androlive.reminders.ReminderSettings
import app.androlive.sim.Hemisphere
import app.androlive.talk.Talker
import app.androlive.talk.VoiceSettings
import kotlinx.coroutines.MainScope
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking

/** Assemblage à la main, sans framework d'injection. */
class AndroliveApp : Application() {
    val climateSettings: ClimateSettings by lazy { ClimateSettings(this) }

    /** Dernier hémisphère connu, lu par le moteur à chaque simulation. */
    @Volatile
    private var hemisphere: Hemisphere = Hemisphere.NORTH

    val repository: GameRepository by lazy {
        GameRepository(AndroliveDatabase.create(this), hemisphere = { hemisphere })
    }
    val clock: GameClock by lazy { GameClock(this) }
    val reminderSettings: ReminderSettings by lazy { ReminderSettings(this) }
    val voiceSettings: VoiceSettings by lazy { VoiceSettings(this) }
    val talker: Talker by lazy { Talker() }

    override fun onCreate() {
        super.onCreate()
        ReminderScheduler.createChannel(this)
        // Lecture unique et minuscule au démarrage : la première simulation doit déjà connaître les saisons.
        hemisphere = runBlocking { climateSettings.hemisphere.first() }
        MainScope().launch { climateSettings.hemisphere.collect { hemisphere = it } }
    }
}
