package com.supernova.launcher.ui

import android.net.Uri
import android.provider.OpenableColumns
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.result.contract.ActivityResultContracts
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.supernova.launcher.R
import com.supernova.launcher.data.BackupAdjustment
import com.supernova.launcher.data.BackupPreview
import com.supernova.launcher.data.RestoreParts
import com.supernova.launcher.data.imports.ImportSummary
import com.supernova.launcher.data.imports.PickedBackup
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

// Backup export and import through the system file picker, for every screen
// that offers them (Settings, the first-run wizard). A field of the activity,
// so both pickers are registered before it starts.
// An import takes Supernova's own backup or another launcher's backup file,
// told apart by what is inside.
//
// Both run to the end even if the screen is recreated meanwhile (a rotation,
// a dark-mode switch while a cloud file downloads): cancelled, an import
// reported itself failed and restored nothing. The file is read and written
// off the main thread: one in a cloud drive downloads as it is opened, and a
// slow network was an ANR.
class BackupTransfer(
    private val activity: ComponentActivity,
    private val viewModel: () -> LauncherViewModel,
    // After a backup has been restored, with the activity still alive.
    private val onImported: () -> Unit = {}
) {
    private val exportLauncher =
        activity.registerForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri ->
            if (uri != null) export(uri)
        }

    private val importLauncher =
        activity.registerForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
            if (uri != null) import(uri)
        }

    // The system's file pickers, guarded: with none to answer, launch threw
    // and took the screen down.
    fun pickExportFile() = openPicker { exportLauncher.launch(exportFileName()) }

    private fun openPicker(launch: () -> Unit) {
        com.supernova.launcher.runLogged("open backup file picker") { launch() }.onFailure {
            android.widget.Toast.makeText(activity, com.supernova.launcher.R.string.launch_failed, android.widget.Toast.LENGTH_SHORT).show()
        }
    }

    // Supernova_v0.2.5_2026-11-20_19-05-42.json: the version that wrote it
    // and a readable local time, where it ended in a raw millisecond count
    // (#296). No colons: some file providers refuse them.
    private fun exportFileName(): String {
        val version = runCatching {
            activity.packageManager.getPackageInfo(activity.packageName, 0).versionName
        }.getOrNull().orEmpty()
        val stamp = java.text.SimpleDateFormat("yyyy-MM-dd_HH-mm-ss", java.util.Locale.ROOT)
            .format(java.util.Date())
        return if (version.isEmpty()) "Supernova_$stamp.json" else "Supernova_${version}_$stamp.json"
    }

    // Any file: another launcher's backup has an extension of its own, which
    // the picker knows no type for.
    fun pickImportFile() = openPicker { importLauncher.launch(arrayOf("*/*")) }

    private fun export(uri: Uri) {
        val app = activity.applicationContext
        activity.lifecycleScope.launch {
            val outcome = withContext(NonCancellable) {
                runCatching {
                    val payload = viewModel().exportBackup()
                    withContext(Dispatchers.IO) {
                        val stream = checkNotNull(app.contentResolver.openOutputStream(uri)) { "can't open the file" }
                        stream.bufferedWriter().use { it.write(payload) }
                    }
                }.onFailure {
                    // The picker made the file before anything was written:
                    // an empty or cut-off one would look like a backup that
                    // can't be restored, so it goes (B28).
                    withContext(Dispatchers.IO) {
                        runCatching { android.provider.DocumentsContract.deleteDocument(app.contentResolver, uri) }
                    }
                }
            }
            outcome.onSuccess {
                Toast.makeText(app, R.string.backup_exported, Toast.LENGTH_SHORT).show()
            }.onFailure {
                Toast.makeText(
                    app, app.getString(R.string.backup_export_failed, it.message ?: "unknown"), Toast.LENGTH_LONG
                ).show()
            }
        }
    }

    // The file is read before anything changes, so an unreadable one fails
    // here; a readable one is confirmed, since it replaces the layout (and,
    // for Supernova's own, every setting).
    private fun import(uri: Uri) {
        val app = activity.applicationContext
        val model = viewModel()
        activity.lifecycleScope.launch {
            // Read, named and kept in one step that a recreate can't cut: the
            // pick then waits in the view model, and whichever screen is
            // alive asks about it (watch).
            val read = withContext(NonCancellable) {
                runCatching { model.readBackupFile(uri) }.onSuccess { picked ->
                    // Asked of the file's provider off the main thread: a
                    // cloud provider can take a while to answer (E8).
                    val name = withContext(Dispatchers.IO) { displayName(app, uri) }
                    model.pendingImport.value = picked to name
                }
            }
            read.onFailure {
                Toast.makeText(
                    app, app.getString(R.string.backup_import_failed, it.message ?: "unknown"), Toast.LENGTH_LONG
                ).show()
            }
        }
    }

    // Called from the owning screen's onCreate. While it is started it asks
    // about a pick waiting for its answer and hears a restore that has
    // finished, whichever screen started them: a recreate (a rotation, a
    // dark-mode switch while a cloud file downloads) dropped the pick, and
    // left the first run on its welcome page after a restore (B27).
    fun watch() {
        val model = viewModel()
        activity.lifecycleScope.launch {
            activity.repeatOnLifecycle(Lifecycle.State.STARTED) {
                launch {
                    model.importDone.collect { done ->
                        if (!done) return@collect
                        model.importDone.value = false
                        onImported()
                    }
                }
                model.pendingImport.collect { pending ->
                    if (pending != null && confirmDialog?.isShowing != true) confirm(pending)
                }
            }
        }
    }

    private var confirmDialog: androidx.appcompat.app.AlertDialog? = null

    private fun confirm(pending: Pair<PickedBackup, String?>) {
        val (picked, name) = pending
        val model = viewModel()
        // Supernova's own backup can bring back its layout, its settings or
        // both (#110); another launcher's brings its home screen alone. The
        // choice is kept with the pick, so a recreate asks again with it.
        var parts = model.pendingImportParts?.takeIf { it.first === pending }?.second ?: RestoreParts.BOTH
        // What the restore of these parts holds to range is named, not all
        // the file's (#104).
        fun message(shown: RestoreParts): String {
            val summary = when (picked) {
                is PickedBackup.Other -> picked.summary?.let(::summaryText)
                is PickedBackup.Own -> picked.preview?.let { previewText(it, shown) }
            }
            val effect = activity.getString(
                if (picked is PickedBackup.Own) RestorePartsChoice.effect(shown) else R.string.import_confirm_other
            )
            return listOfNotNull(name, summary, effect).joinToString("\n\n")
        }
        // Each answer clears only the pick this dialog showed: a second
        // pick read while it was up waits, and is asked about as it closes,
        // rather than being cleared with the first.
        fun answered() {
            model.pendingImport.compareAndSet(pending, null)
            if (model.pendingImportParts?.first === pending) model.pendingImportParts = null
        }
        val builder = MaterialAlertDialogBuilder(activity).setTitle(R.string.restore_backup_q)
        if (picked is PickedBackup.Own) {
            builder.setView(RestorePartsChoice.view(builder.context, parts, ::message) { chosen ->
                parts = chosen
                model.pendingImportParts = pending to chosen
            })
        } else {
            builder.setMessage(message(parts))
        }
        // A dismissal that comes with the screen going is no answer: only
        // Restore, Cancel or a cancel by Back clear the pick.
        confirmDialog = builder
            .setPositiveButton(R.string.restore) { _, _ ->
                answered()
                restore(picked, parts)
            }
            .setNegativeButton(R.string.cancel) { _, _ -> answered() }
            .setOnCancelListener { answered() }
            .setOnDismissListener {
                confirmDialog = null
                val next = viewModel().pendingImport.value
                if (next != null && next !== pending &&
                    activity.lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED)
                ) {
                    confirm(next)
                }
            }
            .showTracked()
    }

    // What another launcher's backup brings over, and the apps in it that
    // are not on this phone: the first few by name, then how many more.
    // Their icons stay greyed (#103); their widgets are left out.
    private fun summaryText(summary: ImportSummary): String {
        val res = activity.resources
        val counts = res.getString(
            R.string.import_summary_counts,
            res.getQuantityString(R.plurals.import_summary_icons, summary.icons, summary.icons),
            res.getQuantityString(R.plurals.import_summary_folders, summary.folders, summary.folders),
            res.getQuantityString(R.plurals.widget_count, summary.widgets, summary.widgets),
            res.getQuantityString(R.plurals.import_summary_pages, summary.pages, summary.pages)
        )
        fun missingText(plural: Int, missing: List<String>): String? {
            if (missing.isEmpty()) return null
            val shown = missing.take(MISSING_NAMES).joinToString(", ")
            val more = missing.size - MISSING_NAMES
            val names = if (more > 0) {
                res.getQuantityString(R.plurals.import_summary_more, more, shown, more)
            } else {
                shown
            }
            return res.getQuantityString(plural, missing.size, missing.size, names)
        }
        val notes = listOfNotNull(
            missingText(R.plurals.import_summary_missing, summary.missingApps),
            missingText(R.plurals.import_summary_missing_widgets, summary.missingWidgetApps)
        )
        return (listOf(counts) + notes).joinToString("\n\n")
    }

    // What Supernova's own backup holds (#104): its icons, folders, widgets
    // and pages, its settings, when it was saved, and what of it the
    // restore holds to range.
    private fun previewText(preview: BackupPreview, parts: RestoreParts): String {
        val res = activity.resources
        val counts = res.getString(
            R.string.import_summary_counts,
            res.getQuantityString(R.plurals.import_summary_icons, preview.icons, preview.icons),
            res.getQuantityString(R.plurals.import_summary_folders, preview.folders, preview.folders),
            res.getQuantityString(R.plurals.widget_count, preview.widgets, preview.widgets),
            res.getQuantityString(R.plurals.import_summary_pages, preview.pages, preview.pages)
        )
        val settings = res.getQuantityString(R.plurals.backup_preview_settings, preview.settings, preview.settings) +
            if (preview.usage) " " + res.getString(R.string.backup_preview_usage) else ""
        val saved = if (preview.exportedAtEpochMs > 0) {
            res.getString(
                R.string.backup_preview_saved,
                java.text.DateFormat.getDateTimeInstance().format(java.util.Date(preview.exportedAtEpochMs)),
                preview.layoutVersion
            )
        } else {
            res.getString(R.string.backup_preview_version, preview.layoutVersion)
        }
        val newer = if (preview.newer) res.getString(R.string.backup_preview_newer) else null
        val adjusted = preview.adjustmentsFor(parts).takeIf { it.isNotEmpty() }?.let { list ->
            (listOf(res.getString(R.string.backup_preview_adjusted)) + list.map(::adjustmentText)).joinToString("\n")
        }
        return listOfNotNull("$counts $settings", saved, newer, adjusted).joinToString("\n\n")
    }

    private fun adjustmentText(adjustment: BackupAdjustment): String {
        val res = activity.resources
        return when (adjustment) {
            is BackupAdjustment.Pages -> res.getString(R.string.backup_adjusted_pages, adjustment.from, adjustment.to)
            is BackupAdjustment.OffPageItems ->
                res.getQuantityString(R.plurals.backup_adjusted_off_page, adjustment.count, adjustment.count)
            // Shown counted from 1, as the page indicator reads.
            is BackupAdjustment.DefaultPage ->
                res.getString(R.string.backup_adjusted_default_page, adjustment.from + 1L, adjustment.to + 1L)
            is BackupAdjustment.Settings ->
                res.getQuantityString(R.plurals.backup_adjusted_settings, adjustment.count, adjustment.count)
        }
    }

    private fun displayName(app: android.content.Context, uri: Uri): String? = runCatching {
        app.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c ->
            if (c.moveToFirst()) c.getString(0) else null
        }
    }.getOrNull()?.takeIf { it.isNotBlank() }

    private fun restore(picked: PickedBackup, parts: RestoreParts) {
        val app = activity.applicationContext
        val model = viewModel()
        activity.lifecycleScope.launch {
            val outcome = withContext(NonCancellable) {
                runCatching {
                    model.importPicked(picked, parts)
                }
            }
            outcome.onSuccess { result ->
                Toast.makeText(app, result.summary(app.resources), Toast.LENGTH_LONG).show()
                // Heard by the screen alive now, this one or the one a
                // recreate put in its place (watch).
                model.importDone.value = true
            }.onFailure {
                Toast.makeText(
                    app, app.getString(R.string.backup_import_failed, it.message ?: "unknown"), Toast.LENGTH_LONG
                ).show()
            }
        }
    }

    private companion object {
        // Missing apps named in the confirm dialog before "and n more".
        const val MISSING_NAMES = 3
    }
}
