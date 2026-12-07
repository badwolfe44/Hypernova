package com.supernova.launcher.data

// The search bar's Replace widget save (LauncherPreferences.setSearchBarWidget):
// which writes go ahead, and which host id nobody holds once it is done.
object SearchBarWidgetSave {
    // A compare-and-set: with an expected id, only while the store holds it
    // (or already holds the new one, which writing again changes nothing).
    fun writes(current: Int, expectedId: Int?, newId: Int): Boolean =
        expectedId == null || current == expectedId || current == newId

    // The id to give back to the widget host after saving newId, from the
    // save's outcome: the id it replaced, or null when nothing was written.
    // A saved one frees the id it replaced; a failed or skipped one frees
    // the new id, which nothing points at - unless the bar shows it already.
    // Null when there is none.
    fun unusedId(newId: Int, saved: Result<Int?>, shown: Int): Int? {
        val replaced = saved.getOrNull()
        val unused = when {
            replaced != null -> replaced.takeIf { it != newId }
            newId != shown -> newId
            else -> null
        }
        return unused?.takeIf { it != 0 }
    }
}
