package app.androlive.game

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.repeatOnLifecycle
import app.androlive.sim.ActionType
import app.androlive.sim.Creature
import app.androlive.sim.Hemisphere
import app.androlive.sim.Illness
import app.androlive.sim.Weather
import app.androlive.sim.Lineage
import app.androlive.sim.Need
import app.androlive.sim.Phase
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
        state.journal?.let { lines -> JournalCard(lines, onDismiss = vm::dismissJournal) }

        if (creature != null && creature.phase == Phase.EGG) {
            if (creature.lineage == null) EggChoice(onChoose = vm::chooseEgg) else EggWaiting(creature, state.now)
        } else if (creature != null && creature.phase == Phase.DEAD) {
            GraveScreen(creature, state.newEggAt, state.now, onTakeEgg = vm::takeEgg)
        } else if (creature != null) {
            NotificationPermission()
            if (creature.name.isBlank()) NameDialog(onName = vm::name)
            state.weather?.let { WeatherCard(it) }
            Text(creature.name, style = MaterialTheme.typography.headlineSmall)
            Text(
                "${creature.form?.displayName ?: creature.lineage?.name.orEmpty()} · ${ageDays(creature)} j",
                style = MaterialTheme.typography.bodyMedium,
            )
            CreaturePlaceholder(creature, state.weather, onPet = { vm.dismissMessage(); vm.pet() })
            creature.heirloom?.let {
                Text("Il garde ${souvenirLabel(it)}, trouvé sur une tombe.", style = MaterialTheme.typography.bodySmall)
            }
            if (creature.traits.isNotEmpty() || creature.scar != null) {
                Text(
                    (creature.traits.map { traitLabel(it.trait) } +
                        listOfNotNull(creature.scar?.let { "cicatrice : ${traitLabel(it)}" })).joinToString(" · "),
                    style = MaterialTheme.typography.bodyMedium,
                    fontStyle = FontStyle.Italic,
                )
            }
            if (creature.illnesses.isNotEmpty()) {
                Text(
                    creature.illnesses.keys.joinToString(" · ") { illnessLabel(it) },
                    color = Color(0xFF4E8A3A),
                    style = MaterialTheme.typography.bodyMedium,
                )
            }
            if (creature.distress >= 48.0) {
                Text(
                    "Testament : « Je lègue mon caillou au caillou. »",
                    style = MaterialTheme.typography.bodyMedium,
                    fontStyle = FontStyle.Italic,
                )
            }
            Need.entries.forEach { Gauge(it, creature.needs[it]) }
            state.message?.let { msg ->
                Text(msg, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.secondary)
            }
            var feeding by rememberSaveable { mutableStateOf(false) }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(onClick = { vm.dismissMessage(); feeding = !feeding }) { Text("Nourrir") }
                Button(onClick = { vm.dismissMessage(); vm.wash() }) { Text("Laver") }
            }
            if (feeding) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FOODS.forEach { (action, label) ->
                        OutlinedButton(onClick = { feeding = false; vm.feed(action) }) {
                            Text(if (action == ActionType.FEED_ODD) oddFoodLabel(creature.lineage) else label)
                        }
                    }
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(onClick = { vm.dismissMessage(); vm.play() }) { Text("Jouer") }
                Button(onClick = { vm.dismissMessage(); vm.bed() }, enabled = !creature.asleep) { Text("Coucher") }
                // Toujours proposé : soigner sans raison est une réaction, pas une erreur.
                OutlinedButton(onClick = { vm.dismissMessage(); vm.heal() }) { Text("Soigner") }
            }
            Text("Touche-le pour le caresser.", style = MaterialTheme.typography.bodySmall)
        }

        if (state.loaded) Cemetery(state.cemetery)
        if (state.loaded) ReminderSettingsPanel(vm)
        if (state.loaded) ClimatePanel(vm)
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

