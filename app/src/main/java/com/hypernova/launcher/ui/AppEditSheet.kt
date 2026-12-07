package com.hypernova.launcher.ui

import android.content.Context
import android.view.LayoutInflater
import android.widget.Toast
import androidx.core.widget.doAfterTextChanged
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.hypernova.launcher.R
import com.hypernova.launcher.data.AppIconSource
import com.hypernova.launcher.data.AppOverride
import com.hypernova.launcher.data.GalleryIconCodec
import com.hypernova.launcher.data.IconSearch
import com.hypernova.launcher.data.LaunchableApp
import com.hypernova.launcher.data.SmartCategory
import com.hypernova.launcher.databinding.SheetAppEditBinding
import com.hypernova.launcher.ui.settings.EnumLabels
import com.hypernova.launcher.databinding.SheetIconPickerBinding
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

// The Edit sheet for an app: rename, hide label, shape, style and a custom
// icon from any installed pack or a gallery photo, the app's search
// keywords (#116) and its pause before opening (#123). From the drawer it saves
// the app's AppOverride, keyed by app identity; for an app placed on the home
// screen, the dock or in a folder it saves that copy's own (AppItemEdits).
object AppEditSheet {

    // A placed shortcut - a pinned app shortcut, a picked activity - edits
    // its own name, hidden label, icon, shape and style, saved on the item
    // rather than the app: a shortcut used to open its app's sheet, so
    // renaming it renamed the app everywhere. `originalLabel` is the name
    // Reset puts back, when it is known.
    class ShortcutEdit(
        val label: String,
        val edit: AppOverride,
        val originalLabel: String?,
        // The shortcut's icon drawn with an edit, for the preview.
        val preview: ((AppOverride) -> android.graphics.drawable.Drawable?)? = null,
        val onSave: (label: String, edit: AppOverride) -> Unit
    )

