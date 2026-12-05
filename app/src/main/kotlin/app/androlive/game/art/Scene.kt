package app.androlive.game.art

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.lerp
import app.androlive.sim.Oddity
import app.androlive.sim.Season
import app.androlive.sim.Sky
import app.androlive.sim.Weather
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/** Proportion de la hauteur où commence le sol ; la créature y pose les pieds. */
const val GROUND_LINE = 0.8f

/** Ce que montre le décor : l'heure locale (0 à 24) et la météo. */
data class Ambience(val hour: Float, val weather: Weather?)

private class SkyColors(val top: Color, val bottom: Color)

private fun skyAt(hour: Float): SkyColors {
    val night = SkyColors(Color(0xFF1B2147), Color(0xFF3B3F78))
    val dawn = SkyColors(Color(0xFF7C8FD6), Color(0xFFFFB79A))
    val day = SkyColors(Color(0xFF6FC1F2), Color(0xFFCDEBFA))
    val dusk = SkyColors(Color(0xFF5B5BA8), Color(0xFFFF9E7A))
    fun mix(a: SkyColors, b: SkyColors, k: Float) = SkyColors(lerp(a.top, b.top, k), lerp(a.bottom, b.bottom, k))
    return when {
        hour < 5f -> night
        hour < 7f -> mix(night, dawn, (hour - 5f) / 2f)
        hour < 9f -> mix(dawn, day, (hour - 7f) / 2f)
        hour < 17.5f -> day
        hour < 19.5f -> mix(day, dusk, (hour - 17.5f) / 2f)
        hour < 21.5f -> mix(dusk, night, (hour - 19.5f) / 2f)
        else -> night
    }
}

/** Le décor plein cadre : ciel selon l'heure, astre, nuages, précipitations, sol selon la saison. */
fun DrawScope.drawScene(amb: Ambience, t: Float) {
    val w = size.width
    val h = size.height
    val ground = h * GROUND_LINE
    val sky = amb.weather?.sky
    val gloomy = when (sky) {
        Sky.RAIN, Sky.FOG -> 0.45f
        Sky.STORM -> 0.65f
        Sky.CLOUDS, Sky.SNOW -> 0.25f
        else -> 0f
    }
    val base = skyAt(amb.hour)
    val grey = Color(0xFF8C93A3)
    drawRect(Brush.verticalGradient(listOf(lerp(base.top, grey, gloomy), lerp(base.bottom, grey, gloomy)), 0f, ground))

    val isNight = amb.hour < 6f || amb.hour >= 20.5f
    // Étoiles.
    if (isNight && gloomy < 0.4f) {
        repeat(24) { i ->
            val x = hash(i, 101) * w
            val y = hash(i, 102) * ground * 0.7f
            val tw = 0.5f + 0.5f * sin(t * (1f + hash(i, 103) * 2f) + i)
            drawCircle(Color.White, 1f + hash(i, 104) * 1.5f, Offset(x, y), alpha = 0.4f + 0.6f * tw)
        }
    }
    // Soleil ou lune, sur un arc de 6 h à 20 h (et la nuit pour la lune).
    val r = h * 0.07f
    if (gloomy < 0.6f) {
        if (!isNight && amb.hour in 6f..20.5f) {
            val k = (amb.hour - 6f) / 14.5f
            val sx = w * (0.1f + 0.8f * k)
            val sy = ground * (0.75f - 0.6f * sin(PI.toFloat() * k))
            drawCircle(Color(0xFFFFE27A), r * 1.8f, Offset(sx, sy), alpha = 0.25f * (1 - gloomy))
            drawCircle(Color(0xFFFFD43F), r, Offset(sx, sy), alpha = 1f - gloomy)
        } else {
            val mx = w * 0.78f
            val my = ground * 0.22f
            drawCircle(Color(0xFFF4F1DE), r * 0.85f, Offset(mx, my))
            drawCircle(lerp(base.top, base.bottom, 0.2f), r * 0.75f, Offset(mx + r * 0.38f, my - r * 0.18f))
        }
    }
    // Nuages qui dérivent.
    val clouds = when (sky) {
        Sky.CLOUDS -> 4
        Sky.RAIN, Sky.STORM, Sky.SNOW -> 5
        Sky.FOG -> 2
        else -> 2
    }
    val cloudColor = when (sky) {
        Sky.STORM -> Color(0xFF6A6F80)
        Sky.RAIN -> Color(0xFFA9AFBC)
        else -> if (isNight) Color(0xFF8E93B8) else Color.White
    }
    repeat(clouds) { i ->
        val speed = 4f + hash(i, 111) * 6f
        val span = w + 160f
        val x = ((hash(i, 112) * span + t * speed) % span) - 80f
        val y = ground * (0.12f + hash(i, 113) * 0.35f)
        drawCloud(x, y, h * (0.05f + hash(i, 114) * 0.03f), cloudColor)
    }
    // Sol : colline, couleur de saison.
    val season = amb.weather?.season ?: Season.SPRING
    val grass = when (season) {
        Season.WINTER -> Color(0xFFE9EEF2)
        Season.SPRING -> Color(0xFF8BCB6A)
        Season.SUMMER -> Color(0xFFB4C95A)
        Season.AUTUMN -> Color(0xFFC9A04E)
    }.let { if (isNight) lerp(it, Color(0xFF2A2F55), 0.45f) else it }
    val back = Path().apply {
        moveTo(0f, ground - h * 0.06f)
        cubicTo(w * 0.3f, ground - h * 0.14f, w * 0.6f, ground - h * 0.02f, w, ground - h * 0.1f)
        lineTo(w, h)
        lineTo(0f, h)
        close()
    }
    drawPath(back, grass.darker(0.12f))
    val front = Path().apply {
        moveTo(0f, ground + h * 0.015f)
        cubicTo(w * 0.35f, ground - h * 0.02f, w * 0.65f, ground - h * 0.02f, w, ground + h * 0.015f)
        lineTo(w, h)
        lineTo(0f, h)
        close()
    }
    drawPath(front, Brush.verticalGradient(listOf(grass, grass.darker(0.2f)), ground, h))
    // Touffes d'herbe et fleurs de printemps.
    repeat(9) { i ->
        val x = hash(i, 121) * w
        val y = ground + h * (0.03f + hash(i, 122) * 0.14f)
        val tuft = grass.darker(0.3f)
        line(tuft, Offset(x, y), Offset(x - 3f, y - 7f), 2f)
        line(tuft, Offset(x, y), Offset(x + 3f, y - 8f), 2f)
        if (season == Season.SPRING && i % 3 == 0) {
            drawCircle(Color(0xFFFFF3F7), 3f, Offset(x + 6f, y - 2f))
            drawCircle(Color(0xFFFFD23F), 1.3f, Offset(x + 6f, y - 2f))
        }
    }

    // Précipitations et phénomènes, devant tout.
    when (sky) {
        Sky.RAIN, Sky.STORM -> repeat(if (sky == Sky.STORM) 70 else 45) { i ->
            val speed = 0.9f + hash(i, 131) * 0.4f
            val k = (t * speed + hash(i, 132)) % 1f
            val x = (hash(i, 133) * (w + 60f) - k * 40f)
            val y = k * h
            line(Color(0xFFDCEBFA), Offset(x, y), Offset(x - 4f, y + 14f), 2f, 0.6f)
        }
        Sky.SNOW -> repeat(50) { i ->
            val k = (t * (0.08f + hash(i, 134) * 0.08f) + hash(i, 135)) % 1f
            val x = hash(i, 136) * w + sin(t * 1.2f + i) * 12f
            drawCircle(Color.White, 2f + hash(i, 137) * 2.5f, Offset(x, k * h), alpha = 0.9f)
        }
        Sky.FOG -> repeat(4) { i ->
            val y = h * (0.35f + i * 0.15f)
            val dx = sin(t * 0.2f + i) * 30f
            oval(Color.White, w / 2 + dx, y, w * 0.7f, h * 0.06f, 0.35f)
        }
        else -> Unit
    }
    if (sky == Sky.STORM) {
        val k = t % 7f
        if (k < 0.12f || k in 0.25f..0.32f) drawRect(Color.White, alpha = 0.35f)
    }
    when (amb.weather?.oddity) {
        Oddity.FROG_RAIN -> repeat(8) { i ->
            val k = (t * 0.25f + hash(i, 141)) % 1f
            drawFrog(hash(i, 142) * w, k * h, h * 0.018f)
        }
        Oddity.UPSIDE_DOWN_RAINBOW -> {
            val colors = listOf(0xFFE0524A, 0xFFF2994A, 0xFFF2C94C, 0xFF6FCF97, 0xFF56A0F2, 0xFF9B6FE0)
            colors.forEachIndexed { i, c ->
                drawArc(Color(c), 0f, 180f, false, Offset(w * 0.15f + i * 6f, -h * 0.35f + i * 6f), androidx.compose.ui.geometry.Size(w * 0.7f - i * 12f, h * 0.6f - i * 12f), alpha = 0.5f, style = androidx.compose.ui.graphics.drawscope.Stroke(6f))
            }
        }
        else -> Unit
    }
}

