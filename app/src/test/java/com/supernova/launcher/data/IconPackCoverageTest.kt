package com.supernova.launcher.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class IconPackCoverageTest {

    private fun app(pkg: String, cls: String, label: String = pkg, serial: Long = 0L) =
        LaunchableApp(packageName = pkg, className = cls, label = label, userSerial = serial)

    private val entries = mapOf(
        "com.android.chrome" to listOf("com.android.chrome/com.google.android.apps.chrome.Main" to "chrome"),
        "com.whatsapp" to listOf("com.whatsapp/com.whatsapp.Main" to "whatsapp"),
        // Listed, but the pack doesn't ship the drawable.
        "com.example.broken" to listOf("com.example.broken/.Main" to "broken")
    )
    private val shipped = setOf("chrome", "whatsapp")

    private fun coverage(apps: List<LaunchableApp>, calendars: Set<String> = emptySet()) =
        IconPackCoverage.of(apps, entries, calendars) { it in shipped }

    @Test
    fun countsCoveredAndListsTheRestInOrder() {
        val result = coverage(
            listOf(
                app("com.android.chrome", "com.google.android.apps.chrome.Main", "Chrome"),
                app("com.example.notes", "com.example.notes.Main", "Notes"),
                app("com.whatsapp", "com.whatsapp.Main", "WhatsApp"),
                app("com.example.weather", "com.example.weather.Main", "Weather")
            )
        )
        assertEquals(4, result.total)
        assertEquals(2, result.covered)
        assertEquals(listOf("Notes", "Weather"), result.missing.map { it.label })
    }

    @Test
    fun aRenamedActivityIsCoveredByItsPackage() {
        // As the applied pack draws it: the package's entry stands in.
        val result = coverage(listOf(app("com.whatsapp", "com.whatsapp.HomeActivity")))
        assertEquals(1, result.covered)
    }

    @Test
    fun anEntryWhoseDrawableIsMissingDoesNotCover() {
        val result = coverage(listOf(app("com.example.broken", "com.example.broken.Main")))
        assertEquals(0, result.covered)
        assertEquals(1, result.missing.size)
    }

    @Test
    fun aCalendarEntryCovers() {
        val result = coverage(
            listOf(app("com.example.cal", "com.example.cal.Main")),
            calendars = setOf("com.example.cal/com.example.cal.Main")
        )
        assertEquals(1, result.covered)
    }

    @Test
    fun aWorkCopyCountsOnce() {
        val result = coverage(
            listOf(
                app("com.example.notes", "com.example.notes.Main", serial = 0L),
                app("com.example.notes", "com.example.notes.Main", serial = 10L)
            )
        )
        assertEquals(1, result.total)
        assertEquals(1, result.missing.size)
    }

    @Test
    fun aMergedRowStandsForEveryProfilesCopy() {
        // One row for both copies, so an icon picked there reaches both.
        val personal = app("com.example.notes", "com.example.notes.Main", serial = 0L)
        val work = app("com.example.notes", "com.example.notes.Main", serial = 10L)
        val chrome = app("com.android.chrome", "com.google.android.apps.chrome.Main")
        val result = coverage(listOf(personal, chrome, work))
        assertEquals(listOf(personal, work), result.copiesOf(result.missing.single()))
        // An app the count never saw is its own only copy.
        val other = app("com.example.other", "com.example.other.Main")
        assertEquals(listOf(other), result.copiesOf(other))
    }

    @Test
    fun noAppsIsNothingMissing() {
        val result = coverage(emptyList())
        assertEquals(0, result.total)
        assertEquals(0, result.covered)
    }

    @Test
    fun theComponentsOwnEntryWinsOverThePackages() {
        val list = listOf(
            "com.x/com.x.Old" to "x_old",
            "com.x/com.x.Main" to "x_main",
            "com.x/com.x.Main" to "x_main_later"
        )
        assertEquals("x_main_later", IconPackCoverage.drawableFor(list, "com.x/com.x.Main"))
        assertEquals("x_old", IconPackCoverage.drawableFor(list, "com.x/com.x.Renamed"))
        assertNull(IconPackCoverage.drawableFor(emptyList(), "com.x/com.x.Main"))
    }
}
