package com.hypernova.launcher.data

import android.content.Context
import android.content.res.Resources
import android.util.AtomicFile
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import com.hypernova.launcher.R
import com.hypernova.launcher.runLogged
import java.util.UUID
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import java.io.File

class LauncherRepository(private val context: Context) {

    // encodeDefaults keeps schema fields (version, userSerial, ...) present in
    // persisted JSON even when they equal their defaults, so migrations can
    // trust what they read back.
    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
    }

    // flowOn keeps the whole-document JSON decode off whichever thread
    // collects; the state combine reads through this. A stored layout this
    // build can't read shows as an empty one, but stays as it is (decode).
    // The store re-emits on every write to it, a changed setting included:
    // the document is decoded only when its own text has moved.
    val modelFlow: Flow<LauncherModel> = context.hypernovaStore.data
        .map { prefs -> prefs[StoreKeys.model] }
        .distinctUntilChanged()
        .map { raw -> decode(raw) ?: LauncherModel(version = CURRENT_MODEL_VERSION) }
        .distinctUntilChanged()
        .flowOn(kotlinx.coroutines.Dispatchers.Default)

    // The last document decoded, by its text: an edit starts from the
    // layout the flow has already decoded instead of decoding it again.
    @Volatile
    private var lastDecoded: Pair<String, LauncherModel>? = null

    // Home profile switches (#132) this process has made, in memory only:
    // an Undo bar from before one would put its item into the other layout.
    // Counted under the profile lock.
    @Volatile
    var homeProfileSwitches: Int = 0
        private set

    // Null for a stored layout that doesn't decode, one written by a newer
    // build say (an older one installed over it can't read its new types).
    // Nothing is ever written over it (mutate), so installing a build that
    // can read it brings it back; a copy is kept in files/ as well.
    private fun decode(raw: String?): LauncherModel? {
        if (raw == null) return LauncherModel(version = CURRENT_MODEL_VERSION)
        val cached = lastDecoded?.takeIf { it.first == raw }?.second
        return cached ?: decodeDocument(raw)?.also { lastDecoded = raw to it }
    }

    private fun decodeDocument(raw: String): LauncherModel? {
        return runCatching { json.decodeFromString<LauncherModel>(raw) }
            .onFailure { failure ->
                // Into the shared log too: this is the failure a tester most
                // needs to be able to send.
                com.hypernova.launcher.Diagnostics.caught("read the stored layout; leaving it untouched", failure)
                runCatching {
                    val copy = File(context.filesDir, "unreadable_model.json")
                    if (!copy.exists() || copy.readText() != raw) copy.writeText(raw)
                }
            }
            .getOrNull()
            ?.let(ModelMigrations::migrate)
            ?.let(ModelBounds::clamped)
    }

    // The retired folder A-Z setting (StoreKeys.retiredFolderSortAz): left
    // on, every folder is sorted once so none looks different; either way
    // the key goes. Not over a layout this build can't read.
    suspend fun retireFolderSortAz() {
        lock.withLock {
            val values = context.hypernovaStore.data.first()
            val on = values[StoreKeys.retiredFolderSortAz] ?: return
            val current = decode(values[StoreKeys.model]) ?: return
            val sorted = if (on) FolderSort.allSorted(current) else current
            context.hypernovaStore.edit { prefs ->
                if (sorted != current) prefs[StoreKeys.model] = json.encodeToString(sorted)
                prefs.remove(StoreKeys.retiredFolderSortAz)
            }
        }
    }

    // False while the stored layout can't be decoded: nothing may act on the
    // empty stand-in, like the widget sweep freeing every id it doesn't see.
    suspend fun modelReadable(): Boolean = decode(context.hypernovaStore.data.first()[StoreKeys.model]) != null

    suspend fun addAppToWorkspace(
        app: LaunchableApp,
        page: Int,
        cellX: Int,
        cellY: Int,
        cols: Int,
        rows: Int,
        workspaceX: Float? = null,
        workspaceY: Float? = null,
        displace: List<WorkspaceGeometry.ReorderMove> = emptyList(),
        mergeFolders: Boolean = true,
        mergeTargetId: String? = null
    ) {
        val item = LauncherItem(
            id = id(),
            itemType = ItemType.APP,
            container = ContainerType.WORKSPACE,
            page = page,
            cellX = cellX,
            cellY = cellY,
            workspaceX = workspaceX,
            workspaceY = workspaceY,
            label = app.label,
            packageName = app.packageName,
            className = app.className,
            userSerial = app.userSerial
        )
        addNewWorkspaceItem(item, cols, rows, displace, mergeFolders, mergeTargetId)
    }

    // A new install where the setting puts it (AutoAdd), checked and placed
    // under the lock: every open screen's view model hears the same install,
    // and only the first to get here adds it. The New apps folder is found
    // or made under the lock too, so two installs never make two.
    suspend fun autoAddApp(
        app: LaunchableApp,
        cols: Int,
        rows: Int,
        where: AutoAddPlace = AutoAddPlace.FIRST_FREE,
        page: Int = 0,
        folderLabel: String = ""
    ) {
        mutateFitted(cols, rows) { current ->
            AutoAdd.place(current, app, id(), cols, rows, where, page, folderLabel, id())
        }
    }

    suspend fun addShortcutToWorkspace(
        app: LaunchableApp,
        shortcutId: String,
        label: String,
        page: Int,
        cellX: Int,
        cellY: Int,
        cols: Int,
        rows: Int,
        workspaceX: Float? = null,
        workspaceY: Float? = null,
        iconBase64: String? = null,
        displace: List<WorkspaceGeometry.ReorderMove> = emptyList(),
        mergeFolders: Boolean = true,
        mergeTargetId: String? = null
    ) {
        val item = LauncherItem(
            id = id(),
            itemType = ItemType.SHORTCUT,
            container = ContainerType.WORKSPACE,
            page = page,
            cellX = cellX,
            cellY = cellY,
            workspaceX = workspaceX,
            workspaceY = workspaceY,
            label = label,
            packageName = app.packageName,
            className = app.className,
            shortcutId = shortcutId,
            userSerial = app.userSerial,
            iconBase64 = iconBase64
        )
        addNewWorkspaceItem(item, cols, rows, displace, mergeFolders, mergeTargetId)
    }

    // A drawer folder placed on the home screen: a new folder with the
    // group's name and icon, holding the apps and folders given, in their
    // order. The copy is the home screen's own; the drawer group stays as
    // it is.
    suspend fun addFolderToWorkspace(
        group: DrawerGroup,
        contents: List<FolderCopy>,
        page: Int,
        cellX: Int,
        cellY: Int,
        cols: Int,
        rows: Int,
        workspaceX: Float? = null,
        workspaceY: Float? = null,
        displace: List<WorkspaceGeometry.ReorderMove> = emptyList()
    ) {
        if (contents.isEmpty()) return
        val folder = group.withIconOn(
            LauncherItem(
                id = id(),
                itemType = ItemType.FOLDER,
                container = ContainerType.WORKSPACE,
                page = page,
                cellX = cellX,
                cellY = cellY,
                workspaceX = workspaceX,
                workspaceY = workspaceY,
                label = group.name,
                hideLabel = group.hideLabel
            )
        )
        val members = FolderFromDrawer.items(folder.id, contents, ::id)
        mutateFitted(cols, rows) { withNewFolder(it, folder, members, displace, cols, rows) }
    }

    // A launcher action, an activity, or a legacy created shortcut: a SHORTCUT
    // item carrying an intentUri (and an optional snapshot icon) rather than an
    // app-shortcut id. launchItem routes on the uri.
    suspend fun addIntentItemToWorkspace(
        intentUri: String,
        label: String,
        iconBase64: String?,
        page: Int,
        cellX: Int,
        cellY: Int,
        cols: Int,
        rows: Int,
        workspaceX: Float? = null,
        workspaceY: Float? = null,
        displace: List<WorkspaceGeometry.ReorderMove> = emptyList()
    ) {
        val item = LauncherItem(
            id = id(),
            itemType = ItemType.SHORTCUT,
            container = ContainerType.WORKSPACE,
            page = page,
            cellX = cellX,
            cellY = cellY,
            workspaceX = workspaceX,
            workspaceY = workspaceY,
            label = label,
            intentUri = intentUri,
            iconBase64 = iconBase64
        )
        addNewWorkspaceItem(item, cols, rows, displace, mergeFolders = false)
    }

    suspend fun addAppToDock(app: LaunchableApp, rank: Int, cols: Int, rows: Int, preferredPage: Int = 0) {
        addNewItemToDock(
            LauncherItem(
                id = id(),
                itemType = ItemType.APP,
                container = ContainerType.DOCK,
                rank = rank,
                label = app.label,
                packageName = app.packageName,
                className = app.className,
                userSerial = app.userSerial
            ),
            emptyList(), rank, cols, rows, preferredPage
        )
    }

    suspend fun addShortcutToDock(
        app: LaunchableApp,
        shortcutId: String,
        label: String,
        iconBase64: String?,
        rank: Int,
        cols: Int,
        rows: Int,
        preferredPage: Int = 0
    ) {
        addNewItemToDock(
            LauncherItem(
                id = id(),
                itemType = ItemType.SHORTCUT,
                container = ContainerType.DOCK,
                rank = rank,
                label = label,
                packageName = app.packageName,
                className = app.className,
                shortcutId = shortcutId,
                userSerial = app.userSerial,
                iconBase64 = iconBase64
            ),
            emptyList(), rank, cols, rows, preferredPage
        )
    }

    // A launcher action as a dock icon, as addIntentItemToWorkspace places
    // one on a page. The caller picks a free rank: a taken one would move its
    // icon out of the dock.
    suspend fun addIntentItemToDock(
        intentUri: String,
        label: String,
        rank: Int,
        cols: Int,
        rows: Int,
        preferredPage: Int = 0
    ) {
        addNewItemToDock(
            LauncherItem(
                id = id(),
                itemType = ItemType.SHORTCUT,
                container = ContainerType.DOCK,
                rank = rank,
                label = label,
                intentUri = intentUri
            ),
            emptyList(), rank, cols, rows, preferredPage
        )
    }

    suspend fun addFolderToDock(
        group: DrawerGroup,
        contents: List<FolderCopy>,
        rank: Int,
        cols: Int,
        rows: Int,
        preferredPage: Int = 0
    ) {
        if (contents.isEmpty()) return
        val folder = group.withIconOn(
            LauncherItem(
                id = id(), itemType = ItemType.FOLDER, container = ContainerType.DOCK, rank = rank, label = group.name,
                hideLabel = group.hideLabel
            )
        )
        addNewItemToDock(
            folder, FolderFromDrawer.items(folder.id, contents, ::id), rank, cols, rows, preferredPage
        )
    }

    // A new item into a dock slot, with its folder members if it is a folder.
    private suspend fun addNewItemToDock(
        item: LauncherItem,
        members: List<LauncherItem>,
        rank: Int,
        cols: Int,
        rows: Int,
        preferredPage: Int
    ) {
        mutateFitted(cols, rows) { withNewDockItem(it, item, members, rank, cols, rows, preferredPage) }
    }

    suspend fun moveItemToWorkspace(
        itemId: String,
        page: Int,
        cellX: Int,
        cellY: Int,
        cols: Int,
        rows: Int,
        workspaceX: Float? = null,
        workspaceY: Float? = null,
        displace: List<WorkspaceGeometry.ReorderMove> = emptyList(),
        mergeFolders: Boolean = true,
        mergeTargetId: String? = null
    ) {
        mutateFitted(cols, rows) { original ->
            val current = applyDisplacement(original, displace, itemId, cols, rows) ?: original
            val moving = current.items.firstOrNull { it.id == itemId } ?: return@mutateFitted original
            val target = mergeTarget(current, page, cellX, cellY, itemId, mergeTargetId)

            // Folder semantics win over collision: dropping onto an icon or
            // folder merges as before. Reorder drops (mergeFolders = false)
            // land beside the target instead - the caller already ruled the
            // hover outside the folder centre zone.
            val next = when {
                mergeFolders && target != null && target.itemType == ItemType.FOLDER &&
                    NestedFolders.canHold(current.items, target.id, moving) ->
                    moveIntoFolderModel(current, moving, target.id)
                mergeFolders && target != null && isFolderEligible(moving) && isFolderEligible(target) ->
                    createNewFolderModel(current, moving, target)
                else -> {
                    val moved = moving.copy(
                        container = ContainerType.WORKSPACE,
                        page = page,
                        cellX = cellX,
                        cellY = cellY,
                        workspaceX = workspaceX?.coerceIn(0f, 1f),
                        workspaceY = workspaceY?.coerceIn(0f, 1f),
                        folderId = null,
                        rank = 0
                    )
                    // Occupied destination: relocate to the nearest free
                    // cell, or bounce the drop entirely (with any
                    // displacement undone) when the page is full.
                    val placed = resolvePlacement(current, moved, cols, rows) ?: return@mutateFitted original
                    current.copy(items = current.items.map { if (it.id == placed.id) placed else it })
                }
            }
            // An app taken out of a folder may leave too little of it to
            // stay a folder.
            if (moving.container == ContainerType.FOLDER) withSparseFolderDissolved(next, moving.folderId) else next
        }
    }

    suspend fun moveItemToDock(itemId: String, rank: Int) {
        mutate { current -> movedToDock(current, itemId, rank) }
    }

    // The app list went from [before] to [now]: see AppNames, AppRetargets
    // and AppKeyMoves. Icons left on a switched-off activity are looked for
    // on every scan, not only on a change: one may have been left so while
    // the launcher wasn't running, or by an older version. The saved home
    // profiles (#132) follow too, on a change.
    suspend fun followApps(
        before: List<LaunchableApp>,
        now: List<LaunchableApp>,
        main: (packageName: String, userSerial: Long) -> String?
    ) {
        AppKeyMoves.moves(before, now).takeIf { it.isNotEmpty() }?.let { moveAppKeys(it) }
        if (before == now && !AppRetargets.needed(modelFlow.first(), now)) return
        val follow = { model: LauncherModel ->
            AppNames.followed(AppRetargets.followed(model, before, now, main), before, now)
        }
        mutate(block = follow)
        if (before != now) followInProfiles(follow)
    }

    // What the launcher keeps by activity, moved to the one an app swapped
    // to: its drawer edit and feed cards in the layout and the rest in the
    // settings, in one edit; then its usage and its guest mode pick. A
    // layout this build can't read is left as it is, as mutate leaves it.
    private suspend fun moveAppKeys(moves: Map<String, String>) {
        withContext(Dispatchers.Default) {
            lock.withLock {
                var written: Pair<String, LauncherModel>? = null
                context.hypernovaStore.edit { prefs ->
                    prefs[StoreKeys.model]?.let(::decode)?.let { model ->
                        val moved = AppKeyMoves.movedModel(model, moves)
                        if (moved != model) {
                            val raw = json.encodeToString(moved)
                            prefs[StoreKeys.model] = raw
                            written = raw to moved
                        }
                    }
                    AppKeyMoves.moveSettings(prefs, moves)
                }
                written?.let { lastDecoded = it }
            }
        }
        withContext(Dispatchers.IO) {
            context.hypernovaUsageStore.edit { AppKeyMoves.moveUsage(it, moves) }
            val guest = GuestModeStore.get(context)
            val picked = guest.state.value.apps
            AppKeyMoves.movedSet(picked, moves).takeIf { it != picked }?.let(guest::setApps)
        }
    }

    // The saved home profiles' layouts, as the one on show; a file that
    // can't be read is left as it is.
    private suspend fun followInProfiles(follow: (LauncherModel) -> LauncherModel) = underProfileLock {
        val list = profileStore.read() ?: return@underProfileLock
        val next = list.copy(profiles = list.profiles.map { it.copy(layout = follow(it.layout)) })
        if (next != list) profileStore.write(next)
    }

    // A drop on the middle of a dock icon: into the folder there, or a new
    // folder of the two. An item from the drawer comes in new.
    suspend fun mergeIntoDock(item: LauncherItem, rank: Int) {
        mutate { current ->
            val moving = current.items.firstOrNull { it.id == item.id } ?: item
            DockFolders.merged(current, moving, rank, id(), context.getString(R.string.folder))
        }
    }

    suspend fun moveItemIntoFolder(itemId: String, folderId: String) {
        mutate { current ->
            val moving = current.items.firstOrNull { it.id == itemId } ?: return@mutate current
            if (!NestedFolders.canHold(current.items, folderId, moving)) return@mutate current
            moveIntoFolderModel(current, moving, folderId)
        }
    }

    // A drop inside a folder a drag sprang open, at the place it was let go
    // (FolderDrops). An item new to the layout comes in with its own id.
    suspend fun dropIntoFolder(item: LauncherItem, folderId: String, index: Int) {
        mutate { current -> FolderDrops.inserted(current, item, folderId, index) }
    }

    // Select apps' result, in one change: the ticked apps come in as new items
    // (drawer copies), the unticked ones go, and a folder left too small gives
    // way.
    suspend fun applyFolderChecklist(folderId: String, added: List<LaunchableApp>, removedIds: Set<String>) {
        mutate { current ->
            FolderChecklist.applied(current, folderId, added.map { app -> app to id() }, removedIds)
        }
    }

    suspend fun renameFolder(folderId: String, name: String) {
        mutate { current ->
            current.copy(
                items = current.items.map {
                    if (it.id == folderId && it.itemType == ItemType.FOLDER) it.copy(label = name.trim()) else it
                }
            )
        }
    }

    suspend fun setFolderHideLabel(folderId: String, hide: Boolean) {
        mutate { current ->
            current.copy(
                items = current.items.map {
                    if (it.id == folderId && it.itemType == ItemType.FOLDER) it.copy(hideLabel = hide) else it
                }
            )
        }
    }

    // A placed shortcut's own label (a pinned shortcut, a launcher action,
    // a picked activity). An app icon's rename is an app override instead.
    suspend fun renameShortcut(itemId: String, label: String) {
        val name = label.trim()
        if (name.isEmpty()) return
        mutate { current ->
            current.copy(
                items = current.items.map {
                    if (it.id == itemId && it.itemType == ItemType.SHORTCUT) it.copy(label = name) else it
                }
            )
        }
    }

    // A shortcut's own Edit, saved in one write: its name (blank keeps the
    // one it has), hidden label, custom icon, shape and style. An empty edit
    // is stored as none.
    suspend fun editShortcut(itemId: String, label: String, edit: AppOverride) {
        mutate { current ->
            current.copy(items = current.items.map { ShortcutEdits.apply(it, itemId, label, edit) })
        }
    }

    suspend fun removeItem(itemId: String) {
        mutate { current -> ItemRemoval.removed(current, itemId) }
    }

    // Undo for a removal: re-adds the captured items verbatim. The first
    // workspace item goes back to its original cell when free, else the
    // nearest free cell; folder members re-attach by their kept folderId.
    // Items whose ids still exist (double-undo, races) are skipped.
    // dockSlots: the dock's slots over all its pages (count x pages).
    suspend fun restoreItems(items: List<LauncherItem>, cols: Int, rows: Int, dockSlots: Int) {
        mutateFitted(cols, rows) { current -> restored(current, items, cols, rows, dockSlots) }
    }

    // A home or dock folder moved into the drawer (FolderToDrawer): it leaves
    // the home screen and its groups come in with one write, so neither side
    // is ever saved without the other. Null, and nothing changed, when it
    // holds no app a drawer group can.
    suspend fun moveFolderToDrawer(folderId: String, target: DrawerTarget, cols: Int, rows: Int): FolderMove? {
        var moved: MovedFolder? = null
        mutateFitted(
            cols, rows,
            groups = { stored -> moved?.let { FolderToDrawer.withGroupsAdded(stored, it.groups, target) } ?: stored }
        ) { current ->
            moved = FolderToDrawer.moved(
                current, folderId, target, DrawerGroup::newId, context.getString(R.string.folder)
            )
            moved?.home ?: current
        }
        return moved?.move
    }

    // Undo of that move, with one write too: its groups go, and the home
    // screen gets back what it took away or changed, as it was.
    suspend fun undoFolderMove(move: FolderMove, cols: Int, rows: Int, dockSlots: Int) {
        mutateFitted(
            cols, rows,
            groups = { stored -> FolderToDrawer.withGroupsRemoved(stored, move.groupIds) }
        ) { current -> ItemRemoval.replaced(current, move.items, cols, rows, dockSlots) }
    }

    // Undo of a removal that dissolved the folder: what took the folder's
    // place gives way, and the folder comes back as it was.
    suspend fun replaceItems(items: List<LauncherItem>, cols: Int, rows: Int, dockSlots: Int) {
        mutateFitted(cols, rows) { current -> ItemRemoval.replaced(current, items, cols, rows, dockSlots) }
    }

    suspend fun addWidget(
        page: Int,
        cellX: Int,
        cellY: Int,
        cols: Int,
        rows: Int,
        appWidgetId: Int,
        provider: String,
        label: String,
        spanX: Int,
        spanY: Int,
        // Neighbours a drag previewed aside; re-validated like every other
        // displacement, and dropped wholesale if the layout moved on.
        displace: List<WorkspaceGeometry.ReorderMove> = emptyList(),
        // The provider's profile, so a restore finds a work widget again.
        userSerial: Long = 0L
    ) {
        val widget = LauncherItem(
            id = id(),
            itemType = ItemType.WIDGET,
            container = ContainerType.WORKSPACE,
            page = page,
            cellX = cellX,
            cellY = cellY,
            spanX = spanX.coerceAtLeast(1),
            spanY = spanY.coerceAtLeast(1),
            appWidgetId = appWidgetId,
            widgetProvider = provider,
            label = label,
            userSerial = userSerial
        )
        mutateFitted(cols, rows) { original ->
            val current = applyDisplacement(original, displace, null, cols, rows) ?: original
            // The widget is already bound by now, so if the layout changed
            // while it was being configured, keep it at the requested spot as
            // a last resort rather than dropping it.
            val placed = resolvePlacement(current, widget, cols, rows) ?: widget
            current.copy(items = current.items + placed)
        }
    }

    // Provider/grid constraint validation happens in the UI layer (WidgetSizing);
    // the repository enforces only occupancy and the >=1 floor. The anchor cell
    // moves along with the span when resizing from the top or left edge.
    // False when the resize was refused (nothing saved), so the caller can
    // put the widget and its frame back.
    // rect is in cells, on half cells with the subgrid on.
    suspend fun resizeWidget(itemId: String, rect: WorkspaceGeometry.CellRect, cols: Int, rows: Int): Boolean {
        var saved = false
        mutateFitted(cols, rows) { current ->
            val widget = current.items.firstOrNull { it.id == itemId && it.itemType == ItemType.WIDGET }
                ?: return@mutateFitted current
            val width = (rect.right - rect.left).coerceIn(MIN_WIDGET_SPAN, cols.toFloat())
            val height = (rect.bottom - rect.top).coerceIn(MIN_WIDGET_SPAN, rows.toFloat())
            val left = rect.left.coerceIn(0f, cols - width)
            val top = rect.top.coerceIn(0f, rows - height)
            val area = WorkspaceGeometry.CellRect(left, top, left + width, top + height)
            // Items already under the widget were let in there (widget
            // overlap, overlap when placing); like the frame's room check,
            // the resize only has to keep clear of the rest. Counted, they
            // refused every resize, shrinking included. With widget overlap
            // on, a widget may be resized over anything (the grid edge still
            // holds).
            val underneath = WorkspaceGeometry.idsOverlapping(
                current, widget.page, WorkspaceGeometry.itemRect(widget, cols, rows), cols, rows
            )
            if (!WorkspaceGeometry.isAreaFree(
                    current, widget.page, area, cols, rows, underneath + widget.id,
                    ignoreItems = WorkspaceGeometry.allowPlacementOverlap || WorkspaceGeometry.resizeOverItems()
                )
            ) {
                return@mutateFitted current
            }
            saved = true
            current.copy(
                items = current.items.map {
                    if (it.id == itemId) WorkspaceGeometry.widgetOn(it, area) else it
                }
            )
        }
        return saved
    }

    // A dead widget's replacement (WidgetReplace): the new widget, already
    // bound, takes the old item's place and the old item goes. False when the
    // old item went meanwhile, so the caller places the new widget elsewhere.
    suspend fun replaceWidget(
        oldItemId: String,
        cols: Int,
        rows: Int,
        appWidgetId: Int,
        provider: String,
        label: String,
        minSpanX: Int,
        minSpanY: Int,
        userSerial: Long = 0L
    ): Boolean {
        var saved = false
        mutateFitted(cols, rows) { current ->
            val old = current.items.firstOrNull { it.id == oldItemId && it.itemType == ItemType.WIDGET }
                ?: return@mutateFitted current
            val widget = LauncherItem(
                id = id(),
                itemType = ItemType.WIDGET,
                appWidgetId = appWidgetId,
                widgetProvider = provider,
                label = label,
                userSerial = userSerial,
                // A stack's dead widget (#130) is replaced in its place; the
                // stack's other widgets stay with it.
                stackWidgets = old.stackWidgets,
                stackIndex = old.stackIndex
            )
            saved = true
            WidgetReplace.replaced(current, old, widget, minSpanX, minSpanY, cols, rows)
        }
        return saved
    }

    // Widget stacks (#130): one change to one placed widget, the stack it
    // is (WidgetStacks), in one write. False when the widget had gone.
    suspend fun changeStack(itemId: String, change: (LauncherItem) -> LauncherItem): Boolean {
        var found = false
        mutate { current ->
            current.copy(
                items = current.items.map {
                    if (it.id == itemId && it.itemType == ItemType.WIDGET) {
                        found = true
                        change(it)
                    } else {
                        it
                    }
                }
            )
        }
        return found
    }

    // A widget dropped on another of its size stacks onto it, and its own
    // item goes.
    suspend fun mergeWidgets(targetId: String, draggedId: String) {
        mutate { current -> WidgetStacks.mergedModel(current, targetId, draggedId) }
    }

    // Unstack: the stack's other widgets each placed as widgets of their own.
    suspend fun unstackWidget(itemId: String, cols: Int, rows: Int) {
        mutateFitted(cols, rows) { current -> WidgetStacks.unstackedModel(current, itemId, cols, rows, ::id) }
    }

    // A restored stack's waiting widget bound again (#130): the new id goes
    // to the widget at `slot` of stackWidgets while it is still that
    // provider's, still without one. False when it had changed meanwhile.
    suspend fun setStackWidgetId(itemId: String, slot: Int, provider: String?, appWidgetId: Int): Boolean {
        var saved = false
        mutate { current ->
            current.copy(
                items = current.items.map { item ->
                    val member = item.stackWidgets.getOrNull(slot)
                    if (item.id == itemId && member != null && member.appWidgetId == null &&
                        member.widgetProvider == provider
                    ) {
                        saved = true
                        item.copy(
                            stackWidgets = item.stackWidgets.mapIndexed { i, each ->
                                if (i == slot) each.copy(appWidgetId = appWidgetId) else each
                            }
                        )
                    } else {
                        item
                    }
                }
            )
        }
        return saved
    }

    suspend fun setWidgetPadding(itemId: String, paddingDp: Int?) {
        mutate { current ->
            current.copy(
                items = current.items.map {
                    if (it.id == itemId && it.itemType == ItemType.WIDGET) {
                        it.copy(widgetPadding = paddingDp?.coerceIn(0, MAX_WIDGET_PADDING_DP))
                    } else {
                        it
                    }
                }
            )
        }
    }

    // Long-press > Colours: the widget's own colours (WidgetColors), or null
    // to follow the Widget colours setting.
    suspend fun setWidgetColors(itemId: String, colors: String?) {
        mutate { current ->
            current.copy(
                items = current.items.map {
                    if (it.id == itemId && it.itemType == ItemType.WIDGET) it.copy(widgetColors = colors) else it
                }
            )
        }
    }

    // Long-press > Large icon / Normal icon. Nothing changes where the
    // page has no room for it (the caller says so first).
    suspend fun setIconSize(itemId: String, large: Boolean, cols: Int, rows: Int) {
        mutateFitted(cols, rows) { current -> LargeIcons.withIconSize(current, itemId, large, cols, rows) ?: current }
    }

    suspend fun restackItem(itemId: String, toFront: Boolean) {
        mutate { current ->
            current.copy(items = WorkspaceGeometry.restacked(current.items, itemId, toFront))
        }
    }

    suspend fun setFolderSwipeToOpen(folderId: String, on: Boolean) {
        mutate { current ->
            current.copy(
                items = current.items.map {
                    if (it.id == folderId && it.itemType == ItemType.FOLDER) it.copy(swipeToOpen = on) else it
                }
            )
        }
    }

    // Folder covers (#127): the member a swipe-to-open folder's tap opens
    // (null: its first), and whether it wears that app's icon and name.
    suspend fun setFolderCover(folderId: String, coverId: String?) {
        mutate { current ->
            current.copy(
                items = current.items.map {
                    if (it.id == folderId && it.itemType == ItemType.FOLDER) it.copy(coverId = coverId) else it
                }
            )
        }
    }

    suspend fun setFolderShowCover(folderId: String, on: Boolean) {
        mutate { current ->
            current.copy(
                items = current.items.map {
                    if (it.id == folderId && it.itemType == ItemType.FOLDER) it.copy(showCover = on) else it
                }
            )
        }
    }

    suspend fun setSwipeAction(itemId: String, component: String?, label: String?, down: Boolean = false) {
        mutate { current ->
            current.copy(
                items = current.items.map {
                    when {
                        it.id != itemId -> it
                        down -> it.copy(swipeActionDown = component, swipeLabelDown = label)
                        else -> it.copy(swipeAction = component, swipeLabel = label)
                    }
                }
            )
        }
    }

    // One past every page shown, items on pages past pageCount included:
    // counted from pageCount alone, such a layout added a page nobody saw,
    // and edit mode's "+" then waited for it for the rest of the session.
    suspend fun addPage() {
        mutate { current ->
            val shown = maxOf(
                current.pageCount,
                (current.items.filter { it.container == ContainerType.WORKSPACE }.maxOfOrNull { it.page } ?: -1) + 1
            )
            current.copy(pageCount = (shown + 1).coerceAtMost(MAX_PAGES))
        }
    }

    // A new empty page before the first (#376): every page and the home page
    // move one along. Nothing at the page limit.
    suspend fun addPageFirst() {
        mutate { current ->
            val shown = maxOf(
                current.pageCount,
                (current.items.filter { it.container == ContainerType.WORKSPACE }.maxOfOrNull { it.page } ?: -1) + 1
            )
            if (shown >= MAX_PAGES) return@mutate current
            current.copy(
                pageCount = shown + 1,
                defaultPage = current.defaultPage + 1,
                items = current.items.map {
                    if (it.container == ContainerType.WORKSPACE) it.copy(page = it.page + 1) else it
                }
            )
        }
    }

    // A new empty page at `at` (#79): the pages from there on move one
    // along. Nothing at the page limit.
    suspend fun insertPage(at: Int) {
        mutate { current -> PageInsertion.inserted(current, at) ?: current }
    }

    // False when the page wasn't removed: it holds something, or is the last.
    suspend fun removePage(page: Int): Boolean {
        var removed = false
        mutate { current ->
            val occupied = current.items.any { it.container == ContainerType.WORKSPACE && it.page == page }
            if (current.pageCount <= 1 || occupied || page !in 0 until current.pageCount) return@mutate current
            removed = true
            current.copy(
                pageCount = current.pageCount - 1,
                defaultPage = (if (current.defaultPage > page) current.defaultPage - 1 else current.defaultPage)
                    .coerceIn(0, current.pageCount - 2),
                items = current.items.map {
                    if (it.container == ContainerType.WORKSPACE && it.page > page) it.copy(page = it.page - 1) else it
                }
            )
        }
        return removed
    }

    // The page and everything on it (#215); null when nothing went (the only
    // page). Widget host ids are the caller's to release.
    suspend fun removePageWithItems(page: Int): RemovedPage? {
        var removed: RemovedPage? = null
        mutate { current ->
            val result = PageRemoval.removed(current, page) ?: return@mutate current
            removed = result.second
            result.first
        }
        return removed
    }

    suspend fun restorePage(removed: RemovedPage) {
        mutate { current -> PageRemoval.restored(current, removed) }
    }

    // Every page with nothing on it goes, but the home page, the pages in
    // keep and always one page. The pages after each one move down. Returns
    // the pages removed, by their old numbers, in order.
    suspend fun removeEmptyPages(keep: Set<Int>): List<Int> {
        var removed = emptyList<Int>()
        mutate { current ->
            removed = emptyPagesToRemove(current, keep)
            withoutPages(current, removed)
        }
        return removed
    }

    suspend fun movePage(from: Int, to: Int) {
        mutate { current ->
            if (from == to || from !in 0 until current.pageCount || to !in 0 until current.pageCount) {
                return@mutate current
            }
            fun remap(page: Int): Int = when {
                page == from -> to
                from < to && page in (from + 1)..to -> page - 1
                to < from && page in to until from -> page + 1
                else -> page
            }
            current.copy(
                defaultPage = remap(current.defaultPage),
                items = current.items.map {
                    if (it.container == ContainerType.WORKSPACE) it.copy(page = remap(it.page)) else it
                }
            )
        }
    }

    suspend fun setDefaultPage(page: Int) {
        mutate { current -> current.copy(defaultPage = page.coerceIn(0, current.pageCount - 1)) }
    }

    // Widgets are bound for the launcher's own user: the picker lists only
    // that profile's providers, and widget items don't record a user.
    // A backup's main profile is serial 0 (another launcher's backups, and
    // a phone's main user), which on a secondary user is not this user: its
    // items move to the launcher's own serial, or they all read as missing
    // apps and are dropped (B142). A no-op on a phone's main user.
    private fun onOwnUser(model: LauncherModel): LauncherModel {
        val own = ownUserSerial
        if (own == 0L || model.items.none { it.userSerial == 0L }) return model
        return model.copy(items = model.items.map { if (it.userSerial == 0L) it.copy(userSerial = own) else it })
    }

    private val ownUserSerial: Long by lazy {
        context.getSystemService(android.os.UserManager::class.java)
            ?.getSerialNumberForUser(android.os.Process.myUserHandle()) ?: 0L
    }

    suspend fun removeItemsForPackage(packageName: String, userSerial: Long) {
        mutate { current -> PackageRemoval.applied(current, packageName, userSerial, ownUserSerial) }
    }

    // The items of these apps ("serial/package") wait for them, greyed
    // (Placeholders): apps being installed, or not installed yet after a
    // restore to this phone.
    suspend fun markPlaceholders(apps: Set<String>) {
        mutate { current ->
            current.copy(items = Placeholders.marked(current.items) { pkg, serial -> "$serial/$pkg" in apps })
        }
    }

    // The placeholders of these apps ("serial/package"), installed now,
    // come alive.
    suspend fun revivePlaceholders(apps: Set<String>) {
        mutate { current ->
            current.copy(items = Placeholders.revived(current.items) { pkg, serial -> "$serial/$pkg" in apps })
        }
    }

    // Remove missing apps (#103): every placeholder goes.
    suspend fun removePlaceholders() {
        mutate(block = Placeholders::removed)
    }

    // Clean up leftovers (#108): the dead icons and widgets found, and the
    // overrides of apps that are gone; the placeholders too when asked for.
    internal suspend fun removeLeftovers(found: Leftovers.Found, withPlaceholders: Boolean) {
        mutate { current -> Leftovers.removed(current, found, withPlaceholders) }
    }

    suspend fun setAppOverride(key: String, transform: (AppOverride) -> AppOverride) {
        mutate { current ->
            val updated = transform(current.appOverrides[key] ?: AppOverride())
            current.copy(
                appOverrides = if (updated.isEmpty()) {
                    current.appOverrides - key
                } else {
                    current.appOverrides + (key to updated)
                }
            )
        }
    }

    suspend fun clearAppOverride(key: String) {
        mutate { current -> current.copy(appOverrides = current.appOverrides - key) }
    }

    // One placed app's own Edit (AppItemEdits): `label` is the app's own
    // name, what the copy shows with no name of its own; null edit = none.
    suspend fun setItemAppEdit(itemId: String, label: String, edit: AppOverride?) {
        mutate { current ->
            current.copy(items = current.items.map { item ->
                if (item.id == itemId && item.itemType == ItemType.APP) {
                    item.copy(label = label, appEdit = edit)
                } else {
                    item
                }
            })
        }
    }

    // A folder's Sort: its apps ranked A-Z, an order it then keeps.
    suspend fun sortFolder(folderId: String) {
        mutate { FolderSort.sorted(it, folderId) }
    }

    // An app moved inside the open folder: the members in the order it shows.
    // A hand-set order turns Keep sorted A to Z off.
    suspend fun reorderFolder(folderId: String, orderedIds: List<String>) {
        mutate { FolderSort.handReordered(it, folderId, orderedIds) }
    }

    suspend fun setFolderKeepSorted(folderId: String, on: Boolean) {
        mutate { FolderSort.withKeepSorted(it, folderId, on) }
    }

    suspend fun setFolderIconRaw(folderId: String, raw: Boolean) {
        mutate { current ->
            current.copy(items = current.items.map { item ->
                if (item.id == folderId) item.copy(iconRaw = raw) else item
            })
        }
    }

    suspend fun setFolderIcon(folderId: String, pack: String?, drawableName: String?, base64: String? = null) {
        mutate { current ->
            current.copy(items = current.items.map { item ->
                if (item.id == folderId) {
                    item.copy(customIconPack = pack, customIconName = drawableName, iconBase64 = base64)
                } else {
                    item
                }
            })
        }
    }

    suspend fun resetCustomIcons(kinds: Set<CustomIcons.Kind>) {
        mutate { CustomIcons.reset(it, kinds) }
    }

    suspend fun resetHiddenLabels() {
        mutate { HiddenLabels.reset(it) }
    }

    // Feed cards (model v5). Upsert-by-id so the editor's save path is one
    // call for both create and edit. An existing card keeps its slot: the
    // stored order is the feed's order within each group, and a pin/edit
    // must not shuffle it.
    suspend fun upsertFeedCard(card: com.hypernova.launcher.feed.FeedCard) {
        mutate { current ->
            val cards = current.feedCards
            val saved = if (cards.any { it.id == card.id }) {
                cards.map { if (it.id == card.id) card else it }
            } else {
                cards + card
            }
            // One card at a time fills the page: the one just saved takes
            // it from whichever card had it.
            current.copy(
                feedCards = if (card.fillPage) {
                    saved.map { if (it.id == card.id) it else it.copy(fillPage = false) }
                } else {
                    saved
                }
            )
        }
    }

    // One stored card changed in place, against the card as it is stored
    // at the moment of the write, not as the screen last saw it: quick
    // edits in a row (ticks on a notes card) each build on the one before.
    // A card removed meanwhile stays removed.
    suspend fun updateFeedCard(
        cardId: String,
        transform: (com.hypernova.launcher.feed.FeedCard) -> com.hypernova.launcher.feed.FeedCard
    ) {
        mutate { current ->
            current.copy(feedCards = current.feedCards.map { if (it.id == cardId) transform(it) else it })
        }
    }

    // The card's key stays in feedOrder, so an Undo puts it back where it
    // stood; the next reorder drops it.
    suspend fun removeFeedCard(cardId: String) {
        mutate { current ->
            current.copy(feedCards = current.feedCards.filterNot { it.id == cardId })
        }
    }

    // Undo after a delete: the card back in its old slot of the list.
    suspend fun restoreFeedCard(card: com.hypernova.launcher.feed.FeedCard, index: Int) {
        mutate { current ->
            val cards = current.feedCards.filterNot { it.id == card.id }.toMutableList()
            cards.add(index.coerceIn(0, cards.size), card)
            current.copy(feedCards = cards)
        }
    }

    // The feed's new card order. The cards list is put in the same order,
    // so the drawer, search and the Cards page list them as the feed does.
    suspend fun setFeedOrder(keys: List<String>) {
        mutate { current ->
            val order = com.hypernova.launcher.feed.FeedOrder.resolve(keys, current.feedCards.map { it.id })
            val rank = order.withIndex().associate { it.value to it.index }
            current.copy(
                feedOrder = order,
                feedCards = current.feedCards.sortedBy { rank[it.id] ?: Int.MAX_VALUE }
            )
        }
    }

    // The layout follows the ids Android's own restore re-bound (see
    // WidgetHostRestore): the widgets it describes are already live and still
    // hold their settings. False while the layout can't be read, so the map
    // is kept for a later start rather than dropped.
    suspend fun adoptRestoredWidgetIds(
        oldToNew: Map<Int, Int>,
        widgetBound: (appWidgetId: Int, provider: String?) -> Boolean
    ): Boolean {
        if (!modelReadable()) return false
        mutate { current -> RestoredWidgets.withRemappedIds(current, oldToNew, widgetBound) }
        // The saved home profiles' widgets (#132) follow the map as well.
        if (oldToNew.isNotEmpty()) {
            withContext(Dispatchers.IO) {
                lock.withLock {
                    val list = profileStore.read() ?: return@withLock
                    val mapped = list.copy(
                        profiles = HomeProfiles.mapLayouts(list.profiles) {
                            RestoredWidgets.withRemappedIds(it, oldToNew, widgetBound)
                        }
                    )
                    if (mapped != list) profileStore.write(mapped)
                }
            }
        }
        return true
    }

    // Sets a bound widget as a card's featured content. The old host id (if
    // any) is freed by the caller before this runs.
    // A widget restored without a live id has one again.
    suspend fun setWidgetId(itemId: String, appWidgetId: Int) {
        mutate { current ->
            current.copy(
                items = current.items.map {
                    if (it.id == itemId && it.itemType == ItemType.WIDGET) it.copy(appWidgetId = appWidgetId) else it
                }
            )
        }
    }

    // A widget bound to a card. Add card's Widget saves nothing until the
    // widget is bound, so a card that doesn't exist yet is made here, at the
    // end of the feed (a cancelled pick leaves no empty card behind), and
    // made as a new widget card is: without its background.
    suspend fun setCardWidget(cardId: String, appWidgetId: Int, provider: String) {
        mutate { current ->
            val known = current.feedCards.any { it.id == cardId }
            val cards = current.feedCards.takeIf { known }
                ?: (current.feedCards + com.hypernova.launcher.feed.FeedCard.newWidgetCard(cardId))
            current.copy(feedCards = cards.map { card ->
                if (card.id == cardId) {
                    card.copy(
                        featuredType = com.hypernova.launcher.feed.FeaturedType.WIDGET.name,
                        featuredTarget = appWidgetId.toString(),
                        appWidgetId = appWidgetId,
                        widgetProvider = provider
                    )
                } else {
                    card
                }
            })
        }
    }

    // Home profiles (#132): named home layouts kept in a file of their own
    // (HomeProfileStore), which one is on show beside the layout in the
    // store. Every change runs under the layout's lock, off the main thread.
    private val profileStore = HomeProfileStore(context.filesDir)

    private fun readProfiles(): HomeProfileList =
        checkNotNull(profileStore.read()) { "couldn't read the saved home profiles" }

    private fun readLayout(values: androidx.datastore.preferences.core.Preferences): LauncherModel =
        checkNotNull(decode(values[StoreKeys.model])) { "couldn't read the layout" }

    private suspend fun <T> underProfileLock(block: suspend () -> T): T =
        withContext(Dispatchers.IO) { lock.withLock { block() } }

    // The profiles and which one is on show; null while the file can't be read.
    suspend fun homeProfiles(): HomeProfilesState? = withContext(Dispatchers.IO) {
        val list = profileStore.read() ?: return@withContext null
        val active = context.hypernovaStore.data.first()[StoreKeys.activeHomeProfile]
        HomeProfilesState(list.profiles, HomeProfiles.activeIn(list, active))
    }

    // Every widget host id a saved profile holds, kept bound while it is
    // not on show; null while the file can't be read (then nobody knows).
    suspend fun homeProfileWidgetIds(): Set<Int>? = withContext(Dispatchers.IO) {
        profileStore.read()?.let { HomeProfiles.widgetIds(it.profiles) }
    }

    // Save current layout as profile: the layout on show is that profile
    // from now on, so a switch saves its later changes back into it.
    suspend fun saveHomeProfile(name: String): Unit = underProfileLock {
        val current = readLayout(context.hypernovaStore.data.first())
        val id = id()
        profileStore.write(HomeProfiles.added(readProfiles(), id, name, current, System.currentTimeMillis()))
        context.hypernovaStore.edit { it[StoreKeys.activeHomeProfile] = id }
    }

    suspend fun renameHomeProfile(id: String, name: String) = underProfileLock {
        profileStore.write(HomeProfiles.renamed(readProfiles(), id, name))
    }

    // Update from current: the layout on show saved into that profile.
    suspend fun updateHomeProfile(id: String) = underProfileLock {
        val current = readLayout(context.hypernovaStore.data.first())
        profileStore.write(HomeProfiles.updated(readProfiles(), id, current, System.currentTimeMillis()))
    }

    // The widget ids the deleted profile held, for the caller to give back
    // those nothing else holds. The layout on show stays as it is.
    suspend fun deleteHomeProfile(id: String): Set<Int> = underProfileLock {
        val list = readProfiles()
        val gone = HomeProfiles.widgetIds(list.profiles.filter { it.id == id })
        profileStore.write(HomeProfiles.removed(list, id))
        context.hypernovaStore.edit { prefs ->
            if (prefs[StoreKeys.activeHomeProfile] == id) prefs.remove(StoreKeys.activeHomeProfile)
        }
        gone
    }

    // Switch to a profile: the layout on show is saved back into its own
    // profile first, then the target's pages, dock, folders and widgets
    // take its place. Settings, feed cards and per-app looks stay. The
    // first switch, and one from a layout no profile holds, takes an
    // automatic backup first; no backup, no switch. Widget ids are never
    // given back here: a profile not on show keeps its widgets bound, and
    // one no longer bound (its app gone) waits for a new one, as a restored
    // widget does. An app gone since keeps its icon, greyed (#103).
    // The layout now on show, or null when the target already was.
    suspend fun switchHomeProfile(
        targetId: String,
        installed: (packageName: String, userSerial: Long) -> Boolean,
        widgetBound: (appWidgetId: Int, provider: String?) -> Boolean
    ): LauncherModel? {
        val before = withContext(Dispatchers.IO) { readProfiles() }
        val activeBefore = HomeProfiles.activeIn(before, context.hypernovaStore.data.first()[StoreKeys.activeHomeProfile])
        if (activeBefore == targetId) return null
        if (!before.switched || activeBefore == null) {
            check(writeAutoBackup(skipIfUnchanged = true)) { "couldn't save a backup first" }
        }
        val shown = underProfileLock {
            val values = context.hypernovaStore.data.first()
            val current = readLayout(values)
            val (saved, next) = checkNotNull(
                HomeProfiles.switched(
                    readProfiles(), values[StoreKeys.activeHomeProfile], current, targetId, System.currentTimeMillis()
                )
            ) { "that home profile is gone" }
            val items = RestoredWidgets.withStaleCleared(
                LauncherModel(items = Placeholders.settled(next.items, installed)), widgetBound
            ).items
            val settled = next.copy(items = items)
            // The profiles first: cut short here, the layout on show and the
            // profile it belongs to still agree.
            profileStore.write(saved)
            val raw = json.encodeToString(settled)
            context.hypernovaStore.edit { store ->
                store[StoreKeys.model] = raw
                store[StoreKeys.activeHomeProfile] = targetId
            }
            lastDecoded = raw to settled
            homeProfileSwitches++
            settled
        }
        // Its app shortcuts pinned again where a pin went missing.
        withContext(Dispatchers.IO) { ShortcutPins.repin(context, shown.items) }
        return shown
    }

    // Rolling local snapshots so a bad layout edit is recoverable without the
    // user having exported anything. Kept out of the export path's way.
    private val autoBackupDir: File get() = File(context.filesDir, "auto_backups")

    // Whether the snapshot was written (or, with skipIfUnchanged, not needed).
    // The per-start snapshot passes skipIfUnchanged: a copy equal to the
    // newest would only push the snapshot taken before a reset or an import
    // out of the newest five.
    // Off the main thread whoever calls it: Reset to default called it there,
    // encoding and writing the whole layout on the UI thread (E7). The layout
    // and settings are read from the store under the layout lock, so the
    // snapshot is one state of both, not a screen's view of them.
    suspend fun writeAutoBackup(skipIfUnchanged: Boolean = false): Boolean = withContext(Dispatchers.IO) {
        lock.withLock {
            runLogged("write automatic backup") {
                writeAutoBackupFrom(context.hypernovaStore.data.first(), skipIfUnchanged)
            }.isSuccess
        }
    }

    // Throws when the snapshot couldn't be written, or the layout in values
    // can't be read. Each name is unique (layout-<ms>-<id>.json), so two
    // snapshots in the same millisecond can't overwrite each other, and the
    // file is written whole or not at all (AtomicFile, synced to disk).
    // With layoutUnreadable, an empty layout stands in for one this build
    // can't read, so the settings still go into the snapshot.
    private fun writeAutoBackupFrom(
        values: Preferences,
        skipIfUnchanged: Boolean = false,
        layoutUnreadable: Boolean = false
    ) {
        val payload = encodeBackup(values, emptyForUnreadable = layoutUnreadable)
        if (skipIfUnchanged) {
            val newest = autoBackups().firstOrNull()?.let { file ->
                runCatching { json.decodeFromString<BackupPayload>(file.readText()) }.getOrNull()
            }
            if (newest != null && sameSnapshot(json.decodeFromString(payload), newest)) return
        }
        check(autoBackupDir.isDirectory || autoBackupDir.mkdirs()) { "couldn't create the backup folder" }
        val written = File(autoBackupDir, autoBackupName(System.currentTimeMillis(), id()))
        writeAtomically(written, payload)
        // The newest are kept, but never at the cost of the one just
        // written: a clock set back names it older than the rest, and the
        // snapshot taken before a reset or an import must survive.
        autoBackups().filter { it != written }.drop(AUTO_BACKUP_KEEP - 1).forEach { it.delete() }
    }

    // What an import or a reset replaces, kept first, from inside the very
    // store edit that replaces it: no change can land in between and be
    // lost. A stored layout this build can't read is copied aside as well
    // (unreadable_model.json), for a newer build to bring back; the snapshot
    // then holds an empty layout, but the settings being replaced are still
    // in it. Every caller replaces the settings (a Settings only restore,
    // #110, replaces nothing else), so a snapshot is always needed: without
    // one, a reset or restore over an unreadable layout couldn't be undone.
    // Throws when either couldn't be written: no snapshot, no import or reset.
    private fun snapshotBeforeReplace(values: Preferences) {
        val raw = values[StoreKeys.model]
        val unreadable = raw != null && decode(raw) == null
        if (unreadable) writeAtomically(File(context.filesDir, "unreadable_model.json"), raw!!)
        writeAutoBackupFrom(values, layoutUnreadable = unreadable)
    }

    private fun writeAtomically(file: File, contents: String) {
        val atomic = AtomicFile(file)
        val output = atomic.startWrite()
        try {
            output.write(contents.toByteArray(Charsets.UTF_8))
            output.fd.sync()
        } catch (failure: Throwable) {
            atomic.failWrite(output)
            throw failure
        }
        atomic.finishWrite(output)
        // finishWrite logs a failed rename rather than throwing.
        check(file.isFile) { "couldn't finish writing ${file.name}" }
    }

    // Newest first; only the snapshots, not AtomicFile's leftovers or any
    // other file in the folder.
    fun autoBackups(): List<File> = autoBackupFilesIn(autoBackupDir)

    // Settings > Automatic backups: each snapshot with what it holds, newest
    // first, read off the main thread. Counts are null for a file that
    // can't be read as a backup.
    internal suspend fun autoBackupEntries(): List<AutoBackupEntry> =
        kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
            autoBackups().map { file ->
                AutoBackupEntry(file, runCatching { autoBackupCounts(file.readText()) }.getOrNull())
            }
        }

    // Settings > Automatic backups > Delete: one snapshot removed by hand,
    // off the main thread. Only a file in the snapshots folder, so a stale
    // entry can't reach anything else; one rotation already took counts as
    // gone.
    suspend fun deleteAutoBackup(file: File): Boolean =
        kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
            deleteAutoBackupIn(autoBackupDir, file)
        }

    // usage: the usage history, for an export taken with Include usage data
    // on (#111); automatic backups never carry it.
    // The layout and settings are read from the store together, as one
    // state of both. A layout this build can't read fails the export rather
    // than saving the empty stand-in in its place.
    suspend fun exportBackup(usage: BackupUsage? = null): String = withContext(Dispatchers.IO) {
        encodeBackup(context.hypernovaStore.data.first(), usage)
    }

    // The saved home profiles (#132) go with it, and which of them the
    // layout is; a file that can't be read is left out rather than failing
    // the backup.
    private fun encodeBackup(
        values: Preferences,
        usage: BackupUsage? = null,
        emptyForUnreadable: Boolean = false
    ): String {
        val model = decode(values[StoreKeys.model])
            ?: if (emptyForUnreadable) LauncherModel(version = CURRENT_MODEL_VERSION) else null
        checkNotNull(model) { "the current layout is unreadable" }
        val profiles = profileStore.read()?.takeIf { it.profiles.isNotEmpty() }
        val active = values[StoreKeys.activeHomeProfile]
        val payload = BackupPayload(
            exportedAtEpochMs = System.currentTimeMillis(),
            model = model,
            prefs = LauncherPreferences.decode(values),
            usage = usage,
            homeProfiles = profiles?.profiles,
            activeHomeProfile = profiles?.let { HomeProfiles.activeIn(it, active) }
        )
        return json.encodeToString(payload)
    }

    data class ImportResult(
        val restored: Int,
        val droppedMissingApps: Int,
        val widgetsNeedingRebind: Int,
        // Another launcher's items Hypernova has no place for.
        val leftOut: Int = 0,
        // Icons kept greyed for apps not installed here (#103).
        val placeholders: Int = 0,
        // Only the settings came back (#110): no items to count.
        val settingsOnly: Boolean = false,
        // The backup's usage history (#111), on this phone's user, when the
        // file had it and its settings came back; the caller merges it.
        val usage: BackupUsage? = null
    ) {
        // What an import tells the user: "Restored 12 items, skipped 1
        // missing app".
        fun summary(res: Resources): String = buildString {
            if (settingsOnly) {
                append(res.getString(R.string.backup_imported_settings))
            } else {
                appendItems(res)
            }
            // ", with usage data": what the backup held of it came back.
            if (usage != null && !usage.isEmpty) append(res.getString(R.string.backup_imported_usage))
        }

        private fun StringBuilder.appendItems(res: Resources) {
            append(res.getQuantityString(R.plurals.backup_imported_count, restored, restored))
            if (droppedMissingApps > 0) {
                append(res.getQuantityString(R.plurals.backup_dropped_apps, droppedMissingApps, droppedMissingApps))
            }
            if (placeholders > 0) {
                append(res.getQuantityString(R.plurals.backup_placeholder_apps, placeholders, placeholders))
            }
            if (widgetsNeedingRebind > 0) {
                append(res.getQuantityString(R.plurals.backup_widgets_rebind, widgetsNeedingRebind, widgetsNeedingRebind))
            }
            if (leftOut > 0) append(res.getQuantityString(R.plurals.backup_left_out, leftOut, leftOut))
        }
    }

    // A backup's settings, or null for text that isn't one: Preview mode's
    // record of the settings it started from (ChangePreview).
    fun backupPrefs(raw: String): LauncherPrefs? = runCatching {
        json.decodeFromString<BackupPayload>(LegacyBrand.adopt(raw, context.packageName)).prefs
    }.getOrNull()

    // currentPrefs are the prefs being replaced, which keep what the parts
    // chosen leave out (#110). The snapshot taken first reads the store.
    suspend fun importBackup(
        raw: String,
        currentPrefs: LauncherPrefs,
        isInstalled: (packageName: String, userSerial: Long) -> Boolean,
        // Whether this id is still bound here, to this provider: a backup of
        // this same install, with its widget still up.
        widgetBound: (appWidgetId: Int, provider: String?) -> Boolean,
        // Off when there is nothing to keep (an unreadable store, emptied):
        // its empty snapshot would push a real backup out.
        snapshotFirst: Boolean = true,
        // The layout, the settings or both (#110); the grid goes with the layout.
        parts: RestoreParts = RestoreParts.BOTH
    ): ImportResult {
        // A backup from before the rename names the app the old way.
        val text = LegacyBrand.adopt(raw, context.packageName)
        val payload = runCatching { json.decodeFromString<BackupPayload>(text) }.getOrElse {
            throw com.hypernova.launcher.data.imports.UnreadableBackupException(
                R.string.import_not_a_backup, "not a launcher backup"
            )
        }
        val read = withRetiredFolderSort(text, payload)
        val restored = restore(
            read.copy(prefs = parts.prefs(read.prefs, currentPrefs)),
            isInstalled, widgetBound, snapshotFirst,
            settingsFromFile = parts.settings,
            layoutFromFile = parts.layout,
            cardsFromFile = parts.layout
        )
        // The usage history (#111) goes with the settings: a file without
        // it, or Home screen layout only, leaves this phone's as it is.
        return restored.copy(usage = UsageBackup.restored(payload.usage, parts, ownUserSerial))
    }

    // A backup from before the folder A-Z setting was retired, taken with it
    // on: its folders come back sorted, as they showed.
    private fun withRetiredFolderSort(raw: String, payload: BackupPayload): BackupPayload {
        val on = runCatching {
            val prefs = json.parseToJsonElement(raw).jsonObject["prefs"]?.jsonObject
            prefs?.get("folderSortAz")?.jsonPrimitive?.booleanOrNull
        }.getOrNull() == true
        return if (on) payload.copy(model = FolderSort.allSorted(payload.model)) else payload
    }

    // Another launcher's home screen in place of this one: its icons, folders
    // and widgets where they were, the grids sized to hold them. Everything
    // else stays Hypernova's: the other settings, per-app looks, feed cards.
    internal suspend fun importLayout(
        layout: com.hypernova.launcher.data.imports.ForeignLayout,
        currentPrefs: LauncherPrefs,
        phone: com.hypernova.launcher.data.imports.LayoutConverter.Phone,
        isInstalled: (packageName: String, userSerial: Long) -> Boolean,
        widgetBound: (appWidgetId: Int, provider: String?) -> Boolean
    ): ImportResult {
        val converted = com.hypernova.launcher.data.imports.LayoutConverter.convert(layout, currentPrefs, phone)
        if (converted.items.isEmpty()) {
            throw com.hypernova.launcher.data.imports.UnreadableBackupException(
                R.string.import_nothing_to_bring, "nothing in the backup to bring over"
            )
        }
        val payload = BackupPayload(
            exportedAtEpochMs = System.currentTimeMillis(),
            model = modelFlow.first().copy(
                items = converted.items, pageCount = converted.pageCount, defaultPage = converted.defaultPage
            ),
            prefs = converted.prefs
        )
        // Only the converted home items are the file's: the cards and the
        // settings beyond the grid are the user's own (B134 review).
        val restored = restore(payload, isInstalled, widgetBound, settingsFromFile = false)
        return restored.copy(
            droppedMissingApps = restored.droppedMissingApps + converted.missing, leftOut = converted.skipped
        )
    }

    private suspend fun restore(
        payload: BackupPayload,
        isInstalled: (packageName: String, userSerial: Long) -> Boolean,
        widgetBound: (appWidgetId: Int, provider: String?) -> Boolean,
        snapshotFirst: Boolean = true,
        // Whether the feed cards and settings came from the file too. Another
        // launcher's layout brings home items only: its cards and settings
        // are the user's own, carried through, and left as they are.
        settingsFromFile: Boolean = true,
        // Off for Settings only (#110): the layout stored now stays, unread
        // and unwritten, and only the settings are written.
        layoutFromFile: Boolean = true,
        // Whether the payload's feed cards are the file's. Layout only
        // brings them (#110) with the user's own settings.
        cardsFromFile: Boolean = settingsFromFile
    ): ImportResult {
        val backupPrefs = if (settingsFromFile) StoredIntents.prefsWithoutDirectCalls(payload.prefs) else payload.prefs
        val restoredPrefs = if (widgetBound(backupPrefs.searchBarWidgetId, backupPrefs.searchBarWidgetProvider)) {
            backupPrefs
        } else {
            backupPrefs.copy(searchBarWidgetId = 0, searchBarWidgetProvider = "")
        }
        if (!layoutFromFile) {
            lock.withLock {
                context.hypernovaStore.edit { prefs ->
                    if (snapshotFirst) snapshotBeforeReplace(prefs)
                    LauncherPreferences.writeAll(prefs, restoredPrefs)
                }
            }
            return ImportResult(restored = 0, droppedMissingApps = 0, widgetsNeedingRebind = 0, settingsOnly = true)
        }

        val migrated = ModelBounds.clamped(ModelMigrations.migrate(payload.model)).let(::onOwnUser)

        // An app not installed here keeps its icons where they were, greyed
        // until it is installed (#103): they used to be left out.
        val settled = Placeholders.settled(migrated.items, isInstalled)

        // A backup can come from anyone: a direct call in it opens the
        // dialler instead (StoredIntents), on items, feed cards and the
        // gesture and Home button bindings alike (B134).
        val kept = StoredIntents.withoutDirectCalls(settled)
        // A folder left empty goes, and one that held only that folder too.
        val validated = RestoredWidgets.withStaleCleared(
            migrated.copy(
                items = NestedFolders.withEmptyFoldersRemoved(kept),
                feedCards = if (cardsFromFile) {
                    StoredIntents.cardsWithoutDirectCalls(migrated.feedCards)
                } else {
                    migrated.feedCards
                }
            ),
            widgetBound
        )

        // The backup's home profiles (#132), read as its layout is. A file
        // without any, an older one or another launcher's, keeps this
        // phone's profiles; its layout is then none of them.
        val restoredProfiles = payload.homeProfiles?.let { profiles ->
            HomeProfiles.mapLayouts(profiles) { layout ->
                val read = ModelBounds.clamped(ModelMigrations.migrate(layout)).let(::onOwnUser)
                RestoredWidgets.withStaleCleared(
                    read.copy(items = StoredIntents.withoutDirectCalls(read.items)), widgetBound
                )
            }
        }
        val restoredActive = restoredProfiles?.let { profiles ->
            payload.activeHomeProfile?.takeIf { id -> profiles.any { it.id == id } }
        }

        // What is being replaced stays recoverable from Automatic backups, as
        // Reset's does: without that snapshot, no import. Taken inside the
        // edit that replaces it (snapshotBeforeReplace), before the profiles
        // are written, so the snapshot holds the ones being replaced too.
        lock.withLock {
            context.hypernovaStore.edit { prefs ->
                if (snapshotFirst) snapshotBeforeReplace(prefs)
                if (restoredProfiles != null) {
                    withContext(Dispatchers.IO) {
                        val kept = profileStore.read() ?: HomeProfileList()
                        profileStore.write(kept.copy(profiles = restoredProfiles))
                    }
                }
                prefs[StoreKeys.model] = json.encodeToString(validated)
                LauncherPreferences.writeAll(prefs, restoredPrefs)
                prefs.remove(StoreKeys.retiredFolderSortAz)
                if (restoredActive != null) {
                    prefs[StoreKeys.activeHomeProfile] = restoredActive
                } else {
                    prefs.remove(StoreKeys.activeHomeProfile)
                }
            }
        }
        // A backup from another install comes without its shortcut pins.
        ShortcutPins.repin(context, validated.items)

        return ImportResult(
            restored = validated.items.size,
            droppedMissingApps = 0,
            widgetsNeedingRebind = RestoredWidgets.needingRebind(validated),
            placeholders = Placeholders.count(validated.items)
        )
    }

    // Safe mode's Reset layout (#104): an empty layout in place of one that
    // may be stopping the home screen, every setting kept. A snapshot goes
    // first where the layout can still be read, but it is no condition, as
    // it is for Reset to default: that layout may be what fails to read.
    // Whether the snapshot was saved. None of an unreadable one: it would be
    // the empty stand-in, pushing a real backup out of the newest five, as
    // an import's snapshot would (its snapshotFirst).
    suspend fun clearLayout(): Boolean {
        val saved = modelReadable() && writeAutoBackup(skipIfUnchanged = true)
        lock.withLock {
            context.hypernovaStore.edit { target ->
                target[StoreKeys.model] = json.encodeToString(LauncherModel(version = CURRENT_MODEL_VERSION))
                // The empty layout is no home profile (#132): a switch
                // mustn't save it over the one that was on show.
                target.remove(StoreKeys.activeHomeProfile)
            }
        }
        return saved
    }

    // The fresh-install layout (see DefaultLayoutBuilder), written only into a
    // model that holds nothing at all: an upgrade from an older version, a
    // restored backup, or anything the user has already placed keeps its own
    // layout untouched. Being once-per-install is the caller's business -
    // LauncherPreferences.claimDefaultLayoutSeed.
    suspend fun seedDefaultLayout(items: List<LauncherItem>) {
        if (items.isEmpty()) return
        mutate { current -> if (current.items.isEmpty()) current.copy(items = items) else current }
    }

    // The first run's grid step: the planted layout again, built for the
    // grid just picked. Only ever called by the wizard run that planted it
    // (OnboardingActivity.plantedThisRun), so nobody has touched it yet.
    suspend fun replantDefaultLayout(items: List<LauncherItem>) {
        if (items.isEmpty()) return
        mutate { current -> current.copy(items = items) }
    }

    // Settings > Reset to default. The auto-backup snapshot goes first, in the
    // same atomic edit that then replaces the model document and every
    // LauncherPrefs key, so the reset itself is recoverable from Automatic
    // backups. Device-local keys (launch counts, onboarding/home-prompt
    // flags, dock page state, search recents) are deliberately untouched. Host widget ids of the
    // removed widgets are deleted by the caller, which can reach the host by
    // id; the next launcher create's sweepOrphanWidgetIds would reclaim them
    // regardless.
    suspend fun resetToDefaults(fresh: LauncherPrefs) {
        withContext(Dispatchers.IO) {
            lock.withLock {
                context.hypernovaStore.edit { target ->
                    // No snapshot, no reset: the reset has to be undoable.
                    snapshotBeforeReplace(target)
                    target[StoreKeys.model] = json.encodeToString(LauncherModel(version = CURRENT_MODEL_VERSION))
                    LauncherPreferences.writeAll(target, fresh)
                    // The saved home profiles stay (#132), but the empty layout
                    // is none of them.
                    target.remove(StoreKeys.activeHomeProfile)
                }
            }
        }
    }

    // A placed widget onto `rect` (in cells, half ones included), clear of
    // what a drag previewed aside; an occupied spot sends it to the nearest
    // free whole cells.
    suspend fun moveWidget(
        itemId: String,
        page: Int,
        rect: WorkspaceGeometry.CellRect,
        cols: Int,
        rows: Int,
        displace: List<WorkspaceGeometry.ReorderMove> = emptyList()
    ) {
        mutateFitted(cols, rows) { original ->
            val current = applyDisplacement(original, displace, itemId, cols, rows) ?: original
            val moving = current.items.firstOrNull { it.id == itemId && it.itemType == ItemType.WIDGET }
                ?: return@mutateFitted original
            val moved = WorkspaceGeometry.widgetOn(moving.copy(page = page), rect)
            val placed = resolvePlacement(current, moved, cols, rows) ?: return@mutateFitted original
            current.copy(items = current.items.map { if (it.id == placed.id) placed else it })
        }
    }

    private suspend fun addNewWorkspaceItem(
        item: LauncherItem,
        cols: Int,
        rows: Int,
        displace: List<WorkspaceGeometry.ReorderMove> = emptyList(),
        mergeFolders: Boolean = true,
        mergeTargetId: String? = null
    ) {
        mutateFitted(cols, rows) { original ->
            val current = applyDisplacement(original, displace, null, cols, rows) ?: original
            val target = mergeTarget(current, item.page, item.cellX, item.cellY, null, mergeTargetId)

            when {
                mergeFolders && target != null && target.itemType == ItemType.FOLDER && isFolderEligible(item) ->
                    moveIntoFolderModel(
                        current.copy(items = current.items + item),
                        item,
                        target.id
                    )
                mergeFolders && target != null && isFolderEligible(item) && isFolderEligible(target) ->
                    createNewFolderModel(current, item, target)
                else -> {
                    val placed = resolvePlacement(current, item, cols, rows) ?: return@mutateFitted original
                    current.copy(items = current.items + placed)
                }
            }
        }
    }

    // Keeps the item where it asked to be if that area is free; otherwise
    // relocates it to the nearest free cell (cell-centred), or returns null
    // when the page has no room at all.
    private fun moveIntoFolderModel(current: LauncherModel, moving: LauncherItem, folderId: String): LauncherModel {
        val nextRank = (current.items.filter { it.folderId == folderId }.maxOfOrNull { it.rank } ?: -1) + 1
        return current.copy(
            items = current.items.map {
                if (it.id == moving.id) {
                    it.copy(
                        container = ContainerType.FOLDER,
                        folderId = folderId,
                        workspaceX = null,
                        workspaceY = null,
                        rank = nextRank
                    )
                } else {
                    it
                }
            }
        )
    }

    // The item a folder drop merges with. The hover picks it by where icons
    // are drawn - their float centres - which after a grid change, or with
    // the subgrid, is not their stored cell; matching the drop cell merged
    // with another icon, or with none while the hovered one pulsed. So the
    // caller names it when it knows it, and the cell is only the fallback.
    private fun mergeTarget(
        current: LauncherModel,
        page: Int,
        cellX: Int,
        cellY: Int,
        excludeId: String?,
        targetId: String?
    ): LauncherItem? = if (targetId != null) {
        current.items.firstOrNull {
            it.id == targetId && it.id != excludeId && it.container == ContainerType.WORKSPACE && it.page == page
        }
    } else {
        current.items.firstOrNull {
            it.container == ContainerType.WORKSPACE && it.page == page && it.cellX == cellX && it.cellY == cellY &&
                it.id != excludeId
        }
    }

    // The new folder takes the target icon's place exactly, float position
    // included, rather than the drop's cell.
    private fun createNewFolderModel(
        current: LauncherModel,
        moving: LauncherItem,
        target: LauncherItem
    ): LauncherModel {
        val folderId = id()
        val folder = LauncherItem(
            id = folderId,
            itemType = ItemType.FOLDER,
            container = ContainerType.WORKSPACE,
            page = target.page,
            cellX = target.cellX,
            cellY = target.cellY,
            workspaceX = target.workspaceX,
            workspaceY = target.workspaceY,
            // A folder made on a large icon is as large.
            spanX = target.spanX,
            spanY = target.spanY,
            label = context.getString(R.string.folder)
        )

        val itemsWithoutTarget = current.items.filterNot { it.id == target.id }
        val itemsWithMoving = if (itemsWithoutTarget.any { it.id == moving.id }) {
            itemsWithoutTarget
        } else {
            itemsWithoutTarget + moving
        }

        val result = itemsWithMoving.map {
            when (it.id) {
                target.id -> it
                moving.id -> it.copy(
                    container = ContainerType.FOLDER,
                    folderId = folderId,
                    workspaceX = null,
                    workspaceY = null,
                    rank = 1
                )
                else -> it
            }
        }.filterNot { it.id == target.id } + target.copy(
            container = ContainerType.FOLDER,
            folderId = folderId,
            workspaceX = null,
            workspaceY = null,
            rank = 0
        ) + folder

        return current.copy(items = result)
    }

    // Off the main thread: callers launch on the view model's (main) scope,
    // and DataStore runs the edit in the caller's context, so every drop,
    // resize and edit encoded the whole layout there.
    // groups: the drawer groups' side of an edit that changes both, saved
    // with the layout or, when the layout doesn't change, not at all.
    private suspend fun mutate(
        groups: ((List<DrawerGroup>) -> List<DrawerGroup>)? = null,
        block: (LauncherModel) -> LauncherModel
    ) {
        withContext(Dispatchers.Default) {
            lock.withLock {
                // Never over a layout this build couldn't read: an edit to the
                // empty stand-in would replace it for good.
                val current = decode(context.hypernovaStore.data.first()[StoreKeys.model]) ?: return@withLock
                // A folder kept A to Z takes any app added or renamed into its
                // place, whichever edit it came from.
                val next = AppItemEdits.stampNew(
                    current,
                    FolderSort.keptSorted(LargeIcons.withSmallIconsOffDesktop(block(current)))
                )
                if (next == current) return@withLock
                val raw = json.encodeToString(next)
                context.hypernovaStore.edit { prefs ->
                    prefs[StoreKeys.model] = raw
                    if (groups != null) LauncherPreferences.editDrawerGroups(prefs, groups)
                }
                // The document it just wrote, already decoded: the store's
                // emission of it is a cache hit, where every edit used to be
                // decoded again (E9).
                lastDecoded = raw to next
            }
        }
    }

    // A layout edit on the grid in use: it starts from the layout as shown
    // (WorkspaceGeometry.fitted), and saves the fitted spots only once
    // something changes.
    private suspend fun mutateFitted(
        cols: Int,
        rows: Int,
        groups: ((List<DrawerGroup>) -> List<DrawerGroup>)? = null,
        block: (LauncherModel) -> LauncherModel
    ) {
        mutate(groups) { current ->
            val shown = WorkspaceGeometry.fitted(current, cols, rows)
            val next = block(shown)
            if (next == shown) current else next
        }
    }

    private fun id(): String = UUID.randomUUID().toString()

    companion object {
        // One lock for the process, not one per repository: every open
        // screen's view model has its own repository, and each read-modify-
        // write has to see the others' writes or one of them is lost.
        private val lock = Mutex()

        internal fun emptyPagesToRemove(model: LauncherModel, keep: Set<Int>): List<Int> {
            val occupied = model.items.filter { it.container == ContainerType.WORKSPACE }.map { it.page }.toSet()
            // The pager shows a page for every item, whatever pageCount says.
            val count = maxOf(model.pageCount, (occupied.maxOrNull() ?: -1) + 1)
            val empty = (0 until count).filter { it !in occupied && it !in keep && it != model.defaultPage }
            return if (empty.size >= count) empty.drop(1) else empty
        }

        internal fun withoutPages(model: LauncherModel, pages: List<Int>): LauncherModel {
            if (pages.isEmpty()) return model
            val count = maxOf(
                model.pageCount,
                (model.items.filter { it.container == ContainerType.WORKSPACE }.maxOfOrNull { it.page } ?: -1) + 1
            )
            fun shifted(page: Int) = page - pages.count { it < page }
            return model.copy(
                pageCount = (count - pages.size).coerceAtLeast(1),
                defaultPage = shifted(model.defaultPage).coerceIn(0, (count - pages.size - 1).coerceAtLeast(0)),
                items = model.items.map {
                    if (it.container == ContainerType.WORKSPACE) it.copy(page = shifted(it.page)) else it
                }
            )
        }

        // Applies reorder displacements before the dragged item is placed. Every
        // displaced item's new spot is re-validated against the (possibly stale)
        // model this write actually sees; any mismatch abandons the whole
        // displacement rather than corrupting the layout.
        internal fun applyDisplacement(
            current: LauncherModel,
            displace: List<WorkspaceGeometry.ReorderMove>,
            movingId: String?,
            cols: Int,
            rows: Int
        ): LauncherModel? {
            if (displace.isEmpty()) return current
            val byId = displace.associateBy { it.itemId }
            if (!displace.all { m -> current.items.any { it.id == m.itemId } }) return null

            val updated = current.copy(
                items = current.items.map { item ->
                    val m = byId[item.id] ?: return@map item
                    if (item.itemType == ItemType.WIDGET && item.halfCells) {
                        return@map WorkspaceGeometry.widgetOn(
                            item, WorkspaceGeometry.displaced(WorkspaceGeometry.itemRect(item, cols, rows), m)
                        )
                    }
                    val newCellX = (item.cellX + m.dCellX).coerceIn(0, (cols - item.spanX).coerceAtLeast(0))
                    val newCellY = (item.cellY + m.dCellY).coerceIn(0, (rows - item.spanY).coerceAtLeast(0))
                    if (item.workspaceX == null || item.workspaceY == null || item.itemType == ItemType.WIDGET) {
                        item.copy(cellX = newCellX, cellY = newCellY)
                    } else if (m.snapToCell) {
                        val (wx, wy) = WorkspaceGeometry.cellCenteredPosition(
                            newCellX, newCellY, cols, rows, item.spanX to item.spanY
                        )
                        item.copy(cellX = newCellX, cellY = newCellY, workspaceX = wx, workspaceY = wy)
                    } else {
                        // A pushed subgrid icon keeps its fractional offset.
                        item.copy(
                            cellX = newCellX,
                            cellY = newCellY,
                            workspaceX = (item.workspaceX + m.dCellX / cols.toFloat()).coerceIn(0f, 1f),
                            workspaceY = (item.workspaceY + m.dCellY / rows.toFloat()).coerceIn(0f, 1f)
                        )
                    }
                }
            )
            val valid = displace.all { m ->
                val item = updated.items.first { it.id == m.itemId }
                WorkspaceGeometry.isAreaFree(
                    updated, item.page, WorkspaceGeometry.itemRect(item, cols, rows),
                    cols, rows, setOfNotNull(item.id, movingId)
                )
            }
            return if (valid) updated else null
        }


        // addFolderToWorkspace's model change, pure for tests: the neighbours
        // make room as the drop's preview showed, then the folder takes its
        // spot or the nearest free one - never merged into what it lands
        // on, as a folder can go into no folder, nor make one with an icon.
        // A page with no room leaves the model as it was.
        internal fun withNewFolder(
            original: LauncherModel,
            folder: LauncherItem,
            members: List<LauncherItem>,
            displace: List<WorkspaceGeometry.ReorderMove>,
            cols: Int,
            rows: Int
        ): LauncherModel {
            val current = applyDisplacement(original, displace, null, cols, rows) ?: original
            val placed = resolvePlacement(current, folder, cols, rows) ?: return original
            return current.copy(items = current.items + placed + members)
        }

        // addNewItemToDock's model change, pure for tests. An icon already
        // in the slot moves out to a real free cell: on the page in view,
        // else any page. With no room anywhere the drop is refused.
        internal fun withNewDockItem(
            current: LauncherModel,
            item: LauncherItem,
            members: List<LauncherItem>,
            rank: Int,
            cols: Int,
            rows: Int,
            preferredPage: Int
        ): LauncherModel {
            val displaced = current.items.firstOrNull {
                it.container == ContainerType.DOCK && it.rank == rank
            }
            val movedOut = if (displaced == null) {
                current.items
            } else {
                // It used to try page 0 alone and, that full, sat at cell
                // (0,0) on top of another icon.
                val pages = listOf(preferredPage) + (0 until current.pageCount).filter { it != preferredPage }
                val (page, cell) = pages.firstNotNullOfOrNull { page ->
                    WorkspaceGeometry.findFreeCell(current, page, 1, 1, cols, rows)?.let { page to it }
                } ?: return current
                current.items.map {
                    if (it.id == displaced.id) {
                        it.copy(
                            container = ContainerType.WORKSPACE,
                            page = page,
                            cellX = cell.first,
                            cellY = cell.second,
                            workspaceX = null,
                            workspaceY = null,
                            rank = 0
                        )
                    } else {
                        it
                    }
                }
            }
            return current.copy(items = movedOut + item + members)
        }

        private fun resolvePlacement(
            current: LauncherModel,
            item: LauncherItem,
            cols: Int,
            rows: Int
        ): LauncherItem? {
            val rect = WorkspaceGeometry.itemRect(item, cols, rows)
            val exclude = setOf(item.id)
            // Overlap-when-placing keeps the requested spot whenever it is inside
            // the grid, occupied or not.
            if (WorkspaceGeometry.isAreaFree(
                    current, item.page, rect, cols, rows, exclude,
                    ignoreItems = WorkspaceGeometry.allowPlacementOverlap
                )
            ) {
                return item
            }

            // A widget on half cells settles on whole ones when it has to
            // move somewhere else.
            val (spanX, spanY) = WorkspaceGeometry.wholeSpans(rect)
            val cell = WorkspaceGeometry.nearestFreeCell(
                model = current,
                page = item.page,
                nearCellX = (rect.left + rect.right) / 2f,
                nearCellY = (rect.top + rect.bottom) / 2f,
                spanX = if (item.itemType == ItemType.WIDGET) spanX else item.spanX,
                spanY = if (item.itemType == ItemType.WIDGET) spanY else item.spanY,
                cols = cols,
                rows = rows,
                excludeIds = exclude
            ) ?: return null

            return if (item.itemType == ItemType.WIDGET) {
                WorkspaceGeometry.widgetOn(item, WorkspaceGeometry.cellRect(cell.first, cell.second, spanX, spanY))
            } else if (item.workspaceX == null || item.workspaceY == null) {
                item.copy(cellX = cell.first, cellY = cell.second)
            } else {
                val (centerX, centerY) = WorkspaceGeometry.cellCenteredPosition(
                    cell.first, cell.second, cols, rows, item.spanX to item.spanY
                )
                item.copy(cellX = cell.first, cellY = cell.second, workspaceX = centerX, workspaceY = centerY)
            }
        }

        // restoreItems' model change (undo of a removal), pure for tests. A
        // page item goes back to its spot or the nearest free one. A dock
        // item goes back to its slot if that is still free, else to the
        // first free slot, else to the nearest free cell of the home page.
        // Keeping the original spot is the last resort, rather than
        // dropping the undo.
        internal fun restored(
            current: LauncherModel,
            items: List<LauncherItem>,
            cols: Int,
            rows: Int,
            dockSlots: Int
        ): LauncherModel {
            val existing = current.items.map { it.id }.toSet()
            val toRestore = items.filter { it.id !in existing }
            if (toRestore.isEmpty()) return current
            val takenRanks = current.items.filter { it.container == ContainerType.DOCK }.map { it.rank }.toMutableSet()
            val placed = toRestore.map { item ->
                when (item.container) {
                    ContainerType.WORKSPACE -> resolvePlacement(current, item, cols, rows) ?: item
                    ContainerType.DOCK -> when {
                        takenRanks.add(item.rank) -> item
                        else -> (0 until dockSlots).firstOrNull { it !in takenRanks }
                            ?.let { rank -> takenRanks.add(rank); item.copy(rank = rank) }
                            ?: resolvePlacement(
                                current,
                                item.copy(
                                    container = ContainerType.WORKSPACE, page = current.defaultPage,
                                    cellX = 0, cellY = 0, workspaceX = null, workspaceY = null, rank = 0
                                ),
                                cols, rows
                            )
                            ?: item
                    }
                    ContainerType.FOLDER -> item
                }
            }
            return current.copy(items = current.items + placed)
        }

        private fun isFolderEligible(item: LauncherItem): Boolean {
            return item.itemType == ItemType.APP || item.itemType == ItemType.SHORTCUT
        }

        // moveItemToDock's model change, pure so the swaps can be tested.
        internal fun movedToDock(current: LauncherModel, itemId: String, rank: Int): LauncherModel {
            val moving = current.items.firstOrNull { it.id == itemId } ?: return current
            // Widgets live on pages only: the dock would host one squeezed
            // into a single slot, stretching the whole row's height.
            if (moving.itemType == ItemType.WIDGET) return current
            val swapTarget = current.items.firstOrNull {
                it.container == ContainerType.DOCK && it.rank == rank && it.id != moving.id
            }
            // The icon in the slot trades places with the one dropped on it,
            // wherever that came from: another dock slot, a page cell (free
            // now), or a folder, whose place it takes. Only the page cell is
            // the dragged item's page and cell; a dock or folder item's are
            // left over from long ago and may overlap or no longer exist.
            if (swapTarget != null && moving.container == ContainerType.FOLDER &&
                !(moving.folderId?.let { NestedFolders.canHold(current.items, it, swapTarget) } ?: false)
            ) {
                // The slot's folder can't go where the item came from (into
                // itself): leave both where they are.
                return current
            }
            val moved = current.copy(
                items = current.items.map {
                    when {
                        it.id == moving.id -> it.copy(
                            container = ContainerType.DOCK,
                            workspaceX = null,
                            workspaceY = null,
                            rank = rank,
                            folderId = null
                        )
                        swapTarget != null && it.id == swapTarget.id -> when (moving.container) {
                            ContainerType.DOCK -> it.copy(rank = moving.rank)
                            ContainerType.FOLDER -> it.copy(
                                container = ContainerType.FOLDER,
                                folderId = moving.folderId,
                                workspaceX = null,
                                workspaceY = null,
                                rank = moving.rank
                            )
                            else -> it.copy(
                                container = ContainerType.WORKSPACE,
                                page = moving.page,
                                cellX = moving.cellX,
                                cellY = moving.cellY,
                                workspaceX = moving.workspaceX,
                                workspaceY = moving.workspaceY,
                                rank = 0,
                                folderId = null
                            )
                        }
                        else -> it
                    }
                }
            )
            // Out of a folder into an empty slot leaves the folder an app
            // short. A trade puts the slot's icon in the app's place, and
            // the folder stays as full as it was.
            return if (moving.container == ContainerType.FOLDER && swapTarget == null) {
                withSparseFolderDissolved(moved, moving.folderId)
            } else {
                moved
            }
        }

        // A folder an app has just been taken out of, with one app or none
        // left in it, gives way: the last app takes the
        // folder's place - its cell, or its dock slot - and an empty folder
        // simply goes. The folder's own name and icon go with it.
        internal fun withSparseFolderDissolved(current: LauncherModel, folderId: String?): LauncherModel {
            val folder = current.items.firstOrNull { it.id == folderId && it.itemType == ItemType.FOLDER }
                ?: return current
            val members = current.items.filter { it.container == ContainerType.FOLDER && it.folderId == folder.id }
            if (members.size > 1) return current
            val last = members.singleOrNull()?.copy(
                container = folder.container,
                page = folder.page,
                cellX = folder.cellX,
                cellY = folder.cellY,
                workspaceX = folder.workspaceX,
                workspaceY = folder.workspaceY,
                // A large folder's last app is as large.
                spanX = folder.spanX,
                spanY = folder.spanY,
                rank = folder.rank,
                // Into the folder that held this one, if one did (#369).
                folderId = folder.folderId
            )
            // In the folder's place in the list too, which is its place in
            // the page's stacking.
            val next = current.copy(
                items = current.items.mapNotNull {
                    when (it.id) {
                        folder.id -> last
                        last?.id -> null
                        else -> it
                    }
                }
            )
            // An empty folder gone from inside another leaves that one an
            // item short, which may be too few for it as well.
            return if (last == null && folder.container == ContainerType.FOLDER) {
                withSparseFolderDissolved(next, folder.folderId)
            } else {
                next
            }
        }

        private const val AUTO_BACKUP_KEEP = 5
        // The narrowest a widget resizes to: half a cell, on the subgrid.
        private const val MIN_WIDGET_SPAN = 0.5f
        // Shared with the surfaces that offer an add-page control, the
        // import clamps (ModelBounds) and drag's page creation. Past the 20
        // its dots fit at full size, the page indicator draws them closer
        // and smaller to fit, or as a line (PageIndicatorMath.dotScale,
        // PageLimitTest). A hundred, as upstream's #453: the reference
        // launcher has no limit, this only stops a runaway, such as an
        // import's stray page number.
        const val MAX_PAGES = 100
        // The top of the Widget padding bar, which a widget's own padding
        // shares.
        const val MAX_WIDGET_PADDING_DP = 24
    }
}

