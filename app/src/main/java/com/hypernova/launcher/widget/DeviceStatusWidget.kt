package com.hypernova.launcher.widget

import android.app.ActivityManager
import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.os.BatteryManager
import android.os.Environment
import android.os.StatFs
import android.provider.Settings
import android.text.format.Formatter
import android.widget.RemoteViews
import com.hypernova.launcher.R
import com.hypernova.launcher.runLogged

// Device status: a home screen widget of the launcher's own showing the
// battery, the phone's storage and its memory, each as a figure and a bar.
// It reads what any app may read, with no permission: BatteryManager,
// StatFs on the data partition, ActivityManager's memory info. Nothing
// leaves the phone. Android asks for an update every half hour; the
// launcher also refreshes it as the home screen comes up and, while it is
// up, as the battery changes (LauncherActivity). A tap on the battery or
// storage line opens that page of the phone's settings.
class DeviceStatusWidget : AppWidgetProvider() {

    override fun onUpdate(context: Context, manager: AppWidgetManager, ids: IntArray) {
        render(context, manager, ids)
    }

    data class Status(
        val batteryPercent: Int,
        val charging: Boolean,
        val storageUsed: Long,
        val storageTotal: Long,
        val memoryUsed: Long,
        val memoryTotal: Long
    )

    companion object {
        private const val PERCENT = 100
        private const val REQUEST_BATTERY = 1
        private const val REQUEST_STORAGE = 2

        // Redraws every placed copy, if there are any.
        fun refresh(context: Context) {
            runLogged("refresh device status") {
                val manager = AppWidgetManager.getInstance(context) ?: return@runLogged
                val ids = manager.getAppWidgetIds(ComponentName(context, DeviceStatusWidget::class.java))
                if (ids.isNotEmpty()) render(context, manager, ids)
            }
        }

        private fun render(context: Context, manager: AppWidgetManager, ids: IntArray) {
            val status = read(context)
            val views = RemoteViews(context.packageName, R.layout.widget_device_status)
            val battery = context.getString(R.string.status_percent, status.batteryPercent)
            views.setTextViewText(
                R.id.statusBatteryValue,
                if (status.charging) context.getString(R.string.status_charging, battery) else battery
            )
            views.setProgressBar(R.id.statusBatteryBar, PERCENT, status.batteryPercent, false)
            views.setTextViewText(R.id.statusStorageValue, usage(context, status.storageUsed, status.storageTotal))
            views.setProgressBar(R.id.statusStorageBar, PERCENT, percent(status.storageUsed, status.storageTotal), false)
            views.setTextViewText(R.id.statusMemoryValue, usage(context, status.memoryUsed, status.memoryTotal))
            views.setProgressBar(R.id.statusMemoryBar, PERCENT, percent(status.memoryUsed, status.memoryTotal), false)
            views.setOnClickPendingIntent(
                R.id.statusBatteryRow, settingsIntent(context, Intent.ACTION_POWER_USAGE_SUMMARY, REQUEST_BATTERY)
            )
            views.setOnClickPendingIntent(
                R.id.statusStorageRow,
                settingsIntent(context, Settings.ACTION_INTERNAL_STORAGE_SETTINGS, REQUEST_STORAGE)
            )
            manager.updateAppWidget(ids, views)
        }

        fun read(context: Context): Status {
            // The battery's last announcement (a sticky broadcast, read with no
            // receiver), so the widget says what the status bar says.
            val battery = context.applicationContext.registerReceiver(
                null, android.content.IntentFilter(Intent.ACTION_BATTERY_CHANGED)
            )
            val level = battery?.getIntExtra(BatteryManager.EXTRA_LEVEL, -1) ?: -1
            val scale = battery?.getIntExtra(BatteryManager.EXTRA_SCALE, -1) ?: -1
            val percent = if (level < 0 || scale <= 0) 0 else (level * PERCENT / scale).coerceIn(0, PERCENT)
            // Charging, or full and still plugged in.
            val status = battery?.getIntExtra(BatteryManager.EXTRA_STATUS, -1) ?: -1
            val plugged = (battery?.getIntExtra(BatteryManager.EXTRA_PLUGGED, 0) ?: 0) != 0
            val charging = status == BatteryManager.BATTERY_STATUS_CHARGING ||
                (status == BatteryManager.BATTERY_STATUS_FULL && plugged)
            val stat = StatFs(Environment.getDataDirectory().path)
            val storageTotal = stat.totalBytes
            val memory = ActivityManager.MemoryInfo()
            context.getSystemService(ActivityManager::class.java)?.getMemoryInfo(memory)
            return Status(
                batteryPercent = percent,
                charging = charging,
                storageUsed = storageTotal - stat.availableBytes,
                storageTotal = storageTotal,
                memoryUsed = memory.totalMem - memory.availMem,
                memoryTotal = memory.totalMem
            )
        }

        fun percent(used: Long, total: Long): Int =
            if (total <= 0L) 0 else (used * PERCENT / total).toInt().coerceIn(0, PERCENT)

        private fun usage(context: Context, used: Long, total: Long): String = context.getString(
            R.string.status_usage,
            Formatter.formatShortFileSize(context, used),
            Formatter.formatShortFileSize(context, total)
        )

        private fun settingsIntent(context: Context, action: String, request: Int): PendingIntent =
            PendingIntent.getActivity(
                context, request, Intent(action).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
                PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
            )
    }
}
