package app.undercut.data

import kotlin.math.floor
import kotlin.math.max

/** How a time compares: the convention every timing screen uses. */
enum class Mark { None, Slower, Personal, Best }

class LapTimes(val total: Double?, val sectors: List<Double?>) {
    /** Sector 1, 2, 3, then the whole lap. */
    val marks = arrayOf(Mark.None, Mark.None, Mark.None, Mark.None)
}

class ReplayCar(
    val driver: Driver,
    val grid: Int,
    /** Seconds after the start at which each lap began, then the moment the last one ended. */
    val lapStarts: DoubleArray,
    val laps: List<LapTimes>,
    val stints: List<Pair<IntRange, String>>,
) {
    val finished get() = lapStarts.last()

    /** Laps completed at [t], with the fraction of the current one. Null once the car has stopped. */
    fun progress(t: Double): Double? {
        if (lapStarts.size < 2) return null
        if (t <= lapStarts[0]) return 0.0
        if (t >= finished) return null
        var a = 0
        var b = lapStarts.size - 1
        while (b - a > 1) { val m = (a + b) / 2; if (lapStarts[m] <= t) a = m else b = m }
        return a + (t - lapStarts[a]) / (lapStarts[a + 1] - lapStarts[a]).coerceAtLeast(0.001)
    }

    fun tyre(lap: Int) = stints.firstOrNull { lap in it.first }
}

/** One line of the timing board. */
class BoardRow(
    val car: ReplayCar, val lap: Int, val out: Boolean, val done: Boolean, val gap: String,
    val lastLap: Double?, val lastMark: Mark, val sectors: List<Double?>, val sectorMarks: List<Mark>,
    val compound: String?, val tyreAge: Int,
)

class Replay(val round: Round, val totalLaps: Int, val cars: List<ReplayCar>, val line: LapLine) {
    val winnerAt = cars.filter { it.lapStarts.size - 1 >= totalLaps }.minOfOrNull { it.finished } ?: cars.maxOf { it.finished }
    val duration = cars.maxOf { it.finished }

    init {
        // Walk every sector and lap of the race in the order they were set, so that a time is only
        // marked best if it was best at that moment.
        class Event(val at: Double, val car: Int, val lap: Int, val slot: Int, val time: Double)
        val events = ArrayList<Event>()
        cars.forEachIndexed { c, car ->
            car.laps.forEachIndexed { l, lap ->
                var t = car.lapStarts[l]
                lap.sectors.forEachIndexed { k, s -> if (s != null) { t += s; events += Event(t, c, l, k, s) } }
                lap.total?.let { events += Event(car.lapStarts[l + 1], c, l, 3, it) }
            }
        }
        val best = DoubleArray(4) { Double.MAX_VALUE }
        val own = Array(cars.size) { DoubleArray(4) { Double.MAX_VALUE } }
        for (e in events.sortedBy { it.at }) {
            cars[e.car].laps[e.lap].marks[e.slot] = when {
                e.time < best[e.slot] -> Mark.Best
                e.time < own[e.car][e.slot] -> Mark.Personal
                else -> Mark.Slower
            }
            best[e.slot] = minOf(best[e.slot], e.time)
            own[e.car][e.slot] = minOf(own[e.car][e.slot], e.time)
        }
    }

    private class Place(val car: ReplayCar, val key: Double, val at: Double, val out: Boolean, val done: Boolean)

    private fun order(t: Double): List<Place> = cars.map { c ->
        val p = c.progress(t)
        val n = (c.lapStarts.size - 1).toDouble()
        when {
            p != null -> Place(c, p, p, false, false)
            c.finished < winnerAt - 1 -> Place(c, n, n, true, false)
            // Same number of laps: whoever crossed the line first is ahead.
            else -> Place(c, n + 1 - c.finished / 1e7, n, false, true)
        }
    }.sortedWith(compareBy<Place> { it.out }.thenByDescending { it.key }.thenBy { it.car.grid })

    /** The whole field at [t] seconds after the start: everything one timing screen needs. */
    fun board(t: Double): List<BoardRow> {
        val order = order(t)
        val lead = order.first()
        val leadLap = lead.car.lapStarts.let { s -> val k = floor(lead.at).toInt().coerceIn(0, s.size - 2); s[k + 1] - s[k] }
        return order.mapIndexed { k, p ->
            val laps = p.car.laps
            val i = floor(p.at).toInt().coerceIn(0, laps.lastIndex)
            val stopped = p.out || p.done
            val elapsed = if (stopped) Double.MAX_VALUE else t - p.car.lapStarts[i]
            val previous = laps.getOrNull(i - 1)
            // A sector shows as soon as it's set on this lap; until then the last lap's stays up.
            var clock = 0.0
            val live = laps[i].sectors.map { s -> clock += s ?: 1e9; elapsed >= clock }
            val from = List(3) { if (live[it]) laps[i] else previous }
            val last = if (stopped) laps[i] else previous
            val behind = lead.at - p.at
            BoardRow(
                car = p.car, lap = i + 1, out = p.out, done = p.done,
                gap = when {
                    p.out -> "Out"
                    k == 0 -> if (p.done) "Winner" else "Leader"
                    behind >= 1 -> "+${behind.toInt()} lap${if (behind >= 2) "s" else ""}"
                    p.done && lead.done -> "+${tenths(p.car.finished - lead.car.finished)}"
                    else -> "+${tenths(max(0.1, behind * leadLap))}"
                },
                lastLap = last?.total, lastMark = last?.marks?.get(3) ?: Mark.None,
                sectors = List(3) { from[it]?.sectors?.get(it) },
                sectorMarks = List(3) { from[it]?.marks?.get(it) ?: Mark.None },
                compound = p.car.tyre(i + 1)?.second, tyreAge = p.car.tyre(i + 1)?.let { i + 2 - it.first.first } ?: 0,
            )
        }
    }
}

fun tenths(s: Double): String { val v = (s * 10 + 0.5).toLong(); return "${v / 10}.${v % 10}" }
