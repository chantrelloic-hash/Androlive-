package app.androlive.game

import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.hapticfeedback.HapticFeedback
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.unit.dp
import app.androlive.game.art.Reaction
import app.androlive.game.art.ReactionCue
import app.androlive.game.art.Touch
import kotlinx.coroutines.delay

/** La zone de la scène où se tient la créature, en fraction de la scène. */
private fun onCreature(x: Float, y: Float): Boolean = x in 0.2f..0.8f && y in 0.25f..0.97f

/**
 * Le toucher de la créature : une pichenette la fait sursauter, glisser le doigt la caresse
 * (une caresse par geste, comme le bouton). Le doigt est suivi du regard. Un geste qui commence
 * hors de la créature est laissé au défilement de la page.
 */
fun Modifier.creatureTouch(
    touch: MutableState<Touch?>,
    haptics: () -> HapticFeedback?,
    onPoke: () -> Unit,
    onPet: () -> Unit,
): Modifier = pointerInput(Unit) {
    val slop = 12.dp.toPx()
    val petAfter = 140.dp.toPx()
    val tickEvery = 36.dp.toPx()
    awaitEachGesture {
        val down = awaitFirstDown()
        val fx = down.position.x / size.width
        val fy = down.position.y / size.height
        if (!onCreature(fx, fy)) return@awaitEachGesture
        touch.value = Touch(fx, fy, stroking = false)
        var travelled = 0f
        var sinceTick = 0f
        var stroking = false
        var petted = false
        var cancelled = false
        while (true) {
            val event = awaitPointerEvent()
            val change = event.changes.firstOrNull { it.id == down.id } ?: break
            if (!change.pressed) {
                cancelled = change.isConsumed // un élément par-dessus (le portrait) a pris le toucher
                break
            }
            val step = (change.position - change.previousPosition).getDistance()
            travelled += step
            if (travelled > slop) stroking = true
            if (stroking) {
                change.consume()
                sinceTick += step
                if (sinceTick >= tickEvery) {
                    sinceTick = 0f
                    haptics()?.performHapticFeedback(HapticFeedbackType.SegmentFrequentTick)
                }
                if (!petted && travelled >= petAfter) {
                    petted = true
                    onPet()
                }
            }
            touch.value = Touch(
                (change.position.x / size.width).coerceIn(0f, 1f),
                (change.position.y / size.height).coerceIn(0f, 1f),
                stroking,
            )
        }
        touch.value = null
        if (!stroking && !cancelled) {
            haptics()?.performHapticFeedback(HapticFeedbackType.ContextClick)
            onPoke()
        }
    }
}

/** Les vibrations qui accompagnent chaque réaction. */
@Composable
fun ReactionHaptics(cue: ReactionCue?, enabled: Boolean) {
    val haptic = LocalHapticFeedback.current
    val on by rememberUpdatedState(enabled)
    LaunchedEffect(cue?.id) {
        val reaction = cue?.reaction ?: return@LaunchedEffect
        if (!on) return@LaunchedEffect
        suspend fun ticks(type: HapticFeedbackType, count: Int, gapMs: Long) = repeat(count) {
            haptic.performHapticFeedback(type)
            delay(gapMs)
        }
        when (reaction) {
            Reaction.EAT -> ticks(HapticFeedbackType.SegmentTick, 4, 180) // il mâche
            Reaction.WASH -> ticks(HapticFeedbackType.SegmentFrequentTick, 8, 70) // ça frotte
            Reaction.PLAY -> ticks(HapticFeedbackType.Confirm, 2, 300) // deux sauts
            Reaction.LOVE -> ticks(HapticFeedbackType.SegmentFrequentTick, 10, 55) // il ronronne
            Reaction.HEAL -> haptic.performHapticFeedback(HapticFeedbackType.Confirm)
            Reaction.REFUSE -> haptic.performHapticFeedback(HapticFeedbackType.Reject)
            Reaction.YAWN -> haptic.performHapticFeedback(HapticFeedbackType.GestureEnd)
            Reaction.TICKLE -> ticks(HapticFeedbackType.SegmentTick, 6, 90) // il gigote
            Reaction.POKE, Reaction.PURR -> Unit // déjà vibré au toucher
        }
    }
}
