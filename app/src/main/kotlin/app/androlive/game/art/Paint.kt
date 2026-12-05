package app.androlive.game.art

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.lerp
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

// Outils de dessin communs. Les créatures se dessinent dans un carré de 100 × 100 unités :
// le sol est à y = 86, le centre horizontal à x = 50.

internal const val GROUND = 86f
internal const val TAU = (2 * PI).toFloat()

/** Dessine [block] dans un carré de 100 unités, centré dans [box] (en pixels). */
internal fun DrawScope.inUnits(boxLeft: Float, boxTop: Float, side: Float, block: DrawScope.() -> Unit) {
    withTransform({
        translate(boxLeft, boxTop)
        scale(side / 100f, side / 100f, pivot = Offset.Zero)
    }, block)
}

/**
 * Contour lisse passant par [n] points calculés par [point] (angle en radians, 0 = droite,
 * -π/2 = haut). Les points sont reliés par des courbes de Catmull-Rom.
 */
internal fun smoothClosedPath(n: Int, point: (Float) -> Offset): Path {
    val pts = List(n) { i -> point(TAU * i / n - PI.toFloat() / 2) }
    val path = Path()
    path.moveTo(pts[0].x, pts[0].y)
    for (i in 0 until n) {
        val p0 = pts[(i - 1 + n) % n]
        val p1 = pts[i]
        val p2 = pts[(i + 1) % n]
        val p3 = pts[(i + 2) % n]
        path.cubicTo(
            p1.x + (p2.x - p0.x) / 6f, p1.y + (p2.y - p0.y) / 6f,
            p2.x - (p3.x - p1.x) / 6f, p2.y - (p3.y - p1.y) / 6f,
            p2.x, p2.y,
        )
    }
    path.close()
    return path
}

internal fun polar(cx: Float, cy: Float, rx: Float, ry: Float, a: Float, k: Float = 1f) =
    Offset(cx + cos(a) * rx * k, cy + sin(a) * ry * k)

internal fun Color.darker(k: Float = 0.35f): Color = lerp(this, Color(0xFF2B2030), k)

internal fun Color.lighter(k: Float = 0.4f): Color = lerp(this, Color.White, k)

/** Pâleur de détresse : la couleur tire vers le gris. */
internal fun Color.pale(k: Float): Color = if (k <= 0f) this else lerp(this, Color(0xFFB9B6B2), k * 0.75f)

internal fun DrawScope.oval(color: Color, cx: Float, cy: Float, rx: Float, ry: Float, alpha: Float = 1f) {
    drawOval(color, Offset(cx - rx, cy - ry), Size(rx * 2, ry * 2), alpha = alpha)
}

internal fun DrawScope.line(color: Color, a: Offset, b: Offset, width: Float, alpha: Float = 1f) {
    drawLine(color, a, b, width, cap = StrokeCap.Round, alpha = alpha)
}

internal fun roundStroke(width: Float) = Stroke(width = width, cap = StrokeCap.Round)

/** Cœur centré en ([cx], [cy]), de largeur 2 × [r]. */
internal fun heartPath(cx: Float, cy: Float, r: Float): Path = Path().apply {
    moveTo(cx, cy + r * 0.9f)
    cubicTo(cx - r * 1.4f, cy, cx - r * 0.9f, cy - r * 1.1f, cx, cy - r * 0.35f)
    cubicTo(cx + r * 0.9f, cy - r * 1.1f, cx + r * 1.4f, cy, cx, cy + r * 0.9f)
    close()
}

/** Étoile à 4 branches (étincelle). */
internal fun sparklePath(cx: Float, cy: Float, r: Float): Path = Path().apply {
    val w = r * 0.28f
    moveTo(cx, cy - r)
    cubicTo(cx + w * 0.3f, cy - w, cx + w, cy - w * 0.3f, cx + r, cy)
    cubicTo(cx + w, cy + w * 0.3f, cx + w * 0.3f, cy + w, cx, cy + r)
    cubicTo(cx - w * 0.3f, cy + w, cx - w, cy + w * 0.3f, cx - r, cy)
    cubicTo(cx - w, cy - w * 0.3f, cx - w * 0.3f, cy - w, cx, cy - r)
    close()
}

/** Goutte, pointe en haut. */
internal fun dropPath(cx: Float, cy: Float, r: Float): Path = Path().apply {
    moveTo(cx, cy - r * 1.6f)
    cubicTo(cx + r * 0.4f, cy - r * 0.9f, cx + r, cy - r * 0.4f, cx + r, cy + r * 0.1f)
    cubicTo(cx + r, cy + r * 0.75f, cx + r * 0.5f, cy + r, cx, cy + r)
    cubicTo(cx - r * 0.5f, cy + r, cx - r, cy + r * 0.75f, cx - r, cy + r * 0.1f)
    cubicTo(cx - r, cy - r * 0.4f, cx - r * 0.4f, cy - r * 0.9f, cx, cy - r * 1.6f)
    close()
}
