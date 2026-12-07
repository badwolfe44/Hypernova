package com.hypernova.launcher.ui

import android.content.Context
import android.view.LayoutInflater
import android.view.View
import android.widget.Toast
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.hypernova.launcher.R
import com.hypernova.launcher.data.DrawerGroup
import com.hypernova.launcher.data.FolderCover
import com.hypernova.launcher.data.GalleryIconCodec
import com.hypernova.launcher.data.ItemType
import com.hypernova.launcher.data.LaunchableApp
import com.hypernova.launcher.data.LauncherItem
import com.hypernova.launcher.databinding.SheetAppEditBinding
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

// A placed folder's Edit sheet (a launcher action's too): name, Hide label
// (folders only), icon (and Reshape, for a custom one), Keep sorted A to Z,
// Swipe to open folder with its cover app and Show cover app (#127), and the
// swipe up and down actions. It is the app Edit sheet's layout with the
// app-only rows hidden. Name, label, icon and Reshape commit with Save, like
// the app sheet's fields; the swipe switch and actions commit at once, as the
// app sheet's swipe rows do. A folder's name may be left blank.
object FolderEditSheet {

    fun show(
        context: Context,
        scope: CoroutineScope,
        viewModel: LauncherViewModel,
        folder: LauncherItem,
        // Host-provided photo picker (the ActivityResult launcher is
        // registered on the activity).
        pickPhoto: PhotoPicker,
        // Opens the host's swipe action picker, calling back with the chosen
        // label (null = cleared) so the row can refresh without racing the
        // async model write.
        onEditSwipe: (down: Boolean, onPicked: (String?) -> Unit) -> Unit
    ) {
        val binding = SheetAppEditBinding.inflate(LayoutInflater.from(context))
        val dialog = Sheets.open(context)
        dialog.setContentView(binding.root)

        val originalName = folder.label
        val originalPack = folder.customIconPack
        val originalIcon = folder.customIconName
        val originalPhoto = folder.iconBase64
        val originalRaw = folder.iconRaw
        val icon = IconChoice(originalPack, originalIcon, originalPhoto, originalRaw)

        binding.editTitle.text = context.shownFolderName(originalName)
        binding.editLabel.setText(originalName)
        hideAppRows(binding)
        bindIconRows(scope, viewModel, binding, icon, pickPhoto, folderApps(viewModel, folder))
        val isFolder = folder.itemType == ItemType.FOLDER
        val originalHidden = (viewModel.state.value.model.items.firstOrNull { it.id == folder.id } ?: folder).hideLabel
        if (isFolder) bindHideLabel(binding, originalHidden)

        // Read live, so a re-open shows what a just-committed pick left.
        fun live(): LauncherItem? = viewModel.state.value.model.items.firstOrNull { it.id == folder.id }
        var swipeToOpen = live()?.swipeToOpen ?: folder.swipeToOpen
        var upLabel = live()?.swipeLabel
        var downLabel = live()?.swipeLabelDown
        fun renderSwipes() {
            val none = context.getString(R.string.swipe_none)
            // While the switch is on the swipe up is the folder's own; the
            // action it held is kept and comes back when the switch goes off.
            binding.swipeUpValue.text = if (swipeToOpen) context.getString(R.string.open_folder) else upLabel ?: none
            binding.swipeUpRow.isEnabled = !swipeToOpen
            binding.swipeUpRow.alpha = if (swipeToOpen) DISABLED_ALPHA else 1f
            binding.swipeDownValue.text = downLabel ?: none
        }
        // A locked desktop keeps the name and icon editable but hides the
        // swipe rows, as an app's Edit does.
        val swipeRows = if (com.hypernova.launcher.ui.LauncherModes.locked(viewModel.state.value.prefs)) View.GONE else View.VISIBLE
        binding.swipeToOpenRow.visibility = if (isFolder) swipeRows else View.GONE
        binding.swipeUpRow.visibility = swipeRows
        binding.swipeDownRow.visibility = swipeRows
        binding.swipeToOpenSwitch.isChecked = swipeToOpen
        renderSwipes()
        // Folder covers (#127): the app a tap opens and whether the folder
        // wears it, shown while the folder opens on a swipe. Both commit at
        // once, as the swipe switch does.
        var coverId = (live() ?: folder).coverId
        fun renderCover() {
            val rows = if (isFolder && swipeToOpen) swipeRows else View.GONE
            binding.coverAppRow.visibility = rows
            binding.showCoverRow.visibility = rows
            val picked = FolderCover.choices(viewModel.folderMembers(folder.id)).firstOrNull { it.id == coverId }
            binding.coverAppValue.text = picked?.let { memberLabel(viewModel, it) }
                ?: context.getString(R.string.folder_cover_first)
        }
        binding.showCoverSwitch.isChecked = (live() ?: folder).showCover
        renderCover()
        binding.coverAppRow.setOnClickListener {
            val choices = FolderCover.choices(viewModel.folderMembers(folder.id))
            val labels = listOf(context.getString(R.string.folder_cover_first)) +
                choices.map { memberLabel(viewModel, it) }
            // First app is the first place; a pick gone from the folder is it too.
            val checked = choices.indexOfFirst { it.id == coverId } + 1
            MaterialAlertDialogBuilder(context)
                .setTitle(R.string.folder_cover_app)
                .setSingleChoiceItems(labels.toTypedArray(), checked) { picker, which ->
                    picker.dismiss()
                    coverId = choices.getOrNull(which - 1)?.id
                    viewModel.setFolderCover(folder.id, coverId)
                    renderCover()
                }
                .setNegativeButton(R.string.cancel, null)
                .showTracked()
        }
        binding.showCoverRow.setOnClickListener { binding.showCoverSwitch.toggle() }
        binding.showCoverSwitch.setOnCheckedChangeListener { _, checked ->
            viewModel.setFolderShowCover(folder.id, checked)
        }
        // Keep sorted A to Z changes the folder's order, so a locked desktop
        // hides it with the swipe rows. It commits at once, as they do.
        binding.keepSortedRow.visibility = if (isFolder) swipeRows else View.GONE
        binding.keepSortedSwitch.isChecked = live()?.keepSorted ?: folder.keepSorted
        binding.keepSortedRow.setOnClickListener { binding.keepSortedSwitch.toggle() }
        binding.keepSortedSwitch.setOnCheckedChangeListener { _, checked ->
            viewModel.setFolderKeepSorted(folder.id, checked)
        }
        binding.swipeToOpenRow.setOnClickListener { binding.swipeToOpenSwitch.toggle() }
        binding.swipeToOpenSwitch.setOnCheckedChangeListener { _, checked ->
            swipeToOpen = checked
            viewModel.setFolderSwipeToOpen(folder.id, checked)
            renderSwipes()
            renderCover()
        }
        binding.swipeUpRow.setOnClickListener {
            onEditSwipe(false) { picked -> upLabel = picked; renderSwipes() }
        }
        binding.swipeDownRow.setOnClickListener {
            onEditSwipe(true) { picked -> downLabel = picked; renderSwipes() }
        }

        binding.cancelButton.setOnClickListener { dialog.dismiss() }
        binding.saveButton.setOnClickListener {
            val typed = binding.editLabel.text?.toString().orEmpty().trim()
            if (typed != originalName) {
                // A folder's name may be cleared; a shortcut keeps the one it
                // has (renameShortcut).
                if (isFolder) viewModel.renameFolder(folder.id, typed) else viewModel.renameShortcut(folder.id, typed)
            }
            val hideLabel = binding.hideLabelSwitch.isChecked
            if (isFolder && hideLabel != originalHidden) viewModel.setFolderHideLabel(folder.id, hideLabel)
            if (icon.pack != originalPack || icon.name != originalIcon || icon.photo != originalPhoto) {
                if (icon.photo != null) {
                    viewModel.setFolderIcon(folder.id, null, null, icon.photo)
                } else {
                    viewModel.setFolderIcon(folder.id, icon.pack, icon.name)
                }
            }
            if (icon.savedRaw != originalRaw) viewModel.setFolderIconRaw(folder.id, icon.savedRaw)
            dialog.dismiss()
        }

        dialog.show()
    }

