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
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp

/** The colours of one look. Checked by ThemeTest, because pale text is the first thing older eyes lose. */
class Palette(
    val cream: Color, val card: Color, val mint: Color, val deep: Color, val line: Color,
    val ink: Color, val quiet: Color, val teal: Color, val onTeal: Color, val marigold: Color,
    /** Only for taking something away. */
    val alert: Color, val onAlert: Color,
)

val Day = Palette(
    cream = Color(0xFFF5F6F6), card = Color.White, mint = Color(0xFFE3F4E9), deep = Color(0xFF151C19), line = Color(0xFFE1E5E3),
    ink = Color(0xFF151C19), quiet = Color(0xFF525C58), teal = Color(0xFF175742), onTeal = Color.White, marigold = Color(0xFFFFA000),
    alert = Color(0xFFA3271B), onAlert = Color.White,
)
val Night = Palette(
    cream = Color(0xFF101413), card = Color(0xFF1D2421), mint = Color(0xFF223C30), deep = Color(0xFF223C30), line = Color(0xFF3A524E),
    ink = Color(0xFFF5F8F6), quiet = Color(0xFFB9C7C3), teal = Color(0xFFA5E5BC), onTeal = Color(0xFF06302B), marigold = Color(0xFFFFB433),
    alert = Color(0xFFFFB4A6), onAlert = Color(0xFF3B0A04),
)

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
val Alert @Composable @ReadOnlyComposable get() = LocalPalette.current.alert
val OnAlert @Composable @ReadOnlyComposable get() = LocalPalette.current.onAlert
val AtNight @Composable @ReadOnlyComposable get() = LocalPalette.current === Night

@Composable
fun DikhaoTheme(night: Boolean, content: @Composable () -> Unit) {
    val f = animateFloatAsState(if (night) 1f else 0f, tween(LOOK_MS, easing = FastOutSlowInEasing), label = "night")
    val p = if (night) Night else Day
    CompositionLocalProvider(LocalPalette provides p, LocalNight provides remember { { f.value } }) {
        MaterialTheme(
            colorScheme = lightColorScheme(primary = p.teal, onPrimary = p.onTeal, background = p.cream, onBackground = p.ink, surface = p.cream, onSurface = p.ink, onSurfaceVariant = p.quiet, outline = p.line),
            typography = Letters,
            content = content,
        )
    }
}

/** How long a change between day and night takes. */
const val LOOK_MS = 420

private val Letters = Typography(
    headlineLarge = TextStyle(fontSize = 28.sp, lineHeight = 35.sp, letterSpacing = (-0.65).sp, fontWeight = FontWeight.Bold),
    headlineMedium = TextStyle(fontSize = 23.sp, lineHeight = 30.sp, letterSpacing = (-0.4).sp, fontWeight = FontWeight.SemiBold),
    titleLarge = TextStyle(fontSize = 18.sp, lineHeight = 24.sp, letterSpacing = (-0.15).sp, fontWeight = FontWeight.SemiBold),
    titleMedium = TextStyle(fontSize = 16.sp, lineHeight = 22.sp, fontWeight = FontWeight.SemiBold),
    bodyLarge = TextStyle(fontSize = 16.sp, lineHeight = 23.sp),
    bodyMedium = TextStyle(fontSize = 14.sp, lineHeight = 20.sp),
    labelLarge = TextStyle(fontSize = 16.sp, lineHeight = 22.sp, fontWeight = FontWeight.SemiBold),
    labelMedium = TextStyle(fontSize = 13.sp, lineHeight = 18.sp, fontWeight = FontWeight.Medium),
)
