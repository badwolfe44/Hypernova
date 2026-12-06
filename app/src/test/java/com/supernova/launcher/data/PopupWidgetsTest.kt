package com.supernova.launcher.data

import com.supernova.launcher.gesture.ActionShortcut
import com.supernova.launcher.gesture.GestureAction
import com.supernova.launcher.gesture.GestureDefaults
import com.supernova.launcher.gesture.HomeButtonAction
import com.supernova.launcher.ui.WidgetPopupPlacement
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

// #129: an app's pop-up widget, kept on its drawer entry's override. Older
// layouts and backups decode with nothing picked; a backup carries the
// provider, and an id that doesn't hold on this install is let go so the
// next swipe binds a new one.
class PopupWidgetsTest {

    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
    }

    private val key = "0/com.clock/com.clock.Main"
    private val provider = "com.clock/com.clock.ClockWidget"

    @Test
    fun `an override saved before pop-up widgets decodes with none picked`() {
        val old = """{"customLabel":"Clock","hideLabel":true,"iconShape":"SQUIRCLE"}"""
        val edit = json.decodeFromString<AppOverride>(old)
        assertEquals("Clock", edit.customLabel)
        assertNull(edit.popupWidgetProvider)
        assertNull(edit.popupWidgetId)
        assertFalse(edit.isEmpty())
    }

    @Test
    fun `a layout and a backup without the keys still decode`() {
        val model = """{"version":6,"items":[],"appOverrides":{"$key":{"customLabel":"Clock"}}}"""
        val decoded = json.decodeFromString<LauncherModel>(model)
        assertEquals(AppOverride(customLabel = "Clock"), decoded.appOverrides[key])
        val backup = """{"version":1,"exportedAtEpochMs":1,"model":$model,"prefs":{}}"""
        val payload = json.decodeFromString<BackupPayload>(backup)
        assertNull(payload.model.appOverrides[key]?.popupWidgetProvider)
    }

    @Test
    fun `a backup carries the pick and reads it back`() {
        val model = LauncherModel(appOverrides = mapOf(key to AppOverride(popupWidgetProvider = provider, popupWidgetId = 41)))
        val back = json.decodeFromString<LauncherModel>(json.encodeToString(LauncherModel.serializer(), model))
        assertEquals(provider, back.appOverrides[key]?.popupWidgetProvider)
        assertEquals(41, back.appOverrides[key]?.popupWidgetId)
    }

    @Test
    fun `an override held only for its pop-up widget is not empty`() {
        assertFalse(AppOverride(popupWidgetProvider = provider).isEmpty())
        assertTrue(AppOverride(popupWidgetProvider = provider, popupWidgetId = 3).withoutPopupWidget().isEmpty())
    }

    @Test
    fun `a swipe shows the bound widget, binds a gone id again, or asks`() {
        val picked = AppOverride(popupWidgetProvider = provider, popupWidgetId = 41)
        assertEquals(PopupWidgets.Step.SHOW, PopupWidgets.step(picked, bound = true, providerInstalled = true))
        assertEquals(PopupWidgets.Step.REBIND, PopupWidgets.step(picked, bound = false, providerInstalled = true))
        assertEquals(
            PopupWidgets.Step.REBIND,
            PopupWidgets.step(picked.copy(popupWidgetId = null), bound = false, providerInstalled = true)
        )
        assertEquals(PopupWidgets.Step.PICK, PopupWidgets.step(picked, bound = false, providerInstalled = false))
        assertEquals(PopupWidgets.Step.PICK, PopupWidgets.step(null, bound = false, providerInstalled = false))
        assertEquals(PopupWidgets.Step.PICK, PopupWidgets.step(AppOverride(customLabel = "x"), bound = false, providerInstalled = true))
    }

    @Test
    fun `a new pick replaces the old one and the old id is let go`() {
        val before = LauncherModel(appOverrides = mapOf(key to AppOverride(customLabel = "Clock", popupWidgetProvider = provider, popupWidgetId = 41)))
        val after = before.copy(
            appOverrides = before.appOverrides.mapValues { PopupWidgets.picked(it.value, 52, "com.clock/com.clock.Other") }
        )
        assertEquals("Clock", after.appOverrides[key]?.customLabel)
        assertEquals(setOf(41), PopupWidgets.ids(before))
        assertEquals(setOf(52), PopupWidgets.ids(after))
        assertEquals(setOf(41), PopupWidgets.released(PopupWidgets.ids(before), PopupWidgets.ids(after), emptySet()))
    }

    @Test
    fun `an id still used elsewhere is never let go`() {
        assertEquals(emptySet<Int>(), PopupWidgets.released(setOf(41), emptySet(), referenced = setOf(41)))
        assertEquals(emptySet<Int>(), PopupWidgets.released(setOf(41), setOf(41), referenced = emptySet()))
    }

    @Test
    fun `an uninstall drops the app's override and with it the id`() {
        val icon = LauncherItem(id = "a", itemType = ItemType.APP, packageName = "com.clock", className = "com.clock.Main")
        val model = LauncherModel(
            items = listOf(icon),
            appOverrides = mapOf(key to AppOverride(popupWidgetProvider = provider, popupWidgetId = 41))
        )
        val after = PackageRemoval.applied(model, "com.clock", 0L, 0L)
        assertTrue(after.appOverrides.isEmpty())
        assertEquals(setOf(41), PopupWidgets.released(PopupWidgets.ids(model), PopupWidgets.ids(after), emptySet()))
    }

    @Test
    fun `an uninstalled app with no icon loses only its pop-up widget`() {
        val other = "0/com.mail/com.mail.Main"
        val model = LauncherModel(
            appOverrides = mapOf(
                key to AppOverride(customLabel = "Clock", popupWidgetProvider = provider, popupWidgetId = 41),
                other to AppOverride(popupWidgetProvider = "com.mail/com.mail.Inbox", popupWidgetId = 7)
            )
        )
        val after = PackageRemoval.applied(model, "com.clock", 0L, 0L)
        assertEquals(AppOverride(customLabel = "Clock"), after.appOverrides[key])
        assertEquals(7, after.appOverrides[other]?.popupWidgetId)
        val onlyWidget = LauncherModel(appOverrides = mapOf(key to AppOverride(popupWidgetProvider = provider, popupWidgetId = 41)))
        assertTrue(PackageRemoval.applied(onlyWidget, "com.clock", 0L, 0L).appOverrides.isEmpty())
        val nothing = LauncherModel(appOverrides = mapOf(key to AppOverride(customLabel = "Clock")))
        assertTrue(PackageRemoval.applied(nothing, "com.clock", 0L, 0L) === nothing)
    }

    @Test
    fun `a restored id that doesn't hold here is cleared and the provider kept`() {
        val model = LauncherModel(
            appOverrides = mapOf(
                key to AppOverride(popupWidgetProvider = provider, popupWidgetId = 41),
                "0/com.mail/com.mail.Main" to AppOverride(popupWidgetProvider = "com.mail/com.mail.Inbox", popupWidgetId = 7)
            )
        )
        val cleared = RestoredWidgets.withStaleCleared(model) { id, _ -> id == 7 }
        assertNull(cleared.appOverrides[key]?.popupWidgetId)
        assertEquals(provider, cleared.appOverrides[key]?.popupWidgetProvider)
        assertEquals(7, cleared.appOverrides["0/com.mail/com.mail.Main"]?.popupWidgetId)
    }

    @Test
    fun `Android's own restore moves the id when the new one is the same widget`() {
        val model = LauncherModel(appOverrides = mapOf(key to AppOverride(popupWidgetProvider = provider, popupWidgetId = 41)))
        val moved = RestoredWidgets.withRemappedIds(model, mapOf(41 to 90)) { id, p -> id == 90 && p == provider }
        assertEquals(90, moved.appOverrides[key]?.popupWidgetId)
        val refused = RestoredWidgets.withRemappedIds(model, mapOf(41 to 90)) { _, _ -> false }
        assertEquals(41, refused.appOverrides[key]?.popupWidgetId)
    }

    @Test
    fun `clean up leftovers clears a dead pop-up widget and keeps the rest of the edit`() {
        val mail = "0/com.mail/com.mail.Main"
        val model = LauncherModel(
            appOverrides = mapOf(
                key to AppOverride(customLabel = "Clock", popupWidgetProvider = provider, popupWidgetId = 41),
                mail to AppOverride(popupWidgetProvider = "com.mail/com.mail.Inbox"),
                "0/com.notes/com.notes.Main" to AppOverride(popupWidgetProvider = "com.notes/com.notes.W", popupWidgetId = 5)
            )
        )
        val found = Leftovers.find(
            model, emptySet(), emptySet(),
            gone = { _, _ -> false },
            deadWidget = { false },
            deadPopup = { k, _ -> k != "0/com.notes/com.notes.Main" }
        )
        assertEquals(setOf(key, mail), found.popups)
        assertEquals(2, found.total)
        val cleaned = Leftovers.removed(model, found, withPlaceholders = false)
        assertEquals(AppOverride(customLabel = "Clock"), cleaned.appOverrides[key])
        assertFalse(mail in cleaned.appOverrides)
        assertEquals(5, cleaned.appOverrides["0/com.notes/com.notes.Main"]?.popupWidgetId)
    }

    @Test
    fun `an app that is gone counts as an override, not twice as a pop-up`() {
        val model = LauncherModel(appOverrides = mapOf(key to AppOverride(popupWidgetProvider = provider, popupWidgetId = 41)))
        val found = Leftovers.find(
            model, emptySet(), emptySet(),
            gone = { pkg, _ -> pkg == "com.clock" },
            deadWidget = { false },
            deadPopup = { _, _ -> true }
        )
        assertEquals(setOf(key), found.overrides)
        assertTrue(found.popups.isEmpty())
    }

    @Test
    fun `Show widget is an icon swipe's own, never a gesture's`() {
        assertFalse(GestureAction.SHOW_WIDGET in GestureDefaults.pickerActions)
        assertFalse(GestureAction.SHOW_WIDGET in HomeButtonAction.choices)
        assertFalse(GestureAction.SHOW_WIDGET in ActionShortcut.choices)
        val stored = ActionShortcut.encode(GestureAction.SHOW_WIDGET)
        assertEquals(GestureAction.SHOW_WIDGET, ActionShortcut.decode(stored)?.action)
    }

    @Test
    fun `the card sits above its icon, centred, inside the screen`() {
        val (left, top) = WidgetPopupPlacement.place(
            anchorLeft = 400, anchorTop = 1500, anchorRight = 500, anchorBottom = 1600,
            cardWidth = 600, cardHeight = 400, screenWidth = 1080,
            topLimit = 100, bottomLimit = 2200, edge = 20, gap = 10
        )
        assertEquals(150, left)
        assertEquals(1090, top)
    }

    @Test
    fun `an icon near the top gets the card below it, and an edge icon keeps it on screen`() {
        val (left, top) = WidgetPopupPlacement.place(
            anchorLeft = 0, anchorTop = 200, anchorRight = 100, anchorBottom = 300,
            cardWidth = 600, cardHeight = 400, screenWidth = 1080,
            topLimit = 100, bottomLimit = 2200, edge = 20, gap = 10
        )
        assertEquals(20, left)
        assertEquals(310, top)
    }

    @Test
    fun `a card taller than either side stays inside the bars`() {
        val (_, top) = WidgetPopupPlacement.place(
            anchorLeft = 400, anchorTop = 1000, anchorRight = 500, anchorBottom = 1100,
            cardWidth = 600, cardHeight = 1500, screenWidth = 1080,
            topLimit = 100, bottomLimit = 2000, edge = 20, gap = 10
        )
        assertEquals(100, top)
    }
}
