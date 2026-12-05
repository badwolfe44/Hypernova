package com.supernova.launcher.ui

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first

// Numbers the app list's scans, so a caller can wait for one that begins
// after its ask: Labs' Reload app list (#112) says it is done only once a
// scan started after its caches were cleared has finished, never on the
// end of one that was already under way. Scans run one at a time from a
// single collector, so they begin and end in order.
class ScanTickets {
    @Volatile private var started = 0
    private val finished = MutableStateFlow(0)

    // The newest scan begun so far; a wait asks for one after it.
    fun current(): Int = started

    // A scan starts: its number, to hand back to end.
    fun begin(): Int = ++started

    fun end(ticket: Int) {
        finished.value = maxOf(finished.value, ticket)
    }

    // Returns once a scan begun after [ticket] has ended.
    suspend fun awaitAfter(ticket: Int) {
        finished.first { it > ticket }
    }
}
