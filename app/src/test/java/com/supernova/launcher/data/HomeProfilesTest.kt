package com.supernova.launcher.data

import com.supernova.launcher.feed.FeedCard
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

// Home profiles (#132): named home layouts kept beside the layout, carried
// by backups, and switched with the layout on show saved back first.
class HomeProfilesTest {

    @get:Rule
    val folder = TemporaryFolder()

    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
    }

    private fun app(id: String, page: Int = 0) =
        LauncherItem(id = id, itemType = ItemType.APP, page = page, packageName = "com.$id", className = "com.$id.Main")

    private fun widget(id: String, appWidgetId: Int, waiting: List<Int> = emptyList()) = LauncherItem(
        id = id,
        itemType = ItemType.WIDGET,
        appWidgetId = appWidgetId,
        widgetProvider = "com.w/.Provider",
        stackWidgets = waiting.map { StackedWidget(appWidgetId = it, widgetProvider = "com.w/.Provider") }
    )

    private fun layout(vararg items: LauncherItem, pages: Int = 1) =
        LauncherModel(version = CURRENT_MODEL_VERSION, items = items.toList(), pageCount = pages)

    private fun payload(profiles: List<HomeProfile>? = null, active: String? = null) = BackupPayload(
        exportedAtEpochMs = 1_000,
        model = LauncherModel(version = CURRENT_MODEL_VERSION),
        prefs = LauncherPrefs(),
        homeProfiles = profiles,
        activeHomeProfile = active
    )

    @Test
    fun `a backup from before profiles decodes with none`() {
        val raw = """
            {"version":1,"exportedAtEpochMs":1,
             "model":{"version":5,"items":[],"pageCount":1,"defaultPage":0},
             "prefs":{"gridRows":5}}
        """.trimIndent()
        val decoded = json.decodeFromString<BackupPayload>(raw)
        assertNull(decoded.homeProfiles)
        assertNull(decoded.activeHomeProfile)
        assertEquals(5, decoded.prefs.gridRows)
    }

    @Test
    fun `a backup without profiles writes no profile keys`() {
        val raw = json.encodeToString(payload())
        val keys = json.parseToJsonElement(raw).jsonObject.keys
        assertFalse("homeProfiles" in keys)
        assertFalse("activeHomeProfile" in keys)
        assertEquals(payload(), json.decodeFromString<BackupPayload>(raw))
    }

    @Test
    fun `a backup with profiles round-trips them`() {
        val profiles = listOf(HomeProfile("w", "Work", layout(app("a"), widget("x", 7)), 5L))
        val written = payload(profiles, "w")
        val read = json.decodeFromString<BackupPayload>(json.encodeToString(written))
        assertEquals(written, read)
        assertFalse(sameSnapshot(written, payload()))
        assertTrue(sameSnapshot(written, read.copy(exportedAtEpochMs = 9)))
    }

    @Test
    fun `a profile or list with fields missing decodes to their defaults`() {
        val list = json.decodeFromString<HomeProfileList>("""{"profiles":[{"id":"w","name":"Work"}]}""")
        assertFalse(list.switched)
        val profile = list.profiles.single()
        assertEquals(emptyList<LauncherItem>(), profile.layout.items)
        assertEquals(1, profile.layout.pageCount)
        assertEquals(0L, profile.savedAtEpochMs)
    }

    @Test
    fun `save, rename, update and delete change only their profile`() {
        val current = layout(app("a"), pages = 2).copy(feedCards = listOf(FeedCard(id = "c")))
        var list = HomeProfiles.added(HomeProfileList(), "w", "Work", current, 1L)
        list = HomeProfiles.added(list, "h", "Weekend", layout(app("b")), 2L)
        // Only the pages, dock and folders are kept: no feed cards.
        assertEquals(layout(app("a"), pages = 2), list.profiles[0].layout)

        list = HomeProfiles.renamed(list, "h", "Home")
        assertEquals(listOf("Work", "Home"), list.profiles.map { it.name })

        list = HomeProfiles.updated(list, "w", layout(app("z")), 3L)
        assertEquals(listOf(app("z")), list.profiles[0].layout.items)
        assertEquals(3L, list.profiles[0].savedAtEpochMs)
        assertEquals(listOf(app("b")), list.profiles[1].layout.items)

        list = HomeProfiles.removed(list, "w")
        assertEquals(listOf("h"), list.profiles.map { it.id })
        assertNull(HomeProfiles.activeIn(list, "w"))
        assertEquals("h", HomeProfiles.activeIn(list, "h"))
    }

    @Test
    fun `a switch saves the layout on show back and shows the target's`() {
        val list = HomeProfileList(
            profiles = listOf(
                HomeProfile("w", "Work", layout(app("a"))),
                HomeProfile("h", "Weekend", layout(app("b", page = 1), pages = 3).copy(defaultPage = 1))
            )
        )
        val overrides = mapOf("0/com.a/com.a.Main" to AppOverride(customLabel = "A"))
        val current = layout(app("a"), app("new")).copy(
            feedCards = listOf(FeedCard(id = "c")), appOverrides = overrides
        )

        val (saved, shown) = HomeProfiles.switched(list, "w", current, "h", 9L)!!

        assertTrue(saved.switched)
        assertEquals(listOf(app("a"), app("new")), saved.profiles[0].layout.items)
        assertEquals(9L, saved.profiles[0].savedAtEpochMs)
        assertEquals(listOf(app("b", page = 1)), shown.items)
        assertEquals(3, shown.pageCount)
        assertEquals(1, shown.defaultPage)
        // Settings-like parts of the layout document stay.
        assertEquals(listOf(FeedCard(id = "c")), shown.feedCards)
        assertEquals(overrides, shown.appOverrides)
    }

    @Test
    fun `a switch from a layout no profile holds saves nothing back`() {
        val list = HomeProfileList(profiles = listOf(HomeProfile("w", "Work", layout(app("a")))))
        val (saved, shown) = HomeProfiles.switched(list, null, layout(app("x")), "w", 9L)!!
        assertEquals(list.profiles, saved.profiles)
        assertEquals(listOf(app("a")), shown.items)
        assertNull(HomeProfiles.switched(list, null, layout(), "gone", 9L))
    }

    @Test
    fun `the next profile goes round, and none with nothing else to go to`() {
        val one = HomeProfileList(profiles = listOf(HomeProfile("a", "A")))
        val three = HomeProfileList(profiles = listOf(HomeProfile("a", "A"), HomeProfile("b", "B"), HomeProfile("c", "C")))
        assertNull(HomeProfiles.next(HomeProfileList(), null))
        assertNull(HomeProfiles.next(one, "a"))
        assertEquals("a", HomeProfiles.next(one, null)?.id)
        assertEquals("b", HomeProfiles.next(three, "a")?.id)
        assertEquals("a", HomeProfiles.next(three, "c")?.id)
        assertEquals("a", HomeProfiles.next(three, "deleted")?.id)
    }

    @Test
    fun `the switch action won't leave a layout no profile holds`() {
        val two = HomeProfileList(profiles = listOf(HomeProfile("a", "A"), HomeProfile("b", "B")))
        assertEquals(HomeProfiles.ActionTarget.None, HomeProfiles.actionTarget(HomeProfileList(), null))
        assertEquals(HomeProfiles.ActionTarget.Unsaved, HomeProfiles.actionTarget(two, null))
        assertEquals(HomeProfiles.ActionTarget.Unsaved, HomeProfiles.actionTarget(two, "deleted"))
        assertEquals(HomeProfiles.ActionTarget.To(two.profiles[1]), HomeProfiles.actionTarget(two, "a"))
        assertEquals(HomeProfiles.ActionTarget.To(two.profiles[0]), HomeProfiles.actionTarget(two, "b"))
        val one = HomeProfileList(profiles = listOf(HomeProfile("a", "A")))
        assertEquals(HomeProfiles.ActionTarget.None, HomeProfiles.actionTarget(one, "a"))
    }

    @Test
    fun `every widget a profile holds is kept, stacked ones too`() {
        val profiles = listOf(
            HomeProfile("w", "Work", layout(widget("x", 7, waiting = listOf(8, 9)), app("a"))),
            HomeProfile("h", "Home", layout(widget("y", 11)))
        )
        assertEquals(setOf(7, 8, 9, 11), HomeProfiles.widgetIds(profiles))
    }

    @Test
    fun `a name is trimmed, held to a length, and never blank`() {
        assertEquals("Work", HomeProfiles.cleanName("  Work "))
        assertNull(HomeProfiles.cleanName("   "))
        assertEquals(HomeProfiles.NAME_MAX, HomeProfiles.cleanName("x".repeat(100))!!.length)
    }

    @Test
    fun `the store reads none before its file exists, then what was written`() {
        val store = HomeProfileStore(folder.root)
        assertEquals(HomeProfileList(), store.read())
        val first = HomeProfileList(profiles = listOf(HomeProfile("w", "Work", layout(app("a")))))
        store.write(first)
        assertEquals(first, store.read())
        val second = first.copy(switched = true)
        store.write(second)
        assertEquals(second, store.read())
    }

    @Test
    fun `an unreadable file reads as null and stays`() {
        val file = folder.root.resolve(HomeProfileStore.FILE)
        file.writeText("not json")
        assertNull(HomeProfileStore(folder.root).read())
        assertEquals("not json", file.readText())
    }
}
