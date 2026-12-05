package com.supernova.launcher.data

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.DocumentsContract
import androidx.core.net.toUri
import androidx.datastore.preferences.core.edit
import com.supernova.launcher.runLogged
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

// Runs Settings > Backup > Scheduled export (ScheduledExport). Nothing wakes
// the phone for it: no alarm, no job, no permission. The launcher asks
// whether one is owed each time it comes to the front (runIfDue), which on
// a phone in use is many times a day; one that was off for a week simply
// exports at its next return.
//
// The folder is reached only through the grant the system's folder picker
// gave, kept with takePersistableUriPermission. A folder deleted, or a grant
// taken back (clearing the app's data, the provider app removed), shows as
// "folder no longer available" under the row until another is picked.
class ScheduledExporter(
    private val context: Context,
    private val repository: LauncherRepository,
    private val preferences: LauncherPreferences
) {
    // The app's own scope: an export runs to the end when the screen that
    // asked for it goes.
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val running = Mutex()

    val flow: Flow<ScheduledExport> = context.supernovaStore.data.map(ScheduledExport::read)
        .distinctUntilChanged()
        .onEach { latest = it }

    // The state as last read, for the settings rows, which read synchronously.
    @Volatile
    var latest: ScheduledExport = ScheduledExport()
        private set

    // From the launcher's onResume: an export if one is owed, else nothing.
    fun runIfDue() {
        scope.launch {
            val state = flow.first()
            if (state.isDue(System.currentTimeMillis())) export(state)
        }
    }

    // Settings' Export now: whatever the schedule says.
    fun runNow() {
        scope.launch {
            val state = flow.first()
            if (state.folder.isNotEmpty()) export(state)
        }
    }

    // One at a time: a second ask while one runs (two quick returns to the
    // home screen) finds the first's result and has nothing left to do.
    private suspend fun export(state: ScheduledExport) {
        if (!running.tryLock()) return
        try {
            val now = System.currentTimeMillis()
            // A folder gone is said under the row, not noted in the crash
            // log: it would be again at every hourly retry.
            val failure = try {
                // With the usage history when Include usage data is on (#111).
                val payload = repository.exportBackup(preferences.snapshot(), preferences.usageForExport())
                write(state.folder.toUri(), payload, state.keep, now)
                null
            } catch (cancelled: kotlinx.coroutines.CancellationException) {
                throw cancelled
            } catch (gone: FolderGone) {
                gone
            } catch (other: Exception) {
                com.supernova.launcher.Diagnostics.caught("scheduled backup export", other)
                other
            }
            val outcome = when (failure) {
                null -> ExportOutcome.OK
                is FolderGone -> ExportOutcome.FOLDER_GONE
                else -> ExportOutcome.FAILED
            }
            val message = failure?.takeIf { outcome == ExportOutcome.FAILED }
                ?.let { it.message ?: it.javaClass.simpleName }.orEmpty()
            context.supernovaStore.edit {
                // A folder changed while this one was being written keeps
                // its fresh start.
                if (it[ScheduledExport.Keys.folder] == state.folder) {
                    ScheduledExport.writeOutcome(it, now, outcome, message)
                }
            }
        } finally {
            running.unlock()
        }
    }

    private class FolderGone(cause: Throwable? = null) : Exception("folder no longer available", cause)

    private fun write(tree: Uri, payload: String, keep: Int, now: Long) {
        val resolver = context.contentResolver
        val granted = resolver.persistedUriPermissions.any { it.uri == tree && it.isWritePermission }
        if (!granted) throw FolderGone()
        val dir = runCatching {
            DocumentsContract.buildDocumentUriUsingTree(tree, DocumentsContract.getTreeDocumentId(tree))
        }.getOrElse { throw FolderGone(it) }
        // A folder deleted or moved away fails here, with whatever the
        // provider throws for it.
        val doc = try {
            DocumentsContract.createDocument(resolver, dir, MIME, ScheduledExport.fileName(now))
        } catch (failure: Exception) {
            throw FolderGone(failure)
        } ?: throw FolderGone()
        try {
            val stream = checkNotNull(resolver.openOutputStream(doc, "wt")) { "can't open the file" }
            stream.bufferedWriter().use { it.write(payload) }
        } catch (failure: Exception) {
            // An empty or cut-off file would look like a backup that can't
            // be restored (as Export's, B28).
            runCatching { DocumentsContract.deleteDocument(resolver, doc) }
            throw failure
        }
        // The count is kept after the new file is safe; failing to tidy up
        // is no failed export.
        runLogged("trim scheduled backups") {
            val written = DocumentsContract.getDocumentId(doc)
            ScheduledExport.toRemove(list(tree), keep, written).forEach { file ->
                DocumentsContract.deleteDocument(resolver, DocumentsContract.buildDocumentUriUsingTree(tree, file.id))
            }
        }
    }

    private fun list(tree: Uri): List<ExportedFile> {
        val children = DocumentsContract.buildChildDocumentsUriUsingTree(tree, DocumentsContract.getTreeDocumentId(tree))
        val columns = arrayOf(DocumentsContract.Document.COLUMN_DOCUMENT_ID, DocumentsContract.Document.COLUMN_DISPLAY_NAME)
        return context.contentResolver.query(children, columns, null, null, null)?.use { cursor ->
            buildList {
                while (cursor.moveToNext()) {
                    val id = cursor.getString(0) ?: continue
                    val name = cursor.getString(1) ?: continue
                    add(ExportedFile(name, id))
                }
            }
        }.orEmpty()
    }

    // The folder the picker gave: its grant kept across restarts, the one
    // for the folder it replaces let go, and its name for the row. Off the
    // main thread: the grants are calls to the system, and the name is asked
    // of the folder's provider, which for a sync app's folder can be slow or
    // offline (as the backup import's name, E8).
    suspend fun setFolder(tree: Uri) = withContext(Dispatchers.IO) {
        val resolver = context.contentResolver
        val flags = Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION
        resolver.takePersistableUriPermission(tree, flags)
        val name = runLogged("name the export folder") { folderName(tree) }.getOrNull().orEmpty()
        val values = context.supernovaStore.data.first()
        val previous = ScheduledExport.read(values).folder
        context.supernovaStore.edit { ScheduledExport.writeFolder(it, tree.toString(), name) }
        // Kept while Rotate wallpaper (#126) reads pictures from it too.
        if (previous.isNotEmpty() && previous != tree.toString() && previous != WallpaperRotation.read(values).folder) {
            runLogged("release the old export folder") { resolver.releasePersistableUriPermission(previous.toUri(), flags) }
        }
    }

    suspend fun setFrequency(value: ExportFrequency) {
        context.supernovaStore.edit { ScheduledExport.writeFrequency(it, value) }
    }

    suspend fun setKeep(value: Int) {
        context.supernovaStore.edit { ScheduledExport.writeKeep(it, value) }
    }

    private fun folderName(tree: Uri): String? {
        val doc = DocumentsContract.buildDocumentUriUsingTree(tree, DocumentsContract.getTreeDocumentId(tree))
        return context.contentResolver.query(
            doc, arrayOf(DocumentsContract.Document.COLUMN_DISPLAY_NAME), null, null, null
        )?.use { if (it.moveToFirst()) it.getString(0) else null }?.takeIf { it.isNotBlank() }
    }

    private companion object {
        const val MIME = "application/json"
    }
}
