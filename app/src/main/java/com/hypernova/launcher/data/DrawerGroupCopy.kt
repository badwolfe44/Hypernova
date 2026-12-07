package com.hypernova.launcher.data

import java.util.Locale

// The Drawer groups page's Duplicate: a tab or folder copied with its apps,
// its icon, its choices and its place - just after the original in its card,
// and in every tab or folder that holds the original - under a name no other
// group has. The copy is a group of its own (a fresh id) and the user's, so
// a smart folder's copy is never regenerated or removed with the smart ones.
// A smart original becomes the user's too, as any edit to it does: the copy
// claims the same apps, so a regeneration would otherwise find none left for
// the original's category and drop it.
object DrawerGroupCopy {

    // The first of label(1), label(2), ... ("Games copy", "Games copy 2")
    // that no group in taken goes by, case aside.
    fun name(taken: Collection<String>, label: (Int) -> String): String {
        val used = taken.mapTo(mutableSetOf()) { it.lowercase(Locale.ROOT) }
        return generateSequence(1) { it + 1 }.map(label).first { it.lowercase(Locale.ROOT) !in used }
    }

    // label(base), with base cut short as far as needed for the whole to fit
    // in max characters - the most a group's name field holds, so the copy's
    // page never shows, and saves back, a cut-off name. A character made of
    // two chars is never split.
    fun fitted(base: String, max: Int, label: (String) -> String): String {
        val full = label(base)
        if (full.length <= max) return full
        var cut = (base.length - (full.length - max)).coerceAtLeast(0)
        if (cut > 0 && base[cut - 1].isHighSurrogate()) cut--
        return label(base.take(cut).trimEnd())
    }

    // The list with group [id] copied as [copyId] named [copyName], every
    // group numbered again from the top. Unchanged when there is no such
    // group, or copyId is taken.
    fun duplicated(groups: List<DrawerGroup>, id: String, copyId: String, copyName: String): List<DrawerGroup> {
        val sorted = DrawerGroupOrder.sorted(groups)
        val index = sorted.indexOfFirst { it.id == id }
        if (index < 0 || groups.any { it.id == copyId }) return groups
        val original = sorted[index]
        val copy = original.copy(name = copyName, id = copyId, smart = false)
        val key = TabFolders.keyOf(original.id)
        val copyKey = TabFolders.keyOf(copyId)
        val placed = sorted.map {
            when {
                it.id == original.id -> it.copy(smart = false)
                key in it.members -> it.copy(members = it.members + copyKey)
                else -> it
            }
        }
        return (placed.take(index + 1) + copy + placed.drop(index + 1))
            .mapIndexed { position, group -> group.copy(order = position) }
    }
}