    fun show(
        context: Context,
        scope: CoroutineScope,
        viewModel: LauncherViewModel,
        // Null only with shortcut, for one with no app behind it.
        app: LaunchableApp?,
        // Host-provided photo picker (the ActivityResult launcher must be
        // registered on the activity); null hides the photo options.
        pickPhoto: PhotoPicker? = null,
        // Per-item swipe editing. Non-null only when editing a placed
        // workspace item: `swipeLabels` reads the current up/down labels and
        // `onEditSwipe` opens the host picker, calling back with the chosen
        // label (null = cleared) so the row can refresh without racing the
        // async model write.
        swipeLabels: ((down: Boolean) -> String?)? = null,
        onEditSwipe: ((down: Boolean, onPicked: (String?) -> Unit) -> Unit)? = null,
        shortcut: ShortcutEdit? = null,
        // Opened from the drawer: the sheet also lists the drawer tabs and
        // folders to put the app in.
        fromDrawer: Boolean = false,
        // A placed copy of `app`: the edit is that copy's own.
        placed: com.hypernova.launcher.data.LauncherItem? = null
    ) {
        if (app == null && shortcut == null) return
        val binding = SheetAppEditBinding.inflate(LayoutInflater.from(context))
        val dialog = com.hypernova.launcher.ui.Sheets.open(context)
        dialog.setContentView(binding.root)

        val rawLabel = shortcut?.label ?: app?.let(viewModel::rawLabelOf).orEmpty()
        val current = shortcut?.edit ?: openingEdit(viewModel, app, placed, rawLabel)

        dressForPreview(context, dialog, binding)
        if (viewModel.state.value.prefs.labsShowComponent && app != null && shortcut == null) {
            binding.editComponent.text = "${app.packageName}/${app.className}"
            binding.editComponent.visibility = android.view.View.VISIBLE
        }
        binding.hideLabelSwitch.isChecked = current.hideLabel
        // The whole row toggles it, as the sheet's other switch rows do.
        binding.hideLabelRow.setOnClickListener { binding.hideLabelSwitch.toggle() }

        // The name with no edit: shown when the field is cleared, and saved
        // when it's left empty or matches.
        val defaultLabel = shortcut?.let { it.originalLabel ?: it.label } ?: rawLabel
        binding.editLabelLayout.placeholderText = defaultLabel
        // The field opens on the name shown now, the user's own or the
        // app's, as a folder's does, so a small change is a small edit.
        binding.editLabel.setText(shortcut?.label ?: current.customLabel ?: defaultLabel)
        // An app's search keywords (#116) are the drawer entry's, whichever
        // copy's sheet this is; a shortcut has none.
        if (shortcut == null && app != null) {
            binding.editKeywordsLayout.visibility = android.view.View.VISIBLE
            binding.editKeywords.setText(viewModel.overrideFor(app).searchKeywords.orEmpty())
            // Pause before opening (#123), the drawer entry's likewise.
            binding.pauseRow.visibility = android.view.View.VISIBLE
            binding.pauseSwitch.isChecked = viewModel.overrideFor(app).pauseBeforeOpening
            binding.pauseRow.setOnClickListener { binding.pauseSwitch.toggle() }
        }
        val draft = AppEditDraft(binding, scope, viewModel, defaultLabel, saved = current)
        draft.preview = shortcut?.preview ?: app?.let { a -> { edit -> viewModel.appCatalog().previewIcon(a, edit) } }
        draft.bind()
        bindIconRow(scope, viewModel, draft, pickPhoto, app)

        if (swipeLabels != null && onEditSwipe != null) {
            // Track the labels locally: the picker commits asynchronously, so
            // re-reading model state right after a pick would still be stale;
            // the picker hands back the chosen label directly instead.
            var upLabel = swipeLabels(false)
            var downLabel = swipeLabels(true)
            fun render() {
                val none = context.getString(R.string.swipe_none)
                binding.swipeUpValue.text = upLabel ?: none
                binding.swipeDownValue.text = downLabel ?: none
            }
            binding.swipeUpRow.visibility = android.view.View.VISIBLE
            binding.swipeDownRow.visibility = android.view.View.VISIBLE
            render()
            binding.swipeUpRow.setOnClickListener {
                onEditSwipe(false) { picked -> upLabel = picked; render() }
            }
            binding.swipeDownRow.setOnClickListener {
                onEditSwipe(true) { picked -> downLabel = picked; render() }
            }
        }

        if (shortcut != null) {
            binding.resetButton.setOnClickListener { draft.reset(AppOverride()) }
            binding.saveButton.setOnClickListener {
                // A shortcut's name is saved on the item, not in the edit.
                shortcut.onSave(draft.nameToSave(), draft.edit().copy(customLabel = null))
                dialog.dismiss()
            }
            dialog.show()
            return
        }
        // From here on an app is being edited.
        app ?: return

        val groups = DrawerGroupsPick.forSheet(context, viewModel, app, fromDrawer, binding)
        val category = SmartCategoryRow.bind(context, scope, viewModel, app, binding)

        // Reset clears the icon and name edits in the sheet, not the groups
        // (those are where the app lives, as Select apps sets them) nor the
        // search keywords, which are how it is found, nor the pause before
        // opening (#123). Like
        // every other change it lands with Save, so a stray tap costs nothing.
        // A placed copy with no edit of its own draws the drawer's icon.
        binding.resetButton.setOnClickListener {
            draft.reset(if (placed != null) viewModel.overrideFor(app) else AppOverride())
        }

        binding.saveButton.setOnClickListener {
            save(viewModel, app, placed, draft.edit().takeUnless { it.isEmpty() }, draft.keywords(), draft.pause())
            groups?.save()
            category?.save()
            dialog.dismiss()
        }

        dialog.show()
    }

