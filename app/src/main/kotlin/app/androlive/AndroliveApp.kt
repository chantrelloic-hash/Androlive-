package app.androlive

import android.app.Application
import app.androlive.data.AndroliveDatabase
import app.androlive.data.GameRepository

/** Assemblage à la main, sans framework d'injection : il n'y a qu'un repository. */
class AndroliveApp : Application() {
    val repository: GameRepository by lazy { GameRepository(AndroliveDatabase.create(this)) }
    val clock: GameClock by lazy { GameClock(this) }
}
