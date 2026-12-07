package com.hypernova.launcher.data

// Where "Add new apps to Home screen" puts a new install (AutoAddPlace).
// The first free spot: pages are searched from the first, top row first;
// with every page full the app goes on a new page after the last. Only when
// no page can be added is it left out. A chosen page takes it while that page
// is there and has a free cell, else the first free spot does. The New apps
// folder takes it whatever room the pages have; with none left, one is made
// in the first free spot.
object AutoAdd {

    fun place(
        current: LauncherModel,
        app: LaunchableApp,
        itemId: String,
        cols: Int,
        rows: Int,
        where: AutoAddPlace = AutoAddPlace.FIRST_FREE,
        page: Int = 0,
        // The name and id for a New apps folder made here.
        folderLabel: String = "",
        folderId: String = ""
    ): LauncherModel {
        val placed = current.items.any {
            it.itemType == ItemType.APP && it.packageName == app.packageName && it.userSerial == app.userSerial
        }
        if (placed) return current
        val item = LauncherItem(
            id = itemId,
            itemType = ItemType.APP,
            container = ContainerType.WORKSPACE,
            label = app.label,
            packageName = app.packageName,
            className = app.className,
            userSerial = app.userSerial
        )
        return when (where) {
            AutoAddPlace.FOLDER -> intoFolder(current, item, cols, rows, folderLabel, folderId)
            AutoAddPlace.PAGE ->
                onSpot(current, item, onPage(current, page, cols, rows) ?: spotFor(current, cols, rows))
            AutoAddPlace.FIRST_FREE -> onSpot(current, item, spotFor(current, cols, rows))
        }
    }

    // Whether an install in this profile is one to add: the launcher's own
    // user's always, a work profile's only with its switch on. Never the
    // private space's, nor a clone profile's.
    fun wanted(userSerial: Long, ownSerial: Long, includeWork: Boolean, isWork: () -> Boolean): Boolean =
        userSerial == ownSerial || (includeWork && isWork())

    private fun onSpot(current: LauncherModel, item: LauncherItem, spot: Pair<Int, Pair<Int, Int>>?): LauncherModel {
        if (spot == null) return current
        val (page, cell) = spot
        val placed = item.copy(page = page, cellX = cell.first, cellY = cell.second)
        return current.copy(items = current.items + placed, pageCount = maxOf(current.pageCount, page + 1))
    }

    // The folder marked as the New apps one, wherever it sits (home screen,
    // dock or another folder): the app goes in last. With none, a new one in
    // the first free spot holds the app.
    private fun intoFolder(
        current: LauncherModel,
        item: LauncherItem,
        cols: Int,
        rows: Int,
        folderLabel: String,
        folderId: String
    ): LauncherModel {
        val folder = current.items.firstOrNull { it.itemType == ItemType.FOLDER && it.newAppsFolder }
        if (folder != null) {
            val rank = current.items
                .filter { it.container == ContainerType.FOLDER && it.folderId == folder.id }
                .maxOfOrNull { it.rank + 1 } ?: 0
            val member = item.copy(container = ContainerType.FOLDER, folderId = folder.id, rank = rank)
            return current.copy(items = current.items + member)
        }
        val made = onSpot(
            current,
            LauncherItem(id = folderId, itemType = ItemType.FOLDER, label = folderLabel, newAppsFolder = true),
            spotFor(current, cols, rows)
        )
        if (made === current) return current
        val member = item.copy(container = ContainerType.FOLDER, folderId = folderId, rank = 0)
        return made.copy(items = made.items + member)
    }

    // The chosen page's first free cell, while the page is there.
    private fun onPage(current: LauncherModel, page: Int, cols: Int, rows: Int): Pair<Int, Pair<Int, Int>>? =
        page.takeIf { it in 0 until shownPages(current) }
            ?.let { WorkspaceGeometry.findFreeCell(current, it, 1, 1, cols, rows) }
            ?.let { page to it }

    // The pager shows a page for every item, whatever pageCount says.
    private fun shownPages(current: LauncherModel): Int = maxOf(
        1,
        current.pageCount,
        (current.items.filter { it.container == ContainerType.WORKSPACE }.maxOfOrNull { it.page } ?: -1) + 1
    )

    private fun spotFor(current: LauncherModel, cols: Int, rows: Int): Pair<Int, Pair<Int, Int>>? {
        val shown = shownPages(current)
        return (0 until shown).firstNotNullOfOrNull { page ->
            WorkspaceGeometry.findFreeCell(current, page, 1, 1, cols, rows)?.let { page to it }
        } ?: (shown to (0 to 0)).takeIf { shown < LauncherRepository.MAX_PAGES }
    }
}

// Where a new install lands with "Add new apps to Home screen" on. FIRST_FREE,
// what a store or backup without the key reads as, is how it always worked.
@kotlinx.serialization.Serializable(with = AutoAddPlace.Names::class)
enum class AutoAddPlace {
    FIRST_FREE,
    PAGE,
    FOLDER;

    // Its name in the store and in a backup, read back leniently.
    object Names : SettingEnumSerializer<AutoAddPlace>("AutoAddPlace", entries, FIRST_FREE)
}
