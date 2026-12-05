package com.supernova.launcher.ui

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class SearchPasteTest {

    @Test
    fun plainTextIsKeptAsItIs() {
        assertEquals("pizza near me", SearchPaste.query("pizza near me"))
    }

    @Test
    fun lineBreaksAndRunsOfSpacesBecomeOneSpace() {
        assertEquals("first line second line", SearchPaste.query("  first\n line\t\r\n  second   line \n"))
    }

    @Test
    fun blankOrMissingTextGivesNoQuery() {
        assertNull(SearchPaste.query(null))
        assertNull(SearchPaste.query(""))
        assertNull(SearchPaste.query(" \n\t "))
    }
}
