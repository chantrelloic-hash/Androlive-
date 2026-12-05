package app.androlive.game.art

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.withTransform
import app.androlive.sim.Lineage
import kotlin.math.abs
import kotlin.math.floor
import kotlin.math.sin

/**
 * Un œuf dans le carré de 100 unités. [wobble] de 0 à 1 le fait tanguer (toucher),
 * [crack] de 0 à 1 le fissure (approche de l'éclosion).
 */
fun DrawScope.drawEgg(lineage: Lineage?, t: Float, wobble: Float = 0f, crack: Float = 0f) {
    val cx = 50f
    val rx = 20f
    val ry = 26f
    val cy = GROUND - ry
    // Balancement spontané de temps en temps, plus fort quand on le touche.
    val window = 5f
    val k = floor(t / window).toInt()
    val local = t - k * window
    val idle = if (hash(k, 151) < 0.5f && local < 1f) sin(local * 18f) * 5f * (1 - local) else 0f
    val angle = idle + sin(t * 20f) * 14f * wobble
    val shell = when (lineage) {
        Lineage.BULBE -> Color(0xFFCBE9F6)
        Lineage.PLUMO -> Color(0xFFFFF0C2)
        Lineage.MOTTE -> Color(0xFFC2A07A)
        else -> Color(0xFFF1ECE2)
    }
    oval(Color.Black, cx, GROUND + 0.5f, rx * 0.9f, 2.4f, 0.16f)
    if (lineage == Lineage.BULBE) {
        // La flaque sous l'œuf humide, et la goutte qui tombe.
        oval(Color(0xFF8ED3F2), cx + 4f, GROUND + 0.8f, rx * 1.2f, 3f, 0.45f)
        val d = (t * 0.5f) % 1f
        drawPath(dropPath(cx + rx * 0.55f, cy + ry * 0.6f + d * ry * 0.45f, 1.5f), Color(0xFF7CC8F2), alpha = 1f - d)
    }
    withTransform({ rotate(angle, Offset(cx, GROUND)) }) {
        val egg = smoothClosedPath(32) { a ->
            val up = (-sin(a)).coerceAtLeast(0f)
            polar(cx, cy + 2f, rx * (1f - 0.18f * up), ry * (if (up > 0) 1.08f else 0.92f), a)
        }
        drawPath(egg, Brush.radialGradient(listOf(shell.lighter(0.5f), shell, shell.darker(0.15f)), Offset(cx - 7f, cy - 10f), ry * 1.6f))
        when (lineage) {
            Lineage.PLUMO -> {
                // Taches et une plume collée.
                repeat(5) { i -> oval(Color(0xFFF2C14B), cx - 12f + hash(i, 152) * 24f, cy - 10f + hash(i, 153) * 24f, 1.6f, 1.3f, 0.7f) }
                val p = Path().apply {
                    moveTo(cx + 6f, cy - ry + 4f)
                    cubicTo(cx + 2f, cy - ry - 2f, cx + 6f, cy - ry - 8f, cx + 10f, cy - ry - 9f)
                    cubicTo(cx + 11f, cy - ry - 4f, cx + 10f, cy - ry, cx + 6f, cy - ry + 4f)
                }
                drawPath(p, Color(0xFFFFD45E))
                drawPath(p, Color(0xFFC79A2A), style = Stroke(0.7f))
            }
            Lineage.MOTTE -> {
                repeat(8) { i -> oval(Color(0xFF7A5A3A), cx - 13f + hash(i, 154) * 26f, cy - 14f + hash(i, 155) * 30f, 1.2f, 0.9f, 0.6f) }
                val sway = sin(t * 1.3f) * 8f
                withTransform({ rotate(sway, Offset(cx + 2f, cy - ry + 3f)) }) {
                    line(Color(0xFF5DAE4E), Offset(cx + 2f, cy - ry + 3f), Offset(cx + 3f, cy - ry - 7f), 1.6f)
                    oval(Color(0xFF5DAE4E), cx + 5f, cy - ry - 5f, 2.4f, 1.2f)
                }
            }
            Lineage.BULBE -> repeat(3) { i ->
                drawCircle(Color.White, 1.2f + i * 0.5f, Offset(cx - 6f + i * 5f, cy - 4f + i * 7f), alpha = 0.6f, style = Stroke(0.6f))
            }
            else -> {
                // Œuf pas encore choisi : un point d'interrogation discret.
                drawArc(shell.darker(0.3f), 180f, 270f, false, Offset(cx - 4f, cy - 9f), androidx.compose.ui.geometry.Size(8f, 8f), style = roundStroke(1.5f))
                line(shell.darker(0.3f), Offset(cx, cy - 1f), Offset(cx, cy + 2f), 1.5f)
                drawCircle(shell.darker(0.3f), 0.9f, Offset(cx, cy + 5f))
            }
        }
        drawPath(egg, shell.darker(0.4f), style = Stroke(1.2f))
        oval(Color.White, cx - 8f, cy - 12f, 3.5f, 5.5f, 0.55f)
        if (crack > 0f) {
            val zig = Path().apply {
                val n = 7
                val span = 30f * crack.coerceIn(0f, 1f)
                moveTo(cx - span / 2, cy - 2f)
                for (i in 1..n) {
                    lineTo(cx - span / 2 + span * i / n, cy - 2f + if (i % 2 == 0) -2.5f else 2.5f)
                }
            }
            drawPath(zig, shell.darker(0.6f), style = roundStroke(1f))
        }
    }
}

