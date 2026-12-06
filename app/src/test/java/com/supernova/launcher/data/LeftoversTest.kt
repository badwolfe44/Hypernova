package com.supernova.launcher.data

import androidx.datastore.preferences.core.mutablePreferencesOf
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

// #108: Clean up leftovers counts what is kept for apps or profiles that are
// gone, and removes it; placeholder icons (#103) and what is kept for their
// apps go only when asked for.
class LeftoversTest {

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

    private fun widget(id: String, provider: String) =
        LauncherItem(id = id, itemType = ItemType.WIDGET, appWidgetId = 7, widgetProvider = provider)

    private fun folder(id: String) = LauncherItem(id = id, itemType = ItemType.FOLDER, label = id, cellX = 3)

    // com.gone is uninstalled, and so is every app of the removed profile 11.
    private val gone = { pkg: String, serial: Long -> pkg == "com.gone" || serial == 11L }

    private fun find(
        model: LauncherModel,
        hidden: Set<String> = emptySet(),
        usage: Set<String> = emptySet(),
        deadWidget: (LauncherItem) -> Boolean = { false }
    ) = Leftovers.find(model, hidden, usage, gone, deadWidget)

    @Test
    fun `icons of an app or a profile that is gone are counted, and placeholders apart`() {
        val model = LauncherModel(
            items = listOf(
                app("a", "com.here"),
                app("b", "com.gone"),
                app("c", "com.here", serial = 11L),
                app("d", "com.gone", waiting = true),
                LauncherItem(id = "action", itemType = ItemType.SHORTCUT, intentUri = "supernova://action/drawer")
            )
        )
        val found = find(model)
        assertEquals(setOf("b", "c"), found.icons)
        assertEquals(setOf("d"), found.placeholders)
        assertEquals(setOf("0/com.gone"), found.waitingApps)
    }

    @Test
    fun `entries of apps that are gone are counted, and a key in another shape never is`() {
        val model = LauncherModel(
            appOverrides = mapOf(
                "0/com.gone/com.gone.Main" to AppOverride(customLabel = "Old"),
                "0/com.here/com.here.Main" to AppOverride(customLabel = "Kept")
            )
        )
        val found = find(
            model,
            hidden = setOf("11/com.work/com.work.Main", "0/com.here/com.here.Main", "com.gone/com.gone.Main"),
            usage = setOf("0/com.gone/com.gone.Main", "0/com.here/com.here.Main")
        )
        assertEquals(setOf("0/com.gone/com.gone.Main"), found.overrides)
        assertEquals(setOf("11/com.work/com.work.Main"), found.hidden)
        assertEquals(setOf("0/com.gone/com.gone.Main"), found.usage)
        assertEquals(3, found.total)
        assertNull(Leftovers.appOf("com.gone/com.gone.Main"))
        assertNull(Leftovers.appOf("x/com.gone/com.gone.Main"))
    }

    @Test
    fun `what is kept for a placeholder's app stays unless the placeholders go too`() {
        val key = "0/com.gone/com.gone.Main"
        val model = LauncherModel(
            items = listOf(app("p", "com.gone", waiting = true)),
            appOverrides = mapOf(key to AppOverride(hideLabel = true))
        )
        val found = find(model, hidden = setOf(key), usage = setOf(key))
        assertEquals(0, found.total)
        assertFalse(found.isEmpty)
        assertTrue(found.overrides(false).isEmpty())
        assertEquals(setOf(key), found.hidden(true))

        val kept = Leftovers.removed(model, found, withPlaceholders = false)
        assertEquals(model, kept)
        val cleared = Leftovers.removed(model, found, withPlaceholders = true)
        assertTrue(cleared.items.isEmpty())
        assertTrue(cleared.appOverrides.isEmpty())
    }

    @Test
    fun `dead widgets are counted, live ones stay`() {
        val model = LauncherModel(
            items = listOf(widget("w1", "com.gone/.Clock"), widget("w2", "com.here/.Clock"))
        )
        val found = find(model) { it.widgetProvider == "com.gone/.Clock" }
        assertEquals(setOf("w1"), found.widgets)
        val next = Leftovers.removed(model, found, withPlaceholders = false)
        assertEquals(listOf("w2"), next.items.map { it.id })
    }

    @Test
    fun `a stack showing a dead widget loses only that one, and the live ones stay`() {
        // #130: A shows and is dead; B and C wait and are live.
        val stack = widget("s", "com.app/.A").copy(
            appWidgetId = 1,
            stackWidgets = listOf(
                StackedWidget(appWidgetId = 2, widgetProvider = "com.app/.B"),
                StackedWidget(appWidgetId = 3, widgetProvider = "com.app/.C")
            )
        )
        val model = LauncherModel(items = listOf(stack))
        val found = find(model) { it.widgetProvider == "com.app/.A" }
        assertTrue(found.widgets.isEmpty())
        assertEquals(setOf(WidgetStacks.shownMember(stack)), found.stackWidgets["s"])
        assertEquals(1, found.widgetCount)
        assertEquals(1, found.total)

        val next = Leftovers.removed(model, found, withPlaceholders = false)
        val kept = next.items.single()
        assertEquals("s", kept.id)
        assertEquals(listOf(2, 3), WidgetStacks.ids(kept))
        assertEquals(2, kept.appWidgetId)
    }

