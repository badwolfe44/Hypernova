package com.supernova.launcher.ui.settings

import androidx.annotation.StringRes
import com.supernova.launcher.data.LauncherPrefs

// A long press on a switch, a slider or a choice puts that one setting back
// to its default (#91), with an Undo. The defaults are a page reset's
// (PageDefaults.fresh), and the row's own setter writes the value, as a tap
// or a pick on it does. A row naming the user's own things (title 0), a row
// with a long press of its own (About's version) and rows holding several
// controls or none (the Label card, a Style target, an action) have no reset.
// Nothing new is stored: the Undo is the value the row had before.
object SettingReset {

    // Whether a long press resets the row.
    fun resettable(row: SettingItem): Boolean = when (row) {
        is SettingItem.Toggle, is SettingItem.Slider -> row.title != 0
        is SettingItem.Row -> row.title != 0 && row.held != null && row.onLongClick == null
        else -> false
    }

    // Whether the row already has what `defaults` gives it.
    fun atDefault(row: SettingItem, prefs: LauncherPrefs, defaults: LauncherPrefs): Boolean =
        value(row, prefs) == value(row, defaults)

    // Sets the row to what `source` has: the defaults for a reset, the
    // settings as they were for its Undo.
    fun takeFrom(row: SettingItem, source: LauncherPrefs) {
        when (row) {
            is SettingItem.Toggle -> row.set(row.get(source))
            is SettingItem.Slider -> row.set(row.get(source))
            is SettingItem.Row -> row.held?.takeFrom(source)
            else -> Unit
        }
    }

    // The row titled `title` that a reset can act on, on the page titled
    // `page`: where an Undo finds its row again after the screen is made
    // afresh (a reset that changes the theme recreates it).
    fun find(pages: List<SettingsSection>, @StringRes page: Int, @StringRes title: Int): SettingItem? =
        pages.firstOrNull { it.title == page }?.items?.firstOrNull { it.title == title && resettable(it) }

    private fun value(row: SettingItem, prefs: LauncherPrefs): Any? = when (row) {
        is SettingItem.Toggle -> row.get(prefs)
        is SettingItem.Slider -> row.get(prefs)
        is SettingItem.Row -> row.held?.value?.invoke(prefs)
        else -> null
    }
}
