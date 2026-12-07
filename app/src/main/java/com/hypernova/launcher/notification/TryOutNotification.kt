package com.hypernova.launcher.notification

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import com.hypernova.launcher.R
import com.hypernova.launcher.SettingsActivity

// "Trying out settings": stays while Try-out mode is on (Settings > Modes),
// so the way back is at hand from the home screen being looked at. Tapping
// it opens Settings asking whether to keep the changes or go back.
object TryOutNotification {

    private const val CHANNEL_ID = "try_out"
    private const val NOTIFICATION_ID = 0x7E

    // Nothing when Hypernova may not post notifications: the card at the
    // top of Settings still says the mode is on.
    fun post(context: Context, startedAt: Long) {
        val manager = context.getSystemService(NotificationManager::class.java)
            ?.takeIf { it.areNotificationsEnabled() } ?: return
        manager.createNotificationChannel(
            NotificationChannel(CHANNEL_ID, context.getString(R.string.try_out_channel), NotificationManager.IMPORTANCE_LOW)
        )
        val open = PendingIntent.getActivity(
            context,
            NOTIFICATION_ID,
            Intent(context, SettingsActivity::class.java)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
                .putExtra(SettingsActivity.EXTRA_END_TRY_OUT, true),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
        val notification = Notification.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_menu_notification)
            .setContentTitle(context.getString(R.string.try_out_notification_title))
            .setContentText(context.getString(R.string.try_out_notification_text))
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
