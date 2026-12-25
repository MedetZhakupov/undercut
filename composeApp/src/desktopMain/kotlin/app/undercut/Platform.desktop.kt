package app.undercut

import androidx.compose.runtime.Composable
import app.undercut.data.Reminder
import java.io.File

@Composable
actual fun systemReduceMotion(): Boolean = System.getenv("UNDERCUT_REDUCE_MOTION") == "1"

@Composable
actual fun OnBack(enabled: Boolean, action: () -> Unit) {}

actual fun platformStore(): Store = object : Store {
    private val dir = File(System.getProperty("user.home"), ".undercut").apply { mkdirs() }
    override fun read(name: String) = File(dir, name).takeIf { it.exists() }?.let { runCatching { it.readText() }.getOrNull() }
    override fun write(name: String, text: String) { runCatching { File(dir, name).writeText(text) } }
}

actual val debugBuild = false

actual val remindersSupported = false
actual fun scheduleReminder(id: String, reminder: Reminder) {}
actual fun cancelReminder(id: String) {}

@Composable
actual fun rememberReminderPermission(): ((Boolean) -> Unit) -> Unit = { it(false) }
