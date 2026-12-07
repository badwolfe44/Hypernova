package com.hypernova.launcher.data

import android.content.res.Resources

// An icon pack's drawables, name to id, read in one pass over the ids. A
// pack names its icons, and another app's resources can only be asked for
// by name, but Resources.getIdentifier on a pack of thousands of drawables
// costs a fifth of a millisecond or more a name: checking an 8,000-icon
// list for Edit's picker took two seconds before it showed anything (#288).
// Asking an id for its name is a lookup, so the drawables are walked by id
// instead, from the type one known drawable is in.
object PackDrawableIds {

    // Entries past the last one tried before the walk stops: aapt packs a
    // type's entries densely, so the first miss is normally the end.
    private const val GAP = 32

    private const val TYPE_MASK = 0xFFFF0000.toInt()
    private const val ENTRY_LIMIT = 0x10000

    // Probes tried before giving up, should the first names the pack lists
    // be missing (a pack's appfilter often names drawables it doesn't ship).
    private const val PROBES = 8

    // Null when none of the first few `probes` is one of the pack's
    // drawables, or the walk found nothing: callers then ask by name as
    // before. Only the first probe used to be tried, so one missing name
    // dropped the whole table (E24).
    @android.annotation.SuppressLint("DiscouragedApi")
    fun read(resources: Resources, packageName: String, probes: Collection<String>): Map<String, Int>? {
        val known = probes.asSequence().distinct().take(PROBES)
            .map { resources.getIdentifier(it, "drawable", packageName) }
            .firstOrNull { it != 0 } ?: 0
        if (known == 0) return null
        val base = known and TYPE_MASK
        val ids = HashMap<String, Int>()
        var misses = 0
        var entry = 0
        while (misses < GAP && entry < ENTRY_LIMIT) {
            val id = base or entry
            val name = runCatching { resources.getResourceEntryName(id) }.getOrNull()
            if (name == null) misses++ else {
                misses = 0
                ids[name] = id
            }
            entry++
        }
        return ids.takeIf { it.isNotEmpty() }
    }
}
