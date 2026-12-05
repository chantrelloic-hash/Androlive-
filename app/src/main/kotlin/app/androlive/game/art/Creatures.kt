package app.androlive.game.art

import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.withTransform
import app.androlive.sim.Form
import app.androlive.sim.Illness
import app.androlive.sim.Lineage
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt

/** Points d'accroche pour les effets autour du corps (cœurs, miettes, Zzz…). */
internal data class Anchors(val head: Offset, val mouth: Offset, val radius: Float)

/**
 * Dessine la créature dans le carré de 100 unités courant (voir [inUnits]).
 * Pur : même [look] et même [pose] donnent toujours la même image.
 */
fun DrawScope.drawCreature(look: Look, pose: Pose) {
    val anchors = when (look.lineage) {
        Lineage.BULBE -> drawBulbe(look, pose)
        Lineage.MOTTE -> drawMotte(look, pose)
        else -> drawPlumo(look, pose)
    }
    drawEffects(look, pose, anchors)
}

// ---------------------------------------------------------------- Corps communs

/** Corps : dégradé doux, contour, reflet, saleté et moisissure. */
private fun DrawScope.drawBody(
    path: Path,
    base: Color,
    look: Look,
    cx: Float,
    cy: Float,
    r: Float,
    alpha: Float = 1f,
    outline: Boolean = true,
) {
    val color = base.pale(look.pallor)
    drawPath(
        path,
        Brush.radialGradient(
            listOf(color.lighter(0.35f), color, color.darker(0.18f)),
            center = Offset(cx - r * 0.35f, cy - r * 0.45f),
            radius = r * 1.9f,
        ),
        alpha = alpha,
    )
    clipPath(path) {
        // Saleté : taches brunes, plus nombreuses quand c'est pire.
        if (look.dirt > 0f) {
            val spots = (look.dirt * 7).toInt().coerceAtLeast(1)
            repeat(spots) { i ->
                val a = hash(i, 21) * TAU
                val d = sqrt(hash(i, 22)) * r * 0.8f
                oval(Color(0xFF6B5034), cx + cos(a) * d, cy + sin(a) * d * 0.9f, r * (0.12f + hash(i, 23) * 0.12f), r * 0.09f, 0.35f + look.dirt * 0.3f)
            }
        }
        if (Illness.MOISI in look.illnesses) {
            repeat(6) { i ->
                val a = hash(i, 31) * TAU
                val d = sqrt(hash(i, 32)) * r * 0.85f
                val sx = cx + cos(a) * d
                val sy = cy + sin(a) * d
                oval(Color(0xFF5E9E45), sx, sy, r * 0.12f, r * 0.11f, 0.85f)
                oval(Color(0xFF9CD67E), sx - r * 0.03f, sy - r * 0.03f, r * 0.05f, r * 0.05f, 0.8f)
            }
        }
        // Ombre propre en bas du corps.
        oval(Color.Black, cx, cy + r * 1.05f, r * 1.3f, r * 0.55f, 0.08f)
    }
    if (outline) drawPath(path, color.darker(0.45f), alpha = alpha, style = Stroke(width = 1.3f))
    oval(Color.White, cx - r * 0.42f, cy - r * 0.5f, r * 0.24f, r * 0.15f, 0.55f * alpha)
}

/** Corps transformé par la posture (saut, écrasement, inclinaison), pivot aux pieds. */
private fun DrawScope.posed(pose: Pose, pivotY: Float, block: DrawScope.() -> Unit) {
    val sy = pose.stretch
    val sx = 1f / sqrt(sy)
    withTransform({
        translate(0f, -pose.hop)
        rotate(pose.tilt, Offset(50f, pivotY))
        scale(sx, sy, Offset(50f, pivotY))
    }, block)
}

private fun DrawScope.groundShadow(width: Float, hop: Float) {
    val k = (1f - hop / 40f).coerceIn(0.4f, 1f)
    oval(Color.Black, 50f, GROUND + 0.5f, width * k, 2.6f * k, 0.16f)
}

