package `in`.dikhao.app.ui

import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import `in`.dikhao.app.Dikhao
import `in`.dikhao.app.Dikhao.t
import `in`.dikhao.app.Page
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.unit.Dp

internal enum class Symbol(val path: String) {
    Search("M17 10a7 7 0 1 1-14 0a7 7 0 1 1 14 0 M15 15l6 6"),
    Back("M20 12H4m7-7-7 7 7 7"),
    Right("M9 6l6 6-6 6"),
    Forward("M4 12h16m-7-7 7 7-7 7"),
    Close("M6 6l12 12M18 6 6 18"),
    Check("M4 12l5 5L20 6"),
    Teach("M12 4v16M4 12h16"),
    Lessons("M12 6Q7 3 2 5v14q5-2 10 1 5-3 10-1V5q-5-2-10 1v14"),
    Import("M12 2v12m-5-5 5 5 5-5M3 14v4q0 3 3 3h12q3 0 3-3v-4"),
    Settings("M3 7h7m6 0h5M3 17h3m6 0h9M16 7a3 3 0 1 1-6 0a3 3 0 1 1 6 0M12 17a3 3 0 1 1-6 0a3 3 0 1 1 6 0"),
    Sound("M3 10v4m4-8v12m5-15v18m5-15v12m4-8v4"),
    Mute("M11 4 6 9H3v6h3l5 5ZM16 10l5 5m0-5-5 5"),
    Timer("M20 14a8 8 0 1 1-16 0a8 8 0 1 1 16 0 M10 2h4 M12 10v4l3 1 M18 7l1.5-1.5"),
    Star("M12 2.5l3 6 6.6 1-4.8 4.7 1.1 6.6-5.9-3.1-5.9 3.1 1.1-6.6-4.8-4.7 6.6-1Z"),
    Info("M22 12a10 10 0 1 1-20 0a10 10 0 1 1 20 0 M12 11v5M12 7.5v.2"),
    Play("M7 4l13 8-13 8Z"),
    Minus("M6 12h12"),
    Send("M21 3 3 10l8 3 3 8ZM21 3 11 13"),
    Delete("M4 7h16M9 7V4h6v3M6 7l1 13h10l1-13M10 11v5M14 11v5")
}

@Composable
internal fun Glyph(icon: Symbol, color: Color = Ink, size: Dp = 21.dp, solid: Boolean = false, modifier: Modifier = Modifier) {
    val path = remember(icon) { PathParser().parsePathString(icon.path).toPath() }
    Canvas(modifier.size(size)) {
        scale(this.size.width / 24f, pivot = Offset.Zero) {
            if (solid) drawPath(path, color)
            drawPath(path, color, style = Stroke(1.85f, cap = StrokeCap.Round, join = StrokeJoin.Round))
        }
    }
}

@Composable
internal fun RoundAction(icon: Symbol, label: String, active: Boolean = false, press: () -> Unit) {
    Box(Modifier.size(48.dp).clip(CircleShape).semantics { contentDescription = label }
        .clickable(role = Role.Button, onClick = press), contentAlignment = Alignment.Center) {
        Box(Modifier.size(40.dp).background(if (active) Mint else Card, CircleShape),
            contentAlignment = Alignment.Center) { Glyph(icon, if (active) Teal else Ink) }
    }
}
