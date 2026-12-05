package com.supernova.launcher.ui

import android.content.Context
import androidx.core.content.edit
import com.supernova.launcher.data.AppIconSource

// One icon picked from a grid: a pack's drawable, or an app's own icon
// (AppIconSource.PACK and the app's name).
data class RecentIcon(val pack: String, val name: String)

// The icon picker's memory (#102): the source picked from last, so the
// picker opens on it, and the last dozen icons picked, for its Recent row.
// Plain text, read leniently: nothing saved (or a line it can't read) is
// the picker as it was, opening on the source list with no Recent row.
object IconRecents {
    const val MAX = 12
    private const val SEP = '\t'

    fun encode(recents: List<RecentIcon>): String =
        recents.joinToString("\n") { "${it.pack}$SEP${it.name}" }

    fun decode(text: String?): List<RecentIcon> =
        text.orEmpty().lineSequence().mapNotNull { line ->
            val pack = line.substringBefore(SEP, "")
            val name = line.substringAfter(SEP, "")
            if (pack.isBlank() || name.isBlank()) null else RecentIcon(pack, name)
        }.distinct().take(MAX).toList()

    // The newest first; picking one again moves it to the front.
    fun add(recents: List<RecentIcon>, icon: RecentIcon): List<RecentIcon> =
        (listOf(icon) + recents.filterNot { it == icon }).take(MAX)

    // The source to open on, or null for the source list: nothing saved,
    // or a pack no longer on the phone. App icons are always there.
    fun openOn(last: String?, packs: Collection<String>): String? =
        last?.takeIf { AppIconSource.isAppIcon(it) || it in packs }

    // The recents to show, and those to keep saved. One whose pack (or app)
    // is gone is dropped; one that can't be told yet (`known` false: the
    // app list still loading) is only hidden, and stays saved.
    fun sift(
        recents: List<RecentIcon>,
        installed: (RecentIcon) -> Boolean,
        known: (RecentIcon) -> Boolean
    ): Pair<List<RecentIcon>, List<RecentIcon>> {
        val shown = recents.filter(installed)
        return shown to recents.filter { it in shown || !known(it) }
    }
}

// Kept on this phone only: its own file under shared_prefs, which neither
// the launcher's backups nor Android's (files only, see backup_rules) take.
class IconPickerMemory(context: Context) {
    private val prefs = context.applicationContext.getSharedPreferences(FILE, Context.MODE_PRIVATE)

    fun lastSource(): String? = runCatching { prefs.getString(KEY_LAST_SOURCE, null) }.getOrNull()

    fun recents(): List<RecentIcon> =
        runCatching { IconRecents.decode(prefs.getString(KEY_RECENTS, null)) }.getOrDefault(emptyList())

    fun picked(icon: RecentIcon) {
        runCatching {
            val recents = IconRecents.add(recents(), icon)
            prefs.edit {
                putString(KEY_LAST_SOURCE, icon.pack)
                putString(KEY_RECENTS, IconRecents.encode(recents))
            }
        }
    }

    // The recents still on the phone; those whose pack (or app) is gone are
    // dropped quietly, and forgotten (IconRecents.sift). Reads the file:
    // callers run it off the main thread.
    fun kept(installed: (RecentIcon) -> Boolean, known: (RecentIcon) -> Boolean): List<RecentIcon> {
        val all = recents()
        val (shown, kept) = IconRecents.sift(all, installed, known)
        if (kept.size != all.size) {
            runCatching { prefs.edit { putString(KEY_RECENTS, IconRecents.encode(kept)) } }
        }
        return shown
    }

    // Data and privacy's clear: the copy held in memory goes too, so the
    // next pick doesn't write the old recents back.
    fun forget() {
        runCatching { prefs.edit(commit = true) { clear() } }
    }

    companion object {
        // Listed in Data and privacy (LocalData.ICON_PICKS).
        const val FILE = "icon_picker_state"
        private const val KEY_LAST_SOURCE = "last_source"
        private const val KEY_RECENTS = "recent_icons"
    }
}
