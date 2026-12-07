package com.hypernova.launcher.search

import com.hypernova.launcher.data.LaunchableApp
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AppSearchProviderPackageTest {

    private fun app(label: String, pkg: String) = LaunchableApp(pkg, "$pkg.Main", label)

    private val photos = app("Photos", "com.google.android.apps.photos")
    private val maps = app("Maps", "com.google.android.apps.maps")
    private val calc = app("Calculator", "com.android.calculator2")
    private val olauncher = app("Olauncher", "app.olauncher")
    private val all = listOf(photos, maps, calc, olauncher)

    private fun labels(provider: AppSearchProvider, query: String) =
        provider.search(query).map { (it as SearchResult.App).app.label }

    // A dotted query finds apps whose package name holds it, by name order.
    @Test
    fun aDottedQueryFindsAppsByPackageName() {
        val provider = AppSearchProvider(apps = { all })
        assertEquals(listOf("Maps", "Photos"), labels(provider, "google.android"))
        assertEquals(listOf("Calculator"), labels(provider, "android.calculator"))
    }

    // Case and surrounding spaces do not matter, as for a name.
    @Test
    fun caseAndSpacesDoNotMatter() {
        val provider = AppSearchProvider(apps = { all })
        assertEquals(listOf("Maps", "Photos"), labels(provider, "  GOOGLE.Android "))
    }

    // Without a dot the package names are never looked at, so ordinary typing
    // gets no extra hits: "google" is in two packages but in no name.
    @Test
    fun aQueryWithoutADotNeverSearchesPackages() {
        val provider = AppSearchProvider(apps = { all })
        assertTrue(provider.search("google").isEmpty())
        assertEquals(listOf("Calculator"), labels(provider, "calc"))
    }

    // A dot with nothing around it is not a package fragment.
    @Test
    fun dotsAloneMatchNothing() {
        val provider = AppSearchProvider(apps = { all })
        assertFalse(AppSearchProvider.matchesPackages("."))
        assertFalse(AppSearchProvider.matchesPackages("a."))
        assertFalse(AppSearchProvider.matchesPackages("google"))
        assertTrue(AppSearchProvider.matchesPackages("a.b"))
        assertTrue(provider.search(".").isEmpty())
        assertTrue(provider.search("a.").isEmpty())
    }

    // Name matches stay first, and an app found both ways is listed once.
    @Test
    fun nameMatchesComeFirstAndNothingRepeats() {
        val named = app("a.b tool", "x.y")
        val byPackage = app("Other", "com.a.b")
        val both = app("Com.a.b helper", "com.a.b.helper")
        val provider = AppSearchProvider(apps = { listOf(byPackage, named, both) })
        val found = labels(provider, "a.b")
        assertEquals("a.b tool", found.first())
        assertEquals(found.toSet().size, found.size)
        assertEquals(setOf("a.b tool", "Other", "Com.a.b helper"), found.toSet())
        // Found by name, it stays ahead of the one found by package alone.
        assertTrue(found.indexOf("Com.a.b helper") < found.indexOf("Other"))
    }

    // Among package-only hits the most launched comes first.
    @Test
    fun packageHitsRankByLaunchesThenName() {
        val provider = AppSearchProvider(
            apps = { all },
            launchCounts = { mapOf(AppSearchProvider.countKey(photos) to 3) }
        )
        assertEquals(listOf("Photos", "Maps"), labels(provider, "google.android"))
    }

    // A package hit has no name letters to embolden.
    @Test
    fun aPackageHitHasNoHighlight() {
        val provider = AppSearchProvider(apps = { all })
        assertTrue(provider.search("google.android").all { (it as SearchResult.App).highlight.isEmpty() })
    }

    // Only an app found by its package name alone is marked so, for the
    // window to show that name; one found by its name shows as before.
    @Test
    fun onlyPackageHitsAreMarked() {
        val named = app("a.b tool", "x.y")
        val byPackage = app("Other", "com.a.b")
        val provider = AppSearchProvider(apps = { listOf(byPackage, named) })
        val found = provider.search("a.b").map { it as SearchResult.App }
        assertEquals(listOf(false, true), found.map { it.byPackage })
        assertEquals(listOf("a.b tool", "Other"), found.map { it.app.label })
        assertFalse((provider.search("tool").single() as SearchResult.App).byPackage)
    }

    // The part of the package name to embolden: the query, ignoring case
    // and the spaces around it.
    @Test
    fun thePackageMatchIsTheQuery() {
        val pkg = "com.google.android.apps.maps"
        assertEquals(4 until 18, AppSearchProvider.packageMatch(pkg, "google.android"))
        assertEquals(4 until 18, AppSearchProvider.packageMatch(pkg, " GOOGLE.Android "))
        assertEquals(null, AppSearchProvider.packageMatch(pkg, "org.example"))
        assertEquals(null, AppSearchProvider.packageMatch(pkg, "   "))
    }

    // Package-name rows take a grid row's place, never add one: with one
    // row of five, a lone package hit is a row, but a full row stays tiles.
    @Test
    fun packageRowsNeverAddALine() {
        assertEquals(1, AppSearchProvider.packageRows(names = 0, packages = 1, columns = 5))
        assertEquals(0, AppSearchProvider.packageRows(names = 0, packages = 5, columns = 5))
        assertEquals(0, AppSearchProvider.packageRows(names = 4, packages = 1, columns = 5))
        assertEquals(0, AppSearchProvider.packageRows(names = 0, packages = 10, columns = 5))
        assertEquals(1, AppSearchProvider.packageRows(names = 5, packages = 1, columns = 5))
        assertEquals(0, AppSearchProvider.packageRows(names = 5, packages = 2, columns = 5))
        assertEquals(0, AppSearchProvider.packageRows(names = 3, packages = 0, columns = 5))
        // Whatever the split, never more lines than the tiles alone took.
        for (cols in 1..7) for (names in 0..10) for (pkgs in 0..10) {
            val k = AppSearchProvider.packageRows(names, pkgs, cols)
            val tiles = names + pkgs - k
            assertTrue(k in 0..pkgs)
            assertTrue((tiles + cols - 1) / cols + k <= (names + pkgs + cols - 1) / cols)
        }
    }

    // The window shows two rows, however many packages match.
    @Test
    fun theResultsAreCapped() {
        val many = (1..15).map { app("App $it", "org.example.app$it") }
        val provider = AppSearchProvider(apps = { many })
        assertEquals(AppSearchProvider.MAX_RESULTS, provider.search("org.example").size)
    }
}