/** La tombe, dans le carré de 100 unités, avec l'emblème de l'espèce gravé. */
fun DrawScope.drawGrave(lineage: Lineage?, t: Float, withEgg: Boolean) {
    val stone = Color(0xFFA8A4A0)
    val cx = 50f
    oval(Color.Black, cx, GROUND + 0.5f, 26f, 3f, 0.18f)
    oval(Color(0xFF6E5A44), cx, GROUND, 24f, 4f)
    val slab = Path().apply {
        moveTo(cx - 17f, GROUND)
        lineTo(cx - 17f, 46f)
        cubicTo(cx - 17f, 30f, cx + 17f, 30f, cx + 17f, 46f)
        lineTo(cx + 17f, GROUND)
        close()
    }
    drawPath(slab, Brush.radialGradient(listOf(stone.lighter(0.25f), stone, stone.darker(0.2f)), Offset(cx - 6f, 42f), 40f))
    drawPath(slab, stone.darker(0.45f), style = Stroke(1.2f))
    // Croix discrète et emblème.
    val engrave = stone.darker(0.4f)
    when (lineage) {
        Lineage.BULBE -> drawPath(dropPath(cx, 56f, 5f), engrave, style = Stroke(1.2f))
        Lineage.PLUMO -> {
            val p = Path().apply {
                moveTo(cx - 3f, 64f)
                cubicTo(cx - 6f, 58f, cx - 2f, 50f, cx + 4f, 47f)
                cubicTo(cx + 5f, 54f, cx + 2f, 60f, cx - 3f, 64f)
            }
            drawPath(p, engrave, style = Stroke(1.2f))
        }
        else -> {
            line(engrave, Offset(cx, 64f), Offset(cx, 52f), 1.2f)
            oval(engrave, cx + 3f, 52f, 3f, 1.6f, 1f)
        }
    }
    line(engrave, Offset(cx - 9f, 70f), Offset(cx + 9f, 70f), 1f)
    line(engrave, Offset(cx - 6f, 74f), Offset(cx + 6f, 74f), 1f)
    // Mousse et petites fleurs au pied.
    oval(Color(0xFF6FA34A), cx - 12f, GROUND - 1f, 6f, 2.4f)
    repeat(3) { i ->
        val fx = cx + 8f + i * 4.5f
        val sway = sin(t * 1.2f + i) * 1.2f
        line(Color(0xFF4F9A43), Offset(fx, GROUND), Offset(fx + sway, GROUND - 5f - i), 0.8f)
        drawCircle(listOf(Color(0xFFF28BB5), Color(0xFFFFF3F7), Color(0xFF8FB8F2))[i], 1.3f, Offset(fx + sway, GROUND - 5f - i))
    }
    if (withEgg) {
        // L'œuf posé sur la tombe, qui frémit.
        val wob = sin(t * 3f) * 3f * (abs(sin(t * 0.5f)))
        withTransform({
            translate(0f, 33f - GROUND)
            scale(0.45f, 0.45f, Offset(cx, GROUND))
            rotate(wob, Offset(cx, GROUND))
        }) { drawEgg(null, t) }
    }
}