    // A drawer folder's name and icon, opened from its Drawer groups page,
    // which has its Hide label. The same rows as a placed folder's. Its apps
    // have no home screen icon to swipe.
    fun showDrawerFolder(
        context: Context,
        scope: CoroutineScope,
        viewModel: LauncherViewModel,
        group: DrawerGroup,
        pickPhoto: PhotoPicker
    ) {
        val binding = SheetAppEditBinding.inflate(LayoutInflater.from(context))
        val dialog = Sheets.open(context)
        dialog.setContentView(binding.root)

        val icon = IconChoice(group.iconPack, group.iconName, group.iconBase64, group.iconRaw)
        val original = icon.copy()
        binding.editTitle.text = group.name
        binding.editLabel.setText(group.name)
        hideAppRows(binding)
        binding.swipeToOpenRow.visibility = View.GONE
        binding.swipeUpRow.visibility = View.GONE
        binding.swipeDownRow.visibility = View.GONE
        bindIconRows(scope, viewModel, binding, icon, pickPhoto, viewModel.appsInGroup(group))

        binding.cancelButton.setOnClickListener { dialog.dismiss() }
        binding.saveButton.setOnClickListener {
            val typed = binding.editLabel.text?.toString().orEmpty().trim()
            if (typed.isNotEmpty()) viewModel.renameGroup(group, typed)
            if (icon.copy(raw = icon.savedRaw) != original) {
                viewModel.setGroupIcon(
                    group.id,
                    group.copy(
                        iconPack = icon.pack, iconName = icon.name, iconBase64 = icon.photo, iconRaw = icon.savedRaw
                    )
                )
            }
            dialog.dismiss()
        }

        dialog.show()
    }

