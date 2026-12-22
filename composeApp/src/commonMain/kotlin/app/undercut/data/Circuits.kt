package app.undercut.data

import app.undercut.res.Res
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.asin
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * Outlines come from bacinger/f1-circuits (MIT licence), converted to 128 points
 * in a unit square, all running the same way round so that any two can be blended point by point.
 */
object Circuits {
    @Serializable
    private class Raw(val id: String, val name: String, val locality: String, val lat: Double, val lon: Double, val lengthM: Int, val pts: List<Float>)

    private var all: List<Pair<Raw, Circuit>> = emptyList()

    suspend fun load() {
        if (all.isNotEmpty()) return
        val raw = Json.decodeFromString<List<Raw>>(Res.readBytes("files/circuits.json").decodeToString())
        all = raw.map { it to Circuit(it.id, it.name, it.lengthM, it.pts.toFloatArray()) }
    }

    /** The outline nearest to a venue, or a plain oval when none lies within 25 km. */
    fun near(lat: Double, lon: Double): Circuit {
        val best = all.minByOrNull { km(lat, lon, it.first.lat, it.first.lon) }
        return if (best != null && km(lat, lon, best.first.lat, best.first.lon) < 25) best.second else oval
    }

    val oval = Circuit("oval", "", 0, FloatArray(256) { i ->
        val a = (i / 2) / 128.0 * 2 * PI
        if (i % 2 == 0) (0.5 + 0.48 * cos(a)).toFloat() else (0.5 + 0.3 * sin(a)).toFloat()
    })

    /** How sharply the outline bends at each of its points. */
    fun bend(pts: FloatArray): FloatArray {
        val n = pts.size / 2
        fun a(i: Int, j: Int) = atan2(pts[(j + n) % n * 2 + 1] - pts[(i + n) % n * 2 + 1], pts[(j + n) % n * 2] - pts[(i + n) % n * 2])
        return FloatArray(n) { i ->
            var d = a(i, i + 2) - a(i - 2, i)
            while (d > PI) d -= (2 * PI).toFloat()
            while (d < -PI) d += (2 * PI).toFloat()
            abs(d)
        }
    }

    /**
     * The outlines don't say where the start line is. A speed trace does: cars are slow where the
     * outline bends, so slide the trace round the outline until the two agree best. A known running
     * direction is kept; Suzuka crosses itself, so there both directions are tried.
     */
    fun align(c: Circuit, kmh: FloatArray): LapLine {
        val n = c.count
        val bend = bend(c.pts)
        val smooth = FloatArray(n) { (bend[(it + n - 1) % n] + bend[it] + bend[(it + 1) % n]).coerceAtMost(2.4f) }
        val speed = FloatArray(n) { kmh[it * kmh.size / n] }
        val mb = smooth.average().toFloat(); val ms = speed.average().toFloat()
        var best = c.line; var score = Float.NEGATIVE_INFINITY
        for (forward in if (c.id.startsWith("jp-")) listOf(true, false) else listOf(c.line.forward)) for (shift in 0 until n) {
            var sum = 0f
            for (j in 0 until n) sum -= (speed[j] - ms) * (smooth[((shift + if (forward) j else -j) + n) % n] - mb)
            if (sum > score) { score = sum; best = LapLine(shift / n.toFloat(), forward) }
        }
        return best
    }

    private fun km(a: Double, b: Double, c: Double, d: Double): Double {
        val r = PI / 180
        val h = sin((c - a) * r / 2).let { it * it } + cos(a * r) * cos(c * r) * sin((d - b) * r / 2).let { it * it }
        return 12742 * asin(sqrt(h))
    }
}
