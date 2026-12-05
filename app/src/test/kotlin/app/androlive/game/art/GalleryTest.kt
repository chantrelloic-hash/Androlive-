package app.androlive.game.art

import android.graphics.Bitmap
import android.graphics.Paint
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.CanvasDrawScope
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import app.androlive.sim.Form
import app.androlive.sim.Illness
import app.androlive.sim.Lineage
import app.androlive.sim.Oddity
import app.androlive.sim.Season
import app.androlive.sim.Sky
import app.androlive.sim.Weather
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File

/**
 * Aperçus des dessins, en PNG : la CI les publie en artifact « apercus ».
 * Ce ne sont pas des tests de non-régression, juste un moyen de voir le rendu sans téléphone.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [36])
class GalleryTest {
    private val outDir = File(System.getProperty("apercus.dir") ?: "build/apercus").apply { mkdirs() }

    private fun bitmap(w: Int, h: Int, block: DrawScope.() -> Unit): Bitmap {
        val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        CanvasDrawScope().draw(
            Density(1f),
            LayoutDirection.Ltr,
            androidx.compose.ui.graphics.Canvas(bmp.asImageBitmap()),
            Size(w.toFloat(), h.toFloat()),
        ) { block() }
        return bmp
    }

    private fun sheet(name: String, cells: List<List<Bitmap>>) {
        val cw = cells.first().first().width
        val ch = cells.first().first().height
        val cols = cells.maxOf { it.size }
        val out = Bitmap.createBitmap(cw * cols, ch * cells.size, Bitmap.Config.ARGB_8888)
        val c = android.graphics.Canvas(out)
        cells.forEachIndexed { r, row -> row.forEachIndexed { i, b -> c.drawBitmap(b, (i * cw).toFloat(), (r * ch).toFloat(), Paint()) } }
        File(outDir, "$name.png").outputStream().use { out.compress(Bitmap.CompressFormat.PNG, 100, it) }
        // Copie JPEG légère, imprimée dans le journal de la CI (lisible sans télécharger d'artifact).
        File(outDir, "jpg").mkdirs()
        File(outDir, "jpg/$name.jpg").outputStream().use { out.compress(Bitmap.CompressFormat.JPEG, 80, it) }
    }

    private val day = Ambience(13f, Weather(18.0, Sky.SUN, null, Season.SPRING))

    private fun cell(look: Look, t: Float = 1.0f, reaction: Reaction? = null, since: Float = 0f, amb: Ambience = day) =
        bitmap(360, 300) {
            drawScene(amb, t)
            creatureBox { drawCreature(look, poseAt(t, look, reaction, since)) }
        }

    private fun forms(lineage: Lineage) = Form.entries.filter { it.lineage == lineage }

    private fun base(form: Form) = Look(form.lineage, form, sizeOf(form.stage), Expression.HAPPY)

    @Test
    fun especes() {
        Lineage.entries.filter { !it.isHybrid }.forEach { lineage ->
            val rows = forms(lineage).map { form ->
                val b = base(form)
                listOf(
                    cell(b),
                    cell(b.copy(expression = Expression.CALM), t = 2.1f, reaction = Reaction.EAT, since = 0.2f),
                    cell(b.copy(expression = Expression.SAD, dirt = 0.6f, hungry = true, tired = true)),
                    cell(b.copy(expression = Expression.MISERABLE, dirt = 1f, pallor = 0.6f, illnesses = setOf(Illness.MOISI, Illness.RHUME))),
                    cell(b.copy(asleep = true), t = 3.3f, amb = Ambience(23f, Weather(8.0, Sky.CLOUDS, null, Season.AUTUMN))),
                )
            }
            sheet("espece-${lineage.name.lowercase()}", rows)
        }
    }

    @Test
    fun reactions() {
        val looks = listOf(Form.BULBE_BEBE, Form.PLUMET, Form.POUSSE).map(::base)
        val rows = looks.map { look ->
            Reaction.entries.map { r -> cell(look, t = 4f, reaction = r, since = r.seconds * 0.35f) }
        }
        sheet("reactions", rows)
    }

    @Test
    fun meteo() {
        val look = base(Form.PLUMO_BEBE)
        val skies = listOf(
            Ambience(7f, Weather(2.0, Sky.SNOW, null, Season.WINTER)) to look.copy(accessories = setOf(Accessory.SCARF)),
            Ambience(15f, Weather(12.0, Sky.RAIN, Oddity.FROG_RAIN, Season.SPRING)) to look.copy(accessories = setOf(Accessory.UMBRELLA)),
            Ambience(16f, Weather(34.0, Sky.SUN, null, Season.SUMMER)) to look.copy(accessories = setOf(Accessory.FAN), illnesses = setOf(Illness.COUP_DE_CHALEUR)),
            Ambience(19f, Weather(10.0, Sky.STORM, null, Season.AUTUMN)) to look,
            Ambience(10f, Weather(9.0, Sky.FOG, Oddity.UPSIDE_DOWN_RAINBOW, Season.AUTUMN)) to look,
        )
        sheet("meteo", listOf(skies.map { (amb, l) -> cell(l, t = 5f, amb = amb) }))
    }

    @Test
    fun oeufsEtTombe() {
        val eggs = listOf(null, Lineage.BULBE, Lineage.PLUMO, Lineage.MOTTE).map { l ->
            bitmap(360, 300) {
                drawScene(day, 1f)
                creatureBox { drawEgg(l, 1f, crack = if (l == Lineage.MOTTE) 0.8f else 0f) }
            }
        }
        val graves = listOf(false, true).map { egg ->
            bitmap(360, 300) {
                drawScene(Ambience(7.5f, Weather(6.0, Sky.CLOUDS, null, Season.AUTUMN)), 1f)
                creatureBox { drawGrave(Lineage.PLUMO, 1f, egg) }
            }
        }
        sheet("oeufs-tombe", listOf(eggs, graves))
    }

    @Test
    fun icones() {
        val cells = Glyph.entries.map { g ->
            bitmap(96, 96) {
                drawRect(androidx.compose.ui.graphics.Color.White)
                inUnits(12f, 12f, 72f * 100f / 24f) { drawGlyph(g, androidx.compose.ui.graphics.Color(0xFF5E4A8C)) }
            }
        }
        sheet("icones", listOf(cells))
    }
}
