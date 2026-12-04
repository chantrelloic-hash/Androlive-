package app.androlive.game

import androidx.compose.foundation.Canvas
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.runtime.Composable
import app.androlive.sim.Creature
import app.androlive.sim.Form
import app.androlive.sim.Illness
import app.androlive.sim.Lineage

// Placeholders Compose de DESIGN.md : formes simples, en attendant le vrai dessin (V4).
// Bulbe : cercle translucide dans un bocal. Plumo : cercle et deux ailes. Motte : demi-cercle et un brin d'herbe.

@Composable
fun CreatureArt(c: Creature, modifier: Modifier = Modifier) {
    // Détresse 24 : la créature pâlit.
    val alpha = if (c.distress >= 24.0) 0.35f else 1f
    val form = c.form
    val scale = when (form?.stage) {
        Form.Stage.BABY, null -> 0.6f
        Form.Stage.TEEN_CARED, Form.Stage.TEEN_SCRUFFY -> 0.8f
        else -> 1f
    }
    Canvas(modifier) {
        when (c.lineage) {
            Lineage.BULBE -> drawBulbe(scale, alpha, form)
            Lineage.PLUMO -> drawPlumo(scale, alpha, form)
            Lineage.MOTTE -> drawMotte(scale, alpha, form)
            else -> drawCircle(Color(0xFFDDDDDD).copy(alpha = alpha), size.minDimension * 0.3f * scale)
        }
        if (Illness.MOISI in c.illnesses) drawMold()
        drawEyes(scale, asleep = c.asleep)
    }
}

private fun DrawScope.drawBulbe(scale: Float, alpha: Float, form: Form?) {
    val jar = size.minDimension * 0.8f
    drawRoundRect(
        Color(0xFF6A8CA0),
        topLeft = Offset(center.x - jar / 2, center.y - jar / 2),
        size = Size(jar, jar),
        cornerRadius = androidx.compose.ui.geometry.CornerRadius(jar * 0.2f),
        style = Stroke(width = 4f),
    )
    val tint = when (form) {
        Form.TROUBLE, Form.VASARD -> Color(0xFF8C8C80)
        Form.MEDUSE_ROYALE -> Color(0xFFB59CF0)
        else -> Color(0xFF8EC9E8)
    }
    drawCircle(tint.copy(alpha = 0.6f * alpha), size.minDimension * 0.28f * scale)
}

private fun DrawScope.drawPlumo(scale: Float, alpha: Float, form: Form?) {
    val r = size.minDimension * 0.28f * scale
    val body = when (form) {
        Form.CORBEAU_NOTAIRE -> Color(0xFF3A3A44)
        Form.EBOURIFFE -> Color(0xFFE8C25A)
        else -> Color(0xFFF6D776)
    }.copy(alpha = alpha)
    for (side in listOf(-1f, 1f)) {
        val wing = Path().apply {
            moveTo(center.x + side * r * 0.8f, center.y)
            lineTo(center.x + side * r * 1.6f, center.y - r * 0.5f)
            lineTo(center.x + side * r * 1.4f, center.y + r * 0.4f)
            close()
        }
        drawPath(wing, body)
    }
    drawCircle(body, r)
    if (form == Form.PLUMET || form == Form.HERAUT) {
        drawLine(Color(0xFFD9534F), Offset(center.x, center.y - r), Offset(center.x + r * 0.3f, center.y - r * 1.5f), 6f)
    }
}

private fun DrawScope.drawMotte(scale: Float, alpha: Float, form: Form?) {
    val r = size.minDimension * 0.32f * scale
    val earth = (if (form == Form.CAILLOU) Color(0xFF8E8A84) else Color(0xFF8B6B4A)).copy(alpha = alpha)
    drawArc(earth, 180f, 180f, true, topLeft = Offset(center.x - r, center.y - r * 0.6f), size = Size(2 * r, 2 * r))
    if (form != Form.CAILLOU) {
        val grass = Color(0xFF5BAE5B).copy(alpha = alpha)
        drawLine(grass, Offset(center.x, center.y - r * 0.6f), Offset(center.x + r * 0.15f, center.y - r * 1.2f), 6f)
        if (form == Form.POUSSE || form == Form.JARDIN_AMBULANT) {
            drawCircle(Color(0xFFE57FB0).copy(alpha = alpha), r * 0.15f, Offset(center.x + r * 0.15f, center.y - r * 1.25f))
        }
    }
}

private fun DrawScope.drawEyes(scale: Float, asleep: Boolean) {
    val gap = size.minDimension * 0.08f * scale
    val eyeY = center.y - size.minDimension * 0.02f
    for (side in listOf(-1f, 1f)) {
        val eye = Offset(center.x + side * gap, eyeY)
        if (asleep) {
            drawLine(Color.Black, eye.copy(x = eye.x - 8f), eye.copy(x = eye.x + 8f), 4f)
        } else {
            drawCircle(Color.Black, 7f * scale + 3f, eye)
        }
    }
}

private fun DrawScope.drawMold() {
    val spots = listOf(Offset(-0.12f, 0.1f), Offset(0.1f, 0.14f), Offset(0.02f, -0.12f), Offset(-0.15f, -0.05f))
    spots.forEach { (dx, dy) ->
        drawCircle(Color(0xFF4E8A3A), size.minDimension * 0.025f, Offset(center.x + dx * size.minDimension, center.y + dy * size.minDimension))
    }
}
