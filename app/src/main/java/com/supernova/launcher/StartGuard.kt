package com.supernova.launcher

import android.content.Context
import androidx.core.content.edit

// Home screen starts that never got as far as drawing their layout (#104).
// Each start is counted before anything is laid out, and the count cleared
// once the loaded layout has drawn a frame. Two starts in a row left counted
// (a crash, a freeze the user had to close) and the next one opens the safe
// mode screen instead, which never loads the layout: a damaged layout that
// stops the home screen every time (B132) then has a way out short of
// another launcher or Clear data.
internal class StartCounter(
    private val read: () -> Int,
    private val write: (Int) -> Unit
) {
    // A start beginning. True when safe mode is due instead; that start is
    // not counted, so the count stays until safe mode clears it.
    fun begin(): Boolean {
        val failed = read().coerceAtLeast(0)
        if (failed >= FAILED_STARTS) return true
        write(failed + 1)
        return false
    }

    // The layout drew, or the user chose in safe mode: the count starts over.
    fun clear() {
        if (read() != 0) write(0)
    }

    companion object {
        // Failed starts in a row before the next one opens safe mode.
        const val FAILED_STARTS = 2
    }
}

// The counter on this phone: one number in a small file of its own, outside
// the settings store (whose layout is what may be failing) and outside every
// backup, as the backup rules include files alone. A count goes to disk at
// once, since the start it counts may be about to die; clearing it needs no
// wait, so it does not hold up the main thread for a second write.
internal object StartGuard {
    private const val FILE = "start_guard"
    private const val KEY = "failed_starts"

    fun counter(context: Context): StartCounter {
        val prefs = context.applicationContext.getSharedPreferences(FILE, Context.MODE_PRIVATE)
        return StartCounter(
            read = { prefs.getInt(KEY, 0) },
            write = { count -> prefs.edit(commit = count != 0) { putInt(KEY, count) } }
        )
    }
}
