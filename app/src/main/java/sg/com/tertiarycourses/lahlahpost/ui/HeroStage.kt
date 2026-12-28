package sg.com.tertiarycourses.lahlahpost.ui

import android.animation.ValueAnimator
import android.content.Context
import android.view.accessibility.AccessibilityManager
import androidx.compose.animation.core.withInfiniteAnimationFrameNanos
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.PathMeasure
import androidx.compose.ui.graphics.PointMode
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.LifecycleResumeEffect
import kotlin.math.PI
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.roundToInt
import kotlin.math.sin
import sg.com.tertiarycourses.lahlahpost.Mode
import sg.com.tertiarycourses.lahlahpost.Network
import sg.com.tertiarycourses.lahlahpost.R

private const val TURN = 7f
private const val SETTLED = 4f
private const val WIDTH = 354f
private const val HEIGHT = 262f

/**
 * The sign-in screen's hero, the same as the iPhone app's HeroStage: the paper plane delivers a
 * video, then a social post, and each network shows it its own way. Every frame is worked out
 * from the time alone, so it can be paused, or held still for people who turn motion off.
 *
 * [paused]: something else has the person's attention, such as the keyboard.
 */
@Composable
fun HeroStage(mode: Mode, onMode: (Mode) -> Unit, modifier: Modifier = Modifier, paused: Boolean = false) {
    val context = LocalContext.current
    var still by remember { mutableStateOf(!ValueAnimator.areAnimatorsEnabled()) }
    var talkBack by remember { mutableStateOf(false) }
    // Read again on return, since both are changed in the phone's settings.
    LifecycleResumeEffect(Unit) {
        still = !ValueAnimator.areAnimatorsEnabled()
        talkBack = (context.getSystemService(Context.ACCESSIBILITY_SERVICE) as AccessibilityManager).isTouchExplorationEnabled
        onPauseOrDispose { }
    }
    // Set once the person picks a tab: the two then stop taking turns.
    var chosen by rememberSaveable { mutableStateOf(false) }
    val time = remember(mode) { mutableFloatStateOf(0f) }
    val takesTurns = !chosen && !paused && !still && !talkBack
    val swap by rememberUpdatedState { onMode(if (mode == Mode.VIDEO) Mode.SOCIAL else Mode.VIDEO) }

    LaunchedEffect(time, paused, still, takesTurns) {
        if (still) { time.floatValue = SETTLED; return@LaunchedEffect }
        var last = 0L
        // A pause lets the cards finish arriving first.
        while (!paused || time.floatValue < 2.2f) {
            withInfiniteAnimationFrameNanos { now ->
                // No jump after time away from the screen.
                if (last != 0L) time.floatValue += ((now - last) / 1e9f).coerceAtMost(0.1f)
                last = now
            }
            if (takesTurns && time.floatValue >= TURN) { swap(); break }
        }
    }

    Column(modifier, Arrangement.spacedBy(14.dp)) {
        val line = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.12f)
        Row(
            Modifier.fillMaxWidth().selectableGroup().drawBehind { drawRect(line, Offset(0f, size.height - 1.dp.toPx()), Size(size.width, 1.dp.toPx())) },
            Arrangement.spacedBy(24.dp),
        ) {
            listOf("A video" to Mode.VIDEO, "A social post" to Mode.SOCIAL).forEach { (title, value) ->
                val on = mode == value
                Box(
                    Modifier.selectable(on, role = Role.Tab) { chosen = true; time.floatValue = 0f; onMode(value) }.heightIn(min = 48.dp)
                        .drawBehind { if (on) drawRect(Ember, Offset(0f, size.height - 3.dp.toPx()), Size(size.width, 3.dp.toPx())) },
                    Alignment.Center,
                ) {
                    Text(title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold,
                        color = if (on) MaterialTheme.colorScheme.onBackground else MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
        BoxWithConstraints(Modifier.fillMaxWidth().aspectRatio(WIDTH / HEIGHT).clearAndSetSemantics {
            contentDescription = if (mode == Mode.VIDEO) "Illustration of one video posted to YouTube, Instagram and TikTok"
            else "Illustration of one post shared on LinkedIn, Instagram and Facebook"
        }) {
            // Drawn at one size and scaled to the width it is given, so nothing reflows on a tablet or with large text.
            CompositionLocalProvider(LocalDensity provides Density(constraints.maxWidth / WIDTH, 1f), LocalLayoutDirection provides LayoutDirection.Ltr) {
                Scene(mode, { time.floatValue }, if (takesTurns) TURN - 0.45f else Float.POSITIVE_INFINITY)
            }
        }
    }
}

// One frame. The time is only read while drawing, so a new frame never lays anything out again.

/** Where the plane waits. The cards leave this corner free. */
private val home = Offset(44f, 212f)
private const val FLIGHT = 1.5f

private fun lands(i: Int) = 0.35f + i * 0.28f
/** How far "Posted" has appeared, from 0 to 1. */
private fun posted(i: Int, t: Float) = ((t - lands(i) - 0.75f) / 0.25f).unit
private val Float.unit get() = coerceIn(0f, 1f)
private fun overshoot(p: Float): Float { val q = p - 1; return 1 + 2.5f * q * q * q + 1.5f * q * q }

@Composable
private fun Scene(mode: Mode, t: () -> Float, leaves: Float) = Box(Modifier.fillMaxSize()) {
    if (mode == Mode.VIDEO) {
        Card(0, Rect(0f, 0f, 222f, 153f), -5f, t, leaves) {
            Heading(Network.YOUTUBE, "Build your first app") { posted(0, t()) }
            Clip(t, Modifier.weight(1f).fillMaxWidth().clip(RoundedCornerShape(10.dp)), wide = true) {
                Canvas(Modifier.align(Alignment.BottomStart).fillMaxWidth().height(4.dp)) {
                    drawRect(Color.Black.copy(alpha = 0.25f))
                    drawRect(Color.Red, size = Size(size.width * (t() / TURN % 1), size.height))
                }
            }
        }
        Card(1, Rect(98f, 127f, 222f, 262f), 6f, t, leaves) {
            Heading(Network.INSTAGRAM, "") { posted(1, t()) }
            Clip(t, Modifier.weight(1f).fillMaxWidth().clip(RoundedCornerShape(10.dp)), caption = 0.86f)
        }
        Phone(2, Rect(234f, 0f, 354f, 262f), t, leaves)
    } else {
        Card(0, Rect(0f, 0f, 188f, 118f), -5f, t, leaves) {
            Heading(Network.LINKEDIN, "Clay Corner") { posted(0, t()) }
            Text(buildAnnotatedString {
                append("Eight places. One weekend. Your first bowl. ")
                withStyle(SpanStyle(MaterialTheme.colorScheme.primary)) { append("#pottery") }
            }, color = MaterialTheme.colorScheme.onSurface, fontSize = 14.5.sp, lineHeight = 19.sp)
        }
        Card(1, Rect(88f, 104f, 198f, 262f), 6f, t, leaves) {
            Heading(Network.INSTAGRAM, "") { posted(1, t()) }
            Bowl(t, Modifier.weight(1f).fillMaxWidth().clip(RoundedCornerShape(10.dp)))
            Small("Your first bowl", 11.5.sp, FontWeight.Medium)
        }
        Card(2, Rect(208f, 0f, 354f, 262f), 7f, t, leaves) {
            Heading(Network.FACEBOOK, "") { posted(2, t()) }
            Text("Never touched clay before? Join our beginners' weekend.", color = MaterialTheme.colorScheme.onSurface, fontSize = 13.sp, lineHeight = 16.5.sp)
            Bowl(t, Modifier.weight(1f).fillMaxWidth().clip(RoundedCornerShape(10.dp)))
        }
    }
    Plane(t)
}

// Cards

private val warmShadow = Color(0xFF5C2611)

/** Puts a card in its place; it starts from the plane's corner and settles with a small overshoot. */
private fun Modifier.place(i: Int, r: Rect, tilt: Float, round: Float, t: () -> Float, leaves: Float) =
    offset(r.left.dp, r.top.dp).size(r.width.dp, r.height.dp).graphicsLayer {
        val now = t()
        val p = ((now - lands(i)) / 0.6f).unit
        val away = 1 - overshoot(p)
        val gone = ((now - leaves) / 0.35f).unit
        val bob = if (p < 1) 0f else sin(now * 1.3f + i * 2) * 1.6f
        rotationZ = away * tilt * 2
        scaleX = 1 - 0.35f * away
        scaleY = scaleX
        translationX = (home.x - r.center.x) * 0.55f * away * density
        translationY = ((home.y - r.center.y) * 0.55f * away + bob + gone * 14) * density
        alpha = (p * 4).unit * (1 - gone)
        shadowElevation = 9.dp.toPx()
        shape = RoundedCornerShape(round.dp)
        ambientShadowColor = warmShadow
        spotShadowColor = warmShadow
    }

@Composable
private fun Card(i: Int, r: Rect, tilt: Float, t: () -> Float, leaves: Float, content: @Composable ColumnScope.() -> Unit) = Column(
    Modifier.place(i, r, tilt, 16f, t, leaves).background(MaterialTheme.colorScheme.surfaceContainerLow, RoundedCornerShape(16.dp)).padding(8.dp),
    Arrangement.spacedBy(6.dp), content = content,
)

@Composable
private fun Phone(i: Int, r: Rect, t: () -> Float, leaves: Float) = Box(
    Modifier.place(i, r, 7f, 23f, t, leaves).background(Ink, RoundedCornerShape(23.dp)).border(1.dp, Color.White.copy(alpha = 0.14f), RoundedCornerShape(23.dp)).padding(5.dp),
) {
    Clip(t, Modifier.fillMaxSize().clip(RoundedCornerShape(18.dp))) {
        // Always the dark logo: the picture behind it is bright in both themes.
        Image(painterResource(R.drawable.tiktok), null, Modifier.padding(9.dp).size(20.dp), colorFilter = ColorFilter.tint(Color(0xFF010101)))
        Column(
            Modifier.align(Alignment.BottomStart).fillMaxWidth().background(Brush.verticalGradient(0f to Color.Transparent, 0.5f to Color.Black.copy(alpha = 0.85f)))
                .padding(9.dp).padding(top = 26.dp),
            Arrangement.spacedBy(2.dp),
        ) {
            Small("@yourcompany", 11.sp, FontWeight.Bold, Color.White)
            Posted(GoodOnDark, TransformOrigin(0f, 0.5f)) { posted(i, t()) }
        }
    }
}

@Composable
private fun Heading(network: Network, name: String, shown: () -> Float) = Row(Modifier.height(17.dp), Arrangement.spacedBy(6.dp), Alignment.CenterVertically) {
    NetworkIcon(network.id, 17.dp)
    Small(name, 12.sp, FontWeight.SemiBold, modifier = Modifier.weight(1f))
    Posted(good, TransformOrigin(1f, 0.5f), shown)
}

@Composable
private fun Posted(color: Color, origin: TransformOrigin, shown: () -> Float) =
    Small("✓ Posted", 11.5.sp, FontWeight.Bold, color, Modifier.graphicsLayer {
        alpha = shown()
        scaleX = 0.6f + 0.4f * alpha
        scaleY = scaleX
        transformOrigin = origin
    })

@Composable
private fun Small(text: String, size: TextUnit, weight: FontWeight, color: Color = MaterialTheme.colorScheme.onSurface, modifier: Modifier = Modifier) =
    Text(text, modifier, color, fontSize = size, lineHeight = size * 1.25f, letterSpacing = 0.sp, fontWeight = weight, maxLines = 1, softWrap = false)

// The plane

/** A loop out over the cards and back to its corner. */
private val route = Path().apply {
    moveTo(home.x, home.y)
    cubicTo(90f, 120f, 160f, 20f, 250f, 40f)
    cubicTo(400f, 70f, 190f, 300f, home.x, home.y)
}
private val routeMeasure = PathMeasure().apply { setPath(route, false) }

@Composable
private fun Plane(t: () -> Float) {
    val trail = remember { Path() }
    /** How far round the loop, eased at both ends. */
    fun flown(): Float { val p = (t() / FLIGHT).unit; return p * p * (3 - 2 * p) }
    fun at(p: Float) = routeMeasure.getPosition(routeMeasure.length * p.unit)

    // In a layer of its own, so a new frame redraws this and not the page behind it.
    Canvas(Modifier.fillMaxSize().graphicsLayer { }) {
        val p = flown()
        if (p >= 1) return@Canvas
        trail.reset()
        routeMeasure.getSegment(routeMeasure.length * (p - 0.3f).unit, routeMeasure.length * (p - 0.05f).unit, trail, true)
        scale(density, Offset.Zero) {
            drawPath(trail, Ember, ((1 - p) * 5).unit, Stroke(3f, cap = StrokeCap.Round, pathEffect = PathEffect.dashPathEffect(floatArrayOf(1f, 8f))))
        }
    }
    PlaneMark(50.dp, Modifier.graphicsLayer {
        val p = flown()
        val flying = p > 0 && p < 1
        val here = if (flying) at(p) else home
        val rest = sin(t() * 2.2f)
        translationX = (here.x - 25) * density
        translationY = (here.y - 25 + if (flying) 0f else rest * 4) * density
        rotationZ = if (!flying) rest * 5 else {
            val way = at(p + 0.01f) - at(p - 0.01f)
            // The drawing points up and to the right already.
            val heading = atan2(way.y, way.x) * 180 / PI.toFloat() + 45
            // Turns back to its resting angle over the last stretch.
            heading.wrap(360f) * (1 - ((p - 0.86f) / 0.14f).unit)
        }
    }, MaterialTheme.colorScheme.onBackground)
}

private fun Float.wrap(by: Float) = this - by * (this / by).roundToInt()

// The drawings

private fun path(build: Path.() -> Unit) = Path().apply(build)

/** Maps the drawing's box onto the frame, filling it and cropping what's over. */
private inline fun DrawScope.fit(box: Rect, crossinline draw: DrawScope.() -> Unit) {
    val s = max(size.width / box.width, size.height / box.height)
    withTransform({
        translate(size.width / 2, size.height / 2)
        scale(s, s, Offset.Zero)
        translate(-box.center.x, -box.center.y)
    }) { draw() }
}

private fun DrawScope.oval(color: Long, x: Float, y: Float, w: Float, h: Float) = drawOval(Color(color), Offset(x, y), Size(w, h))

private val shirt = path { moveTo(30f, 320f); cubicTo(30f, 262f, 56f, 236f, 90f, 236f); cubicTo(124f, 236f, 150f, 262f, 150f, 320f) }
private val neck = path { moveTo(78f, 214f); lineTo(102f, 214f); lineTo(102f, 244f); cubicTo(102f, 252f, 78f, 252f, 78f, 244f) }
private val hair = path {
    moveTo(56f, 184f)
    cubicTo(50f, 138f, 72f, 126f, 92f, 126f)
    cubicTo(112f, 126f, 132f, 140f, 124f, 184f)
    cubicTo(120f, 166f, 112f, 156f, 104f, 152f)
    cubicTo(90f, 160f, 70f, 160f, 62f, 158f)
    cubicTo(58f, 164f, 56f, 172f, 56f, 184f)
}
private val smile = path { moveTo(80f, 202f); cubicTo(86f, 209f, 94f, 209f, 100f, 202f) }
private val brackets = path { moveTo(80f, 284f); lineTo(70f, 293f); lineTo(80f, 302f); moveTo(100f, 284f); lineTo(110f, 293f); lineTo(100f, 302f) }
private val words = listOf("Build", "your", "first", "app")

/** The sample video. It fills its frame the way each network would crop it. [caption]: how far down the words sit, clear of the face. */
@Composable
private fun Clip(t: () -> Float, modifier: Modifier, wide: Boolean = false, caption: Float = 0.7f, over: @Composable BoxScope.() -> Unit = {}) = Box(modifier) {
    Canvas(Modifier.fillMaxSize()) {
        drawRect(Color(0xFFFFD23F))
        fit(if (wide) Rect(-95f, 116f, 275f, 324f) else Rect(0f, 0f, 180f, 320f)) {
            oval(0xFFFF8A5B, -6f, 54f, 192f, 192f)
            drawPath(shirt, Color(0xFF5C2611))
            rotate(sin(t() * 1.7f) * 2.5f, Offset(90f, 236f)) {
                drawPath(neck, Color(0xFF9C5A3C))
                oval(0xFFB86F4B, 58f, 146f, 64f, 76f)
                drawPath(hair, Color(0xFF1D1A26))
                val open = if (t() % 2.8f > 2.65f) 0.15f else 1f
                for (x in listOf(78f, 102f)) oval(0xFF1D1A26, x - 3.4f, 186 - 3.4f * open, 6.8f, 6.8f * open)
                drawPath(smile, Color(0xFF1D1A26), style = Stroke(3f, cap = StrokeCap.Round))
            }
            drawRoundRect(Color(0xFFE8EEF2), Offset(40f, 262f), Size(100f, 58f), CornerRadius(6f))
            drawPath(brackets, Color(0xFF5C2611), style = Stroke(4f, cap = StrokeCap.Round, join = StrokeJoin.Round))
        }
    }
    // The caption lights up word by word, like one burned into a real clip.
    val lit by remember(t) { derivedStateOf { (t() / 0.55f).toInt() % 5 } }
    Row(
        Modifier.align { size, space, _ -> IntOffset((space.width - size.width) / 2, (space.height * caption - size.height / 2f).roundToInt()) }
            .background(Color.White, RoundedCornerShape(5.dp)).padding(2.dp),
    ) {
        words.forEachIndexed { i, word ->
            Small(word, 9.5.sp, FontWeight.Bold, if (i == lit) Color.White else Ink,
                Modifier.background(if (i == lit) EmberDeep else Color.Transparent, RoundedCornerShape(3.dp)).padding(horizontal = 2.5.dp, vertical = 1.dp))
        }
    }
    over()
}

private val table = path {
    moveTo(-200f, 150f); lineTo(0f, 150f); cubicTo(40f, 136f, 160f, 136f, 200f, 150f)
    lineTo(400f, 150f); lineTo(400f, 400f); lineTo(-200f, 400f)
}
private val bowlSide = path { moveTo(46f, 84f); cubicTo(48f, 124f, 72f, 146f, 100f, 146f); cubicTo(128f, 146f, 152f, 124f, 154f, 84f) }
private val bowlBand = path { moveTo(40f, 106f); cubicTo(80f, 122f, 120f, 122f, 160f, 106f) }

/** The sample post's picture: a bowl turning on a potter's wheel. */
@Composable
private fun Bowl(t: () -> Float, modifier: Modifier) = Canvas(modifier) {
    val now = t()
    drawRect(Color(0xFFFBE6D9))
    fit(Rect(0f, 0f, 200f, 200f)) {
        oval(0xFFFFD23F, 118f, 26 + sin(now) * 3, 44f, 44f)
        drawPath(table, Color(0xFF7C300E))
        oval(0xFF5C2611, 30f, 137f, 140f, 30f)
        oval(0xFFCFC9BB, 38f, 134f, 124f, 24f)
        drawPath(bowlSide, Ember)
        clipPath(bowlSide) {
            drawPath(bowlBand, EmberDeep, style = Stroke(13f))
            // Dots in the band travel across the front, so the bowl turns.
            for (k in 0 until 8) {
                val a = now * 1.8f + k * PI.toFloat() / 4
                if (cos(a) <= 0) continue
                val w = 6 * cos(a)
                oval(0xFFFFD23F, 100 + sin(a) * 50 - w / 2, 114.5f - sin(a) * sin(a) * 6, w, 6f)
            }
        }
        oval(0xFFF3AE86, 46f, 71f, 108f, 26f)
        oval(0xFF9E3D0F, 56f, 77f, 88f, 18f)
    }
}

/** Warm light behind the hero, with the website's dotted paper. */
@Composable
fun Modifier.heroPaper(): Modifier {
    val paper = MaterialTheme.colorScheme.background
    val glow = Ember.copy(alpha = if (isSystemInDarkTheme()) 0.2f else 0.26f)
    return drawWithCache {
        val light = Brush.radialGradient(listOf(glow, Ember.copy(alpha = 0f)), Offset(size.width * 0.85f, size.height * 0.18f), 460.dp.toPx())
        val step = 22.dp.toPx()
        val across = (size.width / step).toInt() + 1
        val dots = List(across * ((size.height / step).toInt() + 1)) { Offset((it % across + 0.5f) * step, (it / across + 0.5f) * step) }
        onDrawBehind {
            drawRect(paper)
            drawRect(light)
            drawPoints(dots, PointMode.Points, Ember.copy(alpha = 0.22f), 2.dp.toPx(), StrokeCap.Round)
        }
    }
}
