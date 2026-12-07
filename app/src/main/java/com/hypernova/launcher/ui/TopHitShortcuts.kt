package com.hypernova.launcher.ui

import com.hypernova.launcher.data.LaunchableApp
import com.hypernova.launcher.runLogged
import com.hypernova.launcher.search.SearchResult
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.coroutines.CoroutineContext

// One search surface's top-hit shortcuts: read once per app, off the main
// thread (an app's shortcuts and their icons are a binder call each), and
// kept until the surface's search starts again. A read still running when
// the top hit changes to another app, or when the query is cleared, is
// cancelled: its answer would be stale, and used to land in the cache.
internal class TopHitShortcuts(
    private val scope: CoroutineScope,
    private val worker: CoroutineContext = Dispatchers.Default,
    private val read: (LaunchableApp) -> List<SearchResult.Shortcut>
) {
    private val cache = HashMap<Pair<Long, String>, List<SearchResult.Shortcut>>()
    private var activeKey: Pair<Long, String>? = null
    private var pending: Job? = null

    // The shortcuts already read for the top hit, or none yet: then they are
    // read, and handed to onReady while that app is still the top hit.
    fun forApp(app: LaunchableApp?, onReady: (List<SearchResult.Shortcut>) -> Unit): List<SearchResult.Shortcut> {
        val key = app?.let { it.userSerial to it.packageName }
        if (key != activeKey) {
            pending?.cancel()
            pending = null
            activeKey = key
            if (app != null && key != null && key !in cache) load(app, key, onReady)
        }
        return key?.let { cache[it] }.orEmpty()
    }

    fun clear() {
        pending?.cancel()
        pending = null
        activeKey = null
        cache.clear()
    }

    private fun load(app: LaunchableApp, key: Pair<Long, String>, onReady: (List<SearchResult.Shortcut>) -> Unit) {
        pending = scope.launch {
            val shortcuts = withContext(worker) {
                runLogged("load top search hit shortcuts") { read(app) }.getOrDefault(emptyList())
            }
            if (activeKey != key) return@launch
            pending = null
            cache[key] = shortcuts
            onReady(shortcuts)
        }
    }

    companion object {
        const val MAX_SHORTCUTS = 6
    }
}
