package com.supernova.launcher.gesture

import android.app.SearchManager
import android.content.Intent

// What the Open web search action (#38) tries, in order: the phone's web
// search, the search activity the system names as its global search, then
// the Google app's own search screen. The launcher only starts the screen;
// whichever app answers does the searching. Kept free of Intent objects so
// the order can be tested off a device.
object WebSearchRoutes {

    const val GOOGLE_APP = "com.google.android.googlequicksearchbox"

    // An intent action, aimed at a package or at one exact activity
    // ("pkg/cls") when set.
    data class Route(val action: String, val packageName: String? = null, val component: String? = null)

    // globalSearch: looks up the system's global search activity as
    // "pkg/cls", or null when the phone names none. That lookup is a call to
    // the system, so the routes are built lazily: it only runs once the
    // phone's web search has failed to start.
    fun routes(globalSearch: () -> String?): Sequence<Route> = sequence {
        yield(Route(Intent.ACTION_WEB_SEARCH))
        globalSearch()?.takeIf { it.contains('/') }?.let { yield(Route(SearchManager.INTENT_ACTION_GLOBAL_SEARCH, component = it)) }
        yield(Route(SearchManager.INTENT_ACTION_GLOBAL_SEARCH, packageName = GOOGLE_APP))
    }
}
