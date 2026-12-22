package app.undercut.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableDoubleStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import app.undercut.AppModel
import app.undercut.Arrive
import app.undercut.Load
import app.undercut.data.BoardRow
import app.undercut.data.Mark
import app.undercut.data.Replay
import app.undercut.data.tenths
import kotlinx.coroutines.delay

/** Real time first: at ×1 the replay can run beside a recording. */
private val Speeds = listOf(1, 20, 60)

/** Where the replay is. The circuit reads [t] while drawing; the timing screen samples it a few times a second. */
class ReplayClock(val duration: Double) {
    var t by mutableDoubleStateOf(0.0)
    var playing by mutableStateOf(true)
    var speed by mutableIntStateOf(1)
    val rate get() = Speeds[speed]
    fun seek(to: Double) { t = to.coerceIn(0.0, duration) }
}

@Composable
fun ReplayScreen(
    visible: Boolean, model: AppModel, clock: ReplayClock, board: Boolean, onBoard: (Boolean) -> Unit,
    onDriver: (String, Offset) -> Unit,
) {
    AnimatedVisibility(visible, enter = fadeIn(tween(350, 120)), exit = fadeOut(tween(200))) {
        val round = model.replayRound
        when (val r = model.replay) {
            is Load.Ready -> Race(r.value, model, clock, board, onBoard, onDriver)
            is Load.Failed -> Message(r.message) { round?.let(model::loadReplay) }
            Load.Loading -> Message(if (round == null) "Replays appear here after the first race of the season." else "Rebuilding the race in ${round.place}…", null)
        }
    }
}

@Composable
private fun Message(text: String, retry: (() -> Unit)?) = Box(Modifier.fillMaxSize().padding(32.dp), Alignment.Center) {
    Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(16.dp)) {
        T(text, Type.Body, Color.White, align = TextAlign.Center)
        if (retry != null) Pill("Try again", Color.White, Ink.ink, Modifier.width(160.dp), height = 48.dp) { retry() }
    }
}

