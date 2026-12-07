package com.hypernova.launcher

import androidx.core.content.edit
import android.content.Intent
import android.os.Bundle
import android.provider.Settings
import android.view.View
import android.view.ViewGroup
import android.view.inputmethod.InputMethodManager
import android.widget.EditText
import android.widget.TextView
import android.widget.Toast
import androidx.activity.OnBackPressedCallback
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.appcompat.app.AppCompatActivity
import androidx.core.graphics.drawable.toDrawable
import androidx.core.graphics.toColorInt
import androidx.core.view.ViewCompat
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.doOnNextLayout
import androidx.core.view.isVisible
import androidx.core.view.updatePadding
import androidx.core.widget.doAfterTextChanged
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.hypernova.launcher.data.CornerCut
import com.hypernova.launcher.data.CustomIcons
import com.hypernova.launcher.data.CustomShapeSpec
import com.hypernova.launcher.data.DrawerGridOrientation
import com.hypernova.launcher.data.DrawerGroup
import com.hypernova.launcher.data.DrawerGroupType
import com.hypernova.launcher.data.IconShape
import com.hypernova.launcher.data.LaunchableApp
import com.hypernova.launcher.data.LauncherPrefs
import com.hypernova.launcher.data.LockMethod
import com.hypernova.launcher.data.Pref
import com.hypernova.launcher.data.TabFolders
import com.hypernova.launcher.databinding.ActivitySettingsBinding
import com.hypernova.launcher.databinding.DialogCustomShapeBinding
import com.hypernova.launcher.databinding.DialogDesktopGridBinding
import com.hypernova.launcher.databinding.DialogFolderIconBinding
import com.hypernova.launcher.databinding.ItemIconPackChoiceBinding
import com.hypernova.launcher.databinding.ItemIconShapeBinding
import com.hypernova.launcher.databinding.SheetIconPackBinding
import com.hypernova.launcher.databinding.SheetIconShapeBinding
import com.hypernova.launcher.gesture.GestureAction
import com.hypernova.launcher.gesture.GestureBinding
import com.hypernova.launcher.gesture.GestureDefaults
import com.hypernova.launcher.gesture.BackButtonAction
import com.hypernova.launcher.gesture.HomeButtonAction
import com.hypernova.launcher.notification.HypernovaNotificationListener
import com.hypernova.launcher.ui.Animations
import com.hypernova.launcher.ui.ChoiceMenu
import com.hypernova.launcher.ui.CustomLabelFont
import com.hypernova.launcher.ui.FolderPreviewStyle
import com.hypernova.launcher.ui.LabelStyler
import com.hypernova.launcher.ui.LauncherViewModel
import com.hypernova.launcher.ui.Steppers
import com.hypernova.launcher.ui.dp
import com.hypernova.launcher.ui.followLauncherAnimations
import com.hypernova.launcher.ui.reason
import com.hypernova.launcher.ui.settings.ChangedSettings
import com.hypernova.launcher.ui.settings.scheduledExportValue
import com.hypernova.launcher.ui.settings.wallpaperRotationValue
import com.hypernova.launcher.ui.settings.ColorSheet
import com.hypernova.launcher.ui.settings.EnumLabels
import com.hypernova.launcher.ui.settings.PreviewController
import com.hypernova.launcher.ui.settings.PreviewKind
import com.hypernova.launcher.ui.settings.SearchSwitch
import com.hypernova.launcher.ui.settings.SettingItem
import com.hypernova.launcher.ui.settings.SettingReset
import com.hypernova.launcher.ui.settings.SettingsAdapter
import com.hypernova.launcher.ui.settings.SettingsCatalogue
import com.hypernova.launcher.ui.settings.SettingsSearchIndex
import com.hypernova.launcher.ui.settings.SettingsSection
import com.hypernova.launcher.ui.settings.StylePickerSheet
import com.hypernova.launcher.ui.textSizeOf
import com.hypernova.launcher.ui.theme.NightLocation
import com.hypernova.launcher.ui.theme.PaletteSourceMode
import com.hypernova.launcher.ui.theme.Styles
import com.hypernova.launcher.ui.theme.SurfaceId
import com.hypernova.launcher.ui.theme.ThemeEngine
import com.hypernova.launcher.widget.HypernovaWidgetHost
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

class SettingsActivity : AppCompatActivity() {

    private enum class Tab { SETTINGS, STYLE }

    private lateinit var binding: ActivitySettingsBinding
    private val viewModel: LauncherViewModel by viewModels { LauncherViewModel.Factory(appGraph) }
    // Folder icons for a tab's Select apps.
    private val itemIcons by lazy { com.hypernova.launcher.ui.ItemIcons(this, viewModel) }

    // Require unlock to show hidden apps (#117): the Hidden apps list, and
    // the switch turned off, ask for the screen lock first.
    private val hiddenGate = com.hypernova.launcher.ui.HiddenAppsGate(this) { viewModel }

    // The Drawer groups page, in place of the list while it is open; made
    // on its first showing.
    private var groupsPane: com.hypernova.launcher.ui.settings.groups.DrawerGroupsPane? = null

    // The group whose page was open before a recreate, to open again.
    private var restoredGroup: String? = null

