package app.androlive.game

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import app.androlive.game.art.Ambience
import app.androlive.game.art.EggStage
import app.androlive.sim.Creature
import app.androlive.sim.Lineage
import java.time.Duration
import java.time.Instant

/**
 * Le choix d'espèce se fait en choisissant un œuf parmi trois, chacun avec un indice visuel,
 * sans afficher le nom de l'espèce (DESIGN.md, Œuf et éclosion).
 */
@Composable
fun EggChoice(onChoose: (Lineage) -> Unit) {
    Text(
        "Trois œufs t'attendent. Un seul repartira avec toi.",
        style = MaterialTheme.typography.titleLarge,
        fontWeight = FontWeight.Bold,
    )
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        EGGS.forEach { egg ->
            var taps by remember { mutableIntStateOf(0) }
            Surface(
                shape = RoundedCornerShape(24.dp),
                color = MaterialTheme.colorScheme.surface,
                shadowElevation = 1.dp,
                modifier = Modifier.weight(1f).clickable { onChoose(egg.lineage) },
            ) {
                Column(Modifier.padding(vertical = 12.dp, horizontal = 6.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                    EggStage(egg.lineage, null, taps, 0f, Modifier.size(96.dp))
                    Text(egg.hint, style = MaterialTheme.typography.bodySmall, textAlign = TextAlign.Center)
                }
            }
        }
    }
    Text(
        "Touche celui que tu veux. Il éclora dans 30 minutes, même si tu fermes l'app.",
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
}

/** L'œuf choisi, en attendant l'éclosion. Le toucher le fait tanguer, mais n'accélère rien. */
@Composable
fun EggWaiting(egg: Creature, now: Instant?, ambience: Ambience) {
    var taps by remember { mutableIntStateOf(0) }
    val lineage = egg.lineage ?: return
    val left = egg.hatchAt?.let { at -> now?.let { Duration.between(it, at) } }
    // Les fissures apparaissent dans les 10 dernières minutes.
    val crack = when {
        left == null || left.isNegative -> 1f
        else -> (1f - left.toSeconds() / 600f).coerceIn(0f, 1f)
    }
    Box(
        Modifier
            .fillMaxWidth()
            .height(340.dp)
            .clip(RoundedCornerShape(28.dp))
            .clickable { taps++ },
    ) {
        EggStage(lineage, ambience, taps, crack, Modifier.fillMaxSize())
        if (taps > 0) {
            SpeechBubble(
                EGG_REACTIONS.getValue(lineage)[(taps - 1) % 3],
                Modifier.align(Alignment.TopCenter).padding(16.dp),
            )
        }
    }
    Text(
        if (left == null || left.isNegative) "Ça bouge…" else "Éclosion dans ${left.toMinutes() + 1} min.",
        style = MaterialTheme.typography.titleMedium,
        modifier = Modifier.fillMaxWidth(),
        textAlign = TextAlign.Center,
    )
}

private data class EggOption(val lineage: Lineage, val hint: String)

private val EGGS = listOf(
    EggOption(Lineage.BULBE, "Humide, il goutte"),
    EggOption(Lineage.PLUMO, "Il glousse"),
    EggOption(Lineage.MOTTE, "Terreux, une herbe pousse"),
)

private val EGG_REACTIONS = mapOf(
    Lineage.BULBE to listOf("Une goutte tombe. Puis une autre.", "L'œuf fait « bloup ».", "La flaque s'agrandit, l'air de rien."),
    Lineage.PLUMO to listOf("L'œuf glousse.", "Il tremble par à-coups, très vexé.", "« Cot. » Juste « cot »."),
    Lineage.MOTTE to listOf("Rien. Puis, très lentement, rien.", "Le brin d'herbe s'incline poliment.", "Un peu de terre tombe."),
)
