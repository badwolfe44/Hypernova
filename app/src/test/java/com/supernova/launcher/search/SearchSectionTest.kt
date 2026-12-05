package com.supernova.launcher.search

import androidx.datastore.preferences.core.emptyPreferences
import com.supernova.launcher.data.LauncherPreferences
import com.supernova.launcher.data.LauncherPrefs
import org.junit.Assert.assertEquals
import org.junit.Test

// Result order (#73): the stored order of the search results' groups.
class SearchSectionTest {

    private val defaultOrder = SearchSection.entries

    @Test
    fun `nothing stored is the order the list always had`() {
        assertEquals(defaultOrder, SearchSection.decode(""))
        assertEquals("", LauncherPrefs().searchSectionOrder)
        // A store written before the setting existed has no key for it.
        assertEquals("", LauncherPreferences.decode(emptyPreferences()).searchSectionOrder)
        assertEquals(
            listOf(
                SearchSection.CALCULATOR, SearchSection.ADDRESS, SearchSection.ACTIONS, SearchSection.APPS, SearchSection.CARDS,
                SearchSection.FOLDERS, SearchSection.SHORTCUTS, SearchSection.CONTACTS, SearchSection.CALENDAR,
                SearchSection.WEB
            ),
            defaultOrder
        )
    }

    @Test
    fun `a whole stored order comes back as stored`() {
        val order = defaultOrder.reversed()
        assertEquals(order, SearchSection.decode(SearchSection.encode(order)))
    }

    @Test
    fun `unknown names and repeats are dropped`() {
        val order = SearchSection.decode("WEB,NOT_A_SECTION,WEB, APPS ,")
        assertEquals(SearchSection.decode("WEB,APPS"), order)
        assertEquals(defaultOrder.toSet(), order.toSet())
        assertEquals(defaultOrder.size, order.size)
    }

    // A section the stored order doesn't name (one added later) goes back
    // right after the one before it by default.
    @Test
    fun `a missing section goes back to its default place`() {
        val stored = defaultOrder.filter { it != SearchSection.CARDS }.reversed()
        val order = SearchSection.decode(stored.joinToString(",") { it.name })
        assertEquals(order.indexOf(SearchSection.APPS) + 1, order.indexOf(SearchSection.CARDS))

        // The first by default, with nothing before it, goes first.
        val noCalculator = SearchSection.decode("WEB,APPS")
        assertEquals(SearchSection.CALCULATOR, noCalculator.first())
        assertEquals(
            listOf(
                SearchSection.CALCULATOR, SearchSection.ADDRESS, SearchSection.ACTIONS, SearchSection.WEB,
                SearchSection.APPS
            ),
            noCalculator.take(5)
        )
    }

    // An order saved before the actions group (#118) existed keeps its
    // groups as they were, with the actions right after the addresses.
    @Test
    fun `an order stored before the actions group puts them after the addresses`() {
        val stored = "WEB,CALENDAR,CONTACTS,SHORTCUTS,FOLDERS,CARDS,APPS,ADDRESS,CALCULATOR"
        val order = SearchSection.decode(stored)
        assertEquals(stored.split(","), order.filter { it != SearchSection.ACTIONS }.map { it.name })
        assertEquals(order.indexOf(SearchSection.ADDRESS) + 1, order.indexOf(SearchSection.ACTIONS))
    }

    @Test
    fun `the default order is stored as nothing`() {
        assertEquals("", SearchSection.encode(defaultOrder))
        // WEB alone fills back in around it as the default order.
        assertEquals("", SearchSection.encode(listOf(SearchSection.WEB)))
        assertEquals(
            "CALCULATOR,ADDRESS,ACTIONS,WEB,APPS,",
            SearchSection.encode(listOf(SearchSection.WEB, SearchSection.APPS)).take(36)
        )
    }

    @Test
    fun `step moves one place and stops at the ends`() {
        val moved = SearchSection.step(defaultOrder, defaultOrder.indexOf(SearchSection.WEB), -1)
        assertEquals(SearchSection.WEB, moved[moved.size - 2])
        assertEquals(SearchSection.CALENDAR, moved.last())
        assertEquals(defaultOrder, SearchSection.step(defaultOrder, 0, -1))
        assertEquals(defaultOrder, SearchSection.step(defaultOrder, defaultOrder.lastIndex, 1))
    }
}
