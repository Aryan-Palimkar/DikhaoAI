package `in`.dikhao.app.ui

import android.app.Activity
import android.graphics.Bitmap
import android.os.Handler
import android.os.Looper
import android.view.PixelCopy
import android.view.Window
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.ui.res.painterResource
import `in`.dikhao.app.R
import androidx.compose.foundation.interaction.InteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathOperation
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.hypot
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlin.coroutines.resume
import kotlin.math.sin

// Everything here moves once and then rests. Nothing blinks, and text never moves while it is being read.
// If animations are turned off on the phone, all of it appears at once.

/** Changes to the other look, which opens as a growing circle from the given place. */
val LocalNewLook = staticCompositionLocalOf<(Offset, Boolean) -> Unit> { { _, _ -> } }

/** What the window shows now. Taken only when it is needed, because keeping one ready slows every page. */
private suspend fun picture(window: Window): ImageBitmap? = suspendCancellableCoroutine { wait ->
    val view = window.decorView
    val bitmap = Bitmap.createBitmap(view.width.coerceAtLeast(1), view.height.coerceAtLeast(1), Bitmap.Config.ARGB_8888)
    runCatching {
        PixelCopy.request(window, bitmap, { done -> wait.resume(if (done == PixelCopy.SUCCESS) bitmap.asImageBitmap() else null) }, Handler(Looper.getMainLooper()))
    }.onFailure { wait.resume(null) }
}

/** A picture of the old look lies underneath while the new page opens over it, so the page has to be coloured only once. */
@Composable
fun NewLook(choose: (Boolean) -> Unit, content: @Composable () -> Unit) {
    val window = (LocalView.current.context as? Activity)?.window
    val scope = rememberCoroutineScope()
    val grow = remember { Animatable(1f) }
    var old by remember { mutableStateOf<ImageBitmap?>(null) }
    var from by remember { mutableStateOf(Offset.Zero) }
    val last = remember { arrayOfNulls<Job>(1) }
    val change: (Offset, Boolean) -> Unit = { at, on ->
        val before = last[0]
        last[0] = scope.launch {
            before?.cancelAndJoin()
            grow.snapTo(0f); from = at
            old = window?.let { picture(it) }
            choose(on)
            try { grow.animateTo(1f, tween(LOOK_MS, easing = FastOutSlowInEasing)) } finally { old = null }
        }
    }
    CompositionLocalProvider(LocalNewLook provides change) {
        old?.let { picture -> Canvas(Modifier.fillMaxSize()) { drawImage(picture) } }
        // A round clip is drawn quickly by the phone itself. Cutting a hole in the picture instead is several times slower.
        Box(Modifier.fillMaxSize().graphicsLayer {
            val open = grow.value
            clip = old != null
            shape = if (old == null) RectangleShape else object : Shape {
                override fun createOutline(size: Size, layoutDirection: LayoutDirection, density: Density): Outline {
                    val far = hypot(maxOf(from.x, size.width - from.x), maxOf(from.y, size.height - from.y)) * open
                    return Outline.Rounded(RoundRect(Rect(from, far), CornerRadius(far)))
                }
            }
        }) { content() }
    }
}

/** A button gives a little under the finger, so that a press is felt to have worked. */
@Composable
fun Modifier.gives(touch: InteractionSource): Modifier {
    val down by touch.collectIsPressedAsState()
    val s by animateFloatAsState(if (down) 0.965f else 1f, spring(dampingRatio = 0.55f, stiffness = 700f), label = "press")
    return graphicsLayer { scaleX = s; scaleY = s }
}

/** Rises a short way into place. It can be pressed from the start. */
@Composable
fun Modifier.rises(from: Dp, after: Int = 0): Modifier {
    val come = remember { Animatable(0f) }
    LaunchedEffect(Unit) { come.animateTo(1f, tween(460, after, FastOutSlowInEasing)) }
    return graphicsLayer { translationY = (1 - come.value) * from.toPx(); alpha = 0.3f + 0.7f * come.value }
}

