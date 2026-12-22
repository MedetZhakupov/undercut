package app.undercut.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.min
import androidx.compose.ui.unit.sp
import app.undercut.AppModel
import app.undercut.ui.CarArt.bigCar
import app.undercut.data.Repository
import app.undercut.Arrive
import app.undercut.Flood
import app.undercut.data.Season
import kotlinx.coroutines.delay
import kotlin.math.abs
import kotlin.math.hypot

@Composable
fun DriverScreen(
    open: Pair<String, Offset>?,
    season: Season,
    model: AppModel,
    onClose: () -> Unit,
    onStep: (String) -> Unit,
) {
    val still = LocalReduceMotion.current
    var shown by remember { mutableStateOf(open) }
    if (open != null) shown = open
    val reveal = remember { Animatable(0f) }
    LaunchedEffect(open != null) {
        val target = if (open != null) 1f else 0f
        if (still) reveal.snapTo(target) else reveal.animateTo(target, tween(600, easing = Flood))
        if (open == null) shown = null
    }
    val current = shown ?: return
    val id = current.first; val origin = current.second
    val d = season.drivers[id] ?: (model.replay as? app.undercut.Load.Ready)?.value?.cars?.firstOrNull { it.driver.id == id }?.driver ?: return
    val bg by animateColorAsState(d.color, tween(if (still) 150 else 450))
    val ink = d.color.onColor()

    // Contents leave in 140 ms and arrive again whenever the driver changes.
    val enter = remember { Animatable(0f) }
    LaunchedEffect(id) {
        if (still) { enter.snapTo(1f); return@LaunchedEffect }
        enter.snapTo(0f); enter.animateTo(1f, tween(900, 80, Arrive))
    }
    val order = season.scores.flatMap { it.points.entries }.groupBy({ it.key }, { it.value })
        .mapValues { it.value.sum() }.entries.sortedByDescending { it.value }.map { it.key }
    fun step(k: Int) { if (order.isNotEmpty()) onStep(order[(order.indexOf(id).coerceAtLeast(0) + k + order.size) % order.size]) }

    val finishes = season.scores.map { it.round to it.position[id] }
    val total = season.scores.sumOf { it.points[id] ?: 0.0 }
    val wins = finishes.count { it.second == 1 }; val podiums = finishes.count { (it.second ?: 99) <= 3 }
    val following = id in model.prefs.following
    // Says once what following does, right after the tap.
    var told by remember(id) { mutableStateOf(false) }
    LaunchedEffect(told) { if (told) { delay(3500); told = false } }

    BoxWithConstraints(
        Modifier.fillMaxSize()
            .drawWithContent {
                val r = reveal.value * hypot(size.width, size.height) * 1.05f
                clipPath(Path().apply { addOval(Rect(origin, r)) }) { this@drawWithContent.drawContent() }
            }
            .background(bg)
            .pointerInput(id) {
                var moved = Offset.Zero
                detectDragGestures(onDragStart = { moved = Offset.Zero }, onDragEnd = {
                    when {
                        abs(moved.x) > 60.dp.toPx() && abs(moved.x) > abs(moved.y) -> step(if (moved.x < 0) 1 else -1)
                        moved.y > 110.dp.toPx() -> onClose()
                    }
                }) { _, delta -> moved += delta }
            },
    ) {
        val e = enter.value
        val nameSize = ((maxWidth.value - 44f) / (d.family.length * 0.435f)).coerceIn(34f, 76f).sp
        T(
            d.number?.toString() ?: d.code, Type.Display, ink,
            Modifier.padding(start = 2.dp, top = maxHeight * 0.14f).graphicsLayer { translationX = (e - 1f) * 90.dp.toPx(); alpha = e },
            size = 300.sp, maxLines = 1,
        )
        // The car drives in from below, past the number.
        val carW = min(142.dp, maxWidth * 0.37f)
        Canvas(
            Modifier.align(Alignment.TopEnd).padding(top = maxHeight * 0.13f, end = 44.dp).size(carW, carW * 2.6f)
                .graphicsLayer { translationX = (e - 1f) * 150.dp.toPx(); translationY = (1f - e) * 640.dp.toPx(); rotationZ = 14f }
                .semantics { contentDescription = "Open-wheel car in ${Repository.clean(d.teamName)} colours" },
        ) { bigCar(lerp(d.color, Color.White, 0.55f)) }
        Row(
            Modifier.fillMaxWidth().windowInsetsPadding(WindowInsets.statusBars).padding(horizontal = 14.dp, vertical = 6.dp),
            horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically,
        ) {
            Press(Modifier.size(48.dp).background(Ink.ink, CircleShape), label = "Close driver", onClick = { onClose() }) { Cross(Color.White) }
            Pill(if (following) "Following" else "Follow", if (following) Ink.ink else Color.White, if (following) Color.White else Ink.ink,
                height = 48.dp, radius = 24.dp) { told = !following; model.toggleFollow(id) }
        }
        AnimatedVisibility(
            told, Modifier.align(Alignment.TopEnd).windowInsetsPadding(WindowInsets.statusBars).padding(top = 62.dp, start = 14.dp, end = 14.dp),
            enter = fadeIn(tween(200)), exit = fadeOut(tween(300)),
        ) {
            T(
                "Highlighted in standings, results and replays", Type.Caption, Color.White,
                Modifier.background(Ink.ink, RoundedCornerShape(14.dp)).padding(horizontal = 14.dp, vertical = 9.dp)
                    .semantics { liveRegion = LiveRegionMode.Polite },
            )
        }
        Column(
            Modifier.align(Alignment.BottomStart).windowInsetsPadding(WindowInsets.navigationBars).padding(start = 20.dp, end = 20.dp, bottom = 24.dp)
                .graphicsLayer { translationY = (1f - e) * 30.dp.toPx(); alpha = e },
        ) {
            T(d.given, Type.Label, ink)
            T(d.family, Type.Display, ink, size = nameSize, maxLines = 1)
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                T(Repository.clean(d.teamName), Type.Label, ink, Modifier.weight(1f), maxLines = 1)
                Press(Modifier.size(44.dp), label = "Previous driver", onClick = { step(-1) }) { Chevron(true, ink, Modifier.size(22.dp)) }
                Press(Modifier.size(44.dp), label = "Next driver", onClick = { step(1) }) { Chevron(false, ink, Modifier.size(22.dp)) }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(28.dp), modifier = Modifier.padding(top = 6.dp, bottom = 18.dp)) {
                Stat(points(total), if (total == 1.0) "point" else "points", ink)
                Stat("$wins", if (wins == 1) "win" else "wins", ink)
                Stat("$podiums", if (podiums == 1) "podium" else "podiums", ink)
            }
            Form(finishes, ink, e)
        }
    }
}


