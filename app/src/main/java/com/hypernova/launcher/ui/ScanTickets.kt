package com.hypernova.launcher.ui

import java.util.concurrent.atomic.AtomicInteger
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update

// Numbers the app list's scans, so a caller can wait for one that begins
// after its ask: Labs' Reload app list (#112) says it is done only once a
// scan started after its caches were cleared has finished, never on the
// end of one that was already under way. Shared by every view model, whose
// scans may overlap: any one begun after the ask ends the wait, so leaving
// Settings (whose own scan then stops) still hears the launcher's.
class ScanTickets {
    private val started = AtomicInteger(0)
    private val finished = MutableStateFlow(0)

    // The newest scan begun so far; a wait asks for one after it.
    fun current(): Int = started.get()

    // A scan starts: its number, to hand back to end.
    fun begin(): Int = started.incrementAndGet()

    // A scan finished; one cancelled part way never calls this.
    fun end(ticket: Int) {
        finished.update { maxOf(it, ticket) }
    }

    // Returns once a scan begun after [ticket] has ended.
    suspend fun awaitAfter(ticket: Int) {
        finished.first { it > ticket }
    }
}
