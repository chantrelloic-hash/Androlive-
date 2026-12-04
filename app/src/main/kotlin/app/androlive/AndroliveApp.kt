package app.androlive

import android.app.Application
import app.androlive.data.AndroliveDatabase
import app.androlive.data.GameRepository
import app.androlive.reminders.ReminderScheduler
import app.androlive.reminders.ReminderSettings

/** Assemblage à la main, sans framework d'injection. */
class AndroliveApp : Application() {
    val repository: GameRepository by lazy { GameRepository(AndroliveDatabase.create(this)) }
    val clock: GameClock by lazy { GameClock(this) }
    val reminderSettings: ReminderSettings by lazy { ReminderSettings(this) }

    override fun onCreate() {
        super.onCreate()
        ReminderScheduler.createChannel(this)
    }
}
