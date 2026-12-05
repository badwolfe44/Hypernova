package com.supernova.launcher.search

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

// The forgiving matcher behind the search window, checked against "pla":
// Play Store, Play Console, Olauncher and Pro Launcher all match, each for
// a different reason.
class AppMatcherTest {

    private fun ranges(label: String, query: String): List<IntRange>? =
        AppMatcher.match(label, query)?.ranges

    private fun tier(label: String, query: String): Int? = AppMatcher.match(label, query)?.tier

    @Test
    fun prefixOfTheLabelIsTheBestTier() {
        assertEquals(AppMatcher.TIER_PREFIX, tier("Play Store", "pla"))
        assertEquals(listOf(0 until 3), ranges("Play Store", "pla"))
    }

    @Test
    fun prefixOfALaterWord() {
        assertEquals(AppMatcher.TIER_WORD_PREFIX, tier("Google Calendar", "cal"))
        assertEquals(listOf(7 until 10), ranges("Google Calendar", "cal"))
    }

    @Test
    fun substringInsideAWord() {
        assertEquals(AppMatcher.TIER_SUBSTRING, tier("LocalSend", "cal"))
        assertEquals(listOf(2 until 5), ranges("LocalSend", "cal"))
    }

    @Test
    fun runsAcrossWordStarts() {
        assertEquals(AppMatcher.TIER_LOOSE, tier("Pro Launcher", "pla"))
        assertEquals(listOf(0 until 1, 4 until 6), ranges("Pro Launcher", "pla"))
        // Initials, the old rule, are the one-letter case of this.
        assertEquals(listOf(0 until 1, 8 until 9), ranges("YouTube Music", "ym"))
        // A greedy first run would eat "pl" and strand the "a"; it backtracks.
        assertEquals(listOf(0 until 1, 4 until 6), ranges("Plx Launcher", "pla"))
    }

    @Test
    fun oneTypoIsForgiven() {
        assertEquals(AppMatcher.TIER_TYPO, tier("Olauncher", "pla"))
        assertEquals(listOf(0 until 3), ranges("Olauncher", "pla"))
        assertEquals(listOf(0 until 3), ranges("Calendar", "cla"))
        // One letter too many: with nothing to substitute against, the
        // extra letter is dropped.
        assertEquals(listOf(0 until 4), ranges("Maps", "mapsx"))
        // A skipped letter: the whole word the query spelled around it.
        assertEquals(listOf(0 until 6), ranges("Chrome", "chome"))
    }

    @Test
    fun typosNeedThreeLettersAndTwoAreTooMany() {
        assertNull(AppMatcher.match("Olauncher", "pl"))
        // Dropping a letter from a three-letter query would leave two.
        assertNull(AppMatcher.match("Zeta Launcher", "pla"))
        assertNull(AppMatcher.match("Olauncher", "xya"))
        assertNull(AppMatcher.match("Chrome", "xyz"))
    }

    @Test
    fun filterKeepsTyposOnlyWhenNothingMatchesBetter() {
        val labels = listOf("Calculator", "Calendar", "Olauncher")
        assertEquals(listOf("Calculator"), AppMatcher.filter(labels, "calc") { it })
        assertEquals(listOf("Olauncher"), AppMatcher.filter(listOf("Olauncher", "Chrome"), "pla") { it })
    }

    @Test
    fun caseAndWhitespaceDoNotMatter() {
        assertTrue(AppMatcher.matches("Play Store", "  PLA "))
        assertNull(AppMatcher.match("Play Store", "   "))
    }

    @Test
    fun providerRanksByTierThenLaunchesThenName() {
        val apps = listOf("Olauncher", "Play Console", "Play Store", "Pro Launcher").map {
            com.supernova.launcher.data.LaunchableApp("com.$it", "com.$it.Main", it)
        }
        val store = apps[2]
        val provider = AppSearchProvider(
            apps = { apps },
            launchCounts = { mapOf(AppSearchProvider.countKey(store) to 5) }
        )
        val results = provider.search("pla").map { it as SearchResult.App }
        assertEquals(
            listOf("Play Store", "Play Console", "Olauncher", "Pro Launcher"),
            results.map { it.app.label }
        )
        assertEquals(listOf(0 until 1, 4 until 6), results.last().highlight)
    }

