package com.hypernova.launcher.ui.theme

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertNull
import org.junit.Test

class StyleRadiiTest {

    private val twelve = listOf(12f, 12f, 12f, 12f)

    // The popup menu has its own radius now, on the Popup menu page; so does the folder window.
    @Test
    fun theFolderWindowAndThePopupReadTheirRadius() {
        assertArrayEquals(floatArrayOf(12f, 12f, 12f, 12f), Styles.radiiFor(SurfaceId.POPUP, twelve)!!, 0f)
        assertArrayEquals(floatArrayOf(12f, 12f, 12f, 12f), Styles.radiiFor(SurfaceId.FOLDER, twelve)!!, 0f)
    }

    // A radius an older Style tab stored for any other surface goes unread.
    @Test
    fun otherSurfacesIgnoreAStoredRadius() {
        for (id in SurfaceId.entries.filter { it != SurfaceId.POPUP && it != SurfaceId.FOLDER }) {
            assertNull(id.name, Styles.radiiFor(id, twelve))
        }
    }

    // Unset, the surface keeps its own corners.
    @Test
    fun noStoredRadiusMeansTheSurfacesOwn() {
        assertNull(Styles.radiiFor(SurfaceId.POPUP, null))
        assertNull(Styles.radiiFor(SurfaceId.FOLDER, null))
    }

    // A list shorter than four fills the rest with square corners.
    @Test
    fun aShortListIsPaddedWithZeroes() {
        assertArrayEquals(floatArrayOf(8f, 8f, 0f, 0f), Styles.radiiFor(SurfaceId.POPUP, listOf(8f, 8f))!!, 0f)
    }
}
