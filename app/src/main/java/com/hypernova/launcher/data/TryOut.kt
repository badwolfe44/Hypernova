package com.hypernova.launcher.data

import android.content.Context
import android.util.AtomicFile
import java.io.File
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

// Settings > Modes > Try-out mode: the settings as they were when it was
// turned on, kept as a backup of this phone (the layout too, for a grid
// size changed meanwhile), so they can be put back when it is turned off.
// One file of its own, beside the automatic backups and never one of them;
// left out of cloud backups (backup_rules.xml), so a phone restored from
// another never starts in try-out mode. A file there means the mode is on;
// flow gives when it was turned on, or null.
class TryOut(private val context: Context) {

    private val file: File get() = File(context.filesDir, FILE)

    private val state = MutableStateFlow<Long?>(null)
    val flow: StateFlow<Long?> = state.asStateFlow()

    val active: Boolean get() = state.value != null

    init {
        // Off the main thread: the app starts with it.
        CoroutineScope(SupervisorJob() + Dispatchers.IO).launch { state.value = startedAt() }
    }

    private fun startedAt(): Long? = file.takeIf { it.isFile }?.lastModified()

    // The settings and layout now, kept whole or not at all.
    suspend fun start(snapshot: String) = withContext(Dispatchers.IO) {
        val atomic = AtomicFile(file)
        val output = atomic.startWrite()
        try {
            output.write(snapshot.toByteArray(Charsets.UTF_8))
            output.fd.sync()
        } catch (failure: Throwable) {
            atomic.failWrite(output)
            throw failure
        }
        atomic.finishWrite(output)
        check(file.isFile) { "couldn't keep the settings" }
        state.value = startedAt()
    }

    // The backup taken as the mode was turned on; null when it is off or
    // the file can't be read.
    suspend fun snapshot(): String? = withContext(Dispatchers.IO) {
        runCatching { file.readText() }.getOrNull()
    }

    suspend fun clear() = withContext(Dispatchers.IO) {
        file.delete()
        state.value = null
    }

    companion object {
        const val FILE = "try_out_snapshot.json"
    }
}
