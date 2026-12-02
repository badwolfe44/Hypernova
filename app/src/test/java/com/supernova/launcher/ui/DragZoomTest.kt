package com.supernova.launcher.ui

import com.supernova.launcher.data.LauncherPrefs
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class DragZoomTest {

    private val eps = 0.01f

    // Where the grid's top and bottom land under a fit, scaled about the
    // pager's top (pivotY 0).
    private fun landed(fit: DragZoom.Fit, pagerTop: Float, y: Float) =
        pagerTop + fit.translationY + (y - pagerTop) * fit.scale

    // A phone: the page from the status bar to the dock, the bar's foot well
    // inside the top row.
    @Test
    fun thePageShrinksToFourFifthsBelowTheBar() {
        val fit = DragZoom.fit(pagerTop = 0f, gridTop = 160f, gridBottom = 1850f, clearTop = 280f)
        assertEquals(DragZoom.PREFERRED_SCALE, fit.scale, eps)
        val top = landed(fit, 0f, 160f)
        val bottom = landed(fit, 0f, 1850f)
        assertTrue("top row clears the bar", top >= 280f - eps)
        assertTrue("bottom stays above where it was", bottom <= 1850f + eps)
        // Centred in the room between the bar and the grid's own bottom.
        assertEquals(top - 280f, 1850f - bottom, eps)
    }

    // A short landscape page: four fifths would still run under the bar,
    // so it shrinks further, down to the floor.
    @Test
    fun aShortPageShrinksMoreButNotPastTheFloor() {
        val fit = DragZoom.fit(pagerTop = 0f, gridTop = 60f, gridBottom = 900f, clearTop = 300f)
        assertEquals((900f - 300f) / 840f, fit.scale, eps)
        assertEquals(300f, landed(fit, 0f, 60f), eps)
        assertEquals(900f, landed(fit, 0f, 900f), eps)

        val tiny = DragZoom.fit(pagerTop = 0f, gridTop = 60f, gridBottom = 500f, clearTop = 400f)
        assertEquals(DragZoom.MIN_SCALE, tiny.scale, eps)
        assertEquals(400f, landed(tiny, 0f, 60f), eps)
    }

    @Test
    fun aPagerBelowTheScreenTopIsMeasuredFromItsOwnTop() {
        val fit = DragZoom.fit(pagerTop = 100f, gridTop = 200f, gridBottom = 1800f, clearTop = 300f)
        val top = landed(fit, 100f, 200f)
        val bottom = landed(fit, 100f, 1800f)
        assertEquals(top - 300f, 1800f - bottom, eps)
    }

    @Test
    fun anEmptyGridIsLeftAlone() {
        assertEquals(DragZoom.Fit(1f, 0f), DragZoom.fit(0f, 500f, 500f, 100f))
    }

    // A point under the transform maps back to where it is at full size:
    // the inverse of origin + pivot + (x - pivot) * scale + translation.
    @Test
    fun atRestUndoesTheTransform() {
        val origin = 0f
        val pivot = 540f
        val scale = 0.8f
        val translation = 120f
        for (x in listOf(0f, 216f, 540f, 1080f)) {
            val shown = origin + pivot + (x - pivot) * scale + translation
            assertEquals(x, DragZoom.atRest(shown, origin, pivot, translation, scale), eps)
        }
        // No transform, no change.
        assertEquals(333f, DragZoom.atRest(333f, 40f, 540f, 0f, 1f), eps)
    }

    // Off by default: the page stays full size under the targets, as before.
    @Test
    fun theZoomIsOffUntilAsked() {
        assertFalse(LauncherPrefs().dropTargetsZoom)
        assertFalse(LauncherPrefs().dropTargets)
    }
}