// ---------------------------------------------------------------- Bulbe

private fun bulbeColor(form: Form?): Color = when (form) {
    Form.BULBON -> Color(0xFF6CCBF5)
    Form.TROUBLE -> Color(0xFFA3A99E)
    Form.MEDUSE_ROYALE -> Color(0xFFC3A3F7)
    Form.PHILOSOPHE -> Color(0xFF82D4BE)
    Form.VASARD -> Color(0xFF8B8763)
    else -> Color(0xFF9FDCF2)
}

private fun DrawScope.drawBulbe(look: Look, pose: Pose): Anchors {
    val s = look.size
    val form = look.form
    val t = pose.t
    // Le bocal.
    val jarL = 21f
    val jarR = 79f
    val jarTop = 30f
    val jar = Path().apply {
        moveTo(36f, jarTop - 6f)
        lineTo(64f, jarTop - 6f)
        cubicTo(64f, jarTop, jarR, jarTop, jarR, jarTop + 10f)
        lineTo(jarR, GROUND - 8f)
        cubicTo(jarR, GROUND, 72f, GROUND, 66f, GROUND)
        lineTo(34f, GROUND)
        cubicTo(28f, GROUND, jarL, GROUND, jarL, GROUND - 8f)
        lineTo(jarL, jarTop + 10f)
        cubicTo(jarL, jarTop, 36f, jarTop, 36f, jarTop - 6f)
        close()
    }
    groundShadow(31f, 0f)
    drawPath(jar, Color.White, alpha = 0.22f)

    // L'eau, avec sa surface qui ondule ; elle verdit quand c'est sale.
    val murky = if (form == Form.VASARD) 0.55f else look.dirt
    val water = androidx.compose.ui.graphics.lerp(Color(0xFF8ED3F2), Color(0xFF8E9A58), murky * 0.8f)
    val surface = 40f
    val waterPath = Path().apply {
        moveTo(jarL - 2, surface)
        var x = jarL - 2
        while (x <= jarR + 2) {
            lineTo(x, surface + sin(x * 0.22f + t * 1.8f) * 0.9f)
            x += 2f
        }
        lineTo(jarR + 2, GROUND + 2)
        lineTo(jarL - 2, GROUND + 2)
        close()
    }
    clipPath(jar) {
        drawPath(waterPath, Brush.verticalGradient(listOf(water.copy(alpha = 0.45f), water.copy(alpha = 0.75f)), surface, GROUND))
        // Algues si l'eau est sale.
        if (murky > 0.3f) {
            repeat(4) { i ->
                val x = 27f + i * 14f + hash(i, 41) * 4f
                val sway = sin(t * 1.2f + i) * 2f
                val p = Path().apply {
                    moveTo(x, GROUND)
                    cubicTo(x + sway, GROUND - 6f, x - sway, GROUND - 10f, x + sway, GROUND - 14f * murky)
                }
                drawPath(p, Color(0xFF4F7A35), style = roundStroke(1.6f))
            }
        }
        // Vasard : une couche de vase au fond.
        if (form == Form.VASARD) {
            val mud = Path().apply {
                moveTo(jarL, GROUND)
                lineTo(jarL, 70f)
                cubicTo(34f, 66f, 44f, 72f, 52f, 68f)
                cubicTo(60f, 64f, 70f, 70f, jarR, 67f)
                lineTo(jarR, GROUND)
                close()
            }
            drawPath(mud, Brush.verticalGradient(listOf(Color(0xFF6E5A3A), Color(0xFF4A3B26)), 64f, GROUND))
        }
        // Bulles qui montent.
        val bubbles = if (pose.reaction == Reaction.WASH) 9 else 4
        repeat(bubbles) { i ->
            val speed = 0.18f + hash(i, 51) * 0.12f
            val k = (t * speed + hash(i, 52)) % 1f
            val bx = 27f + hash(i, 53) * 46f + sin(t * 2f + i) * 1.2f
            val by = GROUND - 2f - k * (GROUND - surface)
            drawCircle(Color.White, 0.8f + hash(i, 54) * 1.1f, Offset(bx, by), alpha = 0.7f * (1 - k * 0.5f), style = Stroke(0.6f))
        }
    }

    // La créature flotte dans l'eau.
    val r = 15f * s
    val cx = 50f + sin(t * 0.7f) * 1.6f
    val baseY = when (form) {
        Form.VASARD -> 70f
        Form.MEDUSE_ROYALE -> 57f
        else -> 62f
    }
    val cy = baseY + sin(t * 1.1f) * 1.8f - (1 - s) * 4f
    val color = bulbeColor(form)
    posed(pose, cy + r, block = {
        if (form == Form.MEDUSE_ROYALE) {
            oval(color, cx, cy, r * 1.45f, r * 1.55f, 0.16f + 0.06f * sin(t * 2f))
            // Tentacules qui ondulent.
            repeat(4) { i ->
                val x0 = cx - r * 0.6f + i * r * 0.4f
                val p = Path().apply {
                    moveTo(x0, cy + r * 0.7f)
                    cubicTo(x0 + sin(t * 2f + i) * 2f, cy + r * 1.05f, x0 - sin(t * 2f + i) * 2f, cy + r * 1.25f, x0 + sin(t * 2.4f + i) * 1.5f, cy + r * 1.5f)
                }
                drawPath(p, color.darker(0.15f), style = roundStroke(1.6f))
            }
        }
        val body = smoothClosedPath(28) { a ->
            val up = (-sin(a)).coerceAtLeast(0f)
            val narrow = 1f - 0.5f * up.pow(1.6f)
            val wob = 1f + 0.03f * sin(a * 3 + t * 2.2f)
            Offset(cx + cos(a) * r * narrow * wob, cy + sin(a) * r * (if (up > 0) 1.35f else 0.95f) * wob)
        }
        drawBody(body, color, look, cx, cy, r, alpha = 0.92f)
        // Reflet de gélatine.
        oval(Color.White, cx + r * 0.45f, cy + r * 0.35f, r * 0.12f, r * 0.2f, 0.35f)
        if (form == Form.BULBON) drawPath(sparklePath(cx + r * 0.7f, cy - r * 0.9f, r * 0.25f), Color.White, alpha = 0.6f + 0.4f * sin(t * 3f))
        if (form == Form.MEDUSE_ROYALE) drawCrown(cx, cy - r * 1.3f, r * 0.45f)
        val trouble = form == Form.TROUBLE
        val face = FaceSpec(
            cx = cx,
            eyeY = cy + r * 0.05f,
            gap = r * 0.42f,
            eyeR = r * 0.2f,
            mouthY = cy + r * 0.48f,
            skin = color,
            leftEyeShift = if (trouble) Offset(-r * 0.9f, -r * 1.1f + sin(t * 1.7f) * 1.5f) else Offset.Zero,
        )
        if (trouble) {
            // L'œil qui flotte a sa petite bulle.
            drawCircle(Color.White, r * 0.36f, Offset(face.cx - face.gap - r * 0.9f, face.eyeY - r * 1.1f + sin(t * 1.7f) * 1.5f), alpha = 0.5f, style = Stroke(0.6f))
        }
        drawFace(face, look, pose)
        if (form == Form.PHILOSOPHE) drawGlasses(cx, face.eyeY, face.gap, face.eyeR, round = true)
    })

    // Bouchon et reflets de verre devant.
    drawRoundRect(Color(0xFFB8895A), Offset(34f, jarTop - 11f), Size(32f, 7f), CornerRadius(2.5f))
    drawRoundRect(Color(0xFF8C6440), Offset(34f, jarTop - 11f), Size(32f, 7f), CornerRadius(2.5f), style = Stroke(1f))
    drawPath(jar, Color(0xFF6F98AA), style = Stroke(1.5f))
    val glare = Path().apply {
        moveTo(jarL + 4f, jarTop + 14f)
        cubicTo(jarL + 3f, 55f, jarL + 3f, 65f, jarL + 5f, GROUND - 10f)
    }
    drawPath(glare, Color.White, alpha = 0.55f, style = roundStroke(2.2f))
    line(Color.White, Offset(jarR - 5f, jarTop + 14f), Offset(jarR - 5f, jarTop + 20f), 1.4f, 0.45f)
    return Anchors(Offset(cx, cy - r * 1.4f - pose.hop), Offset(cx, cy + r * 0.5f - pose.hop), r)
}