@Composable
private fun CreaturePlaceholder(c: Creature, weather: Weather?, onPet: () -> Unit) {
    Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
        CreatureArt(c, Modifier.size(200.dp).clickable(onClick = onPet))
        if (c.asleep) {
            Text("Zzz", fontSize = 28.sp, modifier = Modifier.align(Alignment.TopEnd).padding(end = 48.dp))
        }
        // Accessoires selon la météo : écharpe au froid, parapluie sous la pluie, éventail en canicule.
        val accessories = buildList {
            if (weather != null && weather.tempC < Tuning.DEFAULT.coldBelowC) add("🧣")
            if (weather != null && weather.isWet) add("☂️")
            if (weather != null && weather.tempC > Tuning.DEFAULT.heatAboveC) add("🪭")
            if (Illness.RHUME in c.illnesses) add("🤧")
            if (Illness.COUP_DE_CHALEUR in c.illnesses) add("🥵")
        }
        if (accessories.isNotEmpty()) {
            Text(
                accessories.joinToString(" "),
                fontSize = 28.sp,
                modifier = Modifier.align(Alignment.BottomEnd).padding(end = 40.dp),
            )
        }
    }
}

/** Fenêtre météo : temps, température, saison, et le phénomène absurde du moment. */
@Composable
private fun WeatherCard(w: Weather) {
    Card(modifier = Modifier.fillMaxWidth()) {
        Column(Modifier.padding(horizontal = 16.dp, vertical = 10.dp)) {
            Text(
                "${skyLabel(w.sky)} · ${"%.0f".format(Locale.FRANCE, w.tempC)} °C · ${seasonLabel(w.season)}",
                style = MaterialTheme.typography.bodyMedium,
            )
            w.oddity?.let {
                Text(oddityLabel(it), style = MaterialTheme.typography.bodySmall, fontStyle = FontStyle.Italic)
            }
        }
    }
}

private val FOODS = listOf(ActionType.FEED_MEAL to "Repas", ActionType.FEED_TREAT to "Friandise", ActionType.FEED_ODD to "")

/** L'aliment bizarre propre à chaque espèce. */
private fun oddFoodLabel(lineage: Lineage?): String = when (lineage) {
    Lineage.BULBE -> "Plancton en poudre"
    Lineage.PLUMO -> "Miette d'origine contrôlée"
    Lineage.MOTTE -> "Un caillou"
    else -> "Truc bizarre"
}

/** À l'éclosion, le joueur donne un nom. */
@Composable
private fun NameDialog(onName: (String) -> Unit) {
    var name by rememberSaveable { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = {},
        title = { Text("Il est sorti de l'œuf") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("A regardé autour. N'a pas été impressionné. Comment s'appelle-t-il ?")
                OutlinedTextField(value = name, onValueChange = { name = it.take(20) }, singleLine = true)
            }
        },
        confirmButton = {
            TextButton(onClick = { onName(name) }, enabled = name.isNotBlank()) { Text("C'est son nom") }
        },
    )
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

    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        OutlinedButton(onClick = { vm.debugAdvance(Duration.ofMinutes(10)) }) { Text("+10 min") }
        OutlinedButton(onClick = { vm.debugAdvance(Duration.ofDays(1)) }) { Text("+1 j") }
    }

    state.creature?.let { c ->
        Mono("lignée ${c.lineage}  phase ${c.phase}  forme ${c.form}  rôle ${c.role}")
        Mono("né ${c.bornAt?.format() ?: "-"}  départ ${c.elderDeathAt?.format() ?: "-"}")
        Mono("score phase %.1f  négligence %.1f h  actions %s".format(
            Locale.ROOT, c.phaseStats.careScore, c.phaseStats.neglectHours, c.phaseStats.actions,
        ))
        Mono("détresse %.2f  vides %s  maladies %s".format(
            Locale.ROOT, c.distress, c.emptySince.keys, c.illnesses.keys,
        ))
        Mono("traits ${c.traits.map { it.trait }}  cicatrice ${c.scar ?: "-"}  rappels ignorés ${c.ignoredReminders}")
        Mono("guérison seule ${c.selfCureAt.mapValues { it.value.format() }}  au frais depuis ${c.coolSince?.format() ?: "-"}")
        state.weather?.let { w -> Mono("météo %s %.1f °C %s %s".format(Locale.ROOT, w.sky, w.tempC, w.season, w.oddity ?: "")) }
        Need.entries.forEach { need -> Mono("%-7s %8.3f".format(Locale.ROOT, need.name, c.needs[need])) }
        Mono("endormi ${c.asleep} (${c.sleepKind ?: "-"}) jusqu'à ${c.sleepUntil?.format() ?: "-"}")
        Mono("lastUpdate ${c.lastUpdate.format()}")
    }
    if (state.debugSummaries.isNotEmpty()) {
        Spacer(Modifier.height(4.dp))
        Text("Bilans journaliers", style = MaterialTheme.typography.titleSmall)
        state.debugSummaries.forEach { d ->
            Mono("${d.day}  soin ${d.careScore?.let { "%.0f".format(Locale.ROOT, it) } ?: "…"}  " +
                "négl. ${d.neglectHours?.let { "%.1f".format(Locale.ROOT, it) } ?: "…"} h  visites ${d.visits}  ${d.counts}")
        }
    }
    if (state.debugEvents.isNotEmpty()) {
        Spacer(Modifier.height(4.dp))
        Text("Derniers événements", style = MaterialTheme.typography.titleSmall)
        state.debugEvents.forEach { e -> Mono("${Instant.ofEpochMilli(e.at).format()}  ${e.type}  ${e.payloadJson}") }
    }
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        OutlinedButton(onClick = vm::debugReset) { Text("Tout effacer") }
    }
    if (state.creature == null || state.creature.phase == Phase.DEAD || state.creature.phase == Phase.EGG) {
        Text("Bébé éclos tout de suite :", style = MaterialTheme.typography.bodySmall)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf(Lineage.BULBE, Lineage.PLUMO, Lineage.MOTTE).forEach { l ->
                OutlinedButton(onClick = { vm.debugReset(); vm.debugCreate(l) }) { Text(l.name.lowercase()) }
            }
        }
    }
}

