package app.tunned.vpn.ui

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color

class Palette(
    val id: String,
    val title: String,
    val dark: Boolean,
    val bg: Color,
    val card: Color,
    val chip: Color,
    val border: Color,
    val text: Color,
    val sub: Color,
    val accent: Color,
    val onAccent: Color,
)

val BlackPalette = Palette(
    "black", "Black", true,
    bg = Color(0xFF000000), card = Color(0xFF0D0F13), chip = Color(0xFF171A21), border = Color(0xFF1E222B),
    text = Color(0xFFF5F7FA), sub = Color(0xFF8A92A3), accent = Color(0xFF3F7CFF), onAccent = Color.White,
)
val WhitePalette = Palette(
    "white", "White", false,
    bg = Color(0xFFF3F5F9), card = Color(0xFFFFFFFF), chip = Color(0xFFEAEDF3), border = Color(0xFFDFE3EB),
    text = Color(0xFF0C1220), sub = Color(0xFF677188), accent = Color(0xFF1F5BFF), onAccent = Color.White,
)
val BluePalette = Palette(
    "blue", "Tunned Blue", true,
    bg = Color(0xFF0B3BC2), card = Color(0x1FFFFFFF), chip = Color(0x29FFFFFF), border = Color(0x38FFFFFF),
    text = Color(0xFFFFFFFF), sub = Color(0xFFBFD0FA), accent = Color(0xFFFFFFFF), onAccent = Color(0xFF0B3BC2),
)

val Palettes = listOf(BlackPalette, WhitePalette, BluePalette)
fun paletteOf(id: String): Palette = Palettes.firstOrNull { it.id == id } ?: BlackPalette

val LocalPalette = staticCompositionLocalOf { BlackPalette }

val Good = Color(0xFF3DD68C)
val Warn = Color(0xFFF5B73B)
val Bad = Color(0xFFF2635F)

@Composable
fun TunnedTheme(themeId: String, content: @Composable () -> Unit) {
    val p = paletteOf(themeId)
    val scheme = if (p.dark) {
        darkColorScheme(primary = p.accent, onPrimary = p.onAccent, background = p.bg, surface = p.card, onSurface = p.text, onBackground = p.text)
    } else {
        lightColorScheme(primary = p.accent, onPrimary = p.onAccent, background = p.bg, surface = p.card, onSurface = p.text, onBackground = p.text)
    }
    CompositionLocalProvider(LocalPalette provides p) {
        MaterialTheme(colorScheme = scheme, content = content)
    }
}
