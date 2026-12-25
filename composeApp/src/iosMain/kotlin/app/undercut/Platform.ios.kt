@file:OptIn(ExperimentalForeignApi::class, ExperimentalNativeApi::class)

package app.undercut

import androidx.compose.runtime.Composable
import app.undercut.data.Reminder
import kotlinx.cinterop.ExperimentalForeignApi
import platform.Foundation.NSApplicationSupportDirectory
import platform.Foundation.NSFileManager
import platform.Foundation.NSSearchPathForDirectoriesInDomains
import platform.Foundation.NSString
import platform.Foundation.NSUTF8StringEncoding
import platform.Foundation.NSUserDomainMask
import platform.Foundation.stringWithContentsOfFile
import platform.Foundation.writeToFile
import platform.UIKit.UIAccessibilityIsReduceMotionEnabled
import platform.UserNotifications.UNAuthorizationOptionAlert
import platform.UserNotifications.UNAuthorizationOptionSound
import platform.UserNotifications.UNMutableNotificationContent
import platform.UserNotifications.UNNotificationRequest
import platform.UserNotifications.UNNotificationSound
import platform.UserNotifications.UNTimeIntervalNotificationTrigger
import platform.UserNotifications.UNUserNotificationCenter
import platform.darwin.dispatch_async
import platform.darwin.dispatch_get_main_queue
import kotlin.experimental.ExperimentalNativeApi
import kotlin.native.Platform
import kotlin.time.Clock

@Composable
actual fun systemReduceMotion(): Boolean = UIAccessibilityIsReduceMotionEnabled()

@Composable
actual fun OnBack(enabled: Boolean, action: () -> Unit) {}

actual fun platformStore(): Store = object : Store {
    private val dir = (NSSearchPathForDirectoriesInDomains(NSApplicationSupportDirectory, NSUserDomainMask, true).first() as String) + "/undercut"
    init { NSFileManager.defaultManager.createDirectoryAtPath(dir, true, null, null) }

    override fun read(name: String): String? = NSString.stringWithContentsOfFile("$dir/$name", NSUTF8StringEncoding, null)

    @Suppress("CAST_NEVER_SUCCEEDS")
    override fun write(name: String, text: String) {
        (text as NSString).writeToFile("$dir/$name", true, NSUTF8StringEncoding, null)
    }
}

actual val debugBuild = Platform.isDebugBinary

actual val remindersSupported = true

actual fun scheduleReminder(id: String, reminder: Reminder) {
    val wait = (reminder.at - Clock.System.now().toEpochMilliseconds()) / 1000.0
    if (wait < 1) return
    val content = UNMutableNotificationContent().apply {
        setTitle(reminder.title)
        setBody(reminder.text)
        setSound(UNNotificationSound.defaultSound())
    }
    val trigger = UNTimeIntervalNotificationTrigger.triggerWithTimeInterval(wait, false)
    UNUserNotificationCenter.currentNotificationCenter()
        .addNotificationRequest(UNNotificationRequest.requestWithIdentifier(id, content, trigger), null)
}

actual fun cancelReminder(id: String) {
    UNUserNotificationCenter.currentNotificationCenter().removePendingNotificationRequestsWithIdentifiers(listOf(id))
}

@Composable
actual fun rememberReminderPermission(): ((Boolean) -> Unit) -> Unit = { done ->
    UNUserNotificationCenter.currentNotificationCenter()
        .requestAuthorizationWithOptions(UNAuthorizationOptionAlert or UNAuthorizationOptionSound) { ok, _ ->
            dispatch_async(dispatch_get_main_queue()) { done(ok) }
        }
}