@Composable
private fun Race(r: Replay, model: AppModel, clock: ReplayClock, board: Boolean, onBoard: (Boolean) -> Unit, onDriver: (String, Offset) -> Unit) {
    val still = LocalReduceMotion.current
    val haptic = LocalHapticFeedback.current
    var shown by remember(r) { mutableDoubleStateOf(clock.t) }
    var message by remember(r) { mutableStateOf("Lights out") }
    var flashed by remember(r) { mutableStateOf<String?>(null) }

    LaunchedEffect(clock.playing, clock.speed, r) {
        if (!clock.playing) return@LaunchedEffect
        var last = withFrameNanos { it }
        while (clock.playing) withFrameNanos { now ->
            clock.seek(clock.t + ((now - last) / 1e9).coerceAtMost(0.25) * clock.rate)
            last = now
            if (clock.t >= clock.duration) {
                // Watched to the flag: the result is no longer a surprise.
                clock.playing = false
                model.open(r.round)
            }
        }
    }
    LaunchedEffect(r) { while (true) { shown = clock.t; delay(160) } }

    val rows = remember(r, shown) { r.board(shown) }
    val ids = rows.map { it.car.driver.id }
    var previous by remember(r) { mutableStateOf(ids) }
    LaunchedEffect(ids) {
        val i = ids.indices.firstOrNull { ids[it] != previous.getOrNull(it) }
        val who = i?.let { ids[it] }
        // Only passes worth a headline: the points places, and anyone the person follows.
        if (i != null && who != null && clock.playing && previous.indexOf(who) > i && !rows[i].out && (i < 10 || who in model.prefs.following)) {
            val name = rows[i].car.driver.family
            message = if (i == 0) "$name leads" else "$name up to P${i + 1}"
            flashed = who
            if (who in model.prefs.following) haptic.performHapticFeedback(HapticFeedbackType.LongPress)
        }
        previous = ids
    }
    LaunchedEffect(flashed) { if (flashed != null) { delay(1200); flashed = null } }

    val sync = clock.rate == 1
    val status = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
    val nav = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    BoxWithConstraints(Modifier.fillMaxSize()) {
        Row(Modifier.fillMaxWidth().padding(start = 20.dp, end = 16.dp, top = status + 6.dp), verticalAlignment = Alignment.Top) {
            Column(Modifier.weight(1f)) {
                T(if (sync) "${r.round.place}, match your TV" else "${r.round.place}, ${r.round.raceStart.dayMonth()}", Type.Label, Color.White, size = 15.sp, maxLines = 1)
                Row(verticalAlignment = Alignment.Bottom) {
                    T("${rows.first().lap.coerceAtMost(r.totalLaps)}", Type.Display, Color.White, size = 52.sp)
                    T("  of ${r.totalLaps}", Type.Label, Color.White, Modifier.padding(bottom = 5.dp), size = 15.sp)
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                Pill("×${clock.rate}", Ink.pitWallHi, Color.White, Modifier.width(60.dp), height = 48.dp, radius = 12.dp) { clock.speed = (clock.speed + 1) % Speeds.size }
                Press(
                    Modifier.size(48.dp).background(Color.White, CircleShape), label = if (clock.playing) "Pause" else "Play",
                    onClick = { if (clock.t >= clock.duration) clock.seek(0.0); clock.playing = !clock.playing },
                ) { PlayPause(clock.playing, Ink.ink) }
            }
        }

        // The board slides up over the map. Every car stays on one screen either way you use it.
        val full = maxHeight
        val top by animateDpAsState(if (board) status + 76.dp else full * 0.386f, if (still) tween(0) else tween(600, easing = Arrive))
        Column(
            Modifier.fillMaxSize().offset { IntOffset(0, top.roundToPx()) }.padding(bottom = 0.dp)
                .background(Ink.ink, RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp)),
        ) {
            Timeline(r, { clock.t }) { clock.seek(it); shown = clock.t }
            Row(
                Modifier.fillMaxWidth().padding(start = if (sync) 12.dp else 20.dp, end = 12.dp, bottom = 6.dp),
                verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                if (sync) Nudges(Modifier.weight(1f)) { clock.seek(clock.t + it); shown = clock.t }
                else T(message, Type.Label, Color.White, Modifier.weight(1f).semantics { liveRegion = LiveRegionMode.Polite }, size = 15.sp, maxLines = 2)
                Switch2("Map", "Timing", board, 64.dp, onBoard)
            }
            val used = top + 40.dp + 50.dp + (if (board) 20.dp else 0.dp)
            val space = full - used - nav - 88.dp
            val rowH = if (board) (space / rows.size).coerceIn(20.dp, 34.dp) else 48.dp
            // The board is a table of figures, so very large system text is capped here. The map view follows it fully.
            val d = LocalDensity.current
            CompositionLocalProvider(LocalDensity provides if (board) Density(d.density, minOf(d.fontScale, 1.1f)) else d) {
                if (board) Heads()
                Box(Modifier.fillMaxWidth().height(full - used).verticalScroll(rememberScrollState())) {
                    Box(Modifier.fillMaxWidth().height(rowH * rows.size + nav + 96.dp)) {
                        rows.forEachIndexed { k, row ->
                            key(row.car.driver.id) {
                                val y by animateDpAsState(rowH * k, if (still) tween(0) else spring(0.7f, 260f))
                                val hot = flashed == row.car.driver.id
                                val glow by animateColorAsState(if (hot) Color(0xFF5A5266) else Color.Transparent, tween(if (hot) 120 else 700))
                                val id = row.car.driver.id
                                val mine = id in model.prefs.following
                                Press(
                                    Modifier.fillMaxWidth().height(rowH).padding(horizontal = 6.dp)
                                        .offset { IntOffset(0, y.roundToPx()) }.zIndex(if (hot) 1f else 0f)
                                        .graphicsLayer { alpha = if (row.out) 0.5f else 1f }
                                        .followed(mine, row.car.driver.color).background(glow, RoundedCornerShape(8.dp)),
                                    label = "${if (row.out) "Out" else "P${k + 1}"}, ${row.car.driver.given} ${row.car.driver.family}, ${row.gap}${if (mine) ", following" else ""}", onClick = { onDriver(id, it) },
                                ) { if (board) BoardLine(k, row, mine, rowH) else MapLine(k, row, mine) }
                            }
                        }
                    }
                }
            }
        }
        if (!board) Box(Modifier.align(Alignment.BottomCenter).fillMaxWidth().height(nav + 110.dp).background(Brush.verticalGradient(0f to Color.Transparent, 0.4f to Ink.ink)))
    }
}

@Composable
private fun MapLine(k: Int, r: BoardRow, bold: Boolean) = Row(
    Modifier.fillMaxSize().padding(horizontal = 6.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp),
) {
    T(if (r.out) "" else "${k + 1}", Type.Headline, Color.White, Modifier.width(26.dp), size = 24.sp, align = TextAlign.End)
    Stripe(r.car.driver.color, Modifier.size(6.dp, 30.dp))
    T(r.car.driver.family, if (bold) Type.Label else Type.Body, Color.White, Modifier.weight(1f).padding(start = 4.dp), size = 17.sp, maxLines = 1)
    if (r.compound != null) T(if (r.tyreAge <= 1) "New" else "${r.tyreAge} laps", Type.Caption, Ink.quietOnDark)
    Tyre(r.compound)
    T(r.gap, Type.Label, Color.White, Modifier.width(68.dp), size = 16.sp, maxLines = 1, align = TextAlign.End)
}

