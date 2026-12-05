package com.supernova.launcher.search

import com.supernova.launcher.data.AppKeywords
import com.supernova.launcher.data.AppOverride
import com.supernova.launcher.data.BackupPayload
import com.supernova.launcher.data.LaunchableApp
import com.supernova.launcher.data.LauncherModel
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

// An app's search keywords (#116): what the Edit sheet stores, how search
// and the drawer find an app by them, and older data without them.
class AppKeywordsTest {

    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
    }

    private fun app(label: String, keywords: List<String> = emptyList()) =
        LaunchableApp("com.$label", "com.$label.Main", label, keywords = keywords)

    @Test
    fun typedTextIsSplitTrimmedAndDeduplicated() {
        assertEquals(listOf("bank", "Money"), AppKeywords.parse(" bank , ,Money, BANK ,"))
        assertEquals(emptyList<String>(), AppKeywords.parse(null))
        assertEquals("bank, Money", AppKeywords.normalize("bank,Money,"))
        assertNull(AppKeywords.normalize(" , "))
        assertNull(AppKeywords.normalize(""))
    }

    @Test
    fun aKeywordIsFoundFromItsStartOrAWordStart() {
        val keywords = listOf("Online banking", "money")
        assertTrue(AppMatcher.matchesKeyword(keywords, "bank"))
        assertTrue(AppMatcher.matchesKeyword(keywords, "ONL"))
        assertTrue(AppMatcher.matchesKeyword(keywords, " mon "))
        // Not inside a word, and no typos.
        assertFalse(AppMatcher.matchesKeyword(keywords, "anking"))
        assertFalse(AppMatcher.matchesKeyword(keywords, "monye"))
        assertFalse(AppMatcher.matchesKeyword(keywords, " "))
        assertFalse(AppMatcher.matchesKeyword(emptyList(), "bank"))
    }

    // The drawer keeps its order and lists a keyword hit with the name hits,
    // so a typo-only name hit does not push it out or come in with it.
    @Test
    fun drawerFilterFindsAnAppByKeyword() {
        val bank = app("Lloyds", listOf("bank"))
        val band = app("Bandcamp")
        val tank = app("Tankstelle")
        val items = listOf(band, bank, tank)
        assertEquals(listOf(band, bank), AppMatcher.filter(items, "ban", { it.keywords }) { it.label })
        assertEquals(listOf(bank), AppMatcher.filter(items, "bank", { it.keywords }) { it.label })
        // Without keywords nothing changes.
        assertEquals(listOf(band), AppMatcher.filter(items, "ban") { it.label })
    }

    // Search lists name hits first, then keyword hits, then package hits.
    @Test
    fun keywordHitsRankJustBelowNameHits() {
        val bankApp = app("Lloyds", listOf("bank", "money"))
        val named = app("Bank Notes")
        val launched = app("Starling", listOf("banking"))
        val provider = AppSearchProvider(
            apps = { listOf(bankApp, launched, named) },
            launchCounts = { mapOf(AppSearchProvider.countKey(launched) to 3) }
        )
        val results = provider.search("bank").map { it as SearchResult.App }
        assertEquals(listOf("Bank Notes", "Starling", "Lloyds"), results.map { it.app.label })
        // Nothing of the name to embolden on a keyword hit.
        assertEquals(emptyList<IntRange>(), results.last().highlight)
        assertFalse(results.last().byPackage)
        // An app found by name and keyword shows once.
        val both = AppSearchProvider(apps = { listOf(app("Bank", listOf("bank"))) })
        assertEquals(1, both.search("bank").size)
    }

    @Test
    fun anOverrideWithOnlyKeywordsIsKept() {
        assertTrue(AppOverride().isEmpty())
        assertFalse(AppOverride(searchKeywords = "bank").isEmpty())
    }

    // Overrides saved, and backups written, before keywords existed decode
    // with none.
    @Test
    fun olderDataWithoutKeywordsDecodes() {
        val model = json.decodeFromString<LauncherModel>(
            """{"version":6,"appOverrides":{"0/com.a/com.a.Main":{"customLabel":"A","hideLabel":true}}}"""
        )
        val override = model.appOverrides.getValue("0/com.a/com.a.Main")
        assertEquals(AppOverride(customLabel = "A", hideLabel = true), override)
        assertNull(override.searchKeywords)

        val backup = json.decodeFromString<BackupPayload>(
            """{"version":1,"exportedAtEpochMs":1,
               "model":{"version":6,"appOverrides":{"0/p/c":{"iconShape":"CIRCLE"}}},
               "prefs":{}}"""
        )
        assertNull(backup.model.appOverrides.getValue("0/p/c").searchKeywords)
    }

    // Keywords ride along in a backup with the rest of the override.
    @Test
    fun keywordsRoundTripThroughABackup() {
        val payload = BackupPayload(
            exportedAtEpochMs = 1,
            model = LauncherModel(appOverrides = mapOf("0/p/c" to AppOverride(searchKeywords = "bank, money"))),
            prefs = com.supernova.launcher.data.LauncherPrefs()
        )
        val back = json.decodeFromString<BackupPayload>(json.encodeToString(BackupPayload.serializer(), payload))
        assertEquals("bank, money", back.model.appOverrides.getValue("0/p/c").searchKeywords)
    }

    // The list cache never carries keywords: they come from the override.
    @Test
    fun theAppListCacheLeavesKeywordsOut() {
        val encoded = json.encodeToString(LaunchableApp.serializer(), app("Lloyds", listOf("bank")))
        assertFalse(encoded.contains("keywords"))
        assertEquals(emptyList<String>(), json.decodeFromString<LaunchableApp>(encoded).keywords)
    }
}
