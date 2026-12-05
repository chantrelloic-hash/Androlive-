package app.androlive.game

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.draw.clip
import app.androlive.game.art.Ambience
import app.androlive.game.art.GraveStage
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import app.androlive.sim.Creature
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

private val HOUR = DateTimeFormatter.ofPattern("EEEE HH 'h'", Locale.FRANCE)

/** L'écran de tombe : nom, forme, âge, épitaphe, stats ; puis l'œuf posé dessus au prochain 7 h. */
@Composable
fun GraveScreen(dead: Creature, newEggAt: Instant?, now: Instant?, ambience: Ambience, onTakeEgg: () -> Unit) {
    val ready = newEggAt != null && now != null && !now.isBefore(newEggAt)
    GraveStage(
        dead.lineage,
        ambience,
        withEgg = ready,
        modifier = Modifier.fillMaxWidth().height(300.dp).clip(RoundedCornerShape(28.dp)),
    )
    Card(Modifier.fillMaxWidth(), shape = RoundedCornerShape(24.dp)) {
        Column(
            Modifier.fillMaxWidth().padding(20.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text(dead.name.ifBlank { "Sans nom" }, style = MaterialTheme.typography.headlineSmall)
            Text(
                "${dead.form?.displayName ?: dead.lineage?.name.orEmpty()} · ${ageDays(dead)} jours · génération ${dead.generation}",
                style = MaterialTheme.typography.bodyMedium,
            )
            Text(epitaph(dead), fontStyle = FontStyle.Italic, textAlign = TextAlign.Center)
            HorizontalDivider()
            graveStats(dead).forEach { Text(it, style = MaterialTheme.typography.bodySmall) }
        }
    }
    if (ready) {
        Text("Ce matin, un œuf est apparu sur la tombe.", style = MaterialTheme.typography.titleMedium)
        Text("Il porte ${souvenirLabel(souvenirFor(dead))}.", style = MaterialTheme.typography.bodyMedium)
        Button(onClick = onTakeEgg) { Text("Prendre l'œuf") }
    } else if (newEggAt != null) {
        Text(
            "La tombe reste seule cette nuit. Reviens ${newEggAt.atZone(ZoneId.systemDefault()).format(HOUR)}.",
            style = MaterialTheme.typography.bodyMedium,
        )
    }
}

/** Le cimetière, replié par défaut : une ligne par tombe. */
@Composable
fun Cemetery(graves: List<Creature>) {
    if (graves.isEmpty()) return
    var open by rememberSaveable { mutableStateOf(false) }
    HorizontalDivider()
    TextButton(onClick = { open = !open }) {
        Text(if (open) "Fermer le cimetière" else "Cimetière (${graves.size})")
    }
    if (!open) return
    graves.forEach { g ->
        Column(Modifier.padding(vertical = 4.dp)) {
            Text(
                "${g.name.ifBlank { "Sans nom" }} · ${g.form?.displayName ?: g.lineage?.name.orEmpty()} · ${ageDays(g)} j",
                style = MaterialTheme.typography.bodyMedium,
            )
            Text(epitaph(g), style = MaterialTheme.typography.bodySmall, fontStyle = FontStyle.Italic)
        }
    }
}