    // The preview names the item, so the sheet has no title of its own;
    // Cancel closes it without saving. Its
    // card is a hole through the sheet (WallpaperWell); what shows through
    // it is the launcher's window, so the launcher's own content fades out
    // while the sheet is up, leaving that window showing only the wallpaper,
    // and the sheet doesn't dim it. The sheet covers nearly the whole
    // screen, so nothing is lost; the content comes back as it closes.
    private fun dressForPreview(context: Context, dialog: android.app.Dialog, binding: SheetAppEditBinding) {
        binding.editTitle.visibility = android.view.View.GONE
        binding.cancelButton.setOnClickListener { dialog.dismiss() }
        dialog.window?.let { window ->
            window.setFormat(android.graphics.PixelFormat.TRANSLUCENT)
            window.setDimAmount(0f)
        }
        val home = context.findActivity()?.findViewById<android.view.View>(android.R.id.content) ?: return
        home.animate().alpha(0f).setDuration(HOME_FADE_MS)
        dialog.setOnDismissListener { home.animate().alpha(1f).setDuration(HOME_FADE_MS) }
    }

    private fun Context.findActivity(): android.app.Activity? {
        var current: Context? = this
        while (current is android.content.ContextWrapper) {
            if (current is android.app.Activity) return current
            current = current.baseContext
        }
        return null
    }

    private const val HOME_FADE_MS = 150L

    // A placed copy's edit is its own; the drawer's is the app's. Null resets.
    // The search keywords and the pause before opening are always the
    // drawer entry's, kept through a reset, and so is its pop-up widget
    // (#129), which this sheet doesn't show.
    private fun save(
        viewModel: LauncherViewModel,
        app: LaunchableApp,
        placed: com.hypernova.launcher.data.LauncherItem?,
        edit: AppOverride?,
        keywords: String?,
        pause: Boolean
    ) {
        if (placed != null) {
            viewModel.setItemAppEdit(placed, app, edit)
            val drawer = viewModel.overrideFor(app)
            if (keywords != drawer.searchKeywords || pause != drawer.pauseBeforeOpening) {
                viewModel.setAppOverride(app) { it.copy(searchKeywords = keywords, pauseBeforeOpening = pause) }
            }
        } else {
            viewModel.setAppOverride(app) {
                (edit ?: AppOverride()).copy(
                    searchKeywords = keywords,
                    pauseBeforeOpening = pause,
                    popupWidgetProvider = it.popupWidgetProvider,
                    popupWidgetId = it.popupWidgetId
                )
            }
        }
    }

    // An app's edit as its Edit opens. A placed copy's: its own name (the
    // one it was placed with, when that isn't the app's), its hidden label,
    // and its own icon or the drawer's. Else the drawer's.
    private fun openingEdit(
        viewModel: LauncherViewModel,
        app: LaunchableApp?,
        item: com.hypernova.launcher.data.LauncherItem?,
        rawLabel: String
    ): AppOverride {
        if (item == null) return app?.let(viewModel::overrideFor) ?: AppOverride()
        val shown = viewModel.overrideFor(item) ?: AppOverride()
        return shown.copy(customLabel = shown.customLabel ?: item.label.takeIf { it.isNotEmpty() && it != rawLabel })
    }

    // One row for the icon, wherever it comes from: Default, another app's
    // icon, a photo or an icon pack. A pick lands in the draft, and the
    // preview shows it at once.
    private fun bindIconRow(
        scope: CoroutineScope,
        viewModel: LauncherViewModel,
        draft: AppEditDraft,
        pickPhoto: PhotoPicker?,
        // The app behind the item: a pack's own icons for it lead its grid.
        app: LaunchableApp?
    ) {
        val context = draft.binding.root.context
        draft.binding.iconRow.setOnClickListener {
            val onPhoto = pickPhoto?.let { picker ->
                { fromFiles: Boolean ->
                    picker(fromFiles) { uri ->
                        if (uri == null) return@picker
                        // Crop + encode off the main thread; the sheet stays
                        // open and commits the result with Save like every
                        // other field.
                        scope.launch {
                            val encoded = withContext(Dispatchers.IO) {
                                GalleryIconCodec.encode(context.applicationContext, uri)
                            }
                            if (encoded == null) {
                                Toast.makeText(context, R.string.photo_load_failed, Toast.LENGTH_SHORT).show()
                                return@launch
                            }
                            draft.photo = encoded
                            draft.pack = null
                            draft.icon = null
                            draft.refresh()
                        }
                    }
                }
            }
            IconPickerSheet.show(
                context, scope, viewModel, onPickPhoto = onPhoto, forApp = app
            ) { pack, name ->
                draft.pack = pack
                draft.icon = name
                // A pack icon (or a reset to default) replaces any photo.
                draft.photo = null
                draft.refresh()
            }
        }
    }
}

