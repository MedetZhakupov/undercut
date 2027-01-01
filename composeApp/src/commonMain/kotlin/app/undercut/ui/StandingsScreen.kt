package app.undercut.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.animateIntAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.undercut.AppModel
import app.undercut.Arrive
import app.undercut.data.Repository
import app.undercut.data.Season
import app.undercut.ui.CarArt.miniCar
import kotlinx.coroutines.delay

private class Entry(val id: String, val driverId: String, val name: String, val short: String, val color: Color, val points: Double, val gained: Double)

private fun table(season: Season, upTo: Int, teams: Boolean): List<Entry> {
    val scores = season.scores.take(upTo)
    val total = HashMap<String, Double>(); val last = HashMap<String, Double>()
    // Everyone starts on zero, so nobody pops into the table halfway through the season.
    for (s in season.scores) for (d in s.position.keys) (if (teams) s.team[d] else d)?.let { total[it] = 0.0 }
    for ((i, s) in scores.withIndex()) for ((d, p) in s.points) {
        val key = if (teams) s.team[d] ?: continue else d
        total[key] = (total[key] ?: 0.0) + p
        if (i == scores.lastIndex) last[key] = (last[key] ?: 0.0) + p
    }
    return total.entries.sortedWith(compareByDescending<Map.Entry<String, Double>> { it.value }.thenBy { it.key }).mapNotNull { (k, v) ->
        if (teams) {
            val t = season.teams[k] ?: return@mapNotNull null
            val lead = season.drivers.values.firstOrNull { it.teamId == k }?.id ?: return@mapNotNull null
            val name = Repository.clean(t.name)
            Entry(k, lead, name, name, t.color, v, last[k] ?: 0.0)
        } else {
            val d = season.drivers[k] ?: return@mapNotNull null
            Entry(k, k, "${d.given} ${d.family}", d.family, d.color, v, last[k] ?: 0.0)
        }
    }
}

