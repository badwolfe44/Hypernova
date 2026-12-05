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

    // globalSearch: the system's global search activity as "pkg/cls", or
    // null when the phone names none.
    fun routes(globalSearch: String?): List<Route> = listOfNotNull(
        Route(Intent.ACTION_WEB_SEARCH),
        globalSearch?.takeIf { it.contains('/') }?.let { Route(SearchManager.INTENT_ACTION_GLOBAL_SEARCH, component = it) },
        Route(SearchManager.INTENT_ACTION_GLOBAL_SEARCH, packageName = GOOGLE_APP)
    )
}
