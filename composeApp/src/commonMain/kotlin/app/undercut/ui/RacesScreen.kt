package app.undercut.ui

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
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
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.PagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.undercut.AppModel
import app.undercut.data.Round
import app.undercut.data.RoundState
import app.undercut.data.Season
import app.undercut.remindersSupported
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.floor
import kotlin.math.roundToInt
import kotlin.time.Clock
import kotlin.time.Duration.Companion.hours
import kotlin.time.Duration.Companion.seconds

/** Big enough to fill the width, small enough that the longest word never breaks. */
private fun titleSize(place: String, widthDp: Float): TextUnit {
    val longest = place.split(' ', '-').maxOf { it.length }.coerceAtLeast(1)
    return ((widthDp - 38f) / (longest * 0.435f)).coerceIn(40f, 112f).sp
}

@Composable
fun RacesScreen(
    visible: Boolean,
    season: Season,
    pager: PagerState,
    model: AppModel,
    onWeekend: () -> Unit,
    onWatch: (Round, Offset) -> Unit,
    onAbout: () -> Unit,
    onDriver: (String, Offset) -> Unit,
    /** Between seasons, the year that isn't on screen. */
    otherYear: String?,
    onOtherYear: () -> Unit,
) {
    val rounds = season.rounds
    val still = LocalReduceMotion.current
    val scope = rememberCoroutineScope()
    // The pager stays composed on every tab: the shared circuit follows it, also to the replay's round.
    val shown by animateFloatAsState(if (visible) 1f else 0f, tween(if (visible) 300 else 200))
    Box(Modifier.fillMaxSize().graphicsLayer { alpha = shown }) {
        HorizontalPager(pager, Modifier.fillMaxSize(), beyondViewportPageCount = 1, userScrollEnabled = visible) { i ->
            val r = rounds[i]
            BoxWithConstraints(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.statusBars).windowInsetsPadding(WindowInsets.navigationBars)) {
                T(r.place, Type.Display, r.palette.ink, Modifier.padding(start = 18.dp, end = 12.dp, top = 84.dp), size = titleSize(r.place, maxWidth.value), maxLines = 2)
                // The circuit sits behind this: a tap on it opens the weekend.
                Press(
                    Modifier.fillMaxWidth().height(300.dp).align(Alignment.Center),
                    label = "Open the ${r.place} weekend", enabled = visible, onClick = { onWeekend() },
                ) {}
                Status(r, season, Modifier.align(Alignment.BottomStart).padding(start = 20.dp, end = 20.dp, bottom = 212.dp))
            }
        }

        // Fixed parts take the colours of whichever round is nearest.
        val p = pager.currentPage + pager.currentPageOffsetFraction
        val a = floor(p).toInt().coerceIn(0, rounds.lastIndex)
        val b = (a + 1).coerceAtMost(rounds.lastIndex)
        val f = (p - a).coerceIn(0f, 1f)
        val ink = lerp(rounds[a].palette.ink, rounds[b].palette.ink, f)
        val field = lerp(rounds[a].palette.field, rounds[b].palette.field, f)
        val edge = lerp(rounds[a].palette.edge, rounds[b].palette.edge, f)
        val near = rounds[p.roundToInt().coerceIn(0, rounds.lastIndex)]
        Column(Modifier.fillMaxWidth().windowInsetsPadding(WindowInsets.statusBars).padding(horizontal = 20.dp)) {
            Row(Modifier.fillMaxWidth().height(56.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
                Press(Modifier.height(48.dp), label = "About Gridline", enabled = visible, onClick = { onAbout() }) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        T("Gridline", Type.Wordmark, ink)
                        InfoMark(ink)
                    }
                }
                Guard(model.prefs.guard, ink, field, visible) { model.toggleGuard() }
            }
            // Kept clear of the followed driver on the right.
            val room = if (otherYear != null || season.table.any { it.first in model.prefs.following }) 112.dp else 0.dp
            T("Round ${near.number} of ${rounds.size}, ${weekendDates(near.slots.first().start, near.raceStart)}", Type.Data, ink, Modifier.padding(end = room), size = 15.sp, maxLines = 1)
        }

        if (visible && otherYear != null) Press(
            Modifier.align(Alignment.TopEnd).windowInsetsPadding(WindowInsets.statusBars).padding(top = 50.dp, end = 20.dp).height(44.dp),
            label = "See the $otherYear season", onClick = { onOtherYear() },
        ) {
            Row(Modifier.offset(y = (-7).dp).height(26.dp).background(ink, RoundedCornerShape(8.dp)).padding(horizontal = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                T("See $otherYear", Type.Data, field, maxLines = 1)
            }
        } else if (visible) Mine(season, model.prefs.following, ink, field, Modifier.align(Alignment.TopEnd).windowInsetsPadding(WindowInsets.statusBars), onDriver)

        if (visible) Column(
            Modifier.align(Alignment.BottomCenter).windowInsetsPadding(WindowInsets.navigationBars).padding(start = 20.dp, end = 20.dp, bottom = 96.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            // The whole season: finished rounds tall, the next one in the accent, the rest short.
            Marks(
                rounds.size, "Season, round ${near.number} of ${rounds.size}. Drag to move between rounds.", Modifier.fillMaxWidth(),
                height = { i ->
                    val rest = when (rounds[i].state) { RoundState.Done -> 18f; RoundState.Next -> 22f; else -> 9f }
                    (rest + (34f - rest) * (1f - abs(p - i)).coerceIn(0f, 1f)).dp
                },
                width = { i -> (5f + 4f * (1f - abs(p - i)).coerceIn(0f, 1f)).dp },
                color = { i ->
                    if (abs(p - i) < 0.5f) ink
                    else when (rounds[i].state) { RoundState.Done -> ink; RoundState.Next -> edge; else -> lerp(ink, field, 0.45f) }
                },
            ) { target -> scope.launch { if (still || abs(target - pager.currentPage) > 3) pager.scrollToPage(target) else pager.animateScrollToPage(target) } }

            val current = rounds[pager.currentPage]
            val c = current.palette
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                when {
                    current.sealed -> {
                        Pill("Watch the replay", c.button, c.buttonInk, Modifier.weight(1f)) { onWatch(current, it) }
                        HoldButton("Hold for result", "Show the result", c.ink, Modifier.width(150.dp)) { model.open(current) }
                    }
                    current.state == RoundState.Done -> {
                        Pill("Watch the replay", c.button, c.buttonInk, Modifier.weight(1f)) { onWatch(current, it) }
                        Pill("Weekend", c.field, c.ink, Modifier.width(118.dp), outline = true) { onWeekend() }
                    }
                    else -> Pill(if (remindersSupported) "Sessions and reminders" else "Sessions", c.button, c.buttonInk, Modifier.fillMaxWidth()) { onWeekend() }
                }
            }
        }
    }
}

