package com.hypernova.launcher.ui

import com.hypernova.launcher.R
import com.hypernova.launcher.data.ContainerType
import com.hypernova.launcher.data.DeviceProfile
import com.hypernova.launcher.data.ItemType
import com.hypernova.launcher.data.LaunchableApp
import com.hypernova.launcher.data.LauncherItem
import com.hypernova.launcher.data.LauncherModel
import com.hypernova.launcher.data.LauncherPreferences
import com.hypernova.launcher.data.LauncherPrefs
import com.hypernova.launcher.data.Pref
import com.hypernova.launcher.ui.settings.PageDefaults
import com.hypernova.launcher.ui.theme.StyleConfig
import com.hypernova.launcher.ui.theme.SurfaceId
import com.hypernova.launcher.ui.theme.SurfaceStyle
import java.text.Collator
import java.util.Locale
import kotlin.test.assertNotNull
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

// List-style home (#134): what is stored and read back, data written before
// it, the first favourites, which of them show, the picker's and the
// reorder's changes, the letter strip's jump, and the Home page's reset.
class ListHomeTest {

    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }

    // Kept in the style settings, as LauncherPrefs has no room for another
    // field. Style settings, stores and backups written before it have no
    // such keys, which read as Grid, no icons and no favourites chosen yet.
    @Test
    fun settingsAndBackupsWithoutTheKeysReadAsGrid() {
        val older = """{"surfaces":{"DOCK":{"alpha":0.5}},"pinnedColors":["#112233"],"glanceHeader":true}"""
        val config = StyleConfig.decode(older)
        assertFalse(config.listHome)
        assertFalse(config.listHomeIcons)
        assertNull(config.listHomeApps)
        assertTrue(config.glanceHeader)
        assertEquals(HomeStyle.GRID, ListHome.style(older))
        assertFalse(ListHome.icons(older))
        assertNull(ListHome.favourites(older))
        assertFalse(ListHome.enabled(LauncherPrefs(styleConfig = older)))
        assertFalse(ListHome.enabled(LauncherPrefs()))
        assertFalse(ListHome.enabled(LauncherPrefs(styleConfig = "not json")))

        val backup = json.decodeFromString(LauncherPrefs.serializer(), """{"gridRows":5,"infiniteScroll":true}""")
        assertEquals(HomeStyle.GRID, ListHome.style(backup))
        assertNull(ListHome.favourites(backup.styleConfig))

        val store = LauncherPreferences.decode(
            androidx.datastore.preferences.core.mutablePreferencesOf(Pref.styleConfig.key to older)
        )
        assertFalse(ListHome.enabled(store))
    }

    @Test
    fun theSettingsAreKeptBesideTheStyleSettingsAndInABackup() {
        val older = """{"surfaces":{"DOCK":{"alpha":0.5}},"pinnedColors":["#112233"]}"""
        val stored = ListHome.favouritesInto(
            ListHome.iconsInto(ListHome.styleInto(older, HomeStyle.LIST), true),
            listOf("0/com.maps/com.maps.Main", "", "0/com.mail/com.mail.Main", "0/com.maps/com.maps.Main")
        )
        val config = StyleConfig.decode(stored)
        assertTrue(config.listHome)
        assertTrue(config.listHomeIcons)
        // Blank and doubled keys are dropped.
        assertEquals(listOf("0/com.maps/com.maps.Main", "0/com.mail/com.mail.Main"), config.listHomeApps)
        assertEquals(0.5f, config.styleFor(SurfaceId.DOCK).alpha)
        assertEquals(listOf("#112233"), config.pinnedColors)

        val prefs = LauncherPrefs(styleConfig = stored)
        val back = json.decodeFromString(LauncherPrefs.serializer(), json.encodeToString(LauncherPrefs.serializer(), prefs))
        assertTrue(ListHome.enabled(back))
        assertTrue(ListHome.icons(back))
        assertEquals(config.listHomeApps, ListHome.favourites(back.styleConfig))

        // Back to Grid, the favourites are kept for next time.
        val grid = ListHome.styleInto(stored, HomeStyle.GRID)
        assertEquals(HomeStyle.GRID, ListHome.style(grid))
        assertEquals(config.listHomeApps, ListHome.favourites(grid))
        // Grid with no icons and none chosen writes nothing at all.
        assertEquals("", ListHome.styleInto(ListHome.styleInto("", HomeStyle.LIST), HomeStyle.GRID))
        // An emptied list is kept as empty, not as never chosen.
        assertEquals(emptyList<String>(), ListHome.favourites(ListHome.favouritesInto("", emptyList())))
    }

    // The list stands where the pages stand and changes none of them: no
    // page rebinds for it.
    @Test
    fun theListIsNotPartOfWhatAPageDraws() {
        val styled = StyleConfig().with(SurfaceId.DOCK, SurfaceStyle(alpha = 0.5f)).encode()
        val on = ListHome.favouritesInto(ListHome.iconsInto(ListHome.styleInto(styled, HomeStyle.LIST), true), listOf("0/a/b"))
        assertEquals(StyleConfig.drawnKey(styled), StyleConfig.drawnKey(on))
        assertEquals("", StyleConfig.drawnKey(ListHome.styleInto("", HomeStyle.LIST)))
    }

    private fun app(id: String, page: Int, x: Int, y: Int, pkg: String = "com.$id", container: ContainerType = ContainerType.WORKSPACE) =
        LauncherItem(
            id = id, itemType = ItemType.APP, container = container, page = page, cellX = x, cellY = y,
            packageName = pkg, className = "$pkg.Main"
        )

    @Test
    fun theFirstFavouritesAreTheHomePageAndTheDock() {
        val folder = LauncherItem(id = "f", itemType = ItemType.FOLDER, page = 1, cellX = 0, cellY = 0)
        val items = listOf(
            // The home page is page 1 here; page 0's apps stay out.
            app("other", page = 0, x = 0, y = 0),
            app("second", page = 1, x = 2, y = 0),
            app("third", page = 1, x = 0, y = 1),
            folder,
            app("inB", page = 0, x = 0, y = 0, container = ContainerType.FOLDER).copy(folderId = "f", rank = 1),
            app("inA", page = 0, x = 0, y = 0, container = ContainerType.FOLDER).copy(folderId = "f", rank = 0),
            LauncherItem(id = "w", itemType = ItemType.WIDGET, page = 1, cellX = 0, cellY = 2),
            LauncherItem(
                id = "s", itemType = ItemType.SHORTCUT, page = 1, cellX = 1, cellY = 2,
                packageName = "com.s", className = "com.s.Main", shortcutId = "x"
            ),
            app("waiting", page = 1, x = 3, y = 3).copy(placeholder = true),
            app("dock2", page = 0, x = 0, y = 0, container = ContainerType.DOCK).copy(rank = 1),
            app("dock1", page = 0, x = 0, y = 0, container = ContainerType.DOCK).copy(rank = 0),
            // Placed twice: once on the page, again in the dock.
            app("twice", page = 1, x = 4, y = 4),
            app("twice2", page = 0, x = 0, y = 0, pkg = "com.twice", container = ContainerType.DOCK).copy(rank = 2)
        )
        val model = LauncherModel(items = items, pageCount = 2, defaultPage = 1)
        assertEquals(
            listOf("inA", "inB", "second", "third", "twice", "dock1", "dock2").map { "0/com.$it/com.$it.Main" },
            ListHome.seed(model)
        )
        assertEquals(emptyList<String>(), ListHome.seed(LauncherModel()))
    }

    private val maps = LaunchableApp("com.maps", "com.maps.Main", "Maps")
    private val mail = LaunchableApp("com.mail", "com.mail.Main", "Mail")
    private val workMaps = LaunchableApp("com.maps", "com.maps.Main", "Maps", userSerial = 10L, work = true)
    private val secret = LaunchableApp("com.secret", "com.secret.Main", "Secret", privateSpace = true)

    @Test
    fun theListShowsTheFavouritesInstalledInTheirOrder() {
        assertEquals("0/com.maps/com.maps.Main", ListHome.key(maps))
        assertEquals("10/com.maps/com.maps.Main", ListHome.key(workMaps))
        val keys = listOf(ListHome.key(mail), "0/com.gone/com.gone.Main", ListHome.key(workMaps), ListHome.key(secret), ListHome.key(mail))
        assertEquals(listOf(mail, workMaps), ListHome.shown(listOf(maps, workMaps, mail, secret), keys))
        assertEquals(emptyList<LaunchableApp>(), ListHome.shown(listOf(maps), emptyList()))
    }

    @Test
    fun thePickerAddsOnTheEndAndKeepsWhatItDidNotList() {
        val keys = listOf("a", "away", "b", "c")
        val saved = ListHome.withTicks(keys, listOf("b" to false, "d" to true, "a" to true, "e" to true))
        assertEquals(listOf("a", "away", "c", "d", "e"), saved)
        assertEquals(listOf("d"), ListHome.withTicks(emptyList(), listOf("d" to true, "x" to false)))
    }

    @Test
    fun aReorderKeepsTheAppsAwayInTheirPlaces() {
        val keys = listOf("a", "away", "b", "c")
        assertEquals(listOf("c", "away", "a", "b"), ListHome.reordered(keys, listOf("c", "a", "b")))
        assertEquals(keys, ListHome.reordered(keys, listOf("a", "b", "c")))
        assertEquals(listOf("b", "a", "c"), ListHome.moved(listOf("a", "b", "c"), 1, 0))
        assertEquals(listOf("b", "c", "a"), ListHome.moved(listOf("a", "b", "c"), 0, 2))
        assertEquals(listOf("a", "b"), ListHome.moved(listOf("a", "b"), 0, 5))
    }

    @Test
    fun aLetterOpensTheDrawerAtItsAppsOrTheNextLetter() {
        val collator = Collator.getInstance(Locale.ENGLISH).apply { strength = Collator.PRIMARY }
        val labels = listOf("#", "A", "C", "M", "Z")
        assertEquals(1, ListHome.sectionFor("A", labels, collator = collator))
        assertEquals(2, ListHome.sectionFor("B", labels, collator = collator))
        assertEquals(3, ListHome.sectionFor("M", labels, collator = collator))
        assertEquals(4, ListHome.sectionFor("Q", labels, collator = collator))
        // Past the last letter, the end of the list.
        assertEquals(1, ListHome.sectionFor("B", listOf("#", "A"), collator = collator))
        // Z to A runs the other way.
        val reversed = labels.reversed()
        assertEquals(1, ListHome.sectionFor("M", reversed, descending = true, collator = collator))
        assertEquals(2, ListHome.sectionFor("D", reversed, descending = true, collator = collator))
        assertNull(ListHome.sectionFor("A", emptyList(), collator = collator))
        assertEquals(26, ListHome.LETTERS.size)
    }

    @Test
    fun theHomePagesResetPutsGridBackAndKeepsTheFavourites() {
        val defaults = PageDefaults.fresh(DeviceProfile.PHONE)
        val styled = StyleConfig().with(SurfaceId.DOCK, SurfaceStyle(alpha = 0.5f)).encode()
        val list = ListHome.favouritesInto(ListHome.iconsInto(ListHome.styleInto(styled, HomeStyle.LIST), true), listOf("0/a/b"))
        val on = defaults.copy(styleConfig = list)
        val home = assertNotNull(PageDefaults.of(R.string.settings_section_home))
        val afterReset = PageDefaults.applied(on, home, defaults)
        assertEquals(HomeStyle.GRID, ListHome.style(afterReset))
        assertFalse(ListHome.icons(afterReset))
        assertEquals(listOf("0/a/b"), ListHome.favourites(afterReset.styleConfig))
        assertEquals(on, PageDefaults.applied(afterReset, home, on))
        assertFalse(PageDefaults.atDefaults(on, home, defaults))
    }

    // Edits in a row are each made to the stored favourites as they then
    // are, so a second one never undoes the first; style settings written
    // before the list read as none chosen.
    @Test
    fun anEditIsMadeToTheStoredFavourites() {
        val older = """{"surfaces":{"DOCK":{"alpha":0.5}}}"""
        val first = ListHome.edited(older) { it + listOf("0/a/b", "0/c/d", "0/e/f") }
        assertEquals(listOf("0/a/b", "0/c/d", "0/e/f"), ListHome.favourites(first))
        assertEquals(0.5f, StyleConfig.decode(first).styleFor(SurfaceId.DOCK).alpha)
        val second = ListHome.edited(ListHome.edited(first) { it - "0/a/b" }) { it - "0/c/d" }
        assertEquals(listOf("0/e/f"), ListHome.favourites(second))
        assertEquals(listOf("0/a/b"), ListHome.cleaned(listOf("0/a/b", " ", "0/a/b")))
    }

    // The list's own writes: each builds on the last, the stages before
    // the last are stale, and anything else ends the wait.
    @Test
    fun theListsWritesSkipStagesTheyHavePassed() {
        val writes = ListHome.Writes()
        val stored = listOf("a", "b", "c")
        assertEquals(stored, writes.base(stored))
        assertFalse(writes.stale(stored))

        writes.wrote(stored, listOf("b", "c"))
        assertEquals(listOf("b", "c"), writes.base(stored))
        writes.wrote(stored, listOf("c"))
        assertEquals(listOf("c"), writes.base(stored))
        // Nothing landed yet, then the first write: both stale.
        assertTrue(writes.stale(stored))
        assertTrue(writes.stale(listOf("b", "c")))
        // The last one: the wait is over.
        assertFalse(writes.stale(listOf("c")))
        assertEquals(listOf("x"), writes.base(listOf("x")))

        // Changed from elsewhere meanwhile: shown as it is.
        writes.wrote(listOf("c"), listOf("c", "d"))
        assertFalse(writes.stale(listOf("z")))
        assertEquals(listOf("z"), writes.base(listOf("z")))

        // An edit that changed nothing ends the wait at once.
        writes.wrote(listOf("c"), listOf("c"))
        assertFalse(writes.stale(listOf("c")))

        // The first favourites (none stored yet) are the base of an edit
        // made before they land.
        writes.wrote(null, listOf("s", "t"))
        assertEquals(listOf("s", "t"), writes.base(null))
        assertFalse(writes.stale(listOf("s", "t")))
    }
}
