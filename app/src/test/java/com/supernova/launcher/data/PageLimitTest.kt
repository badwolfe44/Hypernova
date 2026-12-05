package com.supernova.launcher.data

import com.supernova.launcher.data.imports.ForeignGrid
import com.supernova.launcher.data.imports.ForeignItem
import com.supernova.launcher.data.imports.ForeignKind
import com.supernova.launcher.data.imports.ForeignLayout
import com.supernova.launcher.data.imports.ForeignPlace
import com.supernova.launcher.data.imports.IntentText
import com.supernova.launcher.data.imports.LayoutConverter
import com.supernova.launcher.ui.PageIndicatorMath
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

    // The page indicator's 8dp dots, 12dp apart, run past the narrowest phone
    // width (320dp) at the limit: they shrink to fit, a 16dp margin each end,
    // and stay big enough to be drawn as dots rather than the line.
    @Test
    fun theIndicatorStillFitsANarrowPhone() {
        val scale = PageIndicatorMath.dotScale(LauncherRepository.MAX_PAGES, 320f, 4f, 12f, 16f)
        val rowDp = (LauncherRepository.MAX_PAGES - 1) * 12 * scale + 8 * scale
        assertTrue("indicator row is ${rowDp}dp wide", rowDp <= 320 - 2 * 16 + 0.001f)
        assertTrue("dots drawn at $scale of their size", scale >= PageIndicatorMath.MIN_DOT_SCALE)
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
