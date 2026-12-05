package com.supernova.launcher.ui.settings

import com.supernova.launcher.data.LauncherPrefs
import com.supernova.launcher.ui.theme.ColorSpec
import com.supernova.launcher.ui.theme.PaletteRole
import com.supernova.launcher.ui.theme.StyleConfig
import com.supernova.launcher.ui.theme.SurfaceId
import com.supernova.launcher.ui.theme.SurfaceStyle
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull

// The style sheet's Copy to (#95) and its Undo.
class SurfaceStyleCopyTest {

    private val red = ColorSpec(fixed = "#FFE53935")
    private val white = ColorSpec(fixed = "#FFFFFFFF")
    private val tone = ColorSpec(role = PaletteRole.PRIMARY, tone = 40)
    private val radii = List(4) { 8f }

    private fun prefs(vararg styles: Pair<SurfaceId, SurfaceStyle>, dock: Float = 0.6f, drawer: Float = 0.9f) =
        LauncherPrefs(styleConfig = StyleConfig(styles.toMap()).encode(), dockBgOpacity = dock, drawerBgOpacity = drawer)

    private fun LauncherPrefs.style(id: SurfaceId) = StyleConfig.decode(styleConfig).styleFor(id)

    @Test
    fun theFolderColoursAndOpacityGoOnTheTickedSurfacesOnly() {
        val before = prefs(
            SurfaceId.FOLDER to SurfaceStyle(surface = red, text = white, accent = tone, alpha = 0.4f, minContrast = 20),
            SurfaceId.CARDS to SurfaceStyle(cornerRadii = radii)
        )
        val after = SurfaceStyleCopy.copied(before, SurfaceId.FOLDER, listOf(SurfaceId.CARDS, SurfaceId.POPUP))

        val cards = after.style(SurfaceId.CARDS)
        assertEquals(red, cards.surface)
        assertEquals(white, cards.text)
        assertEquals(tone, cards.accent)
        assertEquals(0.4f, cards.alpha)
        // Corners and contrast stay the surface's own.
        assertEquals(radii, cards.cornerRadii)
        assertNull(cards.minContrast)
        // The popup has no opacity of its own to take.
        assertEquals(SurfaceStyle(surface = red, text = white, accent = tone), after.style(SurfaceId.POPUP))
        assertEquals(SurfaceStyle(), after.style(SurfaceId.FEED))
        assertEquals(before.style(SurfaceId.FOLDER), after.style(SurfaceId.FOLDER))
    }

    @Test
    fun theDocksOpacityIsItsPageSettingOnBothSides() {
        val before = prefs(SurfaceId.DOCK to SurfaceStyle(surface = red, text = white), dock = 0.3f)
        val after = SurfaceStyleCopy.copied(before, SurfaceId.DOCK, listOf(SurfaceId.DRAWER, SurfaceId.FOLDER))

        assertEquals(0.3f, after.drawerBgOpacity)
        assertNull(after.style(SurfaceId.DRAWER).alpha)
        assertEquals(red, after.style(SurfaceId.DRAWER).surface)
        assertEquals(0.3f, after.style(SurfaceId.FOLDER).alpha)
        // The dock has no accent, so the targets keep theirs.
        assertEquals(ColorSpec(), after.style(SurfaceId.FOLDER).accent)
        assertEquals(0.3f, after.dockBgOpacity)
    }

    @Test
    fun aColourWithTheSliderLeftAloneGoesToTheDockAtTheOpacityItIsDrawnAt() {
        // The folder's red is drawn solid, though no opacity is stored.
        val before = prefs(SurfaceId.FOLDER to SurfaceStyle(surface = red), dock = 0.8f)
        val after = SurfaceStyleCopy.copied(
            before, SurfaceId.FOLDER, listOf(SurfaceId.DOCK, SurfaceId.DRAWER, SurfaceId.CARDS), shownOpacity = 1f
        )
        assertEquals(1f, after.dockBgOpacity)
        assertEquals(1f, after.drawerBgOpacity)
        assertNull(after.style(SurfaceId.DOCK).alpha)
        // The cards take the same red with no opacity, and so are drawn solid too.
        assertNull(after.style(SurfaceId.CARDS).alpha)
    }

