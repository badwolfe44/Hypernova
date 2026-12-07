package com.hypernova.launcher.notification

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import com.hypernova.launcher.R
import com.hypernova.launcher.SettingsActivity
import com.hypernova.launcher.data.AvailableUpdate

// "A new version is out": posted once per release by the daily update
// check (Settings > About > Check for updates). Tapping it opens About on
// the Update row, where the notes and the install are.
object UpdateNotification {

    private const val CHANNEL_ID = "updates"
    private const val NOTIFICATION_ID = 0x5C

    // False when Hypernova may not post notifications (the permission, or
    // the user switched them off); About still shows the update.
    fun post(context: Context, update: AvailableUpdate): Boolean {
        val manager = context.getSystemService(NotificationManager::class.java)
            ?.takeIf { it.areNotificationsEnabled() } ?: return false
        manager.createNotificationChannel(
            NotificationChannel(
                CHANNEL_ID,
                context.getString(R.string.update_channel),
                NotificationManager.IMPORTANCE_DEFAULT
            )
        )
        val open = PendingIntent.getActivity(
            context,
            NOTIFICATION_ID,
            Intent(context, SettingsActivity::class.java)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
                .putExtra(SettingsActivity.EXTRA_SECTION_TITLE_RES, R.string.about)
                .putExtra(SettingsActivity.EXTRA_HIGHLIGHT_TITLE_RES, R.string.update_status),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
        val notification = Notification.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_menu_notification)
            .setContentTitle(context.getString(R.string.update_notification_title, update.version))
            .setContentText(context.getString(R.string.update_notification_text))
            .setContentIntent(open)
            .setAutoCancel(true)
            .build()
        manager.notify(NOTIFICATION_ID, notification)
        return true
    }

    fun cancel(context: Context) {
        context.getSystemService(NotificationManager::class.java)?.cancel(NOTIFICATION_ID)
    }
}
