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
}
