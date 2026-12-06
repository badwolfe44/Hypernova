package com.supernova.launcher.ui

import com.supernova.launcher.data.LaunchableApp
import com.supernova.launcher.ui.FastScrollMath.Section
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone

// The fast scrollbar's sections for the drawer orders not by name.
class DrawerSectionsTest {

    private fun app(label: String, installed: Long = 0L) = LaunchableApp(
        packageName = "pkg.$label", className = "Main", label = label, installTime = installed
    )

    private val monthFormat = SimpleDateFormat("MMM yyyy", Locale.US).apply {
        timeZone = TimeZone.getTimeZone("UTC")
    }

    private val labels = DrawerSections.Labels(
        month = { monthFormat.format(Date(it)) },
        launches = { "$it+" },
        recent = "Recent",
        letter = FastScrollMath::plainLabel
    )

    private fun usage(counts: Map<LaunchableApp, Int> = emptyMap(), recent: List<LaunchableApp> = emptyList()) =
        AppUsage(counts.mapKeys { it.key.packageName }, recent.map { it.packageName }) { it.packageName }

    // The drawer's list in `sort`, and its sections as the adapter makes them.
    private fun sections(apps: List<LaunchableApp>, sort: DrawerSort, usage: AppUsage): List<Section> {
        val sorted = DrawerOrder.sorted(apps, sort, usage)
        val labelOf = DrawerSections.labeler(sort, usage, labels)!!
        return FastScrollMath.sections(sorted.mapIndexed { index, app -> index to labelOf(app) })
    }

    private fun utc(text: String): Long =
        SimpleDateFormat("yyyy-MM-dd", Locale.US).apply { timeZone = TimeZone.getTimeZone("UTC") }.parse(text)!!.time

    @Test
    fun theNameOrdersHaveTheirLetters() {
        assertNull(DrawerSections.labeler(DrawerSort.ALPHA, usage(), labels))
        assertNull(DrawerSections.labeler(DrawerSort.ALPHA_REVERSE, usage(), labels))
    }

    @Test
    fun newestInstalledIsByMonth() {
        val apps = listOf(
            app("Maps", utc("2026-11-03")),
            app("Bank", utc("2026-12-01")),
            app("Camera", utc("2026-12-04")),
            app("Clock", utc("2025-01-20")),
            app("Phone")
        )
        assertEquals(
            listOf(Section("Dec 2026", 0), Section("Nov 2026", 2), Section("Jan 2025", 3), Section("#", 4)),
            sections(apps, DrawerSort.INSTALL_DATE, usage())
        )
    }

    @Test
    fun aMonthReadsInTheDeviceLanguage() {
        val german = SimpleDateFormat("MMM yyyy", Locale.GERMAN).apply { timeZone = TimeZone.getTimeZone("UTC") }
        val inGerman = DrawerSections.Labels({ german.format(Date(it)) }, { "$it+" }, "", FastScrollMath::plainLabel)
        val labelOf = DrawerSections.labeler(DrawerSort.INSTALL_DATE, usage(), inGerman)!!
        assertEquals(german.format(Date(utc("2026-03-10"))), labelOf(app("Maps", utc("2026-03-10"))))
    }

    @Test
    fun launchBandsByTheirLeastCount() {
        assertEquals(100, DrawerSections.launchBand(250))
        assertEquals(100, DrawerSections.launchBand(100))
        assertEquals(50, DrawerSections.launchBand(99))
        assertEquals(20, DrawerSections.launchBand(37))
        assertEquals(10, DrawerSections.launchBand(10))
        assertEquals(5, DrawerSections.launchBand(9))
        assertEquals(1, DrawerSections.launchBand(1))
        assertNull(DrawerSections.launchBand(0))
    }

    @Test
    fun mostOpenedIsByLaunchesThenTheUnopenedByLetter() {
        val maps = app("Maps")
        val bank = app("Bank")
        val camera = app("Camera")
        val zoom = app("Zoom")
        val clock = app("Clock")
        val apps = listOf(maps, bank, camera, zoom, clock)
        val usage = usage(mapOf(maps to 120, bank to 30, camera to 25, zoom to 2))
        assertEquals(
            listOf(Section("100+", 0), Section("20+", 1), Section("1+", 3), Section("C", 4)),
            sections(apps, DrawerSort.MOST_USED, usage)
        )
    }

    @Test
    fun recentlyUsedPutsTheRecentAppsFirst() {
        val maps = app("Maps")
        val bank = app("Bank")
        val camera = app("Camera")
        val zoom = app("Zoom")
        val apps = listOf(maps, bank, camera, zoom)
        val usage = usage(mapOf(maps to 3, bank to 60, camera to 7), recent = listOf(maps, camera))
        assertEquals(
            listOf(Section("Recent", 0), Section("50+", 2), Section("Z", 3)),
            sections(apps, DrawerSort.RECENTLY_USED, usage)
        )
    }

