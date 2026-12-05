package com.supernova.launcher.ui

// The search bars' Paste (the drawer's bar, #217, and the home bar's, #61):
// the clipboard's text as a query.
object SearchPaste {

    // One line, its runs of spaces and line breaks squeezed to one space and
    // its ends trimmed; null when nothing is left to search for.
    fun query(text: CharSequence?): String? =
        text?.toString()?.replace(Regex("\\s+"), " ")?.trim()?.takeIf { it.isNotEmpty() }
}