    // B145: an accented label is found without the accent, and the other way
    // round, even when an unaccented label matches too.
    @Test
    fun accentsDoNotMatter() {
        assertTrue(AppMatcher.matches("Café Bazaar", "cafe"))
        assertTrue(AppMatcher.matches("Cafeteria", "café"))
        assertEquals(listOf("Café Bazaar", "Cafeteria"), AppMatcher.filter(listOf("Café Bazaar", "Cafeteria"), "cafe") { it })
        assertEquals(listOf(5 until 10), AppMatcher.match("Moje Pošta", "posta")?.ranges)
    }

    @Test
    fun foldKeepsOneCharacterPerCharacter() {
        assertEquals("istanbul", AppMatcher.fold("İstanbul"))
        assertEquals(4, AppMatcher.fold("Ñaño").length)
        // A Hangul syllable decomposes into letters, not marks: it stays.
        assertEquals("한글", AppMatcher.fold("한글"))
    }

    // #31: a name in another script is found by its Latin form, fixed here
    // since the platform transliterator is not on the JVM.
    @Test
    fun latinFormFindsANameInAnotherScript() {
        assertEquals(AppMatcher.TIER_PREFIX, AppMatcher.match("微信", "wei", "wei xin")?.tier)
        // Whole pinyin and its initials run across the syllables.
        assertEquals(AppMatcher.TIER_LOOSE, AppMatcher.match("微信", "weixin", "wei xin")?.tier)
        assertEquals(AppMatcher.TIER_LOOSE, AppMatcher.match("微信", "wx", "wei xin")?.tier)
        assertEquals(AppMatcher.TIER_WORD_PREFIX, AppMatcher.match("微信", "xin", "wei xin")?.tier)
        assertEquals(AppMatcher.TIER_PREFIX, AppMatcher.match("Телеграм", "TELE", "Telegram")?.tier)
        // Its letters are not the label's: nothing to embolden.
        assertEquals(emptyList<IntRange>(), AppMatcher.match("微信", "wei", "wei xin")?.ranges)
        assertNull(AppMatcher.match("微信", "qq", "wei xin"))
        assertNull(AppMatcher.match("微信", "wei", null))
    }

    @Test
    fun theNameItselfStillComesFirst() {
        // Typed in its own script, the name matches as always, bolded.
        assertEquals(listOf(0 until 1), AppMatcher.match("微信", "微", "wei xin")?.ranges)
    }

    @Test
    fun warmedLatinFormsAreUsedByTheDrawerFilter() {
        LatinNames.clear()
        try {
            val fixed = mapOf("微 信" to "wēi xìn", "Телеграм" to "Telegram", "カメラ" to "kamera")
            LatinNames.warm(listOf("微信", "Телеграм", "カメラ", "Chrome")) { fixed[it] }
            assertEquals("wēi xìn", LatinNames.of(AppMatcher.fold("微信")))
            // The drawer matches lower-cased labels: the key is the folded one.
            assertEquals("Telegram", LatinNames.of(AppMatcher.fold("телеграм")))
            assertNull(LatinNames.of("chrome"))
            val labels = listOf("Chrome", "Телеграм", "微信", "カメラ")
            assertEquals(listOf("微信"), AppMatcher.filter(labels, "wx") { it })
            assertEquals(listOf("Телеграм"), AppMatcher.filter(labels, "teleg") { it })
            assertEquals(listOf("カメラ"), AppMatcher.filter(labels, "kame") { it })
        } finally {
            LatinNames.clear()
        }
    }

