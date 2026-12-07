package com.hypernova.launcher.data

import org.junit.Assert.assertEquals
import org.junit.Test

class IconExporterTest {

    private fun name(
        label: String,
        pkg: String = "com.example.app",
        taken: MutableSet<String> = mutableSetOf(),
        suffix: String = ""
    ) = IconExporter.drawableName(label, pkg, taken, suffix)

    @Test
    fun labelsBecomeResourceNames() {
        assertEquals("google_maps", name("Google Maps"))
        assertEquals("brave", name("Brave!"))
        assertEquals("digital_wellbeing_parental_controls", name("Digital Wellbeing & parental controls"))
    }

    @Test
    fun namesStartWithALetter() {
        assertEquals("app_1password", name("1Password"))
        assertEquals("app_2048", name("2048"))
    }

    @Test
    fun javaKeywordsAreNeverNames() {
        assertEquals("app_switch", name("Switch"))
        assertEquals("app_new", name("New"))
        assertEquals("app_true", name("TRUE"))
        // Only a whole name is reserved.
        assertEquals("switch_access", name("Switch Access"))
    }

    @Test
    fun labelsWithoutLatinLettersUseThePackage() {
        assertEquals("hotstar", name("हॉटस्टार", pkg = "in.startv.hotstar"))
        assertEquals("app_123", name("…", pkg = "com.example.123"))
    }

    @Test
    fun repeatsGetASuffix() {
        val taken = mutableSetOf<String>()
        assertEquals("calculator", name("Calculator", taken = taken))
        assertEquals("calculator_2", name("Calculator", taken = taken))
        assertEquals("calculator_3", name("calculator", taken = taken))
    }

    @Test
    fun aSuffixGoesBeforeTheNumber() {
        val taken = mutableSetOf("calculator")
        assertEquals("calculator_work", name("Calculator", taken = taken, suffix = "_work"))
        assertEquals("calculator_work_2", name("Calculator", taken = taken, suffix = "_work"))
        assertEquals("app_switch_work", name("Switch", taken = taken, suffix = "_work"))
    }

    // As shown: personal apps first, then work apps named "_work", no
    // private space app, and each component mapped once.
    @Test
    fun asShownPlanPutsWorkAppsAfterAndMapsEachComponentOnce() {
        val apps = listOf(
            LaunchableApp("com.a", "com.a.Main", "Alpha", userSerial = 10L, work = true),
            LaunchableApp("com.a", "com.a.Main", "Alpha"),
            LaunchableApp("com.b", "com.b.Main", "Beta", userSerial = 11L, privateSpace = true),
            LaunchableApp("com.c", "com.c.Main", "Gamma", userSerial = 10L, work = true),
            LaunchableApp("com.d", "com.d.Main", "Delta")
        )
        val plan = IconExporter.asShownPlan(apps)
        assertEquals(
            listOf("alpha" to true, "delta" to true, "alpha_work" to false, "gamma_work" to true),
            plan.map { it.name to it.inFilter }
        )
        assertEquals(listOf(false, false, true, true), plan.map { it.app.work })
    }

    // A clone profile's copy (not work) shares the component: it gets its
    // own file but no second appfilter line.
    @Test
    fun asShownPlanNumbersACloneAndLeavesItOutOfTheFilter() {
        val plan = IconExporter.asShownPlan(
            listOf(
                LaunchableApp("com.a", "com.a.Main", "Alpha"),
                LaunchableApp("com.a", "com.a.Main", "Alpha", userSerial = 12L)
            )
        )
        assertEquals(listOf("alpha" to true, "alpha_2" to false), plan.map { it.name to it.inFilter })
    }
}