// The Edit sheet's Smart folder row: Automatic (naming the category the app
// gets on its own) or one of the categories. Like the sheet's other rows the
// pick lands with Save; it is the app's, whichever copy's sheet set it.
private class SmartCategoryRow private constructor(
    private val viewModel: LauncherViewModel,
    private val app: LaunchableApp,
    private val saved: SmartCategory?
) {
    var picked: SmartCategory? = saved

    fun save() {
        if (picked != saved) viewModel.setSmartCategory(app, picked)
    }

    companion object {
        // Null while Smart folders is off (there is no folder to sort into),
        // and for an app the folders leave out (private space, hidden, a
        // work app under the Work tab, or one in the user's own folder): a
        // pick there would be saved and shown but do nothing.
        fun bind(
            context: Context,
            scope: CoroutineScope,
            viewModel: LauncherViewModel,
            app: LaunchableApp,
            binding: SheetAppEditBinding
        ): SmartCategoryRow? {
            if (!viewModel.state.value.prefs.smartFolders || !viewModel.smartCategoryApplies(app)) return null
            val row = SmartCategoryRow(viewModel, app, viewModel.smartCategoryPick(app))
            var automatic: SmartCategory? = null
            fun automaticLabel(): String = automatic?.let {
                context.getString(R.string.smart_category_automatic_is, context.getString(EnumLabels.of(it)))
            } ?: context.getString(R.string.smart_category_automatic)
            fun render() {
                binding.smartCategoryValue.text =
                    row.picked?.let { context.getString(EnumLabels.of(it)) } ?: automaticLabel()
            }
            binding.smartCategoryRow.visibility = android.view.View.VISIBLE
            render()
            scope.launch {
                automatic = viewModel.automaticSmartCategory(app)
                render()
            }
            binding.smartCategoryRow.setOnClickListener {
                val choices = listOf<SmartCategory?>(null) + SmartCategory.entries
                val labels = choices.map { choice ->
                    choice?.let { context.getString(EnumLabels.of(it)) } ?: automaticLabel()
                }
                MaterialAlertDialogBuilder(context)
                    .setTitle(R.string.smart_category)
                    .setSingleChoiceItems(labels.toTypedArray(), choices.indexOf(row.picked)) { dialog, which ->
                        dialog.dismiss()
                        row.picked = choices[which]
                        render()
                    }
                    .setNegativeButton(R.string.cancel, null)
                    .showTracked()
            }
            return row
        }
    }
}

// A photo source (gallery or files), then the picked image's uri, or null.
typealias PhotoPicker = (fromFiles: Boolean, onPicked: (android.net.Uri?) -> Unit) -> Unit

// Source -> icon-grid picker; used for per-app icons and folder icons. The
// sources: Default, every installed app's own icon, a photo, each icon pack.
// It opens on the source picked from last, with All sources back to the
// list, and a Recent row of the icons picked lately (#102).
object IconPickerSheet {

