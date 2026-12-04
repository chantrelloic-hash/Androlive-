package app.androlive.debug

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.repeatOnLifecycle
import app.androlive.sim.Creature
import app.androlive.sim.Need
import app.androlive.sim.Tuning
import kotlinx.coroutines.delay
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

private const val REFRESH_MS = 30_000L
private val TIME = DateTimeFormatter.ofPattern("dd/MM HH:mm:ss", Locale.FRANCE)

@Composable
fun DebugScreen(vm: DebugViewModel) {
    val state by vm.state.collectAsStateWithLifecycle()
    val lifecycle = LocalLifecycleOwner.current.lifecycle

    // Simule à chaque retour au premier plan, puis toutes les 30 s. Rien quand l'app est fermée.
    LaunchedEffect(lifecycle) {
        lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) {
            while (true) {
                vm.refresh()
                delay(REFRESH_MS)
            }
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .safeDrawingPadding()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Text("Androlive · debug", style = MaterialTheme.typography.headlineSmall)
        Text("Mis à jour : ${state.refreshedAt?.format() ?: "…"}", style = MaterialTheme.typography.bodySmall)

        if (state.loaded && state.creatures.isEmpty()) {
            Text("Aucune créature.")
            Button(onClick = vm::createCreature) { Text("Créer un bébé Plumo") }
        }

        state.creatures.forEach { CreatureBlock(it) }

        if (state.events.isNotEmpty()) {
            HorizontalDivider()
            Text("Derniers événements", style = MaterialTheme.typography.titleMedium)
            state.events.forEach { e ->
                Mono("${Instant.ofEpochMilli(e.at).format()}  ${e.type}  ${e.payloadJson}")
            }
        }

        if (state.creatures.isNotEmpty()) {
            HorizontalDivider()
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(onClick = vm::refresh) { Text("Simuler maintenant") }
                OutlinedButton(onClick = vm::reset) { Text("Tout effacer") }
            }
        }
    }
}

@Composable
private fun CreatureBlock(c: Creature) {
    val tuning = Tuning.DEFAULT
    Text("${c.name} (#${c.id})", style = MaterialTheme.typography.titleMedium)
    Mono("lignée ${c.lineage}  phase ${c.phase}  rôle ${c.role}  gén. ${c.generation}")
    Mono("né le ${c.bornAt?.format() ?: "-"}  lastUpdate ${c.lastUpdate.format()}")
    Need.entries.forEach { need ->
        val v = c.needs[need]
        Mono("%-7s %8.3f  %s".format(Locale.ROOT, need.name, v, tuning.tierOf(v)))
    }
    Mono("endormi ${c.asleep}  détresse %.2f".format(Locale.ROOT, c.distress))
}

@Composable
private fun Mono(text: String) {
    Text(text, fontFamily = FontFamily.Monospace, style = MaterialTheme.typography.bodySmall)
}

private fun Instant.format(): String = atZone(ZoneId.systemDefault()).format(TIME)
