package com.hypernova.launcher.data

import com.hypernova.launcher.data.imports.ForeignGrid
import com.hypernova.launcher.data.imports.ForeignItem
import com.hypernova.launcher.data.imports.ForeignKind
import com.hypernova.launcher.data.imports.ForeignLayout
import com.hypernova.launcher.data.imports.ForeignPlace
import com.hypernova.launcher.data.imports.IntentText
import com.hypernova.launcher.data.imports.LayoutConverter
import com.hypernova.launcher.ui.PageIndicatorMath
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

// The most pages the home screen has, and what holds at that many.
class PageLimitTest {

    // More than the 20 the launcher stopped at before (#40).
    @Test
    fun theLimitIsPastTwenty() {
        assertTrue(LauncherRepository.MAX_PAGES > 20)
    }

    // A hundred, as upstream's #453.
    @Test
    fun theLimitIsAHundred() {
        assertEquals(100, LauncherRepository.MAX_PAGES)
    }

    // The page indicator's 8dp dots, 12dp apart, run past the narrowest phone
    // width (320dp) at 40 pages, the limit before: they shrink to fit, a 16dp
    // margin each end, and stay big enough to be drawn as dots rather than
    // the line.
    @Test
    fun theIndicatorStillFitsANarrowPhone() {
        val scale = PageIndicatorMath.dotScale(40, 320f, 4f, 12f, 16f)
        val rowDp = (40 - 1) * 12 * scale + 8 * scale
        assertTrue("indicator row is ${rowDp}dp wide", rowDp <= 320 - 2 * 16 + 0.001f)
        assertTrue("dots drawn at $scale of their size", scale >= PageIndicatorMath.MIN_DOT_SCALE)
    }

    // At the limit the dots would be too small to tell apart on a phone, so
    // the indicator draws the line instead, and a touch on the line (#78)
    // still picks each of the pages from its share of the width.
    @Test
    fun atTheLimitTheIndicatorFallsBackToTheLine() {
        val max = LauncherRepository.MAX_PAGES
        for (width in listOf(320f, 411f)) {
            assertTrue(PageIndicatorMath.dotScale(max, width, 4f, 12f, 16f) < PageIndicatorMath.MIN_DOT_SCALE)
            val line = width - 2 * 16f
            for (page in 0 until max) {
                val x = (page + 0.5f) * line / max
                assertEquals(page, PageIndicatorMath.pageAt(x, line, max, 0f, rtl = false))
            }
            assertEquals(0f, PageIndicatorMath.lineLeft(0f, max, line), 0.001f)
            assertEquals(line - line / max, PageIndicatorMath.lineLeft(max - 1f, max, line), 0.001f)
        }
    }

    // A layout at the new limit, as a backup holds it, loads whole.
    @Test
    fun aLayoutAtTheLimitKeepsEveryPage() {
        val max = LauncherRepository.MAX_PAGES
        val items = (0 until max).map {
            LauncherItem(id = "a$it", itemType = ItemType.APP, container = ContainerType.WORKSPACE, page = it, packageName = "com.a$it")
        }
        val model = LauncherModel(pageCount = max, defaultPage = max - 1, items = items)
        assertEquals(model, ModelBounds.clamped(model))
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
