package app.androlive.game.art

import androidx.compose.foundation.Canvas
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.snapshots.Snapshot
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier

/** Une réaction à jouer ; [id] change à chaque action, même répétée. */
data class ReactionCue(val reaction: Reaction, val id: Long)

/**
 * Le temps d'animation en secondes, mis à jour à chaque image tant que l'écran est affiché.
 * Lu seulement dans les lambdas de dessin : seule la phase de dessin se refait, pas la composition.
 */
@Composable
fun rememberAnimationClock(): State<Float> {
    val time = remember { mutableFloatStateOf(0f) }
    LaunchedEffect(Unit) {
        val start = withFrameNanos { it }
        while (true) {
            withFrameNanos { time.floatValue = (it - start) / 1_000_000_000f }
        }
    }
    return time
}

/** La scène complète : décor, puis la créature animée posée sur le sol. */
@Composable
fun CreatureStage(look: Look, ambience: Ambience, cue: ReactionCue?, modifier: Modifier = Modifier) {
    val clock = rememberAnimationClock()
    val startedAt = remember(cue?.id) { Snapshot.withoutReadObservation { clock.value } }
    Canvas(modifier) {
        val t = clock.value
        drawScene(ambience, t)
        val pose = poseAt(t, look, cue?.reaction, t - startedAt)
        creatureBox { drawCreature(look, pose) }
    }
}

/** Œuf animé dans son décor. */
@Composable
fun EggStage(lineage: app.androlive.sim.Lineage?, ambience: Ambience?, wobbleId: Int, crack: Float, modifier: Modifier = Modifier) {
    val clock = rememberAnimationClock()
    val wobbleAt = remember(wobbleId) { if (wobbleId == 0) -10f else Snapshot.withoutReadObservation { clock.value } }
    Canvas(modifier) {
        val t = clock.value
        if (ambience != null) drawScene(ambience, t)
        val since = t - wobbleAt
        val wobble = if (since in 0f..0.8f) 1f - since / 0.8f else 0f
        if (ambience != null) creatureBox { drawEgg(lineage, t, wobble, crack) }
        else inUnits((size.width - size.minDimension) / 2, (size.height - size.minDimension) / 2, size.minDimension) {
            drawEgg(lineage, t, wobble, crack)
        }
    }
}

/** La tombe dans son décor. */
@Composable
fun GraveStage(lineage: app.androlive.sim.Lineage?, ambience: Ambience, withEgg: Boolean, modifier: Modifier = Modifier) {
    val clock = rememberAnimationClock()
    Canvas(modifier) {
        val t = clock.value
        drawScene(ambience, t)
        creatureBox { drawGrave(lineage, t, withEgg) }
    }
}