    // What the icon rows hold until Save.
    private data class IconChoice(var pack: String?, var name: String?, var photo: String?, var raw: Boolean) {
        val isCustom: Boolean get() = photo != null || name != null

        // Back on the default icon, a later custom one starts reshaped.
        val savedRaw: Boolean get() = raw && isCustom
    }

    // A placed folder's; the whole row toggles it, as in the app sheet.
    private fun bindHideLabel(binding: SheetAppEditBinding, hidden: Boolean) {
        binding.hideLabelRow.visibility = View.VISIBLE
        binding.hideLabelSwitch.isChecked = hidden
        binding.hideLabelRow.setOnClickListener { binding.hideLabelSwitch.toggle() }
    }

    // A folder's sheet keeps its name, icon and swipe rows, and a placed one
    // gets Hide label back (bindHideLabel); the preview, style and shape are
    // an app's.
    private fun hideAppRows(binding: SheetAppEditBinding) {
        binding.previewCard.visibility = View.GONE
        binding.hideLabelRow.visibility = View.GONE
        binding.shapeRow.visibility = View.GONE
        binding.variantRow.visibility = View.GONE
        binding.resetButton.visibility = View.GONE
    }

    // The sheet's parts plus the folder's apps; the apps lead the picker.
    @Suppress("LongParameterList")
    private fun bindIconRows(
        scope: CoroutineScope,
        viewModel: LauncherViewModel,
        binding: SheetAppEditBinding,
        icon: IconChoice,
        pickPhoto: PhotoPicker,
        // The folder's apps, whose icons lead the picker's grids (#255).
        apps: List<LaunchableApp>
    ) {
        val context = binding.root.context
        fun renderIcon() {
            binding.iconValue.text = icon.photo?.let { context.getString(R.string.icon_photo) }
                ?: icon.name?.let { IconPickerSheet.pickLabel(viewModel, icon.pack, it) }
                ?: context.getString(R.string.option_default)
            // The default icon is the folder's own preview: nothing to fit.
            binding.reshapeRow.visibility = if (icon.isCustom) View.VISIBLE else View.GONE
        }
        renderIcon()
        binding.reshapeSwitch.isChecked = !icon.raw
        binding.reshapeRow.setOnClickListener { binding.reshapeSwitch.toggle() }
        binding.reshapeSwitch.setOnCheckedChangeListener { _, checked -> icon.raw = !checked }

        // One row for the icon: Default, an app's icon, a photo or an icon pack.
        val onPhoto = { fromFiles: Boolean ->
            pickPhoto(fromFiles) { uri ->
                if (uri == null) return@pickPhoto
                scope.launch {
                    val encoded = withContext(Dispatchers.IO) {
                        GalleryIconCodec.encode(context.applicationContext, uri)
                    }
                    if (encoded == null) {
                        Toast.makeText(context, R.string.photo_load_failed, Toast.LENGTH_SHORT).show()
                        return@launch
                    }
                    icon.photo = encoded
                    icon.pack = null
                    icon.name = null
                    renderIcon()
                }
            }
        }
        binding.iconRow.setOnClickListener {
            IconPickerSheet.show(context, scope, viewModel, onPickPhoto = onPhoto, folderApps = apps) { pack, name ->
                icon.pack = pack
                icon.name = name
                // A pack icon (or a reset to default) replaces any photo.
                icon.photo = null
                renderIcon()
            }
        }
    }

    // A folder member's name as its icon shows it: its own edit's, else its label.
    private fun memberLabel(viewModel: LauncherViewModel, member: LauncherItem): String =
        viewModel.overrideFor(member)?.customLabel ?: member.label

    // A home or dock folder's apps in its own order; shortcuts and a
    // launcher action have no app icon to offer.
    private fun folderApps(viewModel: LauncherViewModel, folder: LauncherItem): List<LaunchableApp> {
        if (folder.itemType != ItemType.FOLDER) return emptyList()
        val apps = viewModel.state.value.apps
        return viewModel.folderMembers(folder.id)
            .filter { it.itemType == ItemType.APP }
            .mapNotNull { item ->
                apps.firstOrNull {
                    it.packageName == item.packageName && it.className == item.className &&
                        it.userSerial == item.userSerial
                }
            }
    }

    private const val DISABLED_ALPHA = 0.5f
}
