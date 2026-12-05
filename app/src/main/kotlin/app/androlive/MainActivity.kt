package app.androlive

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.lifecycle.viewmodel.compose.viewModel
import app.androlive.game.AndroliveTheme
import app.androlive.game.GameScreen
import app.androlive.game.GameViewModel

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        val app = application as AndroliveApp
        setContent {
            AndroliveTheme {
                val vm: GameViewModel = viewModel(factory = GameViewModel.factory(app))
                GameScreen(vm)
            }
        }
    }
}