// ---------------------------------------------------------------- Plumo

private fun plumoColor(form: Form?): Color = when (form) {
    Form.PLUMET -> Color(0xFFFFD45E)
    Form.EBOURIFFE -> Color(0xFFE9CF86)
    Form.HERAUT -> Color(0xFFFFBF3A)
    Form.PIGEON_OPERA -> Color(0xFFAEA8CC)
    Form.CORBEAU_NOTAIRE -> Color(0xFF3D3B4A)
    else -> Color(0xFFFFE27D)
}

private fun DrawScope.drawPlumo(look: Look, pose: Pose): Anchors {
    val s = look.size
    val form = look.form
    val t = pose.t
    val rx = 21f * s * (if (Illness.MAIGRICHON in look.illnesses) 0.82f else 1f)
    val ry = 19f * s
    val cx = 50f
    val cy = GROUND - ry - 3f * s
    val color = plumoColor(form)
    val dark = form == Form.CORBEAU_NOTAIRE
    val beak = if (dark) Color(0xFF5B5560) else Color(0xFFFF9A3C)
    groundShadow(rx * 0.9f, pose.hop)
    // Pattes (hors posture pour rester au sol pendant l'écrasement, mais suivent le saut).
    withTransform({ translate(0f, -pose.hop) }) {
        for (side in listOf(-1f, 1f)) {
            val fx = cx + side * rx * 0.35f
            line(beak, Offset(fx, GROUND - 4f * s), Offset(fx, GROUND), 1.5f)
            line(beak, Offset(fx, GROUND), Offset(fx - 2.2f, GROUND + 0.6f), 1.3f)
            line(beak, Offset(fx, GROUND), Offset(fx + 2.2f, GROUND + 0.6f), 1.3f)
        }
    }
    posed(pose, GROUND - 3f * s, block = {
        // Ailes, derrière le corps, qui battent.
        val flapping = pose.reaction == Reaction.PLAY || pose.reaction == Reaction.LOVE || pose.hop > 1f
        val flap = if (flapping) sin(t * 22f) * 28f else sin(t * 1.8f) * 4f
        for (side in listOf(-1f, 1f)) {
            withTransform({ rotate(side * (-20f - flap), Offset(cx + side * rx * 0.8f, cy)) }) {
                val wing = smoothClosedPath(12) { a -> polar(cx + side * rx * 1.05f, cy + ry * 0.05f, rx * 0.42f, ry * 0.3f, a) }
                drawPath(wing, color.darker(0.12f).pale(look.pallor))
                drawPath(wing, color.darker(0.45f), style = Stroke(1.1f))
            }
        }
        // Corps en plumes : festonné, ou en pétard pour l'Ébouriffé.
        val messy = form == Form.EBOURIFFE || look.dirt >= 0.6f
        val body = smoothClosedPath(if (messy) 40 else 36) { a ->
            val k = if (messy) {
                val i = ((a + 7f) * 40 / TAU).toInt()
                1f + if (i % 2 == 0) 0.07f + hash(i, 61) * 0.09f else -0.02f
            } else {
                1f + 0.035f * abs(sin(a * 9f))
            }
            polar(cx, cy, rx, ry, a, k)
        }
        drawBody(body, color, look, cx, cy, ry)
        // Ventre clair.
        oval(color.lighter(0.45f).pale(look.pallor), cx, cy + ry * 0.4f, rx * 0.55f, ry * 0.45f, if (dark) 0.25f else 0.7f)
        when (form) {
            Form.PIGEON_OPERA -> drawRuff(cx, cy + ry * 0.62f, rx * 0.85f, t)
            Form.CORBEAU_NOTAIRE -> {
                // Plume d'écriture glissée sous l'aile.
                line(Color(0xFFF1ECE2), Offset(cx + rx * 0.7f, cy + ry * 0.2f), Offset(cx + rx * 1.25f, cy - ry * 0.75f), 1.6f)
                line(Color(0xFF2A2830), Offset(cx + rx * 0.7f, cy + ry * 0.2f), Offset(cx + rx * 0.78f, cy + ry * 0.05f), 1.2f)
            }
            else -> Unit
        }
        // Huppes et plumets.
        when (form) {
            Form.PLUMET -> plume(cx + 2f, cy - ry * 0.95f, 14f * s, 12f + sin(t * 2f) * 4f, Color(0xFFE0524A))
            Form.HERAUT -> {
                plume(cx - 3f, cy - ry * 0.95f, 11f * s, -18f + sin(t * 2f) * 3f, Color(0xFFE0524A))
                plume(cx, cy - ry, 14f * s, sin(t * 2.2f) * 3f, Color(0xFFFF8A2A))
                plume(cx + 3f, cy - ry * 0.95f, 11f * s, 18f + sin(t * 2f) * 3f, Color(0xFFFFD84A))
            }
            Form.EBOURIFFE -> {
                plume(cx - 2f, cy - ry * 0.95f, 7f * s, -35f, color.darker(0.1f))
                plume(cx + 3f, cy - ry * 0.95f, 8f * s, 30f, color.darker(0.1f))
            }
            Form.CORBEAU_NOTAIRE -> Unit
            else -> plume(cx, cy - ry * 0.96f, 6f * s, sin(t * 1.5f) * 10f, color.darker(0.12f))
        }
        val face = FaceSpec(
            cx = cx,
            eyeY = cy - ry * 0.12f,
            gap = rx * 0.34f,
            eyeR = ry * 0.16f,
            mouthY = cy + ry * 0.2f,
            skin = color,
            beak = beak,
            darkSkin = dark,
        )
        drawFace(face, look, pose)
        if (dark) drawGlasses(cx, face.eyeY, face.gap, face.eyeR, round = true)
    })
    // Plumes perdues qui tombent quand il est en pétard.
    if (form == Form.EBOURIFFE || look.dirt >= 0.6f) {
        repeat(2) { i ->
            val k = (t * 0.15f + hash(i, 71)) % 1f
            val fx = 30f + hash(i, 72) * 40f + sin(t * 1.5f + i) * 4f
            val fy = 22f + k * 60f
            withTransform({ rotate(sin(t * 2f + i) * 40f, Offset(fx, fy)) }) {
                oval(color.lighter(0.2f), fx, fy, 1.2f, 3f, 1f - k)
            }
        }
    }
    return Anchors(Offset(cx, cy - ry - pose.hop), Offset(cx, cy + ry * 0.2f - pose.hop), ry)
}

