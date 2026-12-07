package com.hypernova.launcher.data

// A folder's order. Sort: its members re-ranked by the names they show
// (LabelOrder). Apps with the same name keep their order.
// Reordered: an app dragged to a new place in the open folder. Either way
// nothing else in the model moves.
// Keep sorted A to Z (LauncherItem.keepSorted): a folder that has it is
// sorted again after every change, so an app added or renamed takes its
// place; an order set by hand turns it off.
object FolderSort {

    fun sorted(current: LauncherModel, folderId: String): LauncherModel =
        ranked(current, LabelOrder.sorted(members(current, folderId), label = ::shownLabel))

    // The name a member shows in the folder: an app's own name from its
    // Edit, else its label.
    fun shownLabel(item: LauncherItem): String = item.appEdit?.customLabel ?: item.label

    // Every folder sorted, once: what the retired "Sort apps A-Z" folder
    // setting showed, made each folder's own order (#156).
    fun allSorted(current: LauncherModel): LauncherModel =
        current.items.filter { it.itemType == ItemType.FOLDER }
            .fold(current) { model, folder -> sorted(model, folder.id) }

    // Every folder kept A to Z, sorted; the model itself when none moves.
    fun keptSorted(current: LauncherModel): LauncherModel =
        current.items.filter { it.itemType == ItemType.FOLDER && it.keepSorted }
            .fold(current) { model, folder -> sorted(model, folder.id) }

    // The folder's Keep sorted A to Z switch; turned on, it sorts at once.
    fun withKeepSorted(current: LauncherModel, folderId: String, on: Boolean): LauncherModel {
        val next = current.copy(items = current.items.map {
            if (it.id == folderId && it.itemType == ItemType.FOLDER) it.copy(keepSorted = on) else it
        })
        return if (on) sorted(next, folderId) else next
    }

    // The members in the order `orderedIds` lists them. One the list doesn't
    // name (added while the folder was open) follows, in its old order.
    fun reordered(current: LauncherModel, folderId: String, orderedIds: List<String>): LauncherModel {
        val place = orderedIds.withIndex().associate { (index, id) -> id to index }
        return ranked(current, members(current, folderId).sortedBy { place[it.id] ?: Int.MAX_VALUE })
    }

    // An order the user set by hand (a drag in the open folder, Move earlier
    // / later, Sort's Undo): it is the folder's own from now on, so a folder
    // kept A to Z stops being kept. The same order changes nothing.
    fun handReordered(current: LauncherModel, folderId: String, orderedIds: List<String>): LauncherModel {
        val next = reordered(current, folderId, orderedIds)
        if (next === current) return current
        return next.copy(items = next.items.map {
            if (it.id == folderId && it.keepSorted) it.copy(keepSorted = false) else it
        })
    }

    private fun members(current: LauncherModel, folderId: String): List<LauncherItem> =
        current.items
            .filter { it.container == ContainerType.FOLDER && it.folderId == folderId }
            .sortedBy { it.rank }

    // Ranks 0.. in the given order; the model itself when nothing changes.
    private fun ranked(current: LauncherModel, order: List<LauncherItem>): LauncherModel {
        val ranks = order.mapIndexed { index, item -> item.id to index }.toMap()
        if (current.items.all { item -> ranks[item.id]?.let { it == item.rank } ?: true }) return current
        return current.copy(
            items = current.items.map { item -> ranks[item.id]?.let { item.copy(rank = it) } ?: item }
        )
    }
}
