package com.supernova.launcher.data

import com.supernova.launcher.data.imports.UnreadableBackupException
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

// Before one of Supernova's own backups is restored, the dialog shows what
// it holds and which of its values the restore holds to range (#104, B132).
class BackupPreviewTest {

    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
    }

    private val max = LauncherRepository.MAX_PAGES

    private fun item(
        id: String,
        type: ItemType = ItemType.APP,
        page: Int = 0,
        container: ContainerType = ContainerType.WORKSPACE
    ) = LauncherItem(id = id, itemType = type, container = container, page = page, packageName = "com.$id")

    private fun backup(model: LauncherModel, prefs: LauncherPrefs = LauncherPrefs()) =
        json.encodeToString(BackupPayload(exportedAtEpochMs = 1_000, model = model, prefs = prefs))

    @Test
    fun `a sound backup is counted with nothing adjusted`() {
        val model = LauncherModel(
            version = CURRENT_MODEL_VERSION,
            pageCount = 2,
            items = listOf(
                item("a"),
                item("b", page = 1),
                item("s", ItemType.SHORTCUT, container = ContainerType.DOCK),
                item("f", ItemType.FOLDER),
                item("in", container = ContainerType.FOLDER),
                item("w", ItemType.WIDGET, page = 1)
            )
        )
        val preview = BackupPreview.of(backup(model))
        assertEquals(4, preview.icons)
        assertEquals(1, preview.folders)
        assertEquals(1, preview.widgets)
        assertEquals(2, preview.pages)
        assertEquals(Pref.all.size, preview.settings)
        assertEquals(1_000L, preview.exportedAtEpochMs)
        assertEquals(CURRENT_MODEL_VERSION, preview.layoutVersion)
        assertFalse(preview.newer)
        assertEquals(emptyList<BackupAdjustment>(), preview.adjustments)
    }

    @Test
    fun `an enormous page count, far-off items and default page are listed as held to range`() {
        val model = LauncherModel(
            version = CURRENT_MODEL_VERSION,
            pageCount = 2_000_000,
            defaultPage = 1_999_999,
            items = listOf(item("a"), item("far", page = 900), item("farther", page = 2_000_000))
        )
        val preview = BackupPreview.of(backup(model))
        assertEquals(max, preview.pages)
        assertEquals(1, preview.icons)
        assertEquals(
            listOf(
                BackupAdjustment.Pages(2_000_000, max),
                BackupAdjustment.OffPageItems(2),
                BackupAdjustment.DefaultPage(1_999_999, max - 1)
            ),
            preview.adjustments
        )
    }

    @Test
    fun `settings past their range are counted`() {
        val prefs = LauncherPrefs(gridRows = 500, iconScale = 9f)
        val preview = BackupPreview.of(backup(LauncherModel(version = CURRENT_MODEL_VERSION), prefs))
        assertEquals(listOf(BackupAdjustment.Settings(2, grid = 1)), preview.adjustments)
    }

    @Test
    fun `each restore choice names only the adjustments it makes`() {
        val model = LauncherModel(
            version = CURRENT_MODEL_VERSION,
            pageCount = 2_000_000,
            items = listOf(item("a"), item("far", page = 2_000_000))
        )
        val prefs = LauncherPrefs(gridRows = 500, iconScale = 9f, dockCount = 500)
        val preview = BackupPreview.of(backup(model, prefs))
        val layout = listOf(BackupAdjustment.Pages(2_000_000, max), BackupAdjustment.OffPageItems(1))
        assertEquals(layout + BackupAdjustment.Settings(3, grid = 2), preview.adjustmentsFor(RestoreParts.BOTH))
        // The grid goes with the layout; the other settings stay.
        assertEquals(layout + BackupAdjustment.Settings(2, grid = 2), preview.adjustmentsFor(RestoreParts.LAYOUT))
        // The home screen stays, on its own grid.
        assertEquals(listOf(BackupAdjustment.Settings(1)), preview.adjustmentsFor(RestoreParts.SETTINGS))
    }

    @Test
    fun `settings only names nothing for a backup whose grid alone is out of range`() {
        val prefs = LauncherPrefs(gridRows = 500)
        val preview = BackupPreview.of(backup(LauncherModel(version = CURRENT_MODEL_VERSION), prefs))
        assertEquals(emptyList<BackupAdjustment>(), preview.adjustmentsFor(RestoreParts.SETTINGS))
        assertEquals(listOf(BackupAdjustment.Settings(1, grid = 1)), preview.adjustmentsFor(RestoreParts.LAYOUT))
    }

    @Test
    fun `an older backup without the newer keys still reads`() {
        val raw = """{"exportedAtEpochMs":1000,"model":{"version":1,"items":[]},"prefs":{"gridRows":4,"noSuchSetting":1}}"""
        val preview = BackupPreview.of(raw)
        assertEquals(1, preview.pages)
        assertEquals(1, preview.settings)
        assertEquals(1, preview.layoutVersion)
        assertEquals(emptyList<BackupAdjustment>(), preview.adjustments)
    }

    @Test
    fun `a backup from a newer version says so`() {
        val raw = backup(LauncherModel(version = CURRENT_MODEL_VERSION + 1))
        assertTrue(BackupPreview.of(raw).newer)
    }

    @Test(expected = UnreadableBackupException::class)
    fun `text that is no backup is refused`() {
        BackupPreview.of("""{"hello":"world"}""")
    }

    @Test(expected = UnreadableBackupException::class)
    fun `text that is not JSON is refused`() {
        BackupPreview.of("not a backup at all")
    }
}
