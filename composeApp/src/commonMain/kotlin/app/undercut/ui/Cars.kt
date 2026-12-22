package app.undercut.ui

import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.vector.PathParser

/**
 * An open-wheel racing car from above, drawn for this app: no real chassis, livery or sponsor.
 * Both versions live in a 100 × 260 box with the nose at the top.
 */
object CarArt {
    private fun svg(d: String): Path = PathParser().parsePathString(d).toPath()

    private val miniWheels = svg("M-6 34h30v56h-30zM76 34h30v56h-30zM-10 176h34v62h-34zM76 176h34v62h-34z")
    private val miniBody = svg("M0 0h100v26h-100zM10 236h80v26h-80zM38 6h24l6 98 20 20-6 60-20 60h-24l-20-60-6-60 20-20z")
    private val miniSeat = svg("M36 112h28v44h-28z")

    private val arms = svg("M30 60L14 56M30 72L14 72M70 60L86 56M70 72L86 72M34 196L14 200M34 208L14 214M66 196L86 200M66 208L86 214")
    private val floor = svg("M16 122Q50 108 84 122L86 206H14Z")
    private val glints = svg("M4 48h3v28h-3zM93 48h3v28h-3zM3 191h3v32h-3zM94 191h3v32h-3z")
    private val frontWing = svg("M4 20Q50 4 96 20V34Q50 18 4 34Z")
    private val frontFlap = svg("M4 27Q50 11 96 27V34Q50 18 4 34ZM2 14h5v26h-5zM93 14h5v26h-5z")
    private val body = svg("M44 12Q50 4 56 12L61 92Q63 110 72 116Q86 122 84 144L76 184Q66 204 60 232H40Q34 204 24 184L16 144Q14 122 28 116Q37 110 39 92Z")
    private val shade = svg("M50 6Q54 7 56 12L61 92Q63 110 72 116Q86 122 84 144L76 184Q66 204 60 232H50Z")
    private val shine = svg("M46 14L41 88h4L49 12Z")
    private val seat = svg("M22 128q8 -8 13 -5l-3 14l-9 6zM78 128q-8 -8 -13 -5l3 14l9 6zM39 116Q50 94 61 116L60 146Q50 154 40 146Z")
    private val visor = svg("M41.5 128Q50 117 58.5 128l-3 3h-11z")
    private val halo = svg("M38 138Q36 108 50 106Q64 108 62 138M50 106V92")
    private val spine = svg("M45 150h10l-3 72h-4z")
    private val rearWing = svg("M16 232h68v10h-68zM13 226h5v30h-5zM82 226h5v30h-5z")
    private val rearFlap = svg("M16 242h68v9h-68z")

    /** The small car, [length] long, centred on [at], with its nose pointing [heading] degrees clockwise from up. */
    fun DrawScope.miniCar(at: Offset, heading: Float, length: Float, color: Color) {
        val k = length / 260f
        withTransform({
            translate(at.x, at.y)
            rotate(heading, Offset.Zero)
            scale(k, k, Offset.Zero)
            translate(-50f, -130f)
        }) {
            drawPath(miniWheels, Color(0xFF0E0C12))
            drawPath(miniBody, color)
            drawPath(miniSeat, Color(0xFF0E0C12))
        }
    }

    /** The big car, filling the width of the canvas. */
    fun DrawScope.bigCar(color: Color) {
        val k = size.width / 100f
        withTransform({ scale(k, k, Offset.Zero) }) {
            drawPath(arms, Ink.ink, style = Stroke(3.5f))
            drawPath(floor, Ink.ink)
            for (x in listOf(0f, 80f)) drawRoundRect(Ink.ink, Offset(x, 42f), Size(20f, 40f), CornerRadius(6f))
            for (x in listOf(-2f, 77f)) drawRoundRect(Ink.ink, Offset(x, 184f), Size(25f, 46f), CornerRadius(7f))
            drawPath(glints, Ink.faint)
            drawPath(frontWing, color)
            drawPath(frontFlap, Ink.ink)
            drawPath(body, color)
            drawPath(shade, Ink.ink.copy(alpha = 0.16f))
            drawPath(shine, Color.White.copy(alpha = 0.55f))
            drawPath(seat, Ink.ink)
            drawCircle(Color.White, 9.5f, Offset(50f, 132f))
            drawPath(visor, Color(0xFF3D3FC4))
            drawPath(halo, Color(0xFF3B3644), style = Stroke(4.5f, cap = StrokeCap.Round))
            drawPath(spine, Ink.ink)
            drawPath(rearWing, Ink.ink)
            drawPath(rearFlap, color)
        }
    }
}
