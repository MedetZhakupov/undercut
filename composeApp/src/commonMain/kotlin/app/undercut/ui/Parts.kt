package app.undercut.ui

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.scale
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.foundation.Canvas
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import app.undercut.data.Mark
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toLocalDateTime
import kotlin.time.Instant

/** A pressable area that shrinks a little while held and reports where it was in the window. */
@Composable
fun Press(
    modifier: Modifier = Modifier,
    label: String? = null,
    enabled: Boolean = true,
    onClick: (Offset) -> Unit,
    content: @Composable () -> Unit,
) {
    val src = remember { MutableInteractionSource() }
    val pressed by src.collectIsPressedAsState()
    val k by animateFloatAsState(if (pressed && !LocalReduceMotion.current) 0.97f else 1f, tween(180))
    val at = remember { mutableStateOf(Offset.Zero) }
    Box(
        modifier
            .onGloballyPositioned { at.value = it.boundsInWindow().center }
            .scale(k)
            .clickable(src, indication = null, enabled = enabled, role = Role.Button) { onClick(at.value) }
            .then(if (label != null) Modifier.semantics { contentDescription = label } else Modifier),
        contentAlignment = Alignment.Center,
    ) { content() }
}

@Composable
fun Pill(
    text: String, fill: Color, ink: Color, modifier: Modifier = Modifier,
    outline: Boolean = false, height: Dp = 56.dp, radius: Dp = 14.dp, type: Type = Type.Label,
    onClick: (Offset) -> Unit,
) {
    val bg by animateColorAsState(fill, tween(350))
    val fg by animateColorAsState(ink, tween(350))
    val shape = RoundedCornerShape(radius)
    Press(
        modifier.height(height).then(if (outline) Modifier.border(2.dp, fg, shape) else Modifier.background(bg, shape)),
        onClick = onClick,
    ) { T(text, type, fg, Modifier.padding(horizontal = 10.dp), maxLines = 1) }
}

@Composable
fun Chevron(left: Boolean, color: Color, modifier: Modifier = Modifier.size(26.dp)) = Canvas(modifier) {
    val s = size.width
    val p = Path().apply {
        if (left) { moveTo(s * .62f, s * .15f); lineTo(s * .27f, s * .5f); lineTo(s * .62f, s * .85f) }
        else { moveTo(s * .38f, s * .15f); lineTo(s * .73f, s * .5f); lineTo(s * .38f, s * .85f) }
    }
    drawPath(p, color, style = Stroke(s * .12f, cap = StrokeCap.Round, join = StrokeJoin.Round))
}

@Composable
fun Cross(color: Color, modifier: Modifier = Modifier.size(20.dp)) = Canvas(modifier) {
    val s = size.width
    drawLine(color, Offset(s * .15f, s * .15f), Offset(s * .85f, s * .85f), s * .15f, StrokeCap.Round)
    drawLine(color, Offset(s * .85f, s * .15f), Offset(s * .15f, s * .85f), s * .15f, StrokeCap.Round)
}

/** A ringed "i": there's more to read here. */
@Composable
fun InfoMark(color: Color, modifier: Modifier = Modifier.size(18.dp)) = Canvas(modifier) {
    val s = size.width
    drawCircle(color, s * .44f, style = Stroke(s * .1f))
    drawCircle(color, s * .07f, Offset(s * .5f, s * .3f))
    drawLine(color, Offset(s * .5f, s * .46f), Offset(s * .5f, s * .72f), s * .12f, StrokeCap.Round)
}

@Composable
fun PlayPause(playing: Boolean, color: Color, modifier: Modifier = Modifier.size(20.dp)) = Canvas(modifier) {
    val s = size.width
    if (playing) {
        drawRect(color, Offset(s * .18f, s * .12f), androidx.compose.ui.geometry.Size(s * .22f, s * .76f))
        drawRect(color, Offset(s * .60f, s * .12f), androidx.compose.ui.geometry.Size(s * .22f, s * .76f))
    } else drawPath(Path().apply { moveTo(s * .22f, s * .1f); lineTo(s * .9f, s * .5f); lineTo(s * .22f, s * .9f); close() }, color)
}

