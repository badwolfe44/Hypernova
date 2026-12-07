package com.hypernova.launcher.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class PackClockTest {

    private fun parse(vararg attributes: Pair<String, String>): PackClock? {
        val map = attributes.toMap()
        return PackClock.parse { map[it] }
    }

    @Test
    fun parsesADynamicClockEntry() {
        val clock = parse(
            "drawable" to "clock",
            "hourLayerIndex" to "1",
            "minuteLayerIndex" to "2",
            "secondLayerIndex" to "3",
            "defaultHour" to "10",
            "defaultMinute" to "10",
            "defaultSecond" to "30"
        )
        assertEquals(PackClock("clock", 1, 2, 3, 10, 10, 30), clock)
    }

    @Test
    fun missingAttributesMeanNoHandAndMidnight() {
        val clock = parse("drawable" to "clock", "hourLayerIndex" to "0", "minuteLayerIndex" to "x")
        assertEquals(PackClock("clock", hourLayer = 0), clock)
    }

    @Test
    fun anEntryWithoutADrawableOrAnyHandIsIgnored() {
        assertNull(parse("hourLayerIndex" to "1", "minuteLayerIndex" to "2"))
        assertNull(parse("drawable" to " ", "hourLayerIndex" to "1"))
        assertNull(parse("drawable" to "clock"))
        assertNull(parse("drawable" to "clock", "hourLayerIndex" to "-1"))
    }

    @Test
    fun levelsCountFromTheDefaultTime() {
        val clock = PackClock("clock", 1, 2, 3)
        // Midnight and noon look alike: twelve hours of sixty steps.
        assertEquals(0, clock.hourLevel(0, 0))
        assertEquals(0, clock.hourLevel(12, 0))
        assertEquals(3 * 60 + 30, clock.hourLevel(15, 30))
        assertEquals(3 * 60 + 30, clock.minuteLevel(15, 30))
        assertEquals(450, clock.secondLevel(45))

        // A face drawn at 10:10:30 is already there at 10:10:30.
        val drawn = PackClock("clock", 1, 2, 3, defaultHour = 10, defaultMinute = 10, defaultSecond = 30)
        assertEquals(10, drawn.hourLevel(10, 10))
        assertEquals(0, drawn.secondLevel(30))
        // An hour on, the hour hand has moved sixty steps.
        assertEquals(60 + 10, drawn.hourLevel(11, 10))
        // Before the default time wraps round the face rather than going back.
        assertEquals(11 * 60 + 5, drawn.hourLevel(9, 5))
        assertEquals(9 * 60 + 55, drawn.minuteLevel(9, 5))
        assertEquals(30 * 10, drawn.secondLevel(0))
    }

    @Test
    fun minuteOfDayRunsThroughTheDay() {
        assertEquals(0, PackClock.minuteOfDay(0, 0))
        assertEquals(13 * 60 + 7, PackClock.minuteOfDay(13, 7))
        assertEquals(1439, PackClock.minuteOfDay(23, 59))
    }
}
