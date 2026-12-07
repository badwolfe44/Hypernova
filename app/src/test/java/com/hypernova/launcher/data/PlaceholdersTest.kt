package com.hypernova.launcher.data

import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

// #103 and B131: an item whose app is not installed waits for it, greyed,
// instead of going, and comes alive when the app is installed.
class PlaceholdersTest {

    @get:Rule
    val temp = TemporaryFolder()

    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
    }

    private fun app(id: String, pkg: String, serial: Long = 0L, folderId: String? = null, waiting: Boolean = false) =
        LauncherItem(
            id = id,
            itemType = ItemType.APP,
            container = if (folderId != null) ContainerType.FOLDER else ContainerType.WORKSPACE,
            packageName = pkg,
            className = "$pkg.Main",
            userSerial = serial,
            folderId = folderId,
            placeholder = waiting
        )

    private fun folder(id: String, cellX: Int = 0) =
        LauncherItem(id = id, itemType = ItemType.FOLDER, label = id, cellX = cellX)

    @Test
    fun anItemSavedBeforeTheFlagDecodesAsNoPlaceholder() {
        val raw = """{"version":$CURRENT_MODEL_VERSION,"items":[""" +
            """{"id":"a","itemType":"APP","packageName":"com.a","className":"com.a.Main"}]}"""
        val model = json.decodeFromString<LauncherModel>(raw)
        assertFalse(model.items.single().placeholder)
    }

    @Test
    fun theFlagSurvivesARoundTrip() {
        val model = LauncherModel(items = listOf(app("a", "com.a", waiting = true)))
        val back = json.decodeFromString<LauncherModel>(json.encodeToString(LauncherModel.serializer(), model))
        assertTrue(back.items.single().placeholder)
    }

    @Test
    fun onlyItemsOfAMissingAppAreMarked() {
        val items = listOf(
            app("a", "com.a"),
            app("b", "com.b"),
            LauncherItem(
                id = "s", itemType = ItemType.SHORTCUT, packageName = "com.b", shortcutId = "compose"
            ),
            // A launcher action and a widget wait for no app.
            LauncherItem(id = "act", itemType = ItemType.SHORTCUT, intentUri = "hypernova://action/x"),
            LauncherItem(id = "w", itemType = ItemType.WIDGET, widgetProvider = "com.b/.Widget"),
            folder("f")
        )
        val asked = mutableListOf<String>()
        val marked = Placeholders.marked(items) { pkg, _ -> asked += pkg; pkg == "com.b" }
        assertEquals(setOf("b", "s"), marked.filter { it.placeholder }.map { it.id }.toSet())
        // Each app is asked about once.
        assertEquals(listOf("com.a", "com.b"), asked)
    }

    @Test
    fun theSameAppInAnotherProfileIsItsOwn() {
        val items = listOf(app("personal", "com.a", serial = 0L), app("work", "com.a", serial = 10L))
        val marked = Placeholders.marked(items) { _, serial -> serial == 10L }
        assertEquals(listOf("work"), marked.filter { it.placeholder }.map { it.id })
    }

    @Test
    fun aPlaceholderComesAliveWhenItsAppIsInstalled() {
        val items = listOf(app("a", "com.a", waiting = true), app("b", "com.b", waiting = true))
        val revived = Placeholders.revived(items) { pkg, _ -> pkg == "com.a" }
        assertEquals(listOf(false, true), revived.map { it.placeholder })
    }

    @Test
    fun anImportSettlesBothWays() {
        // The backup's own placeholder whose app is here comes alive; its
        // app that is not here waits.
        val items = listOf(app("here", "com.here", waiting = true), app("gone", "com.gone"))
        val settled = Placeholders.settled(items) { pkg, _ -> pkg == "com.here" }
        assertEquals(listOf(false, true), settled.map { it.placeholder })
        assertEquals(1, Placeholders.count(settled))
    }

    @Test
    fun removingMissingAppsLeavesAFolderToItsLastApp() {
        val model = LauncherModel(
            items = listOf(
                folder("f", cellX = 2),
                app("kept", "com.kept", folderId = "f"),
                app("waiting", "com.waiting", folderId = "f", waiting = true),
                app("alone", "com.alone", waiting = true),
                app("other", "com.other")
            )
        )
        val after = Placeholders.removed(model)
        assertEquals(setOf("kept", "other"), after.items.map { it.id }.toSet())
        val kept = after.items.single { it.id == "kept" }
        // The last app takes the folder's place.
        assertEquals(ContainerType.WORKSPACE, kept.container)
        assertEquals(2, kept.cellX)
    }

    @Test
    fun removingMissingAppsTakesAFolderOfNothingElse() {
        val model = LauncherModel(
            items = listOf(
                folder("f"),
                app("x", "com.x", folderId = "f", waiting = true),
                app("y", "com.y", folderId = "f", waiting = true)
            )
        )
        assertTrue(Placeholders.removed(model).items.isEmpty())
    }

    @Test
    fun withNoPlaceholdersNothingChanges() {
        val model = LauncherModel(items = listOf(app("a", "com.a")))
        assertTrue(Placeholders.removed(model) === model)
    }

    @Test
    fun aLayoutWithNoMarkAndNoAppListCameWithARestore() {
        val dir = temp.newFolder()
        val mark = RestoreMark(dir)
        assertTrue(mark.restored())
        mark.settle()
        assertFalse(RestoreMark(dir).restored())
    }

    @Test
    fun anUpdateFromBeforeTheMarkIsNoRestore() {
        val dir = temp.newFolder()
        File(dir, AppListCache.FILE).writeText("[]")
        assertFalse(RestoreMark(dir).restored())
    }
}
