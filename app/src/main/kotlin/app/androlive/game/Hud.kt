package app.androlive.game

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.androlive.game.art.Glyph
import app.androlive.game.art.GlyphIcon
import app.androlive.sim.Need
import app.androlive.sim.Tier

fun needGlyph(need: Need): Glyph = when (need) {
    Need.HUNGER -> Glyph.BOWL
    Need.CLEAN -> Glyph.DROP
    Need.MOOD -> Glyph.HEART
    Need.ENERGY -> Glyph.BOLT
}

fun tierColor(tier: Tier): Color = when (tier) {
    Tier.GOOD -> Color(0xFF5BAE5B)
    Tier.OK -> Color(0xFFE0B341)
    Tier.URGENT -> Color(0xFFE07B39)
    Tier.EMPTY -> Color(0xFFC94040)
}

private val needTint = mapOf(
    Need.HUNGER to Color(0xFFE59A3C),
    Need.CLEAN to Color(0xFF4FA7E0),
    Need.MOOD to Color(0xFFF0607E),
    Need.ENERGY to Color(0xFFE8B92E),
)

/** Une jauge en pastille : icône, nom, quatre crans colorés selon le palier. */
@Composable
fun NeedChip(need: Need, tier: Tier, modifier: Modifier = Modifier) {
    val filled = when (tier) {
        Tier.GOOD -> 4
        Tier.OK -> 3
        Tier.URGENT -> 2
        Tier.EMPTY -> 1
    }
    val color = tierColor(tier)
    Surface(modifier, shape = RoundedCornerShape(18.dp), color = MaterialTheme.colorScheme.surface, shadowElevation = 1.dp) {
        Row(Modifier.padding(horizontal = 10.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(
                Modifier.size(32.dp).clip(CircleShape).background(needTint.getValue(need).copy(alpha = 0.16f)),
                contentAlignment = Alignment.Center,
            ) { GlyphIcon(needGlyph(need), needTint.getValue(need), size = 20.dp) }
            Column(Modifier.weight(1f).padding(start = 8.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(needLabel(need), style = MaterialTheme.typography.labelLarge, modifier = Modifier.weight(1f))
                    Text(tierLabel(tier), style = MaterialTheme.typography.labelSmall, color = color)
                }
                Row(Modifier.padding(top = 4.dp), horizontalArrangement = Arrangement.spacedBy(3.dp)) {
                    repeat(4) { i ->
                        Box(
                            Modifier
                                .weight(1f)
                                .height(7.dp)
                                .clip(RoundedCornerShape(4.dp))
                                .background(if (i < filled) color else Color(0x1A000000)),
                        )
                    }
                }
            }
        }
    }
}

/** Bouton d'action rond, icône dessinée et libellé dessous. */
@Composable
fun ActionButton(
    label: String,
    glyph: Glyph,
    tint: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    selected: Boolean = false,
) {
    Column(
        modifier.alpha(if (enabled) 1f else 0.4f).width(64.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(
            Modifier
                .size(56.dp)
                .clip(CircleShape)
                .background(if (selected) tint else tint.copy(alpha = 0.16f))
                .border(2.dp, tint.copy(alpha = if (selected) 1f else 0.35f), CircleShape)
                .clickable(enabled = enabled, onClick = onClick),
            contentAlignment = Alignment.Center,
        ) { GlyphIcon(glyph, if (selected) Color.White else tint, size = 28.dp) }
        Text(
            label,
            style = MaterialTheme.typography.labelMedium,
            textAlign = TextAlign.Center,
            modifier = Modifier.padding(top = 4.dp),
            maxLines = 1,
        )
    }
}

/** Bulle de parole de la créature (refus, réactions). */
@Composable
fun SpeechBubble(text: String, modifier: Modifier = Modifier) {
    Surface(
        modifier,
        shape = RoundedCornerShape(topStart = 18.dp, topEnd = 18.dp, bottomEnd = 18.dp, bottomStart = 4.dp),
        color = MaterialTheme.colorScheme.surface,
        shadowElevation = 2.dp,
    ) {
        Text(text, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp))
    }
}

/** Petite étiquette arrondie (météo, âge). */
@Composable
fun Pill(text: String, modifier: Modifier = Modifier) {
    Surface(modifier, shape = RoundedCornerShape(50), color = Color.White.copy(alpha = 0.85f)) {
        Text(
            text,
            fontSize = 12.sp,
            fontWeight = FontWeight.Medium,
            color = Color(0xFF2E2633),
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
        )
    }
}

@Composable
fun SectionTitle(text: String) {
    Text(text, style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.primary, modifier = Modifier.fillMaxWidth())
}