    // Three callers, each passing only what it has; the optional pair has defaults.
    @Suppress("LongParameterList")
    fun show(
        context: Context,
        scope: CoroutineScope,
        viewModel: LauncherViewModel,
        // When set, photo entries (gallery, files) hand the source back.
        onPickPhoto: ((fromFiles: Boolean) -> Unit)? = null,
        // The app being edited, if any: each pack's grid opens with that
        // pack's own icons for it.
        forApp: LaunchableApp? = null,
        // A folder's apps (#255): their own icons lead the App icons grid,
        // and their pack icons lead each pack's grid.
        folderApps: List<LaunchableApp> = emptyList(),
        onPick: (pack: String?, name: String?) -> Unit
    ) {
        val leaders = forApp?.let(::listOf) ?: folderApps
        scope.launch {
            val packs = viewModel.availableIconPacks()
            val packNames = packs.map { it.packageName }.toSet()
            // The memory's file is read (and a pruned list written) off the
            // main thread. A recent app icon is checked against every
            // profile's copy, as picked; with no app list yet (Settings'
            // own, still loading) it is hidden, not forgotten.
            val apps = viewModel.state.value.apps.filterNot { it.privateSpace }
            val (recents, lastSource) = withContext(Dispatchers.IO) {
                val memory = IconPickerMemory(context)
                memory.kept(
                    installed = { recent ->
                        if (AppIconSource.isAppIcon(recent.pack)) appInstalled(apps, recent.name) else recent.pack in packNames
                    },
                    known = { recent -> !AppIconSource.isAppIcon(recent.pack) || apps.isNotEmpty() }
                ) to memory.lastSource()
            }
            lateinit var sources: () -> Unit
            val opening = Opening(leaders, recents) { sources() }
            // Each entry pairs its label with the action tapping it runs.
            // App icons come first after Default: the built-in source.
            val entries = buildList<Pair<String, () -> Unit>> {
                add(context.getString(R.string.option_default) to { onPick(null, null) })
                add(
                    context.getString(R.string.icon_source_apps) to { showAppGrid(context, viewModel, opening, onPick) }
                )
                if (onPickPhoto != null) {
                    add(context.getString(R.string.photo_from_gallery) to { onPickPhoto(false) })
                    add(context.getString(R.string.photo_from_files) to { onPickPhoto(true) })
                }
                packs.forEach { pack ->
                    add(pack.label to { scope.showGrid(context, viewModel, pack.packageName, pack.label, opening, onPick) })
                }
            }
            sources = {
                MaterialAlertDialogBuilder(context)
                    .setTitle(R.string.change_icon)
                    .setItems(entries.map { it.first }.toTypedArray()) { _, which -> entries[which].second() }
                    .setNegativeButton(R.string.cancel, null)
                    .showTracked()
            }
            // Nothing saved, or its pack gone: the source list, as before.
            when (val last = IconRecents.openOn(lastSource, packNames)) {
                null -> sources()
                AppIconSource.PACK -> showAppGrid(context, viewModel, opening, onPick)
                else -> scope.showGrid(
                    context, viewModel, last, packs.first { it.packageName == last }.label, opening, onPick
                )
            }
        }
    }

    // Whether a picked app icon's app is still on the phone, in the profile
    // it was picked from: a folder's work-profile copy leads the grid by
    // its own name, which the one-per-app list (appChoices) may not hold.
    private fun appInstalled(apps: List<LaunchableApp>, name: String): Boolean {
        val source = AppIconSource.appOf(name) ?: return false
        return apps.any {
            it.packageName == source.packageName && it.className == source.className &&
                it.userSerial == source.userSerial
        }
    }

    // What a grid opened from the source list carries: the app(s) whose
    // icons lead it, the Recent row, and the way back to the list. A grid
    // opened straight from Pack coverage has neither of the last two.
    private class Opening(
        val leaders: List<LaunchableApp>,
        val recents: List<RecentIcon> = emptyList(),
        val onSources: (() -> Unit)? = null
    )

    // Straight to one pack's grid for one app, with no source list first:
    // Icons > Pack coverage's apps the applied pack has no icon for (#83).
    fun showPack(
        context: Context,
        scope: CoroutineScope,
        viewModel: LauncherViewModel,
        packPackage: String,
        forApp: LaunchableApp,
        onPick: (pack: String?, name: String?) -> Unit
    ) {
        scope.showGrid(context, viewModel, packPackage, title = "", Opening(listOf(forApp)), onPick)
    }

