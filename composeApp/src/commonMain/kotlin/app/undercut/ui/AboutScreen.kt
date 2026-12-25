package app.undercut.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.undercut.AppInfo
import app.undercut.Arrive
import app.undercut.OnBack
import app.undercut.data.Reminder
import app.undercut.debugBuild
import app.undercut.rememberReminderPermission
import app.undercut.remindersSupported
import app.undercut.res.Res
import app.undercut.scheduleReminder
import kotlin.time.Clock
import kotlin.time.Duration.Companion.seconds

/** What the app is, whose data it shows, what it does with yours, and the licences it has to carry. */
@Composable
fun AboutScreen(open: Boolean, onClose: () -> Unit) {
    val still = LocalReduceMotion.current
    var licences by remember { mutableStateOf(false) }
    LaunchedEffect(open) { if (open) licences = false }
    val back = { if (licences) licences = false else onClose() }
    OnBack(open, back)
    AnimatedVisibility(
        open,
        enter = fadeIn(tween(250)) + slideInVertically(tween(if (still) 0 else 450, easing = Arrive)) { it / 12 },
        exit = fadeOut(tween(180)),
    ) {
        Column(Modifier.fillMaxSize().background(Ink.asphalt).windowInsetsPadding(WindowInsets.statusBars)) {
            Row(Modifier.fillMaxWidth().height(56.dp).padding(horizontal = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                Press(Modifier.size(48.dp), label = if (licences) "Back to About" else "Close About", onClick = { back() }) { Chevron(true, Color.White) }
                T(if (licences) "Licences" else "About", Type.Label, Color.White, Modifier.padding(start = 4.dp))
            }
            if (licences) Licences() else About { licences = true }
        }
    }
}

@Composable
private fun Page(content: @Composable ColumnScope.() -> Unit) = Column(
    Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 20.dp)
        .windowInsetsPadding(WindowInsets.navigationBars).padding(bottom = 40.dp),
    content = content,
)

@Composable
private fun About(onLicences: () -> Unit) = Page {
    T("A fan's app, free and open source", Type.Headline, Color.White, Modifier.padding(top = 8.dp), size = 44.sp)
    Say(
        "Gridline is unofficial. It is not associated in any way with the Formula 1 companies, the FIA, or any team or driver. " +
            "F1, FORMULA 1, GRAND PRIX and related marks are trademarks of Formula One Licensing B.V.",
    )
    To("Source code on GitHub", AppInfo.source)

    Head("Race data")
    Say("Calendar, results and standings come from Jolpica. Laps, tyres, team colours and car speed come from OpenF1. Both are run by volunteers and shared for non-commercial use under CC BY-NC-SA 4.0. Gridline combines and rearranges what they publish.")
    To("Jolpica", "https://github.com/jolpica/jolpica-f1")
    To("OpenF1", "https://openf1.org")
    To("CC BY-NC-SA 4.0", "https://creativecommons.org/licenses/by-nc-sa/4.0/")

    Head("Privacy")
    Say("Gridline has no accounts, ads or tracking, and its makers receive nothing about you.")
    Say("Your settings, followed drivers, reminders and saved race data stay on this device. Deleting the app deletes them.")
    Say("To load races, the app contacts Jolpica and OpenF1 directly. Like any server, they can see your IP address, along with the app's name and version.")
    To("Privacy policy", AppInfo.privacy)

    Head("Licences")
    Say("Circuit outlines are by Tomislav Bacinger. The typeface is Archivo, by The Archivo Project Authors.")
    Item("Read the licences", onLicences)
    if (debugBuild && remindersSupported) TestReminder()
    T("Version ${AppInfo.version}", Type.Caption, Ink.quietOnDark, Modifier.padding(top = 28.dp))
}

/** Development builds only: shows a real reminder without waiting for a race weekend. */
@Composable
private fun TestReminder() {
    val ask = rememberReminderPermission()
    var said by remember { mutableStateOf("Development build only. Lock the phone or stay here: it should appear both ways.") }
    Head("Test a reminder")
    Say(said)
    Item("Send one in 10 seconds") {
        ask { ok ->
            said = if (ok) "On its way. It should appear within 10 seconds." else "Notifications are off for this app. Turn them on in your phone's settings."
            if (ok) scheduleReminder("test", Reminder("Race, Monza", "Starts in 10 minutes", (Clock.System.now() + 10.seconds).toEpochMilliseconds()))
        }
    }
}

@Composable
private fun Head(text: String) = T(text, Type.Figure, Color.White, Modifier.padding(top = 32.dp), size = 26.sp)

@Composable
private fun Say(text: String) = T(text, Type.Body, Ink.quietOnDark, Modifier.padding(top = 10.dp))

@Composable
private fun To(text: String, url: String) {
    val links = LocalUriHandler.current
    // Opening fails only when the device has no browser, and then there is nothing useful to do.
    Item(text) { runCatching { links.openUri(url) } }
}

@Composable
private fun Item(text: String, onClick: () -> Unit) = Column(Modifier.padding(top = 12.dp)) {
    Press(Modifier.fillMaxWidth().height(48.dp), onClick = { onClick() }) {
        Row(Modifier.fillMaxSize(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
            T(text, Type.Label, Color.White)
            Chevron(false, Ink.quietOnDark, Modifier.size(18.dp))
        }
    }
    Box(Modifier.fillMaxWidth().height(1.dp).background(Ink.pitWallHi))
}

@Composable
private fun Licences() {
    var text by remember { mutableStateOf("") }
    LaunchedEffect(Unit) { text = Res.readBytes("files/licences.txt").decodeToString() }
    Page {
        // One paragraph at a time, so no single block of text has to be laid out whole.
        for (p in text.split("\n\n")) if (p.isNotBlank()) {
            val head = p.startsWith("# ")
            T(p.removePrefix("# ").trim(), if (head) Type.Label else Type.Caption, if (head) Color.White else Ink.quietOnDark, Modifier.padding(top = if (head) 28.dp else 10.dp))
        }
    }
}
