package com.supernova.launcher.ui.settings

import com.supernova.launcher.data.LauncherPrefs

// An on/off setting found by the settings search shows its switch in the
// results and flips there (#92), while the row's text still opens its page.
// Nothing new is stored: the switch is its page's own.
object SearchSwitch {

    // The switch on the hit's page that the result flips, from the pages the
    // screen built with its real actions: the search index's rows are made
    // with inert ones, and a switch that asks for a permission (Contacts in
    // search) must ask from the results too. Null for a hit that isn't a
    // switch, which stays a plain row.
    fun pageSwitch(entry: SettingsSearchIndex.Entry, pages: List<SettingsSection>): SettingItem.Toggle? {
        if (entry.row !is SettingItem.Toggle) return null
        return pages.firstOrNull { it.title == entry.sectionTitleRes }?.items
            ?.firstOrNull { it is SettingItem.Toggle && it.title == entry.itemTitleRes } as? SettingItem.Toggle
    }

    // Whether the switch stands still in the results: as on its page, while
    // the row is greyed or waits on another row there, and while a setting
    // hides the row, so it is not on its page to flip at all.
    fun locked(page: SettingItem.Toggle, prefs: LauncherPrefs): Boolean =
        page.hiddenBy(prefs) != null || page.blockedBy(prefs) != null || page.waitingOn(prefs) != null

    // The result row: the hit's name and line, the page switch's value and
    // setter, and a tap on the text that opens the page. Title 0 keeps a
    // long press from resetting it away from its page (#91).
    fun row(
        entry: SettingsSearchIndex.Entry,
        page: SettingItem.Toggle,
        subtitle: (LauncherPrefs) -> CharSequence?,
        open: () -> Unit
    ): SettingItem.Toggle =
        SettingItem.Toggle(
            0,
            get = page.get,
            set = page.set,
            titleText = entry.itemLabel,
            subtitleText = subtitle,
            onOpen = open
        ).lockedWhen { locked(page, it) }
}
