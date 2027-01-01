package app.undercut

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.pager.PagerState
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.isSpecified
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.unit.min
import app.undercut.data.Circuits
import app.undercut.data.Round
import app.undercut.data.RoundState
import app.undercut.data.Season
import app.undercut.ui.AboutScreen
import app.undercut.ui.CircuitStage
import app.undercut.ui.DriverScreen
import app.undercut.ui.Ink
import app.undercut.ui.LaunchLights
import app.undercut.ui.LocalReduceMotion
import app.undercut.ui.Pose
import app.undercut.ui.RacesScreen
import app.undercut.ui.ReplayClock
import app.undercut.ui.ReplayScreen
import app.undercut.ui.StageCar
import app.undercut.ui.StandingsScreen
import app.undercut.ui.TabBar
import app.undercut.ui.WeekendSheet
import app.undercut.ui.blend
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.floor
import kotlin.math.hypot

enum class Tab { Races, Replay, Standings }

/** Easing for anything arriving, and for colour floods. Springs are for whatever a finger was holding. */
val Arrive = CubicBezierEasing(0.2f, 1f, 0.3f, 1f)
val Flood = CubicBezierEasing(0.3f, 0f, 0.1f, 1f)

@Composable
fun App() {
    CompositionLocalProvider(LocalReduceMotion provides systemReduceMotion()) {
        val scope = rememberCoroutineScope()
        val model = remember { AppModel(scope) }
        LaunchedEffect(Unit) { model.loadSeason() }
        var launched by remember { mutableStateOf(false) }
        Box(Modifier.fillMaxSize().drawBehind { drawRect(Ink.ink) }) {
            (model.season as? Load.Ready)?.let { s ->
                // From here on, nothing below knows a hidden result exists.
                val season = remember(s.value, model.prefs) { s.value.guarded(model.prefs) }
                Shell(model, season, startDrawing = launched)
            }
            LaunchLights(model.season, onRetry = model::loadSeason, onOut = { launched = true })
        }
    }
}

/** The colour last drawn behind everything. Not state: drawing writes it and only a change of season reads it. */
private class Painted { var field: Color? = null }

/** Opens on a race whose result is waiting to be opened, else on the next race, else on the last one. */
@Composable
private fun seasonPager(season: Season): PagerState = key(season.year) {
    val rounds = season.rounds
    val first = remember {
        rounds.indexOfLast { it.sealed }.takeIf { it >= 0 }
            ?: rounds.indexOfFirst { it.state == RoundState.Next }.takeIf { it >= 0 } ?: rounds.lastIndex
    }
    val size by rememberUpdatedState(rounds.size)
    rememberPagerState(initialPage = first) { size }
}

