package app.androlive.game

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

/** Couleurs du jeu : crème, prune et corail, assorties aux créatures. */
val Cream = Color(0xFFFFF7EC)
val Plum = Color(0xFF5E4A8C)
val Coral = Color(0xFFE57A5F)

private val Colors = lightColorScheme(
    primary = Plum,
    onPrimary = Color.White,
    primaryContainer = Color(0xFFE9E0FA),
    onPrimaryContainer = Color(0xFF2C1F4A),
    secondary = Coral,
    onSecondary = Color.White,
    secondaryContainer = Color(0xFFFFE1D6),
    onSecondaryContainer = Color(0xFF4A1E10),
    background = Cream,
    onBackground = Color(0xFF2E2633),
    surface = Color.White,
    onSurface = Color(0xFF2E2633),
    surfaceVariant = Color(0xFFF3EBDF),
    onSurfaceVariant = Color(0xFF5F5566),
    outline = Color(0xFFD8CDBF),
)

@Composable
fun AndroliveTheme(content: @Composable () -> Unit) {
    MaterialTheme(colorScheme = Colors, content = content)
}
