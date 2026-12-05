package app.androlive.game.art

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.withTransform
import app.androlive.sim.Lineage
import kotlin.math.cos
import kotlin.math.sin

/** Tout ce qui flotte autour : Zzz, mouche, cœurs, miettes, bulles, accessoires météo. */
internal fun DrawScope.drawEffects(look: Look, pose: Pose, a: Anchors) {
    val t = pose.t
    val r = a.radius

    if (Accessory.SCARF in look.accessories && look.lineage != Lineage.BULBE) drawScarf(a, t)
    if (Accessory.FAN in look.accessories) drawFan(a, t)
    if (Accessory.UMBRELLA in look.accessories) drawUmbrella(look, a)

    if (look.asleep) {
        repeat(3) { i ->
            val k = (t * 0.35f + i / 3f) % 1f
            val x = a.head.x + r * 0.6f + k * 10f + sin(t * 2f + i) * 1.5f
            val y = a.head.y - 2f - k * 16f
            drawZ(x, y, 2.2f + k * 2.5f, alpha = if (k < 0.15f) k / 0.15f else 1f - (k - 0.15f) / 0.85f)
        }
    }

    // Odeur et mouche quand c'est vraiment sale.
    if (look.dirt >= 0.6f) {
        repeat(2) { i ->
            val k = (t * 0.4f + i * 0.5f) % 1f
            val x = a.head.x - r * 0.6f + i * r * 1.2f
            val y = a.head.y + r * 0.6f - k * 14f
            val p = Path().apply {
                moveTo(x, y)
                cubicTo(x - 2f, y - 2f, x + 2f, y - 4f, x, y - 6f)
            }
            drawPath(p, Color(0xFF8BA05A), alpha = 0.7f * (1 - k), style = roundStroke(0.9f))
        }
        val fx = a.head.x + cos(t * 2.3f) * r * 1.3f
        val fy = a.head.y + r * 0.3f + sin(t * 3.1f) * r * 0.5f
        val wing = 0.6f + 0.4f * sin(t * 60f)
        oval(Color(0xFFDDE6EE), fx - 0.9f, fy - 1.1f, 1.1f, 0.8f * wing, 0.85f)
        oval(Color(0xFFDDE6EE), fx + 0.9f, fy - 1.1f, 1.1f, 0.8f * wing, 0.85f)
        oval(Color(0xFF26222B), fx, fy, 1.1f, 0.9f)
    }

    val p = pose.progress
    when (pose.reaction) {
        Reaction.LOVE -> repeat(4) { i ->
            val k = ((p * 1.4f) - i * 0.12f).coerceIn(0f, 1f)
            if (k > 0f) {
                val x = a.head.x + (hash(i, 91) - 0.5f) * r * 2.4f + sin(k * 6f + i) * 2f
                val y = a.head.y - k * 18f
                drawPath(heartPath(x, y, 2.2f + hash(i, 92) * 1.4f), Color(0xFFFF5D7E), alpha = 1f - k)
            }
        }
        Reaction.EAT -> repeat(6) { i ->
            val k = ((p * 1.3f) - i * 0.1f).coerceIn(0f, 1f)
            if (k > 0f && k < 1f) {
                val x = a.mouth.x + (hash(i, 93) - 0.5f) * 8f
                val y = a.mouth.y + 2f + k * 10f
                oval(foodColor(look.lineage), x, y, 0.9f, 0.8f, 1f - k)
            }
        }
        Reaction.WASH -> repeat(10) { i ->
            val k = ((p * 1.2f) - i * 0.05f).coerceIn(0f, 1f)
            if (k > 0f) {
                val x = 50f + (hash(i, 94) - 0.5f) * r * 3f
                val y = a.mouth.y + r * 0.5f - k * (r * 2.5f + 8f)
                val rr = 1.2f + hash(i, 95) * 2f
                drawCircle(Color.White, rr, Offset(x, y), alpha = 0.85f * (1 - k), style = Stroke(0.6f))
                oval(Color.White, x - rr * 0.35f, y - rr * 0.35f, rr * 0.25f, rr * 0.2f, 0.8f * (1 - k))
            }
        }
        Reaction.HEAL -> repeat(5) { i ->
            val k = ((p * 1.3f) - i * 0.1f).coerceIn(0f, 1f)
            if (k > 0f) {
                val ang = TAU * i / 5 + p * 2f
                val x = a.head.x + cos(ang) * r * 1.4f
                val y = a.mouth.y - r * 0.4f + sin(ang) * r * 1.1f
                drawPath(sparklePath(x, y, 2.5f * (1 - k) + 0.5f), Color(0xFF8EF0C6), alpha = 1f - k * 0.6f)
            }
        }
        Reaction.PLAY -> repeat(3) { i ->
            val k = ((p * 1.2f) - i * 0.15f).coerceIn(0f, 1f)
            if (k > 0f) {
                val x = 50f + (i - 1) * r * 1.2f
                drawPath(sparklePath(x, a.head.y - 4f - k * 8f, 2f), Color(0xFFFFD23F), alpha = 1f - k)
            }
        }
        Reaction.POKE -> {
            // « ! » au-dessus de la tête.
            val x = a.head.x + r * 0.8f
            val y = a.head.y - r * 0.9f - p * 3f
            val alpha = (1f - p).coerceIn(0f, 1f)
            line(Color(0xFFE0524A), Offset(x, y - 4f), Offset(x, y - 0.8f), 1.3f, alpha)
            drawCircle(Color(0xFFE0524A), 0.75f, Offset(x, y + 1.2f), alpha = alpha)
        }
        Reaction.TICKLE -> repeat(4) { i ->
            // Petits traits de rire qui fusent de chaque côté.
            val side = if (i % 2 == 0) -1f else 1f
            val k = ((p * 2f) - i * 0.2f) % 1f
            if (k > 0f) {
                val x = a.head.x + side * (r * 1.1f + k * 6f)
                val y = a.head.y - 1f + (i / 2) * 4f - k * 3f
                line(Color(0xFFFFB020), Offset(x, y), Offset(x + side * 2.2f, y - 1.2f), 0.9f, 1f - k)
            }
        }
        Reaction.PURR -> repeat(2) { i ->
            val k = (p + i * 0.5f) % 1f
            val x = a.head.x + (if (i == 0) -1f else 1f) * r * 0.9f + sin(k * 6f) * 1.5f
            val y = a.head.y - k * 14f
            drawPath(heartPath(x, y, 1.8f), Color(0xFFFF5D7E), alpha = (1f - k) * 0.9f)
        }
        Reaction.REFUSE -> {
            // Petit nuage d'agacement.
            val x = a.head.x + r * 0.9f
            val y = a.head.y - 3f
            val alpha = 1f - p
            line(Color(0xFFE0524A), Offset(x - 1.5f, y - 1.5f), Offset(x + 1.5f, y + 1.5f), 1f, alpha)
            line(Color(0xFFE0524A), Offset(x + 1.5f, y - 1.5f), Offset(x - 1.5f, y + 1.5f), 1f, alpha)
        }
        else -> Unit
    }
}

