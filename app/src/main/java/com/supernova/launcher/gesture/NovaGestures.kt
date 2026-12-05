package com.supernova.launcher.gesture

// Nova Launcher's gestures as it ships them, for the Gestures page's one-tap
// preset. Nova's "Nova Settings" is Supernova's launcher settings, its "Nova
// Search" the search overlay, and its home-button default is that search.
// Nothing here is a default of Supernova's: the preset is only ever applied
// by a tap, and fresh installs keep the gestures they always had.
object NovaGestures {

    // Every gesture, so applying the preset also clears the ones Nova leaves
    // unbound; a test keeps this covering each Gesture.
    val bindings: Map<Gesture, GestureBinding> = mapOf(
        Gesture.SWIPE_UP to GestureBinding(GestureAction.OPEN_DRAWER),
        Gesture.SWIPE_DOWN to GestureBinding(GestureAction.EXPAND_NOTIFICATIONS),
        Gesture.SWIPE_LEFT to GestureBinding(GestureAction.NONE),
        Gesture.SWIPE_RIGHT to GestureBinding(GestureAction.NONE),
        Gesture.DOUBLE_TAP to GestureBinding(GestureAction.NONE),
        Gesture.DOUBLE_TAP_SWIPE_UP to GestureBinding(GestureAction.NONE),
        Gesture.DOUBLE_TAP_SWIPE_DOWN to GestureBinding(GestureAction.NONE),
        Gesture.TWO_FINGER_SWIPE_UP to GestureBinding(GestureAction.OPEN_SETTINGS),
        Gesture.TWO_FINGER_SWIPE_DOWN to GestureBinding(GestureAction.OPEN_SEARCH),
        Gesture.PINCH_IN to GestureBinding(GestureAction.DESKTOP_PREVIEWS),
        Gesture.PINCH_OUT to GestureBinding(GestureAction.RECENTS),
        Gesture.TWO_FINGER_ROTATE_CW to GestureBinding(GestureAction.NONE),
        Gesture.TWO_FINGER_ROTATE_CCW to GestureBinding(GestureAction.NONE),
        Gesture.THREE_FINGER_SWIPE_UP to GestureBinding(GestureAction.NONE),
        Gesture.THREE_FINGER_SWIPE_DOWN to GestureBinding(GestureAction.NONE)
    )

    val homeButton = GestureBinding(GestureAction.OPEN_SEARCH)

    // The legacy home-search switch the Home button's action is mirrored to
    // (see HomeButtonAction), so old builds and backups read the same.
    val homeSearch: Boolean = homeButton.action == GestureAction.OPEN_SEARCH

    // One thing the preset would change: a gesture, or the Home button when
    // gesture is null.
    data class Change(val gesture: Gesture?, val from: GestureBinding, val to: GestureBinding)

    // What applying the preset would change now. Empty when everything
    // already matches, so the row can say so rather than rewrite it.
    fun changes(stored: Set<String>, homeButtonAction: String, homeSearch: Boolean): List<Change> {
        val current = GestureDefaults.decode(stored)
        val gestures = Gesture.entries.mapNotNull { gesture ->
            val from = current[gesture] ?: GestureBinding(GestureAction.NONE)
            val to = bindings.getValue(gesture)
            Change(gesture, from, to).takeUnless { same(from, to) }
        }
        val home = HomeButtonAction.effective(homeButtonAction, homeSearch)
        return gestures + listOfNotNull(Change(null, home, homeButton).takeUnless { same(home, homeButton) })
    }

    // The same action on the same target: a binding's label is only how it
    // reads, so it does not make two bindings differ.
    private fun same(a: GestureBinding, b: GestureBinding) = a.action == b.action && a.payload == b.payload
}
