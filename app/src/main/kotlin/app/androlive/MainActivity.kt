package app.androlive

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.material3.MaterialTheme
import androidx.lifecycle.viewmodel.compose.viewModel
import app.androlive.debug.DebugScreen
import app.androlive.debug.DebugViewModel

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        val repository = (application as AndroliveApp).repository
        setContent {
            MaterialTheme {
                val vm: DebugViewModel = viewModel(factory = DebugViewModel.factory(repository))
                DebugScreen(vm)
            }
        }
    }
}