    @Test
    fun `a dead widget waiting in a stack is counted and taken out`() {
        val stack = widget("s", "com.app/.A").copy(
            stackWidgets = listOf(StackedWidget(appWidgetId = 2, widgetProvider = "com.gone/.B"))
        )
        val model = LauncherModel(items = listOf(stack))
        val found = find(model) { it.widgetProvider == "com.gone/.B" }
        assertEquals(1, found.widgetCount)

        val kept = Leftovers.removed(model, found, withPlaceholders = false).items.single()
        assertFalse(WidgetStacks.isStack(kept))
        assertEquals("com.app/.A", kept.widgetProvider)
        assertEquals(7, kept.appWidgetId)
    }

    @Test
    fun `a stack whose widgets are all dead goes whole`() {
        val stack = widget("s", "com.gone/.A").copy(
            stackWidgets = listOf(StackedWidget(appWidgetId = 2, widgetProvider = "com.gone/.B"))
        )
        val model = LauncherModel(items = listOf(stack, widget("w", "com.here/.Clock")))
        val found = find(model) { it.widgetProvider?.startsWith("com.gone/") == true }
        assertEquals(setOf("s"), found.widgets)
        assertTrue(found.stackWidgets.isEmpty())
        assertEquals(1, found.widgetCount)

        val next = Leftovers.removed(model, found, withPlaceholders = false)
        assertEquals(listOf("w"), next.items.map { it.id })
    }

    @Test
    fun `a feed card's dead widget is counted, and the card goes unless it holds actions`() {
        fun card(id: String, provider: String, actions: List<com.supernova.launcher.feed.CardAction> = emptyList()) =
            com.supernova.launcher.feed.FeedCard(
                id = id,
                featuredType = com.supernova.launcher.feed.FeaturedType.WIDGET.name,
                featuredTarget = "9",
                appWidgetId = 9,
                widgetProvider = provider,
                actions = actions,
                fillPage = true
            )
        val chip = com.supernova.launcher.feed.CardAction("APP", "com.here/com.here.Main@0", "")
        val model = LauncherModel(
            feedCards = listOf(
                card("c1", "com.gone/.Clock"),
                card("c2", "com.gone/.Clock", actions = listOf(chip)),
                card("c3", "com.here/.Clock"),
                com.supernova.launcher.feed.FeedCard(id = "c4", featuredType = "APP", featuredTarget = "x")
            )
        )
        val found = Leftovers.find(model, emptySet(), emptySet(), gone, { false }) {
            it.widgetProvider == "com.gone/.Clock" || it.id == "c4"
        }
        assertEquals(setOf("c1", "c2"), found.cards)
        assertEquals(2, found.total)

        val next = Leftovers.removed(model, found, withPlaceholders = false)
        assertEquals(listOf("c2", "c3", "c4"), next.feedCards.map { it.id })
        val kept = next.feedCards.first()
        assertNull(kept.featuredType)
        assertNull(kept.appWidgetId)
        assertNull(kept.widgetProvider)
        assertFalse(kept.fillPage)
        assertEquals(listOf(chip), kept.actions)
        assertEquals(model.feedCards.drop(2), next.feedCards.drop(1))
    }

    @Test
    fun `a folder left with one app gives way to it, and placeholders stay unless picked`() {
        val model = LauncherModel(
            items = listOf(
                folder("f"),
                app("a", "com.here", folderId = "f"),
                app("b", "com.gone", folderId = "f"),
                app("p", "com.missing", waiting = true)
            ),
            appOverrides = mapOf("0/com.gone/com.gone.Main" to AppOverride(customLabel = "Old"))
        )
        val found = find(model)
        val next = Leftovers.removed(model, found, withPlaceholders = false)
        assertEquals(setOf("a", "p"), next.items.mapTo(HashSet()) { it.id })
        val a = next.items.single { it.id == "a" }
        assertNull(a.folderId)
        assertEquals(3, a.cellX)
        assertTrue(next.appOverrides.isEmpty())
        assertTrue(next.items.single { it.id == "p" }.placeholder)
    }

    @Test
    fun `nothing left over leaves the layout as it is`() {
        val model = LauncherModel(items = listOf(app("a", "com.here")))
        val found = find(model)
        assertTrue(found.isEmpty)
        assertEquals(model, Leftovers.removed(model, found, withPlaceholders = true))
    }

    @Test
    fun `the usage store's app keys are read from launch counts and recent apps`() {
        val values = mutablePreferencesOf(
            UsageKeys.launchCounts to setOf("0/com.a/com.a.Main=4", "11/com.b/com.b.Main=1"),
            UsageKeys.recentLaunches to setOf("0/com.a/com.a.Main=1700000000000")
        )
        assertEquals(setOf("0/com.a/com.a.Main", "11/com.b/com.b.Main"), UsageData.appKeys(values))
        assertTrue(UsageData.appKeys(mutablePreferencesOf()).isEmpty())
    }

    @Test
    fun `a layout saved before placeholders existed still decodes and is cleaned up`() {
        // Nothing new is saved for this feature: older data reads as it did.
        val raw = """{"version":$CURRENT_MODEL_VERSION,"items":[""" +
            """{"id":"a","itemType":"APP","packageName":"com.gone","className":"com.gone.Main"}]}"""
        val model = json.decodeFromString<LauncherModel>(raw)
        val found = find(model)
        assertEquals(setOf("a"), found.icons)
        assertTrue(Leftovers.removed(model, found, withPlaceholders = false).items.isEmpty())
    }
}
