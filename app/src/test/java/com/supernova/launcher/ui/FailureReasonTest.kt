package com.supernova.launcher.ui

import com.supernova.launcher.R
import com.supernova.launcher.data.imports.UnreadableBackupException
import org.junit.Assert.assertEquals
import org.junit.Test

class FailureReasonTest {
    // Stands in for strings.xml, as a translation would read.
    private val text: (Int) -> String = { id ->
        when (id) {
            R.string.import_not_a_backup -> "not a backup (translated)"
            R.string.failure_unknown -> "unknown (translated)"
            else -> "string $id"
        }
    }

    @Test
    fun anUnreadableBackupGivesItsReasonFromStrings() {
        val failure = UnreadableBackupException(R.string.import_not_a_backup, "not a launcher backup")
        assertEquals("not a backup (translated)", failure.reason(text))
        // The log keeps the English message.
        assertEquals("not a launcher backup", failure.message)
    }

    @Test
    fun anyOtherFailureGivesTheSystemsOwnText() {
        assertEquals("No space left on device", java.io.IOException("No space left on device").reason(text))
    }

    @Test
    fun aFailureWithNoMessageIsUnknownFromStrings() {
        assertEquals("unknown (translated)", IllegalStateException().reason(text))
        assertEquals("unknown (translated)", IllegalStateException("  ").reason(text))
    }
}
