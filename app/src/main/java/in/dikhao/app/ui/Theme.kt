package `in`.dikhao.app.ui

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp

val Cream = Color(0xFFFAF8F3)
val Ink = Color(0xFF172B2A)
val Teal = Color(0xFF00665D)
val Mint = Color(0xFFE1EFEB)
val Marigold = Color(0xFFFFA000)
val Quiet = Color(0xFF52625F)
val Line = Color(0xFFDFDACE)

@Composable
fun DikhaoTheme(content: @Composable () -> Unit) = MaterialTheme(
    colorScheme = lightColorScheme(primary = Teal, onPrimary = Color.White, background = Cream, onBackground = Ink, surface = Cream, onSurface = Ink, onSurfaceVariant = Quiet, outline = Line),
    typography = Typography(
        headlineLarge = TextStyle(fontSize = 32.sp, lineHeight = 44.sp, fontWeight = FontWeight.Bold),
        headlineMedium = TextStyle(fontSize = 27.sp, lineHeight = 38.sp, fontWeight = FontWeight.Bold),
        titleLarge = TextStyle(fontSize = 21.sp, lineHeight = 31.sp, fontWeight = FontWeight.SemiBold),
        bodyLarge = TextStyle(fontSize = 19.sp, lineHeight = 30.sp),
        bodyMedium = TextStyle(fontSize = 17.sp, lineHeight = 26.sp),
        labelLarge = TextStyle(fontSize = 20.sp, lineHeight = 28.sp, fontWeight = FontWeight.SemiBold),
    ),
    content = content,
)