    // A launch from the open drawer moves the usage but not the list: the
    // sections come from the usage the list was sorted by, or the app just
    // opened makes a stray Recent in the letters.
    @Test
    fun sectionsFollowTheUsageTheListWasSortedBy() {
        val maps = app("Maps")
        val bank = app("Bank")
        val calculator = app("Calculator")
        val clock = app("Clock")
        val apps = listOf(maps, bank, calculator, clock)
        val sortedBy = usage(mapOf(maps to 3), recent = listOf(maps))
        val sorted = DrawerOrder.sorted(apps, DrawerSort.RECENTLY_USED, sortedBy)
        val later = usage(mapOf(maps to 3, calculator to 1), recent = listOf(calculator, maps))
        fun sectionsBy(usage: AppUsage): List<Section> {
            val labelOf = DrawerSections.labeler(DrawerSort.RECENTLY_USED, usage, labels)!!
            return FastScrollMath.sections(sorted.mapIndexed { index, app -> index to labelOf(app) })
        }
        assertEquals(listOf(Section("Recent", 0), Section("B", 1), Section("C", 2)), sectionsBy(sortedBy))
        assertEquals(
            listOf(Section("Recent", 0), Section("B", 1), Section("Recent", 2), Section("C", 3)),
            sectionsBy(later)
        )
    }

    // Recently used by the day each recent app was last opened on (#131):
    // Today, This week (the 6 days before), Earlier (no day kept).
    @Test
    fun recentlyUsedIsByTheDayEachWasLastOpened() {
        val today = 20_000L
        val maps = app("Maps")
        val bank = app("Bank")
        val camera = app("Camera")
        val clock = app("Clock")
        val zoom = app("Zoom")
        val apps = listOf(maps, bank, camera, clock, zoom)
        val usage = AppUsage(
            mapOf("pkg.Maps" to 3, "pkg.Bank" to 4, "pkg.Camera" to 2, "pkg.Clock" to 9, "pkg.Zoom" to 60),
            listOf("pkg.Maps", "pkg.Bank", "pkg.Camera", "pkg.Clock"),
            lastOpenedDay = mapOf("pkg.Maps" to today, "pkg.Bank" to today - 1, "pkg.Camera" to today - 6)
        ) { it.packageName }
        val byDay = DrawerSections.Labels(
            labels.month, labels.launches, "Recent", labels.letter,
            today = "Today", thisWeek = "This week", earlier = "Earlier"
        )
        val sorted = DrawerOrder.sorted(apps, DrawerSort.RECENTLY_USED, usage)
        val labelOf = DrawerSections.labeler(DrawerSort.RECENTLY_USED, usage, byDay, today)!!
        assertEquals(
            listOf(Section("Today", 0), Section("This week", 1), Section("Earlier", 3), Section("50+", 4)),
            FastScrollMath.sections(sorted.mapIndexed { index, app -> index to labelOf(app) })
        )
    }

    @Test
    fun aRecentAppWithNoDayEntryGoesByItsRecentTime() {
        // Chrome and Bank were opened before the opens by day were kept (or
        // since Clear launch counts took them); only Maps has a day entry.
        val today = 20_000L
        val maps = app("Maps")
        val chrome = app("Chrome")
        val bank = app("Bank")
        val clock = app("Clock")
        val usage = AppUsage(
            emptyMap(),
            listOf("pkg.Maps", "pkg.Chrome", "pkg.Bank", "pkg.Clock"),
            lastOpenedDay = mapOf("pkg.Maps" to today),
            recentDay = mapOf(
                "pkg.Maps" to today, "pkg.Chrome" to today, "pkg.Bank" to today - 1, "pkg.Clock" to today - 30
            )
        ) { it.packageName }
        val byDay = DrawerSections.Labels(
            labels.month, labels.launches, "Recent", labels.letter,
            today = "Today", thisWeek = "This week", earlier = "Earlier"
        )
        val labelOf = DrawerSections.labeler(DrawerSort.RECENTLY_USED, usage, byDay, today)!!
        assertEquals(
            listOf("Today", "Today", "This week", "Earlier"),
            listOf(maps, chrome, bank, clock).map(labelOf)
        )
        // Recent times alone, before any opens by day, give the sections too.
        val timesOnly = AppUsage(
            emptyMap(), listOf("pkg.Chrome"), recentDay = mapOf("pkg.Chrome" to today - 2)
        ) { it.packageName }
        assertEquals(
            "This week",
            DrawerSections.labeler(DrawerSort.RECENTLY_USED, timesOnly, byDay, today)!!(chrome)
        )
        // The later of the two days counts.
        val both = AppUsage(
            emptyMap(), listOf("pkg.Chrome"),
            lastOpenedDay = mapOf("pkg.Chrome" to today - 3), recentDay = mapOf("pkg.Chrome" to today)
        ) { it.packageName }
        assertEquals("Today", DrawerSections.labeler(DrawerSort.RECENTLY_USED, both, byDay, today)!!(chrome))
    }

    @Test
    fun recencyByDay() {
        val today = 20_000L
        assertEquals(DrawerSections.Recency.TODAY, DrawerSections.recency(today, today))
        assertEquals(DrawerSections.Recency.TODAY, DrawerSections.recency(today + 1, today))
        assertEquals(DrawerSections.Recency.THIS_WEEK, DrawerSections.recency(today - 1, today))
        assertEquals(DrawerSections.Recency.THIS_WEEK, DrawerSections.recency(today - 6, today))
        assertEquals(DrawerSections.Recency.EARLIER, DrawerSections.recency(today - 7, today))
        assertEquals(DrawerSections.Recency.EARLIER, DrawerSections.recency(null, today))
    }
}
