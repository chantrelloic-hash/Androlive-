package app.androlive.game.art

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import app.androlive.sim.Illness
import kotlin.math.sin

private val INK = Color(0xFF231C2B)
private val BLUSH = Color(0xFFFF8FA3)
private val TEAR = Color(0xFF7CC8F2)
private val MOUTH = Color(0xFF7A2E3B)

/** Où et comment placer le visage sur un corps. */
internal data class FaceSpec(
    val cx: Float,
    val eyeY: Float,
    /** Demi-écart entre les yeux. */
    val gap: Float,
    val eyeR: Float,
    val mouthY: Float,
    val skin: Color,
    /** Bec à la place de la bouche (Plumo). */
    val beak: Color? = null,
    /** Peau sombre : les yeux ont un blanc autour. */
    val darkSkin: Boolean = false,
    /** Paupières toujours un peu tombantes (Monolithe). */
    val heavyLids: Boolean = false,
    /** Yeux jaunes qui luisent (Terrier hanté). */
    val glowEyes: Boolean = false,
    /** Décalage de l'œil gauche (Trouble : un œil qui flotte). */
    val leftEyeShift: Offset = Offset.Zero,
)

internal fun DrawScope.drawFace(f: FaceSpec, look: Look, pose: Pose) {
    val reaction = pose.reaction
    val awake = !look.asleep
    val r = f.eyeR

    // Joues.
    val heat = Illness.COUP_DE_CHALEUR in look.illnesses
    if (look.expression != Expression.MISERABLE || heat) {
        val alpha = (if (heat) 0.75f else 0.42f) * (1 - look.pallor * 0.8f)
        for (side in listOf(-1f, 1f)) {
            oval(if (heat) Color(0xFFFF5A4E) else BLUSH, f.cx + side * (f.gap + r * 0.7f), f.eyeY + r * 1.55f, r * 0.95f, r * 0.5f, alpha)
        }
    }

    for (side in listOf(-1f, 1f)) {
        val shift = if (side < 0) f.leftEyeShift else Offset.Zero
        val ex = f.cx + side * f.gap + shift.x
        val ey = f.eyeY + shift.y
        drawEye(f, look, pose, ex, ey, side)
        drawBrow(f, look, reaction, ex, ey, side)
    }

    if (f.beak != null) drawBeak(f, look, pose) else drawMouth(f, look, pose)

    // Rhume : nez rouge et goutte au nez.
    if (Illness.RHUME in look.illnesses) {
        val ny = (f.eyeY + f.mouthY) / 2 + r * 0.2f
        oval(Color(0xFFE85A5A), f.cx, ny, r * 0.55f, r * 0.42f)
        val drip = (pose.t * 0.4f) % 1f
        oval(TEAR, f.cx + r * 0.25f, ny + r * 0.5f + drip * r * 0.9f, r * 0.22f, r * (0.25f + drip * 0.2f), 0.85f)
    }

    // Larmes.
    if (awake && look.expression == Expression.MISERABLE) {
        val k = (pose.t * 0.5f) % 1f
        val x = f.cx + f.gap + r * 0.6f
        drawPath(dropPath(x, f.eyeY + r * 1.4f + k * r * 3.5f, r * 0.35f), TEAR, alpha = 1f - k)
    }

    // Bave quand il a faim.
    if (awake && look.hungry && reaction == null && f.beak == null) {
        val k = (sin(pose.t * 2.2f) + 1) / 2
        oval(TEAR, f.cx + r * 1.0f, f.mouthY + r * (0.6f + k * 0.5f), r * 0.22f, r * (0.3f + k * 0.25f), 0.9f)
    }

    // Sueur : chaleur, ou après avoir bien joué.
    if (heat || reaction == Reaction.PLAY) {
        val k = (pose.t * 0.8f) % 1f
        drawPath(dropPath(f.cx - f.gap - r * 2.2f, f.eyeY - r * 1.2f + k * r * 2f, r * 0.4f), TEAR, alpha = 1f - k * 0.7f)
    }
}

