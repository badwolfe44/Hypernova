package com.hypernova.launcher.notification

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import com.hypernova.launcher.R
import com.hypernova.launcher.SettingsActivity

// "Previewing changes": stays while Preview mode is on, so the way to keep
// or restore is at hand from the home screen being looked at. Quiet, but
// once a day while it runs it comes back as a reminder that alerts. Tapping
// it opens Settings asking whether to keep the changes or restore.
object ChangePreviewNotification {

    private const val CHANNEL_ID = "change_preview"
    private const val REMINDER_CHANNEL_ID = "change_preview_reminder"
    private const val NOTIFICATION_ID = 0x7E

    // Nothing when Hypernova may not post notifications: the card at the
    // top of Settings still says a preview is running.
    fun post(context: Context, startedAt: Long, reminder: Boolean = false) {
        val manager = context.getSystemService(NotificationManager::class.java)
            ?.takeIf { it.areNotificationsEnabled() } ?: return
        val channel = if (reminder) REMINDER_CHANNEL_ID else CHANNEL_ID
        manager.createNotificationChannel(
            if (reminder) {
                NotificationChannel(channel, context.getString(R.string.preview_reminder_channel), NotificationManager.IMPORTANCE_DEFAULT)
            } else {
                NotificationChannel(channel, context.getString(R.string.preview_channel), NotificationManager.IMPORTANCE_LOW)
            }
        )
        val open = PendingIntent.getActivity(
            context,
            NOTIFICATION_ID,
            Intent(context, SettingsActivity::class.java)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
                .putExtra(SettingsActivity.EXTRA_END_PREVIEW, true),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
        val since = java.text.DateFormat.getDateTimeInstance(java.text.DateFormat.MEDIUM, java.text.DateFormat.SHORT)
            .format(java.util.Date(startedAt))
        val notification = Notification.Builder(context, channel)
            .setSmallIcon(R.drawable.ic_menu_notification)
            .setContentTitle(context.getString(if (reminder) R.string.preview_reminder_title else R.string.preview_notification_title))
            .setContentText(
                if (reminder) context.getString(R.string.preview_reminder_text, since)
                else context.getString(R.string.preview_notification_text)
            )
            .setContentIntent(open)
            .setWhen(startedAt)
            .setShowWhen(true)
            .setOngoing(true)
            .build()
        manager.notify(NOTIFICATION_ID, notification)
    }

    fun cancel(context: Context) {
        context.getSystemService(NotificationManager::class.java)?.cancel(NOTIFICATION_ID)
    }
}
