package com.hypernova.launcher.ui

import android.widget.TextView
import com.hypernova.launcher.R
import com.hypernova.launcher.data.ItemType
import com.hypernova.launcher.data.LauncherItem
import com.hypernova.launcher.data.LauncherPrefs
import com.hypernova.launcher.notification.HypernovaNotificationListener

// Icons' Notification text in labels: while an app on the home screen or
// the dock has a notification, its label shows that notification's title
// (most often who it is from), else its text; with none left, the app's
// own label comes back. The notifications are those its badge counts, read
// through the same notification access. Kept in the style settings' extras
// (StyleExtras.notificationLabels); missing = off.
object NotificationLabels {

    fun on(prefs: LauncherPrefs): Boolean = LauncherModes.extras(prefs).notificationLabels

    // Remembers [own] as the label's own text, for when the notifications go.
    fun bind(label: TextView, own: CharSequence, item: LauncherItem, prefs: LauncherPrefs, userHash: Int) {
        label.setTag(R.id.tag_own_label, own)
        apply(label, item, prefs, userHash)
    }

    // The label as the notifications stand now.
    fun apply(label: TextView, item: LauncherItem, prefs: LauncherPrefs, userHash: Int) {
        val own = label.getTag(R.id.tag_own_label) as? CharSequence ?: return
        label.text = textFor(item, prefs, userHash) ?: own
    }

    private fun textFor(item: LauncherItem, prefs: LauncherPrefs, userHash: Int): String? {
        if (!on(prefs) || item.itemType != ItemType.APP || item.hideLabel) return null
        val pkg = item.packageName ?: return null
        val newest = HypernovaNotificationListener.previewsFor(pkg, userHash).firstOrNull() ?: return null
        return newest.title.ifBlank { newest.text }.trim().takeIf { it.isNotEmpty() }
    }
}