@Composable
private fun ReminderSettingsPanel(vm: GameViewModel) {
    val prefs by vm.reminderPrefs.collectAsStateWithLifecycle()
    HorizontalDivider()
    Text("Notifications", style = MaterialTheme.typography.titleSmall)
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text("Faim ou propreté qui urge", modifier = Modifier.weight(1f))
        Switch(checked = prefs.needs, onCheckedChange = vm::setNeedReminders)
    }
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text("Détresse (même la nuit)", modifier = Modifier.weight(1f))
        Switch(checked = prefs.distress, onCheckedChange = vm::setDistressReminders)
    }
    Text("3 par jour au plus, jamais entre 22 h et 8 h.", style = MaterialTheme.typography.bodySmall)
}

/** Les saisons suivent l'hémisphère du joueur (météo simulée, pas la vraie). */
@Composable
private fun ClimatePanel(vm: GameViewModel) {
    val hemisphere by vm.hemisphere.collectAsStateWithLifecycle()
    HorizontalDivider()
    Text("Météo", style = MaterialTheme.typography.titleSmall)
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text("Hémisphère : ${hemisphereLabel(hemisphere)}", modifier = Modifier.weight(1f))
        Switch(
            checked = hemisphere == Hemisphere.SOUTH,
            onCheckedChange = { vm.setHemisphere(if (it) Hemisphere.SOUTH else Hemisphere.NORTH) },
        )
    }
    Text("Au sud, l'été tombe en janvier.", style = MaterialTheme.typography.bodySmall)
}

/** Android 13 et plus : la permission est demandée une fois qu'il y a une créature éclose. */
@Composable
private fun NotificationPermission() {
    if (Build.VERSION.SDK_INT < 33) return
    val context = LocalContext.current
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {}
    LaunchedEffect(Unit) {
        val granted = ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) ==
            PackageManager.PERMISSION_GRANTED
        if (!granted) launcher.launch(Manifest.permission.POST_NOTIFICATIONS)
    }
}

@Composable
private fun Mono(text: String) {
    Text(text, fontFamily = FontFamily.Monospace, style = MaterialTheme.typography.bodySmall)
}

private fun Instant.format(): String = atZone(ZoneId.systemDefault()).format(TIME)
