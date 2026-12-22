package app.undercut.ui

import androidx.compose.foundation.Canvas
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.PathMeasure
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import app.undercut.data.Circuit
import app.undercut.data.Circuits
import app.undercut.data.SpeedTrace
import app.undercut.ui.CarArt.miniCar
import kotlin.math.PI
import kotlin.math.atan2
import kotlin.math.min

/** How the shared circuit stands on each screen. Lift is a share of the stage's own height. */
data class Pose(val tilt: Float, val turn: Float, val lift: Float, val scale: Float) {
    companion object {
        val Flat = Pose(0f, 0f, -0.07f, 0.84f)
        val Weekend = Pose(50f, 10f, -0.54f, 0.90f)
        val Replay = Pose(52f, -10f, -0.58f, 0.88f)
    }
}

/** A car on the circuit. [at] is a fraction of the outline, already mapped through the round's lap line. */
class StageCar(val at: Float, val forward: Boolean, val color: Color, val big: Boolean = false)

/** Slow to fast. Used for the speed trace and for the road itself, so each explains the other. */
fun speedColor(kmh: Float): Color =
    if (kmh < 205f) lerp(Color(0xFF6A5BFF), Color(0xFF22C8B4), ((kmh - 90f) / 115f).coerceIn(0f, 1f))
    else lerp(Color(0xFF22C8B4), Color(0xFFFFE14A), ((kmh - 205f) / 105f).coerceIn(0f, 1f))

/** Fills [out] with circuit [a] blended towards [b] by [f]. Both have the same number of points. */
fun blend(a: Circuit, b: Circuit, f: Float, out: FloatArray) {
    for (i in out.indices) out[i] = a.pts[i] + (b.pts[i] - a.pts[i]) * f
}

/** Adds the smooth curve from point [i] to the next one: Catmull-Rom written as a cubic. */
private fun Path.piece(pts: FloatArray, i: Int, side: Float, left: Float, top: Float, move: Boolean) {
    val n = pts.size / 2
    fun x(k: Int) = left + pts[((k % n + n) % n) * 2] * side
    fun y(k: Int) = top + pts[((k % n + n) % n) * 2 + 1] * side
    if (move) moveTo(x(i), y(i))
    cubicTo(
        x(i) + (x(i + 1) - x(i - 1)) / 6, y(i) + (y(i + 1) - y(i - 1)) / 6,
        x(i + 1) - (x(i + 2) - x(i)) / 6, y(i + 1) - (y(i + 2) - y(i)) / 6,
        x(i + 1), y(i + 1),
    )
}

/**
 * The one circuit every screen shares: road, white lines, kerbs at the corners and the chequered line.
 * Everything that changes per frame is read inside the draw or layer phase, through the lambdas, so a
 * swipe or a replay never recomposes this.
 */
@Composable
fun CircuitStage(
    modifier: Modifier,
    shape: (FloatArray) -> Unit,
    pose: () -> Pose,
    alpha: () -> Float,
    edge: () -> Color,
    cars: () -> List<StageCar> = { emptyList() },
    marker: () -> Float? = { null },
    startLine: () -> Float? = { null },
    heat: () -> Pair<SpeedTrace, Float>? = { null },
    drawn: () -> Float = { 1f },
) {
    val pts = remember { FloatArray(256) }
    val path = remember { Path() }
    val kerbs = remember { Path() }
    val part = remember { Path() }
    val measure = remember { PathMeasure() }
    Canvas(
        modifier.graphicsLayer {
            val p = pose()
            rotationX = p.tilt
            rotationZ = p.turn
            translationY = p.lift * size.height
            scaleX = p.scale; scaleY = p.scale
            cameraDistance = 14f * density
            this.alpha = alpha()
        },
    ) {
        if (alpha() <= 0f) return@Canvas
        shape(pts)
        val n = pts.size / 2
        val pad = size.minDimension * 0.08f
        val side = min(size.width, size.height) - pad * 2
        val left = (size.width - side) / 2
        val top = (size.height - side) / 2
        path.reset()
        for (i in 0 until n) path.piece(pts, i, side, left, top, i == 0)
        path.close()
        val w = side * 0.068f                      // white line to white line
        val road = w * 0.77f
        measure.setPath(path, false)
        val len = measure.length
        val shown = drawn()
        val line = if (shown >= 1f) path else part.apply { reset(); measure.getSegment(0f, len * shown, this, true) }
        fun stroke(width: Float) = Stroke(width, cap = if (shown >= 1f) StrokeCap.Round else StrokeCap.Butt, join = StrokeJoin.Round)

        translate(w * 0.28f, w * 0.44f) { drawPath(line, edge(), style = stroke(w)) }
        if (shown >= 1f) {
            val bend = Circuits.bend(pts)
            kerbs.reset()
            for (i in 0 until n) if (bend[i] > 0.42f || bend[(i + 1) % n] > 0.42f) kerbs.piece(pts, i, side, left, top, true)
            val block = w * 0.27f
            drawPath(kerbs, Color.White, style = Stroke(w * 1.27f))
            drawPath(kerbs, Ink.kerb, style = Stroke(w * 1.27f, pathEffect = PathEffect.dashPathEffect(floatArrayOf(block, block))))
        }
        drawPath(line, Color.White, style = stroke(w))
        drawPath(line, Ink.road, style = stroke(road))
        if (shown < 1f) return@Canvas

        heat()?.let { (trace, a) ->
            if (a > 0f) for (i in 0 until n) {
                part.reset()
                part.piece(pts, i, side, left, top, true)
                val lap = trace.line.lapAt((i + 0.5f) / n)
                val v = trace.kmh[(lap * trace.kmh.size).toInt().coerceIn(0, trace.kmh.lastIndex)]
                drawPath(part, speedColor(v).copy(alpha = a), style = Stroke(road))
            }
        }

        fun point(f: Float) = measure.getPosition(len * (((f % 1f) + 1f) % 1f))
        fun heading(f: Float, forward: Boolean): Float {
            val a = point(f - 0.002f); val b = point(f + 0.002f)
            val deg = atan2(b.y - a.y, b.x - a.x) * 180f / PI.toFloat() + 90f
            return if (forward) deg else deg + 180f
        }

        startLine()?.let { f ->
            val at = point(f); val turn = heading(f, true); val q = road / 4
            withTransform({ translate(at.x, at.y); rotate(turn, Offset.Zero) }) {
                for (c in 0..3) for (r in 0..1)
                    drawRect(if ((c + r) % 2 == 0) Ink.ink else Color.White, Offset(-road / 2 + c * q, (r - 1) * q), Size(q, q))
            }
        }
        for (c in cars()) miniCar(point(c.at), heading(c.at, c.forward), if (c.big) road * 2.6f else road * 1.9f, c.color)
        marker()?.let { f ->
            val at = point(f)
            drawCircle(Color.White, w * 0.68f, at)
            drawCircle(Ink.ink, w * 0.46f, at)
        }
    }
}
