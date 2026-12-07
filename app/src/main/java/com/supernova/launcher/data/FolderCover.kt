package com.supernova.launcher.data

// Folder covers (#127): a folder with Swipe to open folder on looks like one
// app. A tap opens its cover - the member picked in its Edit, else the first
// one its window shows - and a swipe up opens the folder. With Show cover app
// on, it wears the cover's icon and name in place of its preview. Pure, for
// tests; LauncherActivity and the Edit sheet read it.
object FolderCover {

    // A folder's members in its window's order.
    fun members(model: LauncherModel, folderId: String): List<LauncherItem> =
        model.items.filter { it.container == ContainerType.FOLDER && it.folderId == folderId }.sortedBy { it.rank }

    // The member a tap opens: the picked one while it is still in the
    // folder, else its first app or shortcut (First app), a folder inside it
    // passed over. Only a folder holding nothing but folders opens its first.
    fun cover(folder: LauncherItem, members: List<LauncherItem>): LauncherItem? {
        val choices = choices(members)
        return choices.firstOrNull { it.id == folder.coverId } ?: choices.firstOrNull() ?: members.firstOrNull()
    }

    // What the cover can be picked from: the apps and shortcuts, as a folder
    // inside it has no single icon to lend.
    fun choices(members: List<LauncherItem>): List<LauncherItem> =
        members.filter { it.itemType != ItemType.FOLDER }

    // A folder's Open first app swipe (GestureAction.LAUNCH_FOLDER_ITEM):
    // the app or shortcut at [index] among them, in the window's order, a
    // folder inside passed over as First app passes it. Null when there is
    // none there, and the folder opens instead.
    fun itemAt(members: List<LauncherItem>, index: Int): LauncherItem? =
        choices(members).getOrNull(index)

    // The member whose icon and name the folder shows, or null for its own
    // preview: Show cover app is off, the folder doesn't open on a swipe,
    // or it holds no app or shortcut.
    fun face(folder: LauncherItem, members: List<LauncherItem>): LauncherItem? {
        if (folder.itemType != ItemType.FOLDER || !folder.swipeToOpen || !folder.showCover) return null
        return cover(folder, members)?.takeUnless { it.itemType == ItemType.FOLDER }
    }

    // A home or dock folder's part of a bind signature: a new cover, the
    // switch, or the cover's name rebinds it.
    fun key(model: LauncherModel, folderId: String): String {
        val folder = model.items.firstOrNull { it.id == folderId } ?: return ""
        if (folder.coverId == null && !folder.showCover) return ""
        val face = face(folder, members(model, folderId))
        return "|cover:${folder.coverId}:${folder.showCover}:${face?.id}:${face?.label}"
    }
}
