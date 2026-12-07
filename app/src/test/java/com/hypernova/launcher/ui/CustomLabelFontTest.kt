package com.hypernova.launcher.ui

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream

class CustomLabelFontTest {

    // Only a name this launcher wrote is read: never a path, so a
    // hand-edited backup can't point the label font at another file.
    @Test
    fun onlyItsOwnFileNamesAreRead() {
        assertTrue(CustomLabelFont.isFontName(CustomLabelFont.nameFor(1_733_440_000_000)))
        assertFalse(CustomLabelFont.isFontName(null))
        assertFalse(CustomLabelFont.isFontName(""))
        assertFalse(CustomLabelFont.isFontName("../label_font_1"))
        assertFalse(CustomLabelFont.isFontName("label_font_1/x"))
        assertFalse(CustomLabelFont.isFontName("/system/fonts/Roboto.ttf"))
        assertFalse(CustomLabelFont.isFontName("import.tmp"))
    }

    // A new font deletes the older ones and an import's leftover copy, and
    // nothing else in the folder.
    @Test
    fun leftoversAreTheOtherFontsAndTheTempCopy() {
        val names = listOf("label_font_1", "label_font_2", "import.tmp", "notes.txt")
        assertEquals(listOf("label_font_1", "import.tmp"), CustomLabelFont.leftovers(names, "label_font_2"))
        assertEquals(listOf("label_font_1", "label_font_2", "import.tmp"), CustomLabelFont.leftovers(names, null))
    }

    // Custom without its file (a restore on another phone) reads Default,
    // like it draws; every other font reads as itself.
    @Test
    fun customWithoutItsFileShowsDefault() {
        assertEquals(LabelFont.DEFAULT, CustomLabelFont.shown(LabelFont.CUSTOM, installed = false))
        assertEquals(LabelFont.CUSTOM, CustomLabelFont.shown(LabelFont.CUSTOM, installed = true))
        assertEquals(LabelFont.SERIF, CustomLabelFont.shown(LabelFont.SERIF, installed = false))
    }

    @Test
    fun copyKeepsEveryByteUpToTheCap() {
        val bytes = ByteArray(20_000) { it.toByte() }
        val out = ByteArrayOutputStream()
        assertEquals(20_000L, CustomLabelFont.copyCapped(ByteArrayInputStream(bytes), out, 20_000))
        assertTrue(bytes.contentEquals(out.toByteArray()))
    }

    @Test
    fun copyRefusesTooBigAndEmptyFiles() {
        val tooBig = runCatching {
            CustomLabelFont.copyCapped(ByteArrayInputStream(ByteArray(20_001)), ByteArrayOutputStream(), 20_000)
        }
        assertTrue(tooBig.isFailure)
        val empty = runCatching {
            CustomLabelFont.copyCapped(ByteArrayInputStream(ByteArray(0)), ByteArrayOutputStream(), 20_000)
        }
        assertTrue(empty.isFailure)
    }

    // The font is read from its file once per name, absent included, and a
    // new name (a new font) is read again: binds take it from the cache.
    @Test
    fun aFontIsReadOncePerName() {
        val cache = NameCache<String>()
        val reads = mutableListOf<String>()
        val read: (String) -> String? = { reads += it; if (it == "gone") null else "face:$it" }
        assertEquals("face:label_font_1", cache.get("label_font_1", read))
        assertEquals("face:label_font_1", cache.get("label_font_1", read))
        assertEquals(null, cache.get("gone", read))
        assertEquals(null, cache.get("gone", read))
        assertEquals("face:label_font_2", cache.get("label_font_2", read))
        assertEquals(listOf("label_font_1", "gone", "label_font_2"), reads)
    }
}
