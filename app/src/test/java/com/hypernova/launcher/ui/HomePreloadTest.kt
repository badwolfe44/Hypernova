package com.hypernova.launcher.ui

import com.hypernova.launcher.R
import com.hypernova.launcher.data.ContainerType
import com.hypernova.launcher.data.DeviceProfile
import com.hypernova.launcher.data.ItemType
import com.hypernova.launcher.data.LauncherItem
import com.hypernova.launcher.data.LauncherModel
import com.hypernova.launcher.data.LauncherPreferences
import com.hypernova.launcher.data.LauncherPrefs
import com.hypernova.launcher.data.Pref
import com.hypernova.launcher.ui.settings.PageDefaults
import com.hypernova.launcher.ui.theme.StyleConfig
import com.hypernova.launcher.ui.theme.SurfaceId
import com.hypernova.launcher.ui.theme.SurfaceStyle
import kotlin.test.assertNotNull
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

// Load all home pages at start (#115): what is stored, what reads back, the
// order the pages are made ready in, what of them is warmed, the memory
// cap and the Home page's reset.
class HomePreloadTest {

    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }

    // Kept in the style settings, as LauncherPrefs has no room for another
    // field. Style settings, stores and backups written before it have no
    // such key, which reads as off: today's behaviour.
    @Test
    fun settingsAndBackupsWithoutTheKeyReadAsOff() {
        val older = """{"surfaces":{"DOCK":{"alpha":0.5}},"pinnedColors":["#112233"],""" +
            """"nightLocation":"1,2","followSystemAnimations":true}"""
        val config = StyleConfig.decode(older)
        assertFalse(config.loadAllPages)
        assertTrue(config.followSystemAnimations)
        assertEquals(0.5f, config.styleFor(SurfaceId.DOCK).alpha)
        assertFalse(HomePreload.enabled(LauncherPrefs(styleConfig = older)))
        assertFalse(HomePreload.enabled(LauncherPrefs()))
        assertFalse(HomePreload.enabled(LauncherPrefs(styleConfig = "not json")))

        val backup = json.decodeFromString(LauncherPrefs.serializer(), """{"gridRows":5,"infiniteScroll":true}""")
        assertFalse(HomePreload.enabled(backup))

        val store = LauncherPreferences.decode(
            androidx.datastore.preferences.core.mutablePreferencesOf(Pref.styleConfig.key to older)
        )
        assertFalse(HomePreload.enabled(store))
    }

    @Test
    fun theSwitchIsKeptBesideTheStyleSettingsAndInABackup() {
        val older = """{"surfaces":{"DOCK":{"alpha":0.5}},"pinnedColors":["#112233"]}"""
        val stored = HomePreload.into(older, true)
        val config = StyleConfig.decode(stored)
        assertTrue(config.loadAllPages)
        assertEquals(0.5f, config.styleFor(SurfaceId.DOCK).alpha)
        assertEquals(listOf("#112233"), config.pinnedColors)
        assertEquals(StyleConfig.decode(older), StyleConfig.decode(HomePreload.into(stored, false)))

        // The switch alone is still written; turned off again, nothing is.
        val alone = HomePreload.into("", true)
        assertTrue(HomePreload.enabled(LauncherPrefs(styleConfig = alone)))
        assertEquals("", HomePreload.into(alone, false))

        val prefs = LauncherPrefs(styleConfig = stored)
        val back = json.decodeFromString(LauncherPrefs.serializer(), json.encodeToString(LauncherPrefs.serializer(), prefs))
        assertTrue(HomePreload.enabled(back))
    }

    // The switch draws nothing, so turning it rebinds no home page.
    @Test
    fun theSwitchIsNotPartOfWhatIsDrawn() {
        val styled = StyleConfig().with(SurfaceId.DOCK, SurfaceStyle(alpha = 0.5f)).encode()
        assertEquals(StyleConfig.drawnKey(styled), StyleConfig.drawnKey(HomePreload.into(styled, true)))
        assertEquals("", StyleConfig.drawnKey(HomePreload.into("", true)))
    }

    @Test
    fun pagesGoOutwardFromTheDefaultPage() {
        assertEquals(listOf(2, 3, 1, 4, 0), HomePreload.pageOrder(2, 5, looping = false))
        assertEquals(listOf(0, 1, 2, 3), HomePreload.pageOrder(0, 4, looping = false))
        assertEquals(listOf(3, 2, 1, 0), HomePreload.pageOrder(3, 4, looping = false))
        // Looping: the last page is one swipe left of the first.
        assertEquals(listOf(0, 1, 4, 2, 3), HomePreload.pageOrder(0, 5, looping = true))
        assertEquals(listOf(0, 1, 3, 2), HomePreload.pageOrder(0, 4, looping = true))
        assertEquals(listOf(0), HomePreload.pageOrder(0, 1, looping = true))
        assertEquals(emptyList<Int>(), HomePreload.pageOrder(0, 0, looping = false))
        // A default page past the last (a hand-edited backup) starts at the last.
        assertEquals(listOf(1, 0), HomePreload.pageOrder(7, 2, looping = false))
    }

    @Test
    fun everyPagesIconsAndItsFoldersMembersInPageOrder() {
        val model = LauncherModel(
            pageCount = 3,
            defaultPage = 1,
            items = listOf(
                app("far", page = 0),
                app("front", page = 1, cellX = 1),
                app("frontFirst", page = 1, cellX = 0),
                app("next", page = 2),
                LauncherItem(id = "folder", itemType = ItemType.FOLDER, page = 2, cellY = 1),
                app("member", container = ContainerType.FOLDER, folderId = "folder"),
                LauncherItem(id = "inner", itemType = ItemType.FOLDER, container = ContainerType.FOLDER, folderId = "folder"),
                app("nested", container = ContainerType.FOLDER, folderId = "inner"),
                app("docked", container = ContainerType.DOCK),
                app("gone", page = 2).copy(placeholder = true),
                LauncherItem(id = "widget", itemType = ItemType.WIDGET, page = 0, appWidgetId = 4),
                app("shortcut", page = 0).copy(itemType = ItemType.SHORTCUT, shortcutId = "s"),
                LauncherItem(id = "noApp", itemType = ItemType.SHORTCUT, page = 0)
            )
        )
        assertEquals(
            listOf("frontFirst", "front", "next", "member", "nested", "far", "shortcut"),
            HomePreload.items(model, looping = false).map { it.id }
        )
        // Every shortcut's own picture, an action's with no app included,
        // up to the cap.
        assertEquals(listOf("shortcut", "noApp"), HomePreload.shortcuts(model, looping = false, max = 5).map { it.id })
        assertEquals(listOf("shortcut"), HomePreload.shortcuts(model, looping = false, max = 1).map { it.id })
        assertEquals(emptyList<String>(), HomePreload.shortcuts(model, looping = false, max = 0).map { it.id })
    }

    // A folder's preview draws its shortcut members' own pictures as a
    // placed shortcut's: they are made ready too, nested ones as well, page
    // by page.
    @Test
    fun shortcutsInAPagesFoldersAreMadeReadyToo() {
        val model = LauncherModel(
            pageCount = 2,
            defaultPage = 0,
            items = listOf(
                LauncherItem(id = "folder", itemType = ItemType.FOLDER, page = 1),
                app("inFolder", container = ContainerType.FOLDER, folderId = "folder")
                    .copy(itemType = ItemType.SHORTCUT, shortcutId = "a"),
                LauncherItem(id = "inner", itemType = ItemType.FOLDER, container = ContainerType.FOLDER, folderId = "folder"),
                LauncherItem(id = "nestedAction", itemType = ItemType.SHORTCUT, container = ContainerType.FOLDER, folderId = "inner"),
                app("memberApp", container = ContainerType.FOLDER, folderId = "folder"),
                app("placed", page = 0).copy(itemType = ItemType.SHORTCUT, shortcutId = "b"),
                app("docked", container = ContainerType.DOCK).copy(itemType = ItemType.SHORTCUT, shortcutId = "c")
            )
        )
        assertEquals(
            listOf("placed", "inFolder", "nestedAction"),
            HomePreload.shortcuts(model, looping = false, max = 5).map { it.id }
        )
        assertEquals(listOf("placed", "inFolder"), HomePreload.shortcuts(model, looping = false, max = 2).map { it.id })
    }

    // What the warm itself renders stops at three quarters of the cache.
    @Test
    fun theWarmLeavesAQuarterOfTheCache() {
        assertTrue(HomePreload.hasRoom(0, 8192))
        assertTrue(HomePreload.hasRoom(6143, 8192))
        assertFalse(HomePreload.hasRoom(6144, 8192))
        assertFalse(HomePreload.hasRoom(9000, 8192))
    }

    // A cache the drawer's warm has filled stops nothing: icons already
    // there pass at once, and the icons still to render (a Large one, one
    // with its own edit) render until what the warm has added reaches the cap.
    @Test
    fun cachedIconsPassAndOnlyTheWarmsOwnRendersCountTowardTheCap() {
        val items = (1..6).map { app("a$it") }
        val cached = setOf("a1", "a2", "a4")
        val rendered = mutableListOf<String>()
        val done = HomePreload.warm(items, maxKb = 400, cached = { it.id in cached }) {
            rendered += it.id
            200
        }
        // 300 KB is the cap: a3 brings the warm to 200, a5 to 400, and a6
        // finds no room left.
        assertEquals(listOf("a3", "a5"), rendered)
        assertEquals(5, done)

        // All cached: everything passes, nothing renders.
        assertEquals(6, HomePreload.warm(items, maxKb = 400, cached = { true }) { error("rendered ${it.id}") })
        // A render that fails adds nothing, so the next still gets its turn.
        val tried = mutableListOf<String>()
        assertEquals(6, HomePreload.warm(items, maxKb = 400, cached = { false }) { tried += it.id; null })
        assertEquals(items.map { it.id }, tried)
    }

    // The switch is on the Home screen page: its reset turns it off, keeping
    // the rest of the style settings, its Undo brings it back, and the Style
    // tab's reset leaves it.
    @Test
    fun theHomePagesResetTurnsItOffAndItsUndoBringsItBack() {
        val defaults = PageDefaults.fresh(DeviceProfile.PHONE)
        val styled = StyleConfig(pinnedColors = listOf("#112233"), nightLocation = "1,2")
            .with(SurfaceId.DOCK, SurfaceStyle(alpha = 0.5f)).encode()
        val loading = defaults.copy(styleConfig = HomePreload.into(styled, true))

        val home = assertNotNull(PageDefaults.of(R.string.settings_section_home))
        val afterReset = PageDefaults.applied(loading, home, defaults)
        assertFalse(HomePreload.enabled(afterReset))
        assertEquals(StyleConfig.decode(styled), StyleConfig.decode(afterReset.styleConfig))
        assertEquals(loading, PageDefaults.applied(afterReset, home, loading))
        assertTrue(PageDefaults.atDefaults(defaults, home, defaults))
        assertFalse(PageDefaults.atDefaults(loading, home, defaults))

        val style = assertNotNull(PageDefaults.of(R.string.style_tab))
        assertTrue(HomePreload.enabled(PageDefaults.applied(loading, style, defaults)))
    }

    private fun app(
        id: String,
        page: Int = 0,
        cellX: Int = 0,
        container: ContainerType = ContainerType.WORKSPACE,
        folderId: String? = null
    ) = LauncherItem(
        id = id, itemType = ItemType.APP, container = container, page = page, cellX = cellX,
        packageName = "pkg.$id", className = "pkg.$id.Main", folderId = folderId
    )
}
