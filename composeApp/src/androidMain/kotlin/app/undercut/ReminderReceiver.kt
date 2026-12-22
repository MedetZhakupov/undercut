package app.undercut

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import app.undercut.data.Prefs

/** Shows a session reminder, and puts reminders back after the phone restarts. */
class ReminderReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        AndroidApp.context = context.applicationContext
        if (intent.action == Intent.ACTION_BOOT_COMPLETED) {
            Prefs.load(platformStore()).reminders.forEach { (id, r) -> scheduleReminder(id, r) }
            return
        }
        val id = intent.getStringExtra("id") ?: return
        val manager = context.getSystemService(NotificationManager::class.java)
        manager.createNotificationChannel(NotificationChannel("sessions", "Session reminders", NotificationManager.IMPORTANCE_DEFAULT))
        val open = PendingIntent.getActivity(
            context, 0, Intent(context, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP), PendingIntent.FLAG_IMMUTABLE,
        )
        manager.notify(
            id.hashCode(),
            Notification.Builder(context, "sessions").setSmallIcon(R.drawable.ic_reminder)
                .setContentTitle(intent.getStringExtra("title")).setContentText(intent.getStringExtra("text"))
                .setContentIntent(open).setAutoCancel(true).build(),
        )
    }
}