/** Une plume plantée en ([x], [y]), inclinée de [deg] degrés. */
private fun DrawScope.plume(x: Float, y: Float, len: Float, deg: Float, color: Color) {
    withTransform({ rotate(deg, Offset(x, y)) }) {
        val p = Path().apply {
            moveTo(x, y)
            cubicTo(x - len * 0.35f, y - len * 0.3f, x - len * 0.2f, y - len * 0.85f, x + len * 0.08f, y - len)
            cubicTo(x + len * 0.3f, y - len * 0.7f, x + len * 0.25f, y - len * 0.3f, x, y)
            close()
        }
        drawPath(p, color)
        drawPath(p, color.darker(0.4f), style = Stroke(0.9f))
        line(color.darker(0.4f), Offset(x, y), Offset(x + len * 0.04f, y - len * 0.85f), 0.7f)
    }
}

/** Fraise à l'ancienne du Pigeon d'opéra. */
private fun DrawScope.drawRuff(cx: Float, cy: Float, w: Float, t: Float) {
    val p = Path().apply {
        val n = 14
        moveTo(cx - w, cy)
        for (i in 0..n) {
            val x = cx - w + 2 * w * i / n
            val y = cy + if (i % 2 == 0) 0f else 3.5f + sin(t * 3 + i) * 0.3f
            lineTo(x, y)
        }
        lineTo(cx + w, cy - 3f)
        lineTo(cx - w, cy - 3f)
        close()
    }
    drawPath(p, Color(0xFFF7F3EA))
    drawPath(p, Color(0xFFB9B2C9), style = Stroke(0.8f))
    // Reflets irisés du cou.
    oval(Color(0xFF6FD1A0), cx - w * 0.4f, cy - 4.5f, w * 0.35f, 1.6f, 0.6f)
    oval(Color(0xFFB07FE0), cx + w * 0.4f, cy - 4.5f, w * 0.35f, 1.6f, 0.6f)
}