@Composable
private fun Shell(model: AppModel, newest: Season, startDrawing: Boolean) {
    val still = LocalReduceMotion.current
    val scope = rememberCoroutineScope()
    var tab by remember { mutableStateOf(Tab.Races) }
    // Between seasons there are two: the new calendar, and last season with all the results. Races can show either,
    // and the other tabs use the one that has something in it.
    var seePast by remember { mutableStateOf(false) }
    val past = newest.last
    val newestPager = seasonPager(newest)
    val pastPager = past?.let { seasonPager(it) }
    val inPast = past != null && (seePast || tab != Tab.Races)
    val season = if (inPast) past!! else newest
    val pager = if (inPast) pastPager!! else newestPager
    val rounds = season.rounds
    var weekend by remember { mutableStateOf(false) }
    var board by remember { mutableStateOf(false) }
    var about by remember { mutableStateOf(false) }
    var driver by remember { mutableStateOf<Pair<String, Offset>?>(null) }
    var origin by remember { mutableStateOf(Offset.Unspecified) }
    var marker by remember { mutableStateOf<Float?>(null) }
    val replay = (model.replay as? Load.Ready)?.value
    val clock = remember(replay) { ReplayClock(replay?.duration ?: 1.0) }

    val pos = { (pager.currentPage + pager.currentPageOffsetFraction).coerceIn(0f, rounds.lastIndex.toFloat()) }
    fun pair(): Triple<Int, Int, Float> {
        val p = pos(); val a = floor(p).toInt().coerceAtMost(rounds.lastIndex)
        return Triple(a, (a + 1).coerceAtMost(rounds.lastIndex), p - a)
    }

    // Changing season draws the circuit afresh and fades from the colour that was there.
    val painted = remember { Painted() }
    val was = remember(season.year) { painted.field }
    val swap = remember(season.year) { Animatable(if (still || was == null) 1f else 0f) }
    LaunchedEffect(swap) { if (swap.value < 1f) swap.animateTo(1f, tween(900, easing = Arrive)) }

    val draw = remember { Animatable(if (still) 1f else 0f) }
    LaunchedEffect(startDrawing) { if (startDrawing && !still) draw.animateTo(1f, tween(1100, easing = CubicBezierEasing(0.5f, 0f, 0.1f, 1f))) }

    val pose = when { tab == Tab.Replay -> Pose.Replay; weekend -> Pose.Weekend; else -> Pose.Flat }
    val spec = if (still) tween<Float>(0) else tween(800, easing = Arrive)
    val tilt by animateFloatAsState(pose.tilt, spec)
    val turn by animateFloatAsState(pose.turn, spec)
    val lift by animateFloatAsState(pose.lift, spec)
    val scale by animateFloatAsState(pose.scale, spec)
    val asphalt by animateFloatAsState(if (tab == Tab.Replay) 1f else 0f, if (still) tween(150) else tween(700, easing = Flood))
    val stageAlpha by animateFloatAsState(if (tab == Tab.Standings || (tab == Tab.Replay && board)) 0f else 1f, tween(if (still) 150 else 280))
    val heat by animateFloatAsState(if (weekend) 1f else 0f, tween(if (still) 150 else 500, 200))

    // One car laps the circuit you're looking at, slowing for the corners.
    val current = rounds[pager.currentPage]
    val solo = remember { mutableFloatStateOf(0.1f) }
    LaunchedEffect(tab, weekend, current.circuit.id, still) {
        if (tab != Tab.Races || weekend || still) return@LaunchedEffect
        val bend = Circuits.bend(current.circuit.pts)
        var last = withFrameNanos { it }
        while (true) withFrameNanos { now ->
            val dt = ((now - last) / 1e9f).coerceAtMost(0.05f); last = now
            val i = (current.circuit.line.at(solo.floatValue) * bend.size).toInt().coerceIn(0, bend.lastIndex)
            solo.floatValue = (solo.floatValue + dt / 11f * (1f - 0.62f * (bend[i] / 0.7f).coerceAtMost(1f))) % 1f
        }
    }

    fun watch(round: Round, from: Offset) {
        origin = from
        model.loadReplay(round)
        val (its, pages) = if (past != null && round.year == past.year) past.rounds to pastPager!! else newest.rounds to newestPager
        its.indexOfFirst { it.key == round.key }.takeIf { it >= 0 && it != pages.currentPage }?.let { i ->
            scope.launch { if (still || pages !== pager) pages.scrollToPage(i) else pages.animateScrollToPage(i) }
        }
        driver = null; weekend = false; marker = null; tab = Tab.Replay
    }
    fun goTo(t: Tab, from: Offset) {
        driver = null; weekend = false; marker = null
        val round = when {
            t != Tab.Replay -> null
            tab == Tab.Races && current.state == RoundState.Done -> current
            else -> (past ?: newest).let { s ->
                model.replayRound?.takeIf { it.year == s.year } ?: s.rounds.lastOrNull { it.state == RoundState.Done }
            }
        }
        if (round != null) watch(round, from) else { origin = from; tab = t }
    }

    BoxWithConstraints(Modifier.fillMaxSize()) {
        // Colour field: the two neighbouring rounds blended by the pager, with asphalt growing over it for the replay.
        Box(Modifier.fillMaxSize().drawBehind {
            val (a, b, f) = pair()
            val field = lerp(rounds[a].palette.field, rounds[b].palette.field, f)
            val shown = if (was == null) field else lerp(was, field, swap.value)
            painted.field = shown
            drawRect(shown)
            if (asphalt > 0f) {
                val o = if (origin.isSpecified) origin else Offset(size.width / 2, size.height)
                drawCircle(Ink.asphalt, asphalt * hypot(size.width, size.height) * 1.1f, o)
            }
        })

        val side = min(maxWidth, maxHeight * 0.48f)
        val trace = (model.traces[current.key] as? Load.Ready)?.value
        CircuitStage(
            Modifier.align(Alignment.TopCenter).offset(y = maxHeight * 0.30f).size(side),
            shape = { out -> val (a, b, f) = pair(); blend(rounds[a].circuit, rounds[b].circuit, f, out) },
            pose = { Pose(tilt, turn, lift, scale) },
            alpha = { stageAlpha },
            edge = { val (a, b, f) = pair(); lerp(rounds[a].palette.edge, rounds[b].palette.edge, f) },
            cars = {
                when {
                    tab == Tab.Replay && replay != null -> replay.cars.mapNotNull { c ->
                        val p = c.progress(clock.t) ?: return@mapNotNull null
                        // On the grid the cars stand in line; the gap closes over the first lap.
                        val slot = c.grid.coerceAtMost(24) * 0.011 * (1 - p).coerceAtLeast(0.0)
                        StageCar(replay.line.at(((p - slot + 1) % 1.0).toFloat()), replay.line.forward, c.driver.color, c.driver.id in model.prefs.following)
                    }
                    tab == Tab.Races && !weekend && !still -> {
                        val away = abs(pager.currentPageOffsetFraction)
                        val line = trace?.line ?: current.circuit.line
                        if (away > 0.4f) emptyList()
                        else listOf(StageCar(line.at(solo.floatValue), line.forward, Color.White.copy(alpha = 1f - away * 2.5f)))
                    }
                    else -> emptyList()
                }
            },
            marker = { if (weekend && trace != null) marker?.let(trace.line::at) else null },
            startLine = {
                if (abs(pager.currentPageOffsetFraction) > 0.02f) null
                else if (tab == Tab.Replay) replay?.takeIf { it.round.key == current.key }?.line?.start else trace?.line?.start
            },
            heat = { trace?.let { it to heat } },
            drawn = { minOf(draw.value, swap.value) },
        )

        key(season.year) {
            RacesScreen(
                visible = tab == Tab.Races && !weekend, season = season, pager = pager, model = model,
                onWeekend = { weekend = true }, onWatch = { r, at -> watch(r, at) }, onAbout = { about = true },
                onDriver = { id, at -> driver = id to at },
                otherYear = past?.let { if (seePast) newest.year else it.year }, onOtherYear = { seePast = !seePast },
            )
        }
        WeekendSheet(
            open = weekend && tab == Tab.Races, round = current, season = season, model = model,
            onClose = { weekend = false; marker = null }, onMarker = { marker = it },
            onDriver = { id, at -> driver = id to at }, onWatch = { watch(current, it) },
        )
        ReplayScreen(
            visible = tab == Tab.Replay, model = model, clock = clock, board = board, onBoard = { board = it },
            onDriver = { id, at -> driver = id to at },
        )
        StandingsScreen(
            visible = tab == Tab.Standings, season = season, model = model,
            onDriver = { id, at -> driver = id to at },
        )
        TabBar(
            tab = tab, hidden = weekend || about || driver != null, light = tab != Tab.Races,
            onSelect = { t, at -> goTo(t, at) },
        )
        DriverScreen(
            open = driver, season = season, model = model, onClose = { driver = null },
            onStep = { id -> driver = id to (driver?.second ?: Offset.Zero) },
        )
        AboutScreen(open = about, onClose = { about = false })
        // Back closes whatever is on top, then returns to Races, and only then leaves the app.
        OnBack(enabled = !about && (driver != null || weekend || tab != Tab.Races)) {
            when {
                driver != null -> driver = null
                weekend -> { weekend = false; marker = null }
                else -> goTo(Tab.Races, Offset.Unspecified)
            }
        }
    }
}
