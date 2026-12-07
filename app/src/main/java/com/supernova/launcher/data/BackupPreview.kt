package com.supernova.launcher.data

import androidx.datastore.preferences.core.mutablePreferencesOf
import com.supernova.launcher.data.imports.UnreadableBackupException
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject

// What one of Supernova's own backup files holds, worked out before it is
// restored, for the dialog that asks (#104): its icons, folders, widgets and
// pages as the restore will bring them, how many settings it carries, when
// it was saved and by which layout version. Values the home screen can't
// hold are named too, as the restore holds them to range: a page count past
// the limit (B132), home items on a page that can't exist, a default page
// off the end, settings outside their sliders.
internal data class BackupPreview(
    // Apps and shortcuts, in folders and the dock too.
    val icons: Int,
    val folders: Int,
    val widgets: Int,
    val pages: Int,
    // The settings in the file that this version knows.
    val settings: Int,
    // 0 for a file that doesn't say.
    val exportedAtEpochMs: Long,
    val layoutVersion: Int,
    // Saved by a newer Supernova: what this one doesn't know is left out.
    val newer: Boolean,
    val adjustments: List<BackupAdjustment>,
    // Exported with Include usage data on (#111).
    val usage: Boolean = false
) {
    // The adjustments a restore of these parts makes (#110): the layout's
    // with the layout, the settings' with the settings, and the grid's with
    // the layout, as the grid goes with it (RestoreParts.prefs).
    fun adjustmentsFor(parts: RestoreParts): List<BackupAdjustment> = adjustments.mapNotNull { adjustment ->
        when (adjustment) {
            is BackupAdjustment.Settings -> {
                val grid = if (parts.layout) adjustment.grid else 0
                val count = grid + if (parts.settings) adjustment.count - adjustment.grid else 0
                if (count > 0) BackupAdjustment.Settings(count, grid) else null
            }
            else -> adjustment.takeIf { parts.layout }
        }
    }

    companion object {
        // As the repository reads a backup, so a file this refuses is one
        // the restore would refuse too.
        private val json = Json {
            ignoreUnknownKeys = true
            encodeDefaults = true
        }

        // Throws UnreadableBackupException for text that is no launcher
        // backup: it is refused before the user is asked about it.
        fun of(raw: String): BackupPreview {
            val payload = try {
                json.decodeFromString(BackupPayload.serializer(), raw)
            } catch (e: IllegalArgumentException) {
                // SerializationException is one: text that isn't JSON, or
                // JSON that isn't a backup.
                throw UnreadableBackupException(com.supernova.launcher.R.string.import_not_a_backup, "not a launcher backup")
            }
            val migrated = ModelMigrations.migrate(payload.model)
            val clamped = ModelBounds.clamped(migrated)
            val items = clamped.items
            return BackupPreview(
                icons = items.count { it.itemType == ItemType.APP || it.itemType == ItemType.SHORTCUT },
                folders = items.count { it.itemType == ItemType.FOLDER },
                widgets = items.count { it.itemType == ItemType.WIDGET },
                pages = clamped.pageCount,
                settings = settingsIn(raw),
                exportedAtEpochMs = payload.exportedAtEpochMs.coerceAtLeast(0L),
                layoutVersion = payload.model.version,
                newer = payload.model.version > CURRENT_MODEL_VERSION,
                adjustments = adjustments(migrated, clamped) + settingAdjustments(payload.prefs),
                usage = payload.usage?.isEmpty == false
            )
        }

        private fun adjustments(before: LauncherModel, after: LauncherModel): List<BackupAdjustment> = buildList {
            if (after.pageCount != before.pageCount) add(BackupAdjustment.Pages(before.pageCount, after.pageCount))
            val dropped = before.items.size - after.items.size
            if (dropped > 0) add(BackupAdjustment.OffPageItems(dropped))
            if (after.defaultPage != before.defaultPage) {
                add(BackupAdjustment.DefaultPage(before.defaultPage, after.defaultPage))
            }
        }

        // The settings the store would hold apart from the file's: those
        // past their range, which the restore writes clamped.
        private fun settingAdjustments(prefs: LauncherPrefs): List<BackupAdjustment> {
            val target = mutablePreferencesOf()
            LauncherPreferences.writeAll(target, prefs)
            val stored = LauncherPreferences.decode(target)
            if (stored == prefs) return emptyList()
            val asFile = json.encodeToJsonElement(LauncherPrefs.serializer(), prefs).jsonObject
            val asStored = json.encodeToJsonElement(LauncherPrefs.serializer(), stored).jsonObject
            val changed = asFile.keys.filter { asFile[it] != asStored[it] }
            val grid = changed.count { it in RestoreParts.GRID_KEYS }
            return if (changed.isNotEmpty()) listOf(BackupAdjustment.Settings(changed.size, grid)) else emptyList()
        }

        // Only those this version has a place for; a file from an older one
        // carries fewer.
        private fun settingsIn(raw: String): Int = runCatching {
            json.parseToJsonElement(raw).jsonObject["prefs"]?.jsonObject?.keys?.count { Pref.forField(it) != null }
        }.getOrNull() ?: 0
    }
}

// One value of a backup held to what the home screen can show.
internal sealed interface BackupAdjustment {
    data class Pages(val from: Int, val to: Int) : BackupAdjustment

    // Home items on a page past the last, which the restore leaves out.
    data class OffPageItems(val count: Int) : BackupAdjustment

    // Pages counted from 0, as stored.
    data class DefaultPage(val from: Int, val to: Int) : BackupAdjustment

    // `grid` of the `count` are the grid sizes, which go with the layout.
    data class Settings(val count: Int, val grid: Int = 0) : BackupAdjustment
}