    @Test
    fun onlyNamesInAnotherScriptAreTransliterated() {
        assertTrue(LatinNames.needsLatin("微信"))
        assertTrue(LatinNames.needsLatin("Телеграм"))
        assertTrue(LatinNames.needsLatin("WeChat 微信"))
        assertEquals(false, LatinNames.needsLatin("Café Bazaar"))
        assertEquals(false, LatinNames.needsLatin("2048 & 1+1"))
        assertEquals("微 信", LatinNames.spaceHan("微信"))
        assertEquals("QQ 音 乐", LatinNames.spaceHan("QQ音乐"))
        assertEquals("微 信 Lite", LatinNames.spaceHan("微信Lite"))
        assertEquals("WeChat 微 信", LatinNames.spaceHan("WeChat 微信"))
        assertEquals("wei xin", LatinNames.tidy("  wei   xin "))
    }

    @Test
    fun theHanPartOfAMixedNameIsFoundByItsPinyin() {
        LatinNames.clear()
        try {
            val fixed = mapOf("QQ 音 乐" to "QQ yīn lè")
            assertTrue(LatinNames.warm(listOf("QQ音乐")) { fixed[it] })
            for (query in listOf("yinle", "yl", "qqyl", "qqyin")) {
                assertNotNull(query, AppMatcher.match("QQ音乐", query))
            }
        } finally {
            LatinNames.clear()
        }
    }

    @Test
    fun softAndHardSignsDoNotBreakTheLatinForm() {
        assertEquals("alfa-bank", LatinNames.tidy("al'fa-bank"))
        assertEquals("obem", LatinNames.tidy("ob\"em"))
        assertEquals("tinkoff", LatinNames.tidy("tinʹkoff"))
        LatinNames.clear()
        try {
            LatinNames.warm(listOf("Альфа-Банк", "Тинькофф")) {
                mapOf("Альфа-Банк" to "Al'fa-Bank", "Тинькофф" to "Tin'koff")[it]
            }
            val labels = listOf("Альфа-Банк", "Тинькофф")
            assertEquals(listOf("Альфа-Банк"), AppMatcher.filter(labels, "alfab") { it })
            assertEquals(AppMatcher.TIER_PREFIX, AppMatcher.match("Альфа-Банк", "alfa")?.tier)
            assertEquals(AppMatcher.TIER_PREFIX, AppMatcher.match("Тинькофф", "tinkoff")?.tier)
        } finally {
            LatinNames.clear()
        }
    }

    @Test
    fun theDrawersLowerCasedLabelFindsTheLatinFormToo() {
        LatinNames.clear()
        try {
            LatinNames.warm(listOf("ΚΑΙΡΟΣ")) { if (it == "ΚΑΙΡΟΣ") "KAIROS" else null }
            // The drawer passes label.lowercase(), with its final sigma.
            assertEquals("καιρος", "ΚΑΙΡΟΣ".lowercase())
            assertNotNull(AppMatcher.match("ΚΑΙΡΟΣ".lowercase(), "kairos"))
            assertNotNull(AppMatcher.match("ΚΑΙΡΟΣ", "kairos"))
        } finally {
            LatinNames.clear()
        }
    }

    @Test
    fun warmSaysWhetherAnythingNewCameOut() {
        LatinNames.clear()
        try {
            assertEquals(false, LatinNames.warm(listOf("Chrome")) { "Chrome" })
            assertTrue(LatinNames.warm(listOf("微信")) { "wei xin" })
            assertEquals(false, LatinNames.warm(listOf("微信")) { "wei xin" })
        } finally {
            LatinNames.clear()
        }
    }

    @Test
    fun aMissingTransliteratorLeavesNamesAsTheyAre() {
        LatinNames.clear()
        try {
            LatinNames.warm(listOf("微信")) { null }
            assertNull(LatinNames.of(AppMatcher.fold("微信")))
            assertNull(AppMatcher.match("微信", "wei"))
        } finally {
            LatinNames.clear()
        }
    }
}