    // `title` is the pack's name, heading its icons under the Recent row.
    @Suppress("LongParameterList")
    private fun CoroutineScope.showGrid(
        context: Context,
        viewModel: LauncherViewModel,
        packPackage: String,
        title: String,
        opening: Opening,
        onPick: (String?, String?) -> Unit
    ) {
        val leaders = opening.leaders
        launch {
            val names = viewModel.packDrawableNames(packPackage)
            val matches = withContext(Dispatchers.Default) {
                leaders.flatMap { app ->
                    viewModel.appCatalog().packMatches(packPackage, app.packageName, app.className)
                }.distinct()
            }
            if (names.isEmpty() && matches.isEmpty()) {
                Toast.makeText(context, R.string.no_icons_in_pack, Toast.LENGTH_SHORT).show()
                // Opened on a remembered pack since emptied: the list instead.
                opening.onSources?.invoke()
                return@launch
            }
            val featured = matches.takeIf { it.isNotEmpty() }?.let {
                Featured(leaders.singleOrNull()?.label, it)
            }
            val grid = IconGrid(packPackage, names, featured = featured, title = title, recents = opening.recents)
            showIconGrid(context, viewModel, grid, opening.onSources, onPick)
        }
    }

    // Every installed app's own icon, A-Z by the app's name, unlabelled
    // (a long press names one). A work profile's copy of an app looks
    // the same, so each app shows once; private space apps stay off the
    // home screen, so they aren't offered. A folder's apps lead, in the
    // folder's order (#255).
    private fun showAppGrid(
        context: Context,
        viewModel: LauncherViewModel,
        opening: Opening,
        onPick: (String?, String?) -> Unit
    ) {
        val apps = appChoices(viewModel)
        val lead = opening.leaders.filterNot { it.privateSpace }.distinctBy { "${it.packageName}/${it.className}" }
        val featured = lead.takeIf { it.isNotEmpty() }?.let {
            Featured(it.singleOrNull()?.label, it.map(AppIconSource::nameFor))
        }
        val grid = IconGrid(
            AppIconSource.PACK, apps.map(AppIconSource::nameFor), apps.map { it.label }, featured,
            title = context.getString(R.string.icon_source_apps), recents = opening.recents
        )
        showIconGrid(context, viewModel, grid, opening.onSources, onPick)
    }

    private fun appChoices(viewModel: LauncherViewModel): List<LaunchableApp> =
        viewModel.state.value.apps
            .filterNot { it.privateSpace }
            .distinctBy { "${it.packageName}/${it.className}" }

    // What the icon row shows for a pick from a grid: the pack drawable's
    // name, or the name of the app whose icon it is.
    fun pickLabel(viewModel: LauncherViewModel, pack: String?, name: String): String {
        val source = AppIconSource.appOf(name)?.takeIf { AppIconSource.isAppIcon(pack) } ?: return name
        return viewModel.state.value.apps.firstOrNull {
            it.packageName == source.packageName && it.className == source.className &&
                it.userSerial == source.userSerial
        }?.label ?: source.packageName
    }

    // One grid's icons: a pack's drawables, or the app icons by name.
    private class IconGrid(
        val packPackage: String,
        val names: List<String>,
        // Read out and shown on a long press; null for a pack's drawables.
        val labels: List<String>? = null,
        // The pack's own icons for the app being edited, on their own row(s)
        // above the whole pack.
        val featured: Featured? = null,
        // The source's name, heading its icons below the Recent row.
        val title: String = "",
        // Icons picked lately, from any source, on a row of their own.
        val recents: List<RecentIcon> = emptyList()
    )

    // `appLabel` keeps the row through a search for the app's name: packs
    // rarely name a drawable after the app ("Gmail" is not "gmail" in many).
    // A folder's row (no one app's name) shows only with no search.
    private class Featured(val appLabel: String?, val names: List<String>)

    // What the grid shows: one icon (its index into IconGrid.names, or -1
    // for a featured icon outside that list's order; a recent one names its
    // own pack), an empty gap that fills the rest of a row, or a heading
    // across the row.
    private sealed interface Cell {
        data class Icon(val name: String, val index: Int, val pack: String? = null) : Cell
        data class Gap(val span: Int) : Cell
        data class Header(val text: String) : Cell
    }

