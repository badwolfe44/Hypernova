package com.hypernova.launcher.data

// A drop inside a folder a drag has opened by resting on its icon (a
// spring-loaded folder): the item goes in at the place it was let go among
// the folder's own icons, and the folder keeps that order as its ranks, as a
// reorder in the open folder does. A drop on the folder's icon itself still
// adds the item last (LauncherRepository, DockFolders).
internal object FolderDrops {

    // `moving` is the item on the layout, found by its id, or one new to it
    // (from the drawer or search) as given. `index` is its place among the
    // folder's members, the others keeping their order around it. The model
    // itself when the folder is gone or can't hold the item.
    fun inserted(current: LauncherModel, moving: LauncherItem, folderId: String, index: Int): LauncherModel {
        val folder = current.items.firstOrNull { it.id == folderId && it.itemType == ItemType.FOLDER }
            ?: return current
        val existing = current.items.firstOrNull { it.id == moving.id }
        val item = existing ?: moving
        if (!NestedFolders.canHold(current.items, folder.id, item)) return current
        // Already in this folder: a drop there is a reorder, not this.
        if (item.container == ContainerType.FOLDER && item.folderId == folder.id) return current
        val order = current.items
            .filter { it.container == ContainerType.FOLDER && it.folderId == folder.id }
            .sortedBy { it.rank }
            .map { it.id }
            .toMutableList()
        order.add(index.coerceIn(0, order.size), item.id)
        val placed = item.copy(
            container = ContainerType.FOLDER,
            folderId = folder.id,
            workspaceX = null,
            workspaceY = null,
            rank = order.size
        )
        val items = if (existing != null) {
            current.items.map { if (it.id == placed.id) placed else it }
        } else {
            current.items + placed
        }
        val next = FolderSort.reordered(current.copy(items = items), folder.id, order)
        // An app taken out of another folder may leave too little of that
        // one to stay a folder.
        return if (existing?.container == ContainerType.FOLDER) {
            LauncherRepository.withSparseFolderDissolved(next, existing.folderId)
        } else {
            next
        }
    }
}
