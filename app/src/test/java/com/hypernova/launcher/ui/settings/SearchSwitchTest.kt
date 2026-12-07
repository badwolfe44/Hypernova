package com.hypernova.launcher.ui.settings

import com.hypernova.launcher.R
import com.hypernova.launcher.data.LauncherPrefs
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

    // Home's Icon labels: one row holding switches found by their own names.
    private val homePage = 7
    private val labelGroup = SettingItem.LabelGroup(
        R.string.label_group,
        shown = { it.showLabels }, setShown = { stored = stored.copy(showLabels = it) },
        sizeMin = 9, sizeMax = 18, size = { it.labelSize }, setSize = {}, sizeDisplay = { "$it" },
        font = { "" }, pickFont = {},
        shadow = { it.labelShadow }, setShadow = { stored = stored.copy(labelShadow = it) },
        singleLine = { it.labelSingleLine }, setSingleLine = { stored = stored.copy(labelSingleLine = it) },
        searchTitles = listOf(R.string.show_labels, R.string.label_size, R.string.label_shadow, R.string.label_single_line)
    )

    private fun labelHit(name: Int) = SettingsSearchIndex.Entry(
        sectionTitleRes = homePage, row = labelGroup, sectionLabel = "Home", itemLabel = "", haystack = "",
        nameRes = name
    )

    @Test
    fun theLabelGroupsSwitchesComeWithTheirSwitch() {
        val pages = listOf(SettingsSection(homePage, listOf(labelGroup)))
        stored = LauncherPrefs(showLabels = true, labelShadow = false)

        val shadow = SearchSwitch.pageSwitch(labelHit(R.string.label_shadow), pages)!!
        shadow.set(true)
        assertTrue(stored.labelShadow)
        assertTrue(shadow.get(stored))
        assertNull(shadow.waitingOn(stored))

        val show = SearchSwitch.pageSwitch(labelHit(R.string.show_labels), pages)!!
        show.set(false)
        assertFalse(stored.showLabels)

        // With labels off the group's body is shut on the page: the shadow
        // and single line wait on the group, Show labels itself does not.
        assertEquals(R.string.label_group, shadow.waitingOn(stored))
        assertEquals(
            R.string.label_group,
            SearchSwitch.pageSwitch(labelHit(R.string.label_single_line), pages)!!.waitingOn(stored)
        )
        assertFalse(SearchSwitch.locked(show, stored))
        assertTrue(SearchSwitch.locked(shadow, stored))

        // The size and an entry under the group's own name are no switches.
        assertNull(SearchSwitch.pageSwitch(labelHit(R.string.label_size), pages))
        assertNull(SearchSwitch.pageSwitch(labelHit(R.string.label_group), pages))
        assertNull(SearchSwitch.pageSwitch(labelHit(0), pages))
    }

    @Test
    fun aPageSwitchIsNeverLockedOnItsPage() {
        assertFalse(pageSwitch.lockedBy(LauncherPrefs()))
    }

    private fun SettingsSearchIndex.Entry.copyTo(page: Int) = SettingsSearchIndex.Entry(
        sectionTitleRes = page, row = row, sectionLabel = sectionLabel, itemLabel = itemLabel, haystack = haystack
    )
}
