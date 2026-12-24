package `in`.dikhao.app.ui

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import kotlin.math.roundToInt

/** The colours of one look. Checked by ThemeTest, because pale text is the first thing older eyes lose. */
class Palette(
    val cream: Color, val card: Color, val mint: Color, val deep: Color, val line: Color,
    val ink: Color, val quiet: Color, val teal: Color, val onTeal: Color, val marigold: Color,
)

val Day = Palette(
    cream = Color(0xFFFAF8F3), card = Color.White, mint = Color(0xFFE1EFEB), deep = Color(0xFF172B2A), line = Color(0xFFDFDACE),
    ink = Color(0xFF172B2A), quiet = Color(0xFF52625F), teal = Color(0xFF00665D), onTeal = Color.White, marigold = Color(0xFFFFA000),
)
val Night = Palette(
    cream = Color(0xFF0E1918), card = Color(0xFF172625), mint = Color(0xFF1C3633), deep = Color(0xFF1C3633), line = Color(0xFF3A524E),
    ink = Color(0xFFF5F1E8), quiet = Color(0xFFB9C7C3), teal = Color(0xFF7ADBCB), onTeal = Color(0xFF06302B), marigold = Color(0xFFFFB433),
)

private fun between(a: Palette, b: Palette, f: Float) = when (f) {
    0f -> a
    1f -> b
    else -> Palette(
        lerp(a.cream, b.cream, f), lerp(a.card, b.card, f), lerp(a.mint, b.mint, f), lerp(a.deep, b.deep, f), lerp(a.line, b.line, f),
        lerp(a.ink, b.ink, f), lerp(a.quiet, b.quiet, f), lerp(a.teal, b.teal, f), lerp(a.onTeal, b.onTeal, f), lerp(a.marigold, b.marigold, f),
    )
}

private val LocalPalette = compositionLocalOf { Day }
/** 0 in the day, 1 at night, and in between while the look is changing. Read it while drawing, so that no text has to be laid out again. */
val LocalNight = staticCompositionLocalOf { { 0f } }

val Cream @Composable @ReadOnlyComposable get() = LocalPalette.current.cream
val Card @Composable @ReadOnlyComposable get() = LocalPalette.current.card
val Mint @Composable @ReadOnlyComposable get() = LocalPalette.current.mint
val Deep @Composable @ReadOnlyComposable get() = LocalPalette.current.deep
val Line @Composable @ReadOnlyComposable get() = LocalPalette.current.line
val Ink @Composable @ReadOnlyComposable get() = LocalPalette.current.ink
val Quiet @Composable @ReadOnlyComposable get() = LocalPalette.current.quiet
val Teal @Composable @ReadOnlyComposable get() = LocalPalette.current.teal
val OnTeal @Composable @ReadOnlyComposable get() = LocalPalette.current.onTeal
val Marigold @Composable @ReadOnlyComposable get() = LocalPalette.current.marigold

@Composable
fun DikhaoTheme(night: Boolean, content: @Composable () -> Unit) {
    val f = animateFloatAsState(if (night) 1f else 0f, tween(700, easing = FastOutSlowInEasing), label = "night")
    // The page is recoloured in a few steps, because doing it on every frame is too much for a slow phone.
    val step by remember { derivedStateOf { (f.value * STEPS).roundToInt() } }
    val p = remember(step) { between(Day, Night, step / STEPS) }
    CompositionLocalProvider(LocalPalette provides p, LocalNight provides remember { { f.value } }) {
        MaterialTheme(
            colorScheme = lightColorScheme(primary = p.teal, onPrimary = p.onTeal, background = p.cream, onBackground = p.ink, surface = p.cream, onSurface = p.ink, onSurfaceVariant = p.quiet, outline = p.line),
            typography = Letters,
            content = content,
        )
    }
}

private const val STEPS = 10f

private val Letters = Typography(
    headlineLarge = TextStyle(fontSize = 32.sp, lineHeight = 44.sp, fontWeight = FontWeight.Bold),
    headlineMedium = TextStyle(fontSize = 27.sp, lineHeight = 38.sp, fontWeight = FontWeight.Bold),
    titleLarge = TextStyle(fontSize = 21.sp, lineHeight = 31.sp, fontWeight = FontWeight.SemiBold),
    bodyLarge = TextStyle(fontSize = 19.sp, lineHeight = 30.sp),
    bodyMedium = TextStyle(fontSize = 17.sp, lineHeight = 26.sp),
    labelLarge = TextStyle(fontSize = 20.sp, lineHeight = 28.sp, fontWeight = FontWeight.SemiBold),
)
