package app.androlive

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.material3.MaterialTheme
import androidx.lifecycle.viewmodel.compose.viewModel
import app.androlive.game.GameScreen
import app.androlive.game.GameViewModel

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        val app = application as AndroliveApp
        setContent {
            MaterialTheme {
                val vm: GameViewModel = viewModel(factory = GameViewModel.factory(app.repository, app.clock))
                GameScreen(vm)
            }
        }
    }
}
