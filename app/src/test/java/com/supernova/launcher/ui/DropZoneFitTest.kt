package com.supernova.launcher.ui

import org.junit.Assert.assertEquals
import org.junit.Test

// The drop bar trims its zones' side padding only when they would not fit.
class DropZoneFitTest {

    @Test
    fun zonesThatFitKeepTheFullPadding() {
        // 4 zones, 160 of content, 20 a side: 320 fits in 360.
        assertEquals(20, dropZoneSidePadding(room = 360, content = 160, zones = 4, full = 20, least = 4))
    }

    @Test
    fun overflowingZonesShareTheTrimEvenly() {
        // 4 zones with 220 of content in 360 leaves 140 for 8 sides: 17 each.
        assertEquals(17, dropZoneSidePadding(room = 360, content = 220, zones = 4, full = 20, least = 4))
    }

    @Test
    fun paddingNeverDropsBelowTheLeast() {
        assertEquals(4, dropZoneSidePadding(room = 300, content = 400, zones = 4, full = 20, least = 4))
    }

    @Test
    fun unknownRoomOrNoZonesKeepTheFullPadding() {
        assertEquals(20, dropZoneSidePadding(room = 0, content = 400, zones = 4, full = 20, least = 4))
        assertEquals(20, dropZoneSidePadding(room = 360, content = 0, zones = 0, full = 20, least = 4))
    }
}
