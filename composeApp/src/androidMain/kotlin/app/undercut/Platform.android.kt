package app.undercut

import android.Manifest
import android.annotation.SuppressLint
import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.ApplicationInfo
import android.content.pm.PackageManager
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import app.undercut.data.Reminder
import java.io.File

@SuppressLint("StaticFieldLeak") // the application context, which lives as long as the process
object AndroidApp { lateinit var context: Context }

@Composable
actual fun systemReduceMotion(): Boolean {
    val ctx = LocalContext.current
    return remember { Settings.Global.getFloat(ctx.contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f) == 0f }
}

@Composable
actual fun OnBack(enabled: Boolean, action: () -> Unit) = BackHandler(enabled, action)

actual fun platformStore(): Store = object : Store {
    private val dir = File(AndroidApp.context.filesDir, "undercut").apply { mkdirs() }
    override fun read(name: String) = File(dir, name).takeIf { it.exists() }?.let { runCatching { it.readText() }.getOrNull() }
    override fun write(name: String, text: String) {
        runCatching {
            // Write beside the old file and swap, so a crash halfway can't lose it.
            val part = File(dir, "$name.part")
            part.writeText(text)
            part.renameTo(File(dir, name))
        }
    }
}

actual val debugBuild get() = AndroidApp.context.applicationInfo.flags and ApplicationInfo.FLAG_DEBUGGABLE != 0

actual val remindersSupported = true

private fun pending(id: String, reminder: Reminder?): PendingIntent {
    val ctx = AndroidApp.context
    val intent = Intent(ctx, ReminderReceiver::class.java).putExtra("id", id)
        .putExtra("title", reminder?.title).putExtra("text", reminder?.text)
    return PendingIntent.getBroadcast(ctx, id.hashCode(), intent, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
}

actual fun scheduleReminder(id: String, reminder: Reminder) {
    if (reminder.at < System.currentTimeMillis()) return
    // Inexact on purpose: a minute or so either way is fine, and it needs no alarm permission.
    AndroidApp.context.getSystemService(AlarmManager::class.java)
        .setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, reminder.at, pending(id, reminder))
}

actual fun cancelReminder(id: String) {
    AndroidApp.context.getSystemService(AlarmManager::class.java).cancel(pending(id, null))
}

@Composable
actual fun rememberReminderPermission(): ((Boolean) -> Unit) -> Unit {
    val ctx = LocalContext.current
    var waiting by remember { mutableStateOf<((Boolean) -> Unit)?>(null) }
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { ok ->
        waiting?.invoke(ok)
        waiting = null
    }
    return { done ->
        if (Build.VERSION.SDK_INT < 33 || ctx.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED) done(true)
        else { waiting = done; launcher.launch(Manifest.permission.POST_NOTIFICATIONS) }
    }
}
