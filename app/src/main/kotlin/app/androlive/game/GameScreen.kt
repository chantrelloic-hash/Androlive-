package app.androlive.game

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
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
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Surface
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
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.repeatOnLifecycle
import app.androlive.game.art.Ambience
import app.androlive.game.art.CreatureStage
import app.androlive.game.art.Touch
import app.androlive.game.art.Glyph
import app.androlive.game.art.GlyphIcon
import app.androlive.game.art.lookOf
import app.androlive.sim.ActionType
import app.androlive.sim.Creature
import app.androlive.sim.Hemisphere
import app.androlive.sim.Illness
import app.androlive.sim.Weather
import app.androlive.sim.Lineage
import app.androlive.sim.Need
import app.androlive.sim.Phase
import app.androlive.sim.Role
import app.androlive.sim.Lodger
import app.androlive.sim.Tier
import app.androlive.sim.Tuning
import kotlinx.coroutines.delay
import java.time.Duration
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

private const val TICK_MS = 30_000L
private const val BUBBLE_MS = 7_000L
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
            .background(MaterialTheme.colorScheme.background)
            .safeDrawingPadding()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        val creature = state.creature
        val ambience = Ambience(localHour(state.now), state.weather)
        var page by rememberSaveable { mutableStateOf(Page.GAME) }
        when (page) {
            Page.CODEX -> { CodexPage(state.codex, onBack = { page = Page.GAME }); return@Column }
            Page.FAMILY -> {
                FamilyPage(state.cemetery + state.members.filter { it.phase != Phase.DEAD }, onBack = { page = Page.GAME })
                return@Column
            }
            Page.GAME -> Unit
        }
        state.journal?.let { lines -> JournalCard(lines, onDismiss = vm::dismissJournal) }
        if (state.members.size > 1) MemberSwitch(state, vm)

        if (creature != null && creature.phase == Phase.EGG) {
            if (creature.lineage == null) EggChoice(onChoose = vm::chooseEgg) else EggWaiting(creature, state.now, ambience)
        } else if (creature != null && creature.phase == Phase.DEAD) {
            GraveScreen(creature, state.newEggAt, state.now, ambience, onTakeEgg = vm::takeEgg)
        } else if (creature != null) {
            NotificationPermission()
            Living(creature, state, ambience, vm)
            state.lodger?.let { LodgerCard(it, vm) }
        }
        // À l'éclosion (la première, ou celle de l'enfant), le joueur donne un nom.
        state.members.firstOrNull { it.phase != Phase.EGG && it.phase != Phase.DEAD && it.name.isBlank() }?.let { c ->
            NameDialog(onName = { vm.name(c.id, it) })
        }

        if (state.loaded) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(onClick = { page = Page.CODEX }) { Text("Carnet (${state.codex.size}/18)") }
                OutlinedButton(onClick = { page = Page.FAMILY }) { Text("La lignée") }
            }
        }
        if (state.loaded) MorePanel(state, vm)
    }
}