// ---------------------------------------------------------------- Motte

private fun motteColor(form: Form?): Color = when (form) {
    Form.CAILLOU -> Color(0xFF9C978E)
    Form.MONOLITHE -> Color(0xFF8D877C)
    Form.TERRIER_HANTE -> Color(0xFF5A4636)
    Form.JARDIN_AMBULANT -> Color(0xFF8C6743)
    else -> Color(0xFFA2774C)
}

private fun DrawScope.drawMotte(look: Look, pose: Pose): Anchors {
    val s = look.size
    val form = look.form
    val t = pose.t
    val tall = form == Form.MONOLITHE
    val w = (if (tall) 17f else if (form == Form.CAILLOU) 25f else 24f) * s
    val h = (if (tall) 46f else if (form == Form.CAILLOU) 24f else 30f) * s
    val cx = 50f
    val top = GROUND - h
    val color = motteColor(form)
    groundShadow(w * 1.05f, pose.hop)
    if (form == Form.TERRIER_HANTE) {
        // Le trou, devant, à côté.
        oval(Color(0xFF3A2A1E), cx + w + 6f, GROUND, 9f, 2.8f)
        oval(Color(0xFF120C08), cx + w + 6f, GROUND + 0.3f, 7f, 2f)
    }
    posed(pose, GROUND, block = {
        val body = if (tall) {
            Path().apply {
                moveTo(cx - w, GROUND)
                cubicTo(cx - w * 1.05f, GROUND - h * 0.5f, cx - w * 0.95f, top + 4f, cx - w * 0.55f, top + 1f)
                cubicTo(cx - w * 0.2f, top - 1f, cx + w * 0.3f, top - 1f, cx + w * 0.6f, top + 1.5f)
                cubicTo(cx + w * 0.95f, top + 4f, cx + w * 1.05f, GROUND - h * 0.5f, cx + w, GROUND)
                cubicTo(cx + w * 0.4f, GROUND + 1.2f, cx - w * 0.4f, GROUND + 1.2f, cx - w, GROUND)
                close()
            }
        } else {
            Path().apply {
                moveTo(cx - w, GROUND)
                cubicTo(cx - w * 1.08f, GROUND - h * 0.75f, cx - w * 0.6f, top, cx, top)
                cubicTo(cx + w * 0.6f, top, cx + w * 1.08f, GROUND - h * 0.75f, cx + w, GROUND)
                cubicTo(cx + w * 0.4f, GROUND + 1.5f, cx - w * 0.4f, GROUND + 1.5f, cx - w, GROUND)
                close()
            }
        }
        val bodyCy = GROUND - h * 0.48f
        drawBody(body, color, look, cx, bodyCy, maxOf(w, h * 0.6f))
        // Grains de terre ou de pierre.
        clipPath(body) {
            repeat(9) { i ->
                val px = cx - w + hash(i, 81) * 2 * w
                val py = top + 4f + hash(i, 82) * (h - 4f)
                oval(color.darker(0.3f), px, py, 0.9f + hash(i, 83) * 0.8f, 0.7f + hash(i, 84) * 0.5f, 0.5f)
            }
            if (form == Form.MONOLITHE) {
                // Mousse sur le sommet.
                oval(Color(0xFF6FA34A), cx - w * 0.15f, top + 1.5f, w * 0.8f, 3.2f, 0.9f)
            }
        }
        if (form == Form.CAILLOU || look.dirt >= 1f && form != Form.TERRIER_HANTE) {
            // Fissures de sécheresse.
            val crack = Path().apply {
                moveTo(cx - w * 0.5f, top + h * 0.25f)
                lineTo(cx - w * 0.35f, top + h * 0.38f)
                lineTo(cx - w * 0.45f, top + h * 0.5f)
                lineTo(cx - w * 0.3f, top + h * 0.62f)
                moveTo(cx + w * 0.55f, top + h * 0.35f)
                lineTo(cx + w * 0.42f, top + h * 0.48f)
                lineTo(cx + w * 0.5f, top + h * 0.56f)
            }
            drawPath(crack, color.darker(0.55f), style = roundStroke(0.9f))
        }
        // Végétation du sommet.
        when (form) {
            Form.CAILLOU -> Unit
            Form.POUSSE -> {
                blade(cx - 2f, top + 1f, 7f * s, -20f + sin(t * 1.3f) * 6f)
                stemFlower(cx + 1f, top + 0.5f, 12f * s, sin(t * 1.1f) * 7f, Color(0xFFF28BB5))
            }
            Form.JARDIN_AMBULANT -> {
                blade(cx - w * 0.5f, top + 4f, 7f * s, -30f + sin(t * 1.3f) * 6f)
                blade(cx + w * 0.55f, top + 4.5f, 6f * s, 25f + sin(t * 1.4f) * 6f)
                stemFlower(cx - w * 0.3f, top + 2f, 9f * s, -15f + sin(t * 1.1f) * 6f, Color(0xFFF2C14B))
                stemFlower(cx + 1f, top + 0.5f, 13f * s, sin(t * 1.2f + 1f) * 6f, Color(0xFFF28BB5))
                stemFlower(cx + w * 0.35f, top + 2.5f, 8f * s, 20f + sin(t * 1.0f + 2f) * 6f, Color(0xFF8FB8F2))
            }
            Form.MONOLITHE -> blade(cx + w * 0.3f, top + 1f, 4f * s, 15f + sin(t * 0.8f) * 4f)
            Form.TERRIER_HANTE -> {
                // Une herbe sèche et un petit fantôme qui flotte autour.
                blade(cx, top + 0.5f, 6f * s, -10f + sin(t * 1.3f) * 5f, Color(0xFF8A8A55))
                val gx = cx - w - 4f + sin(t * 0.9f) * 3f
                val gy = top + 4f + sin(t * 1.4f) * 2.5f
                drawGhost(gx, gy, 5f, t)
            }
            else -> {
                blade(cx, top + 0.5f, 9f * s, sin(t * 1.3f) * 9f)
                if (form != Form.MOTTE_BEBE) blade(cx + 3f, top + 1f, 6f * s, 25f + sin(t * 1.5f) * 6f)
            }
        }
        val face = FaceSpec(
            cx = cx,
            eyeY = top + h * (if (tall) 0.35f else 0.45f),
            gap = w * (if (tall) 0.38f else 0.3f),
            eyeR = 3.1f * s,
            mouthY = top + h * (if (tall) 0.35f else 0.45f) + 6f * s,
            skin = color,
            darkSkin = form == Form.TERRIER_HANTE,
            heavyLids = form == Form.MONOLITHE,
            glowEyes = form == Form.TERRIER_HANTE,
        )
        drawFace(face, look, pose)
    })
    return Anchors(Offset(cx, top - pose.hop), Offset(cx, top + h * 0.45f + 6f * s - pose.hop), maxOf(w, h * 0.6f))
}