private fun DrawScope.drawEye(f: FaceSpec, look: Look, pose: Pose, ex: Float, ey: Float, side: Float) {
    val r = f.eyeR
    val ink = if (f.glowEyes) Color(0xFFFFE27A) else INK
    val lineW = r * 0.45f
    when {
        look.asleep -> {
            // Paupière en « ‿ » : il dort content.
            drawArc(INK, 10f, 160f, false, Offset(ex - r, ey - r * 0.9f), Size(r * 2, r * 1.4f), style = roundStroke(lineW))
            return
        }
        pose.reaction == Reaction.LOVE || pose.reaction == Reaction.HEAL || pose.reaction == Reaction.PURR -> {
            // « ^ » : yeux qui sourient.
            drawArc(INK, 200f, 140f, false, Offset(ex - r, ey - r * 0.2f), Size(r * 2, r * 1.6f), style = roundStroke(lineW))
            return
        }
        pose.reaction == Reaction.WASH || pose.reaction == Reaction.TICKLE -> {
            // « > < » : yeux plissés sous l'eau ou de rire.
            val p = Path().apply {
                moveTo(ex - side * r * 0.9f, ey - r * 0.7f)
                lineTo(ex + side * r * 0.5f, ey)
                lineTo(ex - side * r * 0.9f, ey + r * 0.7f)
            }
            drawPath(p, INK, style = roundStroke(lineW))
            return
        }
    }
    if (pose.reaction == Reaction.POKE) {
        // Yeux ronds de surprise, pupille minuscule.
        oval(Color.White, ex, ey, r * 1.05f, r * 1.15f)
        drawCircle(INK, r * 1.05f, Offset(ex, ey), style = roundStroke(lineW * 0.6f))
        oval(ink, ex, ey, r * 0.32f, r * 0.32f)
        return
    }
    var open = 1f - pose.blink
    if (look.tired || f.heavyLids) open *= 0.55f
    if (look.expression == Expression.MISERABLE) open *= 0.85f
    if (open < 0.18f) {
        line(INK, Offset(ex - r * 0.85f, ey + r * 0.3f), Offset(ex + r * 0.85f, ey + r * 0.3f), lineW)
        return
    }
    val rx = r * 0.82f
    val ry = r * 1.08f * open
    val cy = ey + r * 1.08f * (1 - open) * 0.6f
    val px = pose.lookX * r * 0.35f
    val py = pose.lookY * r * 0.3f
    if (f.darkSkin) oval(Color.White, ex + px * 0.3f, cy, rx * 1.35f, ry * 1.3f + r * 0.1f)
    oval(ink, ex + px, cy + py, rx, ry)
    if (f.glowEyes) {
        oval(INK, ex + px, cy + py, rx * 0.35f, ry * 0.7f)
        oval(Color(0xFFFFE27A), ex + px, cy + py, rx * 2.2f, ry * 2f, alpha = 0.18f)
    } else if (open > 0.45f) {
        oval(Color.White, ex + px - rx * 0.35f, cy + py - ry * 0.4f, r * 0.3f, r * 0.3f * open.coerceAtMost(1f))
        oval(Color.White, ex + px + rx * 0.35f, cy + py + ry * 0.35f, r * 0.14f, r * 0.14f, 0.9f)
    }
    if (look.tired || f.heavyLids) {
        // Paupière lourde : un trait plat au-dessus.
        line(f.skin.darker(0.5f), Offset(ex - rx * 1.1f, cy - ry), Offset(ex + rx * 1.1f, cy - ry), r * 0.35f)
    }
}

private fun DrawScope.drawBrow(f: FaceSpec, look: Look, reaction: Reaction?, ex: Float, ey: Float, side: Float) {
    val r = f.eyeR
    val y = ey - r * 1.75f
    val outer = Offset(ex + side * r * 1.0f, y)
    val inner = Offset(ex - side * r * 0.7f, y)
    val color = if (look.elder) Color(0xFFF2EEE8) else f.skin.darker(0.65f)
    val width = if (look.elder) r * 0.6f else r * 0.38f
    when {
        reaction == Reaction.REFUSE -> line(color, outer.copy(y = y - r * 0.5f), inner.copy(y = y + r * 0.4f), width)
        look.asleep -> if (look.elder) line(color, outer, inner, width)
        look.expression == Expression.SAD || look.expression == Expression.MISERABLE ->
            line(color, outer.copy(y = y + r * 0.35f), inner.copy(y = y - r * 0.45f), width)
        look.elder -> line(color, outer, inner, width)
    }
}