@Composable
fun StandingsScreen(visible: Boolean, season: Season, model: AppModel, onDriver: (String, Offset) -> Unit) {
    val still = LocalReduceMotion.current
    AnimatedVisibility(
        visible,
        enter = fadeIn(tween(280)) + slideInVertically(tween(if (still) 0 else 500, easing = Arrive)) { it / 30 },
        exit = fadeOut(tween(200)),
    ) {
        val done = season.scores.size
        var upTo by remember(done) { mutableStateOf(done) }
        var teams by remember { mutableStateOf(false) }
        var racing by remember { mutableStateOf(false) }
        LaunchedEffect(racing) {
            if (!racing) return@LaunchedEffect
            if (upTo >= done) upTo = 1
            while (upTo < done) { delay(if (still) 250 else 800); upTo++ }
            racing = false
        }
        val rows = remember(season, upTo, teams) { table(season, upTo, teams) }
        Column(Modifier.fillMaxSize().background(Ink.asphalt).windowInsetsPadding(WindowInsets.statusBars)) {
            if (done == 0 || rows.isEmpty()) {
                val held = season.heldAt
                val first = season.rounds.first()
                T(if (held != null) "Round $held is hidden" else "The season starts in ${first.place}", Type.Headline, Color.White, Modifier.padding(20.dp))
                T(
                    if (held != null) "Open its result, or watch its replay, and the points appear here." else "Points appear here after round 1, on ${first.raceStart.dayMonth()}.",
                    Type.Body, Ink.quietOnDark, Modifier.padding(horizontal = 20.dp),
                )
                return@Column
            }
            val gap = if (rows.size > 1) rows[0].points - rows[1].points else 0.0
            val unit = if (gap == 1.0) "\u00a0point" else "\u00a0points"
            val who = rows[0].short
            val headline = when {
                upTo < done -> "After round $upTo, $who led by\u00a0${points(gap)}"
                done == season.rounds.size -> "$who won by ${points(gap)}$unit"
                else -> "$who leads by ${points(gap)}$unit"
            }
            T(headline, Type.Headline, Color.White, Modifier.fillMaxWidth().height(112.dp).padding(start = 20.dp, end = 14.dp, top = 14.dp), size = 52.sp, maxLines = 2)
            Row(
                Modifier.fillMaxWidth().padding(start = 12.dp, end = 20.dp), verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Press(Modifier.size(48.dp), label = if (racing) "Stop" else "Play the season", onClick = { racing = !racing }) {
                    Box(Modifier.size(42.dp).background(Color.White, CircleShape), Alignment.Center) { PlayPause(racing, Ink.ink, Modifier.size(17.dp)) }
                }
                Marks(
                    done, "Standings after round $upTo of $done. Drag to change.", Modifier.weight(1f),
                    height = { if (it == upTo - 1) 30.dp else 16.dp }, width = { 5.dp }, color = { if (it < upTo) Color.White else Ink.faint },
                ) { racing = false; upTo = it + 1 }
                Switch2("Drivers", "Teams", teams, 64.dp) { teams = it }
            }
            T(
                season.heldAt?.let { "Round $it is left out until you open its result." } ?: if (upTo == season.rounds.size) "Final standings, ${season.year}" else "After round $upTo of ${season.rounds.size}",
                Type.Caption, Ink.quietOnDark, Modifier.padding(start = 20.dp, top = 2.dp, bottom = 6.dp),
            )
            val max = rows[0].points.coerceAtLeast(1.0)
            Box(Modifier.fillMaxSize()) {
                Box(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
                    Box(Modifier.fillMaxWidth().height(50.dp * rows.size + 130.dp)) {
                        rows.forEachIndexed { k, r ->
                            key(r.id) {
                                val y by animateDpAsState(50.dp * k, if (still) tween(0) else spring(0.8f, 220f))
                                Lane(
                                    k, r, max, r.driverId in model.prefs.following && !teams, still,
                                    Modifier.fillMaxWidth().height(50.dp).padding(horizontal = 16.dp).offset { IntOffset(0, y.roundToPx()) }
                                        .followed(r.driverId in model.prefs.following && !teams, r.color, 8.dp),
                                ) { onDriver(r.driverId, it) }
                            }
                        }
                    }
                }
                Box(Modifier.align(Alignment.BottomCenter).fillMaxWidth().height(110.dp).background(Brush.verticalGradient(0f to Color.Transparent, 0.45f to Ink.asphalt)))
            }
        }
    }
}

/** One driver's lane: the further the car has got, the more points it has. */
@Composable
private fun Lane(k: Int, r: Entry, max: Double, bold: Boolean, still: Boolean, modifier: Modifier, onClick: (Offset) -> Unit) {
    val w by animateFloatAsState((r.points / max).toFloat(), if (still) tween(0) else tween(700, easing = Arrive))
    val pts by animateIntAsState(r.points.toInt(), if (still) tween(0) else tween(700))
    Press(modifier, label = "${k + 1}, ${r.name}, ${points(r.points)} points${if (bold) ", following" else ""}", onClick = onClick) {
        Row(Modifier.fillMaxSize(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            T("${k + 1}", Type.Headline, Color.White, Modifier.width(26.dp), size = 24.sp, align = TextAlign.End)
            Column(Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    T(r.name, if (bold) Type.Label else Type.Data, Color.White, Modifier.weight(1f), size = 15.sp, maxLines = 1)
                    if (r.gained > 0) T("+${points(r.gained)}", Type.Caption, Ink.quietOnDark)
                }
                Canvas(Modifier.fillMaxWidth().height(20.dp)) {
                    val mid = size.height / 2
                    val car = 34.dp.toPx()
                    val x = (size.width - car) * w
                    drawRect(Ink.road, Offset(0f, mid - 1.dp.toPx()), Size(size.width, 2.dp.toPx()))
                    drawRect(r.color, Offset(0f, mid - 4.dp.toPx()), Size(x + car * 0.2f, 8.dp.toPx()))
                    miniCar(Offset(x + car / 2, mid), 90f, car, r.color)
                }
            }
            T(if (pts == r.points.toInt()) points(r.points) else "$pts", Type.Figure, Color.White, Modifier.width(52.dp), size = 24.sp, align = TextAlign.End, maxLines = 1)
        }
    }
}