    // The grid's cells for the indices a search kept. With something
    // featured, and no search or one for the app's name: the app's own
    // icons, then the rest from the start of the next row.
    // With no search, the Recent row leads under its heading, and the
    // source's own icons follow under theirs.
    private fun cells(grid: IconGrid, indices: List<Int>, query: String, recentTitle: String): List<Cell> {
        val body = bodyCells(grid, indices, query)
        if (query.isNotBlank() || grid.recents.isEmpty()) return body
        return buildList {
            add(Cell.Header(recentTitle))
            grid.recents.forEach { add(Cell.Icon(it.name, -1, it.pack)) }
            if (grid.title.isNotEmpty()) add(Cell.Header(grid.title))
            addAll(body)
        }
    }

    private fun bodyCells(grid: IconGrid, indices: List<Int>, query: String): List<Cell> {
        val all = indices.map { Cell.Icon(grid.names[it], it) }
        val featured = grid.featured?.takeIf {
            val label = it.appLabel
            query.isBlank() || (label != null && IconSearch.words(label).contains(IconSearch.words(query)))
        } ?: return all
        return buildList {
            featured.names.forEach { add(Cell.Icon(it, -1)) }
            val rest = featured.names.size % GRID_COLUMNS
            if (rest != 0 && all.isNotEmpty()) add(Cell.Gap(GRID_COLUMNS - rest))
            addAll(all)
        }
    }

    private fun showIconGrid(
        context: Context,
        viewModel: LauncherViewModel,
        grid: IconGrid,
        onSources: (() -> Unit)?,
        onPick: (String?, String?) -> Unit
    ) {
        val binding = SheetIconPickerBinding.inflate(LayoutInflater.from(context))
        val dialog = com.hypernova.launcher.ui.Sheets.open(context)
        dialog.setContentView(binding.root)
        val memory = IconPickerMemory(context)
        val adapter = IconChoiceAdapter(viewModel, grid) { pack, name ->
            memory.picked(RecentIcon(pack, name))
            onPick(pack, name)
            dialog.dismiss()
        }
        dialog.setOnDismissListener { adapter.close() }
        if (onSources != null) {
            binding.iconSources.visibility = android.view.View.VISIBLE
            binding.iconSources.setOnClickListener {
                dialog.dismiss()
                onSources()
            }
        }
        val recentTitle = context.getString(R.string.icon_picker_recent)
        adapter.show(cells(grid, grid.names.indices.toList(), query = "", recentTitle))
        binding.iconGrid.layoutManager = androidx.recyclerview.widget.GridLayoutManager(context, GRID_COLUMNS).apply {
            spanSizeLookup = object : androidx.recyclerview.widget.GridLayoutManager.SpanSizeLookup() {
                override fun getSpanSize(position: Int): Int = adapter.spanAt(position)
            }
        }
        binding.iconGrid.adapter = adapter
        // Filters as you type; a scan of names only, so a pack of
        // thousands keeps up. The sheet sits above the keyboard.
        binding.iconSearch.doAfterTextChanged { text ->
            val query = text?.toString().orEmpty()
            val kept = IconSearch.filter(grid.names, grid.labels, query)
            adapter.show(cells(grid, kept, query, recentTitle))
            binding.iconGrid.scrollToPosition(0)
        }
        dialog.window?.setSoftInputMode(android.view.WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE)
        dialog.show()
    }

    private const val GRID_COLUMNS = 5