private val WPos = 20.dp
private val WCode = 34.dp
private val WGap = 54.dp
private val WLap = 56.dp

@Composable
private fun Heads() = Row(Modifier.fillMaxWidth().height(20.dp).padding(horizontal = 12.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
    Box(Modifier.width(WPos + 5.dp + WCode + 12.dp))
    @Composable fun head(s: String, m: Modifier) = T(s, Type.Caption, Ink.quietOnDark, m, size = 13.sp, align = TextAlign.End, maxLines = 1)
    head("Gap", Modifier.width(WGap)); head("Last lap", Modifier.width(WLap))
    head("S1", Modifier.weight(1f)); head("S2", Modifier.weight(1f)); head("S3", Modifier.weight(1f))
    Box(Modifier.width(20.dp))
}

/** Position, gap, last lap, all three sectors and the tyre: one line per car, no second screen. */
@Composable
private fun BoardLine(k: Int, r: BoardRow, bold: Boolean, h: Dp) = Row(
    Modifier.fillMaxSize().padding(horizontal = 6.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp),
) {
    T(if (r.out) "" else "${k + 1}", Type.Headline, Color.White, Modifier.width(WPos), size = 18.sp, align = TextAlign.End)
    Stripe(r.car.driver.color, Modifier.size(5.dp, h * 0.62f))
    T(r.car.driver.code, if (bold) Type.Label else Type.Data, Color.White, Modifier.width(WCode), size = 14.sp, maxLines = 1)
    T(r.gap, Type.Data, Color.White, Modifier.width(WGap), maxLines = 1, align = TextAlign.End)
    T(r.lastLap?.let(::shortLap) ?: "", Type.Data, if (r.lastMark == Mark.Slower) Color.White else r.lastMark.color(), Modifier.width(WLap), maxLines = 1, align = TextAlign.End)
    for (i in 0..2) T(r.sectors[i]?.let { tenths(it) } ?: "", Type.Data, r.sectorMarks[i].color(), Modifier.weight(1f), maxLines = 1, align = TextAlign.End)
    Tyre(r.compound)
}

/** Lines the replay up with a recording that's a few seconds ahead or behind. */
@Composable
private fun Nudges(modifier: Modifier, onNudge: (Double) -> Unit) = Row(modifier.height(44.dp).background(Ink.road, RoundedCornerShape(12.dp))) {
    for (s in listOf(-5, -1, 1, 5)) Press(
        Modifier.weight(1f).fillMaxHeight(), label = if (s < 0) "Back ${-s} seconds" else "Forward $s seconds", onClick = { onNudge(s.toDouble()) },
    ) { T(if (s < 0) "−${-s}s" else "+${s}s", Type.Data, Color.White) }
}

/** The race from lights out to the flag, with a mark every ten laps. Drag or tap to jump to any lap, backwards too. */
@Composable
private fun Timeline(r: Replay, t: () -> Double, onSeek: (Double) -> Unit) {
    val lead = remember(r) { r.cars.maxBy { it.lapStarts.size } }
    Canvas(
        Modifier.fillMaxWidth().height(40.dp).padding(horizontal = 20.dp)
            .semantics { contentDescription = "Race timeline. Drag to move through the race." }
            .pointerInput(r) { detectTapGestures { onSeek(it.x / size.width * r.duration) } }
            .pointerInput(r) { detectHorizontalDragGestures { c, _ -> onSeek((c.position.x / size.width).coerceIn(0f, 1f) * r.duration) } },
    ) {
        val mid = size.height / 2
        val x = (t() / r.duration).toFloat() * size.width
        val bar = 4.dp.toPx()
        drawRoundRect(Ink.pitWallHi, Offset(0f, mid - bar / 2), Size(size.width, bar), CornerRadius(bar / 2))
        drawRoundRect(Color.White, Offset(0f, mid - bar / 2), Size(x, bar), CornerRadius(bar / 2))
        for (lap in 10 until lead.lapStarts.size step 10) {
            val lx = (lead.lapStarts[lap] / r.duration).toFloat() * size.width
            drawLine(Color(0xFF8D8797), Offset(lx, mid - 6.dp.toPx()), Offset(lx, mid + 6.dp.toPx()), 2.dp.toPx())
        }
        drawCircle(Color.White, 8.dp.toPx(), Offset(x, mid))
    }
}
