package com.hypernova.launcher.ui.settings

import com.hypernova.launcher.data.BackupPayload
import com.hypernova.launcher.data.LauncherPrefs
import com.hypernova.launcher.ui.theme.ColorSpec
import com.hypernova.launcher.ui.theme.StyleConfig
import com.hypernova.launcher.ui.theme.SurfaceId
import com.hypernova.launcher.ui.theme.SurfaceStyle
import kotlinx.serialization.json.Json
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

// The colour picker's pinned colours (#95), kept in the style settings.
class PinnedColorsTest {

    private val red = 0xFFE53935.toInt()
    private val blue = 0xFF1E88E5.toInt()
    private val folder = SurfaceStyle(surface = ColorSpec(fixed = "#FFE53935"))

    // Style settings saved before pins existed, and a backup holding them,
    // read as no pins and keep their surfaces.
    @Test
    fun styleSettingsWithoutTheKeyHaveNoPins() {
        val old = """{"surfaces":{"FOLDER":{"surface":{"fixed":"#FFE53935"}}}}"""
        val config = StyleConfig.decode(old)
        assertEquals(emptyList(), config.pinnedColors)
        assertEquals(emptyList(), PinnedColors.of(config))
        assertEquals(folder, config.styleFor(SurfaceId.FOLDER))
        assertEquals(emptyList(), PinnedColors.of(StyleConfig.decode("")))

        val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }
        val backup = """
            {"version":1,"exportedAtEpochMs":1,
             "model":{"version":5,"items":[],"pageCount":1,"defaultPage":0},
             "prefs":{"styleConfig":"${old.replace("\"", "\\\"")}"}}
        """.trimIndent()
        val restored = json.decodeFromString(BackupPayload.serializer(), backup)
        assertEquals(emptyList(), PinnedColors.of(StyleConfig.decode(restored.prefs.styleConfig)))
    }

    @Test
    fun pinsRideInABackupWithTheStyleSettings() {
        val prefs = LauncherPrefs(styleConfig = PinnedColors.into(StyleConfig(), listOf(red)).encode())
        val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }
        val restored = json.decodeFromString(
            LauncherPrefs.serializer(), json.encodeToString(LauncherPrefs.serializer(), prefs)
        )
        assertEquals(listOf(red), PinnedColors.of(StyleConfig.decode(restored.styleConfig)))
    }

    // Nothing stored still writes nothing: no pins, no surfaces, "".
    @Test
    fun noPinsAndNoStylesStillEncodeAsNothing() {
        assertEquals("", StyleConfig().encode())
        assertEquals("", PinnedColors.into(StyleConfig(), emptyList()).encode())
        val styled = StyleConfig().with(SurfaceId.FOLDER, folder).encode()
        assertEquals(false, "pinnedColors" in styled)
    }

    @Test
    fun pinsComeBackInOrderAndOutliveStyleEdits() {
        val pins = PinnedColors.pinned(PinnedColors.pinned(emptyList(), red)!!, blue)!!
        var config = PinnedColors.into(StyleConfig(), pins)
        assertEquals(listOf("#E53935", "#1E88E5"), config.pinnedColors)

        config = config.with(SurfaceId.FOLDER, folder).with(SurfaceId.FOLDER, SurfaceStyle())
        val read = StyleConfig.decode(config.encode())
        assertEquals(listOf(red, blue), PinnedColors.of(read))
        assertEquals(SurfaceStyle(), read.styleFor(SurfaceId.FOLDER))
    }

    @Test
    fun aPinIsOpaqueAndOnlyOnce() {
        assertEquals(listOf(red), PinnedColors.pinned(listOf(red), red and 0x00FFFFFF))
    }

    @Test
    fun unpinningTakesOnlyThatColour() {
        assertEquals(listOf(blue), PinnedColors.unpinned(listOf(red, blue), red))
    }

    @Test
    fun entriesThatAreNotColoursAreSkipped() {
        val config = StyleConfig(pinnedColors = listOf("#E53935", "", "zz", "#12345", "1E88E5", "#e53935"))
        assertEquals(listOf(red, blue), PinnedColors.of(config))
    }

    @Test
    fun aFullListRefusesAnotherPin() {
        val full = List(PinnedColors.MAX) { 0xFF000000.toInt() or it }
        assertNull(PinnedColors.pinned(full, red))
        assertEquals(full, PinnedColors.pinned(full, 0xFF000003.toInt()))
    }

    @Test
    fun recentLeavesOutThePinnedOnes() {
        assertEquals(listOf(blue), PinnedColors.recentWithout(listOf(red, blue), listOf(red)))
        assertEquals(listOf(red, blue), PinnedColors.recentWithout(listOf(red, blue), emptyList()))
    }

    // A pin changes nothing drawn, so a bind's signature doesn't see it;
    // a surface's style still does.
    @Test
    fun aPinLeavesTheDrawnKeyAlone() {
        val styled = StyleConfig().with(SurfaceId.FOLDER, folder)
        val pinned = PinnedColors.into(styled, listOf(red))
        assertEquals(StyleConfig.drawnKey(styled.encode()), StyleConfig.drawnKey(pinned.encode()))
        assertEquals("", StyleConfig.drawnKey(PinnedColors.into(StyleConfig(), listOf(blue)).encode()))
        val restyled = pinned.with(SurfaceId.FOLDER, SurfaceStyle(surface = ColorSpec(fixed = "#FF1E88E5")))
        kotlin.test.assertNotEquals(StyleConfig.drawnKey(pinned.encode()), StyleConfig.drawnKey(restyled.encode()))
    }
}
