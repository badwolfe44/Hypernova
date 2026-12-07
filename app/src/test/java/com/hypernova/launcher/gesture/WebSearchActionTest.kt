package com.hypernova.launcher.gesture

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class WebSearchActionTest {

    // Open web search (#38) is offered wherever the other actions are: every
    // gesture, the Home and Back buttons, and a home-screen action icon.
    @Test
    fun webSearchIsOfferedEverywhere() {
        assertTrue(GestureAction.WEB_SEARCH in GestureDefaults.pickerActions)
        assertTrue(GestureAction.WEB_SEARCH in HomeButtonAction.choices)
        assertTrue(GestureAction.WEB_SEARCH in BackButtonAction.choices)
        assertTrue(GestureAction.WEB_SEARCH in ActionShortcut.offered(ActionShortcut.choices, hasPrivateSpace = false))
    }

    @Test
    fun webSearchSavesAndLoadsAsAGestureHomeButtonAndIcon() {
        val binding = GestureBinding(GestureAction.WEB_SEARCH)
        val stored = GestureDefaults.encode(Gesture.DOUBLE_TAP, binding)
        assertEquals("DOUBLE_TAP:WEB_SEARCH", stored)
        assertEquals(binding, GestureDefaults.decode(setOf(stored))[Gesture.DOUBLE_TAP])
        assertEquals(binding, HomeButtonAction.effective("WEB_SEARCH", homeSearch = false))
        assertEquals(binding, ActionShortcut.decode(ActionShortcut.encode(GestureAction.WEB_SEARCH)))
    }

    // Bindings saved before the action existed load exactly as before.
    @Test
    fun olderSavedBindingsAreUnchanged() {
        val decoded = GestureDefaults.decode(setOf("DOUBLE_TAP:VOICE_SEARCH"))
        assertEquals(GestureBinding(GestureAction.VOICE_SEARCH), decoded[Gesture.DOUBLE_TAP])
        assertEquals(GestureDefaults.bindings, GestureDefaults.decode(emptySet()))
        assertEquals(GestureBinding(GestureAction.NONE), BackButtonAction.effective(""))
    }

    @Test
    fun routesTryWebSearchThenGlobalSearchThenTheGoogleApp() {
        val routes = WebSearchRoutes.routes { "com.example.search/.GlobalSearch" }.toList()
        assertEquals(
            listOf(
                WebSearchRoutes.Route("android.intent.action.WEB_SEARCH"),
                WebSearchRoutes.Route("android.search.action.GLOBAL_SEARCH", component = "com.example.search/.GlobalSearch"),
                WebSearchRoutes.Route("android.search.action.GLOBAL_SEARCH", packageName = WebSearchRoutes.GOOGLE_APP)
            ),
            routes
        )
    }

    @Test
    fun noGlobalSearchActivitySkipsThatRoute() {
        val expected = listOf(
            WebSearchRoutes.Route("android.intent.action.WEB_SEARCH"),
            WebSearchRoutes.Route("android.search.action.GLOBAL_SEARCH", packageName = WebSearchRoutes.GOOGLE_APP)
        )
        assertEquals(expected, WebSearchRoutes.routes { null }.toList())
        assertEquals(expected, WebSearchRoutes.routes { "" }.toList())
    }

    // The global search lookup is a system call; when the first route starts
    // it must not run at all.
    @Test
    fun globalSearchIsOnlyLookedUpAfterTheFirstRoute() {
        var lookups = 0
        val routes = WebSearchRoutes.routes { lookups++; "com.example.search/.GlobalSearch" }
        assertEquals(WebSearchRoutes.Route("android.intent.action.WEB_SEARCH"), routes.first())
        assertEquals(0, lookups)
        assertEquals(3, routes.toList().size)
        assertEquals(1, lookups)
    }
}