    @Test
    fun aStoredOpacityWinsOverTheDrawnOne() {
        val before = prefs(SurfaceId.FOLDER to SurfaceStyle(surface = red, alpha = 0.4f))
        val after = SurfaceStyleCopy.copied(before, SurfaceId.FOLDER, listOf(SurfaceId.DOCK), shownOpacity = 1f)
        assertEquals(0.4f, after.dockBgOpacity)
    }

    @Test
    fun aSurfaceLeftAtDefaultGivesTheTargetsTheirOwnDefault() {
        val before = prefs(SurfaceId.FOLDER to SurfaceStyle(text = white), dock = 0.2f)
        val after = SurfaceStyleCopy.copied(
            before, SurfaceId.FOLDER, listOf(SurfaceId.DOCK, SurfaceId.CARDS), shownOpacity = 1f
        )
        assertEquals(LauncherPrefs().dockBgOpacity, after.dockBgOpacity)
        assertNull(after.style(SurfaceId.CARDS).alpha)
    }

    @Test
    fun theHomeBackgroundGivesOnlyItsBackground() {
        val before = prefs(
            SurfaceId.HOME to SurfaceStyle(surface = red, alpha = 0.5f),
            SurfaceId.FOLDER to SurfaceStyle(text = white)
        )
        val after = SurfaceStyleCopy.copied(before, SurfaceId.HOME, listOf(SurfaceId.FOLDER))
        assertEquals(SurfaceStyle(surface = red, text = white, alpha = 0.5f), after.style(SurfaceId.FOLDER))
    }

    @Test
    fun undoPutsBackTheTargetsAndKeepsLaterEditsToTheSource() {
        val before = prefs(
            SurfaceId.FOLDER to SurfaceStyle(surface = red, alpha = 0.4f),
            SurfaceId.CARDS to SurfaceStyle(surface = white)
        )
        val targets = listOf(SurfaceId.CARDS, SurfaceId.DRAWER, SurfaceId.FEED)
        val after = SurfaceStyleCopy.copied(before, SurfaceId.FOLDER, targets)
        val edited = after.copy(
            styleConfig = StyleConfig.decode(after.styleConfig)
                .with(SurfaceId.FOLDER, SurfaceStyle(surface = tone)).encode()
        )

        val undone = SurfaceStyleCopy.undone(edited, before, targets)
        assertEquals(SurfaceStyle(surface = white), undone.style(SurfaceId.CARDS))
        assertEquals(SurfaceStyle(), undone.style(SurfaceId.DRAWER))
        assertEquals(SurfaceStyle(), undone.style(SurfaceId.FEED))
        assertEquals(before.drawerBgOpacity, undone.drawerBgOpacity)
        assertEquals(SurfaceStyle(surface = tone), undone.style(SurfaceId.FOLDER))
    }

    @Test
    fun undoOfACopyFromNothingStoredLeavesNothingStored() {
        val before = LauncherPrefs()
        val targets = listOf(SurfaceId.CARDS)
        val after = SurfaceStyleCopy.copied(before, SurfaceId.FOLDER, targets)
        assertEquals("", SurfaceStyleCopy.undone(after, before, targets).styleConfig)
    }

    @Test
    fun theColourPickersPinsStayThroughACopyAndItsUndo() {
        val pinned = StyleConfig(pinnedColors = listOf("#E53935"))
            .with(SurfaceId.FOLDER, SurfaceStyle(surface = red))
        val before = LauncherPrefs(styleConfig = pinned.encode())
        val targets = listOf(SurfaceId.CARDS)
        val after = SurfaceStyleCopy.copied(before, SurfaceId.FOLDER, targets)
        assertEquals(listOf("#E53935"), StyleConfig.decode(after.styleConfig).pinnedColors)
        val undone = SurfaceStyleCopy.undone(after, before, targets)
        assertEquals(before.styleConfig, undone.styleConfig)
    }

    @Test
    fun theChecklistOffersEveryOtherSurface() {
        val targets = SurfaceStyleCopy.targets(SurfaceId.DOCK)
        assertFalse(SurfaceId.DOCK in targets)
        assertEquals(SurfaceId.entries.toSet() - SurfaceId.DOCK, targets.toSet())
    }
}