// An automatic backup's file name: layout-<ms>-<id>.json, or layout-<ms>.json
// as older builds (and upstream's before its id) named them.
private val AUTO_BACKUP_NAME = Regex("layout-(\\d+)(?:-[0-9a-f-]+)?\\.json")

internal fun autoBackupName(stampMs: Long, id: String): String = "layout-$stampMs-$id.json"

// The time an automatic backup's file name carries, or null for a name that
// isn't one.
internal fun autoBackupStamp(name: String): Long? =
    AUTO_BACKUP_NAME.matchEntire(name)?.groupValues?.get(1)?.toLongOrNull()

// The automatic backups in dir, newest first: by the time in the name, then
// by name, so two of the same millisecond keep one order. Anything else in
// the folder (an AtomicFile's .new or .bak, a stray file) is no snapshot.
internal fun autoBackupFilesIn(dir: File): List<File> =
    dir.listFiles { file -> file.isFile && autoBackupStamp(file.name) != null }
        ?.sortedWith(compareByDescending<File> { autoBackupStamp(it.name) }.thenByDescending { it.name })
        .orEmpty()

// What an automatic backup holds, so the list can tell them apart.
internal data class AutoBackupCounts(val items: Int, val pages: Int)

internal data class AutoBackupEntry(val file: File, val counts: AutoBackupCounts?)