private fun DrawScope.blade(x: Float, y: Float, len: Float, deg: Float, color: Color = Color(0xFF5DAE4E)) {
    withTransform({ rotate(deg, Offset(x, y)) }) {
        val p = Path().apply {
            moveTo(x - 1.2f, y)
            cubicTo(x - 1f, y - len * 0.5f, x - 0.3f, y - len * 0.8f, x + 0.6f, y - len)
            cubicTo(x + 0.6f, y - len * 0.6f, x + 1.1f, y - len * 0.3f, x + 1.2f, y)
            close()
        }
        drawPath(p, color)
        drawPath(p, color.darker(0.35f), style = Stroke(0.6f))
    }
}

private fun DrawScope.stemFlower(x: Float, y: Float, len: Float, deg: Float, petal: Color) {
    withTransform({ rotate(deg, Offset(x, y)) }) {
        line(Color(0xFF4F9A43), Offset(x, y), Offset(x, y - len), 1.2f)
        val fy = y - len
        repeat(5) { i ->
            val a = TAU * i / 5 - TAU / 4
            oval(petal, x + cos(a) * 2.2f, fy + sin(a) * 2.2f, 1.9f, 1.9f)
        }
        oval(Color(0xFFFFD23F), x, fy, 1.4f, 1.4f)
    }
}

