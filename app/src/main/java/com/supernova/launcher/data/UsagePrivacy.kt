package com.supernova.launcher.data

import androidx.datastore.preferences.core.Preferences

// Settings > Data and privacy > Keep hidden apps out of history (#105):
// while on, opening a hidden app adds nothing to the launch counts or the
// recent apps, and what was kept of hidden apps is forgotten. Private space
// apps are never kept, whatever this says (B135).
//
// Kept in the usage store it governs (UsageKeys.keepHiddenOut), so it goes
// wherever that history and the hidden-apps list go: Android's cloud backup
// and device transfer take the whole files domain, store files included.
// It is not a usage kind, so no Clear empties it. LauncherPrefs has no room
// left for a field (a JVM method takes at most 255 arguments). A store
// without the key reads as off, today's behaviour.
object UsagePrivacy {
    const val DEFAULT_KEEP_HIDDEN_OUT = false

    // Where the switch was first kept, a SharedPreferences file that no
    // backup took: moved into the usage store on its first read
    // (supernovaUsageStore's migrations), under the same key name.
    const val LEGACY_FILE = "supernova_usage_privacy"
    const val KEY_KEEP_HIDDEN_OUT = "keep_hidden_out"

    // The switch as the usage store holds it: missing reads as the default.
    fun keepHiddenOut(values: Preferences): Boolean =
        values[UsageKeys.keepHiddenOut] ?: DEFAULT_KEEP_HIDDEN_OUT

    // Whether opening an app goes into the usage history.
    fun records(privateSpace: Boolean, hidden: Boolean, keepHiddenOut: Boolean): Boolean =
        !privateSpace && !(hidden && keepHiddenOut)

    // Whether a kept entry's app key ("userSerial/pkg/cls") goes at
    // start: the private space's (null serial for none), and the hidden
    // apps' while the switch is on.
    fun forgets(key: String, privateSerial: Long?, hiddenApps: Set<String>, keepHiddenOut: Boolean): Boolean =
        (privateSerial != null && key.startsWith("$privateSerial/")) || (keepHiddenOut && key in hiddenApps)
}
