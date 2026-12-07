package com.hypernova.launcher.ui

import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class LabelConfigTest {

    @Test
    fun emptyEncodesToBlankAndDecodesBack() {
        assertEquals("", LabelConfig().encode())
        assertEquals(LabelConfig.EMPTY, LabelConfig.decode(""))
        assertTrue(LabelConfig.decode("").of(LabelContext.DOCK).isEmpty())
    }

    @Test
    fun roundTripsEveryField() {
        val config = LabelConfig()
            .with(LabelContext.DOCK, LabelOverride(size = 10, font = "SERIF"))
            .with(LabelContext.DRAWER, LabelOverride(shadow = true))
            .with(LabelContext.FOLDER, LabelOverride(singleLine = false))
        val decoded = LabelConfig.decode(config.encode())
        assertEquals(config, decoded)
        assertEquals(10, decoded.of(LabelContext.DOCK).size)
        assertEquals("SERIF", decoded.of(LabelContext.DOCK).font)
        assertEquals(true, decoded.of(LabelContext.DRAWER).shadow)
        assertEquals(false, decoded.of(LabelContext.FOLDER).singleLine)
    }

    @Test
    fun desktopContextNeverOverrides() {
        val config = LabelConfig()
            .with(LabelContext.DESKTOP, LabelOverride(size = 18))
        assertTrue(config.of(LabelContext.DESKTOP).isEmpty())
        assertEquals("", config.encode())
    }

    @Test
    fun clearingTheLastOverrideEncodesBlankAgain() {
        val config = LabelConfig()
            .with(LabelContext.FOLDER, LabelOverride(size = 14))
            .with(LabelContext.FOLDER, LabelOverride())
        assertEquals("", config.encode())
    }

    @Test
    fun switchedOffKeepsValuesButDrawsLikeTheDesktop() {
        val config = LabelConfig()
            .with(LabelContext.DOCK, LabelOverride(size = 12, shadow = true, off = true))
        val back = LabelConfig.decode(config.encode())
        assertTrue(back.of(LabelContext.DOCK).isEmpty())
        assertEquals(12, back.stored(LabelContext.DOCK).size)
        val on = back.with(LabelContext.DOCK, back.stored(LabelContext.DOCK).copy(off = false))
        assertEquals(12, on.of(LabelContext.DOCK).size)
    }

    @Test
    fun garbageAndUnknownKeysDecodeSafely() {
        assertEquals(LabelConfig.EMPTY, LabelConfig.decode("not json"))
        val decoded = LabelConfig.decode("""{"dock":{"size":11,"future":"x"},"future":{}}""")
        assertEquals(11, decoded.of(LabelContext.DOCK).size)
    }

    // The custom font's file name came later (#122): a document saved
    // before it reads back with no custom font, as it always drew.
    @Test
    fun documentWithoutCustomFontDecodesToNone() {
        val decoded = LabelConfig.decode("""{"dock":{"size":11}}""")
        assertEquals(null, decoded.customFont)
        assertEquals(11, decoded.of(LabelContext.DOCK).size)
        assertEquals(null, LabelConfig.decode("").customFont)
    }

    // A custom font alone is kept: the document isn't blank any more.
    @Test
    fun customFontAloneRoundTrips() {
        val config = LabelConfig().withCustomFont("label_font_1")
        assertTrue(config.encode().isNotEmpty())
        assertEquals(config, LabelConfig.decode(config.encode()))
        assertEquals("label_font_1", LabelConfig.decode(config.encode()).customFont)
        assertTrue(LabelConfig.decode(config.encode()).of(LabelContext.DOCK).isEmpty())
    }

    // An older version reads a document with the new key and keeps every
    // override it knows; the key it doesn't know is skipped.
    @Test
    fun olderReaderSkipsTheCustomFont() {
        val raw = LabelConfig()
            .with(LabelContext.DRAWER, LabelOverride(size = 13, font = "CUSTOM"))
            .withCustomFont("label_font_2")
            .encode()
        val older = Json { ignoreUnknownKeys = true }.decodeFromString(OlderLabelConfig.serializer(), raw)
        assertEquals(13, older.drawer.size)
        assertEquals("CUSTOM", older.drawer.font)
        assertEquals(LabelFont.DEFAULT, LabelFont.fromName("NOT_KNOWN_YET"))
    }

    // Removing the custom font puts every override that drew with it back
    // to Default and leaves the others as they were.
    @Test
    fun removingTheCustomFontResetsItsOverrides() {
        val config = LabelConfig()
            .with(LabelContext.DOCK, LabelOverride(font = "CUSTOM", size = 12))
            .with(LabelContext.FOLDER, LabelOverride(font = "SERIF"))
            .withCustomFont("label_font_3")
        val removed = config.withCustomFont(null)
        assertEquals(null, removed.customFont)
        assertEquals("DEFAULT", removed.stored(LabelContext.DOCK).font)
        assertEquals(12, removed.stored(LabelContext.DOCK).size)
        assertEquals("SERIF", removed.stored(LabelContext.FOLDER).font)
        assertEquals("", LabelConfig().withCustomFont("label_font_4").withCustomFont(null).encode())
    }

    // The document as versions before #122 declared it.
    @Serializable
    private data class OlderLabelConfig(
        val dock: LabelOverride = LabelOverride(),
        val drawer: LabelOverride = LabelOverride(),
        val folder: LabelOverride = LabelOverride()
    )
}
