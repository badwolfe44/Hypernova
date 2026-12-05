package com.supernova.launcher.data

import android.content.Context
import androidx.core.content.edit

// Settings > Data and privacy > Keep hidden apps out of history (#105):
// while on, opening a hidden app adds nothing to the launch counts or the
// recent apps, and what was kept of hidden apps is forgotten. Private space
// apps are never kept, whatever this says (B135).
//
// A small file of its own, device-local like the usage store it governs:
// that store is never in the launcher's backup file, so neither is this.
// LauncherPrefs has no room left for a field (a JVM method takes at most 255
// arguments), and no JSON-valued setting is about usage or privacy; one of
// the Style page's would also be put back by that page's reset. A file or a
// value without the key reads as off, today's behaviour.
class UsagePrivacy(context: Context) {
    private val prefs = context.applicationContext.getSharedPreferences(FILE, Context.MODE_PRIVATE)

    var keepHiddenOut: Boolean
        get() = keepHiddenOut(prefs.all)
        set(value) = prefs.edit { putBoolean(KEY_KEEP_HIDDEN_OUT, value) }

    companion object {
        const val FILE = "supernova_usage_privacy"
        const val KEY_KEEP_HIDDEN_OUT = "keep_hidden_out"
        const val DEFAULT_KEEP_HIDDEN_OUT = false

        // The switch as the file holds it: missing, or anything but a
        // boolean, reads as the default.
        fun keepHiddenOut(values: Map<String, *>): Boolean =
            values[KEY_KEEP_HIDDEN_OUT] as? Boolean ?: DEFAULT_KEEP_HIDDEN_OUT

        // Whether opening an app goes into the usage history.
        fun records(privateSpace: Boolean, hidden: Boolean, keepHiddenOut: Boolean): Boolean =
            !privateSpace && !(hidden && keepHiddenOut)

        // Whether a kept entry's app key ("userSerial/pkg/cls") goes at
        // start: the private space's (null serial for none), and the hidden
        // apps' while the switch is on.
        fun forgets(key: String, privateSerial: Long?, hiddenApps: Set<String>, keepHiddenOut: Boolean): Boolean =
            (privateSerial != null && key.startsWith("$privateSerial/")) || (keepHiddenOut && key in hiddenApps)
    }
}
