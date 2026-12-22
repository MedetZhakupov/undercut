package app.undercut.ui

import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorProducer
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import app.undercut.res.Res
import app.undercut.res.archivo
import app.undercut.res.archivo_italic
import org.jetbrains.compose.resources.Font

object Ink {
    val ink = Color(0xFF17141F)
    val asphalt = Color(0xFF201D24)
    val pitWall = Color(0xFF2C2832)
    val pitWallHi = Color(0xFF433D4C)
    val quiet = Color(0xFF5F5A69)
    val quietOnDark = Color(0xFFCFCAD6)
    val road = Color(0xFF37323F)
    val faint = Color(0xFF5A5463)
    val kerb = Color(0xFFE8362B)

    // The colours every timing screen uses for a best, a personal best and a slower time.
    val best = Color(0xFFC08BFF)
    val personal = Color(0xFF3FDD86)
    val slower = Color(0xFFFFD84A)
}

/** Text that sits on a colour: ink on light fields, white on dark ones. */
fun Color.onColor() = if (luminance() > 0.42f) Ink.ink else Color.White

/** Archivo, variable from weight 100 to 900 and width 62 to 125 %. Big type leans forward, reading type stands up. */
@Composable
fun archivo(weight: Int, width: Float, lean: Boolean): FontFamily = FontFamily(
    Font(
        if (lean) Res.font.archivo_italic else Res.font.archivo, FontWeight(weight),
        if (lean) FontStyle.Italic else FontStyle.Normal,
        FontVariation.Settings(FontVariation.weight(weight), FontVariation.width(width)),
    ),
)

enum class Type(val size: TextUnit, val line: TextUnit, val weight: Int, val width: Float, val track: TextUnit = 0.sp, val lean: Boolean = false) {
    Display(108.sp, 89.sp, 800, 62f, (-0.02).em, true),
    Headline(56.sp, 49.sp, 800, 62f, (-0.01).em, true),
    Figure(34.sp, 34.sp, 800, 75f, lean = true),
    Label(17.sp, 22.sp, 700, 100f),
    Body(16.sp, 21.sp, 500, 100f),
    Data(14.sp, 18.sp, 600, 88f),
    Caption(14.sp, 18.sp, 500, 100f),
    Wordmark(19.sp, 25.sp, 800, 125f, (-0.03).em, true),
}

val LocalReduceMotion = compositionLocalOf { false }

@Composable
fun T(
    text: String,
    type: Type,
    color: Color,
    modifier: Modifier = Modifier,
    size: TextUnit = type.size,
    maxLines: Int = Int.MAX_VALUE,
    align: TextAlign = TextAlign.Start,
) = BasicText(
    text, modifier,
    style = TextStyle(
        fontFamily = archivo(type.weight, type.width, type.lean), fontSize = size, textAlign = align,
        fontStyle = if (type.lean) FontStyle.Italic else FontStyle.Normal,
        fontWeight = FontWeight(type.weight),
        lineHeight = if (size == type.size) type.line else size * 0.86f,
        letterSpacing = type.track, fontFeatureSettings = "tnum",
    ),
    color = ColorProducer { color },
    maxLines = maxLines, overflow = TextOverflow.Ellipsis,
)
