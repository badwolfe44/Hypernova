package com.supernova.launcher.ui.theme

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

// The folder's text with no text color set: off the folder's own color, so a
// dark folder in light mode gets light text, or the theme's when the folder
// barely covers what is behind it.
class FolderTextTest {

    private val white = 0xFFFFFFFF.toInt()
    private val dark = Styles.DARK_TEXT

    @Test
    fun aDarkFolderInLightModeGetsLightText() {
        // Light theme: the theme's text is the dark one.
        assertEquals(white, Styles.folderText(0xFF1A2230.toInt(), 1f, dark, white))
        assertEquals(white, Styles.folderText(0xFF2F4A6E.toInt(), 0.6f, dark, white))
    }

    @Test
    fun aLightFolderInDarkModeGetsDarkText() {
        assertEquals(dark, Styles.folderText(0xFFFFFFFF.toInt(), 1f, white, white))
        assertEquals(dark, Styles.folderText(0xFFD6E3FF.toInt(), 0.4f, white, white))
    }

    // Unstyled, the folder is the theme's surface, and its text stays the
    // theme's as before: dark on the light theme's white, white on the dark
    // theme's (or Pure black's) dark surface.
    @Test
    fun theThemesOwnFolderKeepsTheThemesText() {
        assertEquals(dark, Styles.folderText(0xFFFFFFFF.toInt(), 1f, dark, white))
        assertEquals(white, Styles.folderText(0xFF1A2230.toInt(), 1f, white, white))
        assertEquals(white, Styles.folderText(0xFF000000.toInt(), 1f, white, white))
    }

    @Test
    fun aSeeThroughFolderKeepsTheThemesText() {
        assertEquals(dark, Styles.folderText(0xFF000000.toInt(), 0.29f, dark, white))
        assertEquals(white, Styles.folderText(0xFF000000.toInt(), 0.3f, dark, white))
    }

    // A style saved before the picked flag existed decodes as it did: its
    // text colour is still read, so it counts as picked.
    @Test
    fun aStoredTextColourStillDecodes() {
        val raw = """{"surfaces":{"FOLDER":{"text":{"fixed":"#FFE53935"}}}}"""
        val folder = StyleConfig.decode(raw).styleFor(SurfaceId.FOLDER)
        assertEquals("#FFE53935", folder.text.fixed)
        assertTrue(StyleConfig.decode("").styleFor(SurfaceId.FOLDER).text.isDefault)
    }
}
