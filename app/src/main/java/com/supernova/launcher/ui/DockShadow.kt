package com.supernova.launcher.ui

import com.supernova.launcher.data.LauncherPrefs
import com.supernova.launcher.data.Pref
import com.supernova.launcher.data.PrefWrite
import com.supernova.launcher.data.SettingEnumSerializer

@kotlinx.serialization.Serializable(with = DockShadow.Names::class)
// The shade over the dock, on its own switch. Before it, showScrims was one
// switch for the status bar's shade and the dock's: FOLLOW, what a store or
// backup without the key reads as, still means that, so nobody's home screen
// changes until one of the two switches is used. ON and OFF are the dock
// switch's own answer.
enum class DockShadow {
    FOLLOW,
    ON,
    OFF;

    // Its name in the store and in a backup, read back leniently.
    object Names : SettingEnumSerializer<DockShadow>("DockShadow", entries, FOLLOW)

    companion object {
        // Whether the dock's shade shows.
        fun shown(prefs: LauncherPrefs): Boolean = when (prefs.dockShadow) {
            FOLLOW -> prefs.showScrims
            ON -> true
            OFF -> false
        }

        // The dock switch's write.
        fun write(on: Boolean): PrefWrite<DockShadow> = PrefWrite(Pref.dockShadow, if (on) ON else OFF)

        // The status bar switch's writes: the dock keeps the shade it has,
        // so a dock still following the old one switch stops following it.
        fun statusBarWrites(on: Boolean, prefs: LauncherPrefs): List<PrefWrite<*>> = listOf(
            PrefWrite(Pref.showScrims, on),
            write(shown(prefs))
        )
    }
}
