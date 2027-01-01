package app.undercut.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.undercut.AppModel
import app.undercut.Arrive
import app.undercut.Load
import app.undercut.remindersSupported
import app.undercut.rememberReminderPermission
import app.undercut.data.Round
import app.undercut.data.RoundState
import app.undercut.data.Season
import app.undercut.data.SpeedTrace
import app.undercut.data.canRemind
import kotlinx.coroutines.launch
import kotlin.math.roundToInt
import kotlin.time.Clock

@Composable
fun WeekendSheet(
    open: Boolean,
    round: Round,
    season: Season,
    model: AppModel,
    onClose: () -> Unit,
    onMarker: (Float?) -> Unit,
    onDriver: (String, Offset) -> Unit,
    onWatch: (Offset) -> Unit,
) {
    val still = LocalReduceMotion.current
    val scope = rememberCoroutineScope()
    val density = LocalDensity.current
    val p = round.palette
    LaunchedEffect(open, round.key, round.sealed) { if (open) model.loadTrace(round) }
    val ask = rememberReminderPermission()
    var refused by remember { mutableStateOf(false) }

    AnimatedVisibility(open, enter = fadeIn(tween(300, 200)), exit = fadeOut(tween(150))) {
        Box(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.statusBars)) {
            Press(Modifier.padding(start = 8.dp, top = 4.dp).size(48.dp), label = "Back to races", onClick = { onClose() }) {
                Chevron(true, p.ink)
            }
            Column(Modifier.padding(start = 60.dp, top = 8.dp)) {
                T(round.place, Type.Headline, p.ink, size = 38.sp, maxLines = 1)
                T(round.circuitName, Type.Caption, p.ink, maxLines = 1)
            }
        }
    }

    BoxWithConstraints(Modifier.fillMaxSize()) {
        val sheetH = maxHeight * 0.58f
        val hidden = with(density) { (sheetH + 40.dp).toPx() }
        val y = remember { Animatable(hidden) }
        LaunchedEffect(open) {
            val target = if (open) 0f else hidden
            if (still) y.snapTo(target) else y.animateTo(target, tween(600, easing = Arrive))
        }
        val drag = rememberDraggableState { d -> scope.launch { y.snapTo((y.value + d).coerceAtLeast(0f)) } }
        Column(
            Modifier.align(Alignment.BottomCenter).fillMaxWidth().height(sheetH)
                .offset { IntOffset(0, y.value.roundToInt()) }
                .background(Ink.asphalt, RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp)),
        ) {
            Box(
                Modifier.fillMaxWidth().height(28.dp)
                    .draggable(drag, Orientation.Vertical, onDragStopped = {
                        if (y.value > with(density) { 90.dp.toPx() }) onClose()
                        else scope.launch { y.animateTo(0f, tween(400, easing = Arrive)) }
                    })
                    .semantics { contentDescription = "Drag down to close" },
                contentAlignment = Alignment.Center,
            ) { Box(Modifier.size(44.dp, 5.dp).background(Ink.faint, RoundedCornerShape(3.dp))) }

            Column(
                Modifier.fillMaxSize().verticalScroll(rememberScrollState())
                    .padding(horizontal = 20.dp).windowInsetsPadding(WindowInsets.navigationBars).padding(bottom = 32.dp),
            ) {
                if (round.sealed) Sealed(onWatch) { model.open(round) }
                else when (val t = model.traces[round.key]) {
                    is Load.Ready -> if (t.value != null) Telemetry(t.value, round, onMarker)
                        else Note(if (round.state == RoundState.Done) "No lap data was published for this race." else "The fastest lap colours the circuit by speed here after the race.")
                    is Load.Failed -> Note(t.message)
                    else -> Note("Loading the fastest lap…")
                }
                Row(Modifier.padding(vertical = 18.dp), horizontalArrangement = Arrangement.spacedBy(28.dp)) {
                    if (round.circuit.lengthM > 0) Fact("${(round.circuit.lengthM / 100) / 10.0} km", "One lap")
                    round.laps?.let { Fact("$it", "Laps") }
                    Fact("${round.slots.size}", "Sessions")
                }
                val score = season.results.firstOrNull { it.round == round.number }
                if (score != null) {
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        T("Result", Type.Label, Color.White, Modifier.weight(1f))
                        Press(Modifier.height(44.dp), onClick = { model.hide(round) }) { T("Hide again", Type.Data, Ink.quietOnDark, size = 15.sp) }
                    }
                    score.position.entries.sortedBy { it.value }.forEach { (id, pos) ->
                        val d = season.drivers[id] ?: return@forEach
                        Rule()
                        val mine = id in model.prefs.following
                        Press(Modifier.fillMaxWidth().height(50.dp).followed(mine, d.color, 8.dp), label = "$pos, ${d.given} ${d.family}${if (mine) ", following" else ""}, open", onClick = { onDriver(id, it) }) {
                            Row(Modifier.fillMaxSize(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                                T("$pos", Type.Headline, Color.White, Modifier.width(28.dp), size = 24.sp, align = TextAlign.End)
                                Stripe(d.color, Modifier.size(8.dp, 28.dp))
                                T("${d.given} ${d.family}", if (mine) Type.Label else Type.Body, Color.White, Modifier.weight(1f).padding(start = 4.dp), maxLines = 1)
                                val pts = score.points[id] ?: 0.0
                                if (pts > 0) T("+${points(pts)}", Type.Caption, Ink.quietOnDark)
                            }
                        }
                    }
                    Spacer(Modifier.height(22.dp))
                }
                T("Sessions, your time", Type.Label, Color.White)
                T(
                    if (refused) "Notifications are off for this app. Turn them on in your phone's settings to get reminders."
                    else if (remindersSupported) "Reminders only say it's starting. Never a result." else "Reminders work on your phone.",
                    Type.Caption, Ink.quietOnDark, Modifier.padding(top = 2.dp, bottom = 8.dp),
                )
                val now = Clock.System.now()
                val ahead = round.slots.filter { it.canRemind(now) }
                if (remindersSupported && ahead.size > 1) {
                    val all = ahead.all { model.hasReminder(round, it) }
                    Pill(
                        if (all) "Cancel all reminders" else "Remind me of the whole weekend", if (all) Ink.asphalt else Color.White, if (all) Color.White else Ink.ink,
                        Modifier.fillMaxWidth().padding(top = 4.dp, bottom = 12.dp), outline = all, height = 48.dp, radius = 12.dp,
                    ) {
                        if (all) model.toggleWeekend(round)
                        else ask { ok -> refused = !ok; if (ok) model.toggleWeekend(round) }
                    }
                }
                round.slots.forEach { s ->
                    Rule()
                    Row(Modifier.fillMaxWidth().height(60.dp), verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            T(s.name, Type.Label, Color.White)
                            T(s.start.dayTime(), Type.Caption, Ink.quietOnDark)
                        }
                        val on = model.hasReminder(round, s)
                        if (s.start < now) T("Finished", Type.Caption, Ink.quietOnDark)
                        // Too late for a reminder, so none is offered.
                        else if (!s.canRemind(now)) T("Starts soon", Type.Caption, Color.White)
                        else if (remindersSupported) Pill(
                            if (on) "Reminder set" else "Remind me", if (on) Color.White else Ink.pitWallHi, if (on) Ink.ink else Color.White,
                            height = 44.dp, radius = 12.dp, type = Type.Data,
                        ) {
                            if (on) model.toggleReminder(round, s)
                            else ask { ok -> refused = !ok; if (ok) model.toggleReminder(round, s) }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun Rule() = Box(Modifier.fillMaxWidth().height(1.dp).background(Ink.pitWallHi))

@Composable
private fun Sealed(onWatch: (Offset) -> Unit, onShow: () -> Unit) = Column(
    Modifier.fillMaxWidth().background(Ink.road, RoundedCornerShape(14.dp)).padding(16.dp),
) {
    T("The result is hidden", Type.Label, Color.White)
    T("Watch the replay from lap 1, or open it now.", Type.Body, Ink.quietOnDark, Modifier.padding(top = 3.dp, bottom = 12.dp), size = 15.sp)
    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        Pill("Watch the replay", Color.White, Ink.ink, Modifier.weight(1f), height = 48.dp, radius = 12.dp, onClick = onWatch)
        Pill("Show result", Ink.road, Color.White, Modifier.width(126.dp), outline = true, height = 48.dp, radius = 12.dp) { onShow() }
    }
}

@Composable
private fun Note(text: String) = T(text, Type.Body, Ink.quietOnDark, Modifier.padding(vertical = 18.dp))

@Composable
private fun Fact(value: String, label: String) = Column {
    T(value, Type.Figure, Color.White, size = Type.Figure.size * 0.76f, maxLines = 1)
    T(label, Type.Caption, Ink.quietOnDark)
}

/** Speed around the fastest lap. Drag along it and the marker moves round the circuit with you. */
@Composable
private fun Telemetry(trace: SpeedTrace, round: Round, onMarker: (Float?) -> Unit) {
    var u by remember(trace) { mutableStateOf(0.3f) }
    LaunchedEffect(u) { onMarker(u) }
    val i = (u * trace.kmh.size).toInt().coerceIn(0, trace.kmh.lastIndex)
    val km = if (round.circuit.lengthM > 0) "${((u * round.circuit.lengthM) / 10).roundToInt() / 100.0} km into the lap" else ""
    Row(Modifier.fillMaxWidth().padding(top = 4.dp), verticalAlignment = Alignment.Bottom) {
        Column(Modifier.weight(1f)) {
            T("Fastest lap, ${trace.driver}", Type.Label, Color.White, maxLines = 1)
            T("${lapTime(trace.lapSeconds)}   $km", Type.Caption, Ink.quietOnDark, maxLines = 1)
        }
        T("${trace.kmh[i].roundToInt()}", Type.Headline, speedColor(trace.kmh[i]), size = Type.Headline.size * 0.93f)
        T(" km/h", Type.Caption, Ink.quietOnDark, Modifier.padding(bottom = 6.dp))
    }
    val lo = trace.kmh.min(); val hi = trace.kmh.max()
    Canvas(
        Modifier.fillMaxWidth().height(104.dp).padding(top = 8.dp)
            .semantics { contentDescription = "Speed around the lap. Drag to move along it." }
            .pointerInput(trace) { detectTapGestures { u = (it.x / size.width).coerceIn(0f, 0.999f) } }
            .pointerInput(trace) { detectDragGestures { c, _ -> u = (c.position.x / size.width).coerceIn(0f, 0.999f) } },
    ) {
        val n = trace.kmh.size
        fun yOf(v: Float) = size.height - 4f - (v - lo) / (hi - lo).coerceAtLeast(1f) * (size.height - 12f)
        val line = Path().apply {
            trace.kmh.forEachIndexed { k, v -> val x = k / (n - 1f) * size.width; if (k == 0) moveTo(x, yOf(v)) else lineTo(x, yOf(v)) }
        }
        val area = Path().apply { addPath(line); lineTo(size.width, size.height); lineTo(0f, size.height); close() }
        // The same slow-to-fast colours as the road above.
        val ramp = Brush.verticalGradient(
            0f to speedColor(hi), ((hi - 205f) / (hi - lo).coerceAtLeast(1f)).coerceIn(0.01f, 0.99f) to speedColor(205f), 1f to speedColor(lo),
        )
        drawPath(area, ramp, alpha = 0.25f)
        drawPath(line, ramp, style = Stroke(3.dp.toPx(), join = StrokeJoin.Round))
        val x = u * size.width
        drawLine(Color.White, Offset(x, 0f), Offset(x, size.height), 2.dp.toPx())
        drawCircle(Ink.asphalt, 7.dp.toPx(), Offset(x, yOf(trace.kmh[i])))
        drawCircle(Color.White, 7.dp.toPx(), Offset(x, yOf(trace.kmh[i])), style = Stroke(4.dp.toPx()))
    }
}
