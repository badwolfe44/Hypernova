package com.hypernova.launcher.data

// A drawer folder's own order (#76): its apps, and the folders inside it,
// dragged (or moved by a screen reader's Move earlier / Move later) into
// places of their own in its card. The order is the members' own, as they
// are stored; DrawerGroup.manualOrder says the card follows it rather than
// the drawer's order. Kept free of the view model so it can be tested.
object DrawerFolderOrder {

    // The group with the keys its card shows put in the order they now
    // stand. Members the card doesn't show (an app hidden or uninstalled for
    // now) keep their places among the rest. Like any edit, it makes a smart
    // folder the user's.
    fun reordered(group: DrawerGroup, shownKeys: List<String>): DrawerGroup {
        val shown = shownKeys.distinct().filter { it in group.members }
        val moving = shown.toSet()
        val next = shown.iterator()
        val members = group.members.mapTo(LinkedHashSet()) { key -> if (key in moving) next.next() else key }
        return group.copy(members = members, manualOrder = true, smart = false)
    }

    // A card's entries in the group's own order when it has one; else as
    // given (the drawer's order). An entry whose key isn't a member goes
    // last, in the order it came.
    fun <T> sorted(entries: List<T>, group: DrawerGroup, keyOf: (T) -> String): List<T> {
        if (!group.manualOrder) return entries
        val rank = HashMap<String, Int>()
        group.members.forEachIndexed { index, key -> rank[key] = index }
        return entries.sortedBy { rank[keyOf(it)] ?: Int.MAX_VALUE }
    }
}
