package com.supernova.launcher.data

// Intents stored on home items as URIs (Intent.toUri with URI_INTENT_SCHEME).
// One that places a call straight away is only kept from an app allowed to
// place calls itself; from anywhere else (a backup file, another launcher's
// layout, an app without the phone permission) it opens the dialler with
// the number instead, one tap from calling.
internal object StoredIntents {

    private val directCall = Regex(";action=android\\.intent\\.action\\.CALL;")

    fun isDirectCall(uri: String): Boolean = directCall.containsMatchIn(uri)

    fun dialInsteadOfCall(uri: String): String =
        directCall.replace(uri, ";action=android.intent.action.DIAL;")

    // A restored or imported layout, with every direct call made a dial.
    fun withoutDirectCalls(items: List<LauncherItem>): List<LauncherItem> =
        if (items.none { it.intentUri?.let(::isDirectCall) == true }) {
            items
        } else {
            items.map { item ->
                val uri = item.intentUri
                if (uri != null && isDirectCall(uri)) item.copy(intentUri = dialInsteadOfCall(uri)) else item
            }
        }
}
