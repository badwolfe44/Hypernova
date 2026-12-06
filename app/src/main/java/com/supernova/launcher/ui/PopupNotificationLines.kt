package com.supernova.launcher.ui

import com.supernova.launcher.data.LauncherPrefs
import com.supernova.launcher.ui.theme.StyleConfig

// Notification lines (#32, Settings > Icons & labels > Popup menu): how many
// of an app's latest notifications its long-press menu lists while
// Notifications in popup is on. Kept in the style settings
// (StyleConfig.popupNotificationLines), as LauncherPrefs has no room for
// another field; settings and backups from before it read as 2, the menu's
// fixed count until then.
object PopupNotificationLines {

    const val MIN = 1
    const val MAX = 5

    fun lines(styleConfig: String): Int =
        StyleConfig.decode(styleConfig).popupNotificationLines.coerceIn(MIN, MAX)

    fun lines(prefs: LauncherPrefs): Int = lines(prefs.styleConfig)

    // The style settings' text with the count set, all else kept.
    fun into(styleConfig: String, lines: Int): String =
        StyleConfig.decode(styleConfig).copy(popupNotificationLines = lines.coerceIn(MIN, MAX)).encode()
}
