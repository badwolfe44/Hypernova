package com.supernova.launcher

import java.time.Instant

// Settings > About > Problems and performance (#113): the crash log read
// back as its last few entries, the main-thread freezes MainStallWatch noted
// in it apart from the rest, and how long the home screen took to come up.
// Nothing is kept for it: the entries are the ones the crash handler and
// Diagnostics already write, and the start-up time lives in memory only,
// gone with the process.
object ProblemLog {
    const val MAX_PROBLEMS = 5
    const val MAX_STALLS = 3

    // From the home screen's creation to its first frame on screen, in this
    // process (LauncherActivity's startup_ms); null until it has come up.
    @Volatile
    var lastStartupMs: Long? = null
        private set

    fun recordStartup(ms: Long) {
        lastStartupMs = ms
    }

    enum class Kind { CRASH, CAUGHT, NOTE }

    // One entry of the log: when (null when the stamp doesn't read), what
    // failed in a few words (a crash has none: its exception is its detail),
    // the line under it, and the entry as written, for a copied report.
    data class Entry(
        val kind: Kind,
        val at: Instant?,
        val what: String,
        val detail: String,
        val raw: String
    ) {
        val isStall: Boolean get() = kind == Kind.NOTE && what == MainStallWatch.STALL_NOTE
    }

    // The newest of each, newest first.
    data class Recent(val problems: List<Entry>, val stalls: List<Entry>) {
        val isEmpty: Boolean get() = problems.isEmpty() && stalls.isEmpty()
    }

    private val CAUGHT = Regex("""^(\S+) (caught|note): (.*)$""")
    private val CRASH = Regex("""^(\S+) ===$""")

    // Every entry in the log, oldest first. Text before the first entry (a
    // log trimmed mid-entry) is left out.
    fun entries(text: String): List<Entry> {
        val blocks = mutableListOf<MutableList<String>>()
        text.lines().forEach { line ->
            if (line.startsWith(SupernovaApp.CRASH_ENTRY) || line.startsWith(Diagnostics.CAUGHT_ENTRY)) {
                blocks += mutableListOf(line)
            } else {
                blocks.lastOrNull()?.add(line)
            }
        }
        return blocks.map(::entry)
    }

    private fun entry(lines: List<String>): Entry {
        val head = lines.first()
        val body = lines.drop(1).dropLastWhile { it.isBlank() }
        val raw = (listOf(head) + body).joinToString("\n")
        if (head.startsWith(SupernovaApp.CRASH_ENTRY)) {
            val stamp = CRASH.find(head.removePrefix(SupernovaApp.CRASH_ENTRY))?.groupValues?.get(1)
            // Version and Thread come first; the exception follows them.
            val exception = body.firstOrNull {
                it.isNotBlank() && !it.startsWith("Version: ") && !it.startsWith("Thread: ")
            }
            return Entry(Kind.CRASH, instant(stamp), "", exception.orEmpty().trim(), raw)
        }
        val match = CAUGHT.find(head.removePrefix(Diagnostics.CAUGHT_ENTRY))
        val kind = if (match?.groupValues?.get(2) == "note") Kind.NOTE else Kind.CAUGHT
        val what = match?.groupValues?.get(3) ?: head.removePrefix(Diagnostics.CAUGHT_ENTRY)
        val detail = body.firstOrNull { it.isNotBlank() }.orEmpty().trim()
        return Entry(kind, instant(match?.groupValues?.get(1)), what.trim(), detail, raw)
    }

    private fun instant(stamp: String?): Instant? =
        stamp?.let { runCatching { Instant.parse(it) }.getOrNull() }

    fun recent(text: String, maxProblems: Int = MAX_PROBLEMS, maxStalls: Int = MAX_STALLS): Recent {
        val newestFirst = entries(text).asReversed()
        return Recent(
            problems = newestFirst.filterNot { it.isStall }.take(maxProblems),
            stalls = newestFirst.filter { it.isStall }.take(maxStalls)
        )
    }

    // The plain text Copy puts on the clipboard: the heading lines (the
    // phone, the start-up time, as the page words them), then the entries
    // the page shows under its group titles, each as the log has it.
    fun report(heading: List<String>, stallsTitle: String, problemsTitle: String, recent: Recent): String =
        buildString {
            heading.forEach { append(it).append('\n') }
            listOf(stallsTitle to recent.stalls, problemsTitle to recent.problems).forEach { (title, entries) ->
                if (entries.isEmpty()) return@forEach
                append('\n').append(title).append('\n')
                entries.forEach { append(it.raw).append('\n') }
            }
        }
}
