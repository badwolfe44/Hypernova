package com.supernova.launcher.data

import com.supernova.launcher.data.imports.ForeignGrid
import com.supernova.launcher.data.imports.ForeignItem
import com.supernova.launcher.data.imports.ForeignKind
import com.supernova.launcher.data.imports.ForeignLayout
import com.supernova.launcher.data.imports.ForeignPlace
import com.supernova.launcher.data.imports.IntentText
import com.supernova.launcher.data.imports.LayoutConverter
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

// The most pages the home screen has, and what holds at that many.
class PageLimitTest {

    // More than the nine the launcher stopped at before.
    @Test
    fun theLimitIsPastNine() {
        assertTrue(LauncherRepository.MAX_PAGES > 9)
    }

    // The page indicator draws its dots 12dp apart in a row: the whole row
    // has to fit the narrowest phone width (320dp) with a margin on each side.
    @Test
    fun theIndicatorStillFitsANarrowPhone() {
        val rowDp = (LauncherRepository.MAX_PAGES - 1) * 12 + 8
        assertTrue("indicator row is ${rowDp}dp wide", rowDp <= 320 - 2 * 16)
    }

    private val phone = LayoutConverter.Phone(encodeIcon = { "icon" }, newId = { "id" })

    private fun appOnPage(id: Long, page: Int) = ForeignItem(
        id, ForeignKind.APP, ForeignPlace.DESKTOP, page = page,
        title = "App$id",
        intent = IntentText.parse(
            "#Intent;action=android.intent.action.MAIN;category=android.intent.category.LAUNCHER;" +
                "component=com.app$id/.Main;end"
        )
    )

    // A backup with more pages than the limit is cut at it: no page past the
    // last one allowed, and what sat beyond it is left out, not piled on.
    @Test
    fun anImportedLayoutIsCutAtTheLimit() {
        val over = LauncherRepository.MAX_PAGES + 4
        val items = (0 until over).map { appOnPage(it.toLong() + 1, page = it) }
        val result = LayoutConverter.convert(
            ForeignLayout(items, ForeignGrid(), literalPages = true), LauncherPrefs(), phone
        )
        assertEquals(LauncherRepository.MAX_PAGES, result.pageCount)
        assertEquals(LauncherRepository.MAX_PAGES, result.items.size)
        assertTrue(result.items.all { it.page < LauncherRepository.MAX_PAGES })
    }
}