    private class IconChoiceAdapter(
        private val viewModel: LauncherViewModel,
        private val grid: IconGrid,
        private val onPick: (pack: String, name: String) -> Unit
    ) : androidx.recyclerview.widget.RecyclerView.Adapter<IconChoiceAdapter.Holder>() {

        class Holder(val view: android.view.View) :
            androidx.recyclerview.widget.RecyclerView.ViewHolder(view)

        // The cells on show: titles and icons, or a search's matches.
        private var shown: List<Cell> = emptyList()

        // Icons are decoded off the main thread, a few at a time, and put in
        // as they come: a pack of large art took the sheet's first frame
        // hostage to every icon on it, and scrolling stuttered (#288).
        private val decoder = java.util.concurrent.Executors.newFixedThreadPool(DECODERS) { task ->
            Thread(task, "icon-picker").apply { isDaemon = true }
        }
        private val decoded = android.util.LruCache<String, android.graphics.drawable.Drawable>(DECODED_KEPT)
        private val main = android.os.Handler(android.os.Looper.getMainLooper())

        fun close() {
            decoder.shutdownNow()
        }

        @android.annotation.SuppressLint("NotifyDataSetChanged")
        fun show(cells: List<Cell>) {
            shown = cells
            notifyDataSetChanged()
        }

        fun spanAt(position: Int): Int = when (val cell = shown.getOrNull(position)) {
            is Cell.Gap -> cell.span
            is Cell.Header -> GRID_COLUMNS
            else -> 1
        }

        override fun getItemViewType(position: Int): Int = when (shown[position]) {
            is Cell.Gap -> TYPE_GAP
            is Cell.Header -> TYPE_HEADER
            is Cell.Icon -> TYPE_ICON
        }

        override fun onCreateViewHolder(parent: android.view.ViewGroup, viewType: Int): Holder {
            val inflater = LayoutInflater.from(parent.context)
            return when (viewType) {
                TYPE_GAP -> Holder(android.view.View(parent.context))
                TYPE_HEADER -> Holder(inflater.inflate(R.layout.item_icon_choice_header, parent, false))
                else -> Holder(inflater.inflate(R.layout.item_icon_choice, parent, false))
            }
        }

        override fun getItemCount(): Int = shown.size

        override fun onBindViewHolder(holder: Holder, position: Int) {
            when (val cell = shown[position]) {
                is Cell.Gap -> Unit
                is Cell.Header -> (holder.view as android.widget.TextView).text = cell.text
                is Cell.Icon -> bindIcon(holder.view as android.widget.ImageView, cell)
            }
        }

        private fun bindIcon(view: android.widget.ImageView, cell: Cell.Icon) {
            // Lazy per-bind decode: the RecyclerView only materializes what
            // scrolls into view, so a 3,000-icon pack stays tractable.
            // A recent icon can come from another pack than the grid's.
            val pack = cell.pack ?: grid.packPackage
            val key = "$pack\t${cell.name}"
            view.tag = key
            // A copy: the same icon can show twice, in the app's matches
            // and in the list.
            val ready = decoded.get(key)
            view.setImageDrawable(ready?.constantState?.newDrawable() ?: ready)
            if (ready == null) decode(view, pack, cell.name, key)
            // Each cell its own name: a pack drawable's, read from its name
            // ("ic_calendar_2" as "calendar 2"), where every cell was "App
            // icon" (B129). A recent app icon goes by its app's name.
            val label = cell.pack?.takeIf(AppIconSource::isAppIcon)?.let { pickLabel(viewModel, it, cell.name) }
                ?: grid.labels?.getOrNull(cell.index)
                ?: cell.name.substringAfterLast('/').removePrefix("ic_").replace('_', ' ').trim()
                    .takeIf { it.isNotEmpty() }
            view.contentDescription = label ?: view.context.getString(R.string.app_icon)
            view.tooltipText = label
            view.setOnClickListener { onPick(pack, cell.name) }
        }

        private fun decode(view: android.widget.ImageView, pack: String, name: String, key: String) {
            val catalog = viewModel.appCatalog()
            runCatching {
                decoder.execute {
                    // A cell scrolled past before its turn came needs nothing.
                    if (view.tag != key) return@execute
                    val icon = catalog.packDrawable(pack, name) ?: return@execute
                    main.post {
                        decoded.put(key, icon)
                        if (view.tag == key) view.setImageDrawable(icon.constantState?.newDrawable() ?: icon)
                    }
                }
            }
        }

        private companion object {
            const val TYPE_ICON = 0
            const val TYPE_GAP = 1
            const val TYPE_HEADER = 2

            // Threads decoding the picker's icons.
            const val DECODERS = 2

            // Decoded icons kept, a few screens' worth, for scrolling back.
            const val DECODED_KEPT = 200
        }
    }
}
