package com.supernova.launcher.data.imports

// The preferences file of a Nova backup (nova.xml) as far as Supernova has the
// same setting and Nova's key says plainly what it is. Only on/off keys whose
// value is "true" or "false" are read, so a key Nova uses another way, or one
// a newer version stores differently, is left alone rather than guessed at.
internal object NovaSettings {

    fun read(prefs: Map<String, String>): ForeignSettings = ForeignSettings(
        smartFolders = flag(prefs, "drawer_smart_folders"),
        drawerKeyboard = flag(prefs, "drawer_show_keyboard_by_default"),
        frequentApps = flag(prefs, "drawer_predictive_apps"),
        frequentShortcuts = flag(prefs, "drawer_predictive_shortcuts"),
        foldersFirst = flag(prefs, "drawer_folders_before_apps"),
        workTab = flag(prefs, "drawer_work_tab"),
        homeButtonMainPageOnly = flag(prefs, "home_button_action_default_page_only")
    )

    private fun flag(prefs: Map<String, String>, key: String): Boolean? = when (prefs[key]?.trim()?.lowercase()) {
        "true" -> true
        "false" -> false
        else -> null
    }
}