/** The best placed driver the person follows: place and points, from the results they've opened. */
@Composable
private fun Mine(season: Season, following: Set<String>, ink: Color, field: Color, modifier: Modifier, onDriver: (String, Offset) -> Unit) {
    val k = season.table.indexOfFirst { it.first in following }
    val (id, pts) = season.table.getOrNull(k) ?: return
    val d = season.drivers[id] ?: return
    // The touch area is taller than the tag, which lines up with the date beside it.
    Press(
        modifier.padding(top = 50.dp, end = 20.dp).height(44.dp),
        label = "${d.given} ${d.family}, P${k + 1} in the standings, ${points(pts)} points, open", onClick = { onDriver(id, it) },
    ) {
        Row(
            Modifier.offset(y = (-7).dp).height(26.dp).background(ink, RoundedCornerShape(8.dp)).padding(horizontal = 8.dp),
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Stripe(d.color, Modifier.size(5.dp, 16.dp))
            T("${d.code} P${k + 1}, ${points(pts)}", Type.Data, field, maxLines = 1)
        }
    }
}

/** The spoiler guard, one tap away on the first screen instead of buried in settings. */
@Composable
private fun Guard(on: Boolean, ink: Color, field: Color, enabled: Boolean, onToggle: () -> Unit) {
    val x by animateFloatAsState(if (on) 1f else 0f, spring(0.6f, 500f))
    val knob by animateColorAsState(if (on) field else ink, tween(200))
    Press(Modifier.height(48.dp), label = if (on) "No spoilers, on" else "No spoilers, off", enabled = enabled, onClick = { onToggle() }) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            T("No spoilers", Type.Label, ink, size = 15.sp)
            Box(
                Modifier.size(44.dp, 26.dp).background(ink.copy(alpha = x.coerceIn(0f, 1f)), RoundedCornerShape(13.dp))
                    .border(2.dp, ink, RoundedCornerShape(13.dp)),
            ) { Box(Modifier.offset(x = 5.dp + 18.dp * x, y = 5.dp).size(16.dp).background(knob, CircleShape)) }
        }
    }
}

@Composable
private fun Status(r: Round, season: Season, modifier: Modifier) {
    val ink = r.palette.ink
    val name = { id: String -> season.drivers[id]?.family ?: id }
    var now by remember { mutableStateOf(Clock.System.now()) }
    if (r.state == RoundState.Next) LaunchedEffect(r.number) { while (true) { now = Clock.System.now(); delay(1.seconds) } }
    val (big, small) = when {
        r.sealed -> "Result hidden" to "It stays hidden everywhere until you open it"
        r.state == RoundState.Done && r.podium.isNotEmpty() ->
            "${name(r.podium[0])} won" to r.podium.drop(1).mapIndexed { i, id -> "${i + 2} ${name(id)}" }.joinToString("   ")
        r.state == RoundState.Next && r.raceStart > now -> {
            val left = r.raceStart - now
            val d = left.inWholeDays; val h = left.inWholeHours % 24; val m = left.inWholeMinutes % 60; val s = left.inWholeSeconds % 60
            fun z(v: Long) = v.toString().padStart(2, '0')
            "${d}d ${z(h)}:${z(m)}:${z(s)}" to "until the race starts"
        }
        r.state == RoundState.Next && now - r.raceStart < 3.hours -> "Racing now" to "The replay is ready a few hours after the flag"
        r.state == RoundState.Next -> "Race finished" to "The replay is ready a few hours after the flag"
        else -> r.raceStart.dayMonth() to r.country
    }
    Column(modifier.fillMaxWidth()) {
        T(big, Type.Figure, ink, maxLines = 1)
        Spacer(Modifier.height(4.dp))
        T(small, Type.Body, ink, size = 15.sp, maxLines = 1)
    }
}