@Composable
private fun Living(creature: Creature, state: GameUiState, ambience: Ambience, vm: GameViewModel) {
    val look = lookOf(creature, state.weather)
    // Nom et forme au-dessus de la scène.
    Row(verticalAlignment = Alignment.Bottom) {
        Text(
            creature.name.ifBlank { "…" },
            style = MaterialTheme.typography.headlineMedium,
            fontWeight = FontWeight.Bold,
            modifier = Modifier.weight(1f),
        )
        Text(
            "${creature.form?.displayName ?: creature.lineage?.name.orEmpty()} · ${ageDays(creature)} j",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
    // La scène : décor, météo, créature. Glisser le doigt la caresse, une pichenette la fait sursauter.
    val prefs by vm.voicePrefs.collectAsStateWithLifecycle()
    val haptic = LocalHapticFeedback.current
    val touch = remember { mutableStateOf<Touch?>(null) }
    val hapticsOn by rememberUpdatedState(prefs.haptics)
    ReactionHaptics(state.cue, prefs.haptics)
    // La bulle s'efface toute seule au bout de quelques secondes.
    state.message?.let { msg ->
        LaunchedEffect(msg) {
            delay(BUBBLE_MS)
            vm.dismissMessage()
        }
    }
    Box(
        Modifier
            .fillMaxWidth()
            .height(340.dp)
            .clip(RoundedCornerShape(28.dp))
            .creatureTouch(touch, { haptic.takeIf { hapticsOn } }, onPoke = vm::poke, onPet = vm::pet),
    ) {
        CreatureStage(look, ambience, state.cue, Modifier.fillMaxSize(), touch)
        state.weather?.let { w ->
            Pill(
                "${skyLabel(w.sky)} · ${"%.0f".format(Locale.FRANCE, w.tempC)} °C",
                Modifier.align(Alignment.TopStart).padding(12.dp),
            )
        }
        (if (state.thinking) "…" else state.message)?.let { msg ->
            SpeechBubble(msg, Modifier.align(Alignment.TopEnd).padding(top = 48.dp, end = 12.dp, start = 64.dp))
        }
        // L'autre membre du foyer, dans un coin de la scène : le toucher le choisit.
        state.members.firstOrNull { it.id != creature.id && it.phase != Phase.DEAD }?.let { other ->
            MemberPortrait(
                other,
                96.dp,
                Modifier.align(Alignment.BottomStart).padding(8.dp).clickable { vm.dismissMessage(); vm.select(other.role) },
            )
        }
    }
    TalkBar(state, vm)
    state.weather?.oddity?.let {
        Text(oddityLabel(it), style = MaterialTheme.typography.bodySmall, fontStyle = FontStyle.Italic)
    }
    StatusLines(creature)

    // Jauges en 2 × 2.
    val tiers = Need.entries.map { it to Tuning.DEFAULT.tierOf(creature.needs[it]) }
    tiers.chunked(2).forEach { row ->
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            row.forEach { (need, tier) -> NeedChip(need, tier, Modifier.weight(1f)) }
        }
    }

    // Barre d'actions.
    var feeding by rememberSaveable { mutableStateOf(false) }
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
        ActionButton("Nourrir", Glyph.BOWL, Color(0xFFE59A3C), { vm.dismissMessage(); feeding = !feeding }, selected = feeding)
        ActionButton("Laver", Glyph.SOAP, Color(0xFF4FA7E0), { vm.dismissMessage(); feeding = false; vm.wash() })
        ActionButton("Jouer", Glyph.BALL, Color(0xFFF0607E), { vm.dismissMessage(); feeding = false; vm.play() })
        ActionButton("Coucher", Glyph.MOON, Color(0xFF6A6FC8), { vm.dismissMessage(); feeding = false; vm.bed() }, enabled = !creature.asleep)
        // Toujours proposé : soigner sans raison est une réaction, pas une erreur.
        ActionButton("Soigner", Glyph.CROSS, Color(0xFF3FAE8A), { vm.dismissMessage(); feeding = false; vm.heal() })
    }
    AnimatedVisibility(feeding) {
        Surface(shape = RoundedCornerShape(20.dp), color = MaterialTheme.colorScheme.surface, shadowElevation = 1.dp) {
            Row(Modifier.fillMaxWidth().padding(vertical = 10.dp), horizontalArrangement = Arrangement.SpaceEvenly) {
                FOODS.forEach { (action, label, glyph) ->
                    ActionButton(
                        if (action == ActionType.FEED_ODD) oddFoodLabel(creature.lineage) else label,
                        glyph,
                        Color(0xFFE59A3C),
                        { feeding = false; vm.feed(action) },
                        modifier = Modifier.width(104.dp),
                    )
                }
            }
        }
    }
    Text(
        "Glisse le doigt sur lui pour le caresser. Une pichenette le fait sursauter ; trois, il rit.",
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.fillMaxWidth(),
        textAlign = TextAlign.Center,
    )
}

