package com.supernova.launcher.data

import androidx.datastore.preferences.core.Preferences

// Settings > App drawer > Require unlock to show hidden apps (#117): while
// on, whatever shows the hidden apps (Settings' Hidden apps list, the All
// tab's Show hidden apps and Hide apps, search's hidden apps) first asks for
// the phone's own screen lock, through the system's confirm screen: no
// permission is needed. One unlock lasts until the launcher goes to the
// background. A phone with no screen lock has nothing to ask for, so the
// switch can't be turned on there, and a lock that came on another phone
// (device transfer) asks nothing until a screen lock is set.
//
// Kept in the usage store beside Keep hidden apps out of history (#105):
// LauncherPrefs has no room left for a field (a JVM method takes at most 255
// arguments), and that store goes wherever the hidden-apps list goes
// (Android's cloud backup and device transfer take the store files), while
// the launcher's own backup file leaves it out, as it does its neighbours:
// it belongs to this phone's screen lock. A store without the key reads as
// off, today's behaviour.
object HiddenAppsLock {
    const val DEFAULT_REQUIRE_UNLOCK = false
    const val KEY_REQUIRE_UNLOCK = "hidden_apps_require_unlock"

    // The switch as the usage store holds it: missing reads as the default.
    fun requireUnlock(values: Preferences): Boolean =
        values[UsageKeys.hiddenAppsLock] ?: DEFAULT_REQUIRE_UNLOCK

    // Whether showing the hidden apps asks for the screen lock first: the
    // switch on, a screen lock to ask for, and no unlock yet since the
    // launcher was last in the background.
    fun asks(lockOn: Boolean, deviceSecure: Boolean, unlocked: Boolean): Boolean =
        lockOn && deviceSecure && !unlocked

    // Whether search may list hidden apps (Search hidden apps on). A switch
    // not read yet (null) counts as on, so nothing slips out at start; the
    // screen lock is only looked up when it could matter.
    fun searchFindsHidden(lockOn: Boolean?, unlocked: Boolean, deviceSecure: () -> Boolean): Boolean =
        !(lockOn ?: true) || unlocked || !deviceSecure()

    // The launcher's screens coming and going: an unlock ends once none of
    // them is started any more, the launcher gone to the background. A
    // screen stopped only to be made again (a rotation) doesn't count, as
    // its new self starts straight after.
    class Session {
        var unlocked = false
            private set
        private var started = 0

        fun unlock() {
            unlocked = true
        }

        fun started() {
            started++
        }

        // True when this stop ended an unlock.
        fun stopped(changingConfigurations: Boolean): Boolean {
            started = (started - 1).coerceAtLeast(0)
            if (started > 0 || changingConfigurations || !unlocked) return false
            unlocked = false
            return true
        }
    }
}