private fun DrawScope.drawGhost(x: Float, y: Float, r: Float, t: Float) {
    val p = Path().apply {
        moveTo(x - r, y + r * 1.2f)
        cubicTo(x - r, y - r * 1.3f, x + r, y - r * 1.3f, x + r, y + r * 1.2f)
        lineTo(x + r * 0.5f, y + r * (0.8f + 0.2f * sin(t * 4f)))
        lineTo(x, y + r * 1.2f)
        lineTo(x - r * 0.5f, y + r * (0.8f + 0.2f * sin(t * 4f + 1f)))
        close()
    }
    drawPath(p, Color.White, alpha = 0.55f)
    oval(Color(0xFF3A3550), x - r * 0.35f, y - r * 0.1f, r * 0.15f, r * 0.22f, 0.7f)
    oval(Color(0xFF3A3550), x + r * 0.35f, y - r * 0.1f, r * 0.15f, r * 0.22f, 0.7f)
}

// ---------------------------------------------------------------- Accessoires

private fun DrawScope.drawGlasses(cx: Float, ey: Float, gap: Float, r: Float, round: Boolean) {
    val frame = Color(0xFF3A2F2A)
    for (side in listOf(-1f, 1f)) {
        val x = cx + side * gap
        if (round) drawCircle(frame, r * 1.45f, Offset(x, ey), style = Stroke(r * 0.28f))
        drawCircle(Color.White, r * 1.4f, Offset(x, ey), alpha = 0.12f)
    }
    line(frame, Offset(cx - gap + r * 1.45f, ey), Offset(cx + gap - r * 1.45f, ey), r * 0.28f)
}

private fun DrawScope.drawCrown(cx: Float, by: Float, w: Float) {
    val gold = Color(0xFFFFCF4A)
    val p = Path().apply {
        moveTo(cx - w, by)
        lineTo(cx - w, by - w * 0.6f)
        lineTo(cx - w * 0.5f, by - w * 0.25f)
        lineTo(cx, by - w * 0.85f)
        lineTo(cx + w * 0.5f, by - w * 0.25f)
        lineTo(cx + w, by - w * 0.6f)
        lineTo(cx + w, by)
        close()
    }
    drawPath(p, gold)
    drawPath(p, gold.darker(0.4f), style = Stroke(0.7f))
    oval(Color(0xFFE0524A), cx, by - w * 0.25f, w * 0.16f, w * 0.16f)
}