/** Traits, cicatrice, maladies, souvenir, testament : ce qui se lit plutôt que se voit. */
@Composable
private fun StatusLines(creature: Creature) {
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
    creature.familyTrait?.let {
        Text("De famille : ${traitLabel(it).lowercase()}, en plus doux.", style = MaterialTheme.typography.bodySmall)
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
}

/** Le colocataire de passage : seulement faim et humeur ; il ne meurt jamais. */
@Composable
private fun LodgerCard(lodger: Lodger, vm: GameViewModel) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.secondaryContainer),
        shape = RoundedCornerShape(24.dp),
    ) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text("En visite : ${lodgerName(lodger.kind)}", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
            Text(
                "Faim : ${tierLabel(Tuning.DEFAULT.tierOf(lodger.hunger))} · Humeur : ${tierLabel(Tuning.DEFAULT.tierOf(lodger.mood))}",
                style = MaterialTheme.typography.bodyMedium,
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(onClick = { vm.lodgerAct(ActionType.FEED_MEAL) }) { Text("Le nourrir") }
                OutlinedButton(onClick = { vm.lodgerAct(ActionType.PLAY) }) { Text("Jouer avec") }
            }
        }
    }
}

/** Parent et enfant : on choisit à qui s'adressent les actions. */
@Composable
private fun MemberSwitch(state: GameUiState, vm: GameViewModel) {
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        state.members.filter { it.phase != Phase.DEAD }.forEach { m ->
            val label = m.name.ifBlank { if (m.phase == Phase.EGG) "L'œuf" else "Le petit" } +
                if (m.role == Role.CHILD) " (petit)" else ""
            if (m.id == state.creature?.id) {
                Button(onClick = {}) { Text(label) }
            } else {
                OutlinedButton(onClick = { vm.dismissMessage(); vm.select(m.role) }) { Text(label) }
            }
        }
    }
}

/** Réglages, cimetière et debug, repliés sous la partie. */
@Composable
private fun MorePanel(state: GameUiState, vm: GameViewModel) {
    var open by rememberSaveable { mutableStateOf(false) }
    HorizontalDivider()
    TextButton(onClick = { open = !open }) {
        GlyphIcon(Glyph.GEAR, MaterialTheme.colorScheme.primary, size = 18.dp)
        Spacer(Modifier.width(8.dp))
        Text(if (open) "Masquer les réglages" else "Réglages, cimetière, debug")
    }
    if (!open) return
    Cemetery(state.cemetery)
    VoicePanel(state, vm)
    ReminderSettingsPanel(vm)
    ClimatePanel(vm)
    DebugPanel(state, vm)
}

@Composable
private fun JournalCard(lines: List<String>, onDismiss: () -> Unit) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer),
        shape = RoundedCornerShape(24.dp),
    ) {
        Column(Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text("Pendant ton absence", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
            lines.forEach { Text("• $it", style = MaterialTheme.typography.bodyMedium) }
            TextButton(onClick = onDismiss, modifier = Modifier.align(Alignment.End)) { Text("OK") }
        }
    }
}

/** Heure locale du jeu (décalage de debug compris), de 0 à 24. */
private fun localHour(now: Instant?): Float {
    val t = (now ?: Instant.now()).atZone(ZoneId.systemDefault()).toLocalTime()
    return t.hour + t.minute / 60f
}

private val FOODS = listOf(
    Triple(ActionType.FEED_MEAL, "Repas", Glyph.BOWL),
    Triple(ActionType.FEED_TREAT, "Friandise", Glyph.CANDY),
    Triple(ActionType.FEED_ODD, "", Glyph.ODD),
)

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
        OutlinedButton(onClick = vm::debugLayEgg) { Text("Pondre un œuf") }
    }
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        OutlinedButton(onClick = vm::debugLodger) { Text("Un visiteur") }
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