private fun DrawScope.drawCloud(x: Float, y: Float, r: Float, color: Color) {
    oval(color, x, y, r * 1.6f, r * 0.75f, 0.9f)
    drawCircle(color, r * 0.8f, Offset(x - r * 0.6f, y - r * 0.2f), alpha = 0.9f)
    drawCircle(color, r, Offset(x + r * 0.3f, y - r * 0.45f), alpha = 0.9f)
}

private fun DrawScope.drawFrog(x: Float, y: Float, r: Float) {
    oval(Color(0xFF5DBB63), x, y, r * 1.3f, r)
    drawCircle(Color(0xFF5DBB63), r * 0.45f, Offset(x - r * 0.6f, y - r * 0.8f))
    drawCircle(Color(0xFF5DBB63), r * 0.45f, Offset(x + r * 0.6f, y - r * 0.8f))
    drawCircle(Color.Black, r * 0.18f, Offset(x - r * 0.6f, y - r * 0.85f))
    drawCircle(Color.Black, r * 0.18f, Offset(x + r * 0.6f, y - r * 0.85f))
    repeat(2) { s ->
        val side = if (s == 0) -1f else 1f
        line(Color(0xFF4A9A50), Offset(x + side * r, y + r * 0.3f), Offset(x + side * r * 1.8f, y + r * 1.2f + cos(y) * 2f), r * 0.3f)
    }
}

/**
 * Le carré de 100 unités où la créature est dessinée, placé pour que ses pieds (y = 86)
 * tombent sur la ligne de sol du décor.
 */
fun DrawScope.creatureBox(block: DrawScope.() -> Unit) {
    val side = minOf(size.height * 0.95f, size.width)
    val top = size.height * GROUND_LINE - side * GROUND / 100f
    inUnits((size.width - side) / 2f, top, side, block)
}
