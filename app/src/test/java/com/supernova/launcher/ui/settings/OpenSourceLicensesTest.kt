package com.supernova.launcher.ui.settings

import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

// About > Open-source licenses lists every library the app ships with, read
// against the Gradle files, and shows the bundled license texts readably.
class OpenSourceLicensesTest {

    private val listed = OpenSourceLicenses.libraries.flatMap { it.modules }.toSet()

    // Catalog alias ("androidx-core-ktx", as libs.androidx.core.ktx) to its
    // Maven module, from gradle/libs.versions.toml's [libraries] table.
    private fun catalog(): Map<String, String> {
        val toml = File("../gradle/libs.versions.toml")
        assertTrue(toml.exists(), "run from the app module")
        val entry = Regex("""^([\w-]+)\s*=\s*\{\s*module\s*=\s*"([^"]+)"""")
        return toml.readLines()
            .dropWhile { it.trim() != "[libraries]" }
            .mapNotNull { entry.find(it.trim()) }
            .associate { it.groupValues[1].replace('-', '.').replace('_', '.') to it.groupValues[2] }
    }

    // The modules app/build.gradle.kts puts in the app (release or debug),
    // not the test-only ones.
    private fun shipped(): List<String> {
        val gradle = File("build.gradle.kts")
        assertTrue(gradle.exists(), "run from the app module")
        val aliases = catalog()
        return Regex("""\b(implementation|debugImplementation)\(libs\.([\w.]+)\)""")
            .findAll(gradle.readText())
            .map { aliases[it.groupValues[2]] ?: error("${it.groupValues[2]} not in the version catalog") }
            .toList()
    }

    @Test
    fun everyShippedDependencyIsListed() {
        val shipped = shipped()
        assertTrue(shipped.size >= 10, "found the dependencies block")
        assertEquals(emptyList(), shipped.filterNot { it in listed })
    }

    @Test
    fun testOnlyDependenciesAreNotListed() {
        assertTrue("junit:junit" !in listed)
        assertTrue("org.jetbrains.kotlinx:kotlinx-coroutines-test" !in listed)
    }

    @Test
    fun onlyLeakCanaryAndWhatItPullsInAreDebugOnly() {
        val debug = OpenSourceLicenses.libraries.filter { it.debugOnly }.flatMap { it.modules }
        assertEquals(listOf("com.squareup.leakcanary:leakcanary-android", "com.squareup.curtains:curtains"), debug)
    }

    // BSD 3-Clause asks binaries to reproduce "the above copyright notice",
    // which the bundled text does not carry, so each BSD entry has its own.
    @Test
    fun everyBsdLibraryCarriesItsCopyrightLine() {
        val bsd = OpenSourceLicenses.libraries.filter { it.license == OpenSourceLicenses.License.BSD_3_CLAUSE }
        assertTrue(bsd.isNotEmpty())
        assertTrue(bsd.all { it.copyright != 0 })
        assertTrue("Copyright" !in File("src/main/res/raw/license_bsd_3_clause.txt").readText())
    }

    @Test
    fun noModuleIsListedTwice() {
        val all = OpenSourceLicenses.libraries.flatMap { it.modules }
        assertEquals(all.size, all.toSet().size)
    }

    @Test
    fun everyLicenseTextIsBundled() {
        listOf("license_apache_2_0", "license_bsd_3_clause").forEach {
            val file = File("src/main/res/raw/$it.txt")
            assertTrue(file.exists() && file.length() > 1000, "$it.txt bundled")
        }
        assertEquals(2, OpenSourceLicenses.License.entries.size)
    }

    @Test
    fun reflowJoinsWrappedLinesAndKeepsParagraphs() {
        val text = "   1. Definitions.\n\n      \"License\" shall mean\n      the terms.\r\n\n\nEnd"
        assertEquals("1. Definitions.\n\n\"License\" shall mean the terms.\n\nEnd", OpenSourceLicenses.reflow(text))
    }

    @Test
    fun reflowKeepsBulletsOnTheirOwnLines() {
        val text = "Conditions are met:\n\n    * One\nwrapped.\n    * Two"
        assertEquals("Conditions are met:\n\n* One wrapped.\n* Two", OpenSourceLicenses.reflow(text))
    }

    @Test
    fun reflowedApacheTextHasNoIndentedOrBlankRuns() {
        val text = OpenSourceLicenses.reflow(File("src/main/res/raw/license_apache_2_0.txt").readText())
        assertTrue(text.startsWith("Apache License Version 2.0"))
        assertTrue(text.lines().none { it.startsWith(" ") })
        assertTrue("\n\n\n" !in text)
        assertTrue(text.trimEnd().endsWith("END OF TERMS AND CONDITIONS"))
    }
}
