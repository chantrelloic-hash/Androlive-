package app.androlive.game

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.unit.dp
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
    Text("Trois œufs t'attendent. Un seul repartira avec toi.", style = MaterialTheme.typography.titleMedium)
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
        EGGS.forEach { egg ->
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier.clickable { onChoose(egg.lineage) },
            ) {
                Canvas(Modifier.size(96.dp)) { drawEgg(egg.lineage) }
                Text(egg.hint, style = MaterialTheme.typography.bodySmall)
            }
        }
    }
    Text("Touche celui que tu veux. Il éclora dans 30 minutes, même si tu fermes l'app.", style = MaterialTheme.typography.bodySmall)
}

/** L'œuf choisi, en attendant l'éclosion. Le toucher fait réagir, mais n'accélère rien. */
@Composable
fun EggWaiting(egg: Creature, now: Instant?) {
    var taps by remember { mutableIntStateOf(0) }
    val lineage = egg.lineage ?: return
    Canvas(
        Modifier
            .size(160.dp)
            .clickable { taps++ },
    ) { drawEgg(lineage, wobble = taps % 2 == 1) }
    val left = egg.hatchAt?.let { at -> now?.let { Duration.between(it, at) } }
    Text(
        if (left == null || left.isNegative) "Ça bouge…" else "Éclosion dans ${left.toMinutes() + 1} min.",
        style = MaterialTheme.typography.bodyMedium,
    )
    if (taps > 0) Text(EGG_REACTIONS.getValue(lineage)[(taps - 1) % 3], style = MaterialTheme.typography.bodySmall)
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

private fun DrawScope.drawEgg(lineage: Lineage, wobble: Boolean = false) {
    val w = size.width * 0.6f
    val h = size.height * 0.8f
    val shift = if (wobble) size.width * 0.04f else 0f
    val topLeft = Offset(center.x - w / 2 + shift, center.y - h / 2)
    val shell = when (lineage) {
        Lineage.BULBE -> Color(0xFFCFE6F2)
        Lineage.PLUMO -> Color(0xFFFFF1C7)
        else -> Color(0xFFB59B7C)
    }
    drawOval(shell, topLeft, Size(w, h))
    when (lineage) {
        Lineage.BULBE -> {
            drawCircle(Color(0xFF8EC9E8), size.width * 0.03f, Offset(center.x + w * 0.2f, center.y + h * 0.52f))
            drawOval(Color(0x558EC9E8), Offset(center.x - w * 0.5f, center.y + h * 0.45f), Size(w, h * 0.12f))
        }
        Lineage.PLUMO -> drawLine(Color(0xFFE8C25A), Offset(center.x - w * 0.3f, center.y), Offset(center.x + w * 0.3f, center.y), 4f)
        else -> drawLine(
            Color(0xFF5BAE5B),
            Offset(center.x + shift, center.y - h / 2),
            Offset(center.x + w * 0.1f + shift, center.y - h * 0.7f),
            6f,
        )
    }
}
