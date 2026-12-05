package com.supernova.launcher.ui.settings

import com.supernova.launcher.data.LauncherPrefs
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertSame
import kotlin.test.assertTrue

// An on/off setting in the settings search results shows its page's switch
// and flips it there (#92); other hits stay plain rows.
class SearchSwitchTest {

    private val dockPage = 1
    private val showDock = 2
    private val dockColumns = 3

    // What the page switch's setter wrote, as the store would hold it.
    private var stored = LauncherPrefs()

    private val pageSwitch = SettingItem.Toggle(
        showDock, get = { it.dockEnabled }, set = { stored = stored.copy(dockEnabled = it) }
    )
    private val pages = listOf(
        SettingsSection(dockPage, listOf(SettingItem.Header(showDock), pageSwitch, SettingItem.Row(dockColumns, onClick = {})))
    )

    // The index's own rows are made with inert actions: a twin of the page's.
    private fun entry(row: SettingItem, page: Int = dockPage) = SettingsSearchIndex.Entry(
        sectionTitleRes = page, row = row, sectionLabel = "Dock", itemLabel = "Show dock", haystack = "show dock dock"
    )

    private val switchHit = entry(SettingItem.Toggle(showDock, get = { false }, set = {}))

    @Test
    fun aSwitchHitFindsItsPagesOwnSwitch() {
        assertSame(pageSwitch, SearchSwitch.pageSwitch(switchHit, pages))
    }

    @Test
    fun otherHitsStayRows() {
        assertNull(SearchSwitch.pageSwitch(entry(SettingItem.Row(dockColumns, onClick = {})), pages))
        // A switch whose page is gone (or not built) has nothing to flip.
        assertNull(SearchSwitch.pageSwitch(switchHit.copyTo(page = 99), pages))
    }

    @Test
    fun theResultFlipsTheSettingAsItsPageDoes() {
        val row = SearchSwitch.row(switchHit, pageSwitch, subtitle = { "Dock" }, open = {})
        val before = stored.dockEnabled

        row.set(!before)

        assertEquals(!before, stored.dockEnabled)
        assertEquals(stored.dockEnabled, row.get(stored))
    }

    @Test
    fun aTapOnTheTextOpensThePage() {
        var opened = false
        val row = SearchSwitch.row(switchHit, pageSwitch, subtitle = { "Dock" }, open = { opened = true })

        row.onOpen?.invoke()

        assertTrue(opened)
        assertEquals("Show dock", row.titleText)
        assertEquals("Dock", row.subtitleText?.invoke(stored))
    }

    @Test
    fun theResultHasNoResetOfItsOwn() {
        val row = SearchSwitch.row(switchHit, pageSwitch, subtitle = { "Dock" }, open = {})

        assertFalse(SettingReset.resettable(row))
    }

    @Test
    fun theSwitchStandsStillWhileItsPageWouldNotFlipIt() {
        val free = SettingItem.Toggle(showDock, get = { false }, set = {})
        val greyed = SettingItem.Toggle(showDock, get = { false }, set = {}).blockedWhen { 4 } as SettingItem.Toggle
        val waiting = SettingItem.Toggle(showDock, get = { false }, set = {}).waitsOn(5) { true } as SettingItem.Toggle
        val hidden = SettingItem.Toggle(showDock, get = { false }, set = {})
            .hiddenWhen { SettingItem.HiddenBy(6, SettingItem.HiddenBy.Needs.ON) } as SettingItem.Toggle
        val prefs = LauncherPrefs()

        assertFalse(SearchSwitch.locked(free, prefs))
        assertTrue(SearchSwitch.locked(greyed, prefs))
        assertTrue(SearchSwitch.locked(waiting, prefs))
        assertTrue(SearchSwitch.locked(hidden, prefs))
        assertTrue(SearchSwitch.row(switchHit, hidden, subtitle = { null }, open = {}).lockedBy(prefs))
        assertFalse(SearchSwitch.row(switchHit, free, subtitle = { null }, open = {}).lockedBy(prefs))
    }

    @Test
    fun aPageSwitchIsNeverLockedOnItsPage() {
        assertFalse(pageSwitch.lockedBy(LauncherPrefs()))
    }

    private fun SettingsSearchIndex.Entry.copyTo(page: Int) = SettingsSearchIndex.Entry(
        sectionTitleRes = page, row = row, sectionLabel = sectionLabel, itemLabel = itemLabel, haystack = haystack
    )
}