private val tz get() = TimeZone.currentSystemDefault()
private fun cap(s: String) = s.lowercase().replaceFirstChar { it.uppercase() }

/** "Fri 6 Mar, 02:30" in the viewer's own time zone. */
fun Instant.dayTime(): String {
    val d = toLocalDateTime(tz)
    return "${cap(d.dayOfWeek.name).take(3)} ${d.dayOfMonth} ${cap(d.month.name).take(3)}, ${d.hour.toString().padStart(2, '0')}:${d.minute.toString().padStart(2, '0')}"
}

/** "6 to 8 March" across a weekend. */
fun weekendDates(first: Instant, last: Instant): String {
    val a = first.toLocalDateTime(tz); val b = last.toLocalDateTime(tz)
    return if (a.month == b.month) "${a.dayOfMonth} to ${b.dayOfMonth} ${cap(b.month.name)}"
    else "${a.dayOfMonth} ${cap(a.month.name).take(3)} to ${b.dayOfMonth} ${cap(b.month.name).take(3)}"
}

/** A segmented switch between two options. */
@Composable
fun Switch2(first: String, second: String, onSecond: Boolean, each: Dp, onPick: (Boolean) -> Unit) {
    val x by animateFloatAsState(if (onSecond) 1f else 0f, spring(0.7f, 500f))
    Box(Modifier.size(each * 2 + 8.dp, 44.dp).background(Ink.road, RoundedCornerShape(12.dp))) {
        Box(Modifier.offset(x = 4.dp + each * x, y = 4.dp).size(each, 36.dp).background(Color.White, RoundedCornerShape(9.dp)))
        Row(Modifier.fillMaxSize()) {
            Press(Modifier.weight(1f).fillMaxHeight().semantics { selected = !onSecond }, onClick = { onPick(false) }) {
                T(first, Type.Data, if (onSecond) Color.White else Ink.ink)
            }
            Press(Modifier.weight(1f).fillMaxHeight().semantics { selected = onSecond }, onClick = { onPick(true) }) {
                T(second, Type.Data, if (onSecond) Ink.ink else Color.White)
            }
        }
    }
}

/**
 * The row of a driver the person follows, [bleed] wider than the row: a light wash of the team's colour,
 * which keeps the sector colours readable, and an outline that shows whatever the team's colour is.
 */
fun Modifier.followed(on: Boolean, color: Color, bleed: Dp = 0.dp) = if (!on) this else drawBehind {
    val b = bleed.toPx(); val line = 1.5.dp.toPx(); val r = CornerRadius(8.dp.toPx())
    val bright = lerp(color, Color.White, 0.35f)
    val at = Offset(line / 2 - b, line / 2); val area = Size(size.width + 2 * b - line, size.height - line)
    drawRoundRect(bright.copy(alpha = 0.16f), at, area, r)
    drawRoundRect(bright, at, area, r, style = Stroke(line))
}

/** The leaning stripe in a team's colour that marks every driver. */
@Composable
fun Stripe(color: Color, modifier: Modifier) = Canvas(modifier) {
    val s = size.height * 0.17f
    val p = Path().apply { moveTo(s, 0f); lineTo(size.width + s, 0f); lineTo(size.width, size.height); lineTo(0f, size.height); close() }
    drawPath(p, color)
}

/**
 * A row of leaning marks, one per round. Drag along it or tap a mark. The heights and colours are the
 * caller's, read while drawing.
 */
