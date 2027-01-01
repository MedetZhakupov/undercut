package app.undercut

import androidx.compose.runtime.Composable
import app.undercut.data.Reminder

/** True when the person has asked their device for less motion. */
@Composable
expect fun systemReduceMotion(): Boolean

/** Runs [action] for the system back button or gesture, where the platform has one. */
@Composable
expect fun OnBack(enabled: Boolean, action: () -> Unit)

/** True in builds made for development, never in one from a store or TestFlight. */
expect val debugBuild: Boolean

expect val remindersSupported: Boolean

/** Shows [reminder] at its time, replacing any earlier one with the same [id]. */
expect fun scheduleReminder(id: String, reminder: Reminder)

expect fun cancelReminder(id: String)

/** Returns a function that asks for permission to notify if it's still needed, then reports the answer. */
@Composable
expect fun rememberReminderPermission(): ((Boolean) -> Unit) -> Unit
