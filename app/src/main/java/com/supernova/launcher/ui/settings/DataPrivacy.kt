package com.supernova.launcher.ui.settings

import android.content.Context
import android.text.format.Formatter
import androidx.annotation.StringRes
import com.supernova.launcher.R
import com.supernova.launcher.data.LocalData
import com.supernova.launcher.data.LocalDataAmount

// The words for Settings > Data and privacy: each kind of data on the
// phone, what it is for, what clearing it does, and how much is kept.
object DataPrivacy {
    @StringRes
    fun title(kind: LocalData): Int = when (kind) {
        LocalData.LAUNCH_COUNTS -> R.string.data_launch_counts
        LocalData.RECENT_APPS -> R.string.data_recent_apps
        LocalData.RECENT_SEARCHES -> R.string.data_recent_searches
        LocalData.CRASH_LOG -> R.string.crash_log
        LocalData.ICON_CACHE -> R.string.data_icon_cache
        LocalData.ICON_PICKS -> R.string.data_icon_picks
        LocalData.AUTO_BACKUPS -> R.string.auto_backups
        LocalData.SHARED_FILES -> R.string.data_shared_files
        LocalData.APP_LIST -> R.string.data_app_list
        LocalData.RECOVERY_COPIES -> R.string.data_recovery_copies
        LocalData.IMPORT_LEFTOVERS -> R.string.data_import_leftovers
    }

    @StringRes
    fun summary(kind: LocalData): Int = when (kind) {
        LocalData.LAUNCH_COUNTS -> R.string.data_launch_counts_summary
        LocalData.RECENT_APPS -> R.string.data_recent_apps_summary
        LocalData.RECENT_SEARCHES -> R.string.data_recent_searches_summary
        LocalData.CRASH_LOG -> R.string.data_crash_log_summary
        LocalData.ICON_CACHE -> R.string.data_icon_cache_summary
        LocalData.ICON_PICKS -> R.string.data_icon_picks_summary
        LocalData.AUTO_BACKUPS -> R.string.data_auto_backups_summary
        LocalData.SHARED_FILES -> R.string.data_shared_files_summary
        LocalData.APP_LIST -> R.string.data_app_list_summary
        LocalData.RECOVERY_COPIES -> R.string.data_recovery_copies_summary
        LocalData.IMPORT_LEFTOVERS -> R.string.data_import_leftovers_summary
    }

    @StringRes
    fun clearMessage(kind: LocalData): Int = when (kind) {
        LocalData.LAUNCH_COUNTS -> R.string.data_clear_launch_counts_message
        LocalData.RECENT_APPS -> R.string.data_clear_recent_apps_message
        LocalData.RECENT_SEARCHES -> R.string.data_clear_recent_searches_message
        LocalData.CRASH_LOG -> R.string.data_clear_crash_log_message
        LocalData.ICON_CACHE -> R.string.data_clear_icon_cache_message
        LocalData.ICON_PICKS -> R.string.data_clear_icon_picks_message
        LocalData.AUTO_BACKUPS -> R.string.data_clear_auto_backups_message
        LocalData.SHARED_FILES -> R.string.data_clear_shared_files_message
        LocalData.APP_LIST -> R.string.data_clear_app_list_message
        LocalData.RECOVERY_COPIES -> R.string.data_clear_recovery_copies_message
        LocalData.IMPORT_LEFTOVERS -> R.string.data_clear_import_leftovers_message
    }

    // "12 apps", "3 backups · 240 kB", or a size alone for one file or a
    // cache whose file count means nothing to anyone.
    fun amountText(context: Context, kind: LocalData, amount: LocalDataAmount): CharSequence {
        if (amount.isEmpty) return context.getString(R.string.data_nothing_kept)
        val resources = context.resources
        val size = amount.bytes?.let { Formatter.formatShortFileSize(context, it) }
        val counted = when (kind) {
            LocalData.LAUNCH_COUNTS, LocalData.RECENT_APPS ->
                resources.getQuantityString(R.plurals.data_amount_apps, amount.count, amount.count)
            LocalData.RECENT_SEARCHES ->
                resources.getQuantityString(R.plurals.data_amount_searches, amount.count, amount.count)
            LocalData.AUTO_BACKUPS ->
                resources.getQuantityString(R.plurals.data_amount_backups, amount.count, amount.count)
            LocalData.SHARED_FILES, LocalData.RECOVERY_COPIES, LocalData.IMPORT_LEFTOVERS ->
                resources.getQuantityString(R.plurals.data_amount_files, amount.count, amount.count)
            LocalData.CRASH_LOG, LocalData.ICON_CACHE, LocalData.ICON_PICKS, LocalData.APP_LIST -> null
        }
        return when {
            counted != null && size != null -> context.getString(R.string.data_amount_with_size, counted, size)
            else -> counted ?: size.orEmpty()
        }
    }

    // The page's rows, usage first, then the files.
    val usage: List<LocalData> = LocalData.entries.filter { it.inUsageStore }
    val files: List<LocalData> = LocalData.entries.filterNot { it.inUsageStore }
}
