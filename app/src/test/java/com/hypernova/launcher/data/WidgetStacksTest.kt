package com.hypernova.launcher.data

import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test

// Widget stacks (#130): several widgets in one spot, the one showing kept in
// the item's own fields and the others in stackWidgets. Older layouts and
// backups decode as single widgets.
class WidgetStacksTest {

    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
    }

    private fun member(id: Int, pkg: String = "com.w$id") =
        StackedWidget(appWidgetId = id, widgetProvider = "$pkg/.Widget", label = "W$id")

    private fun widget(id: String, widgetId: Int, cellX: Int = 0, cellY: Int = 0) = LauncherItem(
        id = id, itemType = ItemType.WIDGET, cellX = cellX, cellY = cellY, spanX = 2, spanY = 2,
        appWidgetId = widgetId, widgetProvider = "com.w$widgetId/.Widget", label = "W$widgetId"
    )

    // Three widgets, 1 2 3, with 2 showing.
    private val stack = WidgetStacks.withMembers(widget("s", 1), listOf(member(1), member(2), member(3)), 1)

    @Test
    fun `a widget saved before stacks decodes as a single widget`() {
        val old = """{"id":"w","itemType":"WIDGET","appWidgetId":7,"widgetProvider":"com.a/.W","label":"Clock"}"""
        val item = json.decodeFromString<LauncherItem>(old)
        assertTrue(item.stackWidgets.isEmpty())
        assertEquals(0, item.stackIndex)
        assertFalse(WidgetStacks.isStack(item))
        assertEquals(1, WidgetStacks.size(item))
        assertEquals(listOf(7), WidgetStacks.ids(item))
    }

    @Test
    fun `a backup without the keys still decodes, and one with a stack reads it back`() {
        val backup = """{"version":1,"exportedAtEpochMs":1,"model":{"version":6,"items":[
            {"id":"w","itemType":"WIDGET","appWidgetId":7,"widgetProvider":"com.a/.W"}]},"prefs":{}}"""
        val payload = json.decodeFromString<BackupPayload>(backup)
        assertTrue(payload.model.items.single().stackWidgets.isEmpty())

        val model = LauncherModel(items = listOf(stack))
        val back = json.decodeFromString<LauncherModel>(json.encodeToString(LauncherModel.serializer(), model))
        assertEquals(stack, back.items.single())
        assertEquals(listOf(1, 2, 3), WidgetStacks.members(back.items.single()).map { it.appWidgetId })
    }

    @Test
    fun `the item holds the widget showing and the others wait in order`() {
        assertEquals(2, stack.appWidgetId)
        assertEquals("W2", stack.label)
        assertEquals(listOf(1, 3), stack.stackWidgets.map { it.appWidgetId })
        assertEquals(1, WidgetStacks.position(stack))
        assertEquals(3, WidgetStacks.size(stack))
        assertEquals(listOf(1, 2, 3), WidgetStacks.ids(stack))
        assertEquals(listOf(1, 3), WidgetStacks.waitingIds(LauncherModel(items = listOf(stack))))
    }

    @Test
    fun `a swipe steps round the stack`() {
        assertEquals(3, WidgetStacks.stepped(stack, 1).appWidgetId)
        assertEquals(1, WidgetStacks.stepped(stack, -1).appWidgetId)
        val last = WidgetStacks.stepped(stack, 1)
        assertEquals(1, WidgetStacks.stepped(last, 1).appWidgetId)
        // The order never changes as it steps.
        assertEquals(listOf(1, 2, 3), WidgetStacks.members(WidgetStacks.stepped(last, 1)).map { it.appWidgetId })
        val single = widget("w", 9)
        assertSame(single, WidgetStacks.stepped(single, 1))
    }

    @Test
    fun `each widget keeps its own colours as it shows`() {
        val coloured = WidgetStacks.withMembers(
            widget("s", 1), listOf(member(1), member(2).copy(widgetColors = "own")), 0
        )
        assertNull(coloured.widgetColors)
        assertEquals("own", WidgetStacks.stepped(coloured, 1).widgetColors)
    }

    @Test
    fun `an added widget joins at the end and shows`() {
        val added = WidgetStacks.added(widget("w", 5), member(6))
        assertEquals(6, added.appWidgetId)
        assertEquals(listOf(5, 6), WidgetStacks.members(added).map { it.appWidgetId })
        assertEquals(1, WidgetStacks.position(added))
    }

    @Test
    fun `a dragged widget stacks onto the target and keeps showing`() {
        val model = LauncherModel(items = listOf(widget("a", 1), widget("b", 2, cellX = 2)))
        val merged = WidgetStacks.mergedModel(model, "a", "b")
        val item = merged.items.single()
        assertEquals("a", item.id)
        assertEquals(2, item.appWidgetId)
        assertEquals(listOf(1, 2), WidgetStacks.members(item).map { it.appWidgetId })
        // Onto itself, or onto something gone, changes nothing.
        assertSame(model, WidgetStacks.mergedModel(model, "a", "a"))
        assertSame(model, WidgetStacks.mergedModel(model, "a", "gone"))
    }

    @Test
    fun `a stack dropped on a stack brings all its widgets`() {
        val other = WidgetStacks.withMembers(widget("o", 4), listOf(member(4), member(5)), 1)
        val merged = WidgetStacks.merged(stack, other)
        assertEquals(listOf(1, 2, 3, 4, 5), WidgetStacks.members(merged).map { it.appWidgetId })
        assertEquals(5, merged.appWidgetId)
    }

    @Test
    fun `moving a widget keeps the one showing in view`() {
        val moved = WidgetStacks.moved(stack, 2, 0)
        assertEquals(listOf(3, 1, 2), WidgetStacks.members(moved).map { it.appWidgetId })
        assertEquals(2, moved.appWidgetId)
        val shownMoved = WidgetStacks.moved(stack, 1, 2)
        assertEquals(listOf(1, 3, 2), WidgetStacks.members(shownMoved).map { it.appWidgetId })
        assertEquals(2, shownMoved.appWidgetId)
        assertSame(stack, WidgetStacks.moved(stack, 0, 5))
    }

    @Test
    fun `a removed widget is handed back and the next one shows`() {
        val (rest, gone) = WidgetStacks.removed(stack, 1)!!
        assertEquals(2, gone.appWidgetId)
        assertEquals(3, rest.appWidgetId)
        assertEquals(listOf(1, 3), WidgetStacks.members(rest).map { it.appWidgetId })
        // Down to one, it is a plain widget again.
        val (single, _) = WidgetStacks.removed(rest, 0)!!
        assertFalse(WidgetStacks.isStack(single))
        assertEquals(3, single.appWidgetId)
        assertEquals(0, single.stackIndex)
        assertNull(WidgetStacks.removed(single, 0))
    }

    @Test
    fun `unstack gives each other widget a spot of its own`() {
        val model = LauncherModel(items = listOf(stack))
        var next = 0
        val after = WidgetStacks.unstackedModel(model, "s", 4, 4) { "n${next++}" }
        assertEquals(3, after.items.size)
        val kept = after.items.first { it.id == "s" }
        assertFalse(WidgetStacks.isStack(kept))
        assertEquals(2, kept.appWidgetId)
        val placed = after.items.filter { it.id != "s" }
        assertEquals(listOf(1, 3), placed.map { it.appWidgetId })
        placed.forEach { assertEquals(2, it.spanX) }
        // None overlaps the widget left in place.
        assertTrue(placed.none { it.page == 0 && it.cellX == 0 && it.cellY == 0 })
    }

    @Test
    fun `only a widget exactly in the spot is a drop target`() {
        val model = LauncherModel(items = listOf(widget("a", 1), widget("b", 2, cellX = 2)))
        val onA = WorkspaceGeometry.cellRect(0, 0, 2, 2)
        assertEquals("a", WidgetStacks.dropTarget(model, 0, onA, 4, 4, excludeId = "b")?.id)
        assertNull(WidgetStacks.dropTarget(model, 0, onA, 4, 4, excludeId = "a"))
        assertNull(WidgetStacks.dropTarget(model, 0, WorkspaceGeometry.cellRect(1, 0, 2, 2), 4, 4, "b"))
        assertNull(WidgetStacks.dropTarget(model, 0, WorkspaceGeometry.cellRect(0, 0, 1, 2), 4, 4, "b"))
        assertNull(WidgetStacks.dropTarget(model, 1, onA, 4, 4, "b"))
    }

    @Test
    fun `a restore clears the waiting widgets' stale ids and counts them for rebinding`() {
        val model = LauncherModel(items = listOf(stack))
        val cleared = RestoredWidgets.withStaleCleared(model) { id, _ -> id == 2 }
        val item = cleared.items.single()
        assertEquals(2, item.appWidgetId)
        assertEquals(listOf(null, null), item.stackWidgets.map { it.appWidgetId })
        assertEquals(listOf("com.w1/.Widget", "com.w3/.Widget"), item.stackWidgets.map { it.widgetProvider })
        assertEquals(2, RestoredWidgets.needingRebind(cleared))
    }

    @Test
    fun `android's restore map follows the waiting widgets too`() {
        val model = LauncherModel(items = listOf(stack))
        val moved = RestoredWidgets.withRemappedIds(model, mapOf(1 to 11, 3 to 13)) { _, _ -> true }
        assertEquals(listOf(11, 2, 13), WidgetStacks.ids(moved.items.single()))
    }

    @Test
    fun `an uninstall takes only its widgets out of a stack`() {
        val model = LauncherModel(version = CURRENT_MODEL_VERSION, items = listOf(stack))
        val after = PackageRemoval.applied(model, "com.w2", userSerial = 0L, ownUserSerial = 0L)
        val item = after.items.single()
        assertEquals(3, item.appWidgetId)
        assertEquals(listOf(1, 3), WidgetStacks.ids(item))
        val waiting = PackageRemoval.applied(model, "com.w1", userSerial = 0L, ownUserSerial = 0L).items.single()
        assertEquals(2, waiting.appWidgetId)
        assertEquals(listOf(2, 3), WidgetStacks.ids(waiting))
    }

    @Test
    fun `a stack whose widgets are all the app's goes`() {
        val one = WidgetStacks.withMembers(
            widget("s", 1), listOf(member(1, "com.x"), member(2, "com.x")), 0
        )
        val model = LauncherModel(version = CURRENT_MODEL_VERSION, items = listOf(one, widget("other", 9, cellX = 2)))
        val after = PackageRemoval.applied(model, "com.x", userSerial = 0L, ownUserSerial = 0L)
        assertEquals(listOf("other"), after.items.map { it.id })
    }
}