@Composable
private fun Stat(v: String, k: String, ink: Color) = Row(verticalAlignment = Alignment.Bottom) {
    T(v, Type.Figure, ink)
    T(" $k", Type.Label, ink, Modifier.padding(bottom = 3.dp))
}

/** Finishing position in each round so far: higher on the chart is better. */
@Composable
private fun Form(finishes: List<Pair<Int, Int?>>, ink: Color, e: Float) {
    if (finishes.isEmpty()) return
    val worst = maxOf(8, finishes.maxOf { it.second ?: 0 })
    val last = finishes.takeLast(12)
    Canvas(Modifier.fillMaxWidth().height(110.dp).semantics {
        contentDescription = "Finishing positions: " + last.joinToString { "round ${it.first} ${it.second?.let { p -> "P$p" } ?: "no finish"}" }
    }) {
        val r = 14.dp.toPx()
        val step = (size.width - 2 * r) / (last.size - 1).coerceAtLeast(1)
        fun y(p: Int) = r + (p - 1f) / (worst - 1f) * (size.height - 2 * r - 18.dp.toPx())
        val pts = last.mapIndexed { i, (_, p) -> p?.let { Offset(r + i * step, y(it)) } }
        val line = Path()
        pts.filterNotNull().forEachIndexed { i, o -> if (i == 0) line.moveTo(o.x, o.y) else line.lineTo(o.x, o.y) }
        drawPath(line, Ink.ink.copy(alpha = e), style = Stroke(3.dp.toPx()))
        pts.forEach { o -> if (o != null) drawCircle(Ink.ink, r * e, o) }
    }
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
        last.forEach { (round, p) -> T(p?.toString() ?: "–", Type.Caption, ink) }
    }
}
