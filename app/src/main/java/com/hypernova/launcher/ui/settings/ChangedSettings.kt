package com.hypernova.launcher.ui.settings

import androidx.annotation.StringRes
import com.hypernova.launcher.data.LauncherPrefs
import com.hypernova.launcher.ui.theme.StyleConfig

// The Changed settings page (#90): every row of every settings page whose
// setting is no longer what a fresh install has. A row counts as changed
// when what it shows (a switch's state, a slider's value, a choice's
// current value under its title) differs between the settings as they are
// and the defaults, so it needs no list of keys of its own and follows the
// catalogue as rows come and go. Rows that only act (no value shown), group
// labels, previews, rows naming the user's own things (title 0) and rows
// reporting a state (RowLook.status) never count. A row whose value lives
// outside LauncherPrefs (Scheduled export's) is compared through `outside`.
// Nothing is stored: the page is worked out each time it opens.
object ChangedSettings {

    // One changed row: the page it is on, the row, and the value it shows
    // now and with the defaults (null where it shows none of its own).
    class Change(
        @StringRes val page: Int,
        val row: SettingItem,
        val now: String?,
        val default: String?
    )

    // The changed rows of `pages`, in page order and in each page's own
    // order. A row no setting can bring back (visibleIf) is left out, as
    // the settings search does; one a setting hides now stays listed.
    // `outside` gives, for a row whose value is kept beside the settings,
    // what it shows now and with that store's defaults; null for the rest.
    fun of(
        pages: List<SettingsSection>,
        prefs: LauncherPrefs,
        defaults: LauncherPrefs,
        onOff: (Boolean) -> String,
        outside: (SettingItem) -> Pair<String, String>? = { null }
    ): List<Change> = pages.flatMap { page ->
        page.items.mapNotNull { row -> change(page.title, row, prefs, defaults, onOff, outside) }
    }

    private fun change(
        @StringRes page: Int,
        row: SettingItem,
        prefs: LauncherPrefs,
        defaults: LauncherPrefs,
        onOff: (Boolean) -> String,
        outside: (SettingItem) -> Pair<String, String>?
    ): Change? {
        if (row.title == 0 || !row.visibleIf(prefs)) return null
        // A row whose value can't be worked out for one of the two is
        // taken as unchanged rather than taking the page down.
        val aside = runCatching { outside(row) }.getOrNull()
        val now = aside?.let { listOf(it.first) }
            ?: runCatching { shown(row, prefs, onOff) }.getOrNull() ?: return null
        val default = aside?.let { listOf(it.second) }
            ?: (row as? SettingItem.Toggle)?.outsideDefault?.let { listOf(onOff(it)) }
            ?: runCatching { shown(row, defaults, onOff) }.getOrNull() ?: return null
        if (now == default) return null
        // A row holding several controls (the Label card) or drawing its
        // value (a Style target) has no one value to name.
        val named = row is SettingItem.Toggle || row is SettingItem.Slider || row is SettingItem.Row
        return if (named) {
            Change(page, row, now.single().ifBlank { null }, default.single().ifBlank { null })
        } else {
            Change(page, row, null, null)
        }
    }

    // What the row shows with `prefs`, or null for a row with no value.
    private fun shown(row: SettingItem, prefs: LauncherPrefs, onOff: (Boolean) -> String): List<String>? =
        when (row) {
            is SettingItem.Toggle -> listOf(onOff(row.get(prefs)))
            is SettingItem.Slider -> listOf(row.display(row.get(prefs)))
            // A notice only explains and a status reports; neither's text
            // is a setting, so neither is read.
            is SettingItem.Row ->
                if (row.look.tappable && !row.look.status) listOf(row.subtitle(prefs)?.toString().orEmpty()) else null
            is SettingItem.LabelGroup -> listOf(
                onOff(row.shown(prefs)),
                row.sizeDisplay(row.size(prefs)),
                row.font(prefs).toString(),
                onOff(row.shadow(prefs)),
                onOff(row.singleLine(prefs))
            )
            // Its surface's colours and shape, as stored.
            is SettingItem.StyleTarget -> listOf(StyleConfig.decode(prefs.styleConfig).styleFor(row.surface).toString())
            else -> null
        }
}