/** Dikhao's one mark, the same as on the launcher: a finger pressing inside the ring, in a speech bubble. */
@Composable
fun Mark(size: Dp, draws: Boolean = false) =
    Image(painterResource(if (AtNight) R.drawable.icon_ring_night else R.drawable.icon_ring), null, Modifier.size(size).then(if (draws) Modifier.rises(6.dp) else Modifier))

/** The mark while there is something to wait for: a short line goes round it. */
@Composable
fun MarkWorking(size: Dp) {
    val turn = rememberInfiniteTransition(label = "works").animateFloat(0f, 360f, infiniteRepeatable(tween(1800, easing = LinearEasing)), label = "turn")
    val track = Line; val line = Teal
    Box(Modifier.size(size * 1.8f), contentAlignment = Alignment.Center) {
        Canvas(Modifier.matchParentSize()) {
            val wide = 5.dp.toPx()
            val round = Size(this.size.width - wide, this.size.height - wide)
            drawArc(track, 0f, 360f, false, Offset(wide / 2, wide / 2), round, style = Stroke(wide))
            drawArc(line, turn.value - 90f, 80f, false, Offset(wide / 2, wide / 2), round, style = Stroke(wide, cap = StrokeCap.Round))
        }
        Mark(size)
    }
}

/** The mark when a task is finished: it settles into place, two rings open round it, and a tick lands on it. */
@Composable
fun MarkDone(size: Dp) {
    val come = remember { Animatable(0f) }
    val rings = remember { Animatable(0f) }
    val tick = remember { Animatable(0f) }
    LaunchedEffect(Unit) {
        launch { come.animateTo(1f, spring(dampingRatio = 0.6f, stiffness = 260f)) }
        launch { rings.animateTo(1f, tween(1300, 250, LinearEasing)) }
        tick.animateTo(1f, tween(320, 420, FastOutSlowInEasing))
    }
    val gold = Marigold
    Box(Modifier.size(size * 1.6f), contentAlignment = Alignment.Center) {
        Canvas(Modifier.matchParentSize()) {
            for (k in 0..1) {
                val open = ((rings.value - k * 0.25f) / 0.75f).coerceIn(0f, 1f)
                if (open > 0f && open < 1f) drawCircle(gold.copy(alpha = 0.6f * (1 - open)), this.size.minDimension * (0.3f + 0.2f * open), style = Stroke(6.dp.toPx() * (1 - open)))
            }
        }
        Box(Modifier.size(size).graphicsLayer { val s = 0.7f + 0.3f * come.value; scaleX = s; scaleY = s }) {
            Mark(size)
            Box(Modifier.align(Alignment.TopEnd).offset(size * 0.1f, -size * 0.08f).graphicsLayer { scaleX = tick.value; scaleY = tick.value }
                .size(size * 0.38f).background(Cream, CircleShape).padding(3.dp).background(Teal, CircleShape), contentAlignment = Alignment.Center) {
                Glyph(Symbol.Check, OnTeal, size * 0.2f)
            }
        }
    }
}

/** How many of [n] things show by now, as they appear one after another. They do it once, also when the phone is turned. */
@Composable
fun oneByOne(n: Int, each: Int, after: Int = 0): Int {
    var over by rememberSaveable(n) { mutableStateOf(false) }
    val count = remember(n) { Animatable(if (over) n.toFloat() else 0f) }
    LaunchedEffect(n) { count.animateTo(n.toFloat(), tween(n * each, after, LinearEasing)); over = true }
    val shown by remember(n) { derivedStateOf { count.value.toInt() } }
    return shown
}

