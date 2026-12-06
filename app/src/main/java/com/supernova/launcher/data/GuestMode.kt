package com.supernova.launcher.data

import android.content.Context
import android.content.SharedPreferences
import androidx.core.content.edit
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

// Guest mode (#133): the home screen gives way to a plain, locked screen of
// the apps the owner picked: no drawer, search, settings, editing or
// long-press menus. Leaving it asks for the phone's screen lock (the same
// confirm screen as Require unlock to show hidden apps, #117), so a phone
// with no screen lock can't turn it on. It is a simple mode, not a security
// boundary: Android's own Home and Recents still reach other apps.
//
// Two values in a small file of their own, outside LauncherPrefs (no room
// left for a field: a JVM method takes at most 255 arguments) and outside
// every backup (the backup rules include files alone, and this is a
// SharedPreferences file), so a phone restored from another never starts in
// guest mode. A file without a key reads as its default: off, no apps.
object GuestMode {
    const val FILE = "guest_mode"
    const val KEY_ACTIVE = "guest_mode_active"
    const val KEY_APPS = "guest_mode_apps"
    const val DEFAULT_ACTIVE = false

    data class State(val active: Boolean = DEFAULT_ACTIVE, val apps: Set<String> = emptySet())

    // The two values as the file holds them: a missing one reads as its
    // default.
    fun decode(active: Boolean?, apps: Set<String>?): State =
        State(active ?: DEFAULT_ACTIVE, apps.orEmpty().filterTo(mutableSetOf()) { it.isNotBlank() })

    // An app's key, as the hidden-apps list keys it: one per launchable
    // activity and profile.
    fun key(app: LaunchableApp): String = "${app.userSerial}/${app.packageName}/${app.className}"

    // The apps guest mode shows: those picked that are still installed, not
    // in the private space and not the launcher itself (its Settings entry),
    // in label order.
    fun shown(apps: List<LaunchableApp>, picked: Set<String>, ownPackage: String): List<LaunchableApp> =
        apps.filter { key(it) in picked && it.packageName != ownPackage && !it.privateSpace }
            .distinctBy(::key)
            .sortedWith(compareBy(String.CASE_INSENSITIVE_ORDER) { it.label })

    // The apps the picker lists: what the drawer shows (hidden apps stay
    // out, the hidden-apps lock may be guarding them), less the launcher
    // itself and the private space. A picked app hidden since keeps its
    // pick, as the picker only saves the ticks it shows.
    fun pickable(visible: List<LaunchableApp>, ownPackage: String): List<LaunchableApp> =
        visible.filter { it.packageName != ownPackage && !it.privateSpace }

    // The picked keys after the picker's changes: ticked ones in, unticked
    // ones out, every other key as it was.
    fun withChanges(picked: Set<String>, changes: Map<String, Boolean>): Set<String> =
        picked.toMutableSet().apply {
            changes.forEach { (key, on) -> if (on) add(key) else remove(key) }
        }

    enum class Start { OK, NO_SCREEN_LOCK, NO_APPS }

    // Whether guest mode can be turned on: a screen lock to leave it with,
    // and at least one app to show.
    fun canStart(deviceSecure: Boolean, shownCount: Int): Start = when {
        !deviceSecure -> Start.NO_SCREEN_LOCK
        shownCount == 0 -> Start.NO_APPS
        else -> Start.OK
    }
}

// The file on this phone, one per process so the home screen and Settings
// see the same state. A change goes to disk at once: guest mode has to
// survive the launcher being killed straight after it is turned on.
class GuestModeStore private constructor(private val prefs: SharedPreferences) {
    private val current = MutableStateFlow(read())
    val state: StateFlow<GuestMode.State> = current.asStateFlow()

    private fun read(): GuestMode.State = GuestMode.decode(
        if (prefs.contains(GuestMode.KEY_ACTIVE)) prefs.getBoolean(GuestMode.KEY_ACTIVE, GuestMode.DEFAULT_ACTIVE) else null,
        prefs.getStringSet(GuestMode.KEY_APPS, null)
    )

    fun setActive(on: Boolean) {
        prefs.edit(commit = true) { putBoolean(GuestMode.KEY_ACTIVE, on) }
        current.value = read()
    }

    fun setApps(keys: Set<String>) {
        prefs.edit(commit = true) { putStringSet(GuestMode.KEY_APPS, keys.toSet()) }
        current.value = read()
    }

    companion object {
        @Volatile
        private var instance: GuestModeStore? = null

        fun get(context: Context): GuestModeStore = instance ?: synchronized(this) {
            instance ?: GuestModeStore(
                context.applicationContext.getSharedPreferences(GuestMode.FILE, Context.MODE_PRIVATE)
            ).also { instance = it }
        }
    }
}