private fun DrawScope.drawMouth(f: FaceSpec, look: Look, pose: Pose) {
    val r = f.eyeR
    val x = f.cx
    val y = f.mouthY
    val w = r * 0.42f
    val ink = f.skin.darker(0.7f)
    when {
        pose.mouthOpen > 0.05f -> {
            val h = r * (0.35f + 1.3f * pose.mouthOpen)
            oval(MOUTH, x, y, r * 0.95f, h)
            oval(Color(0xFFE8737F), x, y + h * 0.45f, r * 0.6f, h * 0.4f)
        }
        pose.reaction == Reaction.POKE -> oval(MOUTH, x, y, r * 0.45f, r * 0.55f)
        pose.reaction == Reaction.PLAY || pose.reaction == Reaction.LOVE -> {
            // Grand sourire ouvert.
            drawArc(MOUTH, 0f, 180f, true, Offset(x - r * 1.3f, y - r * 0.9f), Size(r * 2.6f, r * 2.2f))
            oval(Color(0xFFE8737F), x, y + r * 0.6f, r * 0.7f, r * 0.35f)
        }
        look.asleep -> drawCircle(ink, r * 0.28f, Offset(x, y), style = roundStroke(w * 0.8f))
        pose.reaction == Reaction.REFUSE || look.expression == Expression.SAD ->
            drawArc(ink, 200f, 140f, false, Offset(x - r * 0.9f, y - r * 0.1f), Size(r * 1.8f, r * 1.3f), style = roundStroke(w))
        look.expression == Expression.MISERABLE -> {
            val p = Path().apply {
                moveTo(x - r * 1.1f, y + r * 0.3f)
                cubicTo(x - r * 0.6f, y - r * 0.3f, x - r * 0.3f, y - r * 0.3f, x, y + r * 0.1f)
                cubicTo(x + r * 0.3f, y - r * 0.3f, x + r * 0.6f, y - r * 0.3f, x + r * 1.1f, y + r * 0.3f)
            }
            drawPath(p, ink, style = roundStroke(w))
        }
        look.expression == Expression.HAPPY || pose.reaction == Reaction.HEAL || pose.reaction == Reaction.PURR ->
            drawArc(ink, 20f, 140f, false, Offset(x - r * 1.1f, y - r * 1.0f), Size(r * 2.2f, r * 1.5f), style = roundStroke(w))
        else ->
            drawArc(ink, 30f, 120f, false, Offset(x - r * 0.7f, y - r * 0.6f), Size(r * 1.4f, r * 0.9f), style = roundStroke(w))
    }
}

private fun DrawScope.drawBeak(f: FaceSpec, look: Look, pose: Pose) {
    val r = f.eyeR
    val x = f.cx
    val y = f.mouthY - r * 0.6f
    val color = f.beak ?: return
    val open = when {
        pose.mouthOpen > 0.05f -> pose.mouthOpen
        pose.reaction == Reaction.PLAY || pose.reaction == Reaction.LOVE -> 0.7f
        look.expression == Expression.HAPPY && !look.asleep -> 0.15f
        else -> 0f
    }
    val lower = Path().apply {
        moveTo(x - r * 0.8f, y + r * 0.2f)
        lineTo(x + r * 0.8f, y + r * 0.2f)
        lineTo(x, y + r * (0.9f + open * 0.9f))
        close()
    }
    drawPath(lower, color.darker(0.2f))
    if (open > 0.1f) oval(MOUTH, x, y + r * 0.45f + open * r * 0.2f, r * 0.45f, r * 0.3f * open)
    val upper = Path().apply {
        moveTo(x - r * 1.0f, y - r * 0.1f)
        cubicTo(x - r * 0.6f, y - r * 0.5f, x + r * 0.6f, y - r * 0.5f, x + r * 1.0f, y - r * 0.1f)
        lineTo(x, y + r * (0.9f - open * 0.2f))
        close()
    }
    drawPath(upper, color)
    oval(Color.White, x - r * 0.35f, y - r * 0.05f, r * 0.22f, r * 0.12f, 0.6f)
}
