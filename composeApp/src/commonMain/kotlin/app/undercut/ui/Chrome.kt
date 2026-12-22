package app.undercut.ui

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.undercut.Load
import app.undercut.Tab
import app.undercut.data.Season
import kotlinx.coroutines.delay

@Composable
fun TabBar(tab: Tab, hidden: Boolean, light: Boolean, onSelect: (Tab, Offset) -> Unit) {
    val still = LocalReduceMotion.current
    val y by animateFloatAsState(if (hidden) 1f else 0f, tween(if (still) 0 else 500))
    val i by animateFloatAsState(tab.ordinal.toFloat(), if (still) tween(0) else spring(0.7f, 400f))
    val bg by animateColorAsState(if (light) Color.White else Ink.ink, tween(400))
    val fg by animateColorAsState(if (light) Ink.ink else Color.White, tween(400))
    val hi by animateColorAsState(if (light) Color(0xFFE2DEE8) else Color(0xFF45404F), tween(400))
    Box(Modifier.fillMaxSize(), Alignment.BottomCenter) {
        BoxWithConstraints(
            Modifier.windowInsetsPadding(WindowInsets.navigationBars).padding(start = 20.dp, end = 20.dp, bottom = 18.dp)
                .fillMaxWidth().height(62.dp)
                .graphicsLayer { translationY = y * 120.dp.toPx() }
                .background(bg, RoundedCornerShape(20.dp)).padding(5.dp),
        ) {
            val w = maxWidth / 3
            Box(Modifier.offset(x = w * i).size(w, 52.dp).background(hi, RoundedCornerShape(15.dp)))
            Row(Modifier.fillMaxSize()) {
                Tab.entries.forEach { t ->
                    Press(
                        Modifier.weight(1f).fillMaxHeight().semantics { selected = t == tab },
                        onClick = { onSelect(t, it) },
                    ) { T(t.name, Type.Label, fg, size = 15.sp) }
                }
            }
        }
    }
}

/**
 * The loading state is a start sequence: five lights come on while the season loads and go out
 * together once it's ready. If loading fails they stay on and the screen says what to do.
 */
@Composable
fun LaunchLights(season: Load<Season>, onRetry: () -> Unit, onOut: () -> Unit) {
    val still = LocalReduceMotion.current
    var lit by remember { mutableIntStateOf(0) }
    var gone by remember { mutableStateOf(false) }
    val clip = remember { Animatable(0f) }
    var sequenced by remember { mutableStateOf(false) }
    val ready by rememberUpdatedState(season is Load.Ready)
    LaunchedEffect(Unit) {
        // With a saved season the lights run fast; otherwise they pace the download.
        for (k in 1..5) { lit = k; delay(if (still) 0 else if (ready) 90 else 230) }
        sequenced = true
    }
    LaunchedEffect(season is Load.Ready && sequenced) {
        if (season is Load.Ready && sequenced && !gone) {
            delay(if (still) 0 else 260)
            lit = 0
            delay(if (still) 0 else 160)
            onOut()
            if (still) clip.snapTo(1f) else clip.animateTo(1f, tween(600, easing = androidx.compose.animation.core.CubicBezierEasing(0.7f, 0f, 0.2f, 1f)))
            gone = true
        }
    }
    if (gone) return
    Box(
        Modifier.fillMaxSize()
            .graphicsLayer { translationY = -clip.value * size.height }
            .background(Ink.ink)
            .then(if (season is Load.Failed) Modifier else Modifier.clearAndSetSemantics { contentDescription = "Loading the season" }),
        contentAlignment = Alignment.Center,
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                for (k in 1..5) {
                    val on = k <= lit
                    val glow by animateFloatAsState(if (on) 1f else 0f, tween(if (on) 90 else 140))
                    // A gantry of twin lamps: the top one stays dark, the bottom one comes on.
                    Canvas(Modifier.size(56.dp, 104.dp)) {
                        val r = 19.dp.toPx(); val c = size.width / 2
                        drawRoundRect(Color(0xFF2C2832), cornerRadius = CornerRadius(12.dp.toPx()))
                        drawCircle(Color(0xFF3B3644), r, Offset(c, size.height * 0.27f))
                        val at = Offset(c, size.height * 0.73f)
                        drawCircle(Color(0xFF3B3644), r, at)
                        if (glow > 0f) {
                            drawCircle(Brush.radialGradient(listOf(Color(0x88FF3B2F), Color(0x00FF3B2F)), at, r * 1.9f), r * 1.9f, at, alpha = glow)
                            drawCircle(Color(0xFFFF3B2F), r, at, alpha = glow)
                        }
                    }
                }
            }
            if (season is Load.Failed) {
                T(season.message, Type.Body, Color.White, Modifier.padding(top = 36.dp, start = 32.dp, end = 32.dp))
                Pill("Try again", Color.White, Ink.ink, Modifier.padding(top = 20.dp).width(160.dp), height = 48.dp) { onRetry() }
            }
        }
    }
}
