package com.hypernova.launcher.data

import android.content.pm.ApplicationInfo
import android.content.pm.LauncherActivityInfo

// The apps the system won't open for now, which show greyed: those of a
// paused work profile, and those suspended one by one (upstream #402) -
// frozen in an app manager, out of time in Digital Wellbeing, or blocked by
// the phone's admin. Both stay listed and still take a tap, which the system
// answers with its own message. A disabled or hidden app is neither: the
// system stops listing it.
data class PausedApps(
    // The serials of the paused work profiles.
    val workProfiles: Set<Long> = emptySet(),
    // The suspended apps, each as its profile's serial and its package.
    val suspended: Set<String> = emptySet()
) {
    fun isPaused(userSerial: Long, packageName: String?): Boolean =
        userSerial in workProfiles || (suspended.isNotEmpty() && "$userSerial/$packageName" in suspended)

    companion object {
        // `activities`: the listed activities by serial/package/class.
        fun of(workProfiles: Set<Long>, activities: Map<String, LauncherActivityInfo>): PausedApps =
            PausedApps(
                workProfiles,
                suspendedKeys(activities.mapValues { it.value.applicationInfo.flags })
            )

        // The serial/package of each listed activity whose app is suspended,
        // from its serial/package/class and its app's flags.
        internal fun suspendedKeys(flagsByActivity: Map<String, Int>): Set<String> =
            flagsByActivity.filterValues { it and ApplicationInfo.FLAG_SUSPENDED != 0 }
                .keys.mapTo(mutableSetOf()) { it.substringBeforeLast('/') }
    }
}