private fun foodColor(lineage: Lineage): Color = when (lineage) {
    Lineage.BULBE -> Color(0xFF9BD45A)
    Lineage.MOTTE -> Color(0xFF8C8478)
    else -> Color(0xFFE8B45A)
}

private fun DrawScope.drawZ(x: Float, y: Float, s: Float, alpha: Float) {
    val p = Path().apply {
        moveTo(x - s / 2, y - s / 2)
        lineTo(x + s / 2, y - s / 2)
        lineTo(x - s / 2, y + s / 2)
        lineTo(x + s / 2, y + s / 2)
    }
    drawPath(p, Color(0xFF5B6FB0), alpha = alpha.coerceIn(0f, 1f), style = roundStroke(s * 0.22f))
}

private fun DrawScope.drawScarf(a: Anchors, t: Float) {
    val red = Color(0xFFD94B4B)
    val y = a.mouth.y + a.radius * 0.32f
    val w = a.radius * 0.95f
    drawRoundRect(red, Offset(a.mouth.x - w, y - 2f), Size(w * 2, 4f), androidx.compose.ui.geometry.CornerRadius(2f))
    repeat(3) { i -> line(Color.White, Offset(a.mouth.x - w + 4f + i * w * 0.6f, y - 2f), Offset(a.mouth.x - w + 4f + i * w * 0.6f, y + 2f), 0.8f, 0.6f) }
    val tail = Path().apply {
        val x = a.mouth.x + w * 0.5f
        moveTo(x, y)
        lineTo(x + 3f + sin(t * 3f), y + 8f)
        lineTo(x + 6.5f + sin(t * 3f), y + 7f)
        lineTo(x + 3f, y)
        close()
    }
    drawPath(tail, red.darker(0.1f))
}

private fun DrawScope.drawUmbrella(look: Look, a: Anchors) {
    val top = if (look.lineage == Lineage.BULBE) 13f else a.head.y - 8f
    val cx = 50f + 4f
    val w = 26f
    val canopy = Path().apply {
        moveTo(cx - w, top + 6f)
        cubicTo(cx - w, top - 6f, cx + w, top - 6f, cx + w, top + 6f)
        val n = 4
        for (i in n - 1 downTo 0) {
            val x0 = cx - w + 2 * w * (i + 1) / n
            val x1 = cx - w + 2 * w * i / n
            cubicTo(x0 - 2f, top + 3.5f, x1 + 2f, top + 3.5f, x1, top + 6f)
        }
        close()
    }
    line(Color(0xFF5A4A3A), Offset(cx, top), Offset(cx, top + 22f), 1.1f)
    drawArc(Color(0xFF5A4A3A), 0f, 180f, false, Offset(cx - 3.5f, top + 20f), Size(3.5f, 3.5f), style = roundStroke(1.1f))
    drawPath(canopy, Color(0xFF4F8FE0))
    drawPath(canopy, Color(0xFF2F5FA0), style = Stroke(0.8f))
    oval(Color(0xFFFFD23F), cx, top - 2.6f, 1f, 1f)
}

private fun DrawScope.drawFan(a: Anchors, t: Float) {
    val x = a.mouth.x - a.radius * 1.25f
    val y = a.mouth.y
    withTransform({ rotate(-30f + sin(t * 9f) * 18f, Offset(x, y + 4f)) }) {
        drawArc(Color(0xFFF26B8A), 200f, 140f, true, Offset(x - 6f, y - 4f), Size(12f, 16f))
        repeat(5) { i ->
            val ang = Math.toRadians((205 + i * 32).toDouble()).toFloat()
            line(Color(0xFFB8455F), Offset(x, y + 4f), Offset(x + cos(ang) * 6f, y + 4f + sin(ang) * 8f), 0.5f)
        }
    }
}
