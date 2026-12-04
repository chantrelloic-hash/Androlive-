package app.androlive.game

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.repeatOnLifecycle
import app.androlive.sim.Creature
import app.androlive.sim.Lineage
import app.androlive.sim.Need
import app.androlive.sim.Tier
import app.androlive.sim.Tuning
import kotlinx.coroutines.delay
import java.time.Duration
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

private const val TICK_MS = 30_000L
private val TIME = DateTimeFormatter.ofPattern("EEE dd/MM HH:mm", Locale.FRANCE)

@Composable
fun GameScreen(vm: GameViewModel) {
    val state by vm.state.collectAsStateWithLifecycle()
    val lifecycle = LocalLifecycleOwner.current.lifecycle

    // Simulation à chaque retour au premier plan, puis toutes les 30 s. Rien quand l'app est fermée.
    LifecycleEventEffect(Lifecycle.Event.ON_START) { vm.onEnter() }
    LifecycleEventEffect(Lifecycle.Event.ON_STOP) { vm.onLeave() }
    LaunchedEffect(lifecycle) {
        lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) {
            while (true) {
                delay(TICK_MS)
                vm.tick()
            }
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .safeDrawingPadding()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        val creature = state.creature
        if (state.loaded && creature == null) {
            Text("Personne à la maison.", style = MaterialTheme.typography.titleMedium)
            Text("L'écran des œufs arrive plus tard. En attendant :")
            Button(onClick = vm::debugCreate) { Text("Faire apparaître un bébé Plumo") }
        }

        state.journal?.let { lines -> JournalCard(lines, onDismiss = vm::dismissJournal) }

        if (creature != null) {
            Text(creature.name, style = MaterialTheme.typography.headlineSmall)
            CreaturePlaceholder(creature)
            Need.entries.forEach { Gauge(it, creature.needs[it]) }
            state.message?.let { msg ->
                Text(msg, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.secondary)
            }
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Button(onClick = { vm.dismissMessage(); vm.feed() }) { Text("Nourrir") }
                Button(onClick = { vm.dismissMessage(); vm.wash() }) { Text("Laver") }
            }
        }

        if (state.loaded) DebugPanel(state, vm)
    }
}

@Composable
private fun JournalCard(lines: List<String>, onDismiss: () -> Unit) {
    Card(modifier = Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text("Pendant ton absence", style = MaterialTheme.typography.titleMedium)
            lines.forEach { Text("• $it") }
            TextButton(onClick = onDismiss, modifier = Modifier.align(Alignment.End)) { Text("OK") }
        }
    }
}

/** Placeholder de l'étape 2 : un rond coloré et un émoji. Le vrai dessin viendra en V4. */
@Composable
private fun CreaturePlaceholder(c: Creature) {
    val (emoji, color) = when (c.lineage) {
        Lineage.BULBE -> "🫧" to Color(0xFF8EC9E8)
        Lineage.PLUMO -> "🐤" to Color(0xFFF6D776)
        Lineage.MOTTE -> "🪨" to Color(0xFFB59B7C)
        else -> "🥚" to Color(0xFFDDDDDD)
    }
    Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
        Box(
            modifier = Modifier.size(160.dp).clip(CircleShape).background(color),
            contentAlignment = Alignment.Center,
        ) {
            Text(emoji, fontSize = 72.sp)
        }
        if (c.asleep) {
            Text("Zzz", fontSize = 28.sp, modifier = Modifier.align(Alignment.TopEnd).padding(end = 48.dp))
        }
    }
}

/** Jauge en paliers : on montre le palier, pas le chiffre (le chiffre est dans le debug). */
@Composable
private fun Gauge(need: Need, value: Double) {
    val tier = Tuning.DEFAULT.tierOf(value)
    val filled = when (tier) {
        Tier.GOOD -> 4
        Tier.OK -> 3
        Tier.URGENT -> 2
        Tier.EMPTY -> 1
    }
    val color = when (tier) {
        Tier.GOOD -> Color(0xFF5BAE5B)
        Tier.OK -> Color(0xFFE0B341)
        Tier.URGENT -> Color(0xFFE07B39)
        Tier.EMPTY -> Color(0xFFC94040)
    }
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(needLabel(need), modifier = Modifier.width(80.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            repeat(4) { i ->
                Box(
                    Modifier
                        .size(width = 36.dp, height = 14.dp)
                        .clip(RoundedCornerShape(4.dp))
                        .background(if (i < filled) color else Color(0x22000000)),
                )
            }
        }
        Spacer(Modifier.width(12.dp))
        Text(tierLabel(tier), style = MaterialTheme.typography.bodySmall)
    }
}

@Composable
private fun DebugPanel(state: GameUiState, vm: GameViewModel) {
    var open by rememberSaveable { mutableStateOf(false) }
    HorizontalDivider()
    TextButton(onClick = { open = !open }) { Text(if (open) "Masquer le debug" else "Debug") }
    if (!open) return

    Text("Heure du jeu : ${state.now?.format() ?: "…"} (décalage ${state.clockOffset.toHours()} h)", style = MaterialTheme.typography.bodySmall)
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        OutlinedButton(onClick = { vm.debugAdvance(Duration.ofHours(1)) }) { Text("+1 h") }
        OutlinedButton(onClick = { vm.debugAdvance(Duration.ofHours(12)) }) { Text("+12 h") }
        OutlinedButton(onClick = { vm.debugAdvance(Duration.ofDays(3)) }) { Text("+3 j") }
    }

    state.creature?.let { c ->
        Mono("lignée ${c.lineage}  phase ${c.phase}  rôle ${c.role}")
        Need.entries.forEach { need -> Mono("%-7s %8.3f".format(Locale.ROOT, need.name, c.needs[need])) }
        Mono("endormi ${c.asleep} (${c.sleepKind ?: "-"}) jusqu'à ${c.sleepUntil?.format() ?: "-"}")
        Mono("lastUpdate ${c.lastUpdate.format()}")
    }
    if (state.debugEvents.isNotEmpty()) {
        Spacer(Modifier.height(4.dp))
        Text("Derniers événements", style = MaterialTheme.typography.titleSmall)
        state.debugEvents.forEach { e -> Mono("${Instant.ofEpochMilli(e.at).format()}  ${e.type}  ${e.payloadJson}") }
    }
    OutlinedButton(onClick = vm::debugReset) { Text("Tout effacer") }
}

@Composable
private fun Mono(text: String) {
    Text(text, fontFamily = FontFamily.Monospace, style = MaterialTheme.typography.bodySmall)
}

private fun Instant.format(): String = atZone(ZoneId.systemDefault()).format(TIME)