@Composable
fun Marks(count: Int, label: String, modifier: Modifier, height: (Int) -> Dp, width: (Int) -> Dp, color: (Int) -> Color, onPick: (Int) -> Unit) {
    val haptic = LocalHapticFeedback.current
    var last by remember { mutableStateOf(-1) }
    fun pick(x: Float, w: Int) {
        val i = (x / w * count).toInt().coerceIn(0, count - 1)
        if (i != last) { last = i; haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove); onPick(i) }
    }
    Canvas(
        modifier.height(44.dp).semantics { contentDescription = label }
            .pointerInput(count) { detectTapGestures { last = -1; pick(it.x, size.width) } }
            .pointerInput(count) { detectHorizontalDragGestures(onDragStart = { last = -1 }) { c, _ -> pick(c.position.x, size.width) } },
    ) {
        val step = size.width / count
        for (i in 0 until count) {
            val h = height(i).toPx(); val x = step * (i + 0.5f); val mid = size.height / 2; val s = h * 0.09f
            drawLine(color(i), Offset(x - s, mid + h / 2), Offset(x + s, mid - h / 2), width(i).toPx().coerceAtMost(step * 0.7f))
        }
    }
}

/** A button that has to be held, so a stray tap never shows a result. TalkBack and VoiceOver just activate it. */
@Composable
fun HoldButton(text: String, label: String, ink: Color, modifier: Modifier = Modifier, onDone: () -> Unit) {
    val src = remember { MutableInteractionSource() }
    val pressed by src.collectIsPressedAsState()
    val haptic = LocalHapticFeedback.current
    val fill = remember { Animatable(0f) }
    LaunchedEffect(pressed) {
        if (pressed) {
            fill.animateTo(1f, tween(650, easing = LinearEasing))
            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
            onDone()
        } else fill.animateTo(0f, tween(150))
    }
    val shape = RoundedCornerShape(14.dp)
    Box(
        modifier.height(56.dp).clip(shape).border(2.dp, ink, shape)
            .drawBehind { drawRect(ink.copy(alpha = 0.3f), size = Size(size.width * fill.value, size.height)) }
            .clickable(src, indication = null) {}
            .clearAndSetSemantics {
                contentDescription = label
                role = Role.Button
                onClick { onDone(); true }
            },
        contentAlignment = Alignment.Center,
    ) { T(text, Type.Label, ink, maxLines = 1) }
}

/** The tyre: its usual colour and its letter, so colour is never the only clue. */
@Composable
fun Tyre(compound: String?, modifier: Modifier = Modifier) {
    val c = when (compound?.uppercase()) {
        "SOFT" -> Color(0xFFFF5247); "MEDIUM" -> Color(0xFFFFD23F); "HARD" -> Color.White
        "INTERMEDIATE" -> Color(0xFF3FDD86); "WET" -> Color(0xFF6FA8FF); else -> null
    }
    Box(if (c == null) modifier.size(20.dp) else modifier.size(20.dp).border(3.dp, c, CircleShape), Alignment.Center) {
        if (c != null) T(compound!!.take(1).uppercase(), Type.Data, Color.White, size = 11.sp)
    }
}

fun Mark.color() = when (this) { Mark.Best -> Ink.best; Mark.Personal -> Ink.personal; Mark.Slower -> Ink.slower; Mark.None -> Ink.quietOnDark }

fun Instant.dayMonth(): String = toLocalDateTime(tz).let { "${it.dayOfMonth} ${cap(it.month.name)}" }

fun lapTime(s: Double): String {
    val m = (s / 60).toInt(); val r = s - m * 60
    val whole = r.toInt(); val ms = ((r - whole) * 1000 + 0.5).toInt().coerceAtMost(999)
    return "$m:${whole.toString().padStart(2, '0')}.${ms.toString().padStart(3, '0')}"
}

/** Lap time to a tenth, for the timing board. */
fun shortLap(s: Double): String {
    val tenths = (s * 10 + 0.5).toLong()
    return "${tenths / 600}:${(tenths % 600 / 10).toString().padStart(2, '0')}.${tenths % 10}"
}

fun points(p: Double) = if (p % 1.0 == 0.0) p.toInt().toString() else p.toString()