/** Sun by day, moon by night. The knob is solid and the picture inside it changes as it slides. */
@Composable
fun SunAndMoon() {
    val night = LocalNight.current
    Canvas(Modifier.size(82.dp, 48.dp)) {
        val f = night()
        val h = size.height; val w = size.width
        val dark = Color(0xFF172B2A); val sky = lerp(Color(0xFFF3D9A4), Color(0xFF24504B), f); val edge = lerp(Color(0xFF8A6A2B), Color(0xFF7ADBCB), f)
        drawRoundRect(sky, cornerRadius = CornerRadius(h / 2))
        drawRoundRect(edge, Offset(1.dp.toPx(), 1.dp.toPx()), Size(w - 2.dp.toPx(), h - 2.dp.toPx()), CornerRadius(h / 2), Stroke(2.dp.toPx()))
        // The one she can change to waits at the other end.
        moon(Offset(w - h / 2, h / 2), h * 0.17f, dark.copy(alpha = 0.75f * (1 - f * 2).coerceAtLeast(0f)), 1f)
        sun(Offset(h / 2, h / 2), h * 0.12f, Color.White.copy(alpha = 0.85f * (f * 2 - 1).coerceAtLeast(0f)), 1f)
        val x = h / 2 + (w - h) * f
        val at = Offset(x, h / 2); val knob = h / 2 - 5.dp.toPx()
        drawCircle(Color.Black.copy(alpha = 0.16f), knob, at + Offset(0f, 2.dp.toPx()))
        drawCircle(lerp(Color.White, Color(0xFF0E1918), f), knob, at)
        rotate(f * 90f, at) { sun(at, h * 0.15f * (1 - f * 0.1f), lerp(Color(0xFFE08600), Color(0xFFFFE2A6), f), 1 - f * 2.2f, bite = f) }
    }
}

private fun DrawScope.sun(at: Offset, r: Float, color: Color, rays: Float, bite: Float = 0f) {
    if (color.alpha == 0f) return
    if (bite <= 0f) drawCircle(color, r, at) else moon(at, r * (1 + 0.35f * bite), color, bite)
    if (rays > 0f) for (i in 0..7) {
        val a = i * PI.toFloat() / 4; val d = Offset(cos(a), sin(a))
        drawLine(color, at + d * (r * 1.5f), at + d * (r * (1.5f + 0.6f * rays)), r * 0.28f, StrokeCap.Round)
    }
}

/** A disc with a second disc taken out of it. [bite] says how far that one has moved in. */
private fun DrawScope.moon(at: Offset, r: Float, color: Color, bite: Float) {
    if (color.alpha == 0f) return
    val shift = r * (2.1f - 1.55f * bite)
    val out = Path().apply { addOval(Rect(at, r)) }
    val cut = Path().apply { addOval(Rect(at + Offset(shift * 0.8f, -shift * 0.6f), r * 0.92f)) }
    drawPath(Path.combine(PathOperation.Difference, out, cut), color)
}

private val petals = kotlin.random.Random(5).let { r -> List(26) { (it + r.nextFloat()) / 26 to r.nextFloat() } }

/** Marigold petals, as at a welcome. They fall once and are gone. */
@Composable
fun Petals() {
    val fall = remember { Animatable(0f) }
    LaunchedEffect(Unit) { fall.animateTo(1f, tween(2600, 300, LinearEasing)) }
    val gold = Marigold; val deep = Color(0xFFF07C00); val leaf = Color(0xFF4AA479)
    Canvas(Modifier.fillMaxSize()) {
        val t = fall.value
        if (t > 0f && t < 1f) for ((i, petal) in petals.withIndex()) {
            val (across, seed) = petal
            val own = ((t - seed * 0.35f) / 0.65f).coerceIn(0f, 1f)
            if (own == 0f || own == 1f) continue
            val x = size.width * across + sin(own * 5f + i) * 18.dp.toPx()
            val y = -20.dp.toPx() + own * size.height * (0.55f + 0.4f * seed)
            val s = (7 + 5 * seed).dp.toPx()
            rotate(own * 300f * (if (i % 2 == 0) 1 else -1) + i * 40f, Offset(x, y)) {
                drawOval((if (i % 5 == 0) leaf else if (i % 3 == 0) deep else gold).copy(alpha = (1 - own) * 0.95f), Offset(x - s / 2, y - s), Size(s, s * 2))
            }
        }
    }
}