    // A drawer folder's icon, from its page under Drawer groups: the gallery
    // and file pickers its Edit sheet asks for. Registered up front; the
    // sheet's callback is parked here until one answers.
    private var photoPickCallback: ((android.net.Uri?) -> Unit)? = null
    private val pickPhotoLauncher =
        registerForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
            photoPickCallback?.invoke(uri)
            photoPickCallback = null
        }
    private val pickPhotoFileLauncher =
        registerForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
            photoPickCallback?.invoke(uri)
            photoPickCallback = null
        }

    // Label font > Custom font... (#122): the system file picker, so no
    // storage permission. Which labels the picked font is for is parked
    // here (LABEL_FONT_ALL or a LabelContext name) and kept across a
    // rotation, as the picker's result can come to a new screen.
    private var labelFontTarget: String? = null
    private val pickLabelFontLauncher =
        registerForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
            val target = labelFontTarget
            labelFontTarget = null
            if (uri != null && target != null) {
                val context = com.hypernova.launcher.ui.LabelContext.entries.firstOrNull { it.name == target }
                viewModel.importLabelFont(uri, context)
            }
        }
    private lateinit var adapter: SettingsAdapter

    // The settings row last tapped, and so what a choice menu opens under.
    // The card list the catalogue was last built from; a change rebuilds the
    // Cards section (its rows are the cards).
    private var renderedFeedCards: List<com.hypernova.launcher.feed.FeedCard>? = null

    // Held as a field rather than threaded through SettingsCatalogue.Actions:
    // every action there is a plain () -> Unit, and the adapter reports the
    // row immediately before running one, so this is always the row whose
    // action is executing.
    private var menuAnchor: View? = null

    // Where in that row the finger went down, in window coordinates. A row
    // runs the full width of the screen with its current value at the far
    // end, so the menu opens from the touch rather than from the row's edge:
    // press the value and the menu appears beside the value.
    private var menuTouchX = 0f
    private lateinit var sections: List<SettingsSection>
    private lateinit var styleSection: SettingsSection
    // The cards under the root list's and the Style tab's rows.
    private lateinit var groupCards: com.hypernova.launcher.ui.settings.SettingsGroupDecoration
    private lateinit var stickyLabels: com.hypernova.launcher.ui.settings.StickyGroupLabels

    private var currentTab = Tab.SETTINGS

    // null = the section list; non-null = inside that section.
    private var currentSection: SettingsSection? = null
    private lateinit var previews: PreviewController
    // The one view living in previewPane; created on first use.
    private var paneView: com.hypernova.launcher.ui.settings.preview.SettingsPreviewView? = null
    // The accent colour this activity was themed with (ThemeEngine.
    // applySettingsAccent); a different one recreates it, but not while a
    // style sheet is open, which the recreate would close mid-pick.
    private var appliedAccent: Int = 0
    // Likewise the Settings style's Text (#281), null when unset.
    private var appliedText: Int? = null
    // Likewise Pure black, as in effect when this activity was themed.
    private var appliedPureBlack = false
    private var stylePickerOpen = false

    // Header search over the whole catalogue; the index resolves lazily on
    // first activation so plain settings visits never build it.
    private var searchActive = false
    // The Style tab was opened from its row in the Settings list, so Back
    // returns there rather than closing Settings.
    private var styleFromList = false
    private val searchIndex by lazy { SettingsSearchIndex.build(this, viewModel) }

    private val requestHomeRoleLauncher = registerForActivityResult(ActivityResultContracts.StartActivityForResult()) {
        render()
    }

    private val backup = com.hypernova.launcher.ui.BackupTransfer(this, { viewModel })

    // Backup > Scheduled export. The folder comes from the system's folder
    // picker, whose grant is kept (a URI grant, not a permission); its first
    // export runs at once when a schedule is on, so a folder that can't be
    // written to says so straight away.
    private val exporter get() = appGraph.scheduledExporter

    // Export to folder now with no folder yet goes on to choose one, and
    // the export asked for runs once it is chosen, schedule or not. Kept
    // across a recreate while the picker is open.
    private var exportAfterPick = false

    private val exportFolderLauncher =
        registerForActivityResult(ActivityResultContracts.OpenDocumentTree()) { uri ->
            val exportNow = exportAfterPick
            exportAfterPick = false
            if (uri == null) return@registerForActivityResult
            val app = applicationContext
            lifecycleScope.launch {
                kotlinx.coroutines.withContext(kotlinx.coroutines.NonCancellable) {
                    runLogged("keep the export folder") { exporter.setFolder(uri) }
                }.onSuccess {
                    if (exportNow) {
                        Toast.makeText(app, R.string.scheduled_export_started, Toast.LENGTH_SHORT).show()
                        exporter.runNow()
                    } else {
                        exporter.runIfDue()
                    }
                }.onFailure {
                    Toast.makeText(app, R.string.scheduled_export_folder_failed, Toast.LENGTH_LONG).show()
                }
            }
        }

    private fun pickExportFolder(exportNow: Boolean = false) {
        exportAfterPick = exportNow
        runLogged("open export folder picker") { exportFolderLauncher.launch(null) }.onFailure {
            exportAfterPick = false
            Toast.makeText(this, R.string.launch_failed, Toast.LENGTH_SHORT).show()
        }
    }

    // A schedule turned on with no folder yet goes on to choose one.
    private fun setExportFrequency(value: com.hypernova.launcher.data.ExportFrequency) {
        lifecycleScope.launch {
            kotlinx.coroutines.withContext(kotlinx.coroutines.NonCancellable) { exporter.setFrequency(value) }
            if (value == com.hypernova.launcher.data.ExportFrequency.OFF) return@launch
            if (exporter.latest.folder.isEmpty()) pickExportFolder() else exporter.runIfDue()
        }
    }

    // About > Check for updates (Updater). Turning it on asks to post
    // notifications on Android 13+, so a new version found by the daily
    // check can say so; refused, the Update row in About still shows it.
    private val updater get() = appGraph.updater
    private val updateFlow by lazy { com.hypernova.launcher.ui.settings.UpdateFlow(this, updater) }

    private val requestUpdateNotifications =
        registerForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
            if (!granted) Toast.makeText(this, R.string.update_notifications_off, Toast.LENGTH_LONG).show()
        }

    // Preview mode (data/ChangePreview), from the card heading the Settings
    // list. Started: the settings and layout now are kept, and the
    // notification asked for, which keeps the way out at hand. Ended: keep
    // the new settings or restore the previous ones, asked first.
    private val changePreview get() = appGraph.changePreview

    // The card, a search hit or the notification: start a preview (said
    // first, what it does), or end the one running.
    private fun openPreview() {
        if (changePreview.active) {
            askEndPreview()
            return
        }
        com.google.android.material.dialog.MaterialAlertDialogBuilder(this)
            .setTitle(R.string.preview_start_title)
            .setMessage(R.string.preview_start_message)
            .setPositiveButton(R.string.preview_start) { _, _ -> startPreview() }
            .setNegativeButton(android.R.string.cancel, null)
            .show()
    }

    private fun startPreview() {
        lifecycleScope.launch {
            kotlinx.coroutines.withContext(kotlinx.coroutines.NonCancellable) {
                runLogged("start preview mode") { viewModel.startChangePreview() }
            }.onSuccess {
                Toast.makeText(this@SettingsActivity, R.string.preview_started, Toast.LENGTH_LONG).show()
                if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.TIRAMISU &&
                    checkSelfPermission(android.Manifest.permission.POST_NOTIFICATIONS) !=
                    android.content.pm.PackageManager.PERMISSION_GRANTED
                ) {
                    requestChangePreviewNotification.launch(android.Manifest.permission.POST_NOTIFICATIONS)
                }
            }.onFailure {
                Toast.makeText(
                    this@SettingsActivity, getString(R.string.preview_start_failed, it.reason(this@SettingsActivity)),
                    Toast.LENGTH_LONG
                ).show()
            }
            render()
        }
    }

    // Granted, the notification goes up now; refused, the card in Settings
    // still says a preview is running.
    private val requestChangePreviewNotification =
        registerForActivityResult(androidx.activity.result.contract.ActivityResultContracts.RequestPermission()) { granted ->
            val started = changePreview.flow.value
            if (granted && started != null) {
                com.hypernova.launcher.notification.ChangePreviewNotification.post(this, started)
            }
        }

    // What changed since the preview started, then Keep new settings,
    // Restore previous settings or Keep previewing, with a tick box to
    // restore the home screen layout too. Where the grid size changed the
    // layout has to come back with the settings: the box is ticked and
    // fixed, and says why.
    private fun askEndPreview() {
        lifecycleScope.launch {
            val started = changePreview.flow.value
            val before = viewModel.previewBaseline()
            if (started == null || before == null) {
                // Its record is gone or unreadable: nothing to restore.
                viewModel.endChangePreview(restore = false, withLayout = false)
                render()
                return@launch
            }
            val prefs = viewModel.state.value.prefs
            val changes = ChangedSettings.of(
                sections + styleSection, prefs, before,
                onOff = { on -> getString(if (on) R.string.mode_on else R.string.mode_off) }
            )
            val time = java.text.DateFormat.getTimeInstance(java.text.DateFormat.SHORT).format(java.util.Date(started))
            val message = buildString {
                if (changes.isEmpty()) {
                    append(getString(R.string.preview_end_none, time))
                } else {
                    append(getString(R.string.preview_end_changes, time))
                    changes.take(PREVIEW_LISTED).forEach { change ->
                        append("\n\u2022 ")
                        append(getString(change.row.title))
                        if (change.page != 0) append(" (").append(getString(change.page)).append(')')
                    }
                    if (changes.size > PREVIEW_LISTED) append("\n\u2022 \u2026")
                }
            }
            val gridChanged = com.hypernova.launcher.data.RestoreParts.withGrid(prefs, before) != prefs
            val layout = com.google.android.material.checkbox.MaterialCheckBox(this@SettingsActivity).apply {
                setText(if (gridChanged) R.string.preview_end_layout_grid else R.string.preview_end_layout)
                isChecked = gridChanged
                isEnabled = !gridChanged
            }
            val box = android.widget.FrameLayout(this@SettingsActivity).apply {
                val side = (resources.displayMetrics.density * PREVIEW_BOX_INSET_DP).toInt()
                setPadding(side, side / 2, side, 0)
                addView(layout)
            }
            com.google.android.material.dialog.MaterialAlertDialogBuilder(this@SettingsActivity)
                .setTitle(R.string.preview_end_title)
                .setMessage(message)
                .setView(box)
                .setPositiveButton(R.string.preview_keep) { _, _ -> endPreview(restore = false, withLayout = false) }
                .setNegativeButton(R.string.preview_restore) { _, _ -> endPreview(restore = true, withLayout = layout.isChecked) }
                .setNeutralButton(R.string.preview_continue, null)
                .setOnDismissListener { render() }
                .show()
        }
    }

    private fun endPreview(restore: Boolean, withLayout: Boolean) {
        lifecycleScope.launch {
            kotlinx.coroutines.withContext(kotlinx.coroutines.NonCancellable) {
                runLogged("end preview mode") { viewModel.endChangePreview(restore, withLayout) }
            }.onSuccess {
                Toast.makeText(
                    this@SettingsActivity,
                    if (restore) R.string.preview_restored else R.string.preview_kept,
                    Toast.LENGTH_LONG
                ).show()
            }.onFailure {
                Toast.makeText(
                    this@SettingsActivity, getString(R.string.preview_end_failed, it.reason(this@SettingsActivity)),
                    Toast.LENGTH_LONG
                ).show()
            }
            render()
        }
    }

    // The card heading the list: Preview changes, or while one runs,
    // Previewing changes with when it started.
    private fun previewCard(): SettingItem.SectionLink = SettingItem.SectionLink(
        R.string.preview_card,
        icon = R.drawable.ic_settings_preview,
        subtitle = {
            changePreview.flow.value?.let { started ->
                getString(
                    R.string.preview_card_running,
                    java.text.DateFormat.getTimeInstance(java.text.DateFormat.SHORT).format(java.util.Date(started))
                )
            } ?: getString(R.string.preview_card_summary)
        },
        onClick = { openPreview() }
    )

    // Settings search finds the card too, though it is on no page.
    private fun previewHit(query: String): SettingItem.Row? {
        val words = query.trim().lowercase().split(Regex("\\s+")).filter { it.isNotEmpty() }
        if (words.isEmpty()) return null
        val haystack = listOf(R.string.preview_card, R.string.preview_card_on, R.string.preview_keywords)
            .joinToString(" ") { getString(it).lowercase() }
        if (!words.all { haystack.contains(it) }) return null
        return SettingItem.Row(
            0,
            subtitle = { getString(R.string.preview_search_where) },
            onClick = { openPreview() },
            titleText = getString(if (changePreview.active) R.string.preview_card_on else R.string.preview_card)
        )
    }

    private fun setUpdateCheck(on: Boolean) {
        lifecycleScope.launch {
            kotlinx.coroutines.withContext(kotlinx.coroutines.NonCancellable) { updater.setEnabled(on) }
            if (!on) return@launch
            if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.TIRAMISU &&
                checkSelfPermission(android.Manifest.permission.POST_NOTIFICATIONS) !=
                android.content.pm.PackageManager.PERMISSION_GRANTED
            ) {
                requestUpdateNotifications.launch(android.Manifest.permission.POST_NOTIFICATIONS)
            }
            updater.runIfDue()
        }
    }

    private fun exportToFolderNow() {
        if (exporter.latest.folder.isEmpty()) {
            pickExportFolder(exportNow = true)
            return
        }
        Toast.makeText(this, R.string.scheduled_export_started, Toast.LENGTH_SHORT).show()
        exporter.runNow()
    }

    // Home screen > Rotate wallpaper (#126). The folder comes from the
    // system's folder picker, whose read grant is kept (a URI grant, not a
    // permission); with the rotation on, its first picture is set at once,
    // so a folder with nothing to show says so straight away.
    private val rotator get() = appGraph.wallpaperRotator

    // Next wallpaper now (or the switch) with no folder yet goes on to
    // choose one, and the picture asked for is set once it is chosen. Kept
    // across a recreate while the picker is open.
    private var rotateAfterPick = false

    private val wallpaperFolderLauncher =
        registerForActivityResult(ActivityResultContracts.OpenDocumentTree()) { uri ->
            val rotateNow = rotateAfterPick
            rotateAfterPick = false
            if (uri == null) return@registerForActivityResult
            val app = applicationContext
            lifecycleScope.launch {
                kotlinx.coroutines.withContext(kotlinx.coroutines.NonCancellable) {
                    runLogged("keep the wallpaper folder") { rotator.setFolder(uri) }
                }.onSuccess {
                    if (rotateNow) {
                        Toast.makeText(app, R.string.wallpaper_rotation_started, Toast.LENGTH_SHORT).show()
                        rotator.runNow()
                    } else {
                        rotator.runIfDue()
                    }
                }.onFailure {
                    Toast.makeText(app, R.string.wallpaper_rotation_folder_failed, Toast.LENGTH_LONG).show()
                }
            }
        }

    private fun pickWallpaperFolder(rotateNow: Boolean = false) {
        rotateAfterPick = rotateNow
        runLogged("open wallpaper folder picker") { wallpaperFolderLauncher.launch(null) }.onFailure {
            rotateAfterPick = false
            Toast.makeText(this, R.string.launch_failed, Toast.LENGTH_SHORT).show()
        }
    }

    // The switch turned on with no folder yet goes on to choose one.
    private fun setWallpaperRotation(on: Boolean) {
        lifecycleScope.launch {
            kotlinx.coroutines.withContext(kotlinx.coroutines.NonCancellable) { rotator.setEnabled(on) }
            if (!on) return@launch
            if (rotator.latest.folder.isEmpty()) pickWallpaperFolder() else rotator.runIfDue()
        }
    }

    private fun nextWallpaperNow() {
        if (rotator.latest.folder.isEmpty()) {
            pickWallpaperFolder(rotateNow = true)
            return
        }
        Toast.makeText(this, R.string.wallpaper_rotation_started, Toast.LENGTH_SHORT).show()
        rotator.runNow()
    }

    // The Permissions page: a grant or refusal shows on the row at once. A
    // refusal that comes back at once came without a dialog: the system
    // won't ask again, and only App info can grant it now. One the user
    // gave in the dialog is left at that.
    private var labsRequestedAt = 0L
    private val labsPermissionLauncher =
        registerForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { results ->
            val noDialog = android.os.SystemClock.elapsedRealtime() - labsRequestedAt < NO_DIALOG_MS
            if (noDialog && results.isNotEmpty() && results.values.none { it }) openOwnAppInfo()
            render()
        }

    private fun manageLabsPermission(permission: com.hypernova.launcher.ui.settings.LabsPermission) {
        val granted = permission.granted(this)
        when (permission) {
            com.hypernova.launcher.ui.settings.LabsPermission.NOTIFICATIONS ->
                com.hypernova.launcher.ui.PermissionPrompts.openNotificationAccessWithHelp(this)
            // On: straight to the system screen to turn it off. Off: the
            // disclosure first.
            com.hypernova.launcher.ui.settings.LabsPermission.ACCESSIBILITY -> if (granted) {
                com.hypernova.launcher.ui.PermissionPrompts.openAccessibilitySettings(this)
            } else {
                com.hypernova.launcher.ui.PermissionPrompts.explainAccessibility(this)
            }
            com.hypernova.launcher.ui.settings.LabsPermission.DEVICE_ADMIN -> if (granted) {
                // The app can give up its own admin; asking first, since
                // the lock method that needs it stops working.
                MaterialAlertDialogBuilder(this)
                    .setTitle(R.string.device_admin_off_title)
                    .setMessage(R.string.device_admin_off_message)
                    .setPositiveButton(R.string.turn_off) { _, _ ->
                        getSystemService(android.app.admin.DevicePolicyManager::class.java)
                            ?.removeActiveAdmin(HypernovaDeviceAdmin.component(this))
                        // The admin goes a moment after the call returns.
                        binding.root.postDelayed({ render() }, 500)
                    }
                    .setNegativeButton(R.string.cancel, null)
                    .show()
            } else {
                runLogged("ask for device admin") {
                    startActivity(
                        Intent(android.app.admin.DevicePolicyManager.ACTION_ADD_DEVICE_ADMIN)
                            .putExtra(android.app.admin.DevicePolicyManager.EXTRA_DEVICE_ADMIN, HypernovaDeviceAdmin.component(this))
                            .putExtra(android.app.admin.DevicePolicyManager.EXTRA_ADD_EXPLANATION, getString(R.string.lock_admin_explanation))
                    )
                }
            }
            // A runtime permission can only be taken back in App info.
            else -> if (granted) {
                openOwnAppInfo()
            } else {
                labsRequestedAt = android.os.SystemClock.elapsedRealtime()
                labsPermissionLauncher.launch(permission.runtime)
            }
        }
    }

    private fun openOwnAppInfo() {
        runLogged("open app details") {
            startActivity(
                Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS)
                    .setData(android.net.Uri.fromParts("package", packageName, null))
            )
        }
    }

    // Whether the export the picker is open for is Export icons as shown:
    // chosen when the picker opened, and saved, so a launcher killed under
    // the picker still writes what the suggested file name promised.
    private var exportIconsAsShown = false

    // Labs' Export icons: the zip goes wherever the picker says. With
    // Export icons as shown, the icons are the launcher's own renders.
    private val exportIconsLauncher = registerForActivityResult(ActivityResultContracts.CreateDocument("application/zip")) { uri ->
        if (uri == null) return@registerForActivityResult
        val asShown = exportIconsAsShown
        lifecycleScope.launch {
            runLogged("export icons") {
                // The renders need the icon shape, pack, glass, themed
                // colours, work badge and Edits applied to the catalog
                // first: in a process started afresh under the picker they
                // aren't yet, and the zip would hold the stock icons.
                if (asShown) viewModel.awaitIconConfig()
                kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                    contentResolver.openOutputStream(uri)?.use {
                        if (asShown) {
                            com.hypernova.launcher.data.IconExporter.exportAsShown(viewModel.appCatalog(), it)
                        } else {
                            com.hypernova.launcher.data.IconExporter.export(this@SettingsActivity, it)
                        }
                    } ?: error("no output stream")
                }
            }.onSuccess { count ->
                Toast.makeText(
                    this@SettingsActivity,
                    resources.getQuantityString(R.plurals.labs_icons_exported, count, count),
                    Toast.LENGTH_SHORT
                ).show()
            }.onFailure {
                Toast.makeText(
                    this@SettingsActivity,
                    getString(R.string.labs_export_icons_failed, it.reason(this@SettingsActivity)),
                    Toast.LENGTH_LONG
                ).show()
            }
        }
    }

    // Contacts search is useless without the permission: a denied request
    // flips the pref back off so the toggle reflects reality.
    // What saves the pick waiting on an app's shortcut screen (the action
    // picker's Shortcuts tab): a gesture's, the Home button's or the Back button's.
    private var pendingShortcutPick: ((GestureBinding) -> Unit)? = null

    // What that pick saves to, by name: the lambda above doesn't survive a
    // recreate under the other app's screen, and the shortcut made there was
    // dropped (B102). Saved, and the save rebuilt from it.
    private var pendingShortcutTarget: String? = null

    private fun shortcutSaveFor(target: String): ((GestureBinding) -> Unit)? =
        if (target == HOME_BUTTON_TARGET) {
            ::saveHomeButton
        } else if (target == BACK_BUTTON_TARGET) {
            ::saveBackButton
        } else {
            runCatching { com.hypernova.launcher.gesture.Gesture.valueOf(target) }.getOrNull()
                ?.let { gesture -> { binding: GestureBinding -> viewModel.setGestureBinding(gesture, binding) } }
        }

    private val createGestureShortcut =
        registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
            val save = pendingShortcutPick ?: pendingShortcutTarget?.let(::shortcutSaveFor)
            pendingShortcutPick = null
            pendingShortcutTarget = null
            if (save == null) return@registerForActivityResult
            if (result.resultCode != RESULT_OK) return@registerForActivityResult
            val created = result.data?.let { com.hypernova.launcher.ui.CreatedShortcuts.read(this, it) }
            val binding = when (created) {
                is com.hypernova.launcher.ui.CreatedShortcut.Pinned ->
                    GestureBinding(GestureAction.LAUNCH_SHORTCUT, payload = created.target, label = created.label)
                is com.hypernova.launcher.ui.CreatedShortcut.Legacy ->
                    GestureBinding(GestureAction.LAUNCH_INTENT, payload = created.intentUri, label = created.label)
                null -> {
                    Toast.makeText(this, R.string.shortcut_unusable, Toast.LENGTH_SHORT).show()
                    return@registerForActivityResult
                }
            }
            save(binding)
        }

    // The test badge's notification, on Android 13+ where posting one is a
    // runtime permission.
    private val requestPostNotifications =
        registerForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
            if (granted) {
                postTestBadge()
            } else {
                Toast.makeText(this, R.string.badge_test_blocked, Toast.LENGTH_LONG).show()
            }
        }

    private val requestContactsPermission =
        registerForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
            if (!granted) {
                viewModel.set(Pref.searchContacts, false)
                Toast.makeText(this, R.string.contacts_permission_needed, Toast.LENGTH_LONG).show()
            }
        }

    // The feed's calendar/contacts card toggles follow the same contract:
    // denial flips the pref back off so the toggle reflects reality.
    private val requestFeedCalendarPermission =
        registerForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
            if (!granted) {
                viewModel.set(Pref.feedShowCalendar, false)
                Toast.makeText(this, R.string.calendar_permission_needed, Toast.LENGTH_LONG).show()
            }
        }

    // Calendar events in search follow the same contract: denial flips the
    // pref back off so the toggle reflects reality.
    private val requestSearchCalendarPermission =
        registerForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
            if (!granted) {
                viewModel.set(Pref.searchCalendar, false)
                Toast.makeText(this, R.string.calendar_permission_needed, Toast.LENGTH_LONG).show()
            }
        }

    // The photo and screenshot cards: a refusal turns both back off, as the
    // other cards' toggles do, so each shows what is real.
    private val requestFeedPicturesPermission =
        registerForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) {
            if (!com.hypernova.launcher.feed.PicturesQuery.hasAccess(this)) {
                viewModel.set(Pref.feedShowPhotos, false)
                viewModel.set(Pref.feedShowScreenshots, false)
                Toast.makeText(this, R.string.pictures_permission_needed, Toast.LENGTH_LONG).show()
            }
        }

    private val requestFeedContactsPermission =
        registerForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
            if (!granted) {
                viewModel.set(Pref.feedShowContacts, false)
                Toast.makeText(this, R.string.contacts_permission_feed_needed, Toast.LENGTH_LONG).show()
            }
        }

    // The group page (or null, the groups list) a drawer menu opened, while
    // the activity came from one; unset for any other way in.
    private var drawerLanding: String? = null
    private var cameFromDrawer = false

    // The page a row of Changed settings led to (the Style tab's title for
    // it), or 0: Back from that page returns to the list (#90).
    private var changedLanding = 0

    // The list's group that row sits in, which Back scrolls to: the landed
    // page differs for a row a setting on another page hides.
    private var changedGroup = 0

    // The settings, the scheduled export state and the wallpaper rotation
    // state the Changed settings list on show was worked out from; a change
    // to any of them while it is on screen (an Undo of a page reset or of a
    // row's reset, a write landing after Back) works it out again.
    private var changedFrom: Triple<
        LauncherPrefs,
        com.hypernova.launcher.data.ScheduledExport,
        com.hypernova.launcher.data.WallpaperRotation
        >? = null

    private fun landedFromDrawer(): Boolean =
        cameFromDrawer && onGroupsPage() && groupsPane?.editing == drawerLanding

    // Back with the keyboard up only takes the keyboard down; the next Back
    // leaves the page. The callback can sit above the keyboard's own: it is
    // re-registered whenever search turns it on, after the keyboard opened.
    private val backCallback = object : OnBackPressedCallback(false) {
        override fun handleOnBackPressed() {
            if (hideKeyboardIfShown()) return
            navigateBack()
        }
    }

    private fun hideKeyboardIfShown(): Boolean {
        val shown = ViewCompat.getRootWindowInsets(binding.root)?.isVisible(WindowInsetsCompat.Type.ime()) == true
        if (shown) hideSearchKeyboard()
        return shown
    }

    // Takes the keyboard down from whichever search field has it; the query
    // and its results stay.
    private fun hideSearchKeyboard() {
        val imm = getSystemService(InputMethodManager::class.java)
        listOf(binding.rootSearchInput, binding.settingsSearchInput).forEach { field ->
            if (field.hasFocus()) field.clearFocus()
        }
        imm?.hideSoftInputFromWindow(binding.root.windowToken, 0)
    }

    private fun navigateBack() {
        val parent = currentSection?.title?.let(subPageParents::get)
        when {
            searchActive -> setSearchActive(false)
            // Opened from a drawer tab's or folder's menu: back from the
            // page it landed on goes back to the drawer (#247).
            landedFromDrawer() -> finish()
            // A page Changed settings led to: back to that list, on the
            // page's group (#90).
            changedLanding != 0 && changedLanding == shownPageTitle() ->
                showChanged(changedGroup.takeIf { it != 0 } ?: changedLanding)
            // The Style tab opened from its row in the list: back to that
            // row, as from any section.
            styleFromList && currentTab == Tab.STYLE && currentSection == null -> {
                selectTab(Tab.SETTINGS)
                scrollRootTo(R.string.style_tab)
            }
            // From a group's own page back to the groups.
            onGroupsPage() && groupsPane?.handleBack() == true -> Unit
            // Back onto the row that opened the page, not the top.
            parent != null -> navigateTo(parent, currentSection?.title ?: 0, flash = false)
            else -> {
                val left = currentSection?.title
                currentSection = null
                changedLanding = 0
                render()
                // The root list comes back on the section just left.
                left?.let(::scrollRootTo)
            }
        }
    }

    private var navBottom = 0
    private var navButtonsBottom = 0
    private var listBottomPadding = 0

    // A section page has no tab bar to take the navigation bar. Navigation
    // buttons get a strip of their own under the page (the root's padding),
    // so rows never scroll behind them (#322); a gesture handle has the rows
    // run under it and the list only keeps its last row clear of it. The
    // keyboard is left to cover the list: a drag on the list takes it down.
    private fun applyListBottomPadding() {
        val covered = if (binding.settingsTabs.isVisible) 0 else navBottom - navButtonsBottom
        val padding = listBottomPadding + covered
        if (binding.settingsRecycler.paddingBottom != padding) {
            binding.settingsRecycler.updatePadding(bottom = padding)
        }
    }

    // Half the width landscape has beyond the capped content column, or 0
    // in portrait / when the window is already narrower than the cap.
    private fun contentGutter(bars: androidx.core.graphics.Insets): Int {
        val available = resources.displayMetrics.widthPixels - bars.left - bars.right
        return com.hypernova.launcher.ui.WideScreen.gutterPx(this, available)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        appliedAccent = ThemeEngine.applySettingsAccent(this, viewModel.state.value.prefs)
        appliedText = com.hypernova.launcher.ui.theme.CustomAccent.settingsText(this, viewModel.state.value.prefs)
        // After the accent: its override can lay the app theme back down.
        appliedPureBlack = com.hypernova.launcher.ui.theme.PureBlack.applyTo(this, viewModel.state.value.prefs)
        binding = ActivitySettingsBinding.inflate(layoutInflater)
        setContentView(binding.root)
        lifecycleScope.launch {
            viewModel.saveFailed.collect {
                Toast.makeText(this@SettingsActivity, R.string.save_failed, Toast.LENGTH_LONG).show()
            }
        }
        // Edge-to-edge, like the launcher window: the toolbar takes the status
        // bar and the tab bar takes the navigation bar, so the background runs
        // to both edges.
        WindowCompat.setDecorFitsSystemWindows(window, false)
        // Reaches into the cutout in landscape; the inset listener below
        // unions displayCutout() so content still clears the notch.
        window.attributes = window.attributes.apply {
            layoutInDisplayCutoutMode = android.view.WindowManager.LayoutParams
                .LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
        }
        com.hypernova.launcher.ui.LegacyApis.setStatusBarColor(window, android.graphics.Color.TRANSPARENT)
        com.hypernova.launcher.ui.LegacyApis.setNavigationBarColor(window, android.graphics.Color.TRANSPARENT)
        // The Home screen page shows its preview icons on the real wallpaper:
        // its PreviewPane clears to whatever is under the
        // window, so the window has to be see-through and show the wallpaper
        // under itself. That holds for the whole visit rather than switching
        // on with the page, so the wallpaper is already up when the page
        // opens instead of being asked back as it draws. Everywhere else the
        // screen's own background covers it.
        window.addFlags(android.view.WindowManager.LayoutParams.FLAG_SHOW_WALLPAPER)
        window.setFormat(android.graphics.PixelFormat.TRANSLUCENT)
        // Without this the system paints its own scrim over a transparent nav
        // bar, which would sit on top of the tab bar's extended background.
        if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.Q) {
            window.isNavigationBarContrastEnforced = false
        }
        // Dark clock and buttons over the light surfaces, light ones over the
        // dark; the theme's windowLightStatusBar does not survive the
        // edge-to-edge setup above on every device, so it is set here too.
        val lightBars = resources.getBoolean(R.bool.lightSystemBars)
        WindowCompat.getInsetsController(window, binding.root).apply {
            isAppearanceLightStatusBars = lightBars
            isAppearanceLightNavigationBars = lightBars
        }
        // The status bar inset goes on the root, not on the toolbar: the root
        // list hides the toolbar and shows its own big header instead, which
        // would otherwise ride up under the clock. The side insets go on the
        // children instead, so the tab bar's own background still reaches the
        // window edges past a landscape cutout. Each child's design padding is
        // captured first, because insets are re-applied on every change and
        // setPadding is absolute, not additive.
        val sideInsetViews = listOf(
            binding.settingsToolbar, binding.previewFrame, binding.rootTitle, binding.rootSearch,
            binding.settingsRecycler, binding.groupsPane, binding.settingsTabs
        )
        val basePadding = sideInsetViews.map { Triple(it.paddingLeft, it.paddingRight, it.paddingBottom) }
        listBottomPadding = binding.settingsRecycler.paddingBottom
        ViewCompat.setOnApplyWindowInsetsListener(binding.root) { view, insets ->
            val bars = insets.getInsets(
                WindowInsetsCompat.Type.systemBars() or WindowInsetsCompat.Type.displayCutout()
            )
            // tappableElement() is the 3-button bar's height and 0 for a
            // gesture handle, which taps pass through.
            val buttons = insets.getInsets(WindowInsetsCompat.Type.tappableElement()).bottom
                .coerceAtMost(bars.bottom)
            val tabsShown = binding.settingsTabs.isVisible
            view.updatePadding(top = bars.top, bottom = if (tabsShown) 0 else buttons)
            // Wide-screen gutter (landscape, or a tablet in either
            // orientation): the content column is capped and centred, see
            // WideScreen. The tab bar is excluded - its background is meant
            // to reach both window edges.
            val gutter = contentGutter(bars)
            sideInsetViews.forEachIndexed { index, child ->
                val (left, right, bottom) = basePadding[index]
                val column = if (child === binding.settingsTabs) 0 else gutter
                child.updatePadding(
                    left = left + bars.left + column,
                    right = right + bars.right + column
                )
                if (child === binding.settingsTabs) {
                    child.updatePadding(bottom = bottom + bars.bottom)
                }
                // Section pages have no tab bar to take the navigation bar,
                // so the Drawer groups page keeps clear of a gesture handle
                // itself; the root's padding already lifts it over buttons.
                if (child === binding.groupsPane) {
                    child.updatePadding(bottom = bottom + if (tabsShown) 0 else bars.bottom - buttons)
                }
            }
            navBottom = bars.bottom
            navButtonsBottom = buttons
            applyListBottomPadding()
            insets
        }
        // A finger drag on the list takes the keyboard down, as in the
        // drawer and home search, so the results under it can be read.
        binding.settingsRecycler.addOnScrollListener(object : RecyclerView.OnScrollListener() {
            override fun onScrollStateChanged(rv: RecyclerView, newState: Int) {
                if (newState == RecyclerView.SCROLL_STATE_DRAGGING) hideKeyboardIfShown()
            }
        })
        previews = PreviewController(viewModel)
        adapter = SettingsAdapter(previews)
        adapter.onRowTapped = { menuAnchor = it }
        adapter.onShowRow = ::showRow
        adapter.onResetRow = ::resetSetting

        val actions = SettingsCatalogue.Actions(
            pickColor = { title, current, default, onPick ->
                val prefs = viewModel.state.value.prefs
                val palette = com.hypernova.launcher.ui.theme.PaletteFactory.resolve(
                    this, prefs.paletteSource, prefs.paletteSeed,
                    com.hypernova.launcher.ui.theme.ThemeEngine.accentColor(this, prefs.accentColor)
                )
                ColorSheet(this, viewModel, palette, default).show(title, current, onPick)
            },
            pickChoice = {
                if (it.preview != null) {
                    com.hypernova.launcher.ui.settings.MotionChoiceSheet.show(this, viewModel, it)
                } else {
                    val extras = MenuExtras(swatches = it.swatches)
                    showChoice(getString(it.title), it.labels, it.selected, extras, it.onPick)
                }
            },
            pickIconPack = ::showIconPackPicker,
            pickLabelFont = ::pickLabelFont,
            iconPackCoverage = { packCoverage },
            iconPackCoverageFailed = { packCoverageFailed },
            showIconPackCoverage = ::showIconPackCoverage,
            pickIconShape = ::showIconShapePicker,
            resetCustomIcons = ::confirmResetCustomIcons,
            resetHiddenLabels = ::confirmResetHiddenLabels,
            removeMissingApps = { com.hypernova.launcher.ui.MissingApps.confirmRemove(this, viewModel) },
            // Guarded: a phone with no app to save files with threw here.
            exportIcons = {
                exportIconsAsShown = viewModel.state.value.prefs.labsExportAsShown
                val file = if (exportIconsAsShown) {
                    "hypernova-icons-as-shown.zip"
                } else {
                    "hypernova-icons.zip"
                }
                runLogged("open icon export picker") { exportIconsLauncher.launch(file) }
                    .onFailure { Toast.makeText(this, R.string.launch_failed, Toast.LENGTH_SHORT).show() }
            },
            managePermission = ::manageLabsPermission,
            clearIconCache = {
                viewModel.clearIconCache()
                Toast.makeText(this, R.string.labs_icon_cache_cleared, Toast.LENGTH_SHORT).show()
            },
            // The app's context: the reload can outlast this screen, and its
            // toast still shows once it is done.
            reloadAppList = {
                val app = applicationContext
                viewModel.reloadAppList {
                    Toast.makeText(app, R.string.labs_app_list_reloaded, Toast.LENGTH_SHORT).show()
                }
            },
            pickDesktopGrid = ::showDesktopGridDialog,
            editSearchChips = ::showSearchChipsEditor,
            editSearchSectionOrder = ::showSearchSectionOrder,
            editSearchCalendars = ::showSearchCalendarsEditor,
            pickDrawerGrid = { showDrawerGridDialog() },
            pickDrawerGridLandscape = { showDrawerGridDialog(landscape = true) },
            editFolderIcon = ::showFolderIconEditor,
            editBadgedApps = ::showBadgedAppsPicker,
            postTestBadge = ::postTestBadge,
            editThemeSchedule = ::showThemeScheduleEditor,
            editGreyIconHours = ::showGreyIconHoursEditor,
            editThemeLocation = ::showThemeLocationChoice,
            // About > Open-source licenses: Hypernova's notice, then each
            // library and its bundled license text.
            showLicense = { com.hypernova.launcher.ui.settings.OpenSourceLicenses.show(this) },
            showForkCredits = { com.hypernova.launcher.ui.settings.ForkCredits.show(this) },
            showWhatsNew = {
                MaterialAlertDialogBuilder(this)
                    .setTitle(getString(R.string.about_whats_new_title, HypernovaApp.versionLabel(this).orEmpty()))
                    .setMessage(
                        com.hypernova.launcher.ui.settings.AboutLinks.releaseNotes(this)
                            ?: getString(R.string.about_whats_new_none)
                    )
                    .setPositiveButton(R.string.ok, null)
                    .show()
            },
            openPaletteDialog = ::showPaletteSourcePicker,
            editSearchUrl = ::promptSearchUrl,
            openStylePicker = { surfaceId ->
                stylePickerOpen = true
                StylePickerSheet.show(this, viewModel, surfaceId) {
                    stylePickerOpen = false
                    recreateForAccent(viewModel.state.value.prefs)
                }
            },
            showAutoBackups = ::showAutoBackups,
            editGesture = { gesture ->
                showActionPicker(getString(EnumLabels.of(gesture)), GestureDefaults.pickerActions, gesture.name) {
                    viewModel.setGestureBinding(gesture, it)
                }
            },
            editHomeButton = {
                showActionPicker(getString(R.string.home_button_action), HomeButtonAction.choices, HOME_BUTTON_TARGET, ::saveHomeButton)
            },
            editBackButton = {
                showActionPicker(getString(R.string.back_button_action), BackButtonAction.choices, BACK_BUTTON_TARGET, ::saveBackButton)
            },
            pickLockMethod = ::showLockMethodPicker,
            applyNovaGestures = ::confirmNovaGestures,
            resetPage = ::confirmResetPage,
            editHiddenApps = { hiddenGate.reveal(then = ::showHiddenAppsPicker) },
            hiddenAppsLock = viewModel::hiddenAppsLock,
            // Kept beside the settings, so no settings change redraws the
            // row: the usage store's write does (onCreate's collector).
            setHiddenAppsLock = ::setHiddenAppsLock,
            editPausedApps = ::showPausedAppsPicker,
            exportBackup = backup::pickExportFile,
            importBackup = backup::pickImportFile,
            shareBackup = ::shareBackup,
            includeUsageInBackups = viewModel::includeUsageInBackups,
            // Kept beside the settings, so no settings change redraws the
            // row: the usage store's write does (onCreate's collector).
            setIncludeUsageInBackups = viewModel::setIncludeUsageInBackups,
            scheduledExport = { exporter.latest },
            pickExportFolder = { pickExportFolder() },
            setExportFrequency = ::setExportFrequency,
            setExportKeep = { keep -> lifecycleScope.launch { exporter.setKeep(keep) } },
            exportToFolderNow = ::exportToFolderNow,
            updatesOffered = { updater.offered },
            updateCheck = { updater.current() },
            updateChecking = { updater.busy.value },
            setUpdateCheck = ::setUpdateCheck,
            openUpdate = { updateFlow.open() },
            // Kept beside the settings, so no settings change redraws the
            // rows: the rotation's own store write does (onCreate's collector).
            wallpaperRotation = { rotator.latest },
            setWallpaperRotation = ::setWallpaperRotation,
            pickWallpaperFolder = { pickWallpaperFolder() },
            setRotationFrequency = { value -> lifecycleScope.launch { rotator.setFrequency(value) } },
            setRotationOrder = { value -> lifecycleScope.launch { rotator.setOrder(value) } },
            setRotationTarget = { value -> lifecycleScope.launch { rotator.setTarget(value) } },
            nextWallpaperNow = ::nextWallpaperNow,
            homeProfileShowing = { homeProfileShowing },
            showHomeProfiles = ::showHomeProfiles,
            guestModeApps = { guestModeApps().size },
            showGuestMode = ::showGuestMode,
            resetToDefaults = ::confirmResetToDefaults,
            quickStart = {
                // Re-run mode: the wizard skips its gate writes and just
                // finishes back here.
                startActivity(
                    Intent(this, com.hypernova.launcher.onboarding.OnboardingActivity::class.java)
                        .putExtra(com.hypernova.launcher.onboarding.OnboardingActivity.EXTRA_RERUN, true)
                )
            },
            restartLauncher = ::confirmRestart,
            showCrashLog = ::showCrashLog,
            recentProblems = { recentProblems },
            copyProblemReport = ::copyProblemReport,
            localDataAmount = { localData[it] },
            clearLocalData = ::confirmClearLocalData,
            clearUsageHistory = ::confirmClearUsageHistory,
            cleanUpLeftovers = ::confirmCleanUpLeftovers,
            keepHiddenOutOfUsage = viewModel::keepHiddenOutOfUsage,
            // Kept beside the settings, so no settings change redraws the
            // rows: the usage store's write does (onCreate's collector).
            setKeepHiddenOutOfUsage = viewModel::setKeepHiddenOutOfUsage,
            onBadgesEnabled = {
                com.hypernova.launcher.ui.PermissionPrompts
                    .explainNotificationAccess(this, R.string.notification_access_badges)
            },
            onPopupNotificationsEnabled = {
                com.hypernova.launcher.ui.PermissionPrompts
                    .explainNotificationAccess(this, R.string.notification_access_popup)
            },
            explainAccessibility = { com.hypernova.launcher.ui.PermissionPrompts.explainAccessibility(this) },
            requestDeviceAdmin = ::launchDeviceAdminRequest,
            onSearchContactsEnabled = {
                if (checkSelfPermission(android.Manifest.permission.READ_CONTACTS) !=
                    android.content.pm.PackageManager.PERMISSION_GRANTED
                ) {
                    requestContactsPermission.launch(android.Manifest.permission.READ_CONTACTS)
                }
            },
            onSearchCalendarEnabled = {
                if (checkSelfPermission(android.Manifest.permission.READ_CALENDAR) !=
                    android.content.pm.PackageManager.PERMISSION_GRANTED
                ) {
                    requestSearchCalendarPermission.launch(android.Manifest.permission.READ_CALENDAR)
                }
            },
            editPopupRows = ::showPopupRowsDialog,
            onFeedCalendarEnabled = ::requestFeedCalendarIfNeeded,
            onFeedContactsEnabled = ::requestFeedContactsIfNeeded,
            onFeedPicturesEnabled = ::requestFeedPicturesIfNeeded,
            editFeedPhotoAlbums = ::showFeedPhotoAlbums,
            editCard = { card ->
                com.hypernova.launcher.ui.CustomCardEditorSheet
                    .show(this, viewModel, card, undoAnchor = binding.settingsTabs.takeIf { it.isVisible })
            },
            openNotificationAccess = {
                com.hypernova.launcher.ui.PermissionPrompts.openNotificationAccessWithHelp(this)
            },
            // Add card: the add sheet. A widget is bound by the launcher, so
            // that choice goes back to the feed and picks one there.
            addCard = {
                com.hypernova.launcher.ui.FeedAddSheet.show(
                    this, viewModel,
                    onWidget = {
                        LauncherActivity.addFeedWidgetRequested = true
                        startActivity(
                            Intent(this, LauncherActivity::class.java)
                                .putExtra(LauncherActivity.EXTRA_ADD_FEED_WIDGET, true)
                                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                        )
                    },
                    onShortcuts = {
                        com.hypernova.launcher.ui.CustomCardEditorSheet
                            .show(this, viewModel, null, undoAnchor = binding.settingsTabs.takeIf { it.isVisible })
                    },
                    onPlaces = {
                        com.hypernova.launcher.ui.CustomCardEditorSheet.show(
                            this, viewModel, null,
                            undoAnchor = binding.settingsTabs.takeIf { it.isVisible },
                            newPlaces = true
                        )
                    },
                    onCountdowns = {
                        com.hypernova.launcher.ui.CustomCardEditorSheet.show(
                            this, viewModel, null,
                            undoAnchor = binding.settingsTabs.takeIf { it.isVisible },
                            newCountdowns = true
                        )
                    },
                    onNotes = {
                        com.hypernova.launcher.ui.CustomCardEditorSheet.show(
                            this, viewModel, null,
                            undoAnchor = binding.settingsTabs.takeIf { it.isVisible },
                            newNotes = true
                        )
                    },
                    onToggles = {
                        com.hypernova.launcher.ui.CustomCardEditorSheet.show(
                            this, viewModel, null,
                            undoAnchor = binding.settingsTabs.takeIf { it.isVisible },
                            newToggles = true
                        )
                    },
                    onWeek = {
                        com.hypernova.launcher.ui.CustomCardEditorSheet.show(
                            this, viewModel, null,
                            undoAnchor = binding.settingsTabs.takeIf { it.isVisible },
                            newWeek = true
                        )
                    },
                    requestCalendar = ::requestFeedCalendarIfNeeded,
                    requestContacts = ::requestFeedContactsIfNeeded,
                    requestPictures = ::requestFeedPicturesIfNeeded
                )
            },
            openSection = { title -> navigateTo(title, 0) },
            // Placement > Widget with none picked: the launcher binds one, so
            // the pick happens on the home screen.
            pickSearchBarWidget = {
                LauncherActivity.searchBarWidgetRequested = true
                startActivity(
                    Intent(this, LauncherActivity::class.java)
                        .putExtra(LauncherActivity.EXTRA_PICK_SEARCH_BAR_WIDGET, true)
                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                )
            }
        )
        catalogueActions = actions
        sections = SettingsCatalogue.sections(context = this, viewModel = viewModel, actions = actions)
        styleSection = SettingsCatalogue.styleSection(context = this, viewModel = viewModel, actions = actions)
        renderedFeedCards = viewModel.state.value.model.feedCards
        // A recreate (a theme or accent change) stays on the same page. The
        // tab bar restores its own selection, and the list has to agree.
        savedInstanceState?.let { state ->
            currentTab = if (state.getString(STATE_TAB) == Tab.STYLE.name) Tab.STYLE else Tab.SETTINGS
            val sectionTitle = state.getInt(STATE_SECTION, 0)
            currentSection = sectionTitled(sectionTitle)
            changedLanding = state.getInt(STATE_CHANGED_LANDING, 0)
            changedGroup = state.getInt(STATE_CHANGED_GROUP, changedLanding)
            restoredGroup = state.getString(STATE_GROUP)
            // Where it was on the page, too. The list and the app bar bring
            // back their own scroll, which a first showing of the page would
            // reset to the top.
            shownPage = currentTab to currentSection?.title
            // That scroll is a row position, so the accordions open then are
            // opened again before the first render lays the rows out.
            state.getIntArray(STATE_OPEN_ACCORDIONS)?.let { adapter.openAccordions = it }
            styleFromList = state.getBoolean(STATE_STYLE_FROM_LIST, false)
            cameFromDrawer = state.getBoolean(STATE_CAME_FROM_DRAWER, false)
            drawerLanding = state.getString(STATE_DRAWER_LANDING)
            searchActive = state.getBoolean(STATE_SEARCH_ACTIVE, false)
            pendingShortcutTarget = state.getString(STATE_SHORTCUT_TARGET)
            exportAfterPick = state.getBoolean(STATE_EXPORT_AFTER_PICK, false)
            rotateAfterPick = state.getBoolean(STATE_ROTATE_AFTER_PICK, false)
            exportIconsAsShown = state.getBoolean(STATE_EXPORT_ICONS_AS_SHOWN, false)
            labelFontTarget = state.getString(STATE_LABEL_FONT_TARGET)
            // A section's search field shows again with its text, which
            // Android puts back.
            if (searchActive && currentSection != null) {
                binding.settingsTitle.visibility = View.GONE
                binding.settingsSearchInput.visibility = View.VISIBLE
            }
        }
        // A fresh open brings back the sections left open last time (#254).
        if (savedInstanceState == null) adapter.openAccordions = loadOpenAccordions()
        // A backup pick waiting for its Restore answer, or a restore that
        // finished, across a recreate (B27).
        backup.watch()
        // An app checklist the recreate closed, with its unsaved ticks (B126).
        if (savedInstanceState != null) {
            binding.root.post { if (!isFinishing && !isDestroyed) reopenChecklist() }
        } else {
            viewModel.openChecklist = null
        }
        // A page reset's Undo the recreate (its new accent) dropped (#89),
        // or one setting's (#91).
        if (savedInstanceState != null) {
            binding.root.post(::offerResetPageUndo)
            binding.root.post { offerResetSettingUndo() }
        } else {
            viewModel.pageUndo = null
            viewModel.settingUndo = null
        }

        binding.settingsRecycler.layoutManager = LinearLayoutManager(this)
        binding.settingsRecycler.adapter = adapter
        groupCards = com.hypernova.launcher.ui.settings.SettingsGroupDecoration(this, adapter)
        binding.settingsRecycler.addItemDecoration(groupCards)
        stickyLabels = com.hypernova.launcher.ui.settings.StickyGroupLabels(this, adapter)
        binding.settingsRecycler.addItemDecoration(stickyLabels)
        // Watched rather than consumed: the row's own click listener still
        // runs, this only remembers where the press landed so the menu it
        // opens can appear there.
        binding.settingsRecycler.addOnItemTouchListener(
            object : androidx.recyclerview.widget.RecyclerView.SimpleOnItemTouchListener() {
                override fun onInterceptTouchEvent(
                    rv: androidx.recyclerview.widget.RecyclerView,
                    e: android.view.MotionEvent
                ): Boolean {
                    if (e.actionMasked == android.view.MotionEvent.ACTION_DOWN) {
                        // Into window coordinates, which is what the menu
                        // places itself in; the list is not always at x = 0.
                        val location = IntArray(2)
                        rv.getLocationInWindow(location)
                        menuTouchX = e.x + location[0]
                    }
                    return false
                }
            }
        )
        binding.backButton.setOnClickListener {
            if (searchActive || currentSection != null) navigateBack() else finish()
        }
        onBackPressedDispatcher.addCallback(this, backCallback)
        binding.settingsSearchButton.setOnClickListener { setSearchActive(!searchActive) }
        binding.settingsSearchInput.doAfterTextChanged {
            if (searchActive) render()
        }
        // The pill searches in place: a query turns the list into results and
        // emptying it brings the list back, with the keyboard left up for the
        // next try. Leaving search for good (back, a result) goes through
        // setSearchActive(false).
        binding.rootSearchInput.doAfterTextChanged { text ->
            val hasQuery = !text.isNullOrBlank()
            if (hasQuery || searchActive) {
                searchActive = hasQuery
                render()
            }
        }
        binding.rootSearchInput.setOnEditorActionListener { view, actionId, _ ->
            if (actionId != android.view.inputmethod.EditorInfo.IME_ACTION_SEARCH) return@setOnEditorActionListener false
            getSystemService(InputMethodManager::class.java)?.hideSoftInputFromWindow(view.windowToken, 0)
            true
        }
        // The pill around the field (its magnifier, its ends) focuses it too.
        binding.rootSearchPill.setOnClickListener {
            binding.rootSearchInput.requestFocus()
            getSystemService(InputMethodManager::class.java)?.showSoftInput(binding.rootSearchInput, 0)
        }
        // A tab picked by hand ends a visit from Changed settings.
        binding.tabSettings.setOnClickListener {
            changedLanding = 0
            selectTab(Tab.SETTINGS)
        }
        binding.tabStyle.setOnClickListener {
            changedLanding = 0
            selectTab(Tab.STYLE)
        }
        // Each pill clips its press ripple to its own rounded shape.
        binding.tabSettings.clipToOutline = true
        binding.tabStyle.clipToOutline = true

        applySettingsSurface(viewModel.state.value.prefs)
        render()

        // A recreate keeps the intent it was opened with, deep link and all,
        // but it has moved on from there: it restores its own page instead.
        if (savedInstanceState == null) handleDeepLink(intent)

        // Rotate wallpaper's rows (#126) follow its state, which lives beside
        // the settings rather than in them: the switch, a folder picked, a
        // picture set (or the folder found gone) while the page is open.
        lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.STARTED) {
                rotator.flow.collect {
                    adapter.updatePrefs(viewModel.state.value.prefs)
                    followChanged()
                }
            }
        }

        // Preview mode lives beside the settings: the card heading the list
        // follows it.
        lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.STARTED) {
                changePreview.flow.collect {
                    adapter.updatePrefs(viewModel.state.value.prefs)
                    if (!searchActive) render()
                }
            }
        }

        // About's update rows follow the update check's state, which lives
        // beside the settings: a check started, finished or failed, or an
        // update found, while the page is open.
        lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.STARTED) {
                kotlinx.coroutines.flow.combine(updater.flow, updater.busy) { _, _ -> Unit }.collect {
                    if (!searchActive && currentSection?.title == R.string.about) render()
                }
            }
        }

        // Scheduled export's rows follow its state, which lives beside the
        // settings rather than in them: a folder picked, an export that
        // finished (or found the folder gone) while the page is open.
        lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.STARTED) {
                exporter.flow.collect {
                    if (!searchActive && currentSection?.title == R.string.settings_section_backup) render()
                    followChanged()
                }
            }
        }

        // Data and privacy's Keep hidden apps out of history (#105) lives in
        // the usage store, beside the settings: its row redraws when the
        // store says it changed (a tap, a reset or its Undo), and the
        // amounts are measured again, as turning it on forgets entries.
        lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.STARTED) {
                var shown: Boolean? = null
                viewModel.keepHiddenOutOfUsageState.collect { on ->
                    if (on == null) return@collect
                    val changed = shown != null && shown != on
                    shown = on
                    adapter.updatePrefs(viewModel.state.value.prefs)
                    if (changed && currentSection?.title == R.string.data_privacy && !searchActive) measureLocalData()
                }
            }
        }

        // App drawer's Require unlock to show hidden apps (#117) lives in
        // the usage store too: its row redraws when the store says it
        // changed (a tap, a reset to its default or its Undo).
        lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.STARTED) {
                viewModel.hiddenAppsLockState.collect { on ->
                    if (on != null) adapter.updatePrefs(viewModel.state.value.prefs)
                }
            }
        }

        // Backup's Include usage data (#111) lives in the usage store too:
        // its row redraws when the store says it changed (a tap, a reset to
        // its default (#91) or its Undo).
        lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.STARTED) {
                viewModel.includeUsageInBackupsState.collect { on ->
                    if (on != null) adapter.updatePrefs(viewModel.state.value.prefs)
                }
            }
        }

        lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.STARTED) {
                viewModel.state.collect { state ->
                    // The Cards section's rows ARE the cards: a save, delete
                    // or pin from the editor rebuilds the catalogue so the
                    // list under the sheet is current when it closes.
                    if (state.model.feedCards != renderedFeedCards) {
                        renderedFeedCards = state.model.feedCards
                        val shownTitle = currentSection?.title
                        sections = SettingsCatalogue.sections(
                            context = this@SettingsActivity, viewModel = viewModel, actions = actions
                        )
                        if (shownTitle != null) {
                            currentSection = sectionTitled(shownTitle)
                        }
                        // An open section shows its new rows. The root keeps
                        // its rows (upstream #460): they look their section
                        // up by title when tapped, so a cold start's late
                        // cards never leave the Cards row on the stale, empty
                        // one.
                        if (!searchActive) render()
                    }
                    followChanged()
                    binding.settingsRecycler.followLauncherAnimations(state.prefs)
                    // Before the rows render: another pack's count is
                    // dropped first, so Pack coverage says Counting rather
                    // than the old pack's number under the new one's name.
                    followPackCoverage()
                    adapter.updatePrefs(state.prefs)
                    groupsPane?.refresh()
                    bindPreviewPane(currentSection)
                    applySettingsSurface(state.prefs)
                    // Night mode recreates activities on its own; an accent
                    // change has to ask, and only when it really changed.
                    ThemeEngine.applyMode(this@SettingsActivity, state.prefs)
                    recreateForAccent(state.prefs)
                }
            }
        }
    }

    private fun recreateForAccent(prefs: LauncherPrefs) {
        if (stylePickerOpen) return
        val accent = com.hypernova.launcher.ui.theme.CustomAccent.settingsAccent(this, prefs)
            ?: ThemeEngine.accentColor(this, prefs.accentColor)
        val text = com.hypernova.launcher.ui.theme.CustomAccent.settingsText(this, prefs)
        val pureBlack = com.hypernova.launcher.ui.theme.PureBlack.active(this, prefs)
        if (accent != appliedAccent || text != appliedText || pureBlack != appliedPureBlack) {
            appliedAccent = accent
            appliedText = text
            appliedPureBlack = pureBlack
            recreate()
        }
    }

    // The SETTINGS surface falls back to the theme background when unstyled.
    // The pages' cards stand out from it: the theme's surface colour
    // over the theme background, else the styled surface lifted toward white
    // (a lot on a light one, a touch on a dark one).
    private fun applySettingsSurface(prefs: LauncherPrefs) {
        val resolved = Styles.resolve(this, prefs).of(SurfaceId.SETTINGS)
        val surface = resolved.surface
        pageSurface = surface
        binding.root.setBackgroundColor(surface)
        // The clock sits on this background: dark icons on a light one, like
        // a yellow Background in dark mode (#281).
        WindowCompat.getInsetsController(window, binding.root).isAppearanceLightStatusBars =
            androidx.core.graphics.ColorUtils.calculateLuminance(surface or OPAQUE) > HALF
        groupCards.cardColor = when {
            surface == themeShade(prefs, R.color.background) -> themeShade(prefs, R.color.surface)
            androidx.core.graphics.ColorUtils.calculateLuminance(surface or OPAQUE) > HALF ->
                androidx.core.graphics.ColorUtils.blendARGB(surface, android.graphics.Color.WHITE, CARD_LIFT_LIGHT)
            else -> androidx.core.graphics.ColorUtils.blendARGB(surface, android.graphics.Color.WHITE, CARD_LIFT_DARK)
        }
        groupCards.dividerColor = getColor(R.color.settingsPageDivider)
        // Labels stuck to the top sit on the page colour, opaque so the
        // cards scroll under them unseen.
        stickyLabels.pageColor = androidx.core.graphics.ColorUtils.compositeColors(
            surface,
            themeShade(prefs, R.color.background) or OPAQUE
        )
        binding.settingsRecycler.invalidateItemDecorations()
        groupsPane?.cardColor = groupCards.cardColor
        styleTabBar(surface, resolved.text)
    }

    // The page colour the navigation bar sits on where the tab bar is hidden.
    private var pageSurface = 0

    // A theme shade as these pages draw it: black under Pure black.
    private fun themeShade(prefs: LauncherPrefs, colorRes: Int): Int =
        com.hypernova.launcher.ui.theme.PureBlack.color(this, prefs, colorRes)

    // The theme's tab colours, kept for the selected tab's accent.
    private val themeTabColors by lazy { binding.tabSettings.textColors }

    // The Settings/Style bar takes the settings colours too (#364): a
    // styled background gives it the cards' shade, and the tab that isn't
    // current the settings text. Unstyled, it keeps the theme's own shade.
    private fun styleTabBar(surface: Int, text: Int) {
        val prefs = viewModel.state.value.prefs
        val plate = if (surface == themeShade(prefs, R.color.background)) {
            themeShade(prefs, R.color.settingsNav)
        } else {
            groupCards.cardColor
        }
        ((binding.settingsTabs.background?.mutate() as? android.graphics.drawable.LayerDrawable)
            ?.getDrawable(0) as? android.graphics.drawable.GradientDrawable)?.setColor(plate)
        val selected = themeTabColors.getColorForState(intArrayOf(android.R.attr.state_selected), 0)
        val idle = androidx.core.graphics.ColorUtils.setAlphaComponent(text, TAB_TEXT_ALPHA)
        val colors = android.content.res.ColorStateList(
            arrayOf(intArrayOf(android.R.attr.state_selected), intArrayOf()),
            intArrayOf(selected, idle)
        )
        for (tab in listOf(binding.tabSettings, binding.tabStyle)) {
            tab.setTextColor(colors)
            androidx.core.widget.TextViewCompat.setCompoundDrawableTintList(tab, colors)
        }
        tabPlate = plate
        applyNavButtons()
    }

    private var tabPlate = 0

    // The navigation buttons read against what they sit on: the tab bar on
    // the two root lists, the page on a section (#364).
    private fun applyNavButtons() {
        val under = if (binding.settingsTabs.isVisible) tabPlate else pageSurface
        WindowCompat.getInsetsController(window, binding.root).isAppearanceLightNavigationBars =
            androidx.core.graphics.ColorUtils.calculateLuminance(under or OPAQUE) > HALF
    }

    override fun onResume() {
        super.onResume()
        // Guest mode (#133) keeps Settings shut, reached from Recents or
        // its drawer entry alike.
        if (guestStore.state.value.active) {
            Toast.makeText(this, R.string.guest_mode_settings_blocked, Toast.LENGTH_SHORT).show()
            finish()
            return
        }
        // Data and privacy is measured again: a crash, a share or a search
        // may have added to it meanwhile.
        localDataMeasured = false
        // Problems and performance is read again for the same reason.
        problemsRead = false
        // The profile on show may have changed by gesture meanwhile (#132).
        readHomeProfileShowing()
        // The default-home row depends on role state that can change while
        // the activity is backgrounded.
        render()
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putString(STATE_TAB, currentTab.name)
        currentSection?.let { outState.putInt(STATE_SECTION, it.title) }
        groupsPane?.editing?.let { outState.putString(STATE_GROUP, it) }
        outState.putIntArray(STATE_OPEN_ACCORDIONS, adapter.openAccordions)
        // The search and the way Back goes, which a rotation used to lose
        // (B103).
        pendingShortcutTarget?.let { outState.putString(STATE_SHORTCUT_TARGET, it) }
        outState.putBoolean(STATE_SEARCH_ACTIVE, searchActive)
        outState.putBoolean(STATE_STYLE_FROM_LIST, styleFromList)
        outState.putBoolean(STATE_CAME_FROM_DRAWER, cameFromDrawer)
        outState.putInt(STATE_CHANGED_LANDING, changedLanding)
        outState.putInt(STATE_CHANGED_GROUP, changedGroup)
        drawerLanding?.let { outState.putString(STATE_DRAWER_LANDING, it) }
        outState.putBoolean(STATE_EXPORT_AFTER_PICK, exportAfterPick)
        outState.putBoolean(STATE_ROTATE_AFTER_PICK, rotateAfterPick)
        outState.putBoolean(STATE_EXPORT_ICONS_AS_SHOWN, exportIconsAsShown)
        labelFontTarget?.let { outState.putString(STATE_LABEL_FONT_TARGET, it) }
    }

    override fun onDestroy() {
        // Its static reference would otherwise hold this screen (B70).
        com.hypernova.launcher.ui.ChoiceMenu.dismissCurrent()
        // Checklists and pickers open over this screen go with it, rather
        // than leak as windows of a screen that is gone (B126).
        com.hypernova.launcher.ui.OpenDialogs.dismissAll(this)
        super.onDestroy()
    }

    override fun onStart() {
        super.onStart()
        // Back from the background with hidden apps locked (#117): their
        // list goes, to be unlocked again.
        hiddenAppsPicker?.takeIf { it.isShowing && !hiddenGate.mayShow() }?.dismiss()
    }

    override fun onStop() {
        super.onStop()
        saveOpenAccordions()
    }

    // The open Advanced sections and nested switches, kept across launches.
    // Stored by resource name: the ids can change from one build to the next.
    private fun saveOpenAccordions() {
        val pairs = adapter.openAccordions
        val names = (0 until pairs.size / 2).mapNotNull { i ->
            val page = if (pairs[2 * i] == 0) "" else resourceName(pairs[2 * i]) ?: return@mapNotNull null
            val title = resourceName(pairs[2 * i + 1]) ?: return@mapNotNull null
            "$page/$title"
        }
        runCatching {
            getSharedPreferences(UI_STATE_PREFS, MODE_PRIVATE).edit {
                putStringSet(KEY_OPEN_ACCORDIONS, names.toSet())
            }
        }
    }

    private fun loadOpenAccordions(): IntArray {
        val names = runCatching {
            getSharedPreferences(UI_STATE_PREFS, MODE_PRIVATE).getStringSet(KEY_OPEN_ACCORDIONS, null)
        }.getOrNull().orEmpty()
        return names.flatMap { entry ->
            val page = entry.substringBefore('/')
            val pageId = if (page.isEmpty()) 0 else stringId(page)
            val titleId = stringId(entry.substringAfter('/'))
            if (pageId == null || titleId == null) emptyList() else listOf(pageId, titleId)
        }.toIntArray()
    }

    private fun resourceName(id: Int): String? = runCatching { resources.getResourceEntryName(id) }.getOrNull()

    @android.annotation.SuppressLint("DiscouragedApi")
    private fun stringId(name: String): Int? =
        resources.getIdentifier(name, "string", resources.getResourcePackageName(R.string.advanced))
            .takeIf { it != 0 }

    private fun requestFeedCalendarIfNeeded() {
        if (checkSelfPermission(android.Manifest.permission.READ_CALENDAR) !=
            android.content.pm.PackageManager.PERMISSION_GRANTED
        ) {
            requestFeedCalendarPermission.launch(android.Manifest.permission.READ_CALENDAR)
        }
    }

    private fun requestFeedPicturesIfNeeded() {
        if (!com.hypernova.launcher.feed.PicturesQuery.hasAccess(this)) {
            requestFeedPicturesPermission.launch(
                com.hypernova.launcher.feed.PicturesQuery.requestFor(android.os.Build.VERSION.SDK_INT)
            )
        }
    }

    // The Latest photos card's albums, read from the pictures it can see;
    // without photo access it asks for that first. The unsaved ticks wait
    // out a recreate, as the app checklists' do (B126).
    private fun showFeedPhotoAlbums() {
        if (!com.hypernova.launcher.feed.PicturesQuery.hasAccess(this)) {
            if (viewModel.openChecklist?.kind == CHECKLIST_PHOTO_ALBUMS) {
                viewModel.openChecklist = null
            } else {
                requestFeedPicturesIfNeeded()
            }
            return
        }
        com.hypernova.launcher.ui.PhotoAlbumsPick.show(this, lifecycleScope, viewModel, keep = CHECKLIST_PHOTO_ALBUMS)
    }

    private fun requestFeedContactsIfNeeded() {
        if (checkSelfPermission(android.Manifest.permission.READ_CONTACTS) !=
            android.content.pm.PackageManager.PERMISSION_GRANTED
        ) {
            requestFeedContactsPermission.launch(android.Manifest.permission.READ_CONTACTS)
        }
    }

    // Pages opened from a row on another page rather than from the root,
    // and the page that row is on: back returns there.
    private val subPageParents = mapOf(
        R.string.desktop_search_bar to R.string.settings_section_home,
        R.string.drawer_search_bar to R.string.settings_section_drawer,
        R.string.drawer_groups to R.string.settings_section_drawer,
        R.string.problems_page to R.string.about
    )

    // The Drawer groups page is the pane's, not the list's. A search from
    // its toolbar shows results in the list, and Back returns to the pane.
    private fun onGroupsPage(): Boolean =
        currentSection?.title == R.string.drawer_groups && !searchActive && currentTab == Tab.SETTINGS

    private fun showGroupsPane(visible: Boolean) {
        binding.settingsRecycler.isVisible = !visible
        if (!visible) {
            // Left for another page, it opens on the groups next time.
            val stays = currentSection?.title == R.string.drawer_groups
            groupsPane?.let { it.show(false, it.editing.takeIf { stays }) }
            return
        }
        val pane = groupsPane ?: com.hypernova.launcher.ui.settings.groups.DrawerGroupsPane(
            this, binding.groupsPane, viewModel, itemIcons,
            onTitleChanged = ::applyGroupsTitle,
            editFolderIcon = { group ->
                if (group.type == com.hypernova.launcher.data.DrawerGroupType.TAB) {
                    com.hypernova.launcher.ui.TabIconPicker.show(this, lifecycleScope, viewModel, group, ::pickPhoto)
                } else {
                    com.hypernova.launcher.ui.FolderEditSheet
                        .showDrawerFolder(this, lifecycleScope, viewModel, group, ::pickPhoto)
                }
            }
        ).also {
            groupsPane = it
            it.cardColor = groupCards.cardColor
        }
        pane.show(true, restoredGroup ?: pane.editing)
        restoredGroup = null
    }

    // A group's own page goes by the group's name.
    private fun applyGroupsTitle() {
        if (onGroupsPage()) binding.settingsTitle.text = groupsPane?.title ?: getString(R.string.drawer_groups)
    }

    // The picked file is copied in by the view model: a file that isn't a
    // font changes nothing; one that is becomes the custom font and is chosen.
    private fun pickLabelFont(target: com.hypernova.launcher.ui.LabelContext?) {
        labelFontTarget = target?.name ?: LABEL_FONT_ALL
        runLogged("open font picker") { pickLabelFontLauncher.launch(CustomLabelFont.MIME_TYPES) }
            .onFailure {
                labelFontTarget = null
                Toast.makeText(this, R.string.launch_failed, Toast.LENGTH_SHORT).show()
            }
    }

    private fun pickPhoto(fromFiles: Boolean, onPicked: (android.net.Uri?) -> Unit) {
        photoPickCallback = onPicked
        runLogged("open photo picker") {
            if (fromFiles) {
                pickPhotoFileLauncher.launch(arrayOf("image/*"))
            } else {
                pickPhotoLauncher.launch(
                    androidx.activity.result.PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                )
            }
        }.onFailure { Toast.makeText(this, R.string.launch_failed, Toast.LENGTH_SHORT).show() }
    }

    private fun render() {
        binding.tabSettings.isSelected = currentTab == Tab.SETTINGS
        binding.tabStyle.isSelected = currentTab == Tab.STYLE
        val section = currentSection
        backCallback.isEnabled = section != null || searchActive || (styleFromList && currentTab == Tab.STYLE) ||
            (changedLanding != 0 && currentTab == Tab.STYLE)

        applyHeader(section)
        showGroupsPane(onGroupsPage())
        followDataPage(section.takeUnless { searchActive || currentTab != Tab.SETTINGS })
        followProblemsPage(section.takeUnless { searchActive || currentTab != Tab.SETTINGS })
        followPackCoverage()

        // Search mode replaces whatever list was showing with flat results;
        // the rows are plain Rows, so the ordinary adapter renders them. Each
        // new query starts its results from the top; the same query drawn
        // again (back from a result switch's permission dialog) stays put.
        if (searchActive) {
            // Results span every section, so a section's pinned preview goes.
            bindPreviewPane(section)
            // Every keystroke makes new result rows: without the animator
            // they would all fade out and back in, as a page change would.
            showPageWhole()
            adapter.submit(searchResultItems(), viewModel.state.value.prefs)
            val query = searchInput().text?.toString().orEmpty()
            if (query != shownQuery) {
                shownQuery = query
                binding.settingsRecycler.scrollToPosition(0)
            }
            return
        }
        shownQuery = null

        if (currentTab == Tab.STYLE) {
            // A section's pinned preview stays behind with it.
            bindPreviewPane(null)
            adapter.submit(styleSection.items, viewModel.state.value.prefs, page = styleSection.title, tiled = true)
            return
        }

        if (section != null) binding.settingsTitle.text = getString(section.title)
        applyGroupsTitle()

        val items = if (section == null) {
            rootItems()
        } else {
            // The pinned pane owns the preview (F2); the list keeps the rest.
            // That holds while the preview is hidden too: the Dock page
            // opened with the dock off would otherwise show it twice once
            // the dock is turned on, in the pane and as a row.
            bindPreviewPane(section)
            section.items.filterNot { it is SettingItem.Preview }
        }
        if (section == null) bindPreviewPane(null)
        adapter.submit(items, viewModel.state.value.prefs, page = section?.title ?: 0, tiled = section == null)
    }

    // The root list's rows, kept while the same sections show. The adapter
    // keys its stable ids by row object, so fresh rows on every render
    // (each resume, a screen off/on, the cards loading) faded the whole
    // list out and back in (upstream #460). The rows read their subtitles
    // at bind time and their sections at tap time, so kept rows stay
    // current.
    private var rootList: Pair<List<Int>, List<SettingItem>>? = null

    private fun rootItems(): List<SettingItem> {
        val shown = sections.filter {
            it.items.isNotEmpty() && it.title !in subPageParents
        }
        val key = shown.map { it.title }
        rootList?.let { (titles, rows) -> if (titles == key) return rows }
        return buildRootItems(shown).also { rootList = key to it }
    }

    // The root list, grouped: Default launcher on a card of its own,
    // then the sections in three labelled cards. A section no group names
    // (a new one) joins the last card, so it is never lost from the list.
    private fun buildRootItems(shown: List<SettingsSection>): List<SettingItem> {
        val groups = listOf(
            R.string.settings_group_screens to listOf(
                R.string.settings_section_home, R.string.settings_section_dock, R.string.settings_section_drawer,
                R.string.settings_section_folders, R.string.settings_section_feed
            ),
            R.string.settings_group_customize to listOf(
                R.string.settings_section_icons, R.string.gestures, R.string.settings_section_search,
                R.string.modes
            ),
            R.string.settings_group_app to listOf(
                R.string.about, R.string.settings_section_backup, R.string.data_privacy, R.string.permissions,
                R.string.labs
            )
        )
        val grouped = groups.flatMap { it.second }.toSet()
        val unplaced = shown.filter { it.title !in grouped }
        return buildList {
            // Preview mode heads the list: started here, and while it runs,
            // the way to keep or restore is here too.
            add(previewCard())
            add(
                SettingItem.SectionLink(
                    R.string.default_launcher,
                    icon = R.drawable.ic_settings_default,
                    subtitle = { defaultLauncherLabel() },
                    onClick = {
                        if (isHomeRoleNeeded()) requestHomeRole() else openHomeSettings()
                    }
                )
            )
            groups.forEachIndexed { index, (label, titles) ->
                val members = titles.mapNotNull { title -> shown.firstOrNull { it.title == title } } +
                    if (index == groups.lastIndex) unplaced else emptyList()
                if (members.isEmpty()) return@forEachIndexed
                add(SettingItem.Header(label))
                // The Style tab is reachable from the list too: it was looked
                // for here, among the other sections, and taken for gone.
                // Changed settings heads the App card, beside Backup (#90).
                if (label == R.string.settings_group_app) add(changedLink())
                if (label == R.string.settings_group_customize) {
                    add(
                        SettingItem.SectionLink(
                            R.string.style_tab,
                            icon = R.drawable.ic_tab_style,
                            subtitle = { getString(R.string.section_style_subtitle) },
                            onClick = {
                                selectTab(Tab.STYLE)
                                styleFromList = true
                                render()
                            }
                        )
                    )
                }
                members.forEach { add(sectionLink(it)) }
            }
            add(restartLink())
        }
    }

    // Last in the App card, under Labs (#293): a launcher is hard to
    // restart from outside, so the root list offers it directly.
    private fun restartLink(): SettingItem.SectionLink =
        SettingItem.SectionLink(
            R.string.restart_link,
            icon = R.drawable.ic_settings_restart,
            subtitle = { getString(R.string.restart_hypernova_subtitle) },
            onClick = ::confirmRestart
        )

    private fun sectionLink(s: SettingsSection): SettingItem.SectionLink =
        SettingItem.SectionLink(
            s.title,
            icon = sectionIcon(s.title),
            subtitle = { sectionSubtitle(s.title) },
            onClick = {
                // The catalogue is rebuilt when the cards change; the kept
                // row opens the section as it is now.
                currentSection = sections.firstOrNull { it.title == s.title } ?: s
                render()
            }
        )

    private fun changedLink(): SettingItem.SectionLink =
        SettingItem.SectionLink(
            R.string.changed_settings,
            icon = R.drawable.ic_settings_changed,
            subtitle = { getString(R.string.changed_settings_subtitle) },
            onClick = { showChanged() }
        )

    // A page by its title: a catalogue section, or the Changed settings
    // list, worked out afresh; null for none (0 is the root).
    private fun sectionTitled(@androidx.annotation.StringRes title: Int): SettingsSection? =
        if (title == R.string.changed_settings) {
            changedSection()
        } else {
            sections.firstOrNull { it.title == title && title != 0 }
        }

    // The page on show: a section's title, the Style tab's, or 0 for the root.
    private fun shownPageTitle(): Int =
        if (currentTab == Tab.STYLE && currentSection == null) styleSection.title else currentSection?.title ?: 0

    // Changed settings (#90): every row whose setting is not what a fresh
    // install has, under its page's name, with its value now and its
    // default. Nothing is stored; it is worked out each time it opens.
    private fun changedSection(): SettingsSection {
        val prefs = viewModel.state.value.prefs
        val export = exporter.latest
        val rotation = rotator.latest
        changedFrom = Triple(prefs, export, rotation)
        val freshExport = com.hypernova.launcher.data.ScheduledExport()
        val freshRotation = com.hypernova.launcher.data.WallpaperRotation()
        val changes = ChangedSettings.of(
            sections + styleSection,
            prefs,
            viewModel.freshSettings(),
            onOff = { on -> getString(if (on) R.string.mode_on else R.string.mode_off) },
            // Scheduled export's and Rotate wallpaper's own rows read their
            // state, not the settings.
            outside = { row ->
                scheduledExportValue(this, row.title, export)?.let { now ->
                    now to scheduledExportValue(this, row.title, freshExport).orEmpty()
                } ?: wallpaperRotationValue(this, row.title, rotation)?.let { now ->
                    now to wallpaperRotationValue(this, row.title, freshRotation).orEmpty()
                }
            }
        )
        val items = buildList<SettingItem> {
            if (changes.isEmpty()) {
                add(
                    SettingItem.Row(
                        0,
                        onClick = {},
                        titleText = getString(R.string.changed_settings_none),
                        look = SettingItem.RowLook(tappable = false)
                    )
                )
            }
            changes.groupBy { it.page }.forEach { (page, rows) ->
                add(SettingItem.Header(page))
                rows.forEach { change ->
                    add(
                        SettingItem.Row(
                            change.row.title,
                            subtitle = { prefs -> changeSubtitle(change, change.row.hiddenBy(prefs)) },
                            onClick = { openChange(change) }
                        )
                    )
                }
            }
        }
        return SettingsSection(R.string.changed_settings, items)
    }

    // "Off · default On", and for a row a setting hides now, what brings
    // it back, as the settings search says it.
    private fun changeSubtitle(change: ChangedSettings.Change, hidden: SettingItem.HiddenBy?): CharSequence? {
        val value = when {
            change.now == null -> null
            change.default == null -> change.now
            else -> getString(R.string.changed_settings_value, change.now, change.default)
        }
        val reason = hidden?.let(::hiddenReason) ?: return value
        return if (value == null) reason else "$value · $reason"
    }

    // A changed row's page, landed on with the row flashed; a row a
    // setting hides leads to that setting, as a search hit does. Back
    // from there returns to the list.
    private fun openChange(change: ChangedSettings.Change) {
        val hidden = change.row.hiddenBy(viewModel.state.value.prefs)
        val page = hidden?.page?.takeIf { it != 0 } ?: change.page
        changedLanding = page
        changedGroup = change.page
        navigateTo(page, hidden?.setting ?: change.row.title)
    }

    // The Changed settings list on show, worked out again when the settings,
    // the scheduled export or the wallpaper rotation it came from changed
    // since; it stays where it was scrolled.
    private fun followChanged() {
        if (currentSection?.title != R.string.changed_settings) return
        if (changedFrom == Triple(viewModel.state.value.prefs, exporter.latest, rotator.latest)) return
        currentSection = changedSection()
        if (!searchActive) render()
    }

    // Opens Changed settings, made afresh, on the group of the page Back
    // came from (0 for the top).
    private fun showChanged(@androidx.annotation.StringRes fromPage: Int = 0) {
        changedLanding = 0
        if (currentTab != Tab.SETTINGS) {
            currentTab = Tab.SETTINGS
            styleFromList = false
        }
        currentSection = changedSection()
        render()
        // The group's header: a row in another group can share its title
        // (Home's Desktop search bar row, say).
        val position = adapter.headerPositionOf(fromPage)
        if (position > 0) {
            (binding.settingsRecycler.layoutManager as? LinearLayoutManager)
                ?.scrollToPositionWithOffset(position, dp(72))
        }
    }

    // The root list and the Style tab wear the large header: a title that
    // scrolls away over the pinned search pill. A section screen wears the
    // toolbar (back, title, search button) instead. A different page starts
    // at its top with the title showing; searching does not count as one, so
    // the pill stays where it is while it is typed into.
    private var shownPage: Pair<Tab, Int?>? = null

    private fun applyHeader(section: SettingsSection?) {
        val root = section == null
        binding.rootTitle.isVisible = root
        binding.rootTitle.setText(if (currentTab == Tab.STYLE) R.string.style_tab else R.string.settings)
        binding.rootSearch.isVisible = root
        binding.settingsToolbar.isVisible = !root
        // The Settings/Style tabs belong to the two root lists; a section
        // page gives their room to its list, and Back leads to them (#283).
        if (binding.settingsTabs.isVisible != root) {
            binding.settingsTabs.isVisible = root
            ViewCompat.requestApplyInsets(binding.root)
            applyNavButtons()
        }
        // A page opened from the main list takes the keyboard down, whether
        // or not the pill still holds focus (a tap on a row can take it
        // first). A section's own search brings it back up after this.
        if (!root && !searchActive) {
            binding.rootSearchInput.clearFocus()
            hideKeyboardIfShown()
        }
        val page = currentTab to section?.title
        if (page != shownPage) {
            shownPage = page
            binding.settingsAppBar.setExpanded(true, false)
            binding.settingsRecycler.scrollToPosition(0)
            showPageWhole()
        }
    }

    // A new page lands in one frame with its header and preview. The rows
    // keep stable ids, so the item animator would fade the old page's rows
    // out and only then fade the new ones in, a beat behind the rest (#292).
    // It sits out that one layout, then follows the launcher's switch again
    // (#312); accordions and switches still animate.
    private fun showPageWhole() {
        val list = binding.settingsRecycler
        if (list.itemAnimator == null) return
        list.itemAnimator = null
        list.doOnNextLayout { list.followLauncherAnimations(viewModel.state.value.prefs) }
    }

    // Leading icons for the root list.
    @androidx.annotation.DrawableRes
    private fun sectionIcon(@androidx.annotation.StringRes sectionTitle: Int): Int =
        ROOT_SECTIONS[sectionTitle]?.first ?: 0

    // Parks the section's first visible Preview in the pinned pane. Returns
    // whether the pane took it; false hides the pane (root, search, Style).
    private fun bindPreviewPane(section: SettingsSection?): Boolean {
        val prefs = viewModel.state.value.prefs
        val preview = section?.items
            ?.firstOrNull { it is SettingItem.Preview && it.visibleIf(prefs) }
            as? SettingItem.Preview
        if (preview == null || searchActive || currentTab != Tab.SETTINGS) {
            binding.previewFrame.visibility = View.GONE
            binding.previewPane.showsWallpaper = false
            return false
        }
        binding.previewFrame.visibility = View.VISIBLE
        // Clipped to its rounded card, the wallpaper's hole included.
        binding.previewPane.clipToOutline = true
        binding.previewPane.showsWallpaper =
            preview.kind == PreviewKind.HOME || preview.kind == PreviewKind.SEARCH_BAR ||
            preview.kind == PreviewKind.DRAWER || preview.kind == PreviewKind.DOCK ||
            preview.kind == PreviewKind.SEARCH
        // Same guard as the in-list holder: never rebuild mid slider drag.
        if (!previews.isTracking) {
            val view = paneView ?: com.hypernova.launcher.ui.settings.preview.SettingsPreviewView(this).also {
                paneView = it
                // As item_setting_preview.xml has it: a corner badge
                // reaches above its icon's row (#250).
                it.clipChildren = false
                it.clipToPadding = false
                binding.previewPane.addView(
                    it,
                    // Centred in its card, however short the preview is.
                    android.widget.FrameLayout.LayoutParams(
                        android.widget.FrameLayout.LayoutParams.MATCH_PARENT,
                        android.widget.FrameLayout.LayoutParams.WRAP_CONTENT,
                        android.view.Gravity.CENTER_VERTICAL
                    )
                )
            }
            previews.attach(view, preview.kind)
            fitPaneTo(view)
        }
        return true
    }

    // A preview that paints its own surface fills the card, its minimum
    // height included, except the dock's, which the card hugs; the others
    // sit inside its padding.
    private fun fitPaneTo(view: com.hypernova.launcher.ui.settings.preview.SettingsPreviewView) {
        val pad = if (view.fillsPane) 0 else resources.getDimensionPixelSize(R.dimen.space_sm)
        binding.previewPane.setPadding(binding.previewPane.paddingLeft, pad, binding.previewPane.paddingRight, pad)
        val paneMin = resources.getDimensionPixelSize(R.dimen.settings_preview_min_height)
        binding.previewPane.minimumHeight = if (view.fillsPane && !view.keepsPaneHeight) 0 else paneMin
        view.minimumHeight = if (view.keepsPaneHeight) paneMin else 0
    }

    // Root-row blurbs. Long on purpose so they render under the
    // title instead of as value pills.
    private fun sectionSubtitle(@androidx.annotation.StringRes sectionTitle: Int): CharSequence? =
        ROOT_SECTIONS[sectionTitle]?.second?.let(::getString)

    // The pill is the search field under the large header; a section screen
    // searches from its toolbar.
    private fun searchInput(): EditText =
        if (currentSection == null) binding.rootSearchInput else binding.settingsSearchInput

    // The query the results on show were drawn for, null while none are.
    private var shownQuery: String? = null

    private fun searchResultItems(): List<SettingItem> {
        val query = searchInput().text?.toString().orEmpty()
        val found = searchIndex.search(query, viewModel.state.value.prefs, limit = 40)
        val preview = previewHit(query)
        if (preview != null) return listOf(preview) + searchHitRows(found)
        // A query that finds nothing says so, rather than leave a blank list.
        if (found.isEmpty() && query.isNotBlank()) {
            return listOf(
                SettingItem.Row(
                    0,
                    onClick = {},
                    titleText = getString(R.string.settings_search_no_matches, query.trim()),
                    look = SettingItem.RowLook(tappable = false)
                )
            )
        }
        return searchHitRows(found)
    }

    // The index's hits as result rows.
    private fun searchHitRows(found: List<SettingsSearchIndex.Hit>): List<SettingItem> {
        val pages = sections + styleSection
        return found.map { hit ->
            val entry = hit.entry
            // An on/off setting brings its switch, which flips it right
            // here as on its page; the text still opens the page (#92).
            val switch = SearchSwitch.pageSwitch(entry, pages)
            // The entry's own name: a control found inside a row (the Label
            // card's size) is listed as itself and leads to that row. A row
            // a setting hides isn't on its page to land on: the hit names
            // that setting and leads to it instead (#133). A switch waiting
            // on another row leads to that row, as a tap on it does there.
            val open = {
                val prefs = viewModel.state.value.prefs
                val hidden = entry.hiddenBy(prefs)
                val waitsFor = switch?.waitingOn?.invoke(prefs)
                when {
                    hidden != null ->
                        navigateTo(hidden.page.takeIf { it != 0 } ?: entry.sectionTitleRes, hidden.setting)
                    waitsFor != null -> navigateTo(entry.sectionTitleRes, waitsFor)
                    else -> navigateTo(entry.sectionTitleRes, entry.itemTitleRes)
                }
            }
            if (switch != null) {
                SearchSwitch.row(
                    entry, switch,
                    subtitle = { prefs ->
                        hitSubtitle(hit, entry.hiddenBy(prefs), switch.blockedBy(prefs), switch.waitingOn(prefs))
                    },
                    open = open
                )
            } else {
                SettingItem.Row(
                    entry.itemTitleRes,
                    subtitle = { prefs -> hitSubtitle(hit, entry.hiddenBy(prefs)) },
                    onClick = open,
                    titleText = entry.itemLabel
                )
            }
        }
    }

    // A hit's page, and for a hidden row what brings it back:
    // "Dock · Needs Show dock on". A hit found through its description
    // shows that line, so it's clear why it came up (#218). A switch its
    // page greys says why, as the page does, and one waiting on another
    // row names that row: "App drawer search bar · Depends on Placement".
    private fun hitSubtitle(
        hit: SettingsSearchIndex.Hit,
        hidden: SettingItem.HiddenBy?,
        @androidx.annotation.StringRes blocked: Int? = null,
        @androidx.annotation.StringRes waitsFor: Int? = null
    ): CharSequence {
        val entry = hit.entry
        if (hidden == null) {
            if (blocked != null) return "${entry.sectionLabel} · ${getString(blocked)}"
            if (waitsFor != null) {
                return "${entry.sectionLabel} · ${getString(R.string.settings_search_depends_on, getString(waitsFor))}"
            }
            return if (hit.byDescription) "${entry.sectionLabel} · ${entry.description}" else entry.sectionLabel
        }
        return "${entry.sectionLabel} · ${hiddenReason(hidden)}"
    }

    // What brings back a row a setting hides: "Needs Show dock on".
    private fun hiddenReason(hidden: SettingItem.HiddenBy): String {
        val reason = when (hidden.needs) {
            SettingItem.HiddenBy.Needs.ON -> R.string.settings_search_needs_on
            SettingItem.HiddenBy.Needs.OFF -> R.string.settings_search_needs_off
            SettingItem.HiddenBy.Needs.OTHER -> R.string.settings_search_depends_on
        }
        return getString(reason, getString(hidden.setting))
    }

    private fun setSearchActive(active: Boolean) {
        if (searchActive == active) return
        searchActive = active
        val imm = getSystemService(InputMethodManager::class.java)
        if (currentSection == null) {
            // The pill: typing is what starts a search there, so only the
            // way out needs doing. The flag is already down, so clearing the
            // text does not come back through the pill's text watcher.
            if (!active) {
                binding.rootSearchInput.text?.clear()
                binding.rootSearchInput.clearFocus()
                imm?.hideSoftInputFromWindow(binding.rootSearchInput.windowToken, 0)
            }
        } else {
            binding.settingsTitle.visibility = if (active) View.GONE else View.VISIBLE
            binding.settingsSearchInput.visibility = if (active) View.VISIBLE else View.GONE
            if (active) {
                binding.settingsSearchInput.requestFocus()
                imm?.showSoftInput(binding.settingsSearchInput, 0)
            } else {
                binding.settingsSearchInput.text?.clear()
                imm?.hideSoftInputFromWindow(binding.settingsSearchInput.windowToken, 0)
            }
        }
        render()
    }

    // Lands on the section (or the Style tab) holding the matched row, then
    // scrolls it into view; the adapter flashes it on its next bind.
    // singleTask in its own task: reopening Settings resumes the existing
    // instance, so a deep link arrives here and not through onCreate.
    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleDeepLink(intent)
    }

    // Deep link from the global search overlay: land on the section and flash
    // the matched row.
    private fun handleDeepLink(intent: Intent) {
        // Preview mode's notification: the list, asking to keep or restore.
        if (intent.getBooleanExtra(EXTRA_END_PREVIEW, false)) {
            intent.removeExtra(EXTRA_END_PREVIEW)
            if (changePreview.active) askEndPreview()
            return
        }
        if (intent.getBooleanExtra(EXTRA_OPEN_SEARCH_BAR, false)) {
            navigateTo(R.string.desktop_search_bar, 0)
            return
        }
        // A drawer tab's or folder's menu: the Drawer groups page, on that
        // group's own page when it gives one's id ("" is the list).
        intent.getStringExtra(EXTRA_DRAWER_GROUP)?.let { group ->
            navigateTo(R.string.drawer_groups, 0, flash = false)
            groupsPane?.show(true, group.ifEmpty { null })
            drawerLanding = group.ifEmpty { null }
            cameFromDrawer = true
            return
        }
        cameFromDrawer = false
        val section = intent.getIntExtra(EXTRA_SECTION_TITLE_RES, 0)
        if (section != 0) navigateTo(section, intent.getIntExtra(EXTRA_HIGHLIGHT_TITLE_RES, 0))
    }

    // A row of the root list into view, a little below the top, unless it is
    // already among the first rows the open header shows.
    private fun scrollRootTo(@androidx.annotation.StringRes title: Int) {
        val position = adapter.positionOf(title)
        if (position < ROOT_ROWS_IN_VIEW) return
        binding.settingsAppBar.setExpanded(false, false)
        (binding.settingsRecycler.layoutManager as? LinearLayoutManager)
            ?.scrollToPositionWithOffset(position, dp(72))
    }

    private fun selectTab(tab: Tab) {
        styleFromList = false
        if (tab == currentTab) {
            // Still the Style tab, now not reached from the list: Back must
            // not stay armed for a return that is no longer there (B104).
            backCallback.isEnabled = currentSection != null || searchActive ||
                (changedLanding != 0 && currentTab == Tab.STYLE)
            return
        }
        // A section's search lives in its toolbar, which the other tab
        // doesn't show, so it ends here. A query in the pill stays: both
        // tabs wear the pill.
        if (currentSection != null) setSearchActive(false)
        currentTab = tab
        currentSection = null
        render()
    }

    // A row of the open page into view, flashed as a search landing is: where
    // a greyed row that waits on it sends a tap (#323).
    private fun showRow(@androidx.annotation.StringRes title: Int) {
        val position = adapter.positionOf(title)
        if (position < 0) return
        adapter.setHighlight(title)
        (binding.settingsRecycler.layoutManager as? LinearLayoutManager)
            ?.scrollToPositionWithOffset(position, dp(72))
        // A payload rebinds the row in place, so the flash isn't crossfaded.
        adapter.notifyItemChanged(position, SHOW_ROW)
    }

    private fun navigateTo(sectionTitleRes: Int, itemTitleRes: Int, flash: Boolean = true) {
        setSearchActive(false)
        if (flash) adapter.setHighlight(itemTitleRes)
        if (sectionTitleRes == styleSection.title) {
            currentSection = null
            if (currentTab != Tab.STYLE) selectTab(Tab.STYLE) else render()
        } else {
            if (currentTab != Tab.SETTINGS) selectTab(Tab.SETTINGS)
            currentSection = sections.firstOrNull { it.title == sectionTitleRes }
            render()
        }
        val position = adapter.positionOf(itemTitleRes)
        if (position >= 0) {
            (binding.settingsRecycler.layoutManager as? LinearLayoutManager)
                ?.scrollToPositionWithOffset(position, dp(72))
        } else if (flash) {
            // The row is currently hidden by its visibleIf; landing on the
            // section without a flash is the honest outcome.
            adapter.clearHighlight()
        }
    }


    private fun showPaletteSourcePicker() {
        val modes = PaletteSourceMode.entries
        val labels = modes.map { getString(EnumLabels.of(it)) }.toTypedArray()
        val current = modes.indexOf(viewModel.state.value.prefs.paletteSource)

        showChoice(R.string.color_palette, labels, current) { which ->
            val mode = modes[which]
            viewModel.set(Pref.paletteSource, mode)
            if (mode == PaletteSourceMode.CUSTOM) promptPaletteSeed()
        }
    }

    private fun promptPaletteSeed() {
        val input = EditText(this).apply {
            hint = getString(R.string.palette_seed_hint)
            setText(viewModel.state.value.prefs.paletteSeed.removePrefix("#"))
        }
        MaterialAlertDialogBuilder(this)
            .setTitle(R.string.palette_seed_title)
            .setView(com.hypernova.launcher.ui.DialogField.wrap(input))
            .setPositiveButton(R.string.save) { _, _ ->
                val digits = input.text?.toString().orEmpty().trim().removePrefix("#")
                if (digits.length == 6 && digits.toLongOrNull(16) != null) {
                    viewModel.set(Pref.paletteSeed, "#$digits")
                } else {
                    Toast.makeText(this, R.string.palette_seed_invalid, Toast.LENGTH_SHORT).show()
                }
            }
            .setNegativeButton(R.string.cancel, null)
            .show()
    }

    // The Custom engine's search URL, %s where the query goes. An address
    // that isn't http(s) is refused and the field stays open with the error.
    private fun promptSearchUrl(select: Boolean) {
        val prefs = viewModel.state.value.prefs
        val input = EditText(this).apply {
            hint = getString(R.string.search_web_custom_url)
            setText(prefs.searchWebCustomUrl.ifEmpty { "https://" })
            inputType = android.text.InputType.TYPE_CLASS_TEXT or android.text.InputType.TYPE_TEXT_VARIATION_URI
            setSingleLine()
        }
        val dialog = MaterialAlertDialogBuilder(this)
            .setTitle(R.string.search_web_custom_title)
            .setMessage(R.string.search_web_custom_message)
            .setView(com.hypernova.launcher.ui.DialogField.wrap(input))
            .setPositiveButton(R.string.save, null)
            .setNegativeButton(R.string.cancel, null)
            .show()
        dialog.getButton(android.content.DialogInterface.BUTTON_POSITIVE).setOnClickListener {
            val url = input.text?.toString().orEmpty().trim()
            if (!com.hypernova.launcher.search.WebEngine.isUsableUrl(url)) {
                input.error = getString(R.string.search_web_custom_invalid)
                return@setOnClickListener
            }
            viewModel.set(Pref.searchWebCustomUrl, url)
            if (select) viewModel.set(Pref.searchWebProvider, com.hypernova.launcher.search.WebProvider.CUSTOM)
            dialog.dismiss()
        }
    }

    // Current default home's label, shown as the row's value pill.
    private fun defaultLauncherLabel(): CharSequence? = HomeRole.defaultHomeLabel(this)

    // Once we hold the default, the system picker is the only place to change
    // it; ACTION_HOME_SETTINGS is the closest deep link every OEM ships.
    private fun openHomeSettings() {
        runLogged("open default home settings") { startActivity(HomeRole.homeSettingsIntent()) }
    }

    private fun isHomeRoleNeeded(): Boolean = HomeRole.isNeeded(this)

    private fun requestHomeRole() {
        HomeRole.requestIntent(this)?.let { requestHomeRoleLauncher.launch(it) }
    }

    // The action picker: the launcher's actions, any app (hidden ones
    // too) or one of its shortcuts, or an app's shortcut screen.
    // target: what the pick is for (a gesture's name, or the Home button),
    // kept across a recreate while an app's shortcut screen is up.
    private fun showActionPicker(
        title: String,
        actions: List<GestureAction>,
        target: String,
        save: (GestureBinding) -> Unit
    ) {
        com.hypernova.launcher.ui.ActionPickerSheet.show(this, viewModel, title, actions) { pick ->
            val binding = when (pick) {
                com.hypernova.launcher.ui.ActionPick.None -> GestureBinding(GestureAction.NONE)
                is com.hypernova.launcher.ui.ActionPick.Action -> GestureBinding(pick.action)
                is com.hypernova.launcher.ui.ActionPick.Page ->
                    GestureBinding(GestureAction.JUMP_TO_PAGE, payload = pick.index.toString(), label = pick.label)
                is com.hypernova.launcher.ui.ActionPick.App -> GestureBinding(
                    GestureAction.LAUNCH_APP,
                    payload = "${pick.app.packageName}/${pick.app.className}@${pick.app.userSerial}",
                    label = pick.app.label
                )
                is com.hypernova.launcher.ui.ActionPick.Shortcut -> GestureBinding(
                    GestureAction.LAUNCH_SHORTCUT,
                    payload = "${pick.app.packageName}|${pick.shortcutId}@${pick.app.userSerial}",
                    label = pick.label
                )
                is com.hypernova.launcher.ui.ActionPick.Activity -> GestureBinding(
                    GestureAction.LAUNCH_INTENT, payload = pick.intentUri, label = pick.label
                )
                // Only a folder icon's swipe rows offer it: a gesture or a
                // button has no folder to open an app of.
                is com.hypernova.launcher.ui.ActionPick.FolderItem -> return@show
                is com.hypernova.launcher.ui.ActionPick.Legacy -> {
                    pendingShortcutPick = save
                    pendingShortcutTarget = target
                    runLogged("open shortcut creator") {
                        createGestureShortcut.launch(Intent(Intent.ACTION_CREATE_SHORTCUT).setComponent(pick.component))
                    }.onFailure {
                        pendingShortcutPick = null
                        pendingShortcutTarget = null
                        Toast.makeText(this, R.string.launch_failed, Toast.LENGTH_SHORT).show()
                    }
                    return@show
                }
            }
            save(binding)
        }
    }

    private fun saveHomeButton(binding: GestureBinding) {
        viewModel.set(Pref.homeButtonAction, GestureDefaults.encodeBinding(binding))
        // Mirror the legacy pref so old builds and backups derive the same
        // behavior, like badgeStyle keeps badgeCounts in sync.
        viewModel.set(Pref.homeSearch, binding.action == GestureAction.OPEN_SEARCH)
    }

    private fun saveBackButton(binding: GestureBinding) {
        viewModel.set(Pref.backButtonAction, GestureDefaults.encodeBinding(binding))
    }

    // Icon shape: a sheet of every shape drawn as itself, so the choice is
    // made by looking at the shapes rather than by reading their names.
    private fun showIconShapePicker() {
        val prefs = viewModel.state.value.prefs
        val current = prefs.iconShape
        val custom = CustomShapeSpec.decode(prefs.iconShapeCustom)
        val sheetBinding = SheetIconShapeBinding.inflate(layoutInflater)
        val sheet = com.hypernova.launcher.ui.Sheets.open(this)
        val accent = com.google.android.material.color.MaterialColors.getColor(
            sheetBinding.root, androidx.appcompat.R.attr.colorAccent
        )
        val dark = (resources.configuration.uiMode and android.content.res.Configuration.UI_MODE_NIGHT_MASK) ==
            android.content.res.Configuration.UI_MODE_NIGHT_YES
        val corner = dp(SHAPE_TILE_CORNER_DP).toFloat()
        IconShape.entries.forEach { shape ->
            val tile = ItemIconShapeBinding.inflate(layoutInflater, sheetBinding.shapeGrid, false)
            val selected = shape == current
            tile.shapeLabel.setText(EnumLabels.of(shape))
            tile.shapeLabel.setTextColor(getColor(if (selected) R.color.textPrimary else R.color.textSecondary))
            if (selected) tile.shapeLabel.typeface = android.graphics.Typeface.DEFAULT_BOLD
            tile.shapeSwatch.set(shape, custom, if (selected) accent else getColor(R.color.textPrimary))
            tile.shapeTile.background = android.graphics.drawable.GradientDrawable().apply {
                cornerRadius = corner
                if (selected) {
                    setColor(androidx.core.graphics.ColorUtils.setAlphaComponent(
                        accent, if (dark) SHAPE_TINT_DARK else SHAPE_TINT_LIGHT
                    ))
                    setStroke(dp(2), accent)
                } else {
                    setColor(getColor(R.color.settingsPickerTile))
                }
            }
            tile.root.contentDescription = getString(EnumLabels.of(shape))
            tile.root.isSelected = selected
            tile.root.setOnClickListener {
                sheet.dismiss()
                // CUSTOM routes through the per-corner editor; only its OK
                // commits, so cancelling never half-applies the shape.
                if (shape == IconShape.CUSTOM) showCustomShapeEditor() else viewModel.setIconShape(shape)
            }
            sheetBinding.shapeGrid.addView(
                tile.root,
                android.widget.GridLayout.LayoutParams(
                    android.widget.GridLayout.spec(android.widget.GridLayout.UNDEFINED),
                    android.widget.GridLayout.spec(android.widget.GridLayout.UNDEFINED, 1f)
                ).apply { width = 0 }
            )
        }
        sheet.setContentView(sheetBinding.root)
        sheet.show()
    }

    // Per-corner editor for the CUSTOM icon shape: a 0-100% stepper plus a
    // Round/Squircle/Cut toggle per corner, previewed live. OK commits both
    // the spec and iconShape=CUSTOM together.
    private fun showCustomShapeEditor() {
        val dialogBinding = DialogCustomShapeBinding.inflate(layoutInflater)
        val spec = CustomShapeSpec.decode(viewModel.state.value.prefs.iconShapeCustom)
        // Working state, indexed in spec order [TL, TR, BR, BL].
        val radii = intArrayOf(spec.radiusAt(0), spec.radiusAt(1), spec.radiusAt(2), spec.radiusAt(3))
        val cuts = arrayOf(spec.cutAt(0), spec.cutAt(1), spec.cutAt(2), spec.cutAt(3))

        fun current() = CustomShapeSpec(radii.toList(), cuts.map { it.name })

        val values = listOf(
            dialogBinding.tlValue, dialogBinding.trValue, dialogBinding.brValue, dialogBinding.blValue
        )
        val cutToggles = listOf(
            dialogBinding.tlCut, dialogBinding.trCut, dialogBinding.brCut, dialogBinding.blCut
        )

        fun refresh() {
            values.forEachIndexed { index, view ->
                view.text = getString(R.string.opacity_percent, radii[index])
            }
            cutToggles.forEachIndexed { index, view ->
                view.text = getString(EnumLabels.of(cuts[index]))
            }
            dialogBinding.shapePreview.spec = current()
        }

        fun wireCorner(index: Int, minus: android.view.View, plus: android.view.View) {
            // Held, a stepper keeps going until the corner is round or square.
            fun nudge(delta: Int): Boolean {
                val target = (radii[index] + delta).coerceIn(0, 100)
                if (target == radii[index]) return false
                radii[index] = target
                refresh()
                return true
            }
            Steppers.hold(minus, { nudge(-RADIUS_STEP) })
            Steppers.hold(plus, { nudge(RADIUS_STEP) })
            cutToggles[index].setOnClickListener {
                cuts[index] = CornerCut.entries[(cuts[index].ordinal + 1) % CornerCut.entries.size]
                refresh()
            }
        }
        wireCorner(0, dialogBinding.tlMinus, dialogBinding.tlPlus)
        wireCorner(1, dialogBinding.trMinus, dialogBinding.trPlus)
        wireCorner(2, dialogBinding.brMinus, dialogBinding.brPlus)
        wireCorner(3, dialogBinding.blMinus, dialogBinding.blPlus)
        refresh()

        MaterialAlertDialogBuilder(this)
            .setTitle(R.string.custom_shape_title)
            .setView(dialogBinding.root)
            .setPositiveButton(R.string.ok) { _, _ ->
                viewModel.set(Pref.iconShapeCustom, current().encode())
                viewModel.setIconShape(IconShape.CUSTOM)
            }
            .setNegativeButton(R.string.cancel, null)
            .show()
    }

    // Two chained time pickers: dark-from, then dark-until (D1).
    private fun showThemeScheduleEditor() {
        val prefs = viewModel.state.value.prefs
        pickHours(
            prefs.themeScheduleStart, prefs.themeScheduleEnd, R.string.theme_schedule_from, R.string.theme_schedule_until
        ) { start, end -> viewModel.setThemeSchedule(start, end) }
    }

    // Greyscale icons' hours (#121), picked as the theme schedule's are.
    private fun showGreyIconHoursEditor() {
        val setting = com.hypernova.launcher.ui.GreyIcons.setting(viewModel.state.value.prefs)
        pickHours(setting.start, setting.end, R.string.grey_icons_from, R.string.grey_icons_until) { start, end ->
            viewModel.set(
                Pref.styleConfig,
                com.hypernova.launcher.ui.GreyIcons.hoursInto(viewModel.state.value.prefs.styleConfig, start, end)
            )
        }
    }

    // A daily window's start, then its end, in minutes since midnight.
    private fun pickHours(start: Int, end: Int, fromTitle: Int, untilTitle: Int, onPicked: (Int, Int) -> Unit) {
        // The phone's own 12- or 24-hour clock.
        val is24Hour = android.text.format.DateFormat.is24HourFormat(this)
        android.app.TimePickerDialog(
            this,
            { _, startHour, startMin ->
                android.app.TimePickerDialog(
                    this,
                    { _, endHour, endMin -> onPicked(startHour * 60 + startMin, endHour * 60 + endMin) },
                    end / 60, end % 60, is24Hour
                ).apply { setTitle(getString(untilTitle)) }.show()
            },
            start / 60, start % 60, is24Hour
        ).apply { setTitle(getString(fromTitle)) }.show()
    }

    // Where Auto's sunset and sunrise are for (#98): the time zone's
    // estimate, a city from the built-in list, or coordinates typed in.
    private fun showThemeLocationChoice() {
        val stored = NightLocation.storedIn(viewModel.state.value.prefs)
        val current = when {
            NightLocation.parse(stored) == null -> 0
            NightLocation.cityOf(stored) != null -> 1
            else -> 2
        }
        val labels = listOf<CharSequence>(
            getString(R.string.theme_location_estimate),
            getString(R.string.theme_location_city),
            getString(R.string.theme_location_enter)
        )
        showChoice(R.string.theme_location, labels, current) { which ->
            when (which) {
                0 -> setThemeLocation("")
                1 -> showThemeLocationCities()
                else -> showThemeLocationCoordinates()
            }
        }
    }

    // The built-in cities, A to Z, under a search field; a tap picks one.
    private fun showThemeLocationCities() {
        val search = EditText(this).apply {
            hint = getString(R.string.theme_location_search)
            setSingleLine()
        }
        var shown = NightLocation.search("")
        val adapter = android.widget.ArrayAdapter(
            this, android.R.layout.simple_list_item_1, shown.map { it.label }.toMutableList()
        )
        val empty = android.widget.TextView(this).apply {
            text = getString(R.string.theme_location_no_match)
            val pad = (24 * resources.displayMetrics.density).toInt()
            setPadding(pad, pad / 2, pad, pad / 2)
            visibility = android.view.View.GONE
        }
        val list = android.widget.ListView(this).apply {
            this.adapter = adapter
            layoutParams = android.widget.LinearLayout.LayoutParams(
                android.view.ViewGroup.LayoutParams.MATCH_PARENT,
                (resources.displayMetrics.heightPixels * 0.5f).toInt()
            )
        }
        search.addTextChangedListener(object : android.text.TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) = Unit
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) = Unit
            override fun afterTextChanged(s: android.text.Editable?) {
                shown = NightLocation.search(s?.toString().orEmpty())
                adapter.clear()
                adapter.addAll(shown.map { it.label })
                empty.visibility = if (shown.isEmpty()) android.view.View.VISIBLE else android.view.View.GONE
            }
        })
        val content = android.widget.LinearLayout(this).apply {
            orientation = android.widget.LinearLayout.VERTICAL
            addView(com.hypernova.launcher.ui.DialogField.wrap(search))
            addView(empty)
            addView(list)
        }
        val dialog = MaterialAlertDialogBuilder(this)
            .setTitle(R.string.theme_location_city)
            .setView(content)
            .setNegativeButton(R.string.cancel, null)
            .show()
        list.setOnItemClickListener { _, _, position, _ ->
            shown.getOrNull(position)?.let { setThemeLocation(NightLocation.encode(it.place)) }
            dialog.dismiss()
        }
    }

    // Auto's place into the style settings, the rest of them kept.
    private fun setThemeLocation(stored: String) {
        viewModel.set(Pref.styleConfig, NightLocation.into(viewModel.state.value.prefs.styleConfig, stored))
    }

    // A latitude and a longitude, each held to its range; a field that
    // isn't one keeps the dialog open with the error.
    private fun showThemeLocationCoordinates() {
        val place = NightLocation.of(viewModel.state.value.prefs)
        val shown = place?.let(NightLocation::coordinates)
        fun field(@androidx.annotation.StringRes hint: Int, value: String?) = EditText(this).apply {
            this.hint = getString(hint)
            setText(value.orEmpty())
            // The number pad, but a listener that also lets a comma decimal
            // and the minus sign through: the platform's own for a number
            // field takes only 0-9, + - and a point, and drops the rest
            // before NightLocation could read them.
            keyListener = android.text.method.DigitsKeyListener.getInstance(NightLocation.TYPED_CHARACTERS)
            setRawInputType(
                android.text.InputType.TYPE_CLASS_NUMBER or
                    android.text.InputType.TYPE_NUMBER_FLAG_DECIMAL or
                    android.text.InputType.TYPE_NUMBER_FLAG_SIGNED
            )
            setSingleLine()
        }
        val latitude = field(R.string.theme_location_latitude, shown?.first)
        val longitude = field(R.string.theme_location_longitude, shown?.second)
        val content = android.widget.LinearLayout(this).apply {
            orientation = android.widget.LinearLayout.VERTICAL
            addView(com.hypernova.launcher.ui.DialogField.wrap(latitude))
            addView(com.hypernova.launcher.ui.DialogField.wrap(longitude))
        }
        val dialog = MaterialAlertDialogBuilder(this)
            .setTitle(R.string.theme_location_enter)
            .setMessage(R.string.theme_location_message)
            .setView(content)
            .setPositiveButton(R.string.save, null)
            .setNegativeButton(R.string.cancel, null)
            .show()
        latitude.doAfterTextChanged { com.hypernova.launcher.ui.DialogField.error(latitude, null) }
        longitude.doAfterTextChanged { com.hypernova.launcher.ui.DialogField.error(longitude, null) }
        dialog.getButton(android.content.DialogInterface.BUTTON_POSITIVE).setOnClickListener {
            // The error goes on whichever field is wrong (both, if both are),
            // and focus to the first of them.
            val lat = NightLocation.latitude(latitude.text?.toString().orEmpty())
            val lon = NightLocation.longitude(longitude.text?.toString().orEmpty())
            if (lat == null) {
                com.hypernova.launcher.ui.DialogField.error(latitude, getString(R.string.theme_location_latitude_invalid))
            }
            if (lon == null) {
                com.hypernova.launcher.ui.DialogField.error(longitude, getString(R.string.theme_location_longitude_invalid))
            }
            if (lat == null || lon == null) {
                (if (lat == null) latitude else longitude).requestFocus()
                return@setOnClickListener
            }
            setThemeLocation(NightLocation.encode(NightLocation.Place(lat, lon)))
            dialog.dismiss()
        }
    }

    // Rows and columns edit against local state with a live mini-grid; only
    // OK commits, so Cancel never half-applies a grid.
    private fun showDesktopGridDialog() {
        val dialogBinding = DialogDesktopGridBinding.inflate(layoutInflater)
        val prefs = viewModel.state.value.prefs
        var rows = prefs.gridRows
        var cols = prefs.gridCols
        dialogBinding.gridPreview.cellColor = (0x30 shl 24) or (getColor(R.color.textPrimary) and 0xFFFFFF)

        fun refresh() {
            dialogBinding.rowsValue.text = rows.toString()
            dialogBinding.colsValue.text = cols.toString()
            dialogBinding.gridPreview.set(rows, cols)
        }
        // A grid set while Big grid was on keeps its size as the cap, so "+"
        // never shrinks it.
        val most = com.hypernova.launcher.data.GridLimits.desktop(prefs)
        val mostRows = maxOf(most, prefs.gridRows)
        val mostCols = maxOf(most, prefs.gridCols)
        fun nudge(current: Int, delta: Int, least: Int, most: Int, set: (Int) -> Unit): Boolean {
            val target = (current + delta).coerceIn(least, most)
            if (target == current) return false
            set(target)
            refresh()
            return true
        }
        Steppers.hold(dialogBinding.rowsUp, { nudge(rows, 1, 2, mostRows) { rows = it } })
        Steppers.hold(dialogBinding.rowsDown, { nudge(rows, -1, 2, mostRows) { rows = it } })
        Steppers.hold(dialogBinding.colsUp, { nudge(cols, 1, 2, mostCols) { cols = it } })
        Steppers.hold(dialogBinding.colsDown, { nudge(cols, -1, 2, mostCols) { cols = it } })
        dialogBinding.subgridCheck.isChecked = prefs.subgrid
        dialogBinding.subgridToggle.setOnClickListener { dialogBinding.subgridCheck.toggle() }
        refresh()

        MaterialAlertDialogBuilder(this)
            .setTitle(R.string.desktop_grid)
            .setView(dialogBinding.root)
            .setPositiveButton(R.string.ok) { _, _ ->
                viewModel.set(Pref.gridRows, rows)
                viewModel.set(Pref.gridCols, cols)
                viewModel.set(Pref.subgrid, dialogBinding.subgridCheck.isChecked)
            }
            .setNegativeButton(R.string.cancel, null)
            .show()
    }

    // The drawer twin of the desktop grid dialog, on the same layout: rows
    // and columns step down to 0 = Auto (both apply to the two grid styles); the subgrid switch has no drawer meaning
    // and hides. Only OK commits. For landscape (DrawerGridOrientation) the
    // box turns on its side and the subgrid row becomes Same as portrait:
    // on, the steppers rest on the grid landscape lays out from the portrait
    // one (its columns scaled to keep the portrait cell, as the drawer does)
    // and OK stores FOLLOW; off, they start from that grid. Landscape's
    // columns go up to LANDSCAPE_COLUMNS, its window being about twice as wide.
    private fun showDrawerGridDialog(landscape: Boolean = false) {
        val dialogBinding = DialogDesktopGridBinding.inflate(layoutInflater)
        val prefs = viewModel.state.value.prefs
        // The columns a following landscape grid shows, sized off this
        // display's edges (the drawer also takes the side insets off, so it
        // can land a column short of this).
        fun followedColumns(): Int {
            val metrics = resources.displayMetrics
            return DrawerGridOrientation.followedColumns(
                prefs.drawerColumns,
                portraitWidth = minOf(metrics.widthPixels, metrics.heightPixels),
                landscapeWidth = maxOf(metrics.widthPixels, metrics.heightPixels),
                most = DrawerGridOrientation.LANDSCAPE_COLUMNS
            )
        }
        var follow = landscape && DrawerGridOrientation.followsPortrait(prefs)
        var rows = DrawerGridOrientation.rows(prefs, landscape)
        var cols = if (follow) followedColumns() else DrawerGridOrientation.columns(prefs, landscape)
        dialogBinding.gridPreview.cellColor = (0x30 shl 24) or (getColor(R.color.textPrimary) and 0xFFFFFF)
        dialogBinding.subgridRow.visibility = if (landscape) View.VISIBLE else View.GONE
        dialogBinding.subgridLabel.setText(R.string.drawer_grid_follow_portrait)
        if (landscape) {
            (dialogBinding.gridPreview.parent as View).layoutParams.let { box ->
                box.width = box.height.also { box.height = box.width }
            }
        }
        val auto = getString(R.string.drawer_columns_auto)

        fun refresh() {
            dialogBinding.rowsValue.text = rows.takeIf { it > 0 }?.toString() ?: auto
            dialogBinding.colsValue.text = cols.takeIf { it > 0 }?.toString() ?: auto
            // Preview the effective grid; Auto renders a representative one.
            dialogBinding.gridPreview.set(
                rows.takeIf { it > 0 } ?: if (landscape) 3 else 6,
                cols.takeIf { it > 0 } ?: if (landscape) 8 else 4
            )
            dialogBinding.subgridCheck.isChecked = follow
            listOf(dialogBinding.rowsUp, dialogBinding.rowsDown, dialogBinding.colsUp, dialogBinding.colsDown)
                .forEach { it.isEnabled = !follow; it.alpha = if (follow) 0.4f else 1f }
        }
        val mostRows = maxOf(com.hypernova.launcher.data.GridLimits.drawerRows(prefs), rows)
        val mostCols = maxOf(
            if (landscape) {
                DrawerGridOrientation.LANDSCAPE_COLUMNS
            } else {
                com.hypernova.launcher.data.GridLimits.drawerColumns(prefs)
            },
            cols
        )
        fun nudge(current: Int, delta: Int, most: Int, set: (Int) -> Unit): Boolean {
            if (follow) return false
            val target = (current + delta).coerceIn(0, most)
            if (target == current) return false
            set(target)
            refresh()
            return true
        }
        Steppers.hold(dialogBinding.rowsUp, { nudge(rows, 1, mostRows) { rows = it } })
        Steppers.hold(dialogBinding.rowsDown, { nudge(rows, -1, mostRows) { rows = it } })
        Steppers.hold(dialogBinding.colsUp, { nudge(cols, 1, mostCols) { cols = it } })
        Steppers.hold(dialogBinding.colsDown, { nudge(cols, -1, mostCols) { cols = it } })
        dialogBinding.subgridToggle.setOnClickListener {
            follow = !follow
            if (follow) {
                rows = prefs.drawerRows
                cols = followedColumns()
            }
            refresh()
        }
        refresh()

        MaterialAlertDialogBuilder(this)
            .setTitle(if (landscape) R.string.drawer_grid_landscape else R.string.drawer_grid)
            .setMessage(R.string.drawer_grid_rows_note)
            .setView(dialogBinding.root)
            .setPositiveButton(R.string.ok) { _, _ ->
                if (landscape) {
                    viewModel.set(Pref.drawerRowsLandscape, if (follow) DrawerGridOrientation.FOLLOW else rows)
                    viewModel.set(Pref.drawerColumnsLandscape, if (follow) DrawerGridOrientation.FOLLOW else cols)
                } else {
                    viewModel.set(Pref.drawerRows, rows)
                    viewModel.set(Pref.drawerColumns, cols)
                }
            }
            .setNegativeButton(R.string.cancel, null)
            .show()
    }

    // Folder icon appearance: shape + outline/window-color toggles, all
    // edited against a live FolderIconDrawable preview of placeholder tiles.
    // Only OK commits the prefs.
    private fun showFolderIconEditor() {
        val dialogBinding = DialogFolderIconBinding.inflate(layoutInflater)
        val prefs = viewModel.state.value.prefs
        var shapeName = prefs.folderIconShape
        var plateColor = prefs.folderPlateColor
        dialogBinding.outlineCheck.isChecked = prefs.folderIconOutline
        dialogBinding.matchColorCheck.isChecked = prefs.folderMatchWindowColor

        // Placeholder members: colored tiles, so the preview needs no app icons.
        val sampleIcons = listOf(0xFFEF5350, 0xFF42A5F5, 0xFF66BB6A, 0xFFFFCA28).map { color ->
            android.graphics.drawable.GradientDrawable().apply {
                setColor(color.toInt())
                cornerRadius = 8f * resources.displayMetrics.density
            }
        }
        val resolved = Styles.resolve(this, prefs).of(SurfaceId.FOLDER)

        fun refresh() {
            dialogBinding.shapeValue.text = if (shapeName.isEmpty()) {
                getString(R.string.folder_shape_match_icons)
            } else {
                getString(EnumLabels.of(IconShape.fromName(shapeName)))
            }
            // The plate's own colour only counts while it doesn't match.
            val colorShown = if (dialogBinding.matchColorCheck.isChecked) View.GONE else View.VISIBLE
            dialogBinding.colorRow.visibility = colorShown
            dialogBinding.colorDivider.visibility = colorShown
            dialogBinding.colorValue.text = plateColorLabel(plateColor)
            dialogBinding.folderIconPreview.setImageDrawable(
                com.hypernova.launcher.ui.FolderIconDrawable(
                    sampleIcons,
                    dp(FOLDER_PREVIEW_DP),
                    style = prefs.folderPreviewStyle,
                    plateColor = com.hypernova.launcher.ui.FolderIconDrawable.plateColor(
                        dialogBinding.matchColorCheck.isChecked, plateColor, resolved.surface
                    ),
                    shape = com.hypernova.launcher.ui.FolderIconDrawable.plateShape(shapeName, prefs),
                    customSpec = CustomShapeSpec.decode(prefs.iconShapeCustom),
                    outlineColor = if (dialogBinding.outlineCheck.isChecked) resolved.accent else 0,
                    outlineWidthPx = 2f * resources.displayMetrics.density,
                    prioritizeFirst = prefs.folderPrioritizeFirst,
                    glass = com.hypernova.launcher.ui.FolderIconDrawable.glassFor(prefs),
                    customGlass = com.hypernova.launcher.data.CustomGlass.from(prefs),
                    shadow = prefs.iconShadow
                )
            )
        }

        dialogBinding.shapeRow.setOnClickListener { row ->
            // Opened over the row's value, at its end, in the dialog's window.
            val value = dialogBinding.shapeValue
            val valueX = IntArray(2).also(value::getLocationInWindow)[0] + value.width / 2f
            val shapes = IconShape.entries.filter { it != IconShape.SYSTEM }
            val names = listOf("") + shapes.map { it.name }
            val labels = listOf<CharSequence>(getString(R.string.folder_shape_match_icons)) +
                shapes.map { getString(EnumLabels.of(it)) }
            val current = names.indexOf(shapeName).coerceAtLeast(0)
            val extras = MenuExtras(inDialog = row to valueX)
            showChoice(getString(R.string.folder_icon_shape), labels, current, extras) { which ->
                shapeName = names[which]
                refresh()
            }
        }
        dialogBinding.colorRow.setOnClickListener {
            val palette = com.hypernova.launcher.ui.theme.PaletteFactory.resolve(
                this, prefs.paletteSource, prefs.paletteSeed,
                com.hypernova.launcher.ui.theme.ThemeEngine.accentColor(this, prefs.accentColor)
            )
            ColorSheet(this, viewModel, palette, com.hypernova.launcher.ui.FolderIconDrawable.DEFAULT_PLATE_COLOR)
                .show(R.string.folder_plate_color, plateColor) { plateColor = it; refresh() }
        }
        listOf(
            dialogBinding.outlineRow to dialogBinding.outlineCheck,
            dialogBinding.matchColorRow to dialogBinding.matchColorCheck
        ).forEach { (row, box) ->
            row.setOnClickListener { box.toggle() }
            box.setOnCheckedChangeListener { _, _ -> refresh() }
        }
        refresh()

        MaterialAlertDialogBuilder(this)
            .setTitle(R.string.folder_icon_appearance)
            .setView(dialogBinding.root)
            .setPositiveButton(R.string.ok) { _, _ ->
                viewModel.set(Pref.folderIconShape, shapeName)
                viewModel.set(Pref.folderIconOutline, dialogBinding.outlineCheck.isChecked)
                viewModel.set(Pref.folderMatchWindowColor, dialogBinding.matchColorCheck.isChecked)
                viewModel.set(Pref.folderPlateColor, plateColor)
            }
            .setNegativeButton(R.string.cancel, null)
            .show()
    }

    // A curated color by name, any other by hex, and the opacity when it
    // isn't solid: "Red", "Red, 50%", "#3F51B5".
    private fun plateColorLabel(stored: String): String =
        SettingsCatalogue.colorLabel(this, stored, com.hypernova.launcher.ui.FolderIconDrawable.DEFAULT_PLATE_COLOR)

    private fun showLockMethodPicker() {
        val methods = listOf(LockMethod.ACCESSIBILITY, LockMethod.DEVICE_ADMIN)
        val labels = arrayOf(
            getString(R.string.lock_method_accessibility),
            getString(R.string.lock_method_device_admin)
        )
        val current = methods.indexOf(viewModel.state.value.prefs.lockMethod).coerceAtLeast(0)
        showChoice(R.string.lock_method, labels, current) { which ->
            if (methods[which] != LockMethod.DEVICE_ADMIN || HypernovaDeviceAdmin.isActive(this)) {
                viewModel.set(Pref.lockMethod, methods[which])
                return@showChoice
            }
            // Device admin's catch is said before the system screen, and the
            // method is kept only once the admin is really on.
            MaterialAlertDialogBuilder(this)
                .setTitle(R.string.device_admin_confirm_title)
                .setMessage(R.string.lock_admin_note)
                .setPositiveButton(R.string.continue_label) { _, _ -> launchDeviceAdminRequest() }
                .setNegativeButton(R.string.cancel, null)
                .show()
        }
    }

    private val deviceAdminLauncher =
        registerForActivityResult(ActivityResultContracts.StartActivityForResult()) {
            if (HypernovaDeviceAdmin.isActive(this)) viewModel.set(Pref.lockMethod, LockMethod.DEVICE_ADMIN)
            render()
        }

    private fun launchDeviceAdminRequest() {
        val intent = Intent(android.app.admin.DevicePolicyManager.ACTION_ADD_DEVICE_ADMIN)
            .putExtra(android.app.admin.DevicePolicyManager.EXTRA_DEVICE_ADMIN, HypernovaDeviceAdmin.component(this))
            .putExtra(
                android.app.admin.DevicePolicyManager.EXTRA_ADD_EXPLANATION,
                getString(R.string.lock_admin_explanation)
            )
        runLogged("ask for device admin") { deviceAdminLauncher.launch(intent) }
    }

    // Home screen > Home profiles (#132): the profile on show, read off the
    // main thread for the row's subtitle (null: none, or not read yet).
    private var homeProfileShowing: String? = null

    private fun readHomeProfileShowing() {
        lifecycleScope.launch {
            val state = runLogged("read home profiles") { viewModel.homeProfiles() }.getOrNull()
            val showing = state?.active?.name
            if (showing == homeProfileShowing || isFinishing || isDestroyed) return@launch
            homeProfileShowing = showing
            render()
        }
    }

    // Home screen > Guest mode (#133): kept on this phone alone, outside
    // the settings store.
    private val guestStore by lazy { com.hypernova.launcher.data.GuestModeStore.get(this) }

    // The picked apps guest mode would show now.
    private fun guestModeApps(): List<LaunchableApp> = com.hypernova.launcher.data.GuestMode.shown(
        viewModel.state.value.apps, guestStore.state.value.apps, packageName
    )

    // What guest mode does, how it is left and what it doesn't stop, with
    // Start guest mode and Pick apps.
    private fun showGuestMode() {
        val count = guestModeApps().size
        val picked = if (count == 0) {
            getString(R.string.guest_mode_no_apps_picked)
        } else {
            resources.getQuantityString(R.plurals.guest_mode_apps_picked, count, count)
        }
        MaterialAlertDialogBuilder(this)
            .setTitle(R.string.guest_mode)
            .setMessage(getString(R.string.guest_mode_about) + "\n\n" + picked)
            .setPositiveButton(R.string.guest_mode_start) { _, _ -> startGuestMode() }
            .setNeutralButton(R.string.guest_mode_pick_apps) { _, _ -> showGuestAppsPicker() }
            .setNegativeButton(R.string.cancel, null)
            .show()
    }

    // On only with a screen lock to leave it by and an app to show; then
    // the home screen comes up in guest mode and Settings closes.
    private fun startGuestMode() {
        val check = com.hypernova.launcher.data.GuestMode.canStart(
            com.hypernova.launcher.ui.HiddenAppsGate.deviceSecure(this), guestModeApps().size
        )
        when (check) {
            com.hypernova.launcher.data.GuestMode.Start.NO_SCREEN_LOCK -> MaterialAlertDialogBuilder(this)
                .setTitle(R.string.hidden_apps_lock_no_screen_lock_title)
                .setMessage(R.string.guest_mode_no_screen_lock)
                .setPositiveButton(R.string.ok, null)
                .show()
            com.hypernova.launcher.data.GuestMode.Start.NO_APPS -> {
                Toast.makeText(this, R.string.guest_mode_pick_first, Toast.LENGTH_LONG).show()
                showGuestAppsPicker()
            }
            com.hypernova.launcher.data.GuestMode.Start.OK -> {
                guestStore.setActive(true)
                runLogged("open the home screen in guest mode") {
                    startActivity(
                        Intent(this, LauncherActivity::class.java)
                            .setAction(Intent.ACTION_MAIN)
                            .addCategory(Intent.CATEGORY_HOME)
                            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    )
                }
                finish()
            }
        }
    }

    // The apps guest mode shows: those the drawer shows, ticked for those
    // picked.
    private fun showGuestAppsPicker() {
        val apps = com.hypernova.launcher.data.GuestMode.pickable(viewModel.visibleApps(), packageName)
        if (apps.isEmpty()) return
        val picked = guestStore.state.value.apps
        showAppChecklist(
            kind = CHECKLIST_GUEST,
            title = getString(R.string.guest_mode_apps_title),
            apps = apps,
            checked = { com.hypernova.launcher.data.GuestMode.key(it) in picked },
            onSave = { changes ->
                val byKey = changes.mapKeys { (app, _) -> com.hypernova.launcher.data.GuestMode.key(app) }
                guestStore.setApps(com.hypernova.launcher.data.GuestMode.withChanges(guestStore.state.value.apps, byKey))
                render()
            }
        )
    }

    // Save current layout as profile… heads the list; each profile below
    // offers Switch to, Rename, Update from current and Delete.
    private fun showHomeProfiles() {
        lifecycleScope.launch {
            val state = runLogged("read home profiles") { viewModel.homeProfiles() }.getOrNull()
            if (isFinishing || isDestroyed) return@launch
            if (state == null) {
                Toast.makeText(this@SettingsActivity, R.string.home_profiles_unreadable, Toast.LENGTH_LONG).show()
                return@launch
            }
            if (homeProfileShowing != state.active?.name) {
                homeProfileShowing = state.active?.name
                render()
            }
            val labels = state.profiles.map { profile ->
                if (profile.id == state.activeId) getString(R.string.home_profile_active_label, profile.name) else profile.name
            }
            showChoice(R.string.home_profiles, listOf(getString(R.string.home_profile_save_current)) + labels, -1) { picked ->
                if (picked == 0) {
                    promptHomeProfileName(null, state.profiles.size + 1)
                } else {
                    showHomeProfileActions(state.profiles[picked - 1], state.activeId)
                }
            }
        }
    }

    private fun showHomeProfileActions(profile: com.hypernova.launcher.data.HomeProfile, activeId: String?) {
        val showing = profile.id == activeId
        val choices = listOfNotNull(
            (R.string.home_profile_switch_to to { confirmSwitchHomeProfile(profile, activeId) }).takeUnless { showing },
            R.string.home_profile_rename to { promptHomeProfileName(profile, 0) },
            R.string.home_profile_update to { confirmUpdateHomeProfile(profile) },
            R.string.home_profile_delete to { confirmDeleteHomeProfile(profile) }
        )
        MaterialAlertDialogBuilder(this)
            .setTitle(profile.name)
            .setItems(choices.map { getString(it.first) }.toTypedArray()) { _, which -> choices[which].second() }
            .setNegativeButton(R.string.cancel, null)
            .show()
    }

    // A new profile's name (existing null, numbered `number` by default), or
    // a rename. A blank name keeps the field open with why.
    private fun promptHomeProfileName(existing: com.hypernova.launcher.data.HomeProfile?, number: Int) {
        val input = EditText(this).apply {
            hint = getString(R.string.home_profile_name)
            setText(existing?.name ?: getString(R.string.home_profile_default_name, number))
            setSingleLine()
            filters = arrayOf(android.text.InputFilter.LengthFilter(com.hypernova.launcher.data.HomeProfiles.NAME_MAX))
            selectAll()
        }
        val dialog = MaterialAlertDialogBuilder(this)
            .setTitle(if (existing == null) R.string.home_profile_new_title else R.string.home_profile_rename_title)
            .setView(com.hypernova.launcher.ui.DialogField.wrap(input))
            .setPositiveButton(R.string.save, null)
            .setNegativeButton(R.string.cancel, null)
            .show()
        dialog.getButton(android.content.DialogInterface.BUTTON_POSITIVE).setOnClickListener {
            val name = com.hypernova.launcher.data.HomeProfiles.cleanName(input.text?.toString().orEmpty())
            if (name == null) {
                com.hypernova.launcher.ui.DialogField.error(input, getString(R.string.home_profile_name_empty))
                return@setOnClickListener
            }
            dialog.dismiss()
            if (existing == null) {
                runHomeProfileChange(getString(R.string.home_profile_saved, name)) { viewModel.saveHomeProfile(name) }
            } else {
                runHomeProfileChange(null) { viewModel.renameHomeProfile(existing.id, name) }
            }
        }
    }

    // Switching from a layout no profile holds asks first: it is then kept
    // only in Automatic backups.
    private fun confirmSwitchHomeProfile(profile: com.hypernova.launcher.data.HomeProfile, activeId: String?) {
        if (activeId != null) {
            switchHomeProfile(profile)
            return
        }
        MaterialAlertDialogBuilder(this)
            .setTitle(getString(R.string.home_profile_switch_q, profile.name))
            .setMessage(R.string.home_profile_switch_unsaved)
            .setPositiveButton(R.string.home_profile_switch) { _, _ -> switchHomeProfile(profile) }
            .setNegativeButton(R.string.cancel, null)
            .show()
    }

    private fun switchHomeProfile(profile: com.hypernova.launcher.data.HomeProfile) {
        runHomeProfileChange(getString(R.string.home_profile_switched, profile.name)) {
            viewModel.switchHomeProfile(profile.id)
        }
    }

    private fun confirmUpdateHomeProfile(profile: com.hypernova.launcher.data.HomeProfile) {
        MaterialAlertDialogBuilder(this)
            .setTitle(getString(R.string.home_profile_update_q, profile.name))
            .setMessage(R.string.home_profile_update_message)
            .setPositiveButton(R.string.home_profile_update) { _, _ ->
                runHomeProfileChange(getString(R.string.home_profile_updated, profile.name)) {
                    viewModel.updateHomeProfile(profile.id)
                }
            }
            .setNegativeButton(R.string.cancel, null)
            .show()
    }

    private fun confirmDeleteHomeProfile(profile: com.hypernova.launcher.data.HomeProfile) {
        MaterialAlertDialogBuilder(this)
            .setTitle(getString(R.string.home_profile_delete_q, profile.name))
            .setMessage(R.string.home_profile_delete_message)
            .setPositiveButton(R.string.home_profile_delete) { _, _ ->
                runHomeProfileChange(getString(R.string.home_profile_deleted, profile.name)) {
                    viewModel.deleteHomeProfile(profile.id)
                }
            }
            .setNegativeButton(R.string.cancel, null)
            .show()
    }

    // A profile change seen through across a recreate, then said (done, or
    // why not), and the row's subtitle read again.
    private fun runHomeProfileChange(done: String?, change: suspend () -> Unit) {
        lifecycleScope.launch {
            val result = kotlinx.coroutines.withContext(kotlinx.coroutines.NonCancellable) {
                runLogged("change home profiles") { change() }
            }
            if (isFinishing || isDestroyed) return@launch
            result
                .onSuccess { done?.let { Toast.makeText(this@SettingsActivity, it, Toast.LENGTH_SHORT).show() } }
                .onFailure {
                    Toast.makeText(
                        this@SettingsActivity,
                        getString(R.string.home_profiles_failed, it.reason(this@SettingsActivity)),
                        Toast.LENGTH_LONG
                    ).show()
                }
            readHomeProfileShowing()
        }
    }

    // afterDelete: reopened once an entry was deleted, so the list shows
    // what is left; an emptied list just closes, the toast said why. With
    // none yet the list still opens, on Create restore point now alone.
    private fun showAutoBackups(afterDelete: Boolean = false) {
        lifecycleScope.launch {
            // Each file is read for its counts off the main thread.
            val backups = viewModel.autoBackupEntries()
            if (isFinishing || isDestroyed) return@launch
            if (backups.isEmpty() && afterDelete) return@launch
            showAutoBackups(backups)
        }
    }

    // Create restore point now heads the list; each snapshot below it reads
    // as its date, then how many items and pages it holds.
    private fun showAutoBackups(backups: List<com.hypernova.launcher.data.AutoBackupEntry>) {
        val format = java.text.DateFormat.getDateTimeInstance()
        val dates = backups.map { entry ->
            val stamp = com.hypernova.launcher.data.autoBackupStamp(entry.file.name)
            if (stamp != null) format.format(java.util.Date(stamp)) else entry.file.name
        }
        val labels = backups.mapIndexed { index, entry ->
            val counts = entry.counts ?: return@mapIndexed dates[index]
            getString(
                R.string.auto_backup_details,
                dates[index],
                resources.getQuantityString(R.plurals.auto_backup_items, counts.items, counts.items),
                resources.getQuantityString(R.plurals.auto_backup_pages, counts.pages, counts.pages)
            )
        }

        showChoice(R.string.auto_backups, listOf(getString(R.string.auto_backup_create_now)) + labels, -1) { picked ->
            if (picked == 0) {
                createRestorePoint()
                return@showChoice
            }
            val which = picked - 1
            MaterialAlertDialogBuilder(this)
                .setTitle(labels[which])
                .setItems(
                    arrayOf(getString(R.string.restore), getString(R.string.share_backup), getString(R.string.delete_backup))
                ) { _, action ->
                    when (action) {
                        0 -> confirmRestoreAutoBackup(backups[which].file, labels[which])
                        1 -> shareAutoBackup(backups[which].file)
                        else -> confirmDeleteAutoBackup(backups[which].file, dates[which])
                    }
                }
                .setNegativeButton(R.string.cancel, null)
                .show()
        }
    }

    // A snapshot taken now, into the same rolling set as the automatic ones
    // (the oldest goes once it holds five); the list reopens with it on top.
    private fun createRestorePoint() {
        lifecycleScope.launch {
            val created = kotlinx.coroutines.withContext(kotlinx.coroutines.NonCancellable) {
                runLogged("create restore point") { viewModel.createRestorePoint() }.getOrDefault(false)
            }
            if (isFinishing || isDestroyed) return@launch
            Toast.makeText(
                this@SettingsActivity,
                if (created) R.string.auto_backup_created else R.string.auto_backup_create_failed,
                Toast.LENGTH_SHORT
            ).show()
            // The row's "Latest" date follows.
            render()
            if (created) showAutoBackups()
        }
    }

    // The layout, the settings or both come back (#110), as from a file.
    private fun confirmRestoreAutoBackup(file: java.io.File, label: String) {
        var parts = com.hypernova.launcher.data.RestoreParts.BOTH
        val builder = MaterialAlertDialogBuilder(this).setTitle(R.string.restore_backup_q)
        builder
            .setView(
                com.hypernova.launcher.ui.RestorePartsChoice.view(
                    builder.context,
                    parts,
                    { shown -> label + "\n\n" + getString(com.hypernova.launcher.ui.RestorePartsChoice.effect(shown)) }
                ) { chosen -> parts = chosen }
            )
            .setPositiveButton(R.string.restore) { _, _ ->
                val chosen = parts
                lifecycleScope.launch {
                    // Seen through if the screen is recreated part way (a
                    // rotation), as an import from a file is (B100).
                    kotlinx.coroutines.withContext(kotlinx.coroutines.NonCancellable) {
                        runLogged("restore automatic backup") { viewModel.restoreAutoBackup(file, chosen) }
                    }
                        .onSuccess {
                            Toast.makeText(
                                this@SettingsActivity,
                                it.summary(resources),
                                Toast.LENGTH_LONG
                            ).show()
                        }
                        .onFailure {
                            Toast.makeText(
                                this@SettingsActivity,
                                getString(R.string.backup_import_failed, it.reason(this@SettingsActivity)),
                                Toast.LENGTH_LONG
                            ).show()
                        }
                }
            }
            .setNegativeButton(R.string.cancel, null)
            .show()
    }

    // One automatic backup shared as it is: a copy staged in cacheDir/share,
    // the only path the manifest FileProvider exposes, as Share backup does.
    // It is a backup file like any export, so Import reads it back.
    private fun shareAutoBackup(file: java.io.File) {
        lifecycleScope.launch {
            runLogged("share automatic backup") {
                val staged = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                    val dir = java.io.File(cacheDir, "share").apply { mkdirs() }
                    val stamp = com.hypernova.launcher.data.autoBackupStamp(file.name) ?: System.currentTimeMillis()
                    file.copyTo(java.io.File(dir, "backup-$stamp.json"), overwrite = true)
                }
                sendBackupFile(staged)
            }.onFailure {
                Toast.makeText(
                    this@SettingsActivity,
                    getString(R.string.backup_export_failed, it.reason(this@SettingsActivity)),
                    Toast.LENGTH_LONG
                ).show()
            }
        }
    }

    private fun confirmDeleteAutoBackup(file: java.io.File, label: String) {
        MaterialAlertDialogBuilder(this)
            .setTitle(R.string.delete_backup_q)
            .setMessage(getString(R.string.delete_backup_message, label))
            .setPositiveButton(R.string.delete_backup) { _, _ ->
                lifecycleScope.launch {
                    val deleted = kotlinx.coroutines.withContext(kotlinx.coroutines.NonCancellable) {
                        runLogged("delete automatic backup") { viewModel.deleteAutoBackup(file) }.getOrDefault(false)
                    }
                    if (isFinishing || isDestroyed) return@launch
                    Toast.makeText(
                        this@SettingsActivity,
                        if (deleted) R.string.backup_deleted else R.string.backup_delete_failed,
                        Toast.LENGTH_SHORT
                    ).show()
                    // The row's "Latest" date follows, and the list reopens on
                    // what is left.
                    render()
                    showAutoBackups(afterDelete = true)
                }
            }
            .setNegativeButton(R.string.cancel, null)
            .show()
    }

    // Share a fresh export through a chooser. The payload is staged in
    // cacheDir/share, the only path the manifest FileProvider exposes.
    private fun shareBackup() {
        lifecycleScope.launch {
            runLogged("share backup") {
                val payload = viewModel.exportBackup()
                val dir = java.io.File(cacheDir, "share").apply { mkdirs() }
                val file = java.io.File(dir, "backup-${System.currentTimeMillis()}.json")
                file.writeText(payload)
                sendBackupFile(file)
            }.onFailure {
                Toast.makeText(
                    this@SettingsActivity,
                    getString(R.string.backup_export_failed, it.reason(this@SettingsActivity)),
                    Toast.LENGTH_LONG
                ).show()
            }
        }
    }

    // A backup file under cacheDir/share, offered through a chooser.
    private fun sendBackupFile(file: java.io.File) {
        val uri = androidx.core.content.FileProvider.getUriForFile(this, "$packageName.fileprovider", file)
        val send = Intent(Intent.ACTION_SEND)
            .setType("application/json")
            .putExtra(Intent.EXTRA_STREAM, uri)
            .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        startActivity(Intent.createChooser(send, getString(R.string.share_backup)))
    }

    // About > Crash log. Nothing to share: say so. Otherwise share it as a
    // file headed with the version and device a report needs, or clear it
    // once it has been sent so the next report holds only new crashes.
    private fun showCrashLog() {
        val count = HypernovaApp.crashCount(this)
        // No crash, but the log may still hold failures the app carried on
        // from (Diagnostics), which are worth sending too.
        val recovered = count == 0 && HypernovaApp.crashLog(this).length() > 0
        if (count == 0 && !recovered) {
            Toast.makeText(this, R.string.crash_log_none, Toast.LENGTH_SHORT).show()
            return
        }
        MaterialAlertDialogBuilder(this)
            .setTitle(R.string.crash_log)
            .setMessage(
                if (recovered) {
                    getString(R.string.crash_log_recovered_message)
                } else {
                    resources.getQuantityString(R.plurals.crash_log_message, count, count)
                }
            )
            .setPositiveButton(R.string.crash_log_share_button) { _, _ -> shareCrashLog() }
            .setNeutralButton(R.string.crash_log_clear) { _, _ ->
                HypernovaApp.crashLog(this).delete()
                render()
            }
            .setNegativeButton(R.string.cancel, null)
            .show()
    }

    // Staged in cacheDir/share like the backup, the only path the manifest
    // FileProvider exposes.
    private fun shareCrashLog() {
        runLogged("share crash log") {
            val header = "Hypernova ${HypernovaApp.versionLabel(this)}\n" +
                "Android ${android.os.Build.VERSION.RELEASE} (API ${android.os.Build.VERSION.SDK_INT}), " +
                "${android.os.Build.MANUFACTURER} ${android.os.Build.MODEL}\n"
            val dir = java.io.File(cacheDir, "share").apply { mkdirs() }
            val file = java.io.File(dir, "hypernova-crash-log.txt")
            file.writeText(header + HypernovaApp.crashLog(this).readText())
            val uri = androidx.core.content.FileProvider.getUriForFile(this, "$packageName.fileprovider", file)
            val send = Intent(Intent.ACTION_SEND)
                .setType("text/plain")
                .putExtra(Intent.EXTRA_STREAM, uri)
                .putExtra(Intent.EXTRA_SUBJECT, getString(R.string.crash_log_subject))
                .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            startActivity(Intent.createChooser(send, getString(R.string.crash_log_share)))
        }.onFailure {
            Toast.makeText(this, getString(R.string.crash_log_share_failed, it.reason(this)), Toast.LENGTH_LONG)
                .show()
        }
    }

    // About > Problems and performance (#113): the crash log's newest
    // entries, read off the main thread each time the page is opened or
    // comes back to the front; the page is built again from them
    // (Actions.recentProblems). Nothing is written. The phone's details for
    // Copy are worked out in the same read, as the version asks the package
    // manager.
    private var recentProblems: ProblemLog.Recent? = null
    private var problemsDevice: String? = null
    private var problemsRead = false
    private var problemsJob: kotlinx.coroutines.Job? = null
    private lateinit var catalogueActions: SettingsCatalogue.Actions

    private fun followProblemsPage(section: SettingsSection?) {
        if (section?.title != R.string.problems_page) {
            problemsJob?.cancel()
            problemsRead = false
            // Left: the page opens on Reading next time, not on these.
            problemsDevice = null
            if (recentProblems != null) {
                recentProblems = null
                rebuildProblemsPage()
            }
            return
        }
        if (problemsRead) return
        problemsRead = true
        problemsJob?.cancel()
        problemsJob = lifecycleScope.launch {
            val read = runLogged("read the crash log for Problems and performance") {
                kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                    val log = HypernovaApp.crashLog(this@SettingsActivity)
                    ProblemLog.recent(if (log.exists()) log.readText() else "")
                }
            }.getOrNull() ?: ProblemLog.Recent(emptyList(), emptyList())
            val device = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                com.hypernova.launcher.ui.settings.AboutLinks.deviceDetails(this@SettingsActivity)
            }
            if (currentSection?.title != R.string.problems_page) return@launch
            recentProblems = read
            problemsDevice = device
            currentSection = rebuildProblemsPage()
            render()
        }
    }

    // The page's rows are the entries, so the section is built again and
    // put in the place of the old one.
    private fun rebuildProblemsPage(): SettingsSection {
        val page = SettingsCatalogue.problemsSection(this, catalogueActions)
        sections = sections.map { if (it.title == page.title) page else it }
        return page
    }

    // Copy: the page as plain text, for a bug report; the phone's details
    // and the start-up time first, then the entries as the log has them.
    // While the log is still being read there is nothing to copy yet, and
    // the tap says so rather than leaving the clipboard as it was unseen.
    private fun copyProblemReport() {
        val recent = recentProblems
        val device = problemsDevice
        if (recent == null || device == null) {
            Toast.makeText(this, R.string.problems_reading, Toast.LENGTH_SHORT).show()
            return
        }
        val heading = listOf(
            device,
            getString(R.string.device_info_line, getString(R.string.problems_startup),
                SettingsCatalogue.problemsStartupText(this))
        )
        val text = ProblemLog.report(
            heading,
            getString(R.string.problems_group_stalls),
            getString(R.string.problems_group_problems),
            recent
        )
        getSystemService(android.content.ClipboardManager::class.java)
            ?.setPrimaryClip(android.content.ClipData.newPlainText(getString(R.string.problems_page), text))
        if (android.os.Build.VERSION.SDK_INT < android.os.Build.VERSION_CODES.TIRAMISU) {
            Toast.makeText(this, R.string.copied_to_clipboard, Toast.LENGTH_SHORT).show()
        }
    }

    // Data and privacy: how much of each kind is kept, measured off the main
    // thread each time the page is opened or comes back to the front; the
    // rows read it from here (Actions.localDataAmount).
    private var localData: Map<com.hypernova.launcher.data.LocalData, com.hypernova.launcher.data.LocalDataAmount> =
        emptyMap()
    private var localDataMeasured = false
    private var localDataJob: kotlinx.coroutines.Job? = null

    private fun followDataPage(section: SettingsSection?) {
        if (section?.title != R.string.data_privacy) {
            localDataJob?.cancel()
            localDataMeasured = false
            localData = emptyMap()
            return
        }
        if (!localDataMeasured) measureLocalData()
    }

    private fun measureLocalData() {
        localDataMeasured = true
        localDataJob?.cancel()
        localDataJob = lifecycleScope.launch {
            val measured = runLogged("measure the data kept on the phone") { viewModel.measureLocalData() }
                .getOrNull() ?: return@launch
            localData = measured
            if (currentSection?.title == R.string.data_privacy) render()
        }
    }

    // Icons > Pack coverage (#83): how many of the apps the applied pack has
    // an icon for, worked out off the main thread while the Icons page (or
    // a search) is up, and again when the pack or the apps change; the row
    // reads it from here (Actions.iconPackCoverage).
    private var packCoverage: com.hypernova.launcher.data.IconPackCoverage.Result? = null
    private var packCoverageFailed = false
    private var packCoverageKey: Pair<String, List<LaunchableApp>>? = null
    private var packCoverageJob: kotlinx.coroutines.Job? = null

    private fun followPackCoverage() {
        val state = viewModel.state.value
        val pack = state.prefs.iconPack
        val shown = currentTab == Tab.SETTINGS &&
            (searchActive || currentSection?.title == R.string.settings_section_icons)
        if (!shown || pack.isEmpty()) {
            packCoverageJob?.cancel()
            packCoverageKey = null
            packCoverage = null
            packCoverageFailed = false
            return
        }
        val apps = state.apps.filterNot { it.privateSpace }
        val key = pack to apps
        if (key == packCoverageKey) return
        // Another pack starts from Counting; the same pack keeps its count
        // on show until the apps' new one is in.
        if (packCoverageKey?.first != pack) {
            packCoverage = null
            packCoverageFailed = false
        }
        packCoverageKey = key
        packCoverageJob?.cancel()
        packCoverageJob = lifecycleScope.launch {
            val result = runLogged("count the icon pack's apps") { viewModel.iconPackCoverage(pack, apps) }.getOrNull()
            if (packCoverageKey != key) return@launch
            packCoverage = result
            packCoverageFailed = result == null
            adapter.updatePrefs(viewModel.state.value.prefs)
        }
    }

    private fun showIconPackCoverage() {
        val pack = viewModel.state.value.prefs.iconPack.takeIf { it.isNotEmpty() } ?: return
        val coverage = packCoverage ?: run {
            val said = if (packCoverageFailed) R.string.icon_pack_coverage_unknown else R.string.icon_pack_coverage_counting
            Toast.makeText(this, said, Toast.LENGTH_SHORT).show()
            return
        }
        com.hypernova.launcher.ui.PackCoverageList.show(this, lifecycleScope, viewModel, pack, coverage)
    }

    // A row's Clear: confirmed first, saying what goes and that the layout
    // and settings stay. Nothing kept: said, with nothing to confirm.
    private fun confirmClearLocalData(kind: com.hypernova.launcher.data.LocalData) {
        if (localData[kind]?.isEmpty == true) {
            Toast.makeText(this, R.string.data_nothing_to_clear, Toast.LENGTH_SHORT).show()
            return
        }
        confirmClear(
            com.hypernova.launcher.ui.settings.DataPrivacy.title(kind),
            com.hypernova.launcher.ui.settings.DataPrivacy.clearMessage(kind)
        ) { viewModel.clearLocalData(kind) }
    }

    // Clear usage history (#105): launch counts, recent apps and recent
    // searches in one go, confirmed as each one's own Clear is.
    private fun confirmClearUsageHistory() {
        val usage = com.hypernova.launcher.ui.settings.DataPrivacy.usage
        if (usage.all { localData[it]?.isEmpty == true }) {
            Toast.makeText(this, R.string.data_nothing_to_clear, Toast.LENGTH_SHORT).show()
            return
        }
        confirmClear(R.string.data_clear_usage_history, R.string.data_clear_usage_history_message) {
            viewModel.clearUsageHistory()
        }
    }

    // Clean up leftovers (#108): counted off the main thread, then each kind
    // with its count. Placeholder icons (#103) are a tick of their own, off,
    // so they stay unless picked; ticked, the counts take in what is kept
    // for their apps too. An automatic backup is taken first, which launch
    // counts are not in.
    private var leftoversJob: kotlinx.coroutines.Job? = null

    private fun confirmCleanUpLeftovers() {
        if (leftoversJob?.isActive == true) return
        leftoversJob = lifecycleScope.launch {
            val found = runLogged("count leftovers") { viewModel.findLeftovers() }.getOrNull()
            if (isFinishing || isDestroyed) return@launch
            when {
                found == null ->
                    Toast.makeText(this@SettingsActivity, R.string.leftovers_count_failed, Toast.LENGTH_SHORT).show()
                found.isEmpty ->
                    Toast.makeText(this@SettingsActivity, R.string.leftovers_none, Toast.LENGTH_SHORT).show()
                else -> showLeftovers(found)
            }
        }
    }

    private fun showLeftovers(found: com.hypernova.launcher.data.Leftovers.Found) {
        fun counts(withPlaceholders: Boolean) = listOf(
            R.plurals.leftovers_icons to found.icons.size,
            R.plurals.leftovers_widgets to found.widgetCount,
            R.plurals.leftovers_popups to found.popups.size,
            R.plurals.leftovers_overrides to found.overrides(withPlaceholders).size,
            R.plurals.leftovers_hidden to found.hidden(withPlaceholders).size,
            R.plurals.leftovers_usage to found.usage(withPlaceholders).size
        ).filter { it.second > 0 }
        fun message(withPlaceholders: Boolean) = buildString {
            val counts = counts(withPlaceholders)
            if (counts.isEmpty()) append(getString(R.string.leftovers_only_placeholders))
            counts.forEach { (plural, count) ->
                if (isNotEmpty()) append('\n')
                append(getString(R.string.leftovers_line, resources.getQuantityString(plural, count, count)))
            }
            append("\n\n").append(getString(R.string.leftovers_backup_first))
            if (found.usage(withPlaceholders).isNotEmpty()) {
                append(' ').append(getString(R.string.leftovers_usage_not_in_backup))
            }
        }
        val anyCounted = counts(false).isNotEmpty()
        var withPlaceholders = false
        var dialog: androidx.appcompat.app.AlertDialog? = null
        var cleanButton: android.widget.Button? = null
        // The dialog buttons' colour has no disabled state, so dim by hand.
        fun updateClean() = cleanButton?.run {
            isEnabled = anyCounted || withPlaceholders
            alpha = if (isEnabled) 1f else DISABLED_ALPHA
        }
        val density = resources.displayMetrics.density
        fun dpPx(value: Int) = (value * density).toInt()
        val tick = found.placeholders.size.takeIf { it > 0 }?.let { count ->
            android.widget.LinearLayout(this).apply {
                orientation = android.widget.LinearLayout.VERTICAL
                setPadding(dpPx(TICK_LIST_SIDE_DP), dpPx(TICK_LIST_GAP_DP), dpPx(TICK_LIST_SIDE_DP), dpPx(TICK_LIST_GAP_DP))
                addView(android.widget.CheckBox(this@SettingsActivity).apply {
                    text = resources.getQuantityString(R.plurals.leftovers_placeholders, count, count)
                    minHeight = dpPx(TICK_ROW_MIN_DP)
                    // The box drawable has no inset of its own.
                    setPaddingRelative(dpPx(12), paddingTop, paddingEnd, paddingBottom)
                    setOnCheckedChangeListener { _, checked ->
                        withPlaceholders = checked
                        dialog?.setMessage(message(checked))
                        updateClean()
                    }
                })
            }
        }
        val shown = MaterialAlertDialogBuilder(this)
            .setTitle(R.string.leftovers_clean_up)
            .setMessage(message(false))
            .apply { tick?.let { setView(it) } }
            .setPositiveButton(R.string.leftovers_clean) { _, _ -> cleanUpLeftovers(withPlaceholders) }
            .setNegativeButton(R.string.cancel, null)
            .show()
        dialog = shown
        // Removing is destructive: red.
        cleanButton = shown.getButton(android.content.DialogInterface.BUTTON_POSITIVE).apply {
            setTextColor(getColor(R.color.accentRedText))
        }
        updateClean()
    }

    private fun cleanUpLeftovers(withPlaceholders: Boolean) {
        lifecycleScope.launch {
            // Seen through if the screen is recreated part way.
            val cleaned = kotlinx.coroutines.withContext(kotlinx.coroutines.NonCancellable) {
                runLogged("clean up leftovers") { viewModel.cleanUpLeftovers(withPlaceholders) }.getOrDefault(false)
            }
            if (isFinishing || isDestroyed) return@launch
            Toast.makeText(
                this@SettingsActivity,
                if (cleaned) R.string.leftovers_cleaned else R.string.leftovers_failed,
                Toast.LENGTH_SHORT
            ).show()
            if (currentSection?.title == R.string.data_privacy && !searchActive) measureLocalData()
        }
    }

    // The Clear dialog: what goes and that the layout and settings stay,
    // then the clear, said done or not.
    private fun confirmClear(
        @androidx.annotation.StringRes title: Int,
        @androidx.annotation.StringRes clearMessage: Int,
        clear: suspend () -> Boolean
    ) {
        val message = getString(clearMessage) + "\n\n" + getString(R.string.data_clear_keeps)
        MaterialAlertDialogBuilder(this)
            .setTitle(title)
            .setMessage(message)
            .setPositiveButton(R.string.data_clear) { _, _ ->
                lifecycleScope.launch {
                    // Seen through if the screen is recreated part way, as a
                    // backup's delete is.
                    val cleared = kotlinx.coroutines.withContext(kotlinx.coroutines.NonCancellable) {
                        runLogged("clear data kept on the phone") { clear() }.getOrDefault(false)
                    }
                    if (isFinishing || isDestroyed) return@launch
                    Toast.makeText(
                        this@SettingsActivity,
                        if (cleared) R.string.data_cleared else R.string.data_clear_failed,
                        Toast.LENGTH_SHORT
                    ).show()
                    if (currentSection?.title == R.string.data_privacy && !searchActive) measureLocalData()
                }
            }
            .setNegativeButton(R.string.cancel, null)
            .show()
    }

    private fun confirmResetCustomIcons() {
        val count = viewModel.customIcons()
        if (count.total == 0) {
            Toast.makeText(this, R.string.reset_custom_icons_none_toast, Toast.LENGTH_SHORT).show()
            return
        }
        // A tick per kind that has custom icons, with its count; only the
        // drawer's apps start ticked, so icons given to apps on the home
        // screen and folder, tab, shortcut and contact icons stay unless
        // picked (#168, #211).
        val kinds = CustomIcons.Kind.entries.filter { count.of(it) > 0 }
        val ticked = kinds.filterTo(mutableSetOf()) { it == CustomIcons.Kind.APPS }
        val density = resources.displayMetrics.density
        fun dpPx(value: Int) = (value * density).toInt()
        val column = android.widget.LinearLayout(this).apply {
            orientation = android.widget.LinearLayout.VERTICAL
            setPadding(dpPx(TICK_LIST_SIDE_DP), dpPx(TICK_LIST_GAP_DP), dpPx(TICK_LIST_SIDE_DP), dpPx(TICK_LIST_GAP_DP))
        }
        var resetButton: android.widget.Button? = null
        // The dialog buttons' colour has no disabled state, so dim by hand.
        fun updateReset() = resetButton?.run {
            isEnabled = ticked.isNotEmpty()
            alpha = if (isEnabled) 1f else DISABLED_ALPHA
        }
        kinds.forEach { kind ->
            column.addView(android.widget.CheckBox(this).apply {
                text = resetKindLabel(kind, count.of(kind))
                minHeight = dpPx(TICK_ROW_MIN_DP)
                // The box drawable has no inset of its own.
                setPaddingRelative(dpPx(12), paddingTop, paddingEnd, paddingBottom)
                isChecked = kind in ticked
                setOnCheckedChangeListener { _, checked ->
                    if (checked) ticked.add(kind) else ticked.remove(kind)
                    updateReset()
                }
            })
        }
        val dialog = MaterialAlertDialogBuilder(this)
            .setTitle(R.string.reset_custom_icons)
            .setMessage(R.string.reset_custom_icons_message)
            .setView(column)
            .setPositiveButton(R.string.reset) { _, _ -> viewModel.resetCustomIcons(ticked.toSet()) }
            .setNegativeButton(R.string.cancel, null)
            .show()
        // Reset is destructive: red.
        resetButton = dialog.getButton(android.content.DialogInterface.BUTTON_POSITIVE).apply {
            setTextColor(getColor(R.color.accentRedText))
        }
        updateReset()
        // Room under the buttons, which sit close to the dialog's edge.
        dialog.findViewById<View>(androidx.appcompat.R.id.buttonPanel)?.let {
            it.setPadding(it.paddingLeft, it.paddingTop, it.paddingRight, it.paddingBottom + dpPx(BUTTON_BAR_EXTRA_DP))
        }
    }

    // "Apps • 2", the dot and count faded.
    private fun resetKindLabel(kind: CustomIcons.Kind, count: Int): CharSequence {
        val name = getString(
            when (kind) {
                CustomIcons.Kind.APPS -> R.string.reset_custom_icons_apps
                CustomIcons.Kind.PLACED_APPS -> R.string.reset_custom_icons_placed_apps
                CustomIcons.Kind.FOLDERS -> R.string.reset_custom_icons_folders
                CustomIcons.Kind.SHORTCUTS -> R.string.reset_custom_icons_shortcuts
            }
        )
        return android.text.SpannableStringBuilder(name).apply {
            val start = length
            append(" • $count")
            setSpan(
                android.text.style.ForegroundColorSpan(getColor(R.color.textSecondary)),
                start, length, android.text.Spanned.SPAN_EXCLUSIVE_EXCLUSIVE
            )
        }
    }

    private fun confirmResetHiddenLabels() {
        if (viewModel.hiddenLabels().total == 0) {
            Toast.makeText(this, R.string.reset_hidden_labels_none_toast, Toast.LENGTH_SHORT).show()
            return
        }
        MaterialAlertDialogBuilder(this)
            .setTitle(R.string.reset_hidden_labels)
            .setMessage(R.string.reset_hidden_labels_message)
            .setPositiveButton(R.string.reset) { _, _ -> viewModel.resetHiddenLabels() }
            .setNegativeButton(R.string.cancel, null)
            .show()
    }

    // The Nova-style gesture preset: says what it would change, and only then
    // writes it, so no gesture is replaced unseen.
    private fun confirmNovaGestures() {
        val changes = viewModel.novaGestureChanges()
        if (changes.isEmpty()) {
            Toast.makeText(this, R.string.nova_gestures_already, Toast.LENGTH_SHORT).show()
            return
        }
        fun name(binding: GestureBinding) = binding.label ?: getString(EnumLabels.of(binding.action))
        val lines = changes.joinToString("\n") {
            val what = it.gesture?.let { gesture -> getString(EnumLabels.of(gesture)) }
                ?: getString(R.string.home_button_action)
            getString(R.string.nova_gestures_line, what, name(it.from), name(it.to))
        }
        val note = if (changes.any { it.to.action == GestureAction.RECENTS }) {
            "\n\n" + getString(R.string.nova_gestures_recents_note)
        } else {
            ""
        }
        MaterialAlertDialogBuilder(this)
            .setTitle(R.string.nova_gestures)
            .setMessage(getString(R.string.nova_gestures_message, lines) + note)
            .setPositiveButton(R.string.nova_gestures_apply) { _, _ ->
                viewModel.applyNovaGestures { before -> offerNovaGesturesUndo(before) }
            }
            .setNegativeButton(R.string.cancel, null)
            .show()
    }

    // Undo for the preset, once it is written: the gestures and the Home
    // button go back to exactly what they were. Like the other Undo
    // snackbars it does not outlive the screen (a rotation drops it).
    private fun offerNovaGesturesUndo(before: com.hypernova.launcher.data.LauncherPreferences.GestureSnapshot) {
        if (isFinishing || isDestroyed) return
        com.google.android.material.snackbar.Snackbar
            .make(
                findViewById(android.R.id.content),
                R.string.nova_gestures_applied,
                com.google.android.material.snackbar.Snackbar.LENGTH_LONG
            )
            .setAction(R.string.undo) { viewModel.restoreGestures(before) }
            .apply { binding.settingsTabs.takeIf { it.isVisible }?.let { anchorView = it } }
            .show()
    }

    // A page's Reset this page to defaults (#89): asked first, naming the
    // page, then only that page's options go back, with an Undo that puts
    // them as they were. A page already at its defaults just says so.
    private fun confirmResetPage(title: Int) {
        val page = com.hypernova.launcher.ui.settings.PageDefaults.of(title) ?: return
        val pageName = getString(title)
        val defaults = viewModel.freshSettings()
        if (com.hypernova.launcher.ui.settings.PageDefaults.atDefaults(viewModel.state.value.prefs, page, defaults)) {
            Toast.makeText(this, getString(R.string.reset_page_already, pageName), Toast.LENGTH_SHORT).show()
            return
        }
        MaterialAlertDialogBuilder(this)
            .setTitle(R.string.reset_page_title)
            .setMessage(getString(R.string.reset_page_message, pageName))
            .setPositiveButton(R.string.reset) { _, _ ->
                viewModel.resetPage(page) { before ->
                    viewModel.pageUndo = LauncherViewModel.PageUndo(title, before)
                    offerResetPageUndo()
                }
            }
            .setNegativeButton(R.string.cancel, null)
            .show()
    }

    // As the gesture preset's Undo: the page's options as they were before
    // the reset. A recreate (the Style page's new accent) offers it again;
    // it ends when the snackbar times out, is swiped away or is used.
    private fun offerResetPageUndo() {
        val undo = viewModel.pageUndo ?: return
        val page = com.hypernova.launcher.ui.settings.PageDefaults.of(undo.title) ?: return
        if (isFinishing || isDestroyed) return
        com.google.android.material.snackbar.Snackbar
            .make(
                findViewById(android.R.id.content),
                getString(R.string.reset_page_done, getString(undo.title)),
                com.google.android.material.snackbar.Snackbar.LENGTH_LONG
            )
            .setAction(R.string.undo) { viewModel.restorePage(page, undo.before) }
            .addCallback(object : com.google.android.material.snackbar.Snackbar.Callback() {
                override fun onDismissed(bar: com.google.android.material.snackbar.Snackbar?, event: Int) {
                    // MANUAL is the screen going away, which offers it again.
                    if (event != DISMISS_EVENT_MANUAL && viewModel.pageUndo === undo) viewModel.pageUndo = null
                }
            })
            .apply { binding.settingsTabs.takeIf { it.isVisible }?.let { anchorView = it } }
            .show()
    }

    // A long press on a switch, slider or choice (#91): that one setting
    // back to its default, the page reset's, with an Undo that puts it as it
    // was. One already at its default just says so.
    private fun resetSetting(row: SettingItem) {
        val prefs = viewModel.state.value.prefs
        val defaults = viewModel.freshSettings()
        if (SettingReset.atDefault(row, prefs, defaults)) {
            Toast.makeText(this, R.string.reset_setting_already, Toast.LENGTH_SHORT).show()
            return
        }
        val before = SettingReset.valueOf(row, prefs)
        val reset = {
            SettingReset.reset(row, defaults)
            viewModel.settingUndo = LauncherViewModel.SettingUndo(shownPageTitle(), row.title, before)
            offerResetSettingUndo(row)
        }
        // Require unlock to show hidden apps (#117) turns off only once the
        // screen lock is confirmed: the reset, and its Reset to default
        // with Undo, wait for that, and a cancelled unlock resets nothing.
        if (row.title == R.string.hidden_apps_lock) hiddenGate.reveal(then = reset) else reset()
    }

    // As the page reset's Undo. A recreate (a theme or accent put back)
    // finds the row again on the new screen's page.
    private fun offerResetSettingUndo(shown: SettingItem? = null) {
        val undo = viewModel.settingUndo ?: return
        if (isFinishing || isDestroyed) return
        val row = shown ?: SettingReset.find(sections + styleSection, undo.page, undo.row)
        if (row == null) {
            viewModel.settingUndo = null
            return
        }
        com.google.android.material.snackbar.Snackbar
            .make(
                findViewById(android.R.id.content),
                getString(R.string.reset_setting_done, getString(undo.row)),
                com.google.android.material.snackbar.Snackbar.LENGTH_LONG
            )
            .setAction(R.string.undo) { SettingReset.put(row, undo.before) }
            .addCallback(object : com.google.android.material.snackbar.Snackbar.Callback() {
                override fun onDismissed(bar: com.google.android.material.snackbar.Snackbar?, event: Int) {
                    // MANUAL is the screen going away, which offers it again.
                    if (event != DISMISS_EVENT_MANUAL && viewModel.settingUndo === undo) viewModel.settingUndo = null
                }
            })
            .apply { binding.settingsTabs.takeIf { it.isVisible }?.let { anchorView = it } }
            .show()
    }

    private fun confirmResetToDefaults() {
        MaterialAlertDialogBuilder(this)
            .setTitle(R.string.reset_to_default)
            .setMessage(R.string.reset_to_default_message)
            .setPositiveButton(R.string.reset) { _, _ ->
                lifecycleScope.launch {
                    // Capture the doomed widget ids before the model goes away.
                    // The saved home profiles (#132) stay, and keep theirs.
                    val widgetIds = runLogged("read widget ids before reset") {
                        val held = viewModel.homeProfileWidgetIds()
                        val all = viewModel.persistedWidgetIds()
                        if (held == null || all == null) emptySet() else all - held
                    }.getOrNull().orEmpty()
                    // Seen through across a recreate, widget ids included (B100).
                    kotlinx.coroutines.withContext(kotlinx.coroutines.NonCancellable) {
                        runLogged("reset to defaults") { viewModel.resetToDefaults() }
                    }
                        .onSuccess {
                            // Free the host ids now instead of waiting for the
                            // next launcher create's orphan sweep; the host is
                            // addressed purely by id, so a local instance works.
                            runLogged("delete widget ids") {
                                val host = android.appwidget.AppWidgetHost(
                                    applicationContext, HypernovaWidgetHost.HOST_ID
                                )
                                widgetIds.forEach(host::deleteAppWidgetId)
                            }
                            Toast.makeText(this@SettingsActivity, R.string.reset_done, Toast.LENGTH_SHORT).show()
                        }
                        .onFailure {
                            Toast.makeText(
                                this@SettingsActivity,
                                getString(R.string.reset_failed, it.reason(this@SettingsActivity)),
                                Toast.LENGTH_LONG
                            ).show()
                        }
                }
            }
            .setNegativeButton(R.string.cancel, null)
            .show()
    }

    // ProcessPhoenix-style restart: schedule the launcher's MAIN/HOME intent
    // a beat from now, then hard-exit the process. recreate() only rebuilds
    // one activity; a real restart needs a fresh process.
    // It closes Settings and the home screen at once: asked first.
    private fun confirmRestart() {
        MaterialAlertDialogBuilder(this)
            .setTitle(R.string.restart_launcher_q)
            .setMessage(R.string.restart_launcher_message)
            .setPositiveButton(R.string.restart) { _, _ -> restartLauncher() }
            .setNegativeButton(R.string.cancel, null)
            .show()
    }

    private fun restartLauncher() {
        runLogged("restart launcher") {
            val intent = Intent(this, LauncherActivity::class.java)
                .setAction(Intent.ACTION_MAIN)
                .addCategory(Intent.CATEGORY_HOME)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK)
            val pending = android.app.PendingIntent.getActivity(
                applicationContext,
                0,
                intent,
                android.app.PendingIntent.FLAG_CANCEL_CURRENT or android.app.PendingIntent.FLAG_IMMUTABLE
            )
            getSystemService(android.app.AlarmManager::class.java)?.set(
                android.app.AlarmManager.RTC,
                System.currentTimeMillis() + 100,
                pending
            )
            finishAffinity()
            Runtime.getRuntime().exit(0)
        }
    }

    // Multi-select mirroring the hidden-apps picker. An empty stored set means
    // The Test notification badge. The badge only shows with notification
    // access, so that is asked for first, as switching badges on does.
    private fun postTestBadge() {
        if (!HypernovaNotificationListener.isEnabled(this)) {
            com.hypernova.launcher.ui.PermissionPrompts
                .explainNotificationAccess(this, R.string.notification_access_badges)
            return
        }
        if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.TIRAMISU &&
            checkSelfPermission(android.Manifest.permission.POST_NOTIFICATIONS) !=
            android.content.pm.PackageManager.PERMISSION_GRANTED
        ) {
            requestPostNotifications.launch(android.Manifest.permission.POST_NOTIFICATIONS)
            return
        }
        val posted = com.hypernova.launcher.notification.BadgeTestNotification.post(this)
        // What the listener makes of every app's notifications, once the
        // test has landed: the crash log is all a "only the test badges"
        // report (#344) has to go on.
        if (posted) {
            val app = applicationContext
            window.decorView.postDelayed({
                Diagnostics.note("badge test", HypernovaNotificationListener.report(app))
            }, BADGE_REPORT_DELAY_MS)
        }
        when {
            !posted -> Toast.makeText(this, R.string.badge_test_blocked, Toast.LENGTH_LONG).show()
            // Posted, but nothing will show it.
            !viewModel.state.value.prefs.badges ->
                Toast.makeText(this, R.string.badge_test_badges_off, Toast.LENGTH_LONG).show()
        }
    }

    // "badge everything", so the dialog opens fully checked and re-checking
    // every app normalizes back to empty (keeping new installs badged).
    private fun showBadgedAppsPicker() {
        val apps = viewModel.state.value.apps
        if (apps.isEmpty()) return
        val keys = apps.map { "${it.userSerial}/${it.packageName}/${it.className}" }
        val stored = viewModel.state.value.prefs.badgeApps
        val selected = (if (stored.isEmpty()) keys else stored).toMutableSet()
        showAppChecklist(
            kind = CHECKLIST_BADGED,
            title = getString(R.string.badged_apps),
            apps = apps,
            checked = { "${it.userSerial}/${it.packageName}/${it.className}" in selected },
            onSave = { changes ->
                changes.forEach { (app, isChecked) ->
                    val key = "${app.userSerial}/${app.packageName}/${app.className}"
                    if (isChecked) selected.add(key) else selected.remove(key)
                }
                // An empty list means every app, so unticking them all
                // would badge everything: that is the switch's job (B101).
                if (selected.none { it in keys }) {
                    Toast.makeText(this, R.string.badged_apps_none, Toast.LENGTH_LONG).show()
                    return@showAppChecklist
                }
                viewModel.set(Pref.badgeApps, if (selected.containsAll(keys)) emptySet() else selected.toSet())
            }
        )
    }

    // App drawer > Pause before opening (#123): the apps the drawer shows,
    // ticked for those that pause, each saved on its own drawer entry. Hidden
    // apps aren't listed (the hidden-apps lock may be guarding them); one
    // ticked from its Edit sheet keeps its tick.
    private fun showPausedAppsPicker() {
        val apps = viewModel.visibleApps()
        if (apps.isEmpty()) return
        showAppChecklist(
            kind = CHECKLIST_PAUSED,
            title = getString(R.string.pause_before_opening),
            apps = apps,
            checked = { viewModel.pausesBeforeOpening(it) },
            onSave = { changes ->
                changes.forEach { (app, pause) ->
                    viewModel.setAppOverride(app) { it.copy(pauseBeforeOpening = pause) }
                }
            }
        )
    }

    // Multi-select over the whole chip set; the stored order follows the enum,
    // which is the order the row draws them in.
    private fun showSearchChipsEditor() {
        val all = com.hypernova.launcher.search.SearchChip.entries
        val labels = all.map { getString(EnumLabels.of(it)) }.toTypedArray()
        val selected = com.hypernova.launcher.search.SearchChip
            .decode(viewModel.state.value.prefs.searchChips)
        val checked = BooleanArray(all.size) { all[it] in selected }

        MaterialAlertDialogBuilder(this)
            .setTitle(R.string.search_chips)
            .setMultiChoiceItems(labels, checked) { _, which, isChecked -> checked[which] = isChecked }
            .setPositiveButton(R.string.ok) { _, _ ->
                viewModel.set(
                    Pref.searchChips,
                    com.hypernova.launcher.search.SearchChip.encode(
                        all.filterIndexed { index, _ -> checked[index] }
                    )
                )
            }
            .setNegativeButton(R.string.cancel, null)
            .show()
    }

    // Which of the phone's calendars calendar search looks in, all ticked
    // until one is left out. The calendars are only read, off the main
    // thread; without calendar access it asks for that first. Calendars the
    // settings leave out that aren't on the phone now are listed after the
    // rest, marked so, so the count on the row can always be undone. The
    // unsaved ticks wait out a recreate, as the app checklists' do (B126).
    private fun showSearchCalendarsEditor() {
        if (checkSelfPermission(android.Manifest.permission.READ_CALENDAR) !=
            android.content.pm.PackageManager.PERMISSION_GRANTED
        ) {
            if (viewModel.openChecklist?.kind == CHECKLIST_CALENDARS) {
                viewModel.openChecklist = null
            } else {
                requestSearchCalendarPermission.launch(android.Manifest.permission.READ_CALENDAR)
            }
            return
        }
        lifecycleScope.launch {
            val calendars = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                com.hypernova.launcher.search.CalendarSearchOptions.read(contentResolver)
            }
            if (isFinishing || isDestroyed) return@launch
            val stored = viewModel.state.value.prefs.searchCalendarExcluded
            val entries = com.hypernova.launcher.search.CalendarSearchOptions.checklist(calendars, stored)
            if (entries.isEmpty()) {
                if (viewModel.openChecklist?.kind == CHECKLIST_CALENDARS) viewModel.openChecklist = null
                Toast.makeText(this@SettingsActivity, R.string.search_calendar_calendars_none_found, Toast.LENGTH_LONG)
                    .show()
                return@launch
            }
            val labels = entries.map { entry ->
                val name = if (entry.nth > 1) {
                    getString(R.string.search_calendar_calendar_nth, entry.name, entry.nth)
                } else {
                    entry.name
                }
                val label = if (entry.account.isEmpty() || entry.account == entry.name) {
                    name
                } else {
                    getString(R.string.search_calendar_calendar_label, name, entry.account)
                }
                if (entry.missing) getString(R.string.search_calendar_calendar_missing, label) else label
            }.toTypedArray()
            val keys = entries.map { it.key }
            val ticks = BooleanArray(entries.size) { keys[it] !in stored }
            viewModel.openChecklist?.takeIf { it.kind == CHECKLIST_CALENDARS }?.let { kept ->
                val byKey = kept.keys.indices.associate { kept.keys[it] to kept.ticks[it] }
                keys.forEachIndexed { index, key -> byKey[key]?.let { ticks[index] = it } }
            }
            val open = LauncherViewModel.OpenChecklist(CHECKLIST_CALENDARS, keys, ticks)
            viewModel.openChecklist = open
            val dialog = MaterialAlertDialogBuilder(this@SettingsActivity)
                .setTitle(R.string.search_calendar_calendars)
                .setMultiChoiceItems(labels, ticks) { _, which, isChecked -> ticks[which] = isChecked }
                .setPositiveButton(R.string.ok, null)
                .setNegativeButton(R.string.cancel, null)
                .create()
            // OK is taken over so a refusal leaves the checklist open with
            // its ticks, rather than closing it as a dialog button would.
            dialog.setOnShowListener {
                dialog.getButton(android.content.DialogInterface.BUTTON_POSITIVE).setOnClickListener {
                    // None of the phone's calendars ticked would search
                    // nothing: that is the switch's job.
                    val anyHere = entries.indices.any { !entries[it].missing }
                    if (anyHere && entries.indices.none { !entries[it].missing && ticks[it] }) {
                        Toast.makeText(
                            this@SettingsActivity, R.string.search_calendar_calendars_none_ticked, Toast.LENGTH_LONG
                        ).show()
                        return@setOnClickListener
                    }
                    viewModel.set(
                        Pref.searchCalendarExcluded,
                        com.hypernova.launcher.search.CalendarSearchOptions.excludedAfter(
                            viewModel.state.value.prefs.searchCalendarExcluded,
                            keys,
                            keys.filterIndexed { index, _ -> ticks[index] }.toSet()
                        )
                    )
                    dialog.dismiss()
                }
            }
            // Closed by OK, Cancel or Back, or with the screen for good: the
            // ticks go. Closed by a recreate, they wait for the next screen.
            dialog.setOnDismissListener {
                if (!isChangingConfigurations && viewModel.openChecklist === open) viewModel.openChecklist = null
            }
            dialog.show()
            com.hypernova.launcher.ui.OpenDialogs.track(dialog)
        }
    }

    // The app pickers: search, ticked apps first, and nothing applied until
    // Save, which hands over only the ticks that changed.
    // kind: which checklist, so a recreate can open it again with the ticks
    // it had (B126); the checklist ticks into the array kept for that.
    private fun showAppChecklist(
        kind: String,
        title: CharSequence,
        apps: List<LaunchableApp>,
        checked: (LaunchableApp) -> Boolean,
        onSave: (Map<LaunchableApp, Boolean>) -> Unit
    ): android.app.Dialog? {
        val states = apps.map(checked).toBooleanArray()
        val keys = apps.map(::checklistKey)
        val ticks = states.copyOf()
        viewModel.openChecklist?.takeIf { it.kind == kind }?.let { kept ->
            val byKey = kept.keys.indices.associate { kept.keys[it] to kept.ticks[it] }
            keys.forEachIndexed { index, key -> byKey[key]?.let { ticks[index] = it } }
        }
        val open = LauncherViewModel.OpenChecklist(kind, keys, ticks)
        viewModel.openChecklist = open
        val checklist = com.hypernova.launcher.ui.AppChecklist(
            this, apps, ticks, viewModel.appCatalog()::iconFor, LaunchableApp::label
        )
        val dialog = checklist.show(title) { saved ->
            val changes = apps.indices.filter { saved[it] != states[it] }.associate { apps[it] to saved[it] }
            if (changes.isNotEmpty()) onSave(changes)
        }
        if (dialog == null) {
            viewModel.openChecklist = null
            return null
        }
        // Closed by Save, Cancel or Back, or with the screen for good: the
        // ticks go. Closed by a recreate, they wait for the next screen.
        dialog.setOnDismissListener {
            if (!isChangingConfigurations && viewModel.openChecklist === open) viewModel.openChecklist = null
        }
        return dialog
    }

    private fun checklistKey(app: LaunchableApp) = "${app.userSerial}/${app.packageName}/${app.className}"

    // The checklist a recreate closed, open again over the new screen.
    private fun reopenChecklist() {
        when (viewModel.openChecklist?.kind) {
            // Left in the background meanwhile, a locked list asks again.
            CHECKLIST_HIDDEN -> if (hiddenGate.mayShow()) {
                showHiddenAppsPicker()
            } else {
                viewModel.openChecklist = null
            }
            CHECKLIST_BADGED -> showBadgedAppsPicker()
            CHECKLIST_PAUSED -> showPausedAppsPicker()
            CHECKLIST_GUEST -> showGuestAppsPicker()
            CHECKLIST_CALENDARS -> showSearchCalendarsEditor()
            CHECKLIST_PHOTO_ALBUMS -> showFeedPhotoAlbums()
            CHECKLIST_SECTION_ORDER -> showSearchSectionOrder()
            else -> viewModel.openChecklist = null
        }
    }

    // Search > Result order (#73). The order being edited waits out a
    // recreate as a checklist's ticks do (B126): its one key is the order
    // as it would be stored.
    private fun showSearchSectionOrder() {
        val kept = viewModel.openChecklist?.takeIf { it.kind == CHECKLIST_SECTION_ORDER }?.keys?.firstOrNull()
        val start = com.hypernova.launcher.search.SearchSection.decode(
            kept ?: viewModel.state.value.prefs.searchSectionOrder
        )
        fun keep(order: List<com.hypernova.launcher.search.SearchSection>) {
            viewModel.openChecklist = LauncherViewModel.OpenChecklist(
                CHECKLIST_SECTION_ORDER,
                listOf(com.hypernova.launcher.search.SearchSection.encode(order)),
                BooleanArray(0)
            )
        }
        keep(start)
        val dialog = com.hypernova.launcher.ui.settings.SearchSectionOrderDialog.show(
            this, start, ::keep
        ) { viewModel.set(Pref.searchSectionOrder, it) }
        // Closed by OK, Reset, Cancel or Back, or with the screen for good:
        // the order goes. Closed by a recreate, it waits for the next screen.
        dialog.setOnDismissListener {
            if (!isChangingConfigurations && viewModel.openChecklist?.kind == CHECKLIST_SECTION_ORDER) {
                viewModel.openChecklist = null
            }
        }
    }

    // The Hidden apps list while it is up: closed when the launcher comes
    // back from the background locked (#117).
    private var hiddenAppsPicker: android.app.Dialog? = null

    // App drawer's Require unlock to show hidden apps (#117). On only with
    // a screen lock to ask for; off only once the screen lock is confirmed.
    // A switch left as it was is drawn again as it is.
    private fun setHiddenAppsLock(on: Boolean) {
        val redraw = { binding.root.post { adapter.updatePrefs(viewModel.state.value.prefs) } }
        if (!on) {
            hiddenGate.reveal(denied = { redraw() }) { viewModel.setHiddenAppsLock(false) }
            return
        }
        if (com.hypernova.launcher.ui.HiddenAppsGate.deviceSecure(this)) {
            viewModel.setHiddenAppsLock(true)
            return
        }
        redraw()
        MaterialAlertDialogBuilder(this)
            .setTitle(R.string.hidden_apps_lock_no_screen_lock_title)
            .setMessage(R.string.hidden_apps_lock_no_screen_lock)
            .setPositiveButton(R.string.ok, null)
            .show()
    }

    private fun showHiddenAppsPicker() {
        hiddenAppsPicker = showAppChecklist(
            kind = CHECKLIST_HIDDEN,
            title = getString(R.string.hidden_apps),
            apps = viewModel.state.value.apps,
            checked = { viewModel.isAppHidden(it) },
            onSave = { changes -> changes.forEach { (app, hidden) -> viewModel.setAppHidden(app, hidden) } }
        )
    }

    // The picker shows what a pack looks like rather than only naming
    // it - a pack's name says nothing about its icons. Each row samples a few
    // drawables from the pack itself; the sampling is off the main thread
    // because it opens another app's resources, and the row draws as soon as
    // its own sample lands rather than waiting for every pack.
    // A settings choice opens as a menu under the row you tapped, not as
    // a dialog in the middle of a dimmed screen. Every choice picker on this
    // screen goes through here so they all behave that way. Without a live
    // anchor - a picker reached from inside a dialog, or one whose row has
    // scrolled off - it falls back to the dialog this used to be, because a
    // popup would open behind that dialog's window.
    // How a choice menu opens beyond its options: from a row inside a dialog,
    // and with a colour dot per option.
    private class MenuExtras(val inDialog: Pair<View, Float>? = null, val swatches: List<Int?>? = null)

    private fun showChoice(
        title: CharSequence?,
        labels: List<CharSequence>,
        selected: Int,
        // inDialog: a row inside a dialog, and where it was pressed in the
        // dialog's window (hung off the settings row under the dialog, the
        // menu opened behind it); swatches: a colour dot per option.
        extras: MenuExtras = MenuExtras(),
        onPick: (Int) -> Unit
    ) {
        val inDialog = extras.inDialog
        val anchor = inDialog?.first ?: menuAnchor?.takeIf { it.isAttachedToWindow && it.isShown }
        if (anchor == null) {
            // The title earns its place only here: a menu hanging off a row
            // is already labelled by the row.
            MaterialAlertDialogBuilder(this)
                .setTitle(title)
                .setSingleChoiceItems(
                    labels.map { it.toString() }.toTypedArray(), selected
                ) { dialog, which ->
                    dialog.dismiss()
                    onPick(which)
                }
                .setNegativeButton(R.string.cancel, null)
                .show()
            return
        }
        // An unstyled popup is the theme's surface, the cards' own colour;
        // over the cards it takes the raised one, as dialogs and sheets do.
        val popup = Styles.resolve(this, viewModel.state.value.prefs).of(SurfaceId.POPUP)
        val surface = if (popup.surface == getColor(R.color.surface)) {
            com.hypernova.launcher.ui.theme.ResolvedSurface(
                getColor(R.color.raised), popup.text, popup.accent, popup.cornerRadiiDp, popup.icon
            )
        } else {
            popup
        }
        ChoiceMenu.show(
            anchor = anchor,
            touchX = inDialog?.second ?: menuTouchX,
            surface = surface,
            labels = labels,
            selected = selected,
            animate = Animations.enabled(viewModel.state.value.prefs),
            alignToAnchorEnd = true,
            swatches = extras.swatches,
            onPick = onPick
        )
    }

    // Most pickers hold their options as an Array<String>, and name themselves
    // with a string resource, because that is what the dialog API this
    // replaced took. Both spellings pass straight through rather than being
    // converted at every call site.
    private fun showChoice(
        @androidx.annotation.StringRes title: Int,
        labels: List<CharSequence>,
        selected: Int,
        onPick: (Int) -> Unit
    ) = showChoice(getString(title), labels, selected, onPick = onPick)

    private fun showChoice(
        @androidx.annotation.StringRes title: Int,
        labels: Array<String>,
        selected: Int,
        onPick: (Int) -> Unit
    ) = showChoice(getString(title), labels.toList(), selected, onPick = onPick)

    private fun showChoice(
        title: CharSequence,
        labels: Array<String>,
        selected: Int,
        onPick: (Int) -> Unit
    ) = showChoice(title, labels.toList(), selected, onPick = onPick)

    private fun showIconPackPicker() {
        lifecycleScope.launch {
            val packs = viewModel.availableIconPacks()
            if (packs.isEmpty()) {
                Toast.makeText(this@SettingsActivity, R.string.icon_pack_none_installed, Toast.LENGTH_SHORT).show()
                return@launch
            }
            val packages = listOf("") + packs.map { it.packageName }
            val labels = listOf(getString(R.string.icon_pack_system)) + packs.map { it.label }
            val current = packages.indexOf(viewModel.state.value.prefs.iconPack).coerceAtLeast(0)

            val sheetBinding = SheetIconPackBinding.inflate(layoutInflater)
            val sheet = com.hypernova.launcher.ui.Sheets.open(this@SettingsActivity)
            val list = sheetBinding.packList
            list.layoutManager = LinearLayoutManager(this@SettingsActivity)
            list.addItemDecoration(PackDividers(getColor(R.color.settingsDivider)))
            list.adapter = IconPackChoiceAdapter(packages, labels, current) { chosen ->
                viewModel.set(Pref.iconPack, chosen)
                sheet.dismiss()
            }
            sheet.setContentView(sheetBinding.root)
            sheet.show()
            list.scrollToPosition(current)
        }
    }

    // Hairlines between the pack rows, from the text's 24dp inset to the edge.
    private inner class PackDividers(color: Int) : androidx.recyclerview.widget.RecyclerView.ItemDecoration() {
        private val paint = android.graphics.Paint().apply { this.color = color }
        private val start = dp(PACK_TEXT_START_DP).toFloat()

        override fun onDraw(
            canvas: android.graphics.Canvas,
            parent: androidx.recyclerview.widget.RecyclerView,
            state: androidx.recyclerview.widget.RecyclerView.State
        ) {
            for (i in 0 until parent.childCount) {
                val child = parent.getChildAt(i)
                if (parent.getChildAdapterPosition(child) == 0) continue
                val top = child.top + child.translationY
                // From the start edge: the right one in a right-to-left list.
                if (parent.layoutDirection == View.LAYOUT_DIRECTION_RTL) {
                    canvas.drawRect(child.left.toFloat(), top, child.right - start, top + 1f, paint)
                } else {
                    canvas.drawRect(start, top, child.right.toFloat(), top + 1f, paint)
                }
            }
        }
    }

    // Rows are (package, label) pairs with "" first for the system default.
    private inner class IconPackChoiceAdapter(
        private val packages: List<String>,
        private val labels: List<String>,
        private val selected: Int,
        private val onPick: (String) -> Unit
    ) : androidx.recyclerview.widget.RecyclerView.Adapter<IconPackChoiceAdapter.Holder>() {

        // package -> the drawables sampled for its preview strip, so scrolling
        // back to a row doesn't re-open the pack's resources.
        private val samples = mutableMapOf<String, List<android.graphics.drawable.Drawable>>()

        inner class Holder(val binding: ItemIconPackChoiceBinding) :
            androidx.recyclerview.widget.RecyclerView.ViewHolder(binding.root)

        override fun onCreateViewHolder(parent: android.view.ViewGroup, viewType: Int): Holder =
            Holder(ItemIconPackChoiceBinding.inflate(layoutInflater, parent, false))

        override fun getItemCount(): Int = packages.size

        override fun onBindViewHolder(holder: Holder, position: Int) {
            val packPackage = packages[position]
            holder.binding.packLabel.text = labels[position]
            val chosen = position == selected
            holder.binding.packSelected.visibility = if (chosen) View.VISIBLE else View.INVISIBLE
            holder.binding.root.isSelected = chosen
            // The current pack wears the accent's faint wash.
            holder.binding.root.background = if (chosen) {
                val accent = com.google.android.material.color.MaterialColors.getColor(
                    holder.binding.root, androidx.appcompat.R.attr.colorAccent
                )
                androidx.core.graphics.ColorUtils.setAlphaComponent(accent, PACK_TINT).toDrawable()
            } else {
                null
            }
            holder.binding.root.setOnClickListener { onPick(packPackage) }

            val strip = holder.binding.packPreview
            strip.removeAllViews()
            // The system row has no pack to sample from.
            if (packPackage.isEmpty()) {
                strip.visibility = View.GONE
                return
            }
            samples[packPackage]?.let {
                fillPreview(strip, it)
                return
            }
            strip.visibility = View.GONE
            lifecycleScope.launch {
                val drawables = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Default) {
                    val names = viewModel.packDrawableNames(packPackage)
                    // Spread the sample across the pack instead of taking the
                    // first few: the list is alphabetical, so the front of it
                    // is whatever the pack named with digits and symbols -
                    // never a fair picture of the set.
                    val step = maxOf(1, names.size / PREVIEW_ICONS)
                    names.asSequence()
                        .filterIndexed { index, _ -> index % step == 0 }
                        .mapNotNull { viewModel.appCatalog().packDrawable(packPackage, it) }
                        .take(PREVIEW_ICONS)
                        .toList()
                }
                samples[packPackage] = drawables
                // The row may have been recycled onto another pack by now.
                if (holder.bindingAdapterPosition == position) fillPreview(strip, drawables)
            }
        }

        private fun fillPreview(
            strip: android.widget.LinearLayout,
            drawables: List<android.graphics.drawable.Drawable>
        ) {
            strip.removeAllViews()
            if (drawables.isEmpty()) {
                strip.visibility = View.GONE
                return
            }
            strip.visibility = View.VISIBLE
            val size = dp(PACK_PREVIEW_ICON_DP)
            val gap = (8 * resources.displayMetrics.density).toInt()
            drawables.forEach { drawable ->
                strip.addView(
                    android.widget.ImageView(this@SettingsActivity).apply {
                        setImageDrawable(drawable)
                        importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO
                    },
                    android.widget.LinearLayout.LayoutParams(size, size).apply { marginEnd = gap }
                )
            }
        }
    }

    // Popup menu row configuration: two checkbox groups (Home / Drawer), one
    // per optional row. OK commits both prefs; decode/encode round-trips the
    // "" = defaults convention via the NONE token.
    private fun showPopupRowsDialog() {
        val prefs = viewModel.state.value.prefs
        val homeSelected = com.hypernova.launcher.ui.PopupRows
            .decode(prefs.popupItemsHome, com.hypernova.launcher.ui.PopupRows.homeDefaults)
            .toMutableSet()
        val drawerSelected = com.hypernova.launcher.ui.PopupRows
            .decode(prefs.popupItemsDrawer, com.hypernova.launcher.ui.PopupRows.drawerDefaults)
            .toMutableSet()

        val density = resources.displayMetrics.density
        fun dpPx(value: Int) = (value * density).toInt()
        val column = android.widget.LinearLayout(this).apply {
            orientation = android.widget.LinearLayout.VERTICAL
            setPadding(dpPx(20), dpPx(8), dpPx(20), dpPx(8))
        }

        fun header(titleRes: Int) {
            column.addView(android.widget.TextView(this).apply {
                text = getString(titleRes)
                setTextColor(com.hypernova.launcher.ui.theme.CustomAccent.of(column))
                textSizeOf(R.dimen.text_secondary)
                setPadding(0, dpPx(12), 0, dpPx(4))
            })
        }

        fun checkboxes(
            choices: List<com.hypernova.launcher.ui.PopupExtraRow>,
            selected: MutableSet<com.hypernova.launcher.ui.PopupExtraRow>
        ) {
            choices.forEach { row ->
                column.addView(android.widget.CheckBox(this).apply {
                    text = getString(EnumLabels.of(row))
                    // The box drawable has no inset of its own.
                    setPaddingRelative(dpPx(12), paddingTop, paddingEnd, paddingBottom)
                    isChecked = row in selected
                    setOnCheckedChangeListener { _, checked ->
                        if (checked) selected.add(row) else selected.remove(row)
                    }
                })
            }
        }

        header(R.string.settings_section_home)
        checkboxes(com.hypernova.launcher.ui.PopupRows.homeChoices, homeSelected)
        header(R.string.settings_section_drawer)
        checkboxes(com.hypernova.launcher.ui.PopupRows.drawerChoices, drawerSelected)

        val scroll = android.widget.ScrollView(this).apply { addView(column) }

        MaterialAlertDialogBuilder(this)
            .setTitle(R.string.popup_menu_rows)
            .setView(scroll)
            .setPositiveButton(R.string.ok) { _, _ ->
                viewModel.set(Pref.popupItemsHome, com.hypernova.launcher.ui.PopupRows.encode(homeSelected))
                viewModel.set(Pref.popupItemsDrawer, com.hypernova.launcher.ui.PopupRows.encode(drawerSelected))
            }
            .setNegativeButton(R.string.cancel, null)
            .show()
    }

    companion object {
        private const val DISABLED_ALPHA = 0.38f
        private const val BADGE_REPORT_DELAY_MS = 2000L

        // Lines a tick box up with the dialog message's 24dp text edge.
        private const val TICK_LIST_SIDE_DP = 18
        private const val TICK_LIST_GAP_DP = 8
        private const val TICK_ROW_MIN_DP = 48
        private const val BUTTON_BAR_EXTRA_DP = 12

        // Each root section's icon and the blurb under its title.
        private val ROOT_SECTIONS: Map<Int, Pair<Int, Int>> = mapOf(
            R.string.settings_section_home to (R.drawable.ic_settings_home to R.string.section_home_subtitle),
            R.string.settings_section_dock to (R.drawable.ic_settings_dock to R.string.section_dock_subtitle),
            R.string.settings_section_drawer to (R.drawable.ic_settings_drawer to R.string.section_drawer_subtitle),
            R.string.settings_section_search to (R.drawable.ic_settings_search to R.string.section_search_subtitle),
            R.string.settings_section_feed to (R.drawable.ic_settings_feed to R.string.section_feed_subtitle),
            R.string.settings_section_folders to (R.drawable.ic_settings_folders to R.string.section_folders_subtitle),
            R.string.settings_section_icons to (R.drawable.ic_settings_icons to R.string.section_icons_subtitle),
            R.string.gestures to (R.drawable.ic_settings_gestures to R.string.section_gestures_subtitle),
            R.string.settings_section_backup to (R.drawable.ic_settings_backup to R.string.section_backup_subtitle),
            R.string.data_privacy to (R.drawable.ic_settings_data to R.string.section_data_privacy_subtitle),
            R.string.about to (R.drawable.ic_settings_about to R.string.section_about_subtitle),
            R.string.labs to (R.drawable.ic_settings_labs to R.string.section_labs_subtitle),
            R.string.modes to (R.drawable.ic_settings_modes to R.string.section_modes_subtitle),
            R.string.permissions to (R.drawable.ic_settings_permissions to R.string.section_permissions_subtitle)
        )

        private const val STATE_TAB = "settings_tab"
        private const val STATE_SEARCH_ACTIVE = "settings_search_active"
        private const val STATE_SHORTCUT_TARGET = "settings_shortcut_target"
        private const val STATE_EXPORT_AFTER_PICK = "settings_export_after_pick"
        private const val STATE_ROTATE_AFTER_PICK = "settings_rotate_after_pick"
        private const val STATE_EXPORT_ICONS_AS_SHOWN = "settings_export_icons_as_shown"
        private const val STATE_LABEL_FONT_TARGET = "settings_label_font_target"
        // labelFontTarget for every label rather than one surface's.
        private const val LABEL_FONT_ALL = "ALL"
        private const val HOME_BUTTON_TARGET = "home_button"
        private const val BACK_BUTTON_TARGET = "back_button"
        private const val CHECKLIST_HIDDEN = "hidden_apps"
        private const val CHECKLIST_BADGED = "badged_apps"
        private const val CHECKLIST_PAUSED = "paused_apps"
        private const val CHECKLIST_GUEST = "guest_mode_apps"
        private const val CHECKLIST_CALENDARS = "search_calendars"
        private const val CHECKLIST_PHOTO_ALBUMS = "feed_photo_albums"
        private const val CHECKLIST_SECTION_ORDER = "search_section_order"
        private const val STATE_STYLE_FROM_LIST = "settings_style_from_list"
        private const val STATE_CAME_FROM_DRAWER = "settings_came_from_drawer"
        private const val STATE_CHANGED_LANDING = "settings_changed_landing"
        private const val STATE_CHANGED_GROUP = "settings_changed_group"
        private const val STATE_DRAWER_LANDING = "settings_drawer_landing"

        // Grouped pages' cards on a styled Settings surface: how far toward
        // white they are lifted from it, light or dark.
        private const val OPAQUE = 0xFF000000.toInt()
        private const val HALF = 0.5
        private const val TAB_TEXT_ALPHA = 0xB3
        private const val CARD_LIFT_LIGHT = 0.7f
        private const val CARD_LIFT_DARK = 0.06f
        // The icon pack sheet: its rows' text inset, the preview icons, and
        // the current pack's accent wash.
        private const val PACK_TEXT_START_DP = 24
        private const val PACK_PREVIEW_ICON_DP = 28
        private const val PACK_TINT = 0x1A

        // The icon shape sheet's tiles: their corners, and the current one's
        // accent wash, light or dark.
        private const val SHAPE_TILE_CORNER_DP = 18
        private const val SHAPE_TINT_LIGHT = 0x1F
        private const val SHAPE_TINT_DARK = 0x33

        // The folder icon dialog's live preview, on its 128dp card.
        private const val FOLDER_PREVIEW_DP = 80


        private const val STATE_SECTION = "settings_section"
        private const val STATE_GROUP = "settings_group"
        private const val STATE_OPEN_ACCORDIONS = "settings_open_accordions"
        private const val UI_STATE_PREFS = "settings_ui_state"
        private const val KEY_OPEN_ACCORDIONS = "open_accordions"

        // How many of a pack's drawables the icon pack picker samples per row.
        // Enough to read the pack's style, few enough that the strip fits a
        // narrow phone without scrolling.
        private const val PREVIEW_ICONS = 5

        // Corner radius stepper increment in the custom shape editor.
        private const val RADIUS_STEP = 5

        // A permission refusal quicker than this never showed a dialog.
        private const val NO_DIALOG_MS = 400L
        // Rows the root list shows under its open header on a phone: one of
        // these needs no scroll to come back to.
        private const val ROOT_ROWS_IN_VIEW = 8

        // Deep link from the global search overlay's settings results.
        // The home search bar's "Search bar settings" row opens the bar's
        // own page, not just the Search page that leads to it.
        const val EXTRA_OPEN_SEARCH_BAR = "extra_open_search_bar"
        const val EXTRA_END_PREVIEW = "extra_end_preview"
        private const val PREVIEW_LISTED = 12
        private const val PREVIEW_BOX_INSET_DP = 20
        const val EXTRA_SECTION_TITLE_RES = "extra_section_title_res"
        const val EXTRA_HIGHLIGHT_TITLE_RES = "extra_highlight_title_res"
        private const val SHOW_ROW = "show_row"
        const val EXTRA_DRAWER_GROUP = "extra_drawer_group"

        // Widest the settings content column grows in landscape, as a
        // multiple of the display's short edge - the width it has in
        // portrait, plus enough slack to use some of the extra room.
    }
}
