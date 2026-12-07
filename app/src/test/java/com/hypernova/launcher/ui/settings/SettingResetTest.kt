package com.hypernova.launcher.ui.settings

import com.hypernova.launcher.data.DeviceProfile
import com.hypernova.launcher.data.LauncherPrefs
import com.hypernova.launcher.ui.DrawerStyle
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertSame
import kotlin.test.assertTrue

// A long press on one setting's row (#91): a switch, slider or choice goes
// back to the page reset's default through its own setter, an Undo puts
// back what it had, and the rest have no reset.
class SettingResetTest {

    private val defaults = PageDefaults.fresh(DeviceProfile.PHONE)

    // What the rows' setters wrote, as the store would hold it.
    private var stored = defaults

    private val toggle = SettingItem.Toggle(
        10, get = { it.dockEnabled }, set = { stored = stored.copy(dockEnabled = it) }
    )
    private val slider = SettingItem.Slider(
        11, min = 2, max = 9, get = { it.drawerColumns }, set = { stored = stored.copy(drawerColumns = it) },
        display = { "$it" }
    )
    private val choice = SettingItem.Row(12, subtitle = { it.drawerStyle.name }, onClick = {})
        .holding({ it.drawerStyle }) { stored = stored.copy(drawerStyle = it) }

    private fun otherStyle(): DrawerStyle = DrawerStyle.entries.first { it != defaults.drawerStyle }

    @Test
    fun switchesSlidersAndChoicesReset() {
        assertTrue(SettingReset.resettable(toggle))
        assertTrue(SettingReset.resettable(slider))
        assertTrue(SettingReset.resettable(choice))
    }

    @Test
    fun rowsWithNoSettingOfTheirOwnDoNot() {
        val action = SettingItem.Row(13, onClick = {})
        val usersOwn = SettingItem.Toggle(0, get = { true }, set = {}, titleText = "My card")
        val ownLongPress = SettingItem.Row(14, onClick = {}).holding({ it.dockEnabled }) {}.onLongPress {}

        assertFalse(SettingReset.resettable(action))
        assertFalse(SettingReset.resettable(usersOwn))
        assertFalse(SettingReset.resettable(ownLongPress))
        assertFalse(SettingReset.resettable(SettingItem.Header(15)))
        assertFalse(SettingReset.resettable(SettingItem.Preview(PreviewKind.HOME)))
    }

    @Test
    fun aChoiceKeepsItsSettingWhenRedressed() {
        val dressed = choice.withLook(SettingItem.RowLook(icon = 1))

        assertTrue(SettingReset.resettable(dressed))
    }

    @Test
    fun rowsAtTheirDefaultSaySo() {
        listOf(toggle, slider, choice).forEach { assertTrue(SettingReset.atDefault(it, defaults, defaults)) }
    }

    @Test
    fun eachRowJudgesOnlyItsOwnSetting() {
        val prefs = defaults.copy(drawerColumns = defaults.drawerColumns + 1)

        assertTrue(SettingReset.atDefault(toggle, prefs, defaults))
        assertFalse(SettingReset.atDefault(slider, prefs, defaults))
        assertTrue(SettingReset.atDefault(choice, prefs, defaults))
    }

    @Test
    fun aResetWritesTheDefaultAndItsUndoWhatItWas() {
        val before = defaults.copy(
            dockEnabled = !defaults.dockEnabled,
            drawerColumns = defaults.drawerColumns + 1,
            drawerStyle = otherStyle()
        )
        stored = before

        val rows = listOf(toggle, slider, choice)
        val was = rows.map { SettingReset.valueOf(it, before) }
        rows.forEach { SettingReset.reset(it, defaults) }
        assertEquals(defaults.dockEnabled, stored.dockEnabled)
        assertEquals(defaults.drawerColumns, stored.drawerColumns)
        assertEquals(defaults.drawerStyle, stored.drawerStyle)

        rows.zip(was).forEach { (row, value) -> SettingReset.put(row, value) }
        assertEquals(before, stored)
    }

    @Test
    fun aResetLeavesTheOtherSettingsAlone() {
        val before = defaults.copy(dockEnabled = !defaults.dockEnabled, drawerColumns = defaults.drawerColumns + 1)
        stored = before

        SettingReset.reset(slider, defaults)

        assertEquals(before.copy(drawerColumns = defaults.drawerColumns), stored)
    }

    @Test
    fun anUndoFindsItsRowOnItsPage() {
        val pages = listOf(
            SettingsSection(1, listOf(SettingItem.Header(12), toggle)),
            SettingsSection(2, listOf(SettingItem.Row(12, onClick = {}), choice, slider))
        )

        assertSame(toggle, SettingReset.find(pages, 1, 10))
        assertSame(choice, SettingReset.find(pages, 2, 12))
        assertNull(SettingReset.find(pages, 1, 11))
        assertNull(SettingReset.find(pages, 3, 10))
    }

    // Scheduled export's rows read and write its own state, not the
    // settings, and give their own default: a changed one is not at its
    // default, a reset writes that default and its Undo the value it had.
    @Test
    fun aSettingKeptOutsideTheSettingsUsesItsOwnDefault() {
        var outside = 7
        val keep = SettingItem.Row(17, onClick = {})
            .holding({ outside }, { outside = it }, default = { 3 })

        assertFalse(SettingReset.atDefault(keep, defaults, defaults))
        val was = SettingReset.valueOf(keep, defaults)
        SettingReset.reset(keep, defaults)
        assertEquals(3, outside)
        assertTrue(SettingReset.atDefault(keep, defaults, defaults))

        SettingReset.put(keep, was)
        assertEquals(7, outside)
    }

    // A row whose pick does more than write (Web search's Custom asks for a
    // URL) holds a plain setter, so an Undo writes the value back as is.
    @Test
    fun anUndoWritesThroughTheHeldSetterNotThePick() {
        var picked = 0
        var written: DrawerStyle? = null
        val row = SettingItem.Row(18, onClick = {})
            .holding({ it.drawerStyle }) { picked++ }
            .holding({ it.drawerStyle }) { written = it }

        SettingReset.put(row, otherStyle())

        assertEquals(0, picked)
        assertEquals(otherStyle(), written)
    }

    @Test
    fun aRowHoldingNoSettingCountsAsAtItsDefault() {
        val plain: SettingItem = SettingItem.Row(16, onClick = {})

        assertTrue(SettingReset.atDefault(plain, LauncherPrefs(), defaults))
    }

    // A switch kept beside the settings (Keep hidden apps out of history,
    // #105) reads its own value whatever settings it is given: its default
    // is the one it carries, so a long press on it turned on turns it off.
    @Test
    fun aSwitchKeptOutsideResetsToItsOwnDefault() {
        var on = true
        val outside = SettingItem.Toggle(20, get = { on }, set = { on = it }).keptOutside(false)

        assertTrue(SettingReset.resettable(outside))
        assertFalse(SettingReset.atDefault(outside, defaults, defaults))
        SettingReset.reset(outside, defaults)
        assertFalse(on)
        assertTrue(SettingReset.atDefault(outside, defaults, defaults))
    }
}
