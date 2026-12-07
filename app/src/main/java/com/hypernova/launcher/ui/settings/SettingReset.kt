package com.hypernova.launcher.ui.settings

import androidx.annotation.StringRes
import com.hypernova.launcher.data.LauncherPrefs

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

    // Whether the row already has its default.
    fun atDefault(row: SettingItem, prefs: LauncherPrefs, defaults: LauncherPrefs): Boolean =
        valueOf(row, prefs) == defaultOf(row, defaults)

    // Puts the row back to its default.
    fun reset(row: SettingItem, defaults: LauncherPrefs) = put(row, defaultOf(row, defaults))

    // The row's value in `prefs`: what an Undo puts back (put). A setting
    // kept outside the settings (Scheduled export's) reads its own.
    fun valueOf(row: SettingItem, prefs: LauncherPrefs): Any? = when (row) {
        is SettingItem.Toggle -> row.get(prefs)
        is SettingItem.Slider -> row.get(prefs)
        is SettingItem.Row -> row.held?.value?.invoke(prefs)
        else -> null
    }

    // Writes `value`, one valueOf gave for the row, through its own setter.
    fun put(row: SettingItem, value: Any?) {
        when (row) {
            is SettingItem.Toggle -> (value as? Boolean)?.let(row.set)
            is SettingItem.Slider -> (value as? Int)?.let(row.set)
            is SettingItem.Row -> row.held?.put(value)
            else -> Unit
        }
    }

    // The row titled `title` that a reset can act on, on the page titled
    // `page`: where an Undo finds its row again after the screen is made
    // afresh (a reset that changes the theme recreates it).
    fun find(pages: List<SettingsSection>, @StringRes page: Int, @StringRes title: Int): SettingItem? =
        pages.firstOrNull { it.title == page }?.items?.firstOrNull { it.title == title && resettable(it) }

    private fun defaultOf(row: SettingItem, defaults: LauncherPrefs): Any? = when (row) {
        is SettingItem.Row -> row.held?.defaultIn(defaults)
        is SettingItem.Toggle -> row.outsideDefault ?: valueOf(row, defaults)
        else -> valueOf(row, defaults)
    }
}
