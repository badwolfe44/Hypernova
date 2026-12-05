package com.supernova.launcher

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

// The home screen's start counter (#104): two starts in a row that never
// drew, and the next one opens safe mode.
class StartCounterTest {

    private var stored: Int? = null
    private val counter = StartCounter(read = { stored ?: 0 }, write = { stored = it })

    @Test
    fun `a phone with no count yet starts normally and is counted`() {
        assertFalse(counter.begin())
        assertEquals(1, stored)
    }

    @Test
    fun `a start that draws clears the count`() {
        counter.begin()
        counter.clear()
        assertEquals(0, stored)
        assertFalse(counter.begin())
    }

    @Test
    fun `two failed starts in a row open safe mode on the next`() {
        assertFalse(counter.begin())
        assertFalse(counter.begin())
        assertTrue(counter.begin())
        // Not counted: the count stays until safe mode clears it.
        assertEquals(StartCounter.FAILED_STARTS, stored)
        assertTrue(counter.begin())
    }

    @Test
    fun `safe mode's choice gives the home screen its tries again`() {
        repeat(StartCounter.FAILED_STARTS) { counter.begin() }
        counter.clear()
        assertFalse(counter.begin())
    }

    @Test
    fun `a nonsense count reads as none`() {
        stored = -7
        assertFalse(counter.begin())
        assertEquals(1, stored)
    }

    @Test
    fun `clearing a clear count writes nothing`() {
        counter.clear()
        assertEquals(null, stored)
    }
}
