package app.androlive.game.art

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/** Petites icônes dessinées, pour les jauges et les boutons. */
enum class Glyph { BOWL, DROP, HEART, BOLT, SOAP, BALL, MOON, CROSS, CANDY, ODD, GEAR }

@Composable
fun GlyphIcon(glyph: Glyph, tint: Color, modifier: Modifier = Modifier, size: Dp = 24.dp) {
    Canvas(modifier.size(size)) {
        val side = this.size.minDimension
        inUnits(0f, 0f, side * 100f / 24f) { drawGlyph(glyph, tint) }
    }
}

/** Dessine [glyph] dans un carré de 24 unités. */
fun DrawScope.drawGlyph(glyph: Glyph, tint: Color) {
    val w = 2.2f
    when (glyph) {
        Glyph.BOWL -> {
            drawArc(tint, 0f, 180f, true, Offset(3f, 6f), Size(18f, 15f))
            line(tint, Offset(2f, 13.5f), Offset(22f, 13.5f), w)
            // Vapeur.
            val steam = Path().apply {
                moveTo(9f, 10f); cubicTo(7f, 8f, 11f, 6f, 9f, 3.5f)
                moveTo(15f, 10f); cubicTo(13f, 8f, 17f, 6f, 15f, 3.5f)
            }
            drawPath(steam, tint, style = roundStroke(1.6f))
        }
        Glyph.DROP -> {
            drawPath(dropPath(12f, 14f, 6.5f), tint)
            oval(Color.White, 9.5f, 14f, 1.3f, 2.2f, 0.6f)
        }
        Glyph.HEART -> drawPath(heartPath(12f, 12.5f, 7.5f), tint)
        Glyph.BOLT -> {
            val p = Path().apply {
                moveTo(14f, 2f); lineTo(5f, 13.5f); lineTo(11f, 13.5f); lineTo(9.5f, 22f)
                lineTo(19f, 10f); lineTo(13f, 10f); close()
            }
            drawPath(p, tint)
        }
        Glyph.SOAP -> {
            drawRoundRect(tint, Offset(3f, 11f), Size(14f, 9f), androidx.compose.ui.geometry.CornerRadius(3f))
            drawCircle(tint, 3f, Offset(17f, 6f), style = Stroke(1.6f))
            drawCircle(tint, 1.8f, Offset(10.5f, 5f), style = Stroke(1.4f))
            drawCircle(tint, 1.4f, Offset(21f, 11f), style = Stroke(1.2f))
        }
        Glyph.BALL -> {
            drawCircle(tint, 9f, Offset(12f, 12f))
            drawArc(Color.White, 300f, 120f, false, Offset(3f, -2f), Size(18f, 18f), alpha = 0.8f, style = Stroke(1.6f))
            drawArc(Color.White, 120f, 120f, false, Offset(3f, 6f), Size(18f, 18f), alpha = 0.8f, style = Stroke(1.6f))
        }
        Glyph.MOON -> {
            val p = Path().apply {
                moveTo(15f, 3f)
                cubicTo(5f, 3f, 2f, 15f, 9f, 20f)
                cubicTo(14f, 23.5f, 20f, 21f, 22f, 16f)
                cubicTo(15f, 18f, 10f, 10f, 15f, 3f)
                close()
            }
            drawPath(p, tint)
        }
        Glyph.CROSS -> {
            drawRoundRect(tint, Offset(9f, 3f), Size(6f, 18f), androidx.compose.ui.geometry.CornerRadius(1.5f))
            drawRoundRect(tint, Offset(3f, 9f), Size(18f, 6f), androidx.compose.ui.geometry.CornerRadius(1.5f))
        }
        Glyph.CANDY -> {
            drawCircle(tint, 5.5f, Offset(12f, 12f))
            val l = Path().apply { moveTo(7f, 12f); lineTo(2f, 8f); lineTo(2f, 16f); close() }
            val r = Path().apply { moveTo(17f, 12f); lineTo(22f, 8f); lineTo(22f, 16f); close() }
            drawPath(l, tint); drawPath(r, tint)
            drawArc(Color.White, 200f, 100f, false, Offset(8.5f, 8.5f), Size(7f, 7f), alpha = 0.7f, style = Stroke(1.2f))
        }
        Glyph.ODD -> {
            // Caillou mystère.
            val p = smoothClosedPath(9) { a -> polar(12f, 13.5f, 9f, 7f, a, 1f + 0.12f * hash((a * 10).toInt(), 7)) }
            drawPath(p, tint)
            line(Color.White, Offset(12f, 9f), Offset(12f, 14f), 1.8f, 0.8f)
            drawCircle(Color.White, 1f, Offset(12f, 17.2f), alpha = 0.8f)
        }
        Glyph.GEAR -> {
            drawCircle(tint, 6.5f, Offset(12f, 12f), style = Stroke(3f))
            repeat(8) { i ->
                val a = TAU * i / 8
                line(tint, polar(12f, 12f, 8f, 8f, a), polar(12f, 12f, 10.5f, 10.5f, a), 3f)
            }
        }
    }
}
