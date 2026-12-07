package com.hypernova.launcher.data

import android.appwidget.AppWidgetManager
import android.content.Context
import androidx.datastore.core.CorruptionException
import com.hypernova.launcher.Diagnostics
import com.hypernova.launcher.runLogged
import com.hypernova.launcher.widget.HypernovaWidgetHost
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

// A settings store that can't be read (a write cut short, a bad disk) used to
// throw on every read, so the launcher crashed on every start. The store is
// replaced with an empty one instead: its file is kept beside it for a report,
// and the newest automatic backup is restored before anything draws.
object StoreRecovery {
    @Volatile
    private var filesDir: File? = null

    @Volatile
    var corrupted = false
        private set

    // From the application's onCreate, before the store is first read.
    fun install(context: Context) {
        filesDir = context.filesDir
    }

    // DataStore's corruption handler: the unreadable file is about to be
    // replaced.
    fun onCorrupt(failure: CorruptionException) {
        corrupted = true
        Diagnostics.caught("read settings store", failure)
        runLogged("keep unreadable settings store") {
            val dir = File(filesDir ?: return@runLogged, "datastore")
            File(dir, "hypernova_store.preferences_pb")
                .copyTo(File(dir, "hypernova_store.unreadable"), overwrite = true)
        }
    }

    // After a corrupt store was replaced: the newest readable automatic
    // backup back in (layout and settings), and the first-run wizard kept
    // away. True when a backup was restored. The store stays marked
    // corrupted until one is, so a later call tries again.
    suspend fun recover(
        context: Context,
        repository: LauncherRepository,
        preferences: LauncherPreferences,
        catalog: AppCatalog
    ): Boolean {
        if (!corrupted) return false
        val restored = withContext(Dispatchers.IO) {
            restoreLatest(repository.autoBackups()) { backup ->
                restoreSnapshot(context, repository, preferences, catalog, backup)
            }
        } ?: return false
        corrupted = false
        runLogged("finish restoring settings after an unreadable store") {
            preferences.markOnboardingComplete()
            Diagnostics.note("settings store unreadable", "Restored ${restored.name}")
        }
        return true
    }

    // Newest first, on to an older one when a snapshot can't be read (a
    // write cut short, say): only trying the newest left the launcher empty
    // with good backups beside it (B25). The one restored, or null.
    internal suspend fun restoreLatest(backups: List<File>, restore: suspend (File) -> Unit): File? =
        backups.firstOrNull { backup ->
            runLogged("restore settings after an unreadable store") { restore(backup) }.isSuccess
        }

    // One automatic backup back in, layout and settings, with no snapshot
    // of what it replaces taken first: here and in safe mode (#104) that is
    // a store or a layout that can't be relied on. Widgets still bound to
    // this host keep their ids. On the caller's thread.
    suspend fun restoreSnapshot(
        context: Context,
        repository: LauncherRepository,
        preferences: LauncherPreferences,
        catalog: AppCatalog,
        backup: File
    ): LauncherRepository.ImportResult {
        val manager = AppWidgetManager.getInstance(context)
        val bound = runCatching { HypernovaWidgetHost(context, HypernovaWidgetHost.HOST_ID).appWidgetIds.toSet() }
            .getOrDefault(emptySet())
        return repository.importBackup(
            backup.readText(),
            preferences.snapshot(), catalog::isInstalled,
            widgetBound = { id, provider ->
                id in bound && manager.getAppWidgetInfo(id)?.provider?.flattenToString() == provider
            },
            snapshotFirst = false
        )
    }
}