// Read from the backup's JSON as it stands, without decoding the whole
// payload: every item (those in folders and the dock included, as a
// restore counts them) and the home pages, clamped as a restore would. Null
// for text that isn't a launcher backup.
internal fun autoBackupCounts(raw: String): AutoBackupCounts? = runCatching {
    Json.parseToJsonElement(raw).jsonObject["model"]?.jsonObject?.let { model ->
        AutoBackupCounts(
            items = model["items"]?.jsonArray?.size ?: 0,
            pages = (model["pageCount"]?.jsonPrimitive?.intOrNull ?: 1).coerceIn(1, LauncherRepository.MAX_PAGES)
        )
    }
}.getOrNull()

// Deletes file when it sits directly in dir. Whether it is gone afterwards.
internal fun deleteAutoBackupIn(dir: File, file: File): Boolean {
    if (file.parentFile?.canonicalFile != dir.canonicalFile || file.isDirectory) return false
    return file.delete() || !file.exists()
}

// Two snapshots of the same layout and settings, whenever each was taken.
internal fun sameSnapshot(a: BackupPayload, b: BackupPayload): Boolean =
    a.model == b.model && a.prefs == b.prefs &&
        a.homeProfiles == b.homeProfiles && a.activeHomeProfile == b.activeHomeProfile
