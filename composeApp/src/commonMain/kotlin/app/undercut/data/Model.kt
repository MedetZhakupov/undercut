package app.undercut.data

import androidx.compose.ui.graphics.Color
import kotlin.time.Instant

data class Palette(val field: Color, val ink: Color, val edge: Color, val button: Color, val buttonInk: Color)

/** A circuit outline: [pts] holds x0,y0,x1,y1… in a unit square, all drawn clockwise so any two can be blended. */
class Circuit(val id: String, val name: String, val lengthM: Int, val pts: FloatArray) {
    val count get() = pts.size / 2

    /** Where a lap runs on this outline until speed data has pinned down the start line. */
    val line = LapLine(0f, id !in Anticlockwise)
    private companion object {
        val Anticlockwise = setOf(
            "sa-2021", "us-2022", "az-2016", "sg-2008", "us-2012", "br-1940", "us-2023", "ae-2009", "it-1953", "tr-2005",
        )
    }
}

/** Maps a fraction of a lap to a fraction of the outline: where the start line is, and which way the cars go. */
data class LapLine(val start: Float, val forward: Boolean) {
    fun at(lap: Float): Float {
        val f = start + (if (forward) lap else -lap)
        return ((f % 1f) + 1f) % 1f
    }

    /** The other way round: how far into a lap a point on the outline is. */
    fun lapAt(outline: Float): Float {
        val f = if (forward) outline - start else start - outline
        return ((f % 1f) + 1f) % 1f
    }
}

data class Slot(val name: String, val start: Instant)

enum class RoundState { Done, Next, Later }

data class Round(
    val year: String,
    val number: Int,
    val place: String,          // the locality, used as the title: never an event name
    val country: String,
    val circuitName: String,
    val circuit: Circuit,
    val raceStart: Instant,
    val slots: List<Slot>,
    val state: RoundState,
    val palette: Palette,
    val laps: Int?,
    val podium: List<String>,   // driver ids, finished rounds only
    val grid: Map<String, Int>,
    val sealed: Boolean = false, // finished, but the person hasn't opened the result
) {
    val key get() = "$year-$number"
}

data class Driver(
    val id: String,
    val given: String,
    val family: String,
    val code: String,
    val number: Int?,
    val teamId: String,
    val teamName: String,
    val color: Color,
)

data class Team(val id: String, val name: String, val color: Color)

/** Points and finishing position of every driver in one round, race and sprint together. */
data class RoundScore(val round: Int, val points: Map<String, Double>, val position: Map<String, Int>, val team: Map<String, String>)

data class Season(
    val year: String,
    val rounds: List<Round>,
    val drivers: Map<String, Driver>,
    val teams: Map<String, Team>,
    /** Every result the person may see. */
    val results: List<RoundScore>,
    /** The unbroken run of visible results from round 1: what standings are built from. */
    val scores: List<RoundScore> = results,
    /** The season before, kept at hand until this one has its first result. */
    val last: Season? = null,
) {
    /** Drivers and their points, leader first, from the results the person may see. */
    val table: List<Pair<String, Double>> by lazy {
        val total = HashMap<String, Double>()
        for (s in scores) {
            for (id in s.position.keys) total[id] = total[id] ?: 0.0
            for ((id, p) in s.points) total[id] = (total[id] ?: 0.0) + p
        }
        total.entries.sortedWith(compareByDescending<Map.Entry<String, Double>> { it.value }.thenBy { it.key }).map { it.key to it.value }
    }

    /** The first round left out of the standings because its result is hidden. */
    val heldAt: Int? get() = rounds.firstOrNull { it.sealed }?.number

    /**
     * The season with every hidden result removed. Screens are only ever given this copy, so a hidden
     * result can't flash up while something loads: the values aren't there to draw.
     */
    fun guarded(prefs: Prefs): Season {
        val seen = rounds.map { r ->
            if (r.state == RoundState.Done && prefs.isHidden(r.key, r.raceStart.toEpochMilliseconds()))
                r.copy(sealed = true, podium = emptyList(), laps = null)
            else r
        }
        val hidden = seen.filter { it.sealed }.map { it.number }.toSet()
        val open = results.filter { it.round !in hidden }
        val first = hidden.minOrNull() ?: Int.MAX_VALUE
        return copy(rounds = seen, results = open, scores = open.filter { it.round < first }, last = last?.guarded(prefs))
    }
}

/** Speed in km/h at evenly spaced distances around one lap, and how that lap sits on the outline. */
class SpeedTrace(val kmh: FloatArray, val driver: String, val lapSeconds: Double, val line: LapLine)
